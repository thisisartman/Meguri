package io.github.thisisartman.collectibles.photo

/**
 * How many inks the middle of a photo has (Poco check of addphotos3: a coloured manhole cover on a white wall, C001 of
 * Tokamachi, was taken for a stamp on paper and offered Tokamachi Station). A stamp is one ink, however strong (red,
 * blue, black, faded); a coloured cover, a card or a poster has two hue families or more. Tried on the owner's photos
 * (2026-12-24): every stamp on paper had one family or none, the coloured covers two or more. A grey cover has none, so
 * this does not tell it from a stamp.
 */
object StampInk {
    /** The photo is looked at this small ([PhotoText] scales it). */
    const val SIDE = 160
    /** A hue counts when this share of the middle is that colour. */
    // 2 %: the C001 cover's brown figure is 3 % of its middle; no stamp on paper of the owner's reached two families
    private const val SHARE = 0.02
    private const val MIN_SAT = 0.35f
    private const val MIN_VALUE = 0.25f
    private const val BINS = 12

    /** Whether [argb] ([w] by [h], about [SIDE] long) has more than one ink in its middle: not a stamp on paper. */
    fun manyInks(argb: IntArray, w: Int, h: Int): Boolean = families(argb, w, h) >= 2

    /**
     * The hue families in the middle three fifths of [argb] ([w] by [h]): strong colours (saturated, not dark) sorted into
     * twelve hues, each hue counted when it covers [SHARE] of the middle, neighbouring hues one family (red round 0°
     * too). All twelve strong: a rainbow, three.
     */
    fun families(argb: IntArray, w: Int, h: Int): Int {
        val x0 = (w * 0.2).toInt(); val x1 = (w * 0.8).toInt()
        val y0 = (h * 0.2).toInt(); val y1 = (h * 0.8).toInt()
        val bins = IntArray(BINS)
        var n = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            n++
            val c = argb[y * w + x]
            val r = (c shr 16 and 0xFF) / 255f; val g = (c shr 8 and 0xFF) / 255f; val b = (c and 0xFF) / 255f
            val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
            if (mx <= 0f) continue
            val sat = (mx - mn) / mx
            if (sat <= MIN_SAT || mx <= MIN_VALUE) continue
            val d = mx - mn
            val hue = when (mx) {
                r -> ((g - b) / d).let { if (it < 0) it + 6 else it }
                g -> (b - r) / d + 2
                else -> (r - g) / d + 4
            } / 6f
            bins[(hue * BINS).toInt().coerceIn(0, BINS - 1)]++
        }
        if (n == 0) return 0
        val strong = BooleanArray(BINS) { bins[it] >= SHARE * n }
        if (strong.all { it }) return 3
        val start = strong.indexOfFirst { !it }
        if (start < 0) return 0
        var families = 0
        var prev = false
        for (k in 1..BINS) {
            val cur = strong[(start + k) % BINS]
            if (cur && !prev) families++
            prev = cur
        }
        return families
    }
}
