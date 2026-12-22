package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.photo.StampShape.Shape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Round things seen at a slant and oval stamps (owner, 2026-12-22: a cover "photographed at a random angle should show
 * up as a circle"; "some stamps are ellipses ... add autocropping on that too"; "if there's white background then it's
 * a stamp"), on drawn pictures.
 */
class EllipseCropTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** A dark lid with a lighter ring of design inside, seen at [tiltDeg] (its short axis cos(tilt) of its long), on noisy ground. */
    private fun tiltedCover(w: Int, h: Int, a: Float, tiltDeg: Double, angleDeg: Double, seed: Int = 1): IntArray {
        val rnd = Random(seed)
        val b = a * cos(Math.toRadians(tiltDeg)).toFloat()
        val e = Ellipse(w / 2f, h / 2f, a, b, Math.toRadians(angleDeg).toFloat())
        return IntArray(w * h) { i ->
            val r = e.reach((i % w).toFloat(), (i / w).toFloat())
            val base = when { r <= 0.8f -> 110; r <= 1f -> 70; else -> 150 }
            (base + rnd.nextInt(-20, 21)).coerceIn(0, 255)
        }
    }

    /** [gray] cut as [plan] says: the ellipse made a circle in the middle of a [side] square, ground around it. */
    private fun warped(gray: IntArray, w: Int, h: Int, e: Ellipse, side: Int): IntArray {
        val m = e.toCircle()
        // Inverse of the 2 by 3 map, the circle moved to the square's middle
        val shift = side / 2f - e.a
        val det = m[0] * m[4] - m[1] * m[3]
        return IntArray(side * side) { i ->
            val x = i % side - shift - m[2]; val y = i / side - shift - m[5]
            val sx = ((m[4] * x - m[1] * y) / det).roundToInt(); val sy = ((-m[3] * x + m[0] * y) / det).roundToInt()
            if (sx in 0 until w && sy in 0 until h) gray[sy * w + sx] else 150
        }
    }

    @Test fun aCoverSeenAt50DegreesComesOutRound() {
        val w = 240; val h = 180
        for (angle in listOf(20.0, 90.0)) {
            val gray = tiltedCover(w, h, 70f, 50.0, angle)
            val e = CoverCrop.plan(gray, w, h)
            assertNotNull("found at $angle", e); e!!
            assertEquals("seen as an oval at $angle", cos(Math.toRadians(50.0)).toFloat(), e.ratio, 0.03f)
            // Cut as the app cuts it, the lid is round: looked at again, its rim is a circle within 3%
            val side = 200
            val again = CoverCrop.plan(warped(gray, w, h, e, side), side, side)
            assertNotNull(again); again!!
            assertTrue("ratio ${again.ratio} at $angle", again.ratio >= 0.97f)
        }
    }

    @Test fun aSlantedCoverWithAWeakRimOpensTheEditor() {
        // The lid shows its edge on under half of its rim: the circle finder still passes it (and cut it, before), but
        // the rim looks oval and is not clear enough to cut by, so nothing is cut
        val w = 240; val h = 180
        val rnd = Random(1)
        val e = Ellipse(120f, 90f, 70f, 70f * cos(Math.toRadians(45.0)).toFloat(), 0f)
        val gray = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val r = e.reach(x.toFloat(), y.toFloat())
            val ang = (Math.toDegrees(kotlin.math.atan2((y - 90).toDouble(), (x - 120).toDouble())) + 360) % 360
            val base = when {
                r > 1f -> 150
                ang % 90 < 0.45 * 90 -> 70
                else -> (150 - 80 * ((1 - r) * 6).coerceIn(0f, 1f)).roundToInt()
            }
            (base + rnd.nextInt(-20, 21)).coerceIn(0, 255)
        }
        assertNotNull("the circle finder alone would cut it", CoverCrop.detect(gray, w, h))
        assertNull(CoverCrop.plan(gray, w, h))
    }

    @Test fun aCoverSeenStraightOnIsCutAsBefore() {
        val w = 240; val h = 180
        val gray = tiltedCover(w, h, 70f, 0.0, 0.0)
        val e = CoverCrop.plan(gray, w, h)!!
        val c = CoverCrop.detect(gray, w, h)!!
        assertEquals(c.r, e.a, 0.01f); assertEquals(c.r, e.b, 0.01f)
        assertEquals(c.cx, e.cx, 0.01f); assertEquals(c.cy, e.cy, 0.01f)
    }

    @Test fun noiseOrACardOpensTheEditor() {
        val rnd = Random(7)
        assertNull(CoverCrop.plan(IntArray(200 * 160) { 128 + rnd.nextInt(-20, 21) }, 200, 160))
        val rect = IntArray(200 * 160) { i -> val x = i % 200; val y = i / 200; if (x in 40..160 && y in 20..140) 60 else 180 }
        assertNull(CoverCrop.plan(rect, 200, 160))
        // Nothing cut: the new photo opens in the edit screen
        assertFalse(PhotoSort.sure(PhotoSort.Crop.CIRCLE, false, null, null))
        assertFalse(PhotoSort.sure(PhotoSort.Crop.STAMP, false, null, null))
    }

    @Test fun anEllipseMadeACircle() {
        val e = Ellipse(100f, 80f, 60f, 30f, 0.6f)
        val m = e.toCircle()
        for (k in 0 until 12) {
            val (x, y) = e.point(2 * Math.PI * k / 12)
            val u = m[0] * x + m[1] * y + m[2]; val v = m[3] * x + m[4] * y + m[5]
            assertEquals(60f, hypot(u - 60f, v - 60f), 0.01f)
        }
    }

    @Test fun anEllipseFitsItsOwnPoints() {
        val e = Ellipse(50f, 40f, 30f, 18f, 0.4f)
        val xs = FloatArray(40); val ys = FloatArray(40)
        for (k in 0 until 40) { val (x, y) = e.point(2 * Math.PI * k / 40); xs[k] = x; ys[k] = y }
        val f = Ellipse.fit(xs, ys, 40, 52f, 38f)!!
        assertEquals(e.cx, f.cx, 0.01f); assertEquals(e.a, f.a, 0.01f); assertEquals(e.b, f.b, 0.01f); assertEquals(e.angle, f.angle, 0.01f)
    }

    @Test fun theOvalEditFrameTouchesItsEllipse() {
        val e = Ellipse(120f, 90f, 60f, 35f, 1.2f)
        val ring = EditQuad.ovalOutline(EditQuad.aroundEllipse(e))!!
        for (k in 0 until ring.size / 2) assertEquals(1f, e.reach(ring[2 * k], ring[2 * k + 1]), 0.01f)
    }

    // The white background rule: paper is a stamp's, anything else is a round thing at a slant

    private fun ring(w: Int, h: Int, inside: (Random) -> Int, outside: (Int, Int, Random) -> Int): Pair<IntArray, Ellipse> {
        val rnd = Random(3)
        val e = Ellipse(w / 2f, h / 2f, 70f, 45f, 0f)
        return IntArray(w * h) { i -> val x = i % w; val y = i / w; if (e.reach(x.toFloat(), y.toFloat()) <= 1f) inside(rnd) else outside(x, y, rnd) } to e
    }

    private fun grey(v: Int) = rgb(v.coerceIn(0, 255), v.coerceIn(0, 255), v.coerceIn(0, 255))

    @Test fun whitePaperIsPaper() {
        val (px, e) = ring(240, 180, { grey(40) }) { _, _, r -> grey(236 + r.nextInt(-1, 2)) }
        assertTrue(Backdrop.isPaper(px, 240, 180, e))
    }

    @Test fun paperUnderABlueCastIsPaper() {
        val (px, e) = ring(240, 180, { grey(40) }) { _, _, r -> val d = r.nextInt(-1, 2); rgb(163 + d, 191 + d, 238 + d) }
        assertTrue(Backdrop.isPaper(px, 240, 180, e))
    }

    @Test fun asphaltIsNotPaper() {
        val (px, e) = ring(240, 180, { grey(60) }) { _, _, r -> grey(100 + r.nextInt(-25, 26)) }
        assertFalse(Backdrop.isPaper(px, 240, 180, e))
    }

    @Test fun lightConcreteIsNotPaper() {
        // As bright as paper, but grainy
        val (px, e) = ring(240, 180, { grey(60) }) { _, _, r -> grey(188 + r.nextInt(-8, 9)) }
        assertFalse(Backdrop.isPaper(px, 240, 180, e))
    }

    @Test fun aColouredCoverSurroundIsNotPaper() {
        // Orange bricks with pale mortar between them
        val (px, e) = ring(240, 180, { rgb(40, 90, 160) }) { x, y, r ->
            val mortar = y % 14 < 2 || (x + (y / 14) * 11) % 30 < 2
            if (mortar) grey(200 + r.nextInt(-5, 6)) else rgb(170 + r.nextInt(-12, 13), 95 + r.nextInt(-10, 11), 70 + r.nextInt(-10, 11))
        }
        assertFalse(Backdrop.isPaper(px, 240, 180, e))
    }

    // Stamps

    private val paper = rgb(236, 232, 222)
    private val red = rgb(200, 60, 60)

    /** An oval stamp: a thick rim and a picture inside, [a] by [b] half axes at [angle], on a page that fills the photo. */
    private fun ovalStamp(w: Int, h: Int, a: Float, b: Float, angle: Float, background: Int = paper): IntArray {
        val e = Ellipse(w / 2f, h / 2f, a, b, angle)
        return IntArray(w * h) { i ->
            val x = (i % w).toFloat(); val y = (i / w).toFloat()
            val r = e.reach(x, y)
            when {
                r in 0.9f..1f -> red
                r < 0.6f && abs(y - h / 2f) < 5f -> red
                else -> background
            }
        }
    }

    @Test fun anOvalStampOnAStraightPageStaysAnOval() {
        val w = 480; val h = 360
        val plan = StampShape.stampPlan(ovalStamp(w, h, 170f, 102f, 0.08f), w, h)
        assertNotNull(plan); plan!!
        assertEquals(Shape.OVAL, plan.shape)
        assertNull("no page edges to straighten by", plan.page)
        assertFalse(plan.straighten)
        val e = plan.ellipse!!.of(w.toFloat(), h.toFloat())
        assertEquals(0.6f, e.ratio, 0.04f)
        assertEquals(0.08f, e.angle, 0.05f)
    }

    @Test fun anOvalStampUnderABlueCastStaysAnOval() {
        // The Matsudai Furusato Kaikan stamp: white paper that came out sky blue
        val w = 480; val h = 360
        val px = ovalStamp(w, h, 170f, 110f, 0f, background = rgb(163, 191, 238)).map { if (it == red) rgb(20, 20, 30) else it }.toIntArray()
        val plan = StampShape.stampPlan(px, w, h)
        assertNotNull(plan); plan!!
        assertEquals(Shape.OVAL, plan.shape)
    }

    @Test fun anUnevenPatchOnPaperIsLeftWhole() {
        // A blocky picture with no rim (a locomotive inside a faint ring the finder misses): not cut as an oval
        val w = 480; val h = 360
        val px = IntArray(w * h) { paper }
        for (y in 90 until 270) for (x in 150 until 330) {
            val inBody = (x in 170..310 && y in 110..250) || (x in 220..260 && y in 90..110) || (y in 250..270 && (x / 20) % 2 == 0)
            if (inBody && ((x / 7 + y / 7) % 5 == 0)) px[y * w + x] = red
        }
        val plan = StampShape.stampPlan(px, w, h)
        assertTrue("plan $plan", plan == null || plan.shape == Shape.SQUARE)
    }

    /**
     * A round stamp on a page photographed at a slant by a phone camera (lens 0.6 of the diagonal, as [StampShape]
     * takes it), the page's edges all in view on a dark table.
     */
    @Test fun aRoundStampOnASlantedPageComesOutRound() {
        val w = 360; val h = 480
        val f = 0.6 * hypot(w.toDouble(), h.toDouble())
        val tilt = Math.toRadians(38.0); val turn = Math.toRadians(8.0)
        // The page, 210 by 297 units, centred at the origin of its plane; the camera 330 units away, tilted and turned
        val pw = 210.0; val ph = 297.0; val dist = 330.0
        fun project(X: Double, Y: Double): Pair<Double, Double> {
            // Turn in the page's plane, then tip about the x axis
            val x1 = X * cos(turn) - Y * sin(turn); val y1 = X * sin(turn) + Y * cos(turn)
            val y2 = y1 * cos(tilt); val z2 = y1 * sin(tilt) + dist
            return (w / 2 + f * x1 / z2) to (h / 2 + f * y2 / z2)
        }
        // Image to page by inverting the projection through the homography of the four corners
        val q = FloatArray(8)
        listOf(-pw / 2 to -ph / 2, pw / 2 to -ph / 2, pw / 2 to ph / 2, -pw / 2 to ph / 2).forEachIndexed { k, (X, Y) ->
            val (x, y) = project(X, Y); q[2 * k] = x.toFloat(); q[2 * k + 1] = y.toFloat()
        }
        val hm = CardTrim.homography(q)!!
        // Invert the 3 by 3 (unit square to image)
        val m = doubleArrayOf(hm[0], hm[1], hm[2], hm[3], hm[4], hm[5], hm[6], hm[7], 1.0)
        val inv = DoubleArray(9)
        val det = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6])
        inv[0] = (m[4] * m[8] - m[5] * m[7]) / det; inv[1] = (m[2] * m[7] - m[1] * m[8]) / det; inv[2] = (m[1] * m[5] - m[2] * m[4]) / det
        inv[3] = (m[5] * m[6] - m[3] * m[8]) / det; inv[4] = (m[0] * m[8] - m[2] * m[6]) / det; inv[5] = (m[2] * m[3] - m[0] * m[5]) / det
        inv[6] = (m[3] * m[7] - m[4] * m[6]) / det; inv[7] = (m[1] * m[6] - m[0] * m[7]) / det; inv[8] = (m[0] * m[4] - m[1] * m[3]) / det
        val table = rgb(70, 55, 45)
        val px = IntArray(w * h) { i ->
            val x = i % w + 0.5; val y = i / w + 0.5
            val d = inv[6] * x + inv[7] * y + inv[8]
            val u = (inv[0] * x + inv[1] * y + inv[2]) / d; val v = (inv[3] * x + inv[4] * y + inv[5]) / d
            if (u !in 0.0..1.0 || v !in 0.0..1.0) table else {
                val X = (u - 0.5) * pw; val Y = (v - 0.5) * ph + 20
                val r = hypot(X, Y)
                when {
                    r in 54.0..60.0 -> red
                    r < 40 && abs(Y) < 4 -> red
                    else -> paper
                }
            }
        }
        // Seen as it is, the stamp's rim is an oval
        val xs = FloatArray(36); val ys = FloatArray(36)
        for (k in 0 until 36) {
            val t = 2 * Math.PI * k / 36
            val (x, y) = project(60 * cos(t), 60 * sin(t) - 20); xs[k] = x.toFloat(); ys[k] = y.toFloat()
        }
        val seen = Ellipse.fit(xs, ys, 36, xs.average().toFloat(), ys.average().toFloat())!!
        assertTrue("seen ratio ${seen.ratio}", seen.ratio < 0.85f)
        val plan = StampShape.stampPlan(px, w, h)
        assertNotNull(plan); plan!!
        assertNotNull("the page is straightened", plan.page)
        assertEquals(pw / ph, plan.pageAspect.toDouble(), 0.05)
        assertEquals(Shape.ROUND, plan.shape)
        assertTrue("fit ${plan.fit}", (plan.fit ?: 0f) >= 0.97f)
    }

    @Test fun ovalMaskIsClearOutsideTheOval() {
        val side = 100
        val out = StampShape.ovalMask(IntArray(side * side) { red }, side, 48f, 24f)
        assertEquals(0, out[0] ushr 24)
        assertEquals(0, out[10 * side + 50] ushr 24) // above the oval's top, inside the square
        assertEquals(255, out[50 * side + 50] ushr 24)
        assertEquals(255, out[50 * side + 5] ushr 24)
        assertTrue(abs((out[50 * side + 50] and 0xFFFFFF) - (red and 0xFFFFFF)) == 0)
    }
}
