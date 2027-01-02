package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fixes from the 0.8.0 page review (#324) that choose what a page says. */
class PageReviewTest {
    // H1: What's new says the release, not the build flavour
    @Test fun releaseDropsTheBuildFlavour() {
        assertEquals("0.8.5", releaseName("0.8.5-devrelease"))
        assertEquals("0.8.5", releaseName("0.8.5"))
    }

    // Rg1: a built-in region mentions the map only when it has one to download
    @Test fun builtInRegionWithAMapMentionsTheMap() {
        assertEquals(R.string.regions_builtin, builtInNote(haveCatalogue = false, builtIn = true, hasMap = true))
    }

    @Test fun builtInRegionWithoutAMapLeavesTheMapOut() {
        assertEquals(R.string.regions_builtin_no_map, builtInNote(haveCatalogue = false, builtIn = true, hasMap = false))
    }

    @Test fun noNoteOnceDownloadedOrNotBuiltIn() {
        assertNull(builtInNote(haveCatalogue = true, builtIn = true, hasMap = true))
        assertNull(builtInNote(haveCatalogue = false, builtIn = false, hasMap = false))
    }
}
