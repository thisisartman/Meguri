package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.photo.CutShape
import io.github.thisisartman.collectibles.photo.EditMemory
import io.github.thisisartman.collectibles.photo.EditRect
import io.github.thisisartman.collectibles.photo.EditReopen
import io.github.thisisartman.collectibles.photo.StampShape
import io.github.thisisartman.collectibles.ui.SearchIndex
import io.github.thisisartman.collectibles.ui.StationLineLabel
import io.github.thisisartman.collectibles.ui.searchList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixes from the round 7 test on the phone (2026-12-22): photo editor, Nearby search, Add photos. */
class Round7PhoneFixesTest {
    private val q = listOf(0.05f, 0.3f, 0.95f, 0.3f, 0.95f, 0.7f, 0.05f, 0.7f)

    // 1. The Matsudai oval stamp still opened in Free: its edit had been saved in Free by the earlier bug
    @Test fun `an oval stamp saved in Free by an earlier version opens in Oval`() {
        val old = EditMemory.decode("1;0;0;FREE;0,0,1,1;" + q.joinToString(","))!!
        assertTrue(old.legacy)
        // Cut as an oval, or cut square by that Free save but found oval in its original
        assertEquals("OVAL", EditReopen.frame(old, stamp = true, cut = CutShape.Shape.OVAL) { false })
        assertEquals("OVAL", EditReopen.frame(old, stamp = true, cut = CutShape.Shape.NONE) { true })
        assertEquals("OVAL", EditReopen.frame(old, stamp = true, cut = CutShape.Shape.CIRCLE) { false })
        // Not round at all: as saved
        assertEquals("FREE", EditReopen.frame(old, stamp = true, cut = CutShape.Shape.NONE) { false })
        // A card's Free is its own corners
        assertEquals("FREE", EditReopen.frame(old, stamp = false, cut = CutShape.Shape.OVAL) { true })
        // Saved from this version on, Free is the person's choice
        val now = EditMemory(0, 0f, "FREE", EditRect(0f, 0f, 1f, 1f), q)
        assertTrue(now.encode().startsWith("2;"))
        val back = EditMemory.decode(now.encode())!!
        assertFalse(back.legacy)
        assertEquals("FREE", EditReopen.frame(back, stamp = true, cut = CutShape.Shape.OVAL) { true })
        // Other frames stay
        assertEquals("SQUARE", EditReopen.frame(old.copy(frame = "SQUARE"), stamp = true, cut = CutShape.Shape.OVAL) { true })
        assertTrue(EditReopen.isRound(StampShape.Shape.OVAL, false))
        assertTrue(EditReopen.isRound(StampShape.Shape.UNSURE, true))
        assertFalse(EditReopen.isRound(StampShape.Shape.SQUARE, false))
    }

    private fun row(id: String, type: ItemType, name: String, romaji: String? = null, line: String? = null, lat: Double? = null) = ItemRow(
        Item(id = id, type = type, nameJa = name, nameRomaji = romaji, lineName = line, lat = lat, lng = lat, origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1),
        0, null, null,
    )

    // 2. Nearby search's Ekitag rows still had no line: catalogue Ekitags have no line rows, only their line's name
    @Test fun `an Ekitag with no line rows says its line by name`() {
        val rows = listOf(
            row("tag-i", ItemType.EKITAG, "十日町駅", line = "飯山線"),
            row("tag-h", ItemType.EKITAG, "十日町駅", line = "ほくほく線"),
            row("tag-x", ItemType.EKITAG, "某駅", line = "私鉄線"),
            row("tag-none", ItemType.EKITAG, "無線駅"),
        )
        val lines = listOf(Line("JR_IIYAMA", "飯山線", "Iiyama Line", "JR東日本"), Line("HOKUETSU_HOKUHOKU", "ほくほく線", "Hokuhoku Line", "北越急行"))
        val en = StationLineLabel.labels(rows, emptyList(), lines, ja = false)
        assertEquals("Iiyama Line", en["tag-i"])
        assertEquals("Hokuhoku Line", en["tag-h"])
        // A line the station data does not have, as written
        assertEquals("私鉄線", en["tag-x"])
        assertNull(en["tag-none"])
        assertEquals("飯山線", StationLineLabel.labels(rows, emptyList(), lines, ja = true)["tag-i"])
    }

    // 8. Typing in Nearby's search: names folded once, the same results in the same order
    @Test fun `the search index finds what the search list finds, in its order`() {
        val rows = listOf(
            row("a", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", lat = 37.1),
            row("b", ItemType.EKITAG, "十日町駅", "Tokamachi Station", lat = 37.0),
            row("c", ItemType.MANHOLE_CARD, "十日町市", "Tokamachi-shi", lat = 36.0),
            row("d", ItemType.EKI_STAMP, "六日町駅", "Muikamachi Station", lat = 37.2),
            row("e", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Cross10 Tokamachi", lat = 37.3),
        )
        val index = SearchIndex.of(rows)
        val dist = { r: ItemRow -> r.item.lat }
        for (query in listOf("tokamachi", "Tokamachi", "十日町", "tokamchi", "muika", "cross", "zzz", " ")) {
            for (kind in listOf(null, ItemType.EKI_STAMP)) {
                assertEquals("$query $kind", searchList(rows, query, kind, dist).map { it.item.id }, index.find(query, kind, dist).rows.map { it.item.id })
            }
        }
        assertEquals(
            listOf(ItemType.EKI_STAMP, ItemType.EKITAG, ItemType.MANHOLE_CARD, ItemType.ROADSIDE_STATION).sortedBy { it.ordinal },
            index.find("tokamachi", ItemType.EKI_STAMP, dist).kinds,
        )
    }

    private val known = listOf(
        PhotoSuggest.Known("toka-i", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("toka-h", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi"),
        PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
        PhotoSuggest.Known("yuki", ItemType.ROADSIDE_STATION, "道の駅 雪のふるさと やすづか", "Michi-no-Eki Yuki no Furusato Yasuzuka"),
        PhotoSuggest.Known("matsudai", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station"),
    )

    // 3. Kurosu Ten read as 適の駅 offered Tokamachi Station twice
    @Test fun `a roadside stamp read as 適の駅 is matched against roadside stations only`() {
        assertTrue(ReadName.roadside("適の駅"))
        // Only part of Kurosu Ten's name read: no clear read, so nothing from the text (owner, 2026-12-23); never the
        // station of that town either
        val p = AddPhotos.build(SharedPhoto("k"), "適の駅\n十日町\nROUTE 117", false, null, known)
        assertTrue(p.cands.isEmpty())
        assertNull(p.pick)
        // Its name read in full: Kurosu Ten
        assertEquals(listOf("kurosu"), AddPhotos.build(SharedPhoto("k1"), "適の駅\nクロステン十日町", false, null, known).cands.map { it.itemId })
        // Nothing that clears the bar: no offer, and No name found
        val none = AddPhotos.build(SharedPhoto("k2"), "適の駅\nROUTE 117", false, null, known)
        assertTrue(none.cands.isEmpty())
        assertNull(none.stampRead)
        assertNull(none.read)
        assertEquals(AddPhotos.Section.CHECK, none.section)
    }

    // 3. Matsudai's roadside stamp offered Matsudai Station
    @Test fun `the Matsudai roadside stamp is offered its roadside station, never the railway station`() {
        val text = "道の駅まつだい ふるさと会館\n国道253号 越後松代棚田の里"
        val p = AddPhotos.build(SharedPhoto("m"), text, false, null, known)
        assertEquals(listOf("furusato"), p.cands.map { it.itemId })
        // Even when the suggester picked the railway station
        val s = PhotoSuggest.Suggestion(PhotoSuggest.Rule.STATION, ItemType.EKI_STAMP, PhotoSuggest.Target.Existing("matsudai"), PhotoKind.STAMP)
        val q = AddPhotos.build(SharedPhoto("m2"), text, false, s, known)
        assertFalse(q.cands.any { it.itemId == "matsudai" })
        assertTrue(q.cands.any { it.itemId == "furusato" })
        // A station stamp with a slogan ending in の駅 keeps the station printed on it
        val yuzawa = PhotoSuggest.Known("yuzawa", ItemType.EKI_STAMP, "越後湯沢駅", "Echigo-Yuzawa Station")
        val sy = PhotoSuggest.Suggestion(PhotoSuggest.Rule.STATION, ItemType.EKI_STAMP, PhotoSuggest.Target.Existing("yuzawa"), PhotoKind.STAMP)
        val y = AddPhotos.build(SharedPhoto("y"), "越後湯沢駅\n雪国の駅", false, sy, known + yuzawa)
        assertEquals("yuzawa", y.chosen?.itemId)
        // 道の駅 misread, the road's number gone: still a roadside stamp
        assertEquals(listOf("furusato"), AddPhotos.build(SharedPhoto("m3"), "首の駅まつだい\nふるさと会館", false, null, known).cands.map { it.itemId })
        // まつだい alone, with no 駅 after it, is not Matsudai Station (round 9: four characters of the roadside
        // station's name are enough to offer it)
        assertFalse(AddPhotos.build(SharedPhoto("m4"), "まつだい\n棚田", false, null, known).cands.any { it.itemId == "matsudai" })
        // A name in full only: a shared word (ふるさと) or part of a name is nothing (owner, 2026-12-23)
        val roadsides = setOf(ItemType.ROADSIDE_STATION)
        assertEquals(listOf("furusato"), ReadName.clear("まつだいふるさと会館", known, roadsides).map { it.id })
        assertTrue(ReadName.clear("十日町", known, roadsides).isEmpty())
        assertTrue(ReadName.clear("の駅", known, roadsides).isEmpty())
        assertTrue(ReadName.clear("ふるさと", known, roadsides).isEmpty())
    }

    @Test fun `the same thing is never offered twice`() {
        // A station stamp's name read clearly, and two operators' stamps of that name on the phone
        val p = AddPhotos.build(SharedPhoto("t"), "JR東日本\n十日町駅\nきもの", false, null, known)
        assertEquals(1, p.cands.size)
        assertEquals("十日町駅", p.cands.single().nameJa)
        assertEquals("十日町駅", p.stampRead)
    }

    // 4 and 5. A card photo: started on Card, counted as a card
    @Test fun `a card photo starts on Card and is counted as a card`() {
        val cards = listOf(PhotoSuggest.Known("nagaoka", ItemType.MANHOLE_CARD, "長岡市", "Nagaoka", code = "15-202-B001"))
        val s = PhotoSuggest.Suggestion(PhotoSuggest.Rule.CARD, ItemType.MANHOLE_CARD, PhotoSuggest.Target.Existing("nagaoka"), PhotoBundle.CARD)
        val p = AddPhotos.build(SharedPhoto("c"), "15-202-B001", false, s, cards)
        assertEquals("nagaoka", p.chosen?.itemId)
        // The card's Card square: its stamp kind
        assertEquals(PhotoKind.STAMP, p.kind)
        assertEquals(AddPhotos.Count.CARD, AddPhotos.count(p.kind, ItemType.MANHOLE_CARD))
        assertEquals(AddPhotos.Count.STATION_STAMP, AddPhotos.count(PhotoKind.STAMP, ItemType.EKI_STAMP))
        assertEquals(AddPhotos.Count.STAMP, AddPhotos.count(PhotoKind.STAMP, ItemType.ROADSIDE_STATION))
        assertEquals(AddPhotos.Count.COVER, AddPhotos.count(PhotoKind.MANHOLE, ItemType.MANHOLE_CARD))
        // A card found by the cut, no item yet: Card; then on a card its Card square, on anything else no square
        val found = AddPhotos.withLook(AddPhotos.build(SharedPhoto("d"), "", false, null, emptyList()), cover = false, preview = "file:///c/card.jpg")
        assertEquals(PhotoBundle.CARD, found.kind)
        assertEquals(AddPhotos.Count.CARD, AddPhotos.count(found.kind, null))
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.MANHOLE_CARD, found.kind, chosen = false, screenshot = false))
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.MANHOLE_CARD, found.kind, chosen = true, screenshot = false))
        assertEquals(PhotoKind.OTHER, AddPhotos.kindFor(ItemType.EKI_STAMP, found.kind, chosen = false, screenshot = false))
    }

    // 6. A second card photo of Tokamachi-shi A001 became its display picture
    @Test fun `photos added to something collected keep the picture it shows`() {
        assertFalse(AutoCover.sets(ItemType.MANHOLE_CARD, PhotoKind.STAMP, listOf(PhotoKind.STAMP, PhotoKind.MANHOLE), keepShown = true))
        assertFalse(AutoCover.sets(ItemType.MANHOLE_CARD, PhotoKind.STAMP, listOf(PhotoKind.MANHOLE), keepShown = true))
        // An item with no photo takes one
        assertTrue(AutoCover.sets(ItemType.MANHOLE_CARD, PhotoKind.STAMP, emptyList(), keepShown = true))
        // A photo taken on the spot as before
        assertTrue(AutoCover.sets(ItemType.EKI_STAMP, PhotoKind.EKITAG, listOf(PhotoKind.STAMP), keepShown = false))
        assertFalse(AutoCover.sets(ItemType.EKI_STAMP, PhotoKind.STAMP, emptyList(), keepShown = false))
    }
}
