package io.github.thisisartman.collectibles.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Today's planned route: the two ends, local lines or not, where you get off, and the stations in order (for Trip
 * mode's "get off next"). A trip lasts one day and routes are not saved (owner, #46, 2026-11-06), so the plan
 * forgets itself at the end of the day it was made. Kept in preferences so it survives the app being stopped.
 */
data class SavedTrip(
    val from: String,
    val to: String,
    val localOnly: Boolean,
    val getOff: Set<String>,
    val stations: List<String>,
    val untilMs: Long,
    /** How far from a stop counts as near, from the Trip page (owner, 2026-12-09). */
    val radiusM: Double = TripRules.RADIUS_M,
    /**
     * The trip's parts by train and by road (owner, 2026-12-09). Empty for a plan saved before them: one train part
     * from [from] to [to]. With parts, [from] and [to] are the first and last stops (a road stop is a [roadId]).
     */
    val parts: List<TripPart> = emptyList(),
    /** Every stop in order with its name and place, for Trip mode's "get off next" on a road part as on a line. */
    val stopPoints: List<StopPoint> = emptyList(),
) {
    /** The parts, or the one train part a plan from before parts was. */
    val allParts: List<TripPart> get() = parts.ifEmpty { listOf(TripPart.Rail(from, to, localOnly)) }

    /** A stop's name as saved: the report and the notification name road stops by it. */
    fun nameOf(id: String): String? = stopPoints.firstOrNull { it.id == id }?.name
}

@Singleton
class TripStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
    /** The route Trip mode ran with, by day (#276): kept apart from today's plan, which forgets itself at midnight. */
    private val runs = context.getSharedPreferences("trip_runs", Context.MODE_PRIVATE)
    private val _trip = MutableStateFlow(read())
    val trip: StateFlow<SavedTrip?> = _trip.asStateFlow()

    /** Today's plan, or null; an old day's plan is cleared on the way. */
    fun current(nowMs: Long = System.currentTimeMillis()): SavedTrip? {
        val t = _trip.value ?: read()
        if (t != null && nowMs > t.untilMs) { clear(); return null }
        return t
    }

    fun save(t: SavedTrip) {
        prefs.edit()
            .putString(K_FROM, t.from).putString(K_TO, t.to).putBoolean(K_LOCAL, t.localOnly)
            .putString(K_OFF, t.getOff.joinToString(SEP)).putString(K_STATIONS, t.stations.joinToString(SEP))
            .putLong(K_UNTIL, t.untilMs).putFloat(K_RADIUS, t.radiusM.toFloat())
            .putString(K_PARTS, TripParts.encode(t.parts))
            .putString(K_POINTS, t.stopPoints.joinToString(ROW) { listOf(it.id, it.name.replace(SEP, " ").replace(ROW, " "), it.lat, it.lng).joinToString(SEP) })
            .apply()
        _trip.value = t
    }

    /**
     * Trip mode started with [t] (#276, owner 2026-11-30: the report names a route only for a trip that ran). The last
     * route started on a day wins; the newest 120 days are kept.
     */
    fun markRan(t: SavedTrip, nowMs: Long = System.currentTimeMillis()) {
        val day = TripReport.dayStart(nowMs)
        // A road stop is no item, so its name is kept ("=" before it) for the report to show
        fun end(id: String) = if (isRoadId(id)) "=" + (t.nameOf(id) ?: id) else id
        val e = runs.edit().putString(day.toString(), end(t.from) + SEP + end(t.to))
        runs.all.keys.mapNotNull { it.toLongOrNull() }.sortedDescending().drop(119).filter { it != day }.forEach { e.remove(it.toString()) }
        e.apply()
    }

    /** The two ends of the route Trip mode ran with on the day starting at [dayStart], if it ran that day: an item id, or "=" and a road stop's name. */
    fun ranOn(dayStart: Long): Pair<String, String>? =
        runs.getString(dayStart.toString(), null)?.split(SEP)?.takeIf { it.size == 2 }?.let { it[0] to it[1] }

    fun clear() {
        prefs.edit().clear().apply()
        _trip.value = null
    }

    private fun read(): SavedTrip? {
        val from = prefs.getString(K_FROM, null) ?: return null
        val to = prefs.getString(K_TO, null) ?: return null
        val until = prefs.getLong(K_UNTIL, 0L)
        if (System.currentTimeMillis() > until) return null
        fun list(k: String) = prefs.getString(k, "").orEmpty().split(SEP).filter { it.isNotEmpty() }
        val radius = TripRules.snapRadius(prefs.getFloat(K_RADIUS, TripRules.RADIUS_M.toFloat()).toDouble())
        val points = prefs.getString(K_POINTS, "").orEmpty().split(ROW).filter { it.isNotEmpty() }.mapNotNull { r ->
            val f = r.split(SEP)
            val la = f.getOrNull(2)?.toDoubleOrNull() ?: return@mapNotNull null
            val ln = f.getOrNull(3)?.toDoubleOrNull() ?: return@mapNotNull null
            StopPoint(f[0], f.getOrElse(1) { f[0] }, la, ln)
        }
        return SavedTrip(
            from, to, prefs.getBoolean(K_LOCAL, false), list(K_OFF).toSet(), list(K_STATIONS), until, radius,
            TripParts.decode(prefs.getString(K_PARTS, null)), points,
        )
    }

    private companion object {
        const val SEP = "\u001f"
        const val ROW = "\u001e"
        const val K_PARTS = "parts"; const val K_POINTS = "stop_points"
        const val K_FROM = "from"; const val K_TO = "to"; const val K_LOCAL = "local_only"
        const val K_OFF = "get_off"; const val K_STATIONS = "stations"; const val K_UNTIL = "until"; const val K_RADIUS = "radius_m"
    }
}

/**
 * Where to get off next, for Trip mode's notification: the first stop you get off at, from the passed station
 * nearest to you onwards. [positions] are the route's stations in order with their places.
 */
fun nextGetOff(positions: List<Triple<String, Double, Double>>, getOff: Set<String>, lat: Double, lng: Double): Pair<String, Double>? {
    if (positions.isEmpty()) return null
    val nearest = positions.indices.minBy { i -> io.github.thisisartman.collectibles.location.distanceM(lat, lng, positions[i].second, positions[i].third) }
    val next = (nearest until positions.size).firstOrNull { positions[it].first in getOff } ?: return null
    val p = positions[next]
    return p.first to io.github.thisisartman.collectibles.location.distanceM(lat, lng, p.second, p.third)
}
