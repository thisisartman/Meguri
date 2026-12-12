package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.ui.NearbyAgain.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/** Nearby tapped again on Nearby (owner, 2026-12-02): call the sheet back first, then pull it up. */
class NearbyAgainTest {
    @Test fun `a search that took the sheet over steps aside`() {
        assertEquals(Step.CLOSE_SEARCH, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = true, full = true))
        assertEquals(Step.CLOSE_SEARCH, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = true, full = false))
    }

    @Test fun `the plain list goes to full height, and full stays full`() {
        assertEquals(Step.FULL, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = false, full = false))
        assertEquals(Step.NONE, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = false, full = true))
    }

    @Test fun `a stowed sheet comes back up before anything else`() {
        assertEquals(Step.RAISE, NearbyAgain.step(stowed = true, placeOpen = true, searchUp = true, full = false))
    }

    @Test fun `docked, the list goes back to its top, as it is always full height`() {
        assertEquals(Step.TOP, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = false, full = false, docked = true))
        assertEquals(Step.TOP, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = false, full = true, docked = true))
        // Hidden, a place or a search still come first
        assertEquals(Step.RAISE, NearbyAgain.step(stowed = true, placeOpen = false, searchUp = false, full = false, docked = true))
        assertEquals(Step.LEAVE_PLACE, NearbyAgain.step(stowed = false, placeOpen = true, searchUp = false, full = false, docked = true))
        assertEquals(Step.CLOSE_SEARCH, NearbyAgain.step(stowed = false, placeOpen = false, searchUp = true, full = false, docked = true))
    }

    @Test fun `an open place goes back to the list`() {
        assertEquals(Step.LEAVE_PLACE, NearbyAgain.step(stowed = false, placeOpen = true, searchUp = false, full = false))
    }
}
