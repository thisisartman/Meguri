package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Cards of every frame colour (Poco check of 0.8.5, 2027-01-01): the red frames of Chugoku's cards and the yellow of
 * Shizuoka's were never found, so their photos were taken for manhole covers. Drawn cards, no photos.
 */
class CardColoursTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private val white = rgb(248, 248, 246)
    private val desk = rgb(120, 95, 75)
    private val pavement = rgb(118, 118, 114)
    private val red = rgb(196, 32, 44)
    private val yellow = rgb(238, 178, 24)
    private val blue = rgb(20, 70, 170)
    private val grey = rgb(128, 128, 124)
    private val iron = rgb(40, 40, 44)

    private class Canvas(val w: Int, val h: Int, fill: Int) {
        val px = IntArray(w * h) { fill }
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) if (x in 0 until w && y in 0 until h) px[y * w + x] = c }
        fun disc(cx: Int, cy: Int, r: Int, c: Int) { for (y in cy - r..cy + r) for (x in cx - r..cx + r) if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r && x in 0 until w && y in 0 until h) px[y * w + x] = c }
    }

    /** A card with a [frame] colour: white border at the official insets, banners top and bottom, a cover in the middle. */
    private fun card(c: Canvas, x0: Int, y0: Int, cw: Int, ch: Int, frame: Int) {
        c.rect(x0, y0, x0 + cw, y0 + ch, white)
        val fw = cw / (1 + 2 * 0.063f); val fh = ch / (1 + 2 * 0.050f)
        val fx = x0 + ((cw - fw) / 2).toInt(); val fy = y0 + ((ch - fh) / 2).toInt()
        c.rect(fx, fy, fx + fw.toInt(), fy + fh.toInt(), frame)
        c.rect(fx + 4, fy + (fh * 0.15f).toInt(), fx + fw.toInt() - 4, fy + (fh * 0.8f).toInt(), grey)
        c.disc(fx + (fw / 2).toInt(), fy + (fh * 0.47f).toInt(), (fw * 0.4f).toInt(), iron)
        c.disc(fx + (fw / 2).toInt(), fy + (fh * 0.47f).toInt(), (fw * 0.34f).toInt(), frame)
    }

    private fun found(frame: Int) {
        val c = Canvas(240, 300, desk)
        card(c, 40, 30, 160, 224, frame)
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNotNull(q)
        assertEquals("left", 40f, q!![0], 5f); assertEquals("top", 30f, q[1], 5f)
        assertEquals("right", 200f, q[4], 5f); assertEquals("bottom", 254f, q[5], 5f)
    }

    @Test fun aRedFramedCardIsFound() = found(red)

    @Test fun aYellowFramedCardIsFound() = found(yellow)

    @Test fun aBlueFramedCardIsStillFound() = found(blue)

    // In its clear sleeve on a lap: a paler ring round the card, the card itself as before
    @Test fun aRedCardInASleeveIsFound() {
        val c = Canvas(240, 320, desk)
        c.rect(20, 14, 222, 306, rgb(210, 210, 214))
        card(c, 36, 34, 164, 230, red)
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertEquals("left", 36f, q!![0], 6f); assertEquals("bottom", 264f, q[5], 6f)
    }

    // A cover painted red and yellow, on grey pavement: round, no white card outline round it
    @Test fun aPaintedCoverOnPavementIsNoCard() {
        val c = Canvas(240, 320, pavement)
        c.disc(120, 160, 100, iron)
        c.disc(120, 160, 90, red)
        c.rect(70, 120, 170, 200, yellow)
        val (q, _) = CardTrim.find(c.px, c.w, c.h)
        assertNull(q)
    }

    // A red stamp's ring the shape of a card, round bare paper
    @Test fun aRedStampsRingIsNoCard() {
        val paper = rgb(236, 234, 226); val ink = rgb(190, 40, 50)
        val c = Canvas(240, 320, paper)
        c.rect(50, 70, 190, 270, ink); c.rect(56, 76, 184, 264, paper)
        c.rect(80, 110, 160, 118, ink); c.rect(70, 160, 170, 190, ink); c.rect(90, 220, 150, 228, ink)
        val (q, _) = CardTrim.find(c.px, c.w, c.h)
        assertNull(q)
    }

    // A red book cover on a white desk: card-shaped, red, but no white border round it and no picture inside
    @Test fun aPlainRedRectangleIsNoCard() {
        val c = Canvas(240, 320, desk)
        c.rect(50, 50, 190, 246, red)
        val (q, _) = CardTrim.find(c.px, c.w, c.h)
        assertNull(q)
    }
}
