package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.DataJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #363: a tap on a backup, restore, photo file or Add from a backup notification opens Data & backup, not Nearby. */
class NoticeTapTest {
    @Test fun `every job notification opens Data and backup`() {
        DataJob.entries.forEach { assertEquals(MoreStart.DATA, DataJobs.tapPage(it)) }
    }

    @Test fun `the page extra opens that Settings page`() {
        assertEquals(AppRequest.OpenPage(MoreStart.DATA), AppRequest.openPage(MoreStart.DATA))
    }

    @Test fun `an unknown or missing page opens nothing`() {
        assertNull(AppRequest.openPage("somewhere"))
        assertNull(AppRequest.openPage(null))
    }
}
