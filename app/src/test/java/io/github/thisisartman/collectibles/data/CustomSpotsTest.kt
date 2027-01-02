package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Custom spots (owner, 2027-01-02): a place a region download or update brings whose name is like a custom spot's
 * (same Type, near it where both are placed) is offered for merging, never moved without asking.
 */
class CustomSpotsTest {
    private val t0 = 1_767_000_000_000L

    private fun spot(id: String, name: String, lat: Double? = null, lng: Double? = null, placeKind: String? = null, notes: String? = null) =
        Item(id = id, type = ItemType.PLACE, nameJa = name, lat = lat, lng = lng, origin = Origin.USER, createdAt = t0, updatedAt = t0, placeKind = placeKind, notes = notes)

    private fun cat(id: String, type: ItemType, ja: String, en: String?, lat: Double? = null, lng: Double? = null, parent: String? = null) =
        Item(id = id, type = type, nameJa = ja, nameRomaji = en, lat = lat, lng = lng, origin = Origin.SEED, createdAt = t0, updatedAt = t0, parentItemId = parent)

    private fun find(id: String, item: String, at: Long = t0, notes: String? = null) = Acquisition(id = id, itemId = item, acquiredAt = at, via = Via.MANUAL, createdAt = at, notes = notes)

    private fun photo(id: String, find: String, role: String, lat: Double? = null, lng: Double? = null) =
        Photo(id = id, acquisitionId = find, contentUri = "content://p/$id", role = role, exifLat = lat, exifLng = lng, createdAt = t0)

    // ---- names alike ----

    @Test fun `long vowels, Station and 駅, kana and romaji are one name`() {
        val hanno = CustomSpots.nameKey("Hannō Station")
        assertEquals(hanno, CustomSpots.nameKey("Hanno"))
        assertEquals(hanno, CustomSpots.nameKey("Hannou"))
        assertEquals(hanno, CustomSpots.nameKey("HANNO STATION"))
        assertEquals(hanno, CustomSpots.nameKey("はんのう"))
        assertEquals(hanno, CustomSpots.nameKey("ハンノウ駅"))
        assertEquals(CustomSpots.nameKey("飯能"), CustomSpots.nameKey("飯能駅"))
        assertEquals(CustomSpots.nameKey("Shin-Ōsaka"), CustomSpots.nameKey("しんおおさか"))
        assertEquals(CustomSpots.nameKey("Tōkyō"), CustomSpots.nameKey("トーキョー"))
        assertNotEquals(hanno, CustomSpots.nameKey("Hanyu"))
    }

    @Test fun `a name one letter off is alike only where both are placed near`() {
        assertTrue(CustomSpots.alike("Takedera", null, "Takadera", null, metres = 400.0))
        assertFalse(CustomSpots.alike("Takedera", null, "Takadera", null, metres = null))
        // The same name far away is another place
        assertFalse(CustomSpots.alike("Hanno", null, "飯能駅", "Hannō Station", metres = 40_000.0))
        assertTrue(CustomSpots.alike("Hanno", null, "飯能駅", "Hannō Station", metres = null))
        assertTrue(CustomSpots.alike("飯能", null, "飯能駅", "Hannō Station", metres = 900.0))
        // Short names are never taken one letter off
        assertFalse(CustomSpots.alike("Oji", null, "Aji", null, metres = 100.0))
    }

    // ---- the Type ----

    @Test fun `the Type of the custom spot's photos decides what it can be`() {
        assertTrue(CustomSpots.fits(ItemType.EKI_STAMP, setOf(PhotoKind.STAMP), "STATION"))
        assertFalse(CustomSpots.fits(ItemType.ROADSIDE_STATION, setOf(PhotoKind.STAMP), "STATION"))
        assertTrue(CustomSpots.fits(ItemType.ROADSIDE_STATION, setOf(PhotoKind.STAMP), "ROADSIDE"))
        assertTrue(CustomSpots.fits(ItemType.EKITAG, setOf(PhotoKind.EKITAG), "STATION"))
        assertFalse(CustomSpots.fits(ItemType.EKI_STAMP, setOf(PhotoKind.EKITAG), "STATION"))
        assertTrue(CustomSpots.fits(ItemType.GOSHUIN, setOf(PhotoKind.GOSHUIN), "SHRINE"))
        assertFalse(CustomSpots.fits(ItemType.GOSHUIN, setOf(PhotoKind.STAMP), null))
        assertTrue(CustomSpots.fits(ItemType.MANHOLE_CARD, setOf(PhotoBundle.CARD), "CITY"))
        assertTrue(CustomSpots.fits(ItemType.MANHOLE_CARD, setOf(PhotoKind.MANHOLE), null))
        assertTrue(CustomSpots.fits(ItemType.DAM_CARD, setOf(PhotoBundle.CARD), "DAM"))
        // Other: any kind of place
        assertTrue(CustomSpots.fits(ItemType.GOSHUIN, emptySet(), null))
        // Never a spot or a category of your own
        assertFalse(CustomSpots.fits(ItemType.PLACE, emptySet(), null))
        assertFalse(CustomSpots.fits(ItemType.CUSTOM, emptySet(), null))
    }

    // ---- which pairs are asked ----

    private fun hannoData(spotLat: Double? = null, spotLng: Double? = null, photoLat: Double? = null, photoLng: Double? = null, role: String = PhotoKind.STAMP) = StationRepair.Data(
        items = listOf(
            spot("s", "Hanno", spotLat, spotLng, "STATION", notes = "Stamp by the ticket gate"),
            cat("c", ItemType.EKI_STAMP, "飯能駅", "Hannō Station", 35.8506, 139.3181),
            cat("t", ItemType.EKITAG, "飯能駅", "Hannō Station", 35.8506, 139.3181),
            cat("far", ItemType.EKI_STAMP, "東飯能駅", "Higashi-Hannō Station", 35.8570, 139.3270),
        ),
        finds = listOf(find("f1", "s", notes = "Rainy"), find("f2", "s", t0 + 86_400_000L)),
        photos = listOf(photo("p1", "f1", role, photoLat, photoLng), photo("p2", "f2", PhotoKind.PLACE)),
    )

    @Test fun `a custom spot made in 0_8_4 is asked about once the region brings the place`() {
        val m = CustomSpots.matches(hannoData())
        assertEquals(listOf(CustomSpots.Match("s", "c")), m)
    }

    @Test fun `the photo's position counts before the spot's looked-up one`() {
        // The spot was placed on a town of the same name far off; its photo was taken at the station
        val m = CustomSpots.matches(hannoData(spotLat = 43.0, spotLng = 141.0, photoLat = 35.851, photoLng = 139.318))
        assertEquals(listOf(CustomSpots.Match("s", "c")), m)
        // Taken far from it: not the same place
        assertTrue(CustomSpots.matches(hannoData(photoLat = 43.0, photoLng = 141.0)).isEmpty())
    }

    @Test fun `an Ekitag custom spot is asked about the station's Ekitag, not its stamp`() {
        assertEquals(listOf(CustomSpots.Match("s", "t")), CustomSpots.matches(hannoData(role = PhotoKind.EKITAG)))
    }

    @Test fun `Not the same is remembered`() {
        assertTrue(CustomSpots.matches(hannoData(), declined = setOf(CustomSpots.Match("s", "c").key)).isEmpty())
    }

    @Test fun `a spot with no finds, your own stamps and catalogue places are never asked about`() {
        val d = hannoData()
        val noFinds = d.copy(finds = emptyList(), photos = emptyList())
        assertTrue(CustomSpots.matches(noFinds).isEmpty())
        val ownStamp = d.copy(items = d.items.map { if (it.id == "s") it.copy(type = ItemType.EKI_STAMP) else it })
        assertTrue(CustomSpots.matches(ownStamp).isEmpty())
    }

    @Test fun `at a station with several operators' stamps the station's first stamp is asked`() {
        val d = hannoData()
        val two = d.copy(items = d.items + cat("c2", ItemType.EKI_STAMP, "飯能駅", "Hannō Station", 35.8506, 139.3181, parent = "c"))
        assertEquals(listOf(CustomSpots.Match("s", "c")), CustomSpots.matches(two))
    }

    // ---- merging ----

    @Test fun `Merge moves the finds with their days, photos and notes, and removes the custom spot`() {
        val d = hannoData()
        val plan = CustomSpots.merge(d, CustomSpots.Match("s", "c"))
        assertEquals(setOf("f1", "f2"), plan.moves.map { it.findId }.toSet())
        assertTrue(plan.moves.all { it.itemId == "c" })
        // The spot's own notes go on its first find, so a catalogue update never writes over them
        assertEquals("f1", plan.notes?.first)
        assertEquals("Rainy\nStamp by the ticket gate", plan.notes?.second)
        assertEquals("s", plan.drop)
        assertEquals("p1", CustomSpots.merge(d.copy(items = d.items.map { if (it.id == "s") it.copy(coverPhotoId = "p1") else it }), CustomSpots.Match("s", "c")).cover)
        assertNull(plan.cover)
    }

    @Test fun `Merge with a gone item plans nothing`() {
        val plan = CustomSpots.merge(hannoData(), CustomSpots.Match("s", "gone"))
        assertTrue(plan.moves.isEmpty())
        assertNull(plan.drop)
    }
}
