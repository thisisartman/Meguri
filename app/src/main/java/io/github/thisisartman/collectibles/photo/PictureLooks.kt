package io.github.thisisartman.collectibles.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import io.github.thisisartman.collectibles.data.LookCache
import io.github.thisisartman.collectibles.data.PictureLook
import java.io.File

/**
 * Pictures' looks ([PictureLook]) on the phone, for Already added in Add photos (owner, 2026-12-26). A picture is read
 * upright (ImageDecoder applies the EXIF turn, as the app's own copies are stored) at a power-of-two step that keeps its
 * long side at least [PictureLook.READ_SIDE] ([PictureLook.sampleSize]), so a gallery JPEG and Meguri's own WebP of the
 * same picture are averaged alike; then its grey values go to [PictureLook.of]. The looks of stored pictures are kept
 * in the cache folder by address ([LookCache]), so each is worked out once; one that could not be read is tried again
 * next time. They are worked out again whenever the cache is cleared or a backup is restored, so nothing of them goes
 * into a backup.
 */
class PictureLooks(private val context: Context) {
    private val file = File(context.cacheDir, LookCache.FILE)
    private val lock = Any()

    /** The look of the picture at [uri] (an `app:` address or a content address); null when it can't be read or is flat. */
    fun of(uri: String): Long? = runCatching {
        val source = when {
            PhotoStore.isApp(uri) -> PhotoStore.file(context, uri).takeIf { it.isFile }?.let { ImageDecoder.createSource(it) }
            uri.startsWith("content://") -> ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))
            else -> null
        } ?: return@runCatching null
        val bmp = ImageDecoder.decodeBitmap(source) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSampleSize(PictureLook.sampleSize(info.size.width, info.size.height))
        }
        try { lookOf(bmp) } finally { bmp.recycle() }
    }.getOrNull()

    /**
     * The looks of stored pictures by address ([io.github.thisisartman.collectibles.data.AddPhotos.lookAddresses]): read
     * from the cache where known; the rest are worked out and those worked out added to it. Null for one that could not
     * be read.
     */
    fun stored(addresses: Collection<String>): Map<String, Long?> = synchronized(lock) {
        val known = read()
        val out = HashMap<String, Long?>()
        var added = false
        for (a in addresses.distinct()) {
            known[a]?.let { out[a] = it; continue }
            val look = of(a)
            out[a] = look
            if (look != null) { known[a] = look; added = true }
        }
        val wanted = addresses.toSet()
        if (added || known.keys.any { it !in wanted }) runCatching { write(known.filterKeys { it in wanted }) }
        out
    }

    private fun read(): HashMap<String, Long> {
        // Looks kept by an older build are never used: worked out another way, and with failures kept for good
        LookCache.OLD.forEach { runCatching { File(context.cacheDir, it).delete() } }
        return runCatching { if (file.isFile) file.useLines { LookCache.parse(it) } else HashMap() }.getOrDefault(HashMap())
    }

    private fun write(m: Map<String, Long?>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(LookCache.format(m))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    private fun lookOf(bmp: Bitmap): Long? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        return PictureLook.of(w, h, IntArray(px.size) { PictureLook.grey(px[it]) })
    }
}
