package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Owner, 2026-12-31 (screenshots near Kawagoe station): a group "3" stayed one circle at close zoom. Items a few metres
 * apart now spread around their spot, and a group whose items all share one spot opens where it is instead of zooming.
 */
class MapGroupsTest {
    // Kawagoe station's stamp and Ekitag (one spot) and the B001 card at the tourist office, about 22 m away
    private val stamp = MapGroups.Pt("stamp", 35.906990, 139.482954)
    private val tag = MapGroups.Pt("tag", 35.906990, 139.482954)
    private val card = MapGroups.Pt("card", 35.907118, 139.483143)
    // Hon-Kawagoe's card, about 800 m away
    private val far = MapGroups.Pt("far", 35.914445, 139.48168)

    @Test fun `items a few metres apart share a spot, an item far off does not`() {
        val spots = MapGroups.spots(listOf(stamp, tag, card, far))
        assertEquals(setOf(setOf("stamp", "tag", "card"), setOf("far")), spots.map { s -> s.map { it.id }.toSet() }.toSet())
    }

    @Test fun `an item alone is drawn where it is`() {
        val off = MapGroups.spread(listOf(stamp, far))
        assertEquals(MapGroups.Placed(stamp.lat, stamp.lng, 0f, 0f), off["stamp"])
        assertEquals(MapGroups.Placed(far.lat, far.lng, 0f, 0f), off["far"])
    }

    @Test fun `items sharing a spot sit a finger apart, none on top of another`() {
        val off = MapGroups.spread(listOf(stamp, tag, card))
        assertEquals(3, off.size)
        // All drawn around one centre, so the few metres between them add nothing to the ring
        assertEquals(1, off.values.map { it.lat to it.lng }.distinct().size)
        val pts = off.values.toList()
        for (i in pts.indices) for (j in i + 1 until pts.size) {
            val d = hypot(pts[i].dx - pts[j].dx, pts[i].dy - pts[j].dy)
            assertTrue("items $i and $j only $d dp apart", d >= 48f - 0.01f)
        }
    }

    @Test fun `three on one spot sit on the mockup ring, 52 dp apart`() {
        // Look C (owner, 2026-12-31): ring 30 dp, neighbours 52 dp; the old 24 dp ring gave 42 dp
        val ring = MapGroups.ring(3)
        ring.forEach { (x, y) -> assertEquals(30f, hypot(x, y), 0.01f) }
        assertEquals(52f, hypot(ring[0].first - ring[1].first, ring[0].second - ring[1].second), 0.1f)
    }

    @Test fun `neighbours on a ring stay at least 48 dp apart, however many`() {
        for (n in 2..20) {
            val ring = MapGroups.ring(n)
            assertEquals(n, ring.size)
            for (i in ring.indices) for (j in i + 1 until ring.size) {
                val d = hypot(ring[i].first - ring[j].first, ring[i].second - ring[j].second)
                assertTrue("$n on a ring: $i and $j only $d dp apart", d >= MapGroups.RING_GAP_DP - 0.01f)
            }
        }
        assertEquals(listOf(0f to 0f), MapGroups.ring(1))
    }

    @Test fun `a group opened by a tap uses the same ring`() {
        val pts = MapGroups.around(listOf(stamp, tag, card, far)).values.toList()
        for (i in pts.indices) for (j in i + 1 until pts.size) {
            assertTrue(hypot(pts[i].dx - pts[j].dx, pts[i].dy - pts[j].dy) >= 48f - 0.01f)
        }
    }

    @Test fun `a chain of items is not one huge spot`() {
        // Twenty items 15 m apart along a street: each spot stays within the spot's reach of its first item
        val street = (0 until 20).map { MapGroups.Pt("s$it", 35.9, 139.48 + it * 0.000166) }
        val spots = MapGroups.spots(street)
        assertTrue(spots.size > 1)
        spots.forEach { s -> s.forEach { p -> assertTrue(MapGroups.metres(s.first(), p) <= MapGroups.SPOT_M) } }
    }

    @Test fun `thousands of pins are sorted into spots quickly, every pin once`() {
        val many = (0 until 6000).map { MapGroups.Pt("m$it", 35.0 + (it % 80) * 0.0002, 139.0 + (it / 80) * 0.0002) }
        val t = System.nanoTime()
        val spots = MapGroups.spots(many)
        val ms = (System.nanoTime() - t) / 1_000_000
        assertEquals(6000, spots.sumOf { it.size })
        assertEquals(6000, spots.flatten().map { it.id }.toSet().size)
        assertTrue("took $ms ms", ms < 1500)
    }

    @Test fun `items in reach across a cell edge still share a spot`() {
        val a = MapGroups.Pt("a", 35.0002499, 139.0003499)
        val b = MapGroups.Pt("b", 35.0002501, 139.0003501)
        assertEquals(1, MapGroups.spots(listOf(a, b)).size)
    }

    @Test fun `a group of items at one spot opens where it is`() {
        val a = MapGroups.tapAction(listOf(stamp, tag, card), zoom = 15.2, expansionZoom = 16)
        assertEquals(MapGroups.Tap.Open, a)
    }

    @Test fun `zoomed out, a group at one spot still glides in`() {
        // Urasa's "2" from far out zooms in until it opens, as the guide's Figure 2 shows
        assertEquals(MapGroups.Tap.Zoom(16), MapGroups.tapAction(listOf(stamp, tag, card), zoom = 10.0, expansionZoom = 16))
    }

    @Test fun `a group of items apart zooms in to split`() {
        assertEquals(MapGroups.Tap.Zoom(14), MapGroups.tapAction(listOf(stamp, far), zoom = 12.0, expansionZoom = 14))
    }

    @Test fun `a group that zooming would not split opens where it is`() {
        // Already at or past the zoom where it would split: zooming again would only move the map
        assertEquals(MapGroups.Tap.Open, MapGroups.tapAction(listOf(stamp, far), zoom = 15.0, expansionZoom = 15))
    }

    @Test fun `with no expansion zoom known, zooming never goes past where groups stop`() {
        assertEquals(
            MapGroups.Tap.Zoom(MapGroups.CLUSTER_MAX_ZOOM + 1),
            MapGroups.tapAction(listOf(stamp, far), zoom = MapGroups.CLUSTER_MAX_ZOOM.toDouble(), expansionZoom = null),
        )
    }

    @Test fun `with no expansion zoom known, a spread group still zooms two levels`() {
        assertEquals(MapGroups.Tap.Zoom(12), MapGroups.tapAction(listOf(stamp, far), zoom = 10.4, expansionZoom = null))
    }

    @Test fun `groups stop below building level`() {
        // At 16 and closer every item is its own pin (at 16 the cluster radius still covered about 40 m)
        assertTrue(MapGroups.CLUSTER_MAX_ZOOM <= 15)
    }

    @Test fun `an opened group closes when the map is zoomed out a level`() {
        assertEquals(true, MapGroups.keepOpen(openedAt = 15.5, zoom = 15.0))
        assertEquals(false, MapGroups.keepOpen(openedAt = 15.5, zoom = 14.4))
        assertEquals(true, MapGroups.keepOpen(openedAt = 15.5, zoom = 14.6))
        assertEquals(true, MapGroups.keepOpen(openedAt = 15.5, zoom = 17.0))
    }
}
