package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.location.distanceM

/** Something near a stop on the route, and whether it counts towards "to collect" on this trip. */
data class TripThing(val row: ItemRow, val meters: Double, val counts: Boolean)

/** One stop of the trip, a station the train passes or a place on a road part, with what is near it. */
data class TripStop(
    /** A station's item id, or [roadId] for a place on a road part. */
    val stationId: String,
    /** The line the train is on here; null on a road part. */
    val lineId: String?,
    /** The line you change to here, when this is a change of train. */
    val changeTo: String?,
    val getOff: Boolean,
    val things: List<TripThing>,
    /** Where you get on or off: what is near it counts, and the Nearby map shows it while the trip runs. */
    val atStop: Boolean = getOff,
    /** A road stop's own name (a station's comes from its item). */
    val label: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    /** Reached by road rather than by train. */
    val road: Boolean = false,
    /** On a road part: what is near the road between this stop and the next, to stop at if you like. */
    val along: List<TripThing> = emptyList(),
    /** Where one part ends and the next begins, train to car or car to train. */
    val change: Boolean = false,
)

data class TripPlan(
    val stops: List<TripStop>,
    /** The whole route to draw: stations in order for a train part, the road shape for a road part. */
    val path: List<Pair<Double, Double>> = emptyList(),
) {
    val toCollect: Int get() = stops.sumOf { s -> s.things.count { it.counts } }
    val itemIds: List<String> get() = stops.flatMap { s -> s.things.map { it.row.item.id } + s.along.map { it.row.item.id } }
    val countedIds: List<String> get() = stops.flatMap { s -> s.things.filter { it.counts }.map { it.row.item.id } }
    /** Everything within the radius of where you get on and off, collected or not: the Nearby map during the trip. */
    val atStopIds: Set<String> get() = stops.filter { it.atStop }.flatMap { s -> s.things.map { it.row.item.id } + s.stationId }.toSet()
    /** Ticked to start with: the last stop, and every change between train and road (owner, 2026-12-08). */
    val defaultOff: Set<String> get() = (stops.filter { it.change }.map { it.stationId } + listOfNotNull(stops.lastOrNull()?.stationId)).toSet()
    /** Every stop with a place, for Trip mode's "get off next"; [name] gives a station's name. */
    fun stopPoints(name: (String) -> String?): List<StopPoint> = stops.mapNotNull { s ->
        val la = s.lat ?: return@mapNotNull null
        val ln = s.lng ?: return@mapNotNull null
        StopPoint(s.stationId, s.label ?: name(s.stationId) ?: s.stationId, la, ln)
    }
}

/**
 * The rules for what a trip lists and counts (#46; owner's answers 2026-11-06, 11-07, 2026-12-08 and 12-09):
 * - the list shows what is near **any** station the train passes and any place a road part stops at, to help decide
 *   where to get off; on a road part, what is near the road between stops is listed too, to stop at if you like;
 * - near means within [radiusM], picked on the Trip page (500 m to 5 km, 2 km by default);
 * - only what is near a stop counts: where you get on, and where you get off (ticked). Something between stations
 *   cannot be collected from the train (owner, 2026-12-09);
 * - each thing is listed once, at the stop nearest to it.
 */
object TripRules {
    const val RADIUS_M = 2_000.0
    /** The radius choices on the Trip page (owner, 2026-12-09). */
    val RADII = listOf(500.0, 1_000.0, 2_000.0, 3_000.0, 5_000.0)
    /** The end of one part and the start of the next this close are one place, where you change. */
    const val CHANGE_M = 600.0

    /** A saved radius as one of [RADII]: the nearest, so an odd value from an older plan still reads. */
    fun snapRadius(m: Double): Double = RADII.minBy { kotlin.math.abs(it - m) }

    fun isStationStamp(t: ItemType) = t == ItemType.EKI_STAMP || t == ItemType.EKITAG

    /** A train-only trip along [legs]; [boarding], when given, counts as a stop. */
    fun plan(legs: List<Leg>, rows: List<ItemRow>, getOff: Set<String>, radiusM: Double = RADIUS_M, boarding: String? = null): TripPlan {
        if (legs.passed().isEmpty()) return TripPlan(emptyList())
        val ends = legs.first().stations.first() to legs.last().stations.last()
        return planTrip(listOf(TripPart.Rail(ends.first, ends.second)), { legs }, rows, getOff, radiusM, boardingCounts = boarding != null)
            ?: TripPlan(emptyList())
    }

    private class Spec(
        val id: String, val lineId: String?, val changeTo: String?, val lat: Double?, val lng: Double?,
        val label: String?, val road: Boolean, val part: Int, var change: Boolean = false,
    )

    /**
     * The whole trip, every part in order. [legsFor] gives a train part's lines (null when there is no route). Null
     * while a part is incomplete or has no route. The first stop is where you get on and counts when [boardingCounts].
     */
    fun planTrip(
        parts: List<TripPart>, legsFor: (TripPart.Rail) -> List<Leg>?, rows: List<ItemRow>, getOff: Set<String>,
        radiusM: Double = RADIUS_M, boardingCounts: Boolean = true,
    ): TripPlan? {
        if (parts.isEmpty() || parts.any { !it.complete }) return null
        val byId = rows.associateBy { it.item.id }
        val specs = mutableListOf<Spec>()
        val path = mutableListOf<Pair<Double, Double>>()
        // A road part's shape, thinned, with the range of its stops in [specs] and the box it lies in
        val roads = mutableListOf<Road>()
        fun add(s: Spec) {
            val prev = specs.lastOrNull()
            // The next part starts where the last ended: one stop, the change
            if (prev != null && prev.part != s.part) {
                val same = prev.id == s.id || (prev.lat != null && prev.lng != null && s.lat != null && s.lng != null &&
                    distanceM(prev.lat, prev.lng, s.lat, s.lng) <= CHANGE_M)
                prev.change = true
                if (same) return
            }
            specs += s
        }
        for ((pi, part) in parts.withIndex()) when (part) {
            is TripPart.Rail -> {
                val legs = legsFor(part)?.takeIf { it.passed().isNotEmpty() } ?: return null
                val changes = buildMap { legs.zipWithNext().forEach { (a, b) -> put(a.stations.last(), b.lineId) } }
                legs.passed().forEach { (id, line) ->
                    val i = byId[id]?.item
                    add(Spec(id, line, changes[id], i?.lat, i?.lng, null, false, pi))
                    if (i?.lat != null && i.lng != null) path += i.lat to i.lng
                }
            }
            is TripPart.Road -> {
                val first = specs.size
                part.points.forEach { p -> add(Spec(p.id, null, null, p.lat, p.lng, p.name, true, pi)) }
                val shape = part.shape.ifEmpty { part.points.map { it.lat to it.lng } }
                path += shape
                roads += Road(thin(shape), maxOf(0, first - 1), specs.size, radiusM)
            }
        }
        if (specs.isEmpty()) return null
        val onRoute = specs.map { it.id }.toSet()
        val placed = specs.filter { it.lat != null && it.lng != null }
        val near = HashMap<String, MutableList<Pair<ItemRow, Double>>>()
        val along = HashMap<String, MutableList<Pair<ItemRow, Double>>>()
        for (r in rows) {
            val lat = r.item.lat ?: continue
            val lng = r.item.lng ?: continue
            // A station on the route is listed at its own stop, whatever else is nearer
            if (r.item.id in onRoute) { near.getOrPut(r.item.id) { mutableListOf() } += r to 0.0; continue }
            val best = placed.minByOrNull { distanceM(it.lat!!, it.lng!!, lat, lng) }
            val bestM = best?.let { distanceM(it.lat!!, it.lng!!, lat, lng) }
            if (best != null && bestM!! <= radiusM) { near.getOrPut(best.id) { mutableListOf() } += r to bestM; continue }
            // Near the road between stops: listed after the stop before it, to stop at if you like
            for (road in roads) {
                // Most things are nowhere near a given road: a box check first (a 150 km drive is ~1000 stretches)
                if (!road.covers(lat, lng)) continue
                val (shape, from, until) = Triple(road.shape, road.from, road.until)
                val (m, at) = toPath(shape, lat, lng, radiusM) ?: continue
                val stopsHere = specs.subList(from, until).filter { it.lat != null }
                val before = stopsHere.lastOrNull { s -> nearestIndex(shape, s.lat!!, s.lng!!) <= at } ?: stopsHere.firstOrNull() ?: continue
                along.getOrPut(before.id) { mutableListOf() } += r to m
                break
            }
        }
        val firstId = specs.first().id
        val stops = specs.map { s ->
            val off = s.id in getOff
            val stop = off || (boardingCounts && s.id == firstId)
            TripStop(
                stationId = s.id, lineId = s.lineId, changeTo = s.changeTo, getOff = off,
                things = near[s.id].orEmpty().sortedBy { it.second }.map { (r, m) -> TripThing(r, m, counts = !r.collected && stop) },
                atStop = stop, label = s.label, lat = s.lat, lng = s.lng, road = s.road,
                along = along[s.id].orEmpty().sortedBy { it.second }.map { (r, m) -> TripThing(r, m, counts = false) },
                change = s.change,
            )
        }
        return TripPlan(stops, path)
    }

    /** A road part for [planTrip]: its thinned shape, its stops' range, and its box widened by the radius. */
    private class Road(val shape: List<Pair<Double, Double>>, val from: Int, val until: Int, radiusM: Double) {
        private val dLat = radiusM / 111_320.0
        private val minLat = shape.minOf { it.first } - dLat
        private val maxLat = shape.maxOf { it.first } + dLat
        private val dLng = dLat / Math.cos(Math.toRadians(maxOf(kotlin.math.abs(minLat), kotlin.math.abs(maxLat)).coerceAtMost(85.0)))
        private val minLng = shape.minOf { it.second } - dLng
        private val maxLng = shape.maxOf { it.second } + dLng
        fun covers(lat: Double, lng: Double) = lat in minLat..maxLat && lng in minLng..maxLng
    }

    /** Points of a road shape about 150 m apart or more: enough to tell what is near the road, far fewer to check. */
    private fun thin(shape: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        if (shape.size <= 2) return shape
        val out = mutableListOf(shape.first())
        for (p in shape.drop(1)) if (distanceM(out.last().first, out.last().second, p.first, p.second) >= 150) out += p
        if (out.last() != shape.last()) out += shape.last()
        return out
    }

    private fun nearestIndex(shape: List<Pair<Double, Double>>, lat: Double, lng: Double): Int =
        shape.indices.minByOrNull { distanceM(shape[it].first, shape[it].second, lat, lng) } ?: 0

    /** How far a place is from a road shape, and the shape point it is nearest, when within [maxM]. */
    private fun toPath(shape: List<Pair<Double, Double>>, lat: Double, lng: Double, maxM: Double): Pair<Double, Int>? {
        if (shape.isEmpty()) return null
        if (shape.size == 1) return distanceM(shape[0].first, shape[0].second, lat, lng).takeIf { it <= maxM }?.let { it to 0 }
        var best = Double.MAX_VALUE
        var at = -1
        for (i in 0 until shape.size - 1) {
            val m = toSegment(lat, lng, shape[i], shape[i + 1])
            if (m < best) { best = m; at = i }
        }
        return if (at >= 0 && best <= maxM) best to at else null
    }

    /** Distance from a place to a short stretch of road, on a flat local projection (fine at a few km). */
    private fun toSegment(lat: Double, lng: Double, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val k = Math.cos(Math.toRadians(lat))
        val ax = (a.second - lng) * k; val ay = a.first - lat
        val bx = (b.second - lng) * k; val by = b.first - lat
        val dx = bx - ax; val dy = by - ay
        val len = dx * dx + dy * dy
        val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
        val px = ax + t * dx; val py = ay + t * dy
        return Math.sqrt(px * px + py * py) * 111_320.0
    }
}
