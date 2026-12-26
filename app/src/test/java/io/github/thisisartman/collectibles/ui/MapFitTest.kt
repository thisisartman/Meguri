package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Round 5 (owner, 2026-12-22): searching "tokamachi" and tapping the place row did not move the map. */
class MapFitTest {
    @Test fun `padding taller than the map is shrunk so the fit has room`() {
        // The keyboard still closing: a 700 px map, 340 px search bar above and 600 px sheet below
        val p = MapFit.clamp(1080, 700, 105, 340, 105, 600)
        assertTrue(p[1] + p[3] <= (700 * 0.7).toInt())
        assertTrue(p[1] > 0 && p[3] > p[1]) // in proportion: the sheet still gets more
        // Room enough: left as it is
        assertArrayEquals(intArrayOf(105, 340, 105, 600), MapFit.clamp(1080, 2200, 105, 340, 105, 600))
        // No size yet: left as it is
        assertArrayEquals(intArrayOf(10, 20, 30, 40), MapFit.clamp(0, 0, 10, 20, 30, 40))
        // A tablet's side sheet wider than the map: shrunk too
        val side = MapFit.clamp(800, 1600, 700, 100, 0, 100)
        assertTrue(side[0] <= (800 * 0.7).toInt())
    }

    @Test fun `each move has a tick of its own, also when the page is made afresh`() {
        val go = MapGo(37.13, 138.75, 37.1, 138.7, 37.2, 138.8, null)
        // The page counted from its own last move: a fresh page asked for tick 1 again, which a map that outlived it
        // had done, so it skipped the move
        val a = MapGoTo.next(go)
        val b = MapGoTo.next(go)
        assertNotEquals(a.tick, b.tick)
        assertTrue(b.tick > a.tick)
    }
}
