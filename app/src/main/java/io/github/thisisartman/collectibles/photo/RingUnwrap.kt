package io.github.thisisartman.collectibles.photo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A round or oval stamp's outer band laid out flat (round 6 on the phone: the names on Kurosu Ten's and Matsudai's
 * stamps run round their edge and were never read). The text reader reads lines, so the ring is unrolled into a
 * strip: along it, round the stamp; across it, from one edge of the band to the other. A stamp's name across the top
 * reads clockwise with its letters' tops outward; one across the bottom reads anticlockwise with their tops inward, so
 * each gets a strip of its own ([strips]). A strip goes a little over once round, so a name across the seam is whole
 * in it. Along an oval the columns are spaced by distance round it, so letters keep their width. Pure, for tests.
 */
object RingUnwrap {
    /** The band read: from this share of the half axes out to the stamp's edge. */
    const val INNER = 0.62f
    const val OUTER = 1.0f
    /** How far round a strip goes, in turns. */
    const val TURNS = 1.25
    /** A strip's longest side. */
    const val MAX_W = 2400

    /** A strip of pixels [w] by [h]. */
    class Strip(val px: IntArray, val w: Int, val h: Int)

    /**
     * Where along an ellipse with half axes [rx], [ry] the angle parameter is for each share of the way round: a table
     * of [n] + 1 angles from 0 to 2 PI, at even distances along the outline.
     */
    internal fun evenAngles(rx: Float, ry: Float, n: Int = 1440): DoubleArray {
        val fine = 8 * n
        val len = DoubleArray(fine + 1)
        for (i in 1..fine) {
            val a = 2 * PI * (i - 1) / fine; val b = 2 * PI * i / fine
            len[i] = len[i - 1] + hypot(rx * (cos(b) - cos(a)), ry * (sin(b) - sin(a)))
        }
        val total = len[fine]
        val out = DoubleArray(n + 1)
        var j = 0
        for (k in 0..n) {
            val want = total * k / n
            while (j < fine && len[j + 1] < want) j++
            val span = len[min(fine, j + 1)] - len[j]
            val f = if (span <= 0.0) 0.0 else (want - len[j]) / span
            out[k] = 2 * PI * (j + f) / fine
        }
        return out
    }

    /**
     * The angle parameter for strip column [u] of [outW]: [turns] times round, the strip's middle at [centre]
     * (radians, y down: 0 right, PI / 2 bottom), clockwise on screen when [clockwise].
     */
    internal fun angleAt(u: Int, outW: Int, centre: Double, clockwise: Boolean, turns: Double, table: DoubleArray): Double {
        val n = table.size - 1
        // Distance round from the middle, as a share of a turn: the middle's place along the outline, then on from it
        val share = turns * ((u + 0.5) / outW - 0.5)
        val mid = shareOf(centre, table)
        val at = if (clockwise) mid + share else mid - share
        // Back to the angle parameter, through the even table
        val whole = floor(at)
        val k = (at - whole) * n
        val i = k.toInt().coerceIn(0, n - 1)
        val f = k - i
        return 2 * PI * whole + table[i] + (table[i + 1] - table[i]) * f
    }

    /** How far round the outline (in turns, 0 to 1) angle parameter [t] is. */
    private fun shareOf(t: Double, table: DoubleArray): Double {
        val n = table.size - 1
        var a = t % (2 * PI); if (a < 0) a += 2 * PI
        var lo = 0; var hi = n
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (table[m] <= a) lo = m else hi = m }
        val span = table[hi] - table[lo]
        val f = if (span <= 0.0) 0.0 else (a - table[lo]) / span
        return (lo + f) / n
    }

    /**
     * The band of the ellipse at [cx], [cy] with half axes [rx], [ry] (level) in [px] ([w] by [h]) between [inner]
     * and [outer], as a strip [outW] by [outH]: columns as [angleAt] says, rows from the outer edge down to the inner
     * one when [outerUp], else the inner edge first. Where it reaches past the picture, white.
     */
    fun unwrap(
        px: IntArray, w: Int, h: Int, cx: Float, cy: Float, rx: Float, ry: Float,
        outW: Int, outH: Int, centre: Double, clockwise: Boolean, outerUp: Boolean,
        inner: Float = INNER, outer: Float = OUTER, turns: Double = TURNS,
    ): IntArray {
        val table = evenAngles(rx, ry)
        val out = IntArray(outW * outH)
        for (u in 0 until outW) {
            val t = angleAt(u, outW, centre, clockwise, turns, table)
            val ct = cos(t); val st = sin(t)
            for (v in 0 until outH) {
                val f = (v + 0.5f) / outH
                val r = if (outerUp) outer - (outer - inner) * f else inner + (outer - inner) * f
                out[v * outW + u] = sample(px, w, h, (cx + r * rx * ct).toFloat(), (cy + r * ry * st).toFloat())
            }
        }
        return out
    }

    /** A strip's size: round the middle of the band [turns] times, by the band's depth; no longer than [MAX_W]. */
    fun size(rx: Float, ry: Float, inner: Float = INNER, outer: Float = OUTER, turns: Double = TURNS): Pair<Int, Int> {
        val m = (inner + outer) / 2
        val a = rx * m; val b = ry * m
        // Ramanujan's length of an ellipse
        val round = PI * (3 * (a + b) - kotlin.math.sqrt(((3 * a + b) * (a + 3 * b)).toDouble()))
        var w = round * turns
        var hh = (outer - inner) * (rx + ry) / 2.0
        val k = min(1.0, MAX_W / w)
        w *= k; hh *= k
        return max(8, w.roundToInt()) to max(8, hh.roundToInt())
    }

    /** The two strips a ring's text needs: the top's names clockwise, tops outward; the bottom's anticlockwise, tops inward. */
    fun strips(px: IntArray, w: Int, h: Int, cx: Float, cy: Float, rx: Float, ry: Float): List<Strip> {
        val (sw, sh) = size(rx, ry)
        return listOf(
            Strip(unwrap(px, w, h, cx, cy, rx, ry, sw, sh, centre = -PI / 2, clockwise = true, outerUp = true), sw, sh),
            Strip(unwrap(px, w, h, cx, cy, rx, ry, sw, sh, centre = PI / 2, clockwise = false, outerUp = false), sw, sh),
        )
    }

    /**
     * The ellipse a cut stamp's solid part makes ([alpha] of a [w] by [h] picture): the middle and half widths of
     * what is not clear, or null when nothing is.
     */
    fun outline(w: Int, h: Int, alpha: (Int, Int) -> Int): FloatArray? {
        var x0 = w; var x1 = -1; var y0 = h; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (alpha(x, y) >= 128) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        if (x1 < x0 || y1 < y0) return null
        return floatArrayOf((x0 + x1 + 1) / 2f, (y0 + y1 + 1) / 2f, (x1 - x0 + 1) / 2f, (y1 - y0 + 1) / 2f)
    }

    /** [px] at [x], [y], bilinear; white outside. */
    private fun sample(px: IntArray, w: Int, h: Int, x: Float, y: Float): Int {
        val fx = x - 0.5f; val fy = y - 0.5f
        val x0 = floor(fx).toInt(); val y0 = floor(fy).toInt()
        val ax = fx - x0; val ay = fy - y0
        fun at(xx: Int, yy: Int) = if (xx < 0 || yy < 0 || xx >= w || yy >= h) -1 else px[yy * w + xx]
        val c00 = at(x0, y0); val c10 = at(x0 + 1, y0); val c01 = at(x0, y0 + 1); val c11 = at(x0 + 1, y0 + 1)
        fun ch(shift: Int): Int {
            fun g(c: Int) = (c shr shift) and 0xFF
            val top = g(c00) * (1 - ax) + g(c10) * ax
            val bottom = g(c01) * (1 - ax) + g(c11) * ax
            return (top * (1 - ay) + bottom * ay).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
