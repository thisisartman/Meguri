package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A stamp is one ink; a coloured cover is many (Poco check of addphotos3: the C001 cover was taken for a stamp). */
class StampInkTest {
    private val w = 100
    private val h = 100
    private val white = 0xFFFFFFFF.toInt()

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** White paper with [fill] painted over the middle in vertical bands, one per colour. */
    private fun bands(vararg fill: Int): IntArray = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        if (x in 25 until 75 && y in 25 until 75) fill[(x - 25) * fill.size / 50] else white
    }

    @Test fun `a stamp in one ink is one family, blank paper none`() {
        assertEquals(1, StampInk.families(bands(rgb(220, 40, 30)), w, h))
        assertEquals(1, StampInk.families(bands(rgb(30, 60, 200)), w, h))
        assertEquals(0, StampInk.families(IntArray(w * h) { white }, w, h))
        // Black or grey ink has no hue
        assertEquals(0, StampInk.families(bands(rgb(20, 20, 20)), w, h))
        assertFalse(StampInk.manyInks(bands(rgb(220, 40, 30)), w, h))
    }

    @Test fun `red either side of 0 degrees is one ink`() {
        // A bluish red and an orange red: hues 350 and 10 degrees
        assertEquals(1, StampInk.families(bands(rgb(220, 30, 70), rgb(220, 70, 30)), w, h))
    }

    @Test fun `a coloured cover of green, red and yellow is many inks`() {
        val cover = bands(rgb(120, 190, 60), rgb(150, 50, 40), rgb(230, 200, 40))
        assertTrue(StampInk.families(cover, w, h) >= 2)
        assertTrue(StampInk.manyInks(cover, w, h))
    }
}
