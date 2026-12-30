package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardLookTest {
    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test fun dimCardIsStretchedToFullRange() {
        // A card shot in dim light: everything between 60 and 180
        val px = IntArray(1000) { grey(60 + (it % 121)) }
        val out = CardLook.stretch(px)
        val vs = out.map { it and 0xFF }
        assertEquals(0, vs.min())
        assertEquals(255, vs.max())
        // Alpha is kept
        assertEquals(0xFF, out[0] ushr 24)
    }

    @Test fun fullRangeIsLeftAlone() {
        val px = IntArray(256) { grey(it) }
        assertEquals(px.toList(), CardLook.stretch(px).toList())
    }

    @Test fun flatPictureIsLeftAlone() {
        // Too little range to stretch: a grey wall stays grey, not noise blown up
        val px = IntArray(100) { grey(120 + it % 10) }
        assertEquals(px.toList(), CardLook.stretch(px).toList())
    }

    @Test fun readsCodeAndTown() =
        assertEquals("長岡市 · 15-202-A001", CardLook.reading("マンホールカード\n新潟県 長岡市\n15-202-A001"))

    @Test fun readsCodeAlone() = assertEquals("15-202-A001", CardLook.reading("15-202-A001 2026.11"))

    @Test fun nothingToRead() = assertNull(CardLook.reading("Collect them all"))
}
