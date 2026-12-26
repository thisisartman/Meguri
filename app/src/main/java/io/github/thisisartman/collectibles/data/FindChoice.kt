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
     * True to put the photo on [latest]; false for a find of its own. A photo of another day starts its own find. A
     * photo with its time ([timed]) joins only when it was taken within [APART_MS] of that find: of its time, or of a
     * photo on it with a time (round 7 on the phone: card photos added to an item collected that morning went onto the
     * morning's find). So the same day can hold two finds, each at its own time, as a second visit does; a photo
     * taken on the visit itself (a retake, the place) still joins. A catch-up find (BULK, no time of its own) with no timed
     * photos takes timed photos of its day. A photo with only a day joins a find of that day; with no day ([at] null), the
     * latest find.
     */
    fun joins(
        latest: Acquisition?, latestPhotos: List<Photo>, at: Long?, timed: Boolean, type: ItemType?, kind: String,
        tz: TimeZone = TimeZone.getDefault(),
    ): Boolean {
        if (latest == null) return false
        if (at == null) return true
        val day = latest.acquiredAt?.let { TripReport.dayStart(it, tz) }
        if (day != null && day != TripReport.dayStart(at, tz)) return false
        if (!timed) return true
        val times = listOfNotNull(latest.acquiredAt?.takeIf { TripReport.hasTime(latest) }) + latestPhotos.mapNotNull { it.takenAt }
        if (times.isNotEmpty() && times.none { kotlin.math.abs(it - at) <= APART_MS }) return false
        // A second stamp or tag photo far from the one already there is a second find, even inside the visit's window
        if (isThing(type, kind) && latestPhotos.any { it.role == kind && it.takenAt != null && kotlin.math.abs(it.takenAt - at) > APART_MS }) return false
        return true
    }

    /** A find of its own: at [at] when given, else now; with a time from the photo it is not a catch-up. */
    fun newFind(id: String, itemId: String, at: Long?, timed: Boolean, now: Long): Acquisition =
        Acquisition(id = id, itemId = itemId, acquiredAt = at ?: now, via = if (timed && at != null) Via.MANUAL else Via.BULK, createdAt = now)
}
