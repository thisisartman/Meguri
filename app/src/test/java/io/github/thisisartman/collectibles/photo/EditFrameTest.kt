package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The editor's three buttons, Circle, Square and Free (owner, 2026-12-22, for 0.8.4): Free is not a shape of its
 * own but turns on handles for the shape chosen. Saved edits and auto-cuts open in the right pair.
 */
class EditFrameTest {
    private val q = listOf(0.05f, 0.3f, 0.95f, 0.3f, 0.95f, 0.7f, 0.05f, 0.7f)

    @Test fun `each frame is a shape with or without Free`() {
        assertTrue(EditFrame.CIRCLE.round); assertFalse(EditFrame.CIRCLE.free)
        assertTrue(EditFrame.OVAL.round); assertTrue(EditFrame.OVAL.free)
        assertFalse(EditFrame.SQUARE.round); assertFalse(EditFrame.SQUARE.free)
        assertFalse(EditFrame.FREE.round); assertTrue(EditFrame.FREE.free)
        for (f in EditFrame.entries) assertEquals(f, EditFrame.of(f.round, f.free))
    }

    @Test fun `Free toggling keeps the shape`() {
        assertEquals(EditFrame.OVAL, EditFrame.CIRCLE.withFree(true))
        assertEquals(EditFrame.CIRCLE, EditFrame.OVAL.withFree(false))
        assertEquals(EditFrame.FREE, EditFrame.SQUARE.withFree(true))
        assertEquals(EditFrame.SQUARE, EditFrame.FREE.withFree(false))
        // On twice and off twice change nothing more
        assertEquals(EditFrame.OVAL, EditFrame.OVAL.withFree(true))
        assertEquals(EditFrame.SQUARE, EditFrame.SQUARE.withFree(false))
    }

    @Test fun `choosing a shape keeps Free as it is`() {
        assertEquals(EditFrame.OVAL, EditFrame.FREE.withShape(round = true))
        assertEquals(EditFrame.FREE, EditFrame.OVAL.withShape(round = false))
        assertEquals(EditFrame.CIRCLE, EditFrame.SQUARE.withShape(round = true))
        assertEquals(EditFrame.SQUARE, EditFrame.CIRCLE.withShape(round = false))
    }

    @Test fun `saved edits reopen as their shape, Oval as Circle with Free`() {
        assertEquals(EditFrame.CIRCLE, EditFrame.named("CIRCLE"))
        assertEquals(EditFrame.SQUARE, EditFrame.named("SQUARE"))
        assertEquals(EditFrame.OVAL, EditFrame.named("OVAL"))
        assertEquals(EditFrame.FREE, EditFrame.named("FREE"))
        // The old Corners frame, and anything not known, is Square with Free
        assertEquals(EditFrame.FREE, EditFrame.named("CORNERS"))
        assertEquals(EditFrame.FREE, EditFrame.named(null))
        // Saved under the same names, so earlier versions still read them
        for (f in EditFrame.entries) assertEquals(f, EditFrame.named(f.name))
    }

    @Test fun `an edit saved as Oval reopens as Circle with Free on its corners`() {
        val m = EditMemory.decode("2;0;0;OVAL;0.05,0.3,0.95,0.7;" + q.joinToString(","))!!
        val f = EditFrame.named(EditReopen.frame(m, stamp = true, cut = CutShape.Shape.OVAL) { true })
        assertTrue(f.round && f.free)
        // The ellipse is the four corners kept as saved
        assertEquals(q, m.quad)
    }

    @Test fun `a round stamp saved in Free by an earlier version reopens as Circle with Free`() {
        val old = EditMemory.decode("1;0;0;FREE;0,0,1,1;" + q.joinToString(","))!!
        assertEquals(EditFrame.OVAL, EditFrame.named(EditReopen.frame(old, stamp = true, cut = CutShape.Shape.CIRCLE) { false }))
        // A card's four corners stay Square with Free
        assertEquals(EditFrame.FREE, EditFrame.named(EditReopen.frame(old, stamp = false, cut = CutShape.Shape.OVAL) { true }))
        // A circle saved as a circle stays one
        val circle = EditMemory.decode("2;0;0;CIRCLE;0.2,0.2,0.8,0.8;-")!!
        assertEquals(EditFrame.CIRCLE, EditFrame.named(EditReopen.frame(circle, stamp = true, cut = CutShape.Shape.CIRCLE) { true }))
    }

    @Test fun `auto-cuts open as the shape they found`() {
        // Stamps: round as Circle; oval as Circle with Free; square as Square; a page at a slant on its corners
        assertEquals(EditFrame.CIRCLE, EditFrame.forStamp(StampShape.Shape.ROUND, oval = false, page = false))
        assertEquals(EditFrame.OVAL, EditFrame.forStamp(StampShape.Shape.OVAL, oval = true, page = false))
        assertEquals(EditFrame.OVAL, EditFrame.forStamp(StampShape.Shape.OVAL, oval = true, page = true))
        assertEquals(EditFrame.SQUARE, EditFrame.forStamp(StampShape.Shape.SQUARE, oval = false, page = false))
        assertEquals(EditFrame.FREE, EditFrame.forStamp(StampShape.Shape.SQUARE, oval = false, page = true))
        // Covers: round as Circle, seen at a slant as Circle with Free
        assertEquals(EditFrame.CIRCLE, EditFrame.forCover(slanted = false))
        assertEquals(EditFrame.OVAL, EditFrame.forCover(slanted = true))
    }

    @Test fun `a card opens on its corners unless they make an upright square`() {
        // Square's frame is always as wide as high, so a card's rectangle keeps Free's corners (saved as a plain crop)
        assertEquals(EditFrame.FREE, EditFrame.forCorners(EditQuad.fromRect(EditRect(10f, 10f, 310f, 210f))))
        assertEquals(EditFrame.FREE, EditFrame.forCorners(floatArrayOf(10f, 10f, 300f, 20f, 310f, 210f, 0f, 200f)))
        assertEquals(EditFrame.SQUARE, EditFrame.forCorners(EditQuad.fromRect(EditRect(10f, 10f, 210f, 210f))))
    }

    @Test fun `a photo cut round or oval with nothing found opens as Circle, with Free for an oval`() {
        assertEquals(EditFrame.CIRCLE, EditFrame.forCut(CutShape.Shape.CIRCLE))
        assertEquals(EditFrame.OVAL, EditFrame.forCut(CutShape.Shape.OVAL))
        assertEquals(EditFrame.SQUARE, EditFrame.forCut(CutShape.Shape.SQUARE))
        assertEquals(EditFrame.FREE, EditFrame.forCut(CutShape.Shape.NONE))
    }
}
