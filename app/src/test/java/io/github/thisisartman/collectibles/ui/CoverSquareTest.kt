package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Owner, 2026-12-31: a manhole cover photo must not mark the card collected. On a station page the card's square
 * stays empty and unticked while only its cover is photographed (a cover find, which counts no find), and the cover
 * shows under Your photos.
 */
class CoverSquareTest {
    private fun row(id: String, type: ItemType, finds: Int) = ItemRow(
        Item(id = id, type = type, nameJa = "十日町", origin = Origin.CSV_IMPORT, lat = 37.134697, lng = 138.755940, createdAt = 1, updatedAt = 1),
        findCount = finds, lastAt = if (finds > 0) 5L else null, photoUri = null,
    )

    @Test fun `a card with only its cover photographed is not ticked on the station page`() {
        val things = listOf(row("stamp", ItemType.EKI_STAMP, 1), row("c001", ItemType.MANHOLE_CARD, 0))
        val cover = Photo(id = "cover", acquisitionId = "cf", contentUri = "file:///cover.jpg", role = PhotoKind.MANHOLE, createdAt = 1)
        val s = stationSquares(
            Places.stationThings(things), things, { t -> if (t.item.id == "c001") listOf(cover) else emptyList() },
            name = { it.item.id }, detail = { null }, photoLabel = { it.role }, needsLine = { false }, boosted = { _, _ -> false },
            stationPhotoLabel = "Station photo",
        )
        val card = s.collectibles.single { it.row.item.id == "c001" }
        assertFalse(card.collected)
        assertEquals(null, card.pictureUri)
        assertEquals(listOf("cover"), s.photos.filter { it.row.item.id == "c001" }.map { it.key })
    }
}
