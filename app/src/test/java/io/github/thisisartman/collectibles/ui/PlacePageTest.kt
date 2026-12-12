package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The place page's tile row: hidden only for a lone thing in the docked pane on a Fold held sideways. */
class PlacePageTest {
    @Test fun dockedLoneThingHasNoTileRow() = assertFalse(PlacePage.showsTiles(tight = true, things = 1))

    @Test fun dockedTwoOrMoreThingsKeepTheRow() {
        assertTrue(PlacePage.showsTiles(tight = true, things = 2))
        assertTrue(PlacePage.showsTiles(tight = true, things = 5))
    }

    @Test fun notDockedAlwaysHasTheRow() {
        assertTrue(PlacePage.showsTiles(tight = false, things = 1))
        assertTrue(PlacePage.showsTiles(tight = false, things = 3))
    }
}
