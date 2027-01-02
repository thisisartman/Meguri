package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.location.distanceM
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * How the map's items share a spot and how its groups open (owner, 2026-12-31, screenshots near Kawagoe station: a
 * group "3" stayed one circle at close zoom). Kawagoe's stamp and Ekitag stand at one point and its card 22 m away:
 * too far apart for the old same-point check, close enough to stay grouped through zoom 16. Now items within
 * [SPOT_M] of each other are drawn side by side around their spot, groups stop after [CLUSTER_MAX_ZOOM], and at close
 * zoom a group whose items all share one spot opens where it is when tapped, since zooming in would only spread the
 * same ring.
 */
object MapGroups {
    /** Groups form up to this zoom; from the next level every item is its own pin. At 16 a group still covered about 40 m. */
    const val CLUSTER_MAX_ZOOM = 15

    /** Items this close to a spot's first item are drawn around that spot (Kawagoe's card is 22 m from its station). */
    const val SPOT_M = 25.0

    data class Pt(val id: String, val lat: Double, val lng: Double)

    /** Where an item is drawn: at [lat], [lng], moved [dx], [dy] dp on screen. */
    data class Placed(val lat: Double, val lng: Double, val dx: Float, val dy: Float)

    sealed interface Tap {
        /** Glide in to this zoom, where the group splits. */
        data class Zoom(val zoom: Int) : Tap
        /** Show the group's items around it, without moving the map. */
        data object Open : Tap
    }

    fun metres(a: Pt, b: Pt): Double = distanceM(a.lat, a.lng, b.lat, b.lng)

    /**
     * Items sharing a spot: each spot starts at the first item not yet in one and takes the items within [SPOT_M] of
     * it, so a street of items a few metres apart becomes several spots rather than one long chain.
     */
    fun spots(points: List<Pt>): List<List<Pt>> {
        // Thousands of pins on a map: each item is only compared with items in its own and the eight cells around it.
        // A cell is wider than [SPOT_M] everywhere in Japan (up to about 46°N), so no item in reach is missed
        fun cell(p: Pt) = Math.floor(p.lat / CELL_LAT).toLong() to Math.floor(p.lng / CELL_LNG).toLong()
        val grid = HashMap<Pair<Long, Long>, MutableList<Int>>()
        points.forEachIndexed { i, p -> grid.getOrPut(cell(p)) { ArrayList() } += i }
        val taken = BooleanArray(points.size)
        val out = ArrayList<List<Pt>>()
        points.forEachIndexed { i, seed ->
            if (taken[i]) return@forEachIndexed
            taken[i] = true
            val (cy, cx) = cell(seed)
            val near = ArrayList<Int>()
            for (dy in -1L..1L) for (dx in -1L..1L) grid[(cy + dy) to (cx + dx)]?.let { near += it }
            val spot = arrayListOf(seed)
            near.sorted().forEach { j -> if (!taken[j] && metres(seed, points[j]) <= SPOT_M) { taken[j] = true; spot += points[j] } }
            out += spot
        }
        return out
    }

    private const val CELL_LAT = 0.00025
    private const val CELL_LNG = 0.00035

    /**
     * The ring items on one spot sit on (look C, owner 2026-12-31): 30 dp across the middle, so three sit 52 dp apart,
     * and wider for more so neighbours never come closer than [RING_GAP_DP], a finger's width. The old 24 dp ring put
     * three only 42 dp apart.
     */
    const val RING_DP = 30f
    const val RING_GAP_DP = 48f

    /**
     * Offsets in dp for [n] markers around one point: a ring of [radiusDp] for a few, wider for more, so neighbours
     * stay at least [minGapDp] apart. One marker stays on the point.
     */
    fun ring(n: Int, radiusDp: Float = RING_DP, minGapDp: Float = RING_GAP_DP): List<Pair<Float, Float>> {
        if (n <= 1) return List(n) { 0f to 0f }
        val r = maxOf(radiusDp.toDouble(), minGapDp / (2 * sin(PI / n)))
        return List(n) { i ->
            val a = 2 * PI * i / n - PI
            (r * cos(a)).toFloat() to (r * sin(a)).toFloat()
        }
    }

    /** Where each item is drawn: alone, where it is; sharing a spot, on a ring around the spot's middle. */
    fun spread(points: List<Pt>): Map<String, Placed> {
        val out = HashMap<String, Placed>()
        spots(points).forEach { spot ->
            if (spot.size == 1) { val p = spot[0]; out[p.id] = Placed(p.lat, p.lng, 0f, 0f); return@forEach }
            out += around(spot)
        }
        return out
    }

    /** [points] on one ring around their middle (a spot, or a group opened by a tap). */
    fun around(points: List<Pt>): Map<String, Placed> {
        val lat = points.sumOf { it.lat } / points.size
        val lng = points.sumOf { it.lng } / points.size
        return points.zip(ring(points.size)).associate { (p, o) -> p.id to Placed(lat, lng, o.first, o.second) }
    }

    /**
     * A tap on a group of [leaves] at [zoom]. At close zoom (the last level with groups) items all at one spot open
     * where they are, as zooming further would only spread the same ring; so does a group already at or past the zoom
     * where it splits ([expansionZoom], from the map). Otherwise the map glides in to that zoom, or two levels when it
     * is not known, never past the level where groups stop; zoomed out, a group at one spot glides in as it always did.
     */
    fun tapAction(leaves: List<Pt>, zoom: Double, expansionZoom: Int?): Tap {
        if (zoom >= CLUSTER_MAX_ZOOM && spots(leaves).size <= 1) return Tap.Open
        val target = expansionZoom ?: minOf((zoom + 2).toInt(), CLUSTER_MAX_ZOOM + 1)
        return if (target <= zoom) Tap.Open else Tap.Zoom(target)
    }

    /** An opened group stays open until the map is zoomed out a whole level from where it was opened. */
    fun keepOpen(openedAt: Double, zoom: Double): Boolean = zoom > openedAt - 1.0
}
