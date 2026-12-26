package io.github.thisisartman.collectibles.data

/**
 * A picture's look as 64 bits (a difference hash), to know a picture again after it was saved again, sent through a
 * chat app or shrunk (owner, 2026-12-26: a photo already in Meguri shows in Add photos as Already added). The picture
 * is shrunk to 9 by 8 grey squares; each bit says whether a square is brighter than the one to its right. Two pictures
 * whose looks differ in at most [SAME] bits are the same picture. Pure, for tests: the phone decodes the picture small
 * and hands its grey values here ([of]).
 */
object PictureLook {
    /** At most this many bits apart is the same picture. */
    const val SAME = 5

    // A picture this flat (the brightest of the 9 by 8 squares this close to the darkest) has no look to go by: its bits
    // would come from noise, and two blank pictures would match
    private const val FLAT = 6

    /**
     * The look of a picture [w] by [h] whose grey values (0 to 255) are [grey], row by row; null when it is too small
     * or too flat to tell.
     */
    fun of(w: Int, h: Int, grey: IntArray): Long? {
        if (w < 9 || h < 8 || grey.size < w * h) return null
        val small = shrink(w, h, grey)
        if (small.max() - small.min() < FLAT) return null
        var bits = 0L
        var i = 0
        for (y in 0 until 8) for (x in 0 until 8) {
            if (small[y * 9 + x] > small[y * 9 + x + 1]) bits = bits or (1L shl i)
            i++
        }
        return bits
    }

    /** The long side a picture is read at for its look, at least: every pixel then counts in [of]'s squares. */
    const val READ_SIDE = 256

    /**
     * The step a picture [w] by [h] is read at for its look: the largest power of two that keeps its long side at least
     * [READ_SIDE], so the decoder reads it small by its own averaging (JPEG and WebP alike) and [of] averages every pixel
     * read. A picture read straight down to a few dozen pixels (as 0.8.4's first build did) was thinned differently for
     * a JPEG from the gallery than for Meguri's own WebP, so the very same picture came out more than [SAME] bits apart
     * on paper's near-even squares (Poco, 2026-12-27).
     */
    fun sampleSize(w: Int, h: Int): Int {
        var s = 1
        while (maxOf(w, h) / (s * 2) >= READ_SIDE) s *= 2
        return s
    }

    /** How many bits two looks differ in. */
    fun apart(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun same(a: Long, b: Long): Boolean = apart(a, b) <= SAME

    /** The grey value of an ARGB colour, as the eye weighs red, green and blue. */
    fun grey(argb: Int): Int = (((argb shr 16) and 0xFF) * 299 + ((argb shr 8) and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

    /** The picture as 9 by 8 squares, each the average of the pixels it covers. */
    private fun shrink(w: Int, h: Int, grey: IntArray): IntArray {
        val out = IntArray(72)
        for (sy in 0 until 8) {
            val y0 = sy * h / 8
            val y1 = maxOf(y0 + 1, (sy + 1) * h / 8)
            for (sx in 0 until 9) {
                val x0 = sx * w / 9
                val x1 = maxOf(x0 + 1, (sx + 1) * w / 9)
                var sum = 0L
                for (y in y0 until y1) for (x in x0 until x1) sum += grey[y * w + x]
                out[sy * 9 + sx] = (sum / ((y1 - y0) * (x1 - x0))).toInt()
            }
        }
        return out
    }
}
