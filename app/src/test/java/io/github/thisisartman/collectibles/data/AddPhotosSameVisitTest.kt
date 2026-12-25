package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.debug.FileLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * The Poco check of build addphotos3 (2026-12-24): the C001 cover read 十日町 and was offered Tokamachi Station; the
 * Kurosu Ten and Matsudai stamps, with capture times and no position, said No name read though both were found that day
 * at 13:41 and 14:22; the per-photo lines were not on the Logs page.
 */
class AddPhotosSameVisitTest {
    private fun at(day: Int, h: Int, m: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis

    private val known = listOf(
        PhotoSuggest.Known("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi"),
        PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
        PhotoSuggest.Known("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", code = "15-210-A001"),
        PhotoSuggest.Known("b001", ItemType.MANHOLE_CARD, "十日町市 B001", "Tokamachi-shi B001", code = "15-210-B001"),
        PhotoSuggest.Known("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", code = "15-210-C001"),
        PhotoSuggest.Known("nagaoka", ItemType.MANHOLE_CARD, "長岡市 C001", "Nagaoka-shi C001", code = "15-202-C001"),
    )

    // Kurosu Ten without a position of its own on this phone: only time can lead to it
    private val spots = listOf(
        AddPhotos.Spot("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi", null, null),
        AddPhotos.Spot("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan", 37.132400, 138.613900),
        AddPhotos.Spot("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
        AddPhotos.Spot("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", 37.132612, 138.613829),
        AddPhotos.Spot("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", 37.141477, 138.755929),
    )

    private val day22 = listOf(
        AddPhotos.FindTime("c001", at(22, 11, 17)),
        AddPhotos.FindTime("kurosu", at(22, 13, 41)),
        AddPhotos.FindTime("furusato", at(22, 14, 22)),
    )

    private fun stamp(uri: String, text: String, taken: Long) = AddPhotos.withLook(
        AddPhotos.build(SharedPhoto(uri, takenAt = taken), text, false, null, known, stamp = true), cover = false, preview = null, stamp = true)

    private fun cover(uri: String, text: String, taken: Long, stamp: Boolean = true) = AddPhotos.withLook(
        AddPhotos.build(SharedPhoto(uri, takenAt = taken), text, false, null, known, stamp = stamp, cover = true), cover = true, preview = null, stamp = stamp)

    // ---- 1. A cover is never offered a station from a stamp rule ----

    @Test fun `a cover reading its city is offered that city's cards, never the station`() {
        val p = cover("c", "国宝・火焔型土器\n十日町", at(24, 9))
        assertTrue(p.cands.none { it.itemId == "toka" })
        assertEquals(listOf("a001", "b001", "c001"), p.cands.map { it.itemId })
        assertTrue(p.cands.all { it.why == AddPhotos.Why.CITY })
        assertNull(p.pick)
        assertEquals(PhotoKind.MANHOLE, p.kind)
        assertEquals("十日町", p.stampRead)
        assertEquals(AddPhotos.Line.ReadAs("十日町"), AddPhotos.needsLine(AddPhotos.placeByPosition(listOf(p), spots).single()))
    }

    @Test fun `a cover taken within 30 minutes of a card's find is that card's, no question`() {
        val p = AddPhotos.placeByPosition(listOf(cover("c", "十日町", at(22, 11, 20))), spots, day22).single()
        assertEquals("c001", p.cands.first().itemId)
        assertEquals(AddPhotos.Why.VISIT, p.cands.first().why)
        assertEquals(3, p.near?.minutes)
        // the city's other cards stay offered after it, once each
        assertEquals(listOf("c001", "a001", "b001"), p.cands.map { it.itemId })
        assertEquals(0, p.pick)
        assertNull(p.problem)
        assertEquals(AddPhotos.Section.READY, p.section)
    }

    @Test fun `a card or a cover gets no station from its text, a stamp still does`() {
        val card = AddPhotos.build(SharedPhoto("k", takenAt = at(24, 9)), "十日町", false, null, known, stamp = true, card = true)
        assertTrue(card.cands.none { it.itemId == "toka" })
        val plainCover = cover("c", "十日町", at(24, 9), stamp = false)
        assertTrue(plainCover.cands.none { it.itemId == "toka" })
        // Round 10 kept: a stamp's shape reading 十日町 is offered Tokamachi Station
        assertEquals(listOf("toka"), stamp("s", "十日町", at(24, 9)).cands.map { it.itemId })
    }

    @Test fun `a cover with no city read and no find near in time says No name read`() {
        val p = AddPhotos.placeByPosition(listOf(cover("c", "国宝", at(24, 9))), spots, day22).single()
        assertTrue(p.cands.isEmpty())
        assertEquals(AddPhotos.Line.Unknown, AddPhotos.needsLine(p))
    }

    // ---- 2. Same visit by time: finds on the phone and named photos of the batch ----

    @Test fun `stamps with times and no name are offered the find made minutes from them`() {
        val out = AddPhotos.placeByPosition(listOf(stamp("k", "", at(22, 13, 45)), stamp("m", "", at(22, 14, 30))), spots, day22)
        assertEquals("kurosu", out[0].cands.first().itemId)
        assertEquals(AddPhotos.Line.SameVisit(out[0].cands.first()), AddPhotos.needsLine(out[0]))
        assertEquals(4, out[0].near?.minutes)
        assertEquals("furusato", out[1].cands.first().itemId)
        assertEquals(AddPhotos.Line.SameVisit(out[1].cands.first()), AddPhotos.needsLine(out[1]))
        assertTrue(out.all { it.pick == null && it.section == AddPhotos.Section.CHECK })
        // Yes takes it
        assertEquals("kurosu", AddPhotos.answerYes(out[0], ItemType.ROADSIDE_STATION).chosen?.itemId)
    }

    @Test fun `finds near in time are ranked by closeness, and past 30 minutes nothing is offered`() {
        // 13:59: Kurosu 18 minutes before, Matsudai 23 minutes after
        val both = AddPhotos.placeByPosition(listOf(stamp("b", "", at(22, 13, 59))), spots, day22).single()
        assertEquals(listOf("kurosu", "furusato"), both.cands.map { it.itemId })
        val late = AddPhotos.placeByPosition(listOf(stamp("l", "", at(22, 14, 53))), spots, day22).single()
        assertTrue(late.cands.isEmpty())
        assertNull(late.near)
    }

    @Test fun `a stamp is never offered a card's find by time, nor a cover a stamp's`() {
        val s = AddPhotos.placeByPosition(listOf(stamp("s", "", at(22, 11, 20))), spots, day22).single()
        assertTrue(s.cands.none { it.itemId == "c001" })
        val c = AddPhotos.placeByPosition(listOf(cover("c", "", at(22, 13, 45))), spots, day22).single()
        assertTrue(c.cands.none { it.itemId == "kurosu" })
    }

    @Test fun `a named photo of the batch counts too, even with no position, closest in time first`() {
        val kurosu = stamp("k", "道の駅\nクロステン十日町", at(22, 13, 41)).let { AddPhotos.answerYes(it, ItemType.ROADSIDE_STATION) }
        assertEquals("kurosu", kurosu.chosen?.itemId)
        val sign = stamp("s", "", at(22, 13, 50))
        val out = AddPhotos.placeByPosition(listOf(kurosu, sign), spots)
        assertEquals("kurosu", out[1].cands.first().itemId)
        assertEquals(AddPhotos.Line.SameVisit(out[1].cands.first()), AddPhotos.needsLine(out[1]))
        // A find on the phone closer in time comes first
        val nearer = AddPhotos.placeByPosition(listOf(kurosu, stamp("t", "", at(22, 14, 10))), spots, day22)
        assertEquals(listOf("furusato", "kurosu"), nearer[1].cands.map { it.itemId })
    }

    @Test fun `the finds' times come from their own time and their photos, catch-ups without a time left out`() {
        fun find(id: String, item: String, t: Long, via: Via = Via.MANUAL) = Acquisition(id, item, t, via = via, createdAt = t)
        val finds = listOf(
            find("f1", "kurosu", at(22, 13, 41)),
            find("f2", "furusato", at(22, 12), Via.BULK),
            find("f3", "toka", at(20, 10)),
        )
        val photos = listOf(Photo("p1", "f2", "content://p1", PhotoKind.STAMP, at(22, 14, 22), createdAt = 0L))
        val times = AddPhotos.findTimes(finds, photos, listOf(at(22, 14)))
        assertEquals(setOf(AddPhotos.FindTime("kurosu", at(22, 13, 41), own = true), AddPhotos.FindTime("furusato", at(22, 14, 22))), times.toSet())
        assertTrue(AddPhotos.findTimes(finds, photos, emptyList()).isEmpty())
    }

    // ---- 3. Kurosu Ten's full name read is offered ----

    @Test fun `the exact read クロステン十日町 is offered Kurosu Ten and stops the reader`() {
        val p = stamp("k", "クロステン十日町", at(22, 13, 41))
        assertEquals(listOf("kurosu"), p.cands.map { it.itemId })
        assertTrue(AddPhotos.namesKnown("クロステン十日町", known))
        // its number split by a space still reads as テン
        assertEquals(listOf("kurosu"), stamp("k2", "クロス1 0十日町", at(22, 13, 41)).cands.map { it.itemId })
        // A roadside stamp's text naming only a station does not stop the reader: the review would drop it
        assertFalse(AddPhotos.namesKnown("道の駅\n十日町駅", known))
    }

    // ---- 4. The per-photo lines in the detailed log ----

    @Test fun `the dev log writes two lines per photo, none without the detailed log`() {
        val ps = listOf(stamp("a", "クロステン十日町", at(22, 13, 41)), stamp("b", "", at(22, 13, 45)))
        val on = java.nio.file.Files.createTempDirectory("addp-log-on").toFile()
        val logOn = FileLog(on, detailed = { true })
        AddPhotos.logBatch(logOn, ps, AddPhotos.plan(ps, emptyMap()))
        val lines = logOn.readAll().lines().filter { "D/AddPhotos" in it }
        assertEquals(4, lines.size)
        assertTrue(lines[0], lines[0].contains("Photo 1/2: needs you, Michi-no-Eki Kurosu Ten Tokamachi?, name, 12-22 13:41, stamp"))
        assertTrue(lines[1], lines[1].contains("Photo 1/2 read \"クロステン十日町\""))
        assertTrue(lines[2], lines[2].contains("Photo 2/2: needs you, nothing, no text, 12-22 13:45, stamp"))
        assertTrue(lines[3], lines[3].contains("Photo 2/2 read nothing"))
        val off = java.nio.file.Files.createTempDirectory("addp-log-off").toFile()
        val logOff = FileLog(off, detailed = { false })
        AddPhotos.logBatch(logOff, ps)
        assertTrue(logOff.readAll().lines().none { "AddPhotos" in it })
        on.deleteRecursively(); off.deleteRecursively()
    }
}
