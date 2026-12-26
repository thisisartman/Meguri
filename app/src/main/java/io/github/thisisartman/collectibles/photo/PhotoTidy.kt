package io.github.thisisartman.collectibles.photo

import android.graphics.Bitmap
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.MapsLink

/**
 * The sums behind tidying the photos already in the book (owner, 2026-12-16, on their backup): an Ekitag screenshot
 * filed on a station stamp moves to an Ekitag of its own, unless it is a copy of an Ekitag picture already there;
 * a photo kept as Other is sorted by what it shows. Pure, for tests, but for [thumb].
 */
object PhotoTidy {
    /** Where the pass is marked done; a restore clears it, so the restored book is tidied on the next start. */
    const val PREFS = "photo_passes"
    const val DONE = "photo_tidy_1"

    /** Thumbnails this close are the same picture whatever station (the owner's Ueno screenshot and its tag: 0.5). */
    const val SAME_ANYWHERE = 3f

    /**
     * Thumbnails this close are the same picture at one station (Yoshida 7.0, Urasa 5.3 on the owner's book); two
     * different Ekitags came no closer than 7.9, and those were at different stations.
     */
    const val SAME_AT_STATION = 10f

    const val SIDE = 16

    /** A 16 by 16 grey thumbnail with its mean taken out, so brightness doesn't count. */
    fun thumbOf(grey: IntArray): FloatArray {
        val mean = grey.average().toFloat()
        return FloatArray(grey.size) { grey[it] - mean }
    }

    fun thumb(bmp: Bitmap): FloatArray {
        val s = Bitmap.createScaledBitmap(bmp, SIDE, SIDE, true)
        val px = IntArray(SIDE * SIDE).also { s.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        if (s !== bmp) s.recycle()
        return thumbOf(IntArray(px.size) { i -> val p = px[i]; (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000 })
    }

    /** Mean difference of two thumbnails, 0 to 255. */
    fun diff(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return Float.MAX_VALUE
        var s = 0f
        for (i in a.indices) s += kotlin.math.abs(a[i] - b[i])
        return s / a.size
    }

    /** Whether a screenshot on a stamp is a copy of an Ekitag picture [d] away, at the same station or not. */
    fun isCopy(d: Float, sameStation: Boolean) = d < SAME_ANYWHERE || (sameStation && d < SAME_AT_STATION)

    /** Whether an Ekitag and a station stamp are of one station: the same Japanese name, or the same name read out. */
    fun sameStation(tag: Item, station: Item): Boolean {
        if (tag.nameJa.isNotBlank() && MapsLink.stationKey(tag.nameJa) == MapsLink.stationKey(station.nameJa)) return true
        val a = tag.nameRomaji?.takeIf { it.isNotBlank() } ?: return false
        val b = station.nameRomaji?.takeIf { it.isNotBlank() } ?: return false
        return MapsLink.stationKey(a) == MapsLink.stationKey(b)
    }
}
