package io.github.thisisartman.collectibles.photo

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The sums behind the edit screen's Free frame (#294; owner, 2026-11-30: "adjust the four corners yourself when
 * auto-crop gets a card or stamp wrong"; Corners merged into Free, 2026-12-01), pure for tests. A quad is eight
 * floats, the corners in order top left, top right, bottom right, bottom left, as x, y pairs in the turned picture's
 * frame (as [EditRect] is). A quad that is still an upright rectangle ([asRect]) saves as a plain crop; any other
 * shape is warped to a rectangle ([PhotoStore.render]).
 */
object EditQuad {
    const val SIZE = 8

    /** The whole [w] by [h] frame as a quad. */
    fun whole(w: Float, h: Float) = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)

    /** Every corner moved inside the [w] by [h] frame (CardTrim's corners may reach a little past the photo). */
    fun clamp(q: FloatArray, w: Float, h: Float) = FloatArray(SIZE) { i -> q[i].coerceIn(0f, if (i % 2 == 0) w else h) }

    /**
     * The rectangle a quad becomes: as wide as its top and bottom sides on average, as tall as its left and right
     * ones, scaled down so neither side is over [maxSide]. At least 1 by 1.
     */
    fun outputSize(q: FloatArray, maxSide: Int = PhotoStore.LONG_SIDE): Pair<Int, Int> {
        val w = (side(q, 0, 1) + side(q, 3, 2)) / 2
        val h = (side(q, 0, 3) + side(q, 1, 2)) / 2
        val k = if (max(w, h) > maxSide) maxSide / max(w, h) else 1f
        return max(1, (w * k).roundToInt()) to max(1, (h * k).roundToInt())
    }

    private fun side(q: FloatArray, a: Int, b: Int) = hypot(q[2 * b] - q[2 * a], q[2 * b + 1] - q[2 * a + 1])

    /**
     * Oval (2026-12-22): the quad whose sides touch ellipse [e] at the ends of its axes, corners in quad order. Warped
     * to a square ([PhotoStore.render]) it makes the ellipse a circle, as for a cover seen at a slant.
     */
    fun aroundEllipse(e: Ellipse): FloatArray {
        // Turn the axes so the frame leans no more than 45 degrees, keeping corner order
        var a = e.a; var b = e.b; var t = e.angle.toDouble()
        while (t > Math.PI / 4) { t -= Math.PI / 2; val s = a; a = b; b = s }
        while (t <= -Math.PI / 4) { t += Math.PI / 2; val s = a; a = b; b = s }
        val c = kotlin.math.cos(t).toFloat(); val s = kotlin.math.sin(t).toFloat()
        val us = floatArrayOf(-a, a, a, -a); val vs = floatArrayOf(-b, -b, b, b)
        return FloatArray(SIZE) { i ->
            val k = i / 2
            if (i % 2 == 0) e.cx + us[k] * c - vs[k] * s else e.cy + us[k] * s + vs[k] * c
        }
    }

    /**
     * [aroundEllipse] for an oval on a page that was flattened first (round 6 on the phone: the Matsudai oval stamp on
     * its card opened in Free on the card): [e] in the flat page's own units, [pageW] by [pageH], its quad taken back
     * onto the photo through [page], the page's corners in the photo (quad order). The oval inside the quad that comes
     * back is the stamp's outline on the photo. Null when the page makes no shape.
     */
    fun aroundEllipseOnPage(e: Ellipse, pageW: Float, pageH: Float, page: FloatArray): FloatArray? {
        if (page.size != SIZE || pageW <= 0f || pageH <= 0f) return null
        val m = CardTrim.homography(page) ?: return null
        val q = aroundEllipse(e)
        return FloatArray(SIZE).also { out ->
            for (k in 0 until 4) {
                val u = q[2 * k] / pageW; val v = q[2 * k + 1] / pageH
                val d = m[6] * u + m[7] * v + 1
                out[2 * k] = ((m[0] * u + m[1] * v + m[2]) / d).toFloat()
                out[2 * k + 1] = ((m[3] * u + m[4] * v + m[5]) / d).toFloat()
            }
        }
    }

    /** The oval inside quad [q], touching each side at its middle, as [n] points x, y: the circle a square would hold. */
    fun ovalOutline(q: FloatArray, n: Int = 72): FloatArray? {
        val m = CardTrim.homography(q) ?: return null
        val out = FloatArray(2 * n)
        for (k in 0 until n) {
            val t = 2 * Math.PI * k / n
            val u = 0.5 + 0.5 * kotlin.math.cos(t); val v = 0.5 + 0.5 * kotlin.math.sin(t)
            val d = m[6] * u + m[7] * v + 1
            out[2 * k] = ((m[0] * u + m[1] * v + m[2]) / d).toFloat(); out[2 * k + 1] = ((m[3] * u + m[4] * v + m[5]) / d).toFloat()
        }
        return out
    }

    /** The corner nearest [x], [y] within [slop], or null when none is that close. */
    fun nearest(q: FloatArray, x: Float, y: Float, slop: Float): Int? {
        var best: Int? = null; var bestD = slop
        for (i in 0 until 4) {
            val d = hypot(q[2 * i] - x, q[2 * i + 1] - y)
            if (d <= bestD) { best = i; bestD = d }
        }
        return best
    }

    /**
     * Whether the quad is convex and turns the right way (clockwise on screen, with y down): only such a quad warps
     * to a rectangle without folding over itself.
     */
    fun isConvex(q: FloatArray): Boolean {
        for (i in 0 until 4) {
            val a = i; val b = (i + 1) % 4; val c = (i + 2) % 4
            val cross = (q[2 * b] - q[2 * a]) * (q[2 * c + 1] - q[2 * b + 1]) - (q[2 * b + 1] - q[2 * a + 1]) * (q[2 * c] - q[2 * b])
            if (cross <= 1e-3f) return false
        }
        return true
    }

    /**
     * The quad with corner [i] moved to [x], [y], kept inside the [w] by [h] frame. A move that would fold the quad
     * (cross a side, or turn it inside out) is refused: the quad stays as it was.
     */
    fun move(q: FloatArray, i: Int, x: Float, y: Float, w: Float, h: Float): FloatArray {
        val next = q.copyOf()
        next[2 * i] = x.coerceIn(0f, w); next[2 * i + 1] = y.coerceIn(0f, h)
        return if (isConvex(next)) next else q
    }

    /** A rectangle as a quad. */
    fun fromRect(r: EditRect) = floatArrayOf(r.left, r.top, r.right, r.top, r.right, r.bottom, r.left, r.bottom)

    /** The upright box around the quad. */
    fun bounds(q: FloatArray): EditRect {
        val xs = FloatArray(4) { q[2 * it] }; val ys = FloatArray(4) { q[2 * it + 1] }
        return EditRect(xs.min(), ys.min(), xs.max(), ys.max())
    }

    /**
     * The quad as an upright rectangle when its sides are level and plumb within [eps] (frame pixels): Save then
     * cuts it as a plain crop, as Free always did. Null when the corners were moved off a rectangle: Save warps it.
     */
    fun asRect(q: FloatArray, eps: Float = 1f): EditRect? {
        if (q.size != SIZE) return null
        val level = abs(q[1] - q[3]) <= eps && abs(q[7] - q[5]) <= eps
        val plumb = abs(q[0] - q[6]) <= eps && abs(q[2] - q[4]) <= eps
        if (!level || !plumb) return null
        val r = EditRect((q[0] + q[6]) / 2, (q[1] + q[3]) / 2, (q[2] + q[4]) / 2, (q[5] + q[7]) / 2)
        return if (r.width > 0f && r.height > 0f) r else null
    }

    /**
     * The part of the quad a touch at [x], [y] holds: a corner within [cornerSlop] first (each corner its own
     * handle), then a side within [edgeSlop] (TOP is corners 0 to 1, RIGHT 1 to 2, BOTTOM 2 to 3, LEFT 3 to 0),
     * then the inside (MOVE). Null outside them all.
     */
    fun handleAt(q: FloatArray, x: Float, y: Float, cornerSlop: Float, edgeSlop: Float): Handle? {
        when (nearest(q, x, y, cornerSlop)) {
            0 -> return Handle.TOP_LEFT
            1 -> return Handle.TOP_RIGHT
            2 -> return Handle.BOTTOM_RIGHT
            3 -> return Handle.BOTTOM_LEFT
        }
        var best: Int? = null; var bestD = edgeSlop
        for (e in 0 until 4) {
            val f = (e + 1) % 4
            val d = toSegment(x, y, q[2 * e], q[2 * e + 1], q[2 * f], q[2 * f + 1])
            if (d <= bestD) { best = e; bestD = d }
        }
        return when (best) {
            0 -> Handle.TOP
            1 -> Handle.RIGHT
            2 -> Handle.BOTTOM
            3 -> Handle.LEFT
            else -> if (contains(q, x, y)) Handle.MOVE else null
        }
    }

    /** The corner a corner [Handle] holds (0 top left, then clockwise), or null for a side or the inside. */
    fun cornerOf(handle: Handle): Int? = when (handle) {
        Handle.TOP_LEFT -> 0
        Handle.TOP_RIGHT -> 1
        Handle.BOTTOM_RIGHT -> 2
        Handle.BOTTOM_LEFT -> 3
        else -> null
    }

    private fun toSegment(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val vx = bx - ax; val vy = by - ay
        val len = vx * vx + vy * vy
        val t = if (len <= 0f) 0f else (((x - ax) * vx + (y - ay) * vy) / len).coerceIn(0f, 1f)
        return hypot(x - (ax + t * vx), y - (ay + t * vy))
    }

    /** Whether [x], [y] is inside the (convex, clockwise) quad. */
    fun contains(q: FloatArray, x: Float, y: Float): Boolean {
        for (a in 0 until 4) {
            val b = (a + 1) % 4
            val cross = (q[2 * b] - q[2 * a]) * (y - q[2 * a + 1]) - (q[2 * b + 1] - q[2 * a + 1]) * (x - q[2 * a])
            if (cross < 0f) return false
        }
        return true
    }

    /**
     * The quad after a finger on side [edge] (TOP, RIGHT, BOTTOM or LEFT) moved by [dx], [dy] (frame pixels): both
     * of that side's corners move together, up or down for TOP and BOTTOM, sideways for LEFT and RIGHT, so the
     * side keeps its slant and the other two corners stay put; a rectangle stays a rectangle. Kept inside [bounds]
     * and at least [minSide] from the corners across from it. A move that would fold the quad is refused.
     */
    fun moveEdge(q: FloatArray, edge: Handle, dx: Float, dy: Float, bounds: EditRect, minSide: Float): FloatArray {
        val e = when (edge) { Handle.TOP -> 0; Handle.RIGHT -> 1; Handle.BOTTOM -> 2; Handle.LEFT -> 3; else -> return q }
        val m = min(minSide, min(bounds.width, bounds.height))
        // 1: the side moves up or down (y); 0: sideways (x)
        val axis = if (e % 2 == 0) 1 else 0
        val lo0 = if (axis == 1) bounds.top else bounds.left
        val hi0 = if (axis == 1) bounds.bottom else bounds.right
        // The side's two corners and, for each, the corner across the quad from it
        val moved = intArrayOf(e, (e + 1) % 4)
        val across = intArrayOf((e + 3) % 4, (e + 2) % 4)
        // TOP and LEFT sit at the low end; RIGHT and BOTTOM at the high end
        val lowSide = e == 0 || e == 3
        var lo = Float.NEGATIVE_INFINITY; var hi = Float.POSITIVE_INFINITY
        for (k in 0..1) {
            val v = q[2 * moved[k] + axis]; val o = q[2 * across[k] + axis]
            lo = max(lo, lo0 - v); hi = min(hi, hi0 - v)
            if (lowSide) hi = min(hi, o - m - v) else lo = max(lo, o + m - v)
        }
        val d = if (hi < lo) 0f else (if (axis == 1) dy else dx).coerceIn(lo, hi)
        if (d == 0f) return q
        val next = q.copyOf()
        for (i in moved) next[2 * i + axis] += d
        return if (isConvex(next)) next else q
    }

    /** The whole quad moved by [dx], [dy], kept wholly inside [bounds]. */
    fun moveAll(q: FloatArray, dx: Float, dy: Float, bounds: EditRect): FloatArray {
        val b = bounds(q)
        fun step(d: Float, lo: Float, hi: Float) = if (hi < lo) 0f else d.coerceIn(lo, hi)
        val sx = step(dx, bounds.left - b.left, bounds.right - b.right)
        val sy = step(dy, bounds.top - b.top, bounds.bottom - b.bottom)
        return FloatArray(SIZE) { i -> q[i] + if (i % 2 == 0) sx else sy }
    }

    /**
     * The quad after a finger on [handle] moved by [dx], [dy] (frame pixels): a corner moves on its own (kept
     * inside the [w] by [h] frame, never folding the quad), a side moves its two corners together ([moveEdge]), the
     * inside moves the whole quad ([moveAll]); sides and the inside stay inside [bounds] (the straightened photo).
     */
    fun drag(q: FloatArray, handle: Handle, dx: Float, dy: Float, w: Float, h: Float, bounds: EditRect, minSide: Float): FloatArray {
        cornerOf(handle)?.let { i -> return move(q, i, q[2 * i] + dx, q[2 * i + 1] + dy, w, h) }
        return if (handle == Handle.MOVE) moveAll(q, dx, dy, bounds) else moveEdge(q, handle, dx, dy, bounds, minSide)
    }

    /**
     * The quad after a clockwise quarter turn of a [w] by [h] frame (the new frame is [h] by [w]): each point moves
     * as the picture does, and the corners are renamed so the first is the top left on screen again.
     */
    fun turn(q: FloatArray, @Suppress("UNUSED_PARAMETER") w: Float, h: Float): FloatArray {
        val out = FloatArray(SIZE)
        for (k in 0 until 4) {
            // The new corner k is the old corner before it (the old bottom left becomes the top left)
            val from = (k + 3) % 4
            out[2 * k] = h - q[2 * from + 1]
            out[2 * k + 1] = q[2 * from]
        }
        return out
    }

    /** A quad in the frame as shares of it (0..1), for [PhotoEdit.quad], and back. */
    fun toShares(q: FloatArray, w: Float, h: Float): List<Float> = List(SIZE) { i -> q[i] / if (i % 2 == 0) w else h }
    fun fromShares(q: List<Float>, w: Float, h: Float) = FloatArray(SIZE) { i -> q[i] * if (i % 2 == 0) w else h }
}
