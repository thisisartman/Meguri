package io.github.thisisartman.collectibles.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A circle in image pixels, and how sure the detector is (the share of its rim that has an edge, 0..1). */
data class Circle(val cx: Float, val cy: Float, val r: Float, val score: Float)

/**
 * Finds a manhole cover in a photo and crops it to a circle (owner, 2026-11-08: "auto detecting and adding as a
 * circle"). A small gradient-guided Hough transform on a downscaled grey copy: every strong edge votes for centres
 * along its gradient, for radii a fifth to a half of the picture; the circle whose rim is most covered by edges wins.
 * No library: a few hundred milliseconds on a phone.
 */
object CoverCrop {
    private const val WORK = 240
    /** Below this share of the rim on an edge, it is not a cover (tuned on the owner's photos when they arrive). */
    const val MIN_SCORE = 0.35f

    /** [gray] is row-major, values 0..255, [w] by [h]. Pure, for tests. */
    fun detect(gray: IntArray, w: Int, h: Int): Circle? = raw(gray, w, h)?.takeIf { it.third }?.first

    /** The best circle and the share of the picture that is edge, before any threshold (for tuning). */
    fun raw(gray: IntArray, w: Int, h: Int): Triple<Circle, Float, Boolean>? = full(gray, w, h)?.let { Triple(it.circle, it.density, it.passed) }

    /**
     * Below this share of a rim's edges running along it (not across it), a circle is not a cover's rim ([isCover]).
     * A lid's rim is one round edge, so nearly all of it runs along the circle; a circle the votes make up from many small
     * shapes (leaves, blobs, a page's marks) crosses their edges at any angle. On the owner's backup of 2026-12-22 the
     * five cover photos came to 0.90-1.00 and the four place photos to 0.60-0.81; the leaf test picture of the second
     * Poco pass, taken for a cover under the Goshuin it was given, came to 0.62.
     */
    const val ALONG_SHARE = 0.85f

    /**
     * Whether [gray] shows a manhole cover, for telling what a photo is (Add photos' "Looks like a manhole cover"): the
     * circle [detect] finds, and its rim running along the circle ([ALONG_SHARE]). Cutting a cover still takes [detect]
     * and [plan] as they are. Pure, for tests.
     */
    fun isCover(gray: IntArray, w: Int, h: Int): Boolean {
        val f = full(gray, w, h)?.takeIf { it.passed } ?: return false
        val c = f.first
        val along = along(f.g, w, h, c.cx, c.cy, c.r)
        return along >= MIN_SCORE && along >= c.score * ALONG_SHARE
    }

    /** [isCover] on a picture. */
    fun looksLikeCover(bmp: Bitmap): Boolean {
        val (gray, w, h, _) = small(bmp)
        return isCover(gray, w, h)
    }

    private class Grad(val mag: FloatArray, val gx: FloatArray, val gy: FloatArray, val edge: Float)

    /** The circle [raw] gives, the first one found before it grows to the frame ([first]), and the gradients. */
    private class Full(val circle: Circle, val first: Circle, val density: Float, val passed: Boolean, val g: Grad)

    /** The share of the circle's rim on an edge that runs along it: the edge's gradient within about 37 degrees of the radius. */
    private fun along(g: Grad, w: Int, h: Int, cx: Float, cy: Float, r: Float): Float {
        var hit = 0; val n = 90
        for (t in 0 until n) {
            val ang = 2 * Math.PI * t / n
            val px = (cx + r * cos(ang)).roundToInt(); val py = (cy + r * sin(ang)).roundToInt()
            if (px !in 1 until w - 1 || py !in 1 until h - 1) continue
            var on = false
            for (dy in -1..1) for (dx in -1..1) {
                val i = (py + dy) * w + px + dx
                if (g.mag[i] < g.edge) continue
                val vx = px + dx - cx; val vy = py + dy - cy
                val d = hypot(vx, vy).takeIf { it > 0f } ?: 1f
                if (kotlin.math.abs((g.gx[i] * vx + g.gy[i] * vy) / (g.mag[i] * d)) >= 0.8f) on = true
            }
            if (on) hit++
        }
        return hit.toFloat() / n
    }

    private fun full(gray: IntArray, w: Int, h: Int): Full? {
        val mag = FloatArray(w * h); val gx = FloatArray(w * h); val gy = FloatArray(w * h)
        var maxMag = 0f
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            fun p(dx: Int, dy: Int) = gray[(y + dy) * w + x + dx].toFloat()
            val sx = (p(1, -1) + 2 * p(1, 0) + p(1, 1)) - (p(-1, -1) + 2 * p(-1, 0) + p(-1, 1))
            val sy = (p(-1, 1) + 2 * p(0, 1) + p(1, 1)) - (p(-1, -1) + 2 * p(0, -1) + p(1, -1))
            val i = y * w + x
            gx[i] = sx; gy[i] = sy; mag[i] = hypot(sx, sy); if (mag[i] > maxMag) maxMag = mag[i]
        }
        if (maxMag == 0f) return null
        val edge = maxMag * 0.25f
        val rMin = (min(w, h) * 0.2f).roundToInt(); val rMax = (min(w, h) * 0.5f).roundToInt()
        val step = 2
        val nr = (rMax - rMin) / step + 1
        val acc = IntArray(w * h * nr)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (mag[i] < edge) continue
            val ux = gx[i] / mag[i]; val uy = gy[i] / mag[i]
            for (k in 0 until nr) {
                val r = rMin + k * step
                for (sgn in intArrayOf(1, -1)) {
                    val cx = (x + sgn * ux * r).roundToInt(); val cy = (y + sgn * uy * r).roundToInt()
                    if (cx in 0 until w && cy in 0 until h) acc[(k * h + cy) * w + cx]++
                }
            }
        }
        // The best few centres by votes, then each is scored by how much of its rim sits on an edge
        val top = (0 until acc.size).sortedByDescending { acc[it] }.take(40)
        var best: Circle?
        val cands = mutableListOf<Circle>()
        for (a in top) {
            val k = a / (w * h); val rem = a % (w * h); val cy = rem / w; val cx = rem % w
            val r = (rMin + k * step).toFloat()
            var hit = 0; val n = 90
            for (t in 0 until n) {
                val ang = 2 * Math.PI * t / n
                val px = (cx + r * cos(ang)).roundToInt(); val py = (cy + r * sin(ang)).roundToInt()
                if (px !in 1 until w - 1 || py !in 1 until h - 1) continue
                var on = false
                for (dy in -1..1) for (dx in -1..1) if (mag[(py + dy) * w + px + dx] >= edge) on = true
                if (on) hit++
            }
            cands += Circle(cx.toFloat(), cy.toFloat(), r, hit.toFloat() / n)
        }
        // The outer rim of a lid beats a ring inside its design: among circles nearly as good as the best, the largest
        val top1 = cands.maxOfOrNull { it.score } ?: return null
        best = cands.filter { it.score >= top1 * 0.9f }.maxByOrNull { it.r }
        // A rim on an edge only counts when edges are rare elsewhere: in noise or texture every circle looks covered
        var edges = 0
        for (v in mag) if (v >= edge) edges++
        val density = edges.toFloat() / mag.size
        // The check is on the first circle; growing only finds the frame's size
        val passed = best?.let { it.score >= MIN_SCORE && it.score >= density * 2.5f } == true
        val first = best ?: return null
        // A lid's metal frame is a second ring just outside the coloured design: grow to the outermost clear rim
        best?.takeIf { it.score >= MIN_SCORE && it.score >= density * 2.5f }?.let { b ->
            var grown: Circle = b
            var r = b.r + 2
            while (r <= min(b.r * 1.35f, rMax.toFloat() * 1.1f)) {
                for (dy in -2..2) for (dx in -2..2) {
                    val sc = rim(mag, w, h, edge, b.cx + dx, b.cy + dy, r)
                    if (sc >= b.score * 0.7f && sc >= MIN_SCORE) grown = Circle(b.cx + dx, b.cy + dy, r, sc)
                }
                r += 2
            }
            best = grown
        }
        return best?.let { Full(it, first, density, passed, Grad(mag, gx, gy, edge)) }
    }

    /** The share of the circle's rim that sits on an edge. */
    private fun rim(mag: FloatArray, w: Int, h: Int, edge: Float, cx: Float, cy: Float, r: Float): Float {
        var hit = 0; var seen = 0; val n = 90
        for (t in 0 until n) {
            val ang = 2 * Math.PI * t / n
            val px = (cx + r * cos(ang)).roundToInt(); val py = (cy + r * sin(ang)).roundToInt()
            if (px !in 1 until w - 1 || py !in 1 until h - 1) continue
            seen++
            var on = false
            for (dy in -1..1) for (dx in -1..1) if (mag[(py + dy) * w + px + dx] >= edge) on = true
            if (on) hit++
        }
        return if (seen < n / 2) 0f else hit.toFloat() / n
    }

    /** The cover in [bmp], or null when no clear circle is found. */
    fun find(bmp: Bitmap): Circle? {
        val (gray, w, h, s) = small(bmp)
        val c = detect(gray, w, h) ?: return null
        return Circle(c.cx / s, c.cy / s, c.r / s, c.score)
    }

    private data class Small(val gray: IntArray, val w: Int, val h: Int, val s: Float)

    private fun small(bmp: Bitmap): Small {
        val s = WORK.toFloat() / max(bmp.width, bmp.height)
        val small = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * s).roundToInt()), max(1, (bmp.height * s).roundToInt()), true)
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        val gray = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
        val out = Small(gray, small.width, small.height, s)
        if (small !== bmp) small.recycle()
        return out
    }

    /**
     * The cover's rim as an ellipse, at [WORK] scale in [bmp]'s pixels: a cover seen at a slant ([plan]). A cover
     * seen straight on comes back with [Ellipse.a] equal to [Ellipse.b], on the circle [find] gives.
     */
    fun findRim(bmp: Bitmap): Ellipse? {
        val (gray, w, h, s) = small(bmp)
        val e = plan(gray, w, h) ?: return null
        return Ellipse(e.cx / s, e.cy / s, e.a / s, e.b / s, e.angle)
    }

    /** The cover cut out as a circle, transparent outside; one seen at a slant made round first. Null when unsure. */
    fun crop(bmp: Bitmap): Bitmap? {
        val e = findRim(bmp) ?: return null
        val grow = 1.03f
        val m = e.toCircle(grow)
        val r = (e.a * grow).roundToInt()
        val side = 2 * r
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawCircle(r.toFloat(), r.toFloat(), r.toFloat(), paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val matrix = android.graphics.Matrix().apply { setValues(floatArrayOf(m[0], m[1], m[2], m[3], m[4], m[5], 0f, 0f, 1f)) }
        canvas.drawBitmap(bmp, matrix, paint)
        return out
    }

    /** Below this ratio a cover is cut as seen at a slant; above it, as the circle [detect] finds (as before 2026-12-22). */
    const val SLANT = 0.95f
    /** Share of the traced rim the ellipse must sit on, and of it on a clear edge, to be trusted. */
    const val RIM_SHARE = 0.6f
    const val RIM_STRONG = 0.85f

    /**
     * Where to cut the cover in [gray] ([w] by [h]): its rim as an ellipse (owner, 2026-12-22: a cover at a random angle
     * "should show up as a circle"). Covers are always round, so an oval rim means the photo was taken at a slant. The
     * circle [raw] finds gives the centre and size; around it the strongest closed rim is traced ray by ray ([trace])
     * and an ellipse fitted to it. A clear oval rim (ratio below [SLANT]) is the cut; else the circle, as before. Null
     * when neither is sure, so the photo opens in the edit screen; also when the rim looks clearly oval but is not
     * clear enough to cut by (below [UNSURE_SLANT]), or does not match the circle ([disagree]): the circle would cut a
     * slanted cover wrong. Pure, for tests.
     */
    fun plan(gray: IntArray, w: Int, h: Int): Ellipse? {
        val r = raw(gray, w, h) ?: return null
        val (c, _, passed) = r
        val rim = tilted(gray, w, h, c)
        if (rim != null && rim.sure && rim.e.ratio < SLANT) return refined(gray, w, h, rim.e)
        if (rim != null && !rim.sure && (rim.e.ratio < UNSURE_SLANT || disagree(c, rim.e))) return null
        return if (passed) Ellipse(c.cx, c.cy, c.r, c.r, 0f) else null
    }

    /**
     * Whether circle [c] and an unsure rim [e] are not the same cover: centres apart by more than a tenth of the rim, or
     * the circle not between the rim's half axes (give or take a tenth): the circle may have caught only part of the lid.
     */
    internal fun disagree(c: Circle, e: Ellipse): Boolean =
        hypot(c.cx - e.cx, c.cy - e.cy) > 0.1f * e.a || c.r < 0.9f * e.b || c.r > 1.1f * e.a

    /**
     * [e] checked once more: the picture made round by it ([roundOut]) is traced again, and what is left of the slant
     * taken out too. A cover seen in perspective is not quite an ellipse, so the first fit can leave a few percent.
     */
    private fun refined(gray: IntArray, w: Int, h: Int, e: Ellipse): Ellipse {
        val side = (2 * e.a * 1.25f).roundToInt()
        if (side < 16) return e
        val round = roundOut(gray, w, h, e, side)
        val again = tilted(round, side, side, Circle(side / 2f, side / 2f, e.a, 1f))?.takeIf { it.sure }?.e ?: return e
        if (again.ratio >= 0.995f) return e
        // The second rim, back in the photo
        val m = e.toCircle(); val shift = side / 2f - e.a
        val det = m[0] * m[4] - m[1] * m[3]
        val n = 72; val xs = FloatArray(n); val ys = FloatArray(n)
        for (k in 0 until n) {
            val (px, py) = again.point(2 * Math.PI * k / n)
            val x = px - shift - m[2]; val y = py - shift - m[5]
            xs[k] = (m[4] * x - m[1] * y) / det; ys[k] = (-m[3] * x + m[0] * y) / det
        }
        val back = Ellipse.fit(xs, ys, n, e.cx, e.cy) ?: return e
        // Kept only when it is a small correction of the same rim
        return if (kotlin.math.abs(back.cx - e.cx) < 0.1f * e.a && kotlin.math.abs(back.a - e.a) < 0.15f * e.a && back.ratio >= 0.4f) back else e
    }

    /**
     * [gray] ([w] by [h]) as a slanted cover is cut: ellipse [e] made a circle of its long half axis in the middle of a
     * [side] square, the picture's edge pixels repeated past it. Pure, for tests.
     */
    fun roundOut(gray: IntArray, w: Int, h: Int, e: Ellipse, side: Int): IntArray {
        val m = e.toCircle()
        val shift = side / 2f - e.a
        val det = m[0] * m[4] - m[1] * m[3]
        return IntArray(side * side) { i ->
            val x = i % side - shift - m[2]; val y = i / side - shift - m[5]
            val sx = ((m[4] * x - m[1] * y) / det).roundToInt().coerceIn(0, w - 1); val sy = ((-m[3] * x + m[0] * y) / det).roundToInt().coerceIn(0, h - 1)
            gray[sy * w + sx]
        }
    }

    /**
     * For the editor: the cover's rim as best it can be traced, sure or not, in [bmp]'s pixels; null when there is no
     * trace at all. The editor opens an unsure slanted cover in Circle with Free on it, for the corners to be set by hand.
     */
    fun traceRim(bmp: Bitmap): Ellipse? {
        val (gray, w, h, s) = small(bmp)
        val c = raw(gray, w, h)?.first ?: return null
        val e = tilted(gray, w, h, c)?.e ?: return null
        return Ellipse(e.cx / s, e.cy / s, e.a / s, e.b / s, e.angle)
    }

    /**
     * The rim around [seed] as an ellipse, sized to the cover's outer edge: the clearest trace, [Rim.sure] when it is
     * clear enough to cut by. Null when nothing is traced (the trace wanders off the picture, or too little is on an edge).
     */
    fun tilted(gray: IntArray, w: Int, h: Int, seed: Circle): Rim? {
        val gx = FloatArray(w * h); val gy = FloatArray(w * h); val mag = FloatArray(w * h)
        var maxMag = 0f
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            fun p(dx: Int, dy: Int) = gray[(y + dy) * w + x + dx].toFloat()
            val sx = (p(1, -1) + 2 * p(1, 0) + p(1, 1)) - (p(-1, -1) + 2 * p(-1, 0) + p(-1, 1))
            val sy = (p(-1, 1) + 2 * p(0, 1) + p(1, 1)) - (p(-1, -1) + 2 * p(0, -1) + p(1, -1))
            val i = y * w + x
            gx[i] = sx; gy[i] = sy; mag[i] = hypot(sx, sy); if (mag[i] > maxMag) maxMag = mag[i]
        }
        if (maxMag == 0f || seed.r < 4f) return null
        val edge = maxMag * 0.25f
        var best: Pair<Ellipse, Float>? = null
        // The best trace even when it isn't clear enough to cut by: an unsure oval still says the cover is at a slant
        var loose: Pair<Ellipse, Float>? = null
        // Two reaches and two step sizes: a near rim traced tightly, a steep one allowed to swing further
        for ((lo, hi, jump) in listOf(Triple(0.55f, 1.5f, 1), Triple(0.5f, 1.8f, 1), Triple(0.55f, 1.5f, 2), Triple(0.5f, 1.8f, 2))) {
            val t = trace(gx, gy, mag, w, h, seed, lo, hi, jump)
            val strong = BooleanArray(RAYS) { t.inside[it] && t.strength[it] >= edge * 0.7f }
            val nStrong = strong.count { it }
            if (nStrong < 40 || t.inside.any { !it }) continue
            var keep = strong.copyOf()
            var e: Ellipse? = null
            repeat(4) {
                val xs = FloatArray(RAYS); val ys = FloatArray(RAYS); var n = 0
                for (k in 0 until RAYS) if (keep[k]) { xs[n] = t.xs[k]; ys[n] = t.ys[k]; n++ }
                e = Ellipse.fit(xs, ys, n, seed.cx, seed.cy) ?: return@repeat
                val f = e!!
                val scale = sqrt(f.a * f.b)
                keep = BooleanArray(RAYS) { strong[it] && kotlin.math.abs(f.reach(t.xs[it], t.ys[it]) - 1f) * scale < 1.5f }
            }
            val f = e ?: continue
            val share = keep.count { it }.toFloat() / RAYS
            if (loose == null || share > loose.second) loose = f to share
            if (nStrong.toFloat() / RAYS < RIM_STRONG || share < RIM_SHARE) continue
            if (best == null || share > best.second) best = f to share
        }
        val found = (best ?: loose)?.first ?: return null
        if (found.ratio < 0.4f) return null
        // An inner ring of the lid has the same slant: grow it to the outer edge the circle found (that circle sits
        // between the rim's short and long half axes), never past the picture
        val outer = 2 * seed.r / (1 + found.ratio)
        var k = (outer / found.a).coerceIn(1f, 1.6f)
        while (k > 1f && !found.scaled(k).inside(w, h)) k -= 0.02f
        return Rim(found.scaled(max(1f, k)), best != null)
    }

    /** A traced rim: [sure] when clear enough to cut by ([RIM_SHARE], [RIM_STRONG]). */
    data class Rim(val e: Ellipse, val sure: Boolean)

    /** An unsure trace flatter than this means the cover is at a slant: the circle isn't cut, the editor opens. */
    const val UNSURE_SLANT = 0.92f

    private const val RAYS = 180

    private class Trace(val xs: FloatArray, val ys: FloatArray, val strength: FloatArray, val inside: BooleanArray)

    /**
     * The strongest closed path around [seed]'s centre, one point per ray ([RAYS] rays), between [lo] and [hi] times its
     * radius, stepping at most [jump] pixels out or in from one ray to the next: dynamic programming over a turn and a
     * half, the middle turn kept so it closes on itself. Strength is the edge across the ray; outer edges are
     * favoured a little, so the lid's rim wins over a ring of its design.
     */
    private fun trace(gx: FloatArray, gy: FloatArray, mag: FloatArray, w: Int, h: Int, seed: Circle, lo: Float, hi: Float, jump: Int): Trace {
        val r0 = lo * seed.r
        val nr = max(2, (hi * seed.r - r0).toInt() + 1)
        val radial = Array(RAYS) { FloatArray(nr) }
        val inside = Array(RAYS) { BooleanArray(nr) }
        var top = 1e-9f
        for (i in 0 until RAYS) {
            val t = 2 * Math.PI * i / RAYS
            val dx = cos(t).toFloat(); val dy = sin(t).toFloat()
            for (j in 0 until nr) {
                val x = seed.cx + (r0 + j) * dx; val y = seed.cy + (r0 + j) * dy
                if (x < 1 || y < 1 || x >= w - 2 || y >= h - 2) continue
                val p = y.roundToInt() * w + x.roundToInt()
                inside[i][j] = true
                radial[i][j] = kotlin.math.abs(gx[p] * dx + gy[p] * dy)
                if (radial[i][j] > top) top = radial[i][j]
            }
        }
        val total = RAYS + RAYS / 2
        val acc = Array(total) { FloatArray(nr) }
        val back = Array(total) { IntArray(nr) }
        fun cost(t: Int, j: Int) = radial[t % RAYS][j] / top + 0.3f * j / nr
        for (j in 0 until nr) acc[0][j] = cost(0, j)
        for (t in 1 until total) for (j in 0 until nr) {
            var bv = acc[t - 1][j]; var bj = j
            for (d in 1..jump) {
                if (j - d >= 0 && acc[t - 1][j - d] > bv) { bv = acc[t - 1][j - d]; bj = j - d }
                if (j + d < nr && acc[t - 1][j + d] > bv) { bv = acc[t - 1][j + d]; bj = j + d }
            }
            acc[t][j] = bv + cost(t, j); back[t][j] = bj
        }
        val path = IntArray(total)
        path[total - 1] = (0 until nr).maxByOrNull { acc[total - 1][it] }!!
        for (t in total - 1 downTo 1) path[t - 1] = back[t][path[t]]
        val xs = FloatArray(RAYS); val ys = FloatArray(RAYS); val st = FloatArray(RAYS); val ins = BooleanArray(RAYS)
        for (k in 0 until RAYS) {
            val t = RAYS / 4 + k; val i = t % RAYS; val j = path[t]
            val a = 2 * Math.PI * i / RAYS
            xs[i] = (seed.cx + (r0 + j) * cos(a)).toFloat(); ys[i] = (seed.cy + (r0 + j) * sin(a)).toFloat()
            st[i] = radial[i][j]; ins[i] = inside[i][j]
        }
        return Trace(xs, ys, st, ins)
    }
}
