package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round 9 on the phone (2026-12-23): Matsudai Station read "2 of 3" beside five squares, four ticked, and Tokamachi
 * "4 of 4" beside five ticked, since a card's cover photo and the station photo had squares like the collectibles.
 */
class StationSquaresTest {
    private fun row(id: String, type: ItemType, ja: String, finds: Int = 0, line: String? = null) = ItemRow(
        Item(id = id, type = type, nameJa = ja, origin = Origin.CSV_IMPORT, lat = 37.132214, lng = 138.613731, lineName = line, createdAt = 1, updatedAt = 1),
        findCount = finds, lastAt = if (finds > 0) 5L else null, photoUri = null,
    )

    private fun photo(id: String, role: String) = Photo(id = id, acquisitionId = "f-$id", contentUri = "file:///$id.jpg", role = role, createdAt = 1)

    private fun squares(things: List<ItemRow>, photos: Map<String, List<Photo>>) = stationSquares(
        Places.stationThings(things), things, { t -> photos[t.item.id].orEmpty() },
        name = { it.item.id }, detail = { null }, photoLabel = { it.role }, needsLine = { false }, boosted = { _, _ -> false },
        stationPhotoLabel = "Station photo",
    )

    @Test fun `Matsudai shows one square per collectible, as many as its count`() {
        // The stamp not yet got, the A001 card with its card photo and its cover photo, the roadside station with its
        // stamp photo and a station photo
        val things = listOf(
            row("stamp", ItemType.EKI_STAMP, "まつだい駅"),
            row("a001", ItemType.MANHOLE_CARD, "十日町市", finds = 1),
            row("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", finds = 1),
        )
        val s = squares(things, mapOf(
            "a001" to listOf(photo("card", PhotoKind.STAMP), photo("cover", PhotoKind.MANHOLE)),
            "furusato" to listOf(photo("rs", PhotoKind.STAMP), photo("place", PhotoKind.PLACE)),
        ))
        val counted = Places.stationThings(things)
        // "2 of 3": three squares, two ticked
        assertEquals(counted.size, s.collectibles.size)
        assertEquals(counted.count { it.collected }, s.collectibles.count { it.collected })
        assertEquals(listOf("stamp", "card", "rs"), s.collectibles.map { it.key })
        assertTrue(s.collectibles.none { it.photoOnly })
        // The cover photo and the station photo apart, photo only
        assertEquals(listOf("cover", "place"), s.photos.map { it.key })
        assertTrue(s.photos.all { it.photoOnly })
        assertTrue(s.photos.single { it.key == "place" }.stationPhoto)
        assertEquals(PhotoKind.MANHOLE, s.photos.first().label)
    }

    @Test fun `Tokamachi's count matches its squares, the station photo square apart`() {
        // Two operators' stamps, one Ekitag per line, all collected; no station photo yet
        val things = listOf(
            row("s1", ItemType.EKI_STAMP, "十日町駅", finds = 1),
            row("s2", ItemType.EKI_STAMP, "十日町駅", finds = 1),
            row("t1", ItemType.EKITAG, "十日町駅", finds = 1, line = "飯山線"),
            row("t2", ItemType.EKITAG, "十日町駅", finds = 1, line = "ほくほく線"),
        )
        val s = squares(things, mapOf("s1" to listOf(photo("p1", PhotoKind.STAMP), photo("p1b", PhotoKind.STAMP))))
        assertEquals(4, s.collectibles.size)
        assertEquals(4, s.collectibles.count { it.collected })
        // A second stamp photo and the empty Station photo square sit in the photo row
        assertEquals(listOf("p1b", "station-photo"), s.photos.map { it.key })
        assertFalse(s.photos.last().collected)
    }

    @Test fun `a thing with a station photo only has an empty square of its own`() {
        val things = listOf(row("stamp", ItemType.EKI_STAMP, "まつだい駅", finds = 1))
        val s = squares(things, mapOf("stamp" to listOf(photo("place", PhotoKind.PLACE))))
        assertEquals(1, s.collectibles.size)
        assertEquals(null, s.collectibles.single().pictureUri)
        assertTrue(s.collectibles.single().collected)
        assertEquals(listOf("place"), s.photos.map { it.key })
    }
}
