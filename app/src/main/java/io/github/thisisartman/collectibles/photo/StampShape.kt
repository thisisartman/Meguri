package io.github.thisisartman.collectibles.photo

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How a stamp photo is cut, by the stamp's shape (#221; owner, 2026-11-28: "if the stamp is a circle, cut a circle
 * that fills the picture; if it's a square, keep a square with a little white around it"; unsure, keep it whole).
 * A goshuin is cut to its page, a rectangle, as a square with a little white around it. Pure Kotlin on row-major
 * ARGB, so it is tested on a laptop and run over the owner's photos there; [StampCrop] does the phone's side.
 */
object StampShape {
    enum class Shape { ROUND, SQUARE, OVAL, UNSURE }

    /**
     * What to cut: [square] is the picture's frame, as shares of the photo's width and height (it may reach past
     * the photo, where it is white); [shape] ROUND cuts a circle filling it, SQUARE keeps the square, OVAL cuts the
     * oval [ellipse] (owner, 2026-12-22: "some stamps are ellipses"); [clean] repaints the stamp in its ink's colour on
     * white paper, as the notebook does (a goshuin keeps its colours).
     *
     * [page]: a page seen at a slant with all its edges in the photo is straightened first: its corners (top left, top
     * right, bottom right, bottom left) as shares of the photo, flattened to a page [pageAspect] wide for 1 high; then
     * [square] and [ellipse] are shares of that flat page. [ellipse]: the stamp's own outline ([Shares]), set for an
     * OVAL and for a round thing [straighten]ed from a slant (an oval not on white paper, [Backdrop]); the cut is
     * turned so its long axis lies level. [fit]: how round the stamp's patch is on the page as cut (for tests).
     */
    data class Plan(
        val shape: Shape, val square: StampFind.Box, val clean: Boolean,
        val ellipse: Shares? = null, val straighten: Boolean = false,
        val page: List<Float>? = null, val pageAspect: Float = 1f,
        val fit: Float? = null,
    )

    /** An ellipse as shares of a picture [w] by [h]: centre by width and height, both half axes by the width. */
    data class Shares(val cx: Float, val cy: Float, val a: Float, val b: Float, val angle: Float) {
        fun of(w: Float, h: Float) = Ellipse(cx * w, cy * h, a * w, b * w, angle)

        companion object {
            fun of(e: Ellipse, w: Int, h: Int) = Shares(e.cx / w, e.cy / h, e.a / w, e.b / w, e.angle)
        }
    }

    /** The white around a square stamp or a page, as a share of its longer side, each way. */
    const val MARGIN = 0.06f
    /** A round stamp's circle sits just outside its rim. */
    const val ROUND_PAD = 0.02f

    /**
     * A patch's shape from its facts: a disk fills about 0.785 of its box and leaves the box's corners empty; a
     * square or rectangle, even with rounded corners, fills 0.88 or more. Anything else (an oval, writing joined
     * to the stamp, a torn print, a neighbour's edge) is unsure (owner, 2026-11-28: unsure, keep it whole).
     */
    fun shapeOf(width: Int, height: Int, area: Int, corners: Float): Shape {
        if (width <= 0 || height <= 0) return Shape.UNSURE
        val fill = area.toFloat() / (width.toFloat() * height)
        val aspect = width.toFloat() / height
        return when {
            fill >= 0.88f -> Shape.SQUARE
            // Corners all but empty: on the owner's photos real round stamps leave at most 0.01 there, and a
            // squarish one with a round design (Okachimachi) 0.26
            fill in 0.70f..0.86f && corners < 0.15f && aspect in 0.88f..1.14f -> Shape.ROUND
            else -> Shape.UNSURE
        }
    }

    fun shapeOf(b: StampFind.Blob): Shape = shapeOf(b.width, b.height, b.area, b.corners)

    /** The frame around a patch at [x0]..[x1], [y0]..[y1] (pixels, inclusive) of a [w] by [h] photo, as shares. */
    fun frame(shape: Shape, x0: Int, y0: Int, x1: Int, y1: Int, w: Int, h: Int): StampFind.Box {
        val cx = (x0 + x1 + 1) / 2f; val cy = (y0 + y1 + 1) / 2f
        val long = max(x1 - x0 + 1, y1 - y0 + 1).toFloat()
        val side = if (shape == Shape.ROUND) long * (1 + 2 * ROUND_PAD) else long * (1 + 2 * MARGIN)
        return StampFind.Box((cx - side / 2) / w, (cy - side / 2) / h, (cx + side / 2) / w, (cy + side / 2) / h)
    }

    /** How a stamp photo ([argb], [w] by [h], small) is cut; null when it isn't a page with a stamp of a clear shape. */
    fun stampPlan(argb: IntArray, w: Int, h: Int): Plan? {
        if (!StampFind.isPage(argb)) return null
        // A page at a slant with its edges in view is flattened first, so a round stamp on it is round again
        pageQuad(argb, w, h)?.let { q ->
            val aspect = CardTrim.cardAspect(q, w, h, LENS)?.takeIf { it in 0.3f..3.5f } ?: sideAspect(q)
            val ph = ((side(q, 1, 2) + side(q, 3, 0)) / 2).roundToInt().coerceIn(8, 2 * max(w, h))
            val pw = (ph * aspect).roundToInt().coerceIn(8, 3 * max(w, h))
            val flat = warp(argb, w, h, q, pw, ph) ?: return@let
            planOn(flat, pw, ph)?.let { p ->
                return p.copy(page = List(8) { i -> q[i] / if (i % 2 == 0) w else h }, pageAspect = pw.toFloat() / ph)
            }
        }
        return planOn(argb, w, h)
    }

    /** The stamp on a page seen straight on: [shapeOf] as before, and an oval stamp ([ovalOf]) where that is unsure. */
    private fun planOn(argb: IntArray, w: Int, h: Int): Plan? {
        val (b, mask) = StampFind.mainPatch(argb, w, h) ?: return null
        val shape = shapeOf(b)
        val outline = outline(mask, w, h)
        if (shape != Shape.UNSURE) return Plan(shape, frame(shape, b.x0, b.y0, b.x1, b.y1, w, h), clean = true, fit = outline?.ratio)
        val e = outline?.takeIf { ovalOf(it, mask, w, h) } ?: return null
        // Owner, 2026-12-22: "if there's white background then it's a stamp", an oval stamp kept oval; on anything
        // else it is a round thing seen at a slant, made round
        val (small, sw, sh) = Backdrop.shrink(argb, w, h)
        val k = sw.toFloat() / w
        val paper = Backdrop.isPaper(small, sw, sh, Ellipse(e.cx * k, e.cy * k, e.a * k, e.b * k, e.angle))
        val side = 2 * e.a * (1 + 2 * ROUND_PAD)
        val box = StampFind.Box((e.cx - side / 2) / w, (e.cy - side / 2) / h, (e.cx + side / 2) / w, (e.cy + side / 2) / h)
        return if (paper) Plan(Shape.OVAL, box, clean = true, ellipse = Shares.of(e, w, h), fit = e.ratio)
        else Plan(Shape.ROUND, box, clean = true, ellipse = Shares.of(e, w, h), straighten = true, fit = 1f)
    }

    /** The lens taken for a phone's main camera, as a share of the picture's diagonal ([CardTrim.cardAspect]). */
    private const val LENS = 0.6f

    /** An oval: rounder than this is a circle (left to [shapeOf]); flatter than [MIN_OVAL] is not a stamp's oval. */
    const val MAX_OVAL = 0.92f
    const val MIN_OVAL = 0.4f

    /**
     * The patch's outline as an ellipse: thin joins to writing or the photo's edge opened away first (a little under
     * 3% of the page), then its second moments. Null when nothing is left.
     */
    internal fun outline(mask: BooleanArray, w: Int, h: Int): Ellipse? {
        val k = max(2, (min(w, h) * 0.03f).roundToInt())
        val opened = dilate(erode(mask, w, h, k), w, h, k)
        val labels = IntArray(w * h)
        val biggest = StampFind.patchesOfAny(opened, w, h, labels) ?: return null
        return Ellipse.ofPatch(BooleanArray(w * h) { labels[it] == biggest }, w)
    }

    /**
     * Whether the patch is an oval stamp: its outline fills its ellipse (overlap of 0.9 or more), sits on it all round
     * (three rays in four from the centre meet its edge within 6% of the ellipse; a picture or a locomotive inside a
     * faint ring does not), and is flatter than a circle. Tuned on the owner's 91 stamp photos, where only the
     * Matsudai Furusato Kaikan stamp passes (0.83; next 0.64).
     */
    internal fun ovalOf(e: Ellipse, mask: BooleanArray, w: Int, h: Int): Boolean {
        if (e.ratio !in MIN_OVAL..MAX_OVAL || e.b < 4f) return false
        var both = 0; var either = 0
        for (i in mask.indices) {
            val inE = e.reach((i % w).toFloat(), (i / w).toFloat()) <= 1f
            if (inE && mask[i]) both++
            if (inE || mask[i]) either++
        }
        if (either == 0 || both.toFloat() / either < 0.9f) return false
        var ok = 0; val n = 120
        for (k in 0 until n) {
            val t = 2 * Math.PI * k / n
            val dx = kotlin.math.cos(t).toFloat(); val dy = kotlin.math.sin(t).toFloat()
            val c = kotlin.math.cos(e.angle); val s = kotlin.math.sin(e.angle)
            val u = dx * c + dy * s; val v = -dx * s + dy * c
            val re = 1f / sqrt((u / e.a) * (u / e.a) + (v / e.b) * (v / e.b))
            var last = 0f; var r = 0f
            while (r < re * 1.4f) {
                val x = (e.cx + r * dx).roundToInt(); val y = (e.cy + r * dy).roundToInt()
                if (x !in 0 until w || y !in 0 until h) break
                if (mask[y * w + x]) last = r
                r += 0.5f
            }
            if (kotlin.math.abs(last - re) <= 0.06f * re) ok++
        }
        return ok >= n * 0.75f
    }

    private fun window(m: BooleanArray, w: Int, h: Int, k: Int): IntArray {
        val sat = IntArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var row = 0
            for (x in 0 until w) { if (m[y * w + x]) row++; sat[(y + 1) * (w + 1) + x + 1] = sat[y * (w + 1) + x + 1] + row }
        }
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val xa = max(0, x - k); val ya = max(0, y - k); val xb = min(w, x + k + 1); val yb = min(h, y + k + 1)
            sat[yb * (w + 1) + xb] - sat[ya * (w + 1) + xb] - sat[yb * (w + 1) + xa] + sat[ya * (w + 1) + xa]
        }
    }

    /** Erosion by a square of radius [k]; outside the picture counts as empty, so a join to the edge goes too. */
    private fun erode(m: BooleanArray, w: Int, h: Int, k: Int): BooleanArray {
        val n = window(m, w, h, k); val full = (2 * k + 1) * (2 * k + 1)
        return BooleanArray(w * h) { n[it] == full }
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int, k: Int): BooleanArray {
        val n = window(m, w, h, k)
        return BooleanArray(w * h) { n[it] > 0 }
    }

    private fun side(q: FloatArray, a: Int, b: Int) = kotlin.math.hypot(q[2 * b] - q[2 * a], q[2 * b + 1] - q[2 * a + 1])

    private fun sideAspect(q: FloatArray) = (side(q, 0, 1) + side(q, 3, 2)) / max(1f, side(q, 1, 2) + side(q, 3, 0))

    /**
     * The page's corners (top left, top right, bottom right, bottom left, in pixels) when the whole page is in the photo
     * and seen at a slant: its paper (taking out an even colour cast) is one patch clear of the photo's edges, a
     * four-cornered shape, with a corner at least [SLANT_DEGREES] off square. Null otherwise: a page filling the photo
     * or seen straight on is left as it is (owner, 2026-12-22: straighten by the paper's edges only when they show).
     */
    internal fun pageQuad(argb: IntArray, w: Int, h: Int): FloatArray? {
        val paper = StampFind.paperMask(argb)
        val k = max(2, (min(w, h) * 0.015f).roundToInt())
        var m = erode(dilate(paper, w, h, k), w, h, k)
        m = StampFind.fillHoles(m, w, h)
        val labels = IntArray(w * h)
        val id = StampFind.patchesOfAny(m, w, h, labels) ?: return null
        var area = 0
        var tl = -1; var br = -1; var tr = -1; var bl = -1
        for (i in labels.indices) {
            if (labels[i] != id) continue
            val x = i % w; val y = i / w
            if (x == 0 || y == 0 || x == w - 1 || y == h - 1) return null
            area++
            if (tl < 0 || x + y < tl % w + tl / w) tl = i
            if (br < 0 || x + y > br % w + br / w) br = i
            if (tr < 0 || x - y > tr % w - tr / w) tr = i
            if (bl < 0 || x - y < bl % w - bl / w) bl = i
        }
        if (area < w * h * 0.2f) return null
        val q = floatArrayOf(
            (tl % w).toFloat(), (tl / w).toFloat(), (tr % w).toFloat(), (tr / w).toFloat(),
            (br % w).toFloat(), (br / w).toFloat(), (bl % w).toFloat(), (bl / w).toFloat(),
        )
        var poly = 0f
        for (j in 0 until 4) { val n = (j + 1) % 4; poly += q[2 * j] * q[2 * n + 1] - q[2 * n] * q[2 * j + 1] }
        poly = kotlin.math.abs(poly) / 2
        if (poly <= 0f || area / poly !in 0.93f..1.07f) return null
        // Its edges really show: what is round the page is clearly darker than the page (a photo's darker corners
        // round a page that fills it are not edges)
        val lin = ArrayList<Float>(); val lout = ArrayList<Float>()
        for (i in labels.indices) {
            val c = argb[i]; val l = (((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255)) / 3f
            if (labels[i] == id) lin += l else if (!m[i]) lout += l
        }
        if (lout.size < w * h * 0.05f) return null
        lin.sort(); lout.sort()
        if (lout[lout.size / 2] > 0.7f * lin[lin.size / 2]) return null
        var worst = 0.0
        for (j in 0 until 4) {
            val p = (j + 3) % 4; val n = (j + 1) % 4
            val ax = q[2 * p] - q[2 * j]; val ay = q[2 * p + 1] - q[2 * j + 1]
            val bx = q[2 * n] - q[2 * j]; val by = q[2 * n + 1] - q[2 * j + 1]
            val cosA = (ax * bx + ay * by) / max(1e-6f, kotlin.math.hypot(ax, ay) * kotlin.math.hypot(bx, by))
            worst = max(worst, kotlin.math.abs(Math.toDegrees(kotlin.math.acos(cosA.toDouble().coerceIn(-1.0, 1.0))) - 90.0))
        }
        return q.takeIf { worst >= SLANT_DEGREES }
    }

    /** How far off square a page's corner must be before the page is flattened. */
    const val SLANT_DEGREES = 4.0

    /** [argb] ([w] by [h]) inside quad [q] flattened to [pw] by [ph] (white where it falls outside); null if [q] is degenerate. */
    internal fun warp(argb: IntArray, w: Int, h: Int, q: FloatArray, pw: Int, ph: Int): IntArray? {
        val m = CardTrim.homography(q) ?: return null
        return IntArray(pw * ph) { i ->
            val u = (i % pw + 0.5) / pw; val v = (i / pw + 0.5) / ph
            val d = m[6] * u + m[7] * v + 1
            val x = ((m[0] * u + m[1] * v + m[2]) / d).roundToInt(); val y = ((m[3] * u + m[4] * v + m[5]) / d).roundToInt()
            if (x in 0 until w && y in 0 until h) argb[y * w + x] else WHITE
        }
    }

    /** An oval's cut ([side] by [side], cleaned or not), transparent outside the oval [rx] by [ry] at its centre, with a soft edge. */
    fun ovalMask(px: IntArray, side: Int, rx: Float, ry: Float): IntArray {
        val c = side / 2f
        return IntArray(px.size) { i ->
            val dx = (i % side + 0.5f - c) / rx; val dy = (i / side + 0.5f - c) / ry
            val d = sqrt(dx * dx + dy * dy)
            // About a pixel of soft edge
            val a = ((1f - d) * min(rx, ry) + 0.5f).coerceIn(0f, 1f)
            ((a * 255).roundToInt() shl 24) or (px[i] and 0xFFFFFF)
        }
    }

    /**
     * How a goshuin photo is cut: to its page, the biggest bright, plain, rectangular patch, at least a fifth of
     * the photo. Null when there is no clear page.
     */
    fun pagePlan(argb: IntArray, w: Int, h: Int): Plan? {
        fun lum(c: Int) = (((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)) / 3f
        var m = BooleanArray(w * h) { i ->
            val c = argb[i]
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            lum(c) > 140f && mx > 0 && (mx - mn).toFloat() / mx < 0.25f
        }
        // Ink on the page leaves holes: bridge the strokes, then fill what the paper encloses
        val k = max(2, (min(w, h) * 0.015f).roundToInt())
        m = StampFind.boxFilter(StampFind.boxFilter(m, w, h, k) { it > 0 }, w, h, k) { it == (2 * k + 1) * (2 * k + 1) }
        m = StampFind.fillHoles(m, w, h)
        val p = StampFind.patches(m, w, h).firstOrNull() ?: return null
        if (p.area < w * h * 0.2f || p.area.toFloat() / (p.width.toFloat() * p.height) < 0.85f) return null
        return Plan(Shape.SQUARE, frame(Shape.SQUARE, p.x0, p.y0, p.x1, p.y1, w, h), clean = false)
    }

    /**
     * The cut picture, [side] by [side]: [region] ([rw] by [rh]) is the part of the photo inside the frame, at the
     * frame's scale, with its top left at [ox], [oy] in the frame; the rest of the frame is white. Cleaned first if
     * the plan says so; a ROUND plan is a circle filling the frame, transparent outside with a soft edge.
     */
    fun render(region: IntArray, rw: Int, rh: Int, side: Int, ox: Int, oy: Int, plan: Plan): IntArray {
        val src = if (plan.clean && rw > 2 && rh > 2) StampFind.clean(region, rw, rh) else region
        val out = IntArray(side * side) { WHITE }
        for (y in 0 until rh) {
            val ty = y + oy
            if (ty !in 0 until side) continue
            for (x in 0 until rw) {
                val tx = x + ox
                if (tx in 0 until side) out[ty * side + tx] = src[y * rw + x] or (0xFF shl 24)
            }
        }
        if (plan.shape == Shape.ROUND) {
            val c = side / 2f; val r = side / 2f
            for (y in 0 until side) for (x in 0 until side) {
                val dx = x + 0.5f - c; val dy = y + 0.5f - c
                // A one-pixel soft edge, so the rim isn't jagged
                val a = (r - sqrt(dx * dx + dy * dy) + 0.5f).coerceIn(0f, 1f)
                val i = y * side + x
                out[i] = ((a * 255).roundToInt() shl 24) or (out[i] and 0xFFFFFF)
            }
        }
        return out
    }

    private const val WHITE = 0xFFFFFFFF.toInt()
}
