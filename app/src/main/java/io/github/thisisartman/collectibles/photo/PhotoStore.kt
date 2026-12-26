package io.github.thisisartman.collectibles.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Size
import io.github.thisisartman.collectibles.data.PhotoKind
import java.io.File
import java.io.InputStream

/**
 * Meguri's own copy of every photo (#79): a 3000 px WebP in the app's files, so clearing the gallery loses nothing.
 * 3000 px since 2026-11-09 (owner: full screen must stay sharp; 1600 px was stretched 1.5x on the S23's 2340 px screen
 * and blurred when zoomed into card text). About 0.6 to 1 MB a photo. Copies made before stay at 1600 px.
 * A photo's content_uri is `app:photos/<id>.webp` once copied; older rows still point at the gallery until
 * [PhotoCopier] copies them. The camera's full-size original stays in the gallery as the owner's own picture.
 */
object PhotoStore {
    const val SCHEME = "app:"
    private const val DIR = PhotoNames.DIR
    const val LONG_SIDE = 3000
    const val QUALITY = 85

    fun appUri(photoId: String) = PhotoNames.copy(photoId)

    fun isApp(uri: String) = uri.startsWith(SCHEME)

    fun dir(context: Context) = File(context.filesDir, DIR).apply { mkdirs() }

    /**
     * The app file of an `app:` address. Only a plain name in the photos folder (A5): an address from a crafted
     * backup such as `app:../databases/collectibles.db` gets a file that never exists, so reading, deleting or
     * backing it up touches nothing else in the app.
     */
    fun file(context: Context, uri: String): File {
        val f = File(context.filesDir, uri.removePrefix(SCHEME))
        val photos = File(context.filesDir, DIR)
        return if (PhotoNames.inPhotos(uri) && io.github.thisisartman.collectibles.data.SafeFiles.inside(photos, f)) f
        else File(photos, NOWHERE)
    }

    /** What a bad address resolves to: a name no photo has, never created. */
    private const val NOWHERE = ".not-a-photo"

    fun exists(context: Context, uri: String) = isApp(uri) && file(context, uri).let { it.isFile && it.length() > 0 }

    /** The picture at [uri]: the app's own file, or a content address from the gallery; nothing else (A5: no file://). */
    fun open(context: Context, uri: String): InputStream? = when {
        isApp(uri) -> file(context, uri).takeIf { it.isFile }?.inputStream()
        uri.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(uri))
        else -> null
    }

    /** A small bitmap for a tile or grid; null if the picture can't be read. */
    fun thumbnail(context: Context, uri: String, px: Int): Bitmap? = runCatching {
        if (isApp(uri)) decode(ImageDecoder.createSource(file(context, uri)), px)
        // A photo file's photo waiting to be sorted (#206): only a file in the app's own cache
        else if (uri.startsWith("file://")) Uri.parse(uri).path?.let(::File)
            ?.takeIf { io.github.thisisartman.collectibles.data.SafeFiles.inside(context.cacheDir, it) }
            ?.let { decode(ImageDecoder.createSource(it), px) }
        else context.contentResolver.loadThumbnail(Uri.parse(uri), Size(px, px), null)
    }.getOrNull()

    /**
     * Writes the app copy for [photoId] from [source] (a gallery or picker address, or a file from a backup):
     * upright, at most [LONG_SIDE] px on the long side, WebP. Written to a temporary file and renamed, so a crash
     * never leaves half a picture. Returns the new content_uri, or null if the source can't be read.
     */
    fun importCopy(context: Context, source: ImageDecoder.Source, photoId: String, circle: Boolean = false, ekitagTitle: String? = null): String? {
        val crop = when {
            circle -> PhotoSort.Crop.CIRCLE
            ekitagTitle != null -> PhotoSort.Crop.EKITAG
            else -> PhotoSort.Crop.NONE
        }
        return importSorted(context, source, photoId, { PhotoSort.Decision(PhotoKind.OTHER, crop) }, ekitagTitle)?.uri
    }

    /**
     * What [importSorted] wrote: the shown copy's content_uri (null if it couldn't be written), how it was sorted, and
     * the original kept beside a copy the app cut ([PhotoNames.original]; null when nothing was cut or it failed).
     */
    data class Saved(val uri: String?, val decision: PhotoSort.Decision, val originalUri: String?)

    /**
     * Like [importCopy], with the slot and cut chosen from the picture itself ([PhotoSort]): [decide] sees the
     * picture as read, before any cut. When the app cuts the picture (a card, a stamp, a cover, an Ekitag), the
     * picture as read is kept too, upright and at most [LONG_SIDE] px (#208), so the cut can be redone. Null if the
     * source can't be read.
     */
    fun importSorted(
        context: Context, source: ImageDecoder.Source, photoId: String,
        decide: (Bitmap) -> PhotoSort.Decision, ekitagTitle: String? = null,
        /** For a card cut flat: degrees to turn it upright ([CardUpright]); null leaves it as cut. */
        turnCard: ((Bitmap) -> Int)? = null,
    ): Saved? {
        val whole = runCatching { decode(source, LONG_SIDE) }.getOrNull() ?: return null
        val decision = decide(whole)
        val cutDone = cut(whole, decision, turnCard)
        // The original, before the cut: what the edit screen starts from (#208). Written first, as write() recycles it
        val original = cutDone?.let { write(context, PhotoNames.original(photoId), whole) }
        val bmp = cutDone ?: whole
        return Saved(write(context, appUri(photoId), bmp), decision, original)
    }

    /**
     * [whole] cut as [decision] says, as a new bitmap ([whole] is left as it is), or null when it is kept whole. The
     * one cut for every photo: one coming in ([importSorted]) and one already in the book ([recut]).
     */
    fun cut(whole: Bitmap, decision: PhotoSort.Decision, turnCard: ((Bitmap) -> Int)?): Bitmap? {
        // A manhole cover is kept as the cover itself, cut out as a circle (owner, 2026-11-08); no clear circle, the whole photo.
        // A card is trimmed to the card (2026-11-27); no whole card found, the whole photo. Where the card was found
        // when the photo was sorted, it is cut there, not looked for again (2026-12-18).
        // A stamp photo is cut to its stamp by its shape, a goshuin to its page (#221); unsure, the whole photo.
        // An Ekitag screenshot becomes its stamp, cut out plain on white (owner, 2026-12-08: no title on it any more);
        // no stamp found, the screenshot.
        val cut: Bitmap? = when (decision.crop) {
            PhotoSort.Crop.CIRCLE -> runCatching { CoverCrop.crop(whole) }.getOrNull()
            PhotoSort.Crop.CARD -> runCatching {
                decision.cardCorners?.let { CardTrim.trim(whole, it.toFloatArray()) } ?: CardTrim.trim(whole).first
            }.getOrNull()
                ?.let { t -> if (t === whole || turnCard == null) t else runCatching { CardUpright.turned(t, turnCard(t)) }.getOrDefault(t) }
                ?.let { t -> if (t === whole) t else runCatching { CardLook.enhance(t) }.getOrNull()?.also { t.recycle() } ?: t }
            PhotoSort.Crop.STAMP -> StampCrop.cut(whole)
            PhotoSort.Crop.PAGE -> StampCrop.cut(whole, page = true)
            PhotoSort.Crop.EKITAG -> runCatching { EkitagArt.crop(whole) }.getOrNull()
            PhotoSort.Crop.NONE -> null
        }
        return cut?.takeIf { it !== whole }
    }

    /**
     * A photo already in the book cut as one coming in is ([cut]; [PhotoRecut]): the picture at [sourceUri] (its kept
     * original, or the photo as it is) sorted by [decide] (null: leave it), cut, and written under a new name only when
     * [keep] says the cut is sure. Its new content_uri, or null when it is left as it is.
     */
    fun recut(
        context: Context, sourceUri: String, photoId: String, decide: (Bitmap) -> PhotoSort.Decision?,
        turnCard: ((Bitmap) -> Int)?, keep: (PhotoSort.Decision) -> Boolean, now: Long = System.currentTimeMillis(),
    ): String? {
        val whole = load(context, sourceUri, LONG_SIDE) ?: return null
        val decision = runCatching { decide(whole) }.getOrNull()
        val out = decision?.let { runCatching { cut(whole, it, turnCard) }.getOrNull() }
        whole.recycle()
        if (out == null || decision == null) return null
        if (!keep(decision)) { out.recycle(); return null }
        return write(context, PhotoNames.auto(photoId, now), out)
    }

    /** Writes [bmp] as WebP to the app file of [uri] (an `app:` address), through a temporary file; recycles [bmp]. */
    private fun write(context: Context, uri: String, bmp: Bitmap): String? {
        val target = file(context, uri).also { it.parentFile?.mkdirs() }
        val tmp = File(target.path + ".tmp")
        val ok = runCatching {
            tmp.outputStream().use { out ->
                @Suppress("DEPRECATION")
                val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                check(bmp.compress(format, QUALITY, out))
            }
            check(tmp.length() > 0 && tmp.renameTo(target))
        }.isSuccess
        bmp.recycle()
        if (!ok) tmp.delete()
        return if (ok) uri else null
    }

    /**
     * Writes an edited copy of [photoId] (#208): the picture at [sourceUri] (the original, or the photo as it was)
     * turned, straightened and cut as [edit] says, as a circle for a cover, under a new file name. Its content_uri, or null.
     */
    fun saveEdit(context: Context, sourceUri: String, photoId: String, edit: PhotoEdit, now: Long = System.currentTimeMillis()): String? {
        val src = load(context, sourceUri, LONG_SIDE) ?: return null
        val out = runCatching { render(src, edit) }.getOrNull()
        src.recycle()
        return out?.let { write(context, PhotoNames.edited(photoId, now), it) }
    }

    /**
     * An Ekitag picture made again the current way ([EkitagArt.crop]) from [sourceUri] (its kept screenshot, or the
     * picture as it is), under a new file name; its content_uri, or null when no stamp is found or it can't be written.
     */
    fun recutEkitag(context: Context, sourceUri: String, photoId: String, now: Long = System.currentTimeMillis()): String? {
        val src = load(context, sourceUri, LONG_SIDE) ?: return null
        val out = runCatching { EkitagArt.crop(src) }.getOrNull()
        src.recycle()
        return out?.let { write(context, PhotoNames.edited(photoId, now), it) }
    }

    /**
     * [src] turned, straightened and cut by [edit]; with a [PhotoEdit.quad], turned and its four corners warped to a
     * rectangle (#294). Cleaned when [PhotoEdit.clean] says so (#295), before a circle is cut, since cleaning paints
     * every pixel solid.
     */
    fun render(src: Bitmap, edit: PhotoEdit): Bitmap {
        val (fw, fh) = EditGeometry.turnedSize(src.width.toFloat(), src.height.toFloat(), edit.quarterTurns)
        val quad = edit.quad?.takeIf { it.size == EditQuad.SIZE }?.let { EditQuad.fromShares(it, fw, fh) }
        val circle = edit.circle && quad == null
        // Corners sit on the picture straightened as the editor shows it, so the straightening comes first (round 9)
        val m = EditGeometry.affine(src.width.toFloat(), src.height.toFloat(), edit.quarterTurns, edit.degrees)
        val matrix = android.graphics.Matrix().apply { setValues(floatArrayOf(m[0], m[1], m[2], m[3], m[4], m[5], 0f, 0f, 1f)) }
        val w: Int; val h: Int
        if (quad != null) {
            val (ow, oh) = EditQuad.outputSize(quad)
            // A cover's oval is warped to a square, so it comes out a circle
            val side = maxOf(ow, oh)
            if (edit.oval && edit.circle) { w = side; h = side } else { w = ow; h = oh }
            val dst = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
            val warp = android.graphics.Matrix()
            check(warp.setPolyToPoly(quad, 0, dst, 0, 4)) { "corners don't make a shape" }
            matrix.postConcat(warp)
        } else {
            var box = EditGeometry.fromShares(edit.crop, fw, fh)
            if (circle) box = EditGeometry.square(box)
            w = maxOf(1, Math.round(box.width)); h = maxOf(1, Math.round(box.height))
            matrix.postTranslate(-box.left, -box.top)
        }
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        var out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).apply {
            // A corner dragged to the photo's edge may warp a sliver past it: white, like a card's border
            if (quad != null) drawColor(android.graphics.Color.WHITE)
            drawBitmap(src, matrix, paint)
        }
        if (edit.clean == true) out = cleaned(out)
        // A card cut flat by its corners is made clear, as on the way in (owner, 2026-12-16)
        if (edit.enhance && quad != null) out = CardLook.enhance(out).also { out.recycle() }
        if (circle || edit.oval) {
            // As CoverCrop cuts a cover: transparent outside the circle, or outside the oval that fills the cut
            val round = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(round)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            if (edit.oval) canvas.drawOval(0f, 0f, out.width.toFloat(), out.height.toFloat(), p)
            else canvas.drawCircle(out.width / 2f, out.height / 2f, minOf(out.width, out.height) / 2f, p)
            p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(out, 0f, 0f, p)
            out.recycle()
            out = round
        }
        return out
    }

    /** The most a cleaned stamp keeps on its long side, as the cut on the way in ([StampCrop]): cleaning sorts every pixel. */
    const val CLEAN_PX = 1200

    /** [bmp] cleaned as a stamp ([StampFind.clean]), at most [CLEAN_PX] on its long side; recycles [bmp]. */
    fun cleaned(bmp: Bitmap): Bitmap {
        val s = minOf(1f, CLEAN_PX.toFloat() / maxOf(bmp.width, bmp.height))
        val small = if (s < 1f) Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * s).toInt()), maxOf(1, (bmp.height * s).toInt()), true) else bmp
        val w = small.width; val h = small.height
        if (w <= 2 || h <= 2) return small.also { if (it !== bmp) bmp.recycle() }
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== bmp) small.recycle()
        bmp.recycle()
        return Bitmap.createBitmap(StampFind.clean(px, w, h), w, h, Bitmap.Config.ARGB_8888)
    }

    fun importCopy(context: Context, source: Uri, photoId: String, circle: Boolean = false, ekitagTitle: String? = null): String? =
        importCopy(context, ImageDecoder.createSource(context.contentResolver, source), photoId, circle, ekitagTitle)

    fun importSorted(
        context: Context, source: Uri, photoId: String, decide: (Bitmap) -> PhotoSort.Decision, ekitagTitle: String? = null,
        turnCard: ((Bitmap) -> Int)? = null,
    ): Saved? = importSorted(context, ImageDecoder.createSource(context.contentResolver, source), photoId, decide, ekitagTitle, turnCard)

    fun importCopy(context: Context, source: File, photoId: String): String? =
        importCopy(context, ImageDecoder.createSource(source), photoId)

    /**
     * A restored photo's copy from the backup's file, upright and resized as on the way in, under [name]
     * ([PhotoNames.restored]: an edit keeps its edit's name). Its content_uri, or null.
     */
    fun restoreCopy(context: Context, source: File, name: String): String? {
        val bmp = runCatching { decode(ImageDecoder.createSource(source), LONG_SIDE) }.getOrNull() ?: return null
        return write(context, name, bmp)
    }

    /** Deletes the app copy, if the photo has one. */
    fun delete(context: Context, uri: String) {
        if (isApp(uri)) file(context, uri).delete()
    }

    /** Deletes a photo's app copy and its kept original (#208). */
    fun delete(context: Context, uri: String, originalUri: String?) {
        delete(context, uri)
        originalUri?.let { delete(context, it) }
    }

    /** Writes a backup's original of [photoId] as its kept original, upright and resized as on the way in; its content_uri, or null. */
    fun importOriginal(context: Context, source: File, photoId: String): String? {
        val bmp = runCatching { decode(ImageDecoder.createSource(source), LONG_SIDE) }.getOrNull() ?: return null
        return write(context, PhotoNames.original(photoId), bmp)
    }

    /**
     * Writes [source] (a scanned card before its trim, already upright) as the kept original of [photoId], at most
     * [LONG_SIDE] px; it replaces one the import wrote. Its content_uri, or null.
     */
    fun importOriginal(context: Context, source: Uri, photoId: String): String? {
        val bmp = runCatching { decode(ImageDecoder.createSource(context.contentResolver, source), LONG_SIDE) }.getOrNull() ?: return null
        return write(context, PhotoNames.original(photoId), bmp)
    }

    /** A small bitmap of a picture in a backup being read (#209: the conflict screen); null if it can't be read. */
    fun thumbnail(file: File, px: Int): Bitmap? = runCatching { decode(ImageDecoder.createSource(file), px) }.getOrNull()

    /** A picture from the app's files at most [px] on its long side, for the edit screen; null if it can't be read. */
    fun load(context: Context, uri: String, px: Int): Bitmap? =
        if (!isApp(uri)) null else runCatching { decode(ImageDecoder.createSource(file(context, uri)), px) }.getOrNull()

    /** Scaled down so the long side is at most [px]; ImageDecoder applies the EXIF rotation. Software, so it can be compressed. */
    private fun decode(source: ImageDecoder.Source, px: Int): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val scale = px.toFloat() / maxOf(w, h)
        if (scale < 1f) decoder.setTargetSize(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()))
    }
}
