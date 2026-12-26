package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoTidyTest {
    private fun item(type: ItemType, ja: String, romaji: String? = null) =
        Item(id = ja + type, type = type, nameJa = ja, nameRomaji = romaji, origin = Origin.USER, createdAt = 0, updatedAt = 0)

    @Test fun brightnessDoesNotCount() {
        val a = PhotoTidy.thumbOf(IntArray(256) { it % 200 })
        val b = PhotoTidy.thumbOf(IntArray(256) { it % 200 + 40 })
        assertEquals(0f, PhotoTidy.diff(a, b), 0.001f)
    }

    @Test fun copiesFromTheOwnersBook() {
        // Measured on the owner's backup (2026-12-16): Ueno's screenshot and its tag 0.5; Yoshida 7.0 and Urasa 5.3 at
        // their own station; the closest two different tags 7.9, at different stations
        assertTrue(PhotoTidy.isCopy(0.5f, sameStation = false))
        assertTrue(PhotoTidy.isCopy(7.0f, sameStation = true))
        assertTrue(PhotoTidy.isCopy(5.3f, sameStation = true))
        assertFalse(PhotoTidy.isCopy(7.0f, sameStation = false))
        assertFalse(PhotoTidy.isCopy(7.9f, sameStation = false))
        assertFalse(PhotoTidy.isCopy(11.8f, sameStation = true))
    }

    @Test fun sameStationByEitherName() {
        assertTrue(PhotoTidy.sameStation(item(ItemType.EKITAG, "上野駅"), item(ItemType.EKI_STAMP, "上野駅", "Ueno Station")))
        assertTrue(PhotoTidy.sameStation(item(ItemType.EKITAG, "", "Yoshida Station"), item(ItemType.EKI_STAMP, "吉田駅", "Yoshida")))
        assertFalse(PhotoTidy.sameStation(item(ItemType.EKITAG, "弥彦駅", "Yahiko Station"), item(ItemType.EKI_STAMP, "吉田駅", "Yoshida Station")))
    }
}
