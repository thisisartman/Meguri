package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #269 D5: Edit details' Save puts only the fields that page edits onto the item as the database has it now. A display
 * picture or "No stamp here" set while the page was open is kept.
 */
class EditedFieldsTest {
    private val opened = Item(id = "i", type = ItemType.MUSEUM_STAMP, nameJa = "佐渡博物館", origin = Origin.USER, createdAt = 1, updatedAt = 1)

    @Test fun aDisplayPictureAndNoStampSetMeanwhileAreKept() {
        // While the page was open, a photo became the display picture and "No stamp here" was set elsewhere
        val now = opened.copy(coverPhotoId = "photo1", noneHereAt = 5, updatedAt = 5)
        // The page saves what it opened with, plus the new English name
        val edited = opened.copy(nameRomaji = "Sado Museum", notes = "2F")
        val saved = EditedFields.onto(now, edited)
        assertEquals("photo1", saved.coverPhotoId)
        assertEquals(5L, saved.noneHereAt)
        assertEquals("Sado Museum", saved.nameRomaji)
        assertEquals("2F", saved.notes)
    }

    // Item pages: "Where in the building" and the listed price (Task 5.4) are edited on this page; the pack's status and text are not
    @Test fun whereInTheBuildingIsWrittenAndTheRestKept() {
        val now = opened.copy(handoutStatus = "ended", officialText = "配布終了", priceYen = 300)
        val saved = EditedFields.onto(now, opened.copy(buildingSpot = "受付カウンター", priceYen = 500))
        assertEquals("受付カウンター", saved.buildingSpot)
        assertEquals("ended", saved.handoutStatus)
        assertEquals("配布終了", saved.officialText)
        assertEquals(500, saved.priceYen)
    }

    @Test fun everyFieldThePageEditsIsWritten() {
        val edited = opened.copy(
            type = ItemType.PLACE, nameJa = "佐渡", nameRomaji = "Sado", placeName = "Port", address = "Sado-shi",
            hoursText = "9-17", notes = "n", lat = 38.0, lng = 138.4, coverLat = 38.1, coverLng = 138.5, buildingSpot = "2F", priceYen = 800,
        )
        assertEquals(edited.copy(updatedAt = opened.updatedAt), EditedFields.onto(opened, edited))
    }
}
