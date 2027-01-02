package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #296 (owner 2026-12-01): your own Place's Stamp and Goshuin squares are retired. Photos kept with those kinds are
 * not lost: they show after the Place's own square, under their kind's name, and nothing is moved or rewritten.
 */
class PlacePhotoSlotsTest {
    private fun photo(id: String, role: String, at: Long) = Photo(id = id, acquisitionId = "f", contentUri = "app:photos/$id.webp", role = role, createdAt = at)

    @Test fun aPlaceHasOnlyItsOwnSquareNow() {
        assertEquals(listOf(PhotoKind.PLACE), photoKinds(ItemType.PLACE))
        // Every other type keeps its squares
        assertEquals(listOf(PhotoKind.STAMP, PhotoKind.PLACE), photoKinds(ItemType.GOSHUIN))
        assertEquals(listOf(PhotoKind.STAMP, PhotoKind.PLACE), photoKinds(ItemType.MUSEUM_STAMP))
    }

    // Item pages (owner, 2026-12-21): every card page gains an empty Back square after the card's own; nothing moves
    @Test fun aCardPageHasABackSquareAfterTheCard() {
        val photos = listOf(photo("c", PhotoKind.STAMP, 1), photo("m", PhotoKind.MANHOLE, 2))
        val (slots, extra) = photoSlots(ItemType.MANHOLE_CARD, photos, photoKinds(ItemType.MANHOLE_CARD))
        assertEquals(listOf(PhotoKind.STAMP to "c", PhotoKind.BACK to null, PhotoKind.MANHOLE to "m", PhotoKind.PLACE to null), slots.map { it.first to it.second?.id })
        assertEquals(emptyList<Photo>(), extra)
        assertEquals(listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.PLACE), photoKinds(ItemType.DAM_CARD))
    }

    @Test fun aGoshuinPhotoFiledAsGoshuinFillsTheGoshuinSquare() {
        // Phone pass F3 (2026-12-01): 度津神社 showed an empty Goshuin square beside its filled goshuin photo
        val photos = listOf(photo("g", PhotoKind.GOSHUIN, 1))
        val (slots, extra) = photoSlots(ItemType.GOSHUIN, photos, photoKinds(ItemType.GOSHUIN))
        assertEquals(listOf(PhotoKind.STAMP to "g", PhotoKind.PLACE to null), slots.map { it.first to it.second?.id })
        assertEquals(emptyList<String>(), extra.map { it.id })
        // Only on a goshuin: a Place keeps its old goshuin photo among the rest
        assertEquals(listOf("g"), photoSlots(ItemType.PLACE, photos, photoKinds(ItemType.PLACE)).second.map { it.id })
    }

    @Test fun oldStampAndGoshuinPhotosOnAPlaceStillShowAfterItsSquare() {
        val photos = listOf(
            photo("goshuin", PhotoKind.GOSHUIN, 1), photo("stamp", PhotoKind.STAMP, 2),
            photo("view", PhotoKind.PLACE, 3), photo("gundam", "other:Gundam", 4),
        )
        val (slots, extra) = photoSlots(ItemType.PLACE, photos.reversed(), photoKinds(ItemType.PLACE))
        assertEquals(listOf(PhotoKind.PLACE to "view"), slots.map { it.first to it.second?.id })
        // In the order added, with their kinds as they were
        assertEquals(listOf("goshuin", "stamp", "gundam"), extra.map { it.id })
        assertEquals(listOf(PhotoKind.GOSHUIN, PhotoKind.STAMP, "other:Gundam"), extra.map { it.role })
        assertEquals(photos.size, slots.count { it.second != null } + extra.size)
    }

    @Test fun aPlaceWithOnlyOldPhotosShowsAnEmptyPlaceSquareAndKeepsThemAll() {
        val photos = listOf(photo("goshuin", PhotoKind.GOSHUIN, 1), photo("stamp", PhotoKind.STAMP, 2))
        val (slots, extra) = photoSlots(ItemType.PLACE, photos, photoKinds(ItemType.PLACE))
        assertEquals(listOf(PhotoKind.PLACE to null), slots.map { it.first to it.second?.id })
        assertEquals(listOf("goshuin", "stamp"), extra.map { it.id })
    }
}
