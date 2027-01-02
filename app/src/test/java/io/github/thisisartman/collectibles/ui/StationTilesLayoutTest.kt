package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.debug.DevMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Round 10 on the phone (2026-12-23): on Matsudai and Tokamachi Station the Your photos row was drawn on top of the
 * squares, and tapping the Roadside station square opened the Station photo sheet. StationTiles put the squares, the
 * Your photos title and the photo row side by side with nothing to stack them, and the page held it in a Box. The
 * project has no Compose UI tests, so this checks the code: one Column holds all three, in order, and the page no
 * longer wraps it in a Box.
 */
class StationTilesLayoutTest {
    private fun source(name: String) = File("src/main/java/io/github/thisisartman/collectibles/ui/$name").readText()

    @Test fun `the squares, Your photos and the photo row sit in one Column, in that order`() {
        val s = source("StationTiles.kt")
        val body = s.substringAfter("fun StationTiles(").substringBefore("adding?.let")
        val column = body.indexOf("Column(modifier)")
        val squares = body.indexOf("squares.collectibles.forEach")
        val title = body.indexOf("R.string.place_your_photos")
        val photos = body.indexOf("photoTiles.forEach")
        assertTrue("one Column first", column in 0 until squares)
        assertTrue("squares, then the title, then the photos", squares < title && title < photos)
        // The Column closes after the photo row, before the sheets
        val afterPhotos = body.substring(photos)
        assertTrue(afterPhotos.trimEnd().endsWith("}"))
    }

    @Test fun `the station page holds the tiles directly, not in a Box`() {
        // Since 0.8.5 the station's squares sit in the item page's middle tab, in a plain Column
        val s = source("ItemPageScreen.kt")
        assertFalse(s.contains("{ StationTiles("))
        assertTrue(s.contains("StationTiles(\n"))
        // The tour's photo step points at the Photos tab, always on screen
        assertTrue(s.contains("Modifier.tourTarget(TourStep.PHOTO)"))
    }

    @Test fun `the dev copy of the release build writes the detailed log`() {
        assertTrue(DevMode.devApp(debugBuild = false, applicationId = "io.github.thisisartman.collectibles.dev"))
        assertTrue(DevMode.devApp(debugBuild = true, applicationId = "io.github.thisisartman.collectibles.dev"))
        assertFalse(DevMode.devApp(debugBuild = false, applicationId = "io.github.thisisartman.collectibles"))
    }
}
