package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.StationLineLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner's round 5 Add photos screenshots (2026-12-22, after the Niigata pack update). */
class AddPhotosTypeTest {
    @Test fun `the type follows the picked item until the person picks one`() {
        // A stamp photo put on Michi-no-Eki Kurosu Ten Tokamachi stayed Other and landed uncut in the Other square
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.ROADSIDE_STATION, PhotoKind.OTHER, chosen = false, screenshot = false))
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.EKI_STAMP, PhotoKind.OTHER, chosen = false, screenshot = false))
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.MANHOLE_CARD, PhotoKind.OTHER, chosen = false, screenshot = false))
        assertEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.GOSHUIN, PhotoKind.OTHER, chosen = false, screenshot = false))
        assertEquals(PhotoKind.EKITAG, AddPhotos.kindFor(ItemType.EKITAG, PhotoKind.OTHER, chosen = false, screenshot = false))
        assertEquals(PhotoKind.PLACE, AddPhotos.kindFor(ItemType.PLACE, PhotoKind.OTHER, chosen = false, screenshot = false))
        // An Ekitag screenshot put on the station's stamp stays an Ekitag
        assertEquals(PhotoKind.EKITAG, AddPhotos.kindFor(ItemType.EKI_STAMP, PhotoKind.EKITAG, chosen = false, screenshot = true))
        // A cover photo offered a card stays a cover; on anything else it is a photo, never its stamp (owner, 2026-12-31)
        assertEquals(PhotoKind.MANHOLE, AddPhotos.kindFor(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, chosen = false, screenshot = false))
        assertEquals(PhotoKind.OTHER, AddPhotos.kindFor(ItemType.EKI_STAMP, PhotoKind.MANHOLE, chosen = false, screenshot = false))
        // A type the person picked is kept
        assertEquals(PhotoKind.OTHER, AddPhotos.kindFor(ItemType.ROADSIDE_STATION, PhotoKind.OTHER, chosen = true, screenshot = false))
    }

    // The まつだい駅 Ekitag ("スタンプ獲得" screen) was filed as a second station stamp at Matsudai Station
    @Test fun `the Ekitag screen is an Ekitag whatever its file is called`() {
        val screen = "17:05\nスタンプ獲得\nまつだい駅\n北越急行ほくほく線\n2026.12.22"
        assertTrue(PhotoSuggest.looksLikeEkitag(screen))
        // A station sign saying エキタグ is not the app's screen
        assertFalse(PhotoSuggest.looksLikeEkitag("エキタグ\nまつだい駅"))
        assertFalse(PhotoSuggest.looksLikeEkitag("まつだい駅\nほくほく線\n記念スタンプ"))
        val known = listOf(
            PhotoSuggest.Known("matsudai-stamp", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station"),
            PhotoSuggest.Known("matsudai-tag", ItemType.EKITAG, "まつだい駅", "Matsudai Station"),
        )
        // Read as the repository reads it: the screen's text makes it a screenshot
        val screenshot = PhotoSuggest.looksLikeEkitag(screen)
        val s = PhotoSuggest.suggestAll(listOf(PhotoSuggest.Read(screen, screenshot)), known).single()
        val p = AddPhotos.build(SharedPhoto("m"), screen, screenshot, s, known)
        assertEquals(PhotoKind.EKITAG, p.kind)
        assertEquals("matsudai-tag", p.chosen?.itemId)
        assertEquals(AddPhotos.Section.READY, p.section)
    }

    // Clear paper stamps said "No name found": a roadside station's oval and a station's round stamp
    @Test fun `a stamp photo's name is read and offered`() {
        val known = listOf(
            PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
            PhotoSuggest.Known("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        )
        val text = "道の駅\nまつだい\nふるさと会館\n新潟県十日町市"
        assertEquals("furusato", (PhotoSuggest.suggest(text, false, known)?.target as? PhotoSuggest.Target.Existing)?.id)
        // The suggester knows a roadside station's stamp by its name
        val s = PhotoSuggest.suggest("道の駅 まつだいふるさと会館", false, known)
        assertEquals("furusato", (s?.target as? PhotoSuggest.Target.Existing)?.id)
        assertEquals(ItemType.ROADSIDE_STATION, s?.type)
        // A name printed in full the suggester left: offered, not ticked
        val q = AddPhotos.build(SharedPhoto("q"), "JR東日本\n十日町駅\nきもの", false, null, known)
        assertEquals("toka", q.cands.single().itemId)
        assertEquals("十日町駅", q.stampRead)
        assertNull(q.pick)
        // A kana slip on a stamp is no clear read (owner, 2026-12-23): nothing offered, No name read
        val p = AddPhotos.build(SharedPhoto("r"), "まつたい駅", false, null, known + PhotoSuggest.Known("m", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station"))
        assertTrue(p.cands.isEmpty())
        assertNull(p.stampRead)
        assertNull(p.pick)
        assertEquals(AddPhotos.Section.CHECK, p.section)
    }

    @Test fun `a station's stamps and Ekitags are told apart by their line`() {
        fun row(id: String, type: ItemType) = ItemRow(
            Item(id = id, type = type, nameJa = "十日町駅", nameRomaji = "Tokamachi Station", origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1),
            0, null, null,
        )
        val rows = listOf(row("jr", ItemType.EKI_STAMP), row("hk", ItemType.EKI_STAMP), row("jr-tag", ItemType.EKITAG), row("hk-tag", ItemType.EKITAG),
            ItemRow(Item(id = "other", type = ItemType.EKI_STAMP, nameJa = "まつだい駅", origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1), 0, null, null))
        val lines = listOf(Line("iiyama", "飯山線", "Iiyama Line", "JR東日本"), Line("hokuhoku", "ほくほく線", "Hokuhoku Line", "北越急行"))
        val ls = listOf(LineStation("iiyama", "jr", 1), LineStation("hokuhoku", "hk", 1), LineStation("iiyama", "jr-tag", 1), LineStation("hokuhoku", "hk-tag", 1), LineStation("hokuhoku", "other", 2))
        val en = StationLineLabel.labels(rows, ls, lines, ja = false)
        assertEquals("Iiyama Line", en["jr"])
        assertEquals("Hokuhoku Line", en["hk-tag"])
        assertEquals("ほくほく線", StationLineLabel.labels(rows, ls, lines, ja = true)["hk"])
        // A station with one stamp needs nothing more
        assertNull(en["other"])
    }
}
