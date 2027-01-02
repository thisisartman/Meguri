package io.github.thisisartman.collectibles.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TourFlowTest {
    @Test fun `the steps run in the order of the issue`() {
        assertEquals(
            listOf(TourStep.NEARBY, TourStep.PLACE, TourStep.HOLD, TourStep.PLUS, TourStep.PHOTO, TourStep.BOOK, TourStep.TRIP, TourStep.BACKUP),
            TourFlow.steps,
        )
    }

    @Test fun `a tablet's tour ends on the One-handed mode switch in Appearance, a phone's has no such step`() {
        val phone = TourFlow.stepsFor(tablet = false)
        val tablet = TourFlow.stepsFor(tablet = true)
        assertEquals(phone + TourStep.ONE_HANDED, tablet)
        assertFalse(TourStep.ONE_HANDED in phone)
        assertEquals(TourScreen.LOOK, tablet.last().screen)
        assertEquals(8, phone.size)
        assertEquals(9, tablet.size)
    }

    @Test fun `next walks through and ends after the last step`() {
        var i = 0
        val seen = mutableListOf(TourFlow.steps[i])
        while (true) { i = TourFlow.next(i); if (i < 0) break; seen += TourFlow.steps[i] }
        assertEquals(TourFlow.steps, seen)
        assertEquals(-1, TourFlow.next(TourFlow.steps.lastIndex))
    }

    @Test fun `back stops at the first step`() {
        assertEquals(2, TourFlow.back(3))
        assertEquals(0, TourFlow.back(0))
    }

    // #288: the tour floats over the real pages, so system Back went to the page underneath (it popped the place page,
    // or left Meguri on a Nearby step) while the tour kept running. Back now does the tour's own Back, and on the first
    // step it ends the tour, as Skip tour does
    @Test fun `system Back goes back one step, and from the first step ends the tour`() {
        assertEquals(2, TourFlow.onBack(3))
        assertEquals(0, TourFlow.onBack(1))
        assertEquals(-1, TourFlow.onBack(0))
    }

    @Test fun `offered once, never after it was taken or skipped`() {
        assertTrue(TourFlow.shouldOffer(done = false, offered = false))
        assertFalse(TourFlow.shouldOffer(done = false, offered = true))
        assertFalse(TourFlow.shouldOffer(done = true, offered = false))
    }

    @Test fun `the bubble sits under its control when it fits, else over it`() {
        val bubble = Size(600f, 300f)
        val (under, caret, x) = TourLayout.place(Rect(100f, 200f, 300f, 300f), bubble, 1080f, 2000f, 24f, 36f)
        assertEquals(Offset(24f, 336f), under)
        assertEquals(TipCaret.ABOVE, caret)
        assertEquals(176f, x, 0.01f)
        val (over, caret2, _) = TourLayout.place(Rect(400f, 1800f, 600f, 1900f), bubble, 1080f, 2000f, 24f, 36f)
        assertEquals(1800f - 36f - 300f, over.y, 0.01f)
        assertEquals(TipCaret.BELOW, caret2)
    }

    @Test fun `with no control on screen the bubble is centred, with no caret`() {
        val (at, caret, _) = TourLayout.place(null, Size(600f, 300f), 1080f, 2000f, 24f, 36f)
        assertEquals(Offset(240f, 850f), at)
        assertEquals(TipCaret.NONE, caret)
    }

    @Test fun `the hold step picks a tile on screen with two or more things, highest then leftmost`() {
        val tiles = listOf(
            Rect(20f, 1500f, 220f, 1700f) to 1,
            Rect(260f, 1500f, 460f, 1700f) to 3,
            Rect(500f, 1300f, 700f, 1500f) to 2,
            // Off the bottom of the screen, under the status bar: never
            Rect(20f, 2300f, 220f, 2500f) to 3,
            Rect(20f, 10f, 220f, 210f) to 3,
        )
        assertEquals(2, pickDemo(tiles, 1080f, 2400f, 96f))
        // None with two or more on screen: the highest of the rest
        assertEquals(0, pickDemo(listOf(Rect(20f, 1500f, 220f, 1700f) to 1, Rect(20f, 2300f, 220f, 2500f) to 3), 1080f, 2400f, 96f))
        assertEquals(-1, pickDemo(emptyList(), 1080f, 2400f, 96f))
    }

    @Test fun `from the place page, Next goes to the hold step back on Nearby`() {
        val i = TourFlow.steps.indexOf(TourStep.PLACE)
        val n = TourFlow.next(i)
        assertEquals(TourStep.HOLD, TourFlow.steps[n])
        assertEquals(TourScreen.PLACE, TourFlow.steps[i].screen)
        assertEquals(TourScreen.NEARBY, TourFlow.steps[n].screen)
    }
}
