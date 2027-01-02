package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.ui.Tab.COLLECTIBLES
import io.github.thisisartman.collectibles.ui.Tab.INFO
import io.github.thisisartman.collectibles.ui.Tab.PHOTOS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Back on a page's tab goes to Info first; on Info, Back leaves the page (owner, 2026-12-31). */
class PageTabBackTest {
    @Test fun `Back on Photos goes to Info`() = assertEquals(INFO, tabBack(PHOTOS))

    @Test fun `Back on the collectibles tab goes to Info`() = assertEquals(INFO, tabBack(COLLECTIBLES))

    @Test fun `Back on Info leaves the page`() = assertNull(tabBack(INFO))
}
