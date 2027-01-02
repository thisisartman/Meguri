package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Leaving a page by Back or after Remove (Poco, 2027-01-01: Remove left the page open, then Back closed Meguri). */
class PageLeaveTest {
    @Test fun `a page on top with a screen under it closes`() {
        assertEquals(PageLeave.Do.CLOSE, PageLeave.what(onTop = true, screenUnder = true))
    }

    @Test fun `a page with nothing under it gives way to Nearby, never out of Meguri`() {
        assertEquals(PageLeave.Do.NEARBY, PageLeave.what(onTop = true, screenUnder = false))
    }

    @Test fun `a page already closing closes nothing more`() {
        assertEquals(PageLeave.Do.NOTHING, PageLeave.what(onTop = false, screenUnder = true))
        assertEquals(PageLeave.Do.NOTHING, PageLeave.what(onTop = false, screenUnder = false))
    }
}
