package io.github.thisisartman.collectibles.photo

import kotlin.math.abs
import kotlin.math.max

/**
 * The edit frame (owner, 2026-12-22, for 0.8.4: "a simpler editor"): three buttons, Circle, Square and Free. Free is
 * not a shape of its own: it turns on handles for the shape chosen. Circle is a circle fixed in the middle; Circle
 * with Free ([OVAL]) is four corners with the oval touching their sides, so its handles stretch the circle into an
 * ellipse (and set a cover seen at a slant). Square is a square fixed in the middle; Square with Free ([FREE]) is
 * four corners each moved on its own. A rare many-sided stamp is fitted inside a circle; there are no other shapes.
 *
 * The names are what saved edits ([EditMemory]) hold, the same as before 0.8.4, so earlier versions still read them
 * and nothing is rewritten: a saved Oval reopens as Circle with Free, a saved Free as Square with Free. Pure, for tests.
 */
enum class EditFrame(val round: Boolean, val free: Boolean) {
    CIRCLE(true, false), SQUARE(false, false), OVAL(true, true), FREE(false, true);

    /** Free on or off; the shape stays. */
    fun withFree(on: Boolean) = of(round, on)

    /** Circle or Square; Free stays as it is. */
    fun withShape(round: Boolean) = of(round, free)

    companion object {
        fun of(round: Boolean, free: Boolean) = when {
            round && free -> OVAL
            round -> CIRCLE
            free -> FREE
            else -> SQUARE
        }

        /**
         * A tap on Free (owner, round 9 on the phone: "Free only turns the handles on or off; the shape stays as it is"):
         * on a shape with corners (an oval, or Square with Free) only its handles show or hide, so an oval stays that
         * oval; on Circle or Square it puts corners on the same box, handles showing. The frame after, and whether its
         * handles show.
         */
        fun tapFree(frame: EditFrame, handles: Boolean): Pair<EditFrame, Boolean> =
            if (frame.free) frame to !handles else frame.withFree(true) to true

        /**
         * A tap on Circle ([round]) or Square: nothing on the shape already chosen; else the other shape, the only tap
         * that changes the shape. With handles showing it keeps its corners (Square with Free, Circle with Free); with
         * them hidden it is the plain circle or square, fixed in the middle.
         */
        fun tapShape(frame: EditFrame, handles: Boolean, round: Boolean): Pair<EditFrame, Boolean> = when {
            frame.round == round -> frame to handles
            frame.free && handles -> frame.withShape(round) to true
            else -> of(round, false) to false
        }

        /** Whether the Free button shows as on: corners with their handles showing. */
        fun freeOn(frame: EditFrame, handles: Boolean): Boolean = frame.free && handles

        /** A saved frame by name; one no longer known (the old CORNERS) is Square with Free. */
        fun named(name: String?): EditFrame = entries.firstOrNull { it.name == name } ?: FREE

        /** A stamp as found: an oval as Circle with Free; else a page at a slant on its corners; round as Circle. */
        fun forStamp(shape: StampShape.Shape, oval: Boolean, page: Boolean): EditFrame = when {
            oval -> OVAL
            page -> FREE
            shape == StampShape.Shape.ROUND -> CIRCLE
            else -> SQUARE
        }

        /** A cover as found: a circle, or seen at a slant as Circle with Free on the corners around its rim. */
        fun forCover(slanted: Boolean): EditFrame = if (slanted) OVAL else CIRCLE

        /**
         * A card's four corners: Square only when they make an upright square, since Square's frame is always as wide as
         * high; else Square with Free, which saves an upright rectangle as a plain crop and any other shape flattened.
         */
        fun forCorners(q: FloatArray): EditFrame {
            val r = EditQuad.asRect(q) ?: return FREE
            return if (abs(r.width - r.height) <= max(1f, 0.01f * max(r.width, r.height))) SQUARE else FREE
        }

        /** How a photo was cut, when nothing more is found in its original: an oval cut as Circle with Free. */
        fun forCut(cut: CutShape.Shape): EditFrame = when (cut) {
            CutShape.Shape.CIRCLE -> CIRCLE
            CutShape.Shape.OVAL -> OVAL
            CutShape.Shape.SQUARE -> SQUARE
            CutShape.Shape.NONE -> FREE
        }
    }
}
