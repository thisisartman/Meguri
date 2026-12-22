package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Round 6 on the phone: the Matsudai oval stamp opened in the editor on Free, and names round a stamp's edge were not
 * read. The oval's frame on a flattened page, a cut's shape from its clear parts, and the ring unrolled for reading.
 */
class StampRingTest {
    private val white = -1
    private val black = 0xFF000000.toInt()

    @Test fun `an oval on a flattened page opens on the photo where it is`() {
        // A page flattened 1.5 wide for 1 high; on the photo it is a plain rectangle at (100, 50), 300 by 200
        val page = floatArrayOf(100f, 50f, 400f, 50f, 400f, 250f, 100f, 250f)
        val e = Ellipse(0.75f, 0.5f, 0.5f, 0.3f, 0f)
        val q = EditQuad.aroundEllipseOnPage(e, 1.5f, 1f, page)!!
        // Its frame on the photo: the page's 200 px per unit, about the page's middle
        val want = EditQuad.aroundEllipse(Ellipse(250f, 150f, 100f, 60f, 0f))
        for (i in 0 until 8) assertEquals("corner value $i", want[i], q[i], 0.5f)
    }

    @Test fun `an oval on a page seen at a slant keeps its middle`() {
        val page = floatArrayOf(120f, 40f, 380f, 70f, 400f, 260f, 90f, 240f)
        val q = EditQuad.aroundEllipseOnPage(Ellipse(0.5f, 0.5f, 0.3f, 0.2f, 0f), 1f, 1f, page)!!
        assertTrue(EditQuad.isConvex(q))
        // The oval's middle is the page's middle, where the frame's diagonals cross
        val m = CardTrim.homography(page)!!
        val d = m[6] * 0.5 + m[7] * 0.5 + 1
        val cx = (m[0] * 0.5 + m[1] * 0.5 + m[2]) / d; val cy = (m[3] * 0.5 + m[4] * 0.5 + m[5]) / d
        val x = cross(q)
        assertEquals(cx, x.first, 1.0)
        assertEquals(cy, x.second, 1.0)
    }

    private fun cross(q: FloatArray): Pair<Double, Double> {
        val (x1, y1, x2, y2) = listOf(q[0], q[1], q[4], q[5]).map { it.toDouble() }
        val (x3, y3, x4, y4) = listOf(q[2], q[3], q[6], q[7]).map { it.toDouble() }
        val den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
        val a = x1 * y2 - y1 * x2; val b = x3 * y4 - y3 * x4
        return ((a * (x3 - x4) - (x1 - x2) * b) / den) to ((a * (y3 - y4) - (y1 - y2) * b) / den)
    }

    private fun alphaOf(px: IntArray, side: Int): (Int, Int) -> Int = { x, y -> (px[y * side + x] ushr 24) and 0xFF }

    @Test fun `a cut's shape comes from its clear parts`() {
        val side = 64
        val solid = IntArray(side * side) { black }
        // As StampCrop cuts them: a round stamp's circle and an oval's, a little in from the square's edge
        val round = StampShape.ovalMask(solid, side, side / 2f * 0.98f, side / 2f * 0.98f)
        val oval = StampShape.ovalMask(solid, side, side / 2f * 0.98f, side / 2f * 0.6f)
        val tall = StampShape.ovalMask(solid, side, side / 2f * 0.6f, side / 2f * 0.98f)
        assertEquals(CutShape.Shape.CIRCLE, CutShape.of(side, side, alphaOf(round, side)))
        assertEquals(CutShape.Shape.OVAL, CutShape.of(side, side, alphaOf(oval, side)))
        assertEquals(CutShape.Shape.OVAL, CutShape.of(side, side, alphaOf(tall, side)))
        assertEquals(CutShape.Shape.SQUARE, CutShape.of(side, side) { _, _ -> 255 })
        assertEquals(CutShape.Shape.NONE, CutShape.of(80, 60) { _, _ -> 255 })
    }

    /** A white picture with a black dot of radius [r] at angle [deg] (y down) and [share] of the way out on the ellipse. */
    private fun dots(w: Int, h: Int, cx: Float, cy: Float, rx: Float, ry: Float, share: Float, vararg deg: Double, r: Float = 6f): IntArray {
        val pts = deg.map { d -> val t = Math.toRadians(d); (cx + share * rx * cos(t)) to (cy + share * ry * sin(t)) }
        return IntArray(w * h) { i ->
            val x = i % w + 0.5; val y = i / w + 0.5
            if (pts.any { (px, py) -> (x - px) * (x - px) + (y - py) * (y - py) <= r * r }) black else white
        }
    }

    /** The middle of the dark pixels in [px] ([w] by [h]) within columns [from] until [to]. */
    private fun darkMiddle(px: IntArray, w: Int, h: Int, from: Int = 0, to: Int = w): Pair<Double, Double>? {
        var sx = 0.0; var sy = 0.0; var n = 0
        for (y in 0 until h) for (x in from until to) if ((px[y * w + x] and 0xFF) < 100) { sx += x; sy += y; n++ }
        return if (n == 0) null else (sx / n) to (sy / n)
    }

    @Test fun `the top of the ring unrolls clockwise with its outer edge up`() {
        val w = 400; val h = 300; val cx = 200f; val cy = 150f; val rx = 180f; val ry = 120f
        val (sw, sh) = RingUnwrap.size(rx, ry)
        // A dot at the top, 90% of the way out
        val strip = RingUnwrap.unwrap(dots(w, h, cx, cy, rx, ry, 0.9f, -90.0), w, h, cx, cy, rx, ry, sw, sh, centre = -PI / 2, clockwise = true, outerUp = true)
        val m = darkMiddle(strip, sw, sh)!!
        assertEquals(sw / 2.0, m.first, sw * 0.02)
        // Near the top row: the band runs from 1.0 (top) to 0.62 (bottom)
        assertEquals((1.0 - 0.9) / (1.0 - 0.62) * sh, m.second, sh * 0.12)
    }

    @Test fun `names along the top and along the bottom read left to right`() {
        val w = 400; val h = 400; val cx = 200f; val cy = 200f; val rx = 180f; val ry = 180f
        val (sw, sh) = RingUnwrap.size(rx, ry)
        // Top: a dot up left (-135) comes before one up right (-45)
        val top = RingUnwrap.unwrap(dots(w, h, cx, cy, rx, ry, 0.8f, -135.0), w, h, cx, cy, rx, ry, sw, sh, -PI / 2, true, true)
        val top2 = RingUnwrap.unwrap(dots(w, h, cx, cy, rx, ry, 0.8f, -45.0), w, h, cx, cy, rx, ry, sw, sh, -PI / 2, true, true)
        assertTrue(darkMiddle(top, sw, sh)!!.first < darkMiddle(top2, sw, sh)!!.first)
        // Bottom: down left (135) before down right (45), and its inner edge up
        val strips = { d: Double -> RingUnwrap.strips(dots(w, h, cx, cy, rx, ry, 0.7f, d), w, h, cx, cy, rx, ry)[1] }
        val left = strips(135.0); val right = strips(45.0)
        val l = darkMiddle(left.px, left.w, left.h)!!; val r = darkMiddle(right.px, right.w, right.h)!!
        assertTrue(l.first < r.first)
        assertEquals((0.7 - 0.62) / (1.0 - 0.62) * left.h, l.second, left.h * 0.15)
    }

    @Test fun `a strip goes a little over once round, so a name across the seam is whole`() {
        val w = 400; val h = 400; val cx = 200f; val cy = 200f; val rx = 180f; val ry = 180f
        val s = RingUnwrap.strips(dots(w, h, cx, cy, rx, ry, 0.8f, 90.0), w, h, cx, cy, rx, ry)[0]
        // The top strip is centred on the top: the bottom dot shows at both ends, each wholly in the strip
        val firstEighth = darkMiddle(s.px, s.w, s.h, 0, s.w / 5)
        val lastEighth = darkMiddle(s.px, s.w, s.h, s.w * 4 / 5, s.w)
        assertNotNull(firstEighth); assertNotNull(lastEighth)
    }

    @Test fun `columns are spaced by distance round an oval`() {
        val t = RingUnwrap.evenAngles(200f, 50f, 360)
        // Equal steps along the outline: near the ends of the long axis the angle moves much more per step
        val nearEnd = t[1] - t[0]
        val nearSide = t[91] - t[90]
        assertTrue("$nearEnd vs $nearSide", nearEnd > 2 * nearSide)
        assertEquals(2 * PI, t.last(), 1e-6)
        assertTrue((1 until t.size).all { t[it] > t[it - 1] })
    }

    @Test fun `the outline of a cut comes from its solid part`() {
        val side = 100
        val px = StampShape.ovalMask(IntArray(side * side) { black }, side, 45f, 30f)
        val o = RingUnwrap.outline(side, side, alphaOf(px, side))!!
        assertEquals(50f, o[0], 1f); assertEquals(50f, o[1], 1f)
        assertEquals(45f, o[2], 1.5f); assertEquals(30f, o[3], 1.5f)
        assertTrue(abs(o[2] - o[3]) > 10)
    }
}
