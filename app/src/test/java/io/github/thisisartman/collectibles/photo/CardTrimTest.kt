package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.abs

class CardTrimTest {
    private val desk = rgb(200, 180, 150)
    private val white = rgb(250, 250, 250)
    private val blue = rgb(20, 70, 170)
    private val grey = rgb(120, 120, 120)
    private val paleBlue = rgb(130, 200, 230)

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private class Canvas(val w: Int, val h: Int, fill: Int) {
        val px = IntArray(w * h) { fill }
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) { for (y in y0 until y1) for (x in x0 until x1) if (x in 0 until w && y in 0 until h) px[y * w + x] = c }
    }

    /** A card whose outer (white) edge is [x0,y0]-[x0+cw, y0+ch], frame drawn at the official insets. */
    private fun card(c: Canvas, x0: Int, y0: Int, cw: Int, ch: Int) {
        c.rect(x0, y0, x0 + cw, y0 + ch, white)
        // Outer card = frame * (1 + 2 * border share), with the shares measured on the official card picture
        // (written out here, not taken from CardTrim, so a wrong constant there fails these tests)
        val fw = cw / (1 + 2 * 0.063f); val fh = ch / (1 + 2 * 0.050f)
        val fx = x0 + ((cw - fw) / 2).toInt(); val fy = y0 + ((ch - fh) / 2).toInt()
        c.rect(fx, fy, fx + fw.toInt(), fy + fh.toInt(), blue)
        // The picture inside the frame: top band and bottom band stay blue
        c.rect(fx + 4, fy + (fh * 0.15f).toInt(), fx + fw.toInt() - 4, fy + (fh * 0.8f).toInt(), grey)
    }

    private fun assertNear(expected: Float, actual: Float, tol: Float, what: String) =
        assertEquals(what, expected, actual, tol)

    @Test fun findsTheCardOnADesk() {
        val c = Canvas(240, 300, desk)
        card(c, 40, 30, 160, 224)
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNotNull(q)
        assertNear(40f, q!![0], 4f, "left"); assertNear(30f, q[1], 4f, "top")
        assertNear(200f, q[4], 4f, "right"); assertNear(254f, q[5], 4f, "bottom")
    }

    @Test fun findsOnlyTheTopCardOfAStackInABox() {
        val c = Canvas(240, 300, paleBlue)
        c.rect(30, 20, 220, 290, white)          // cards underneath, showing at the right and bottom
        card(c, 30, 20, 170, 238)                 // the top card
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNear(30f, q!![0], 4f, "left"); assertNear(20f, q[1], 4f, "top")
        assertNear(200f, q[4], 4f, "right: not the stack's edge at 220"); assertNear(258f, q[5], 4f, "bottom: not 290")
    }

    // A scan already trimmed to the card comes through the photo sort again (2026-11-27): found whole, corners at the
    // picture's edges, so a second trim changes next to nothing
    @Test fun aCardAlreadyTrimmedIsFoundWholeAtTheEdges() {
        val c = Canvas(160, 224, desk)
        card(c, 0, 0, 160, 224)
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNear(0f, q!![0], 4f, "left"); assertNear(0f, q[1], 4f, "top")
        assertNear(160f, q[4], 4f, "right"); assertNear(224f, q[5], 4f, "bottom")
    }

    // Owner, 2026-11-28: a card in a binder page, the neighbours' edges showing, a grey sleeve between
    @Test fun findsTheMiddleCardOfABinderPage() {
        val sleeve = rgb(150, 140, 130)
        val c = Canvas(240, 320, sleeve)
        card(c, 40, 40, 160, 224)                  // the card in the middle
        card(c, -150, 40, 160, 224)                // the left neighbour's right edge
        card(c, 230, 40, 160, 224)                 // the right neighbour's left edge
        card(c, 40, 280, 160, 224)                 // the card below, its top showing
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNear(40f, q!![0], 4f, "left"); assertNear(40f, q[1], 4f, "top")
        assertNear(200f, q[4], 4f, "right"); assertNear(264f, q[5], 4f, "bottom")
    }

    // Owner, 2026-12-18: a card on a white desk, a blue cloth beside it, was never cut. The border's white runs on into
    // the desk, and the largest blue patch was the cloth
    @Test fun findsACardOnAWhiteDeskBesideABlueCloth() {
        val c = Canvas(240, 320, rgb(238, 238, 236))
        c.rect(0, 200, 240, 320, rgb(30, 60, 150))   // the cloth, bigger and bluer than the card's frame
        card(c, 70, 40, 100, 140)                   // a card filling a fifth of the picture
        c.rect(10, 20, 50, 90, rgb(90, 90, 90))     // a notebook's corner
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNear(70f, q!![0], 3f, "left"); assertNear(40f, q[1], 3f, "top")
        assertNear(170f, q[4], 3f, "right"); assertNear(180f, q[5], 3f, "bottom")
    }

    @Test fun findsASmallCardOffTheMiddle() {
        val c = Canvas(240, 320, desk)
        card(c, 20, 170, 60, 84)
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertNear(20f, q!![0], 3f, "left"); assertNear(170f, q[1], 3f, "top")
        assertNear(80f, q[4], 3f, "right"); assertNear(254f, q[5], 3f, "bottom")
    }

    // A card lying on its side comes back with a short side on top, so it is cut standing (upright or upside down)
    @Test fun aCardOnItsSideIsCutStanding() {
        val src = Canvas(100, 140, 0)
        card(src, 0, 0, 100, 140)
        val c = Canvas(320, 240, rgb(238, 238, 236))
        // The card turned a quarter clockwise, its top left at (110, 60)
        for (y in 0 until 140) for (x in 0 until 100) c.px[(60 + x) * c.w + (110 + 139 - y)] = src.px[y * 100 + x]
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        val top = kotlin.math.hypot(q!![2] - q[0], q[3] - q[1]); val left = kotlin.math.hypot(q[6] - q[0], q[7] - q[1])
        assert(top < left) { "top $top, left $left" }
        val xs = listOf(q[0], q[2], q[4], q[6]); val ys = listOf(q[1], q[3], q[5], q[7])
        assertNear(110f, xs.min(), 3f, "left"); assertNear(250f, xs.max(), 3f, "right")
        assertNear(60f, ys.min(), 3f, "top"); assertNear(160f, ys.max(), 3f, "bottom")
    }

    /** The card picture [src] drawn onto [c] with its corners (top left, top right, bottom right, bottom left) at [q], as a camera sees it at a slant. */
    private fun place(c: Canvas, src: Canvas, q: FloatArray) {
        val m = CardTrim.homography(q)!!
        val k = 4
        for (j in 0 until src.h * k) for (i in 0 until src.w * k) {
            val x = (i + 0.5) / (src.w * k); val y = (j + 0.5) / (src.h * k)
            val d = m[6] * x + m[7] * y + 1
            val u = ((m[0] * x + m[1] * y + m[2]) / d).toInt(); val v = ((m[3] * x + m[4] * y + m[5]) / d).toInt()
            if (u in 0 until c.w && v in 0 until c.h) c.px[v * c.w + u] = src.px[(j / k) * src.w + i / k]
        }
    }

    /** Every corner of [q] within [tol] pixels of [expected]'s, or of [expected] turned 180 degrees (a card cut upside down). */
    private fun assertCorners(expected: FloatArray, q: FloatArray?, tol: Float) {
        assertNotNull(q)
        fun worst(e: FloatArray) = (0 until 4).maxOf { k -> kotlin.math.hypot(q!![2 * k] - e[2 * k], q[2 * k + 1] - e[2 * k + 1]) }
        val turned = FloatArray(8) { expected[(it + 4) % 8] }
        val off = minOf(worst(expected), worst(turned))
        assert(off <= tol) { "corners off by $off: ${q!!.joinToString(" ") { "%.0f".format(it) }}" }
    }

    private fun straightCard(): Canvas = Canvas(100, 140, 0).also { card(it, 0, 0, 100, 140) }

    // Owner, 2026-12-20: a card on its side in its box, seen from low down, was never cut (photo 004417). Its near side
    // slants 36 degrees, past the steepest line the print's outline was fitted with, so a wrong side was taken
    @Test fun aCardOnItsSideSeenSteeplyIsCutWhole() {
        val c = Canvas(320, 240, rgb(212, 196, 163))
        c.rect(10, 35, 320, 215, paleBlue)                                    // the box
        val card = floatArrayOf(238f, 69f, 310f, 165f, 32f, 167f, 27f, 51f)   // its top on the right, the far side short
        place(c, Canvas(100, 140, white), FloatArray(8) { card[it] + if (it % 2 == 1) 7f else 0f }) // the cards under it
        place(c, straightCard(), card)
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertCorners(card, q, 10f)
    }

    // The same card seen that steeply fits a card standing up just as well by its outline alone: it was cut with its
    // long side on top and squashed. The banners along its short sides tell which way it lies
    @Test fun aCardOnItsSideIsToldByItsBanners() {
        val c = Canvas(320, 240, rgb(238, 238, 236))
        val card = floatArrayOf(238f, 69f, 310f, 165f, 32f, 167f, 27f, 51f)
        place(c, straightCard(), card)
        val q = CardTrim.findByPrint(c.px, c.w, c.h)
        assertNotNull(q)
        val top = kotlin.math.hypot(q!![2] - q[0], q[3] - q[1]); val left = kotlin.math.hypot(q[6] - q[0], q[7] - q[1])
        assert(top < left) { "top $top, left $left: cut with a long side on top" }
    }

    // Owner, 2026-12-20: Sado cards on their side in the translucent box, the lid's glare whiting out part of the
    // picture and the border (photos 005723, 005733). The print ran into the box where the glare broke its border
    @Test fun aCardInItsBoxUnderAGlareIsCut() {
        val c = Canvas(320, 240, rgb(180, 170, 160))
        c.rect(50, 30, 320, 225, paleBlue)                                     // the box
        c.rect(50, 30, 320, 34, rgb(70, 140, 190)); c.rect(50, 221, 320, 225, rgb(70, 140, 190)) // its rims
        val card = floatArrayOf(295f, 45f, 310f, 185f, 36f, 195f, 83f, 71f)
        place(c, Canvas(100, 140, white), FloatArray(8) { card[it] + if (it % 2 == 1) 8f else 0f })
        place(c, straightCard(), card)
        // The lid's rim across the card's far border, joining the print to the box
        for (x in 40 until 170) {
            val y0 = (71 + (x - 83) * (45 - 71) / (295f - 83)).toInt()
            for (y in y0 + 1..y0 + 7) if (y in 0 until c.h) c.px[y * c.w + x] = rgb(70, 140, 190)
        }
        // The glare: over the picture's lower left, the frame and the border, out onto the box
        for (y in 0 until c.h) for (x in 0 until c.w) {
            val dx = (x - 105) / 55f; val dy = (y - 160) / 32f
            if (dx * dx + dy * dy < 1f) c.px[y * c.w + x] = rgb(246, 246, 244)
        }
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertEquals(CardTrim.Result.OK, why)
        assertCorners(card, q, 12f)
    }

    // Owner's ferry stamp (2026-11-27): a blue ring the shape of a card round bare paper was cut as a card
    @Test fun aStampsRingIsNotACard() {
        val paper = rgb(236, 234, 226); val ink = rgb(45, 80, 165)
        val c = Canvas(240, 320, paper)
        c.rect(50, 70, 190, 270, ink); c.rect(56, 76, 184, 264, paper)       // the ring, 0.70 wide for its height
        c.rect(80, 110, 160, 118, ink); c.rect(70, 160, 170, 190, ink); c.rect(90, 220, 150, 228, ink) // its words and picture
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        assertNull(q); assert(why != CardTrim.Result.OK) { "was $why" }
    }

    @Test fun noBlueFrameIsLeftAlone() {
        val c = Canvas(200, 280, desk)
        c.rect(30, 30, 170, 250, white)
        assertEquals(CardTrim.Result.NO_FRAME, CardTrim.find(c.px, c.w, c.h).second)
    }

    @Test fun aFrameCutByThePageEdgeIsLeftAlone() {
        val c = Canvas(200, 280, desk)
        card(c, 60, 20, 170, 238)                 // runs off the right side
        val (q, why) = CardTrim.find(c.px, c.w, c.h)
        // Turned down either way: its right band is off the page, and so is its border
        assert(why == CardTrim.Result.FRAME_CUT_OFF || why == CardTrim.Result.ODD_SHAPE) { "was $why" }
        assertNull(q)
    }

    @Test fun aBluePatchThatIsNotCardShapedIsLeftAlone() {
        val c = Canvas(300, 200, desk)
        c.rect(20, 60, 280, 140, blue)            // a wide blue band
        assertEquals(CardTrim.Result.ODD_SHAPE, CardTrim.find(c.px, c.w, c.h).second)
    }

    @Test fun aFrameMissingASideIsLeftAlone() {
        val c = Canvas(240, 300, desk)
        card(c, 40, 30, 160, 224)
        c.rect(40, 30, 200, 75, white)           // the whole top band hidden (a glare, another card over it)
        assertEquals(CardTrim.Result.ODD_SHAPE, CardTrim.find(c.px, c.w, c.h).second)
    }

    @Test fun tokyosDullerBlueIsFrame() {
        assert(CardTrim.isFrameBlue(rgb(63, 99, 125)))
        // Tokyo's steel blue top band, measured on the owner's photos
        assert(CardTrim.isFrameBlue(rgb(106, 147, 177)))
        assert(CardTrim.isFrameBlue(rgb(97, 133, 159)))
    }

    @Test fun paleBlueAndWhiteAreNotFrame() {
        assert(!CardTrim.isFrameBlue(paleBlue)); assert(!CardTrim.isFrameBlue(white)); assert(CardTrim.isFrameBlue(blue))
        assert(abs(CardTrim.CARD_ASPECT - 0.716f) < 0.01f)
    }
}
