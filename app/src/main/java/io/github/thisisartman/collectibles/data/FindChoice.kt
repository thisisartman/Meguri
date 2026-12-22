package io.github.thisisartman.collectibles.data

import java.util.TimeZone

/**
 * Which find a photo of something already collected goes on (owner, 2026-12-22, Tokamachi): the item's latest find,
 * or a find of its own. A photo with a time ([timed]: when it was taken, from the photo) keeps that time, and is not a
 * catch-up. A catch-up has no time (Collection check, a notebook page with no date): BULK, shown by its day only.
 */
object FindChoice {
    /** Two photos of one stamp or tag this far apart are two finds: you came back for it, as at Tokamachi. */
    const val APART_MS = 30 * 60_000L

    /** The photo kind that is the thing itself: a stamp's stamp, a tag's screenshot. */
    fun isThing(type: ItemType?, kind: String): Boolean = when (type) {
        ItemType.EKI_STAMP -> kind == PhotoKind.STAMP
        ItemType.EKITAG -> kind == PhotoKind.EKITAG
        else -> false
    }

    /**
     * True to put the photo on [latest]; false for a find of its own. A photo of another day starts its own find; so
     * does a second stamp or tag photo taken more than [APART_MS] from the one already on that find. A photo with no
     * day ([at] null) joins the latest find.
     */
    fun joins(
        latest: Acquisition?, latestPhotos: List<Photo>, at: Long?, timed: Boolean, type: ItemType?, kind: String,
        tz: TimeZone = TimeZone.getDefault(),
    ): Boolean {
        if (latest == null) return false
        if (at == null) return true
        val day = latest.acquiredAt?.let { TripReport.dayStart(it, tz) }
        if (day != null && day != TripReport.dayStart(at, tz)) return false
        if (timed && isThing(type, kind) && latestPhotos.any { it.role == kind && it.takenAt != null && kotlin.math.abs(it.takenAt - at) > APART_MS }) return false
        return true
    }

    /** A find of its own: at [at] when given, else now; with a time from the photo it is not a catch-up. */
    fun newFind(id: String, itemId: String, at: Long?, timed: Boolean, now: Long): Acquisition =
        Acquisition(id = id, itemId = itemId, acquiredAt = at ?: now, via = if (timed && at != null) Via.MANUAL else Via.BULK, createdAt = now)
}
