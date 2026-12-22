package io.github.thisisartman.collectibles.photo

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The shape a saved cut has, from its see-through parts (round 6 on the phone: the Matsudai oval stamp opened in the
 * editor on Free, though the app had cut it as an oval). A round or oval cut is clear outside its outline, so its
 * corners are clear; an oval leaves clear either the middle of its top and bottom edges or of its sides, a circle
 * neither. A square cut is filled to its corners and as wide as it is high. Pure, for tests.
 */
object CutShape {
    enum class Shape { CIRCLE, OVAL, SQUARE, NONE }

    /** [alpha] gives a pixel's alpha (0 clear, 255 solid) in a [w] by [h] picture. */
    fun of(w: Int, h: Int, alpha: (Int, Int) -> Int): Shape {
        if (w < 4 || h < 4) return Shape.NONE
        fun clear(x: Int, y: Int) = alpha(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1)) < 128
        if (!clear(0, 0)) return if (kotlin.math.abs(w - h) <= 1) Shape.SQUARE else Shape.NONE
        // Just inside the edge: a round cut's circle sits a little in from it (StampShape.ROUND_PAD)
        val inset = max(1, (0.05f * min(w, h)).roundToInt())
        val top = clear(w / 2, inset) && clear(w / 2, h - 1 - inset)
        val side = clear(inset, h / 2) && clear(w - 1 - inset, h / 2)
        return if (top != side) Shape.OVAL else Shape.CIRCLE
    }
}
