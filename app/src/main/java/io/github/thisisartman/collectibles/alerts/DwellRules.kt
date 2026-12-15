package io.github.thisisartman.collectibles.alerts

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.location.distanceM
import java.util.Calendar
import java.util.TimeZone

/**
 * After two minutes at a station, ask to collect what is still there (board 11, owner 2026-12-14). Stations only for
 * now: a station's stamp and its Ekitag. Pure rules, so they can be tested; [AlertHandler] applies them.
 */
object DwellRules {
    /** How long you stay inside a station's alert distance before the question. */
    const val DWELL_MS = 2 * 60_000L

    val STATION_TYPES = setOf(ItemType.EKI_STAMP, ItemType.EKITAG)

    /** A thing still to get at a station, as the rules need it. */
    data class Spot(val id: String, val type: ItemType, val lat: Double, val lng: Double)

    /**
     * Trip mode sends a position every few seconds and has no geofence to say "still here": this remembers when you
     * came within each station item's distance, forgets an item once you leave it, and returns the items you have
     * been inside for [DWELL_MS] or more.
     */
    class Tracker {
        private val since = mutableMapOf<String, Long>()

        fun update(insideIds: Set<String>, nowMs: Long): Set<String> {
            since.keys.retainAll(insideIds)
            insideIds.forEach { since.putIfAbsent(it, nowMs) }
            return since.filterValues { nowMs - it >= DWELL_MS }.keys
        }

        /** Whether a station's two minutes are still running: Trip mode then asks for positions more often. */
        fun waiting(nowMs: Long): Boolean = since.values.any { nowMs - it < DWELL_MS }
    }

    /** Trip mode's longest gap between positions while a station's two minutes run (else up to two minutes more). */
    const val CHECK_MS = 30_000L

    /**
     * The station's things around [anchor]: its stamp and Ekitag still to get, within [EKITAG_AT_STATION_M] (an Ekitag
     * and its station's stamp are separate items with their own places, #138).
     */
    fun atStation(anchor: Spot, spots: List<Spot>): List<Spot> =
        spots.filter { it.type in STATION_TYPES && (it.id == anchor.id || distanceM(anchor.lat, anchor.lng, it.lat, it.lng) <= EKITAG_AT_STATION_M) }

    /** The one the notification is named after and opens: the station stamp if there is one, else the first. */
    fun lead(group: List<Spot>): Spot? = group.firstOrNull { it.type == ItemType.EKI_STAMP } ?: group.firstOrNull()

    /** What is still there, Ekitag first then the stamp, as on board 11 ("Ekitag & Stamp"). */
    fun kinds(group: List<Spot>): List<ItemType> = listOf(ItemType.EKITAG, ItemType.EKI_STAMP).filter { k -> group.any { it.type == k } }

    /** Faster than this between two positions is riding or driving, not standing at a station (18 km/h). */
    const val FAST_MPS = 5.0

    /** How far off a position may be when it does not say (indoors at a station, 20 m is usual). */
    const val UNKNOWN_ACCURACY_M = 20.0

    /**
     * Moving fast between two positions. Each position may be off by its accuracy, so only the distance beyond both is
     * counted: a position that jumps 40 m inside a station is not a train. Positions under 5 s apart say nothing.
     */
    fun fast(lat0: Double, lng0: Double, t0: Long, lat1: Double, lng1: Double, t1: Long, acc0: Float? = null, acc1: Float? = null): Boolean {
        val dt = (t1 - t0) / 1000.0
        if (dt < 5.0) return false
        val slack = (acc0?.toDouble() ?: UNKNOWN_ACCURACY_M) + (acc1?.toDouble() ?: UNKNOWN_ACCURACY_M)
        return (distanceM(lat0, lng0, lat1, lng1) - slack) / dt > FAST_MPS
    }

    /** Today, where the phone is, as a key: the question comes once a day per station. */
    fun dayKey(nowMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** Asked already today if any of the station's things was asked about today. */
    fun askedToday(group: List<Spot>, asked: Map<String, String>, today: String): Boolean = group.any { asked[it.id] == today }
}
