package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every page on a tablet sits between the corner islands, none full screen or in a narrow column (#302). */
class WideRoutesTest {
    @Test fun `the two tabs take no sheet of their own`() {
        assertNull(WideRoutes.sheetOf(WideRoutes.NEARBY))
        assertNull(WideRoutes.sheetOf(WideRoutes.BOOK))
        assertNull(WideRoutes.sheetOf(null))
    }

    @Test fun `settings, trip, trip report and collection check draw their own sheets`() {
        listOf(WideRoutes.MORE, WideRoutes.TRIP, WideRoutes.CHECK, WideRoutes.TRIP_REPORT)
            .forEach { assertEquals(it, RouteSheet.OWN, WideRoutes.sheetOf(it)) }
    }

    @Test fun `pages laid out like a phone's sit where Nearby's sheet sits`() {
        listOf(
            WideRoutes.PLACE, WideRoutes.NEW, WideRoutes.NEW_FOR_NOTEBOOK, WideRoutes.SHARE, WideRoutes.STAMPS_MATCH,
            WideRoutes.TIMELINE, WideRoutes.TRIP_CHECK, WideRoutes.LINE, WideRoutes.SHELF, WideRoutes.CATEGORY, WideRoutes.GROUP,
        ).forEach { assertEquals(it, RouteSheet.SIDE, WideRoutes.sheetOf(it)) }
    }

    @Test fun `a notebook page photo and the log take the wide sheet, the map the window`() {
        assertEquals(RouteSheet.WIDE, WideRoutes.sheetOf(WideRoutes.STAMPS))
        assertEquals(RouteSheet.WIDE, WideRoutes.sheetOf(WideRoutes.LOGS))
        assertEquals(RouteSheet.MAP, WideRoutes.sheetOf(WideRoutes.MAP))
    }

    @Test fun `a route is matched by its pattern, as the back stack names it`() {
        // A filled-in route is never what the back stack reports, so it is not a page the table knows
        assertNull(WideRoutes.sheetOf("place/abc"))
        assertNull(WideRoutes.sheetOf("unknown"))
    }

    @Test fun `the plus card sits on the island, or clears it before it is measured`() {
        assertEquals(170f, WideLayout.plusCardBottomDp(170f))
        assertEquals(200f, WideLayout.plusCardBottomDp(0f))
    }
}
