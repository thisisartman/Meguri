package io.github.thisisartman.collectibles.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import io.github.thisisartman.collectibles.data.PictureLook
import java.io.File

/**
 * Pictures' looks ([PictureLook]) on the phone, for Already added in Add photos (owner, 2026-12-26). A picture is decoded
 * small and upright (ImageDecoder applies the EXIF turn, as the app's own copies are stored), then its grey values go to
 * [PictureLook.of]. The looks of the photos on items are kept in the cache folder by photo id, so each is worked out
 * once; they are worked out again from the pictures whenever the cache is cleared or a backup is restored, so nothing
 * of them goes into a backup.
 */
class PictureLooks(private val context: Context) {
    private val file = File(context.cacheDir, "picture_looks.txt")
    private val lock = Any()

    /** The look of the picture at [uri] (an `app:` address or a content address); null when it can't be read or is flat. */
    fun of(uri: String): Long? = runCatching {
        val bmp = if (PhotoStore.isApp(uri)) PhotoStore.load(context, uri, SIDE)
        else if (uri.startsWith("content://")) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = SIDE.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1f) d.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
        } else null
        bmp?.let { lookOf(it).also { _ -> it.recycle() } }
    }.getOrNull()

    /**
     * The looks of stored photos, by photo id: [pictures] gives each photo id the address to read (its picture before
     * any cut, else its copy). Read from the cache where known; the rest are worked out and added to it.
     */
    fun stored(pictures: Map<String, String>): Map<String, Long?> = synchronized(lock) {
        val known = read()
        val out = HashMap<String, Long?>()
        var added = false
        for ((id, uri) in pictures) {
            if (known.containsKey(id)) { out[id] = known[id]; continue }
            val look = of(uri)
            known[id] = look; out[id] = look; added = true
        }
        if (added) runCatching { write(known.filterKeys { it in pictures }) }
        out
    }

    private fun read(): HashMap<String, Long?> {
        val m = HashMap<String, Long?>()
        runCatching {
            if (file.isFile) file.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) m[line.substring(0, tab)] = line.substring(tab + 1).takeIf { it != "-" }?.toULongOrNull(16)?.toLong()
            }
        }
        return m
    }

    private fun write(m: Map<String, Long?>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(m.entries.joinToString("") { (id, look) -> id + "\t" + (look?.toULong()?.toString(16) ?: "-") + "\n" })
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    private fun lookOf(bmp: Bitmap): Long? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        return PictureLook.of(w, h, IntArray(px.size) { PictureLook.grey(px[it]) })
    }

    private companion object {
        /** The long side a picture is decoded at: plenty for 9 by 8 squares, and quick. */
        const val SIDE = 72
    }
}
