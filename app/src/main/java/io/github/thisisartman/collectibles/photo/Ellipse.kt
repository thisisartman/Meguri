package io.github.thisisartman.collectibles.photo

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An ellipse in picture pixels: centre [cx], [cy], half axes [a] (the long one) and [b], the long axis at [angle]
 * radians from the x axis. A round thing seen at a slant shows as one (owner, 2026-12-22: "a manhole cover photographed
 * at a random angle should show up as a circle"), and so does an oval stamp.
 */
data class Ellipse(val cx: Float, val cy: Float, val a: Float, val b: Float, val angle: Float) {
    /** Short axis over long axis: 1 for a circle seen straight on. */
    val ratio get() = if (a <= 0f) 0f else b / a

    /** The same ellipse made [k] times bigger about its centre. */
    fun scaled(k: Float) = Ellipse(cx, cy, a * k, b * k, angle)

    /** Where the ellipse's point at parameter [t] (radians) is. */
    fun point(t: Double): Pair<Float, Float> {
        val ex = a * cos(t); val ey = b * sin(t)
        val c = cos(angle.toDouble()); val s = sin(angle.toDouble())
        return (cx + ex * c - ey * s).toFloat() to (cy + ex * s + ey * c).toFloat()
    }

    /** How far out [x], [y] is: 1 on the ellipse, less inside. */
    fun reach(x: Float, y: Float): Float {
        val c = cos(angle); val s = sin(angle)
        val u = (x - cx) * c + (y - cy) * s; val v = -(x - cx) * s + (y - cy) * c
        return sqrt((u / a) * (u / a) + (v / b) * (v / b))
    }

    /** Whether the whole ellipse lies inside a [w] by [h] picture, [margin] pixels in from its edges. */
    fun inside(w: Int, h: Int, margin: Float = 0f): Boolean = (0 until 72).all { k ->
        val (x, y) = point(2 * Math.PI * k / 72)
        x >= margin && y >= margin && x <= w - margin && y <= h - margin
    }

    /**
     * The picture-to-cut map that makes this ellipse a circle of radius [a] times [grow] in a square of that diameter:
     * the short axis is stretched by a / b, nothing else changes shape. Six values a, b, c, d, e, f: x' = a x + b y + c,
     * y' = d x + e y + f (as [EditGeometry.affine]).
     */
    fun toCircle(grow: Float = 1f): FloatArray {
        val r = a * grow
        val c = cos(angle); val s = sin(angle)
        val k = if (b > 0f) a / b else 1f
        // Into the ellipse's own frame (u along the long axis), stretch v by k, back to the picture's axes, centre at r, r
        val m00 = c; val m01 = s; val m10 = -s * k; val m11 = c * k
        val a0 = c * m00 - s * m10; val a1 = c * m01 - s * m11
        val b0 = s * m00 + c * m10; val b1 = s * m01 + c * m11
        return floatArrayOf(a0, a1, r - (a0 * cx + a1 * cy), b0, b1, r - (b0 * cx + b1 * cy))
    }

    companion object {
        /**
         * The ellipse that best fits the points ([xs], [ys]) by least squares on the conic A x² + B xy + C y² + D x +
         * E y = 1 about ([ox], [oy]), which must be inside it. Null when the points make no ellipse.
         */
        fun fit(xs: FloatArray, ys: FloatArray, n: Int, ox: Float, oy: Float): Ellipse? {
            if (n < 5) return null
            val m = Array(5) { DoubleArray(6) }
            for (i in 0 until n) {
                val x = (xs[i] - ox).toDouble(); val y = (ys[i] - oy).toDouble()
                val row = doubleArrayOf(x * x, x * y, y * y, x, y)
                for (r in 0 until 5) { for (c in 0 until 5) m[r][c] += row[r] * row[c]; m[r][5] += row[r] }
            }
            val s = solve(m) ?: return null
            return fromConic(s[0], s[1], s[2], s[3], s[4], ox, oy)
        }

        /** Gauss-Jordan on an n by n+1 system; null when singular. */
        internal fun solve(m: Array<DoubleArray>): DoubleArray? {
            val n = m.size
            for (c in 0 until n) {
                var p = c
                for (r in c + 1 until n) if (abs(m[r][c]) > abs(m[p][c])) p = r
                if (abs(m[p][c]) < 1e-12) return null
                val t = m[c]; m[c] = m[p]; m[p] = t
                for (r in 0 until n) if (r != c) {
                    val f = m[r][c] / m[c][c]
                    for (k in c..n) m[r][k] -= f * m[c][k]
                }
            }
            return DoubleArray(n) { m[it][n] / m[it][it] }
        }

        /** The conic A x² + B xy + C y² + D x + E y = 1 (about [ox], [oy]) as an ellipse; null if it isn't one. */
        fun fromConic(A: Double, B: Double, C: Double, D: Double, E: Double, ox: Float, oy: Float): Ellipse? {
            val den = B * B - 4 * A * C
            if (den >= 0) return null
            val x0 = (2 * C * D - B * E) / den; val y0 = (2 * A * E - B * D) / den
            val fc = A * x0 * x0 + B * x0 * y0 + C * y0 * y0 + D * x0 + E * y0 - 1
            if (fc >= 0) return null
            // Eigenvalues of [[A, B/2], [B/2, C]]
            val tr = A + C; val dif = sqrt((A - C) * (A - C) + B * B)
            val l1 = (tr - dif) / 2; val l2 = (tr + dif) / 2
            if (l1 <= 0 || l2 <= 0) return null
            val big = sqrt(-fc / l1); val small = sqrt(-fc / l2)
            // The long axis lies along the smaller eigenvalue's direction
            var ang = if (abs(B) < 1e-12) (if (A <= C) 0.0 else Math.PI / 2) else atan2(l1 - A, B / 2)
            // An axis has no direction: keep it within a half turn about level
            while (ang > Math.PI / 2) ang -= Math.PI
            while (ang <= -Math.PI / 2) ang += Math.PI
            return Ellipse((x0 + ox).toFloat(), (y0 + oy).toFloat(), big.toFloat(), small.toFloat(), ang.toFloat())
        }

        /** The ellipse of a patch's second moments ([m], [w] wide): a filled ellipse gives itself back. Null when empty. */
        fun ofPatch(m: BooleanArray, w: Int): Ellipse? {
            var n = 0; var sx = 0.0; var sy = 0.0
            for (i in m.indices) if (m[i]) { n++; sx += i % w; sy += i / w }
            if (n < 5) return null
            val cx = sx / n; val cy = sy / n
            var xx = 0.0; var yy = 0.0; var xy = 0.0
            for (i in m.indices) if (m[i]) { val dx = i % w - cx; val dy = i / w - cy; xx += dx * dx; yy += dy * dy; xy += dx * dy }
            xx /= n; yy /= n; xy /= n
            val tr = xx + yy; val d = sqrt(max(0.0, tr * tr / 4 - (xx * yy - xy * xy)))
            val l1 = tr / 2 + d; val l2 = max(0.0, tr / 2 - d)
            return Ellipse(cx.toFloat(), cy.toFloat(), (2 * sqrt(l1)).toFloat(), (2 * sqrt(l2)).toFloat(), (0.5 * atan2(2 * xy, xx - yy)).toFloat())
        }
    }
}

/**
 * Whether what is around an ellipse is white paper (owner, 2026-12-22: "if there's white background then it's a
 * stamp"): an oval on paper is a stamp and keeps its shape; on anything else (asphalt, paving, a wall, a card's print)
 * it is a round thing seen at a slant, straightened to a circle. Paper is bright next to the rest of the picture, of
 * one colour (a colour cast is fine) and smooth: light concrete is as bright but grainy. Measured on a picture about
 * 240 pixels on its long side. Pure, for tests.
 */
object Backdrop {
    /** The ring looked at: from this far out of the ellipse... */
    private const val FROM = 1.12f
    /** ...to this far. */
    private const val TO = 1.35f

    /** [argb] is [w] by [h], about 240 px on its long side; [e] in its pixels. */
    fun isPaper(argb: IntArray, w: Int, h: Int, e: Ellipse): Boolean {
        val f = facts(argb, w, h, e) ?: return false
        return f.bright >= 0.85f && f.grain <= 1.0f && f.spread <= 24f
    }

    /** What the ring is like: share of it bright, its grain and how much its colour varies. */
    data class Facts(val bright: Float, val grain: Float, val spread: Float)

    fun facts(argb: IntArray, w: Int, h: Int, e: Ellipse): Facts? {
        fun lum(c: Int) = (((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255)) / 3f
        val lums = FloatArray(argb.size) { lum(argb[it]) }
        val top = lums.copyOf().also { it.sort() }[(lums.size * 0.98f).toInt().coerceAtMost(lums.size - 1)]
        val ring = ArrayList<Int>()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val r = e.reach(x.toFloat(), y.toFloat())
            if (r in FROM..TO) ring += y * w + x
        }
        if (ring.size < 30) return null
        var bright = 0
        val grains = FloatArray(ring.size); val rs = IntArray(ring.size); val gs = IntArray(ring.size); val bs = IntArray(ring.size)
        ring.forEachIndexed { k, i ->
            if (lums[i] >= 0.75f * top) bright++
            var s = 0f
            for (dy in -1..1) for (dx in -1..1) s += lums[i + dy * w + dx]
            grains[k] = abs(lums[i] - s / 9f)
            val c = argb[i]; rs[k] = (c shr 16) and 255; gs[k] = (c shr 8) and 255; bs[k] = c and 255
        }
        fun med(a: IntArray) = a.copyOf().also { it.sort() }[a.size / 2]
        val mr = med(rs); val mg = med(gs); val mb = med(bs)
        val spread = FloatArray(ring.size) { (abs(rs[it] - mr) + abs(gs[it] - mg) + abs(bs[it] - mb)).toFloat() }
        grains.sort(); spread.sort()
        return Facts(bright.toFloat() / ring.size, grains[ring.size / 2], spread[ring.size / 2])
    }

    /** [argb] ([w] by [h]) halved until its long side is at most [long]; the new size with it. */
    fun shrink(argb: IntArray, w: Int, h: Int, long: Int = 240): Triple<IntArray, Int, Int> {
        var px = argb; var cw = w; var ch = h
        while (max(cw, ch) > long * 1.5f && min(cw, ch) >= 4) {
            val nw = cw / 2; val nh = ch / 2
            val out = IntArray(nw * nh)
            for (y in 0 until nh) for (x in 0 until nw) {
                var r = 0; var g = 0; var b = 0
                for (dy in 0..1) for (dx in 0..1) { val c = px[(2 * y + dy) * cw + 2 * x + dx]; r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255 }
                out[y * nw + x] = (0xFF shl 24) or ((r / 4) shl 16) or ((g / 4) shl 8) or (b / 4)
            }
            px = out; cw = nw; ch = nh
        }
        return Triple(px, cw, ch)
    }
}
