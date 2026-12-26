package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stamp photos are named from their text only on a clear read (owner, 2026-12-23). Rounds 8 to 11 on the Poco kept
 * tuning matches on curved stamp text: Kurosu Ten read as 道の駅スチン or "Kurosu 10" was offered Michi-no-Eki Chichibu,
 * Matsudai read as るるさとるの駅, Tokamachi read as nothing. Otherwise the photo goes by where and when it was taken,
 * offered under Needs you, or says No name read.
 */
class StampClearReadTest {
    private val known = listOf(
        PhotoSuggest.Known("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi"),
        PhotoSuggest.Known("chichibu", ItemType.ROADSIDE_STATION, "道の駅 ちちぶ", "Michi-no-Eki Chichibu"),
        PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
        PhotoSuggest.Known("matsudai", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station"),
        PhotoSuggest.Known("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("tokai", ItemType.EKI_STAMP, "十日市駅", "Tokaichi Station"),
        PhotoSuggest.Known("a001", ItemType.MANHOLE_CARD, "十日町市", "Tokamachi-shi A001", code = "15-210-A001"),
    )

    private val spots = listOf(
        AddPhotos.Spot("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi", 37.1290, 138.7610),
        AddPhotos.Spot("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan", 37.132400, 138.613900),
        AddPhotos.Spot("matsudai", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station", 37.132214, 138.613731),
        AddPhotos.Spot("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
    )

    private val at = 1_798_000_000_000L

    /** As the app reads a batch: the suggester over all of it, then the review, then the stamp's shape. */
    private fun review(vararg shots: Pair<SharedPhoto, String>): List<AddPhotos.P> {
        val found = PhotoSuggest.suggestAll(shots.map { PhotoSuggest.Read(it.second, false, stamp = true) }, known)
        val built = shots.mapIndexed { i, (photo, text) ->
            AddPhotos.withLook(AddPhotos.build(photo, text, false, found[i], known, stamp = true), cover = false, preview = null, stamp = true)
        }
        return AddPhotos.placeByPosition(built, spots)
    }

    private fun one(text: String, photo: SharedPhoto = SharedPhoto("p", takenAt = at)) = review(photo to text).single()

    private fun assertNoNameRead(p: AddPhotos.P) {
        assertTrue(p.text, p.cands.isEmpty())
        assertNull(p.text, p.pick)
        assertNull(p.text, p.stampRead)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(AddPhotos.Line.Unknown, AddPhotos.needsLine(p))
    }

    @Test fun `the phone's unclear reads of Kurosu Ten, Matsudai and Tokamachi offer nothing from the text`() {
        // Kurosu Ten: 道の駅スチン was offered Michi-no-Eki Chichibu (a two-kana slip from ちちぶ)
        assertNoNameRead(one("道の駅スチン"))
        assertNoNameRead(one("Kurosu 10"))
        assertNoNameRead(one("クロス10"))
        assertNoNameRead(one("道の駅\nクロス10"))
        // Matsudai
        assertNoNameRead(one("るるさとるの駅"))
        // Tokamachi: nothing read
        assertNoNameRead(one(""))
    }

    @Test fun `close or partial reads of a stamp are never offered`() {
        // A kana slip, a lost dakuten, one kanji off, part of a name
        assertNoNameRead(one("まつたい駅"))
        assertNoNameRead(one("十日駅"))
        assertNoNameRead(one("十日叮駅"))
        assertNoNameRead(one("道の駅 まつだいふるさと"))
        assertNoNameRead(one("道の駅\n十日町"))
    }

    @Test fun `a clear read offers the name read in full`() {
        val m = one("まつだいふるさと会館")
        assertEquals(listOf("furusato"), m.cands.map { it.itemId })
        assertEquals(AddPhotos.Why.NAME, m.cands.single().why)
        assertEquals(PhotoKind.STAMP, m.kind)
        // 道の駅 and its name, read in pieces round the edge, katakana or hiragana, 10 or テン
        assertEquals(listOf("furusato"), one("道の駅\nまつだい\nふるさと会館").cands.map { it.itemId })
        assertEquals(listOf("kurosu"), one("道の駅\nクロステン十日町").cands.map { it.itemId })
        assertEquals(listOf("kurosu"), one("くろす10十日町").cands.map { it.itemId })
        // A station's name with 駅: that station's stamp, and not the one a kanji away
        val t = one("JR東日本\n十日町駅")
        assertEquals(listOf("toka"), t.cands.map { it.itemId })
        // The round 11 rule stays: a known station's name of two kanji or more on a stamp-shaped photo
        assertEquals(listOf("toka"), one("十日町").cands.map { it.itemId })
    }

    @Test fun `a name inside a longer name read is left out`() {
        val stations = known + PhotoSuggest.Known("sanjo", ItemType.EKI_STAMP, "三条駅", "Sanjo Station") +
            PhotoSuggest.Known("higashi", ItemType.EKI_STAMP, "東三条駅", "Higashi-Sanjo Station")
        assertEquals(listOf("higashi"), ReadName.clear("東三条駅", stations, setOf(ItemType.EKI_STAMP)).map { it.id })
        assertEquals(listOf("sanjo"), ReadName.clear("三条駅", stations, setOf(ItemType.EKI_STAMP)).map { it.id })
        // Two names each read in full: both
        val both = ReadName.clear("十日町駅 十日市駅", known, setOf(ItemType.EKI_STAMP)).map { it.id }.toSet()
        assertEquals(setOf("toka", "tokai"), both)
    }

    @Test fun `an unclear read taken by a place is offered that place by its position`() {
        // 道の駅スチン taken 20 m from Kurosu Ten
        val p = one("道の駅スチン", SharedPhoto("k", 37.12915, 138.76105, at))
        assertEquals("kurosu", p.cands.first().itemId)
        assertEquals(AddPhotos.Why.NEAR, p.cands.first().why)
        assertNull(p.pick)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertTrue(AddPhotos.needsLine(p) is AddPhotos.Line.Away)
        assertTrue(p.cands.none { it.itemId == "chichibu" })
        // Taken far from every place: nothing, No name read
        assertNoNameRead(one("道の駅スチン", SharedPhoto("far", 35.0, 135.0, at)))
    }

    @Test fun `an unclear read minutes after a sure photo of the batch is asked as the same visit`() {
        val out = review(
            SharedPhoto("sure", takenAt = at) to "道の駅 まつだいふるさと会館",
            SharedPhoto("m", takenAt = at + 5 * 60_000L) to "るるさとるの駅",
            SharedPhoto("late", takenAt = at + 3 * 60 * 60_000L) to "るるさとるの駅",
        )
        assertEquals("furusato", out[0].chosen?.itemId)
        val m = out[1]
        assertEquals("furusato", m.cands.first().itemId)
        assertNull(m.pick)
        assertEquals(5, m.near?.minutes)
        assertEquals(AddPhotos.Line.SameVisit(m.cands.first()), AddPhotos.needsLine(m))
        // Hours later: not the same visit, nothing offered
        assertNoNameRead(out[2])
    }

    @Test fun `the reader keeps turning a stamp until a name is read in full`() {
        assertTrue(!AddPhotos.namesKnown("道の駅スチン", known))
        assertTrue(!AddPhotos.namesKnown("まつたい駅", known))
        assertTrue(AddPhotos.namesKnown("まつだい駅", known))
        assertTrue(AddPhotos.namesKnown("道の駅クロステン十日町", known))
    }

    @Test fun `the skip note keeps counting after Put back and goes only at none`() {
        val photos = (1..6).map { AddPhotos.P("u$it", SharedPhoto("u$it"), false, null, null, emptyList(), null, PhotoKind.STAMP, null, null) }
        var ps = photos
        var note = AddPhotos.SkipNote()
        assertNull(note.shown(ps))
        // Skip five
        for (i in 0 until 5) {
            ps = ps.mapIndexed { j, p -> if (j == i) p.copy(skipped = true) else p }
            note = note.skipped()
        }
        assertEquals(5, note.shown(ps))
        // Put one back: Skipped 4 photos.
        ps = ps.mapIndexed { j, p -> if (j == 0) p.copy(skipped = false) else p }
        note = note.putBack(ps.count { it.skipped })
        assertEquals(4, note.shown(ps))
        // Put the rest back: gone
        for (i in 1 until 5) {
            ps = ps.mapIndexed { j, p -> if (j == i) p.copy(skipped = false) else p }
            note = note.putBack(ps.count { it.skipped })
        }
        assertNull(note.shown(ps))
        // A new Skip shows it again
        ps = ps.mapIndexed { j, p -> if (j == 5) p.copy(skipped = true) else p }
        note = note.skipped()
        assertEquals(1, note.shown(ps))
    }
}
