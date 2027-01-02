package io.github.thisisartman.collectibles.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Where and when a shared photo was taken (#80), from its EXIF. Apps that share the file itself keep its position.
 * A gallery that shares a MediaStore address hides the position unless Meguri may see the original, which needs photo
 * access and "photo locations" together (a share grant alone is refused, tested 2026-11-08); such a photo is marked
 * [SharedPhoto.placeHidden] so the screen can offer to allow it.
 */
object SharedPhotoReader {
    private val EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    /** What Meguri asks for to see where gallery photos were taken. */
    fun placePermissions(): Array<String> = arrayOf(
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )

    private fun maySeeOriginals(context: Context) =
        placePermissions().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun read(context: Context, uri: Uri): SharedPhoto {
        val cr = context.contentResolver
        var (lat, lng, taken) = exif(cr, uri) ?: Triple(null, null, null)
        val fromGallery = uri.authority == MediaStore.AUTHORITY
        if (lat == null && fromGallery && maySeeOriginals(context)) {
            exif(cr, MediaStore.setRequireOriginal(uri))?.let { (a, b, t) -> lat = a; lng = b; if (taken == null) taken = t }
        }
        if (taken == null) taken = storeTime(cr, uri)
        // Some apps write 0,0 for "no position"; a GPS block emptied by the gallery reads as NaN (S23 + Google Photos, 2026-11-08)
        if ((lat == 0.0 && lng == 0.0) || lat?.isFinite() == false || lng?.isFinite() == false) { lat = null; lng = null }
        return SharedPhoto(uri.toString(), lat, lng, taken, placeHidden = lat == null && fromGallery && !maySeeOriginals(context))
    }

    /**
     * When a picture was taken, as [read] dates a find: EXIF DateTimeOriginal first, then the gallery's date taken, then a
     * time in its name. A photo's own date comes from here too (second Poco pass, 2027-01-02: a picked photo kept the
     * gallery's date, which for a file without an EXIF offset is the file's time, so its square said 2 Jan for a find of
     * 20 Dec). Null when none is known.
     */
    fun takenAt(context: Context, uri: Uri): Long? {
        val cr = context.contentResolver
        return firstTime(exif(cr, uri)?.third) { storeTime(cr, uri) }
    }

    /** [exif]'s time when there is one, else [store]'s (the gallery's date taken, else the name's). Pure, for tests. */
    fun firstTime(exif: Long?, store: () -> Long?): Long? = exif ?: store()

    /** The gallery's date taken, else the time in the file's name (a screenshot: PNG, no EXIF, Poco check of addphotos4). */
    private fun storeTime(cr: ContentResolver, uri: Uri): Long? = runCatching {
        cr.query(uri, arrayOf(MediaStore.Images.Media.DATE_TAKEN, MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (!c.moveToFirst()) null
                else storeOrName(if (!c.isNull(0)) c.getLong(0) else null, c.getString(1))
            }
    }.getOrNull()

    /** The gallery's date taken when it has one (above 0), else the time in [name]. Pure, for tests. */
    fun storeOrName(dateTaken: Long?, name: String?): Long? = dateTaken?.takeIf { it > 0 } ?: nameMillis(name)

    private fun exif(cr: ContentResolver, uri: Uri): Triple<Double?, Double?, Long?>? = runCatching {
        cr.openInputStream(uri)?.use { s ->
            val exif = ExifInterface(s)
            val ll = FloatArray(2)
            @Suppress("DEPRECATION")
            val has = exif.getLatLong(ll)
            Triple(
                if (has) ll[0].toDouble() else null, if (has) ll[1].toDouble() else null,
                exifMillis(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL), exif.getAttribute("OffsetTimeOriginal")),
            )
        }
    }.onFailure { android.util.Log.w("Share", "Could not read $uri: $it") }.getOrNull()

    // "Screenshot_20261222-094412", "Screenshot_2026-12-22-09-44-12", "IMG_20261222_094412": a date and time in a name
    private val NAME_TIME = Regex("(20\\d{2})[-_.]?(\\d{2})[-_.]?(\\d{2})[-_ T]?(\\d{2})[-_.:]?(\\d{2})[-_.:]?(\\d{2})")

    /**
     * The time in a file's name, read in [zone]; a Pixel's PXL_ name is in UTC. Null when the name has none or it is not
     * a real time.
     */
    fun nameMillis(name: String?, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val n = name ?: return null
        val m = NAME_TIME.find(n) ?: return null
        val (y, mo, d, h, mi, s) = m.destructured
        val local = runCatching { LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt()) }.getOrNull() ?: return null
        val z = if (n.startsWith("PXL_"))ZoneOffset.UTC else zone
        return local.atZone(z).toInstant().toEpochMilli()
    }

    /** EXIF's "2026:11:07 14:03:22" with its offset ("+09:00") when there is one, else read in [zone]. Null if unreadable. */
    fun exifMillis(dateTime: String?, offset: String?, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val local = runCatching { LocalDateTime.parse(dateTime?.trim() ?: return null, EXIF_TIME) }.getOrNull() ?: return null
        val off = offset?.trim()?.let { runCatching { ZoneOffset.of(it) }.getOrNull() }
        return if (off != null) local.toInstant(off).toEpochMilli() else local.atZone(zone).toInstant().toEpochMilli()
    }
}
