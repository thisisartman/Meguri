package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.CatalogueRegions
import io.github.thisisartman.collectibles.ui.StationLineLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixes from the round 6 test on the phone (2026-12-22): catalogue, Nearby, Add photos and Unclassified finds. */
class Round6PhoneFixesTest {
    private fun pack(id: String, type: ItemType?, bytes: Long, map: Boolean = false) =
        Pack(id, if (map) "map" else "catalogue", type, true, "15", "新潟県", "Niigata", 10, "$id.gz", bytes, "sha-$id")

    @Test fun `the header counts every installed pack, not the files left in the folder`() {
        val index = PackIndex("1", listOf(pack("15/stamp", ItemType.EKI_STAMP, 18_000), pack("15/card", ItemType.MANHOLE_CARD, 12_000), pack("15/map", null, 30_000_000, map = true)))
        // The catalogue packs' files go once imported: only the index (20 kB) was left to count
        assertEquals(30_000L + 500, CatalogueRegions.onPhoneBytes(index, mapOf("15/stamp" to "a", "15/card" to "b"), 20_000, 500))
        assertEquals(30_030_000L, CatalogueRegions.onPhoneBytes(index, mapOf("15/stamp" to "a", "15/card" to "b", "15/map" to "c"), 30_020_000, 0))
        // Without an index, what is in the folder
        assertEquals(20_500L, CatalogueRegions.onPhoneBytes(null, mapOf("15/stamp" to "a"), 20_000, 500))
    }

    @Test fun `a catalogue change is counted, so the station passes run again without a restart`() {
        val before = CatalogueChanges.count.value
        CatalogueChanges.changed()
        CatalogueChanges.changed()
        assertEquals(before + 2, CatalogueChanges.count.value)
    }

    @Test fun `an Ekitag in a list always says its line`() {
        fun row(id: String, type: ItemType, name: String) = ItemRow(
            Item(id = id, type = type, nameJa = name, nameRomaji = null, origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1), 0, null, null,
        )
        val rows = listOf(row("tag", ItemType.EKITAG, "まつだい駅"), row("stamp", ItemType.EKI_STAMP, "まつだい駅"))
        val lines = listOf(Line("hokuhoku", "ほくほく線", "Hokuhoku Line", "北越急行"))
        val ls = listOf(LineStation("hokuhoku", "tag", 3), LineStation("hokuhoku", "stamp", 3))
        val en = StationLineLabel.labels(rows, ls, lines, ja = false)
        assertEquals("Hokuhoku Line", en["tag"])
        // A station with one stamp still needs nothing more
        assertNull(en["stamp"])
    }

    @Test fun `not being a screenshot is only said where the photo was marked an Ekitag`() {
        val plain = AddPhotos.build(SharedPhoto("p"), "", false, null, emptyList())
        assertEquals(AddPhotos.Problem.NOT_EKITAG, plain.problem)
        assertNull(AddPhotos.shownProblem(plain))
        assertEquals(AddPhotos.Problem.NOT_EKITAG, AddPhotos.shownProblem(plain.copy(kind = PhotoKind.EKITAG)))
        assertEquals(AddPhotos.Problem.NO_TEXT, AddPhotos.shownProblem(plain.copy(problem = AddPhotos.Problem.NO_TEXT)))
    }

    @Test fun `a photo that looks like a cover stays a cover when its card is picked`() {
        val p = AddPhotos.withLook(AddPhotos.build(SharedPhoto("c"), "", false, null, emptyList()), cover = true, preview = null)
        assertEquals(PhotoKind.MANHOLE, p.kind)
        assertEquals(PhotoKind.MANHOLE, AddPhotos.kindFor(ItemType.MANHOLE_CARD, p.kind, chosen = false, screenshot = false))
        // A card found in the photo starts on Card (round 7 on the phone); on a card it is its card
        val q = AddPhotos.withLook(AddPhotos.build(SharedPhoto("d"), "", false, null, emptyList()), cover = false, preview = "file:///c/card.jpg")
        assertEquals(PhotoBundle.CARD, q.kind)
        assertEquals("file:///c/card.jpg", q.preview)
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.MANHOLE_CARD, q.kind, chosen = false, screenshot = false))
        // A screenshot is never taken for a cover
        val s = AddPhotos.withLook(AddPhotos.build(SharedPhoto("s"), "", true, null, emptyList()), cover = true, preview = null)
        assertEquals(PhotoKind.EKITAG, s.kind)
    }

    @Test fun `a stamp name read in pieces round its edge is offered`() {
        val known = listOf(
            PhotoSuggest.Known("matsudai", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
            PhotoSuggest.Known("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi"),
            PhotoSuggest.Known("card", ItemType.MANHOLE_CARD, "十日町市", "Tokamachi-shi"),
        )
        // The unrolled top of the oval with stray marks, and its bottom line
        val text = "ミ\n道の駅まつだい\nふるさと会館 ・\n国道253号 越後松代棚田の里"
        val got = ReadName.within(text, known, setOf(ItemType.ROADSIDE_STATION))
        assertEquals(listOf("matsudai"), got.map { it.id })
        val p = AddPhotos.build(SharedPhoto("m"), text, false, null, known)
        assertTrue(p.cands.any { it.itemId == "matsudai" })
        assertNull(p.pick)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        // Katakana read as hiragana, a lost dakuten: still found
        assertEquals(listOf("kurosu"), ReadName.within("くろす10十日町", known, setOf(ItemType.ROADSIDE_STATION)).map { it.id })
        // Two characters are too few to go on
        assertTrue(ReadName.within("十日", known, setOf(ItemType.ROADSIDE_STATION, ItemType.MANHOLE_CARD)).isEmpty())
    }

    @Test fun `a link offer names the catalogue station in Japanese and English once each`() {
        assertEquals("十日町駅 (Tokamachi Station)", Unclassified.stationNames("十日町駅", "Tokamachi Station"))
        assertEquals("十日町駅", Unclassified.stationNames("十日町駅", null))
        assertEquals("Tokamachi Station", Unclassified.stationNames("Tokamachi Station", "tokamachi station"))
    }
}
