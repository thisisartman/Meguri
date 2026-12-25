package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar

/**
 * The Poco check of build addphotos4 (2026-12-24): the C001 cover 26 minutes after the C001 find was asked about under
 * Needs you with "No name read" though 十日町 was read; the log said "near 0 min" for Matsudai and C001; the Tokamachi
 * screenshot taken at 09:44 was logged at 12:00; the log lines were 88 to 298 characters.
 */
class AddPhotosPoco4Test {
    private fun at(day: Int, h: Int, m: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis

    private val known = listOf(
        PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
        PhotoSuggest.Known("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", code = "15-210-A001"),
        PhotoSuggest.Known("b001", ItemType.MANHOLE_CARD, "十日町市 B001", "Tokamachi-shi B001", code = "15-210-B001"),
        PhotoSuggest.Known("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", code = "15-210-C001"),
    )

    private val spots = listOf(
        AddPhotos.Spot("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan", 37.1324, 138.6139),
        AddPhotos.Spot("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
        AddPhotos.Spot("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", 37.132612, 138.613829),
        AddPhotos.Spot("b001", ItemType.MANHOLE_CARD, "十日町市 B001", "Tokamachi-shi B001", 37.2, 138.7),
        AddPhotos.Spot("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", 37.141477, 138.755929),
    )

    private fun find(id: String, item: String, t: Long, via: Via = Via.MANUAL) = Acquisition(id, item, t, via = via, createdAt = t)
    private fun photo(id: String, find: String, t: Long, role: String = PhotoKind.STAMP) = Photo(id, find, "content://$id", role, t, createdAt = t)

    private fun cover(uri: String, text: String, taken: Long) = AddPhotos.withLook(
        AddPhotos.build(SharedPhoto(uri, takenAt = taken), text, false, null, known, cover = true), cover = true, preview = null)

    private fun stamp(uri: String, text: String, taken: Long) = AddPhotos.withLook(
        AddPhotos.build(SharedPhoto(uri, takenAt = taken), text, false, null, known, stamp = true), cover = false, preview = null, stamp = true)

    // The C001 find at 11:17, with this very cover photo already on it at 11:43 (as on the Poco)
    private val c001Find = find("fc", "c001", at(22, 11, 17))
    private val c001Photos = listOf(photo("pc", "fc", at(22, 11, 43), PhotoKind.MANHOLE))
    private val furusatoFind = find("ff", "furusato", at(22, 14, 22))
    private val furusatoPhotos = listOf(photo("pf", "ff", at(22, 14, 32)))

    private fun times(vararg t: Long) = AddPhotos.findTimes(listOf(c001Find, furusatoFind), c001Photos + furusatoPhotos, t.toList())

    // ---- 1. A cover within 30 minutes of a card's find goes straight to Adds photos ----

    @Test fun `the C001 cover 26 minutes after its find adds photos to that find, no question`() {
        val p = AddPhotos.placeByPosition(listOf(cover("c", "国宝.\n十日町", at(22, 11, 43))), spots, times(at(22, 11, 43))).single()
        assertEquals("c001", p.chosen?.itemId)
        assertEquals(AddPhotos.Why.VISIT, p.chosen?.why)
        assertNull(p.problem)
        val rows = AddPhotos.plan(listOf(p), mapOf("c001" to AddPhotos.Before(ItemType.MANHOLE_CARD, c001Find, c001Photos)))
        assertEquals(AddPhotos.Outcome.ADDS, rows.single().outcome)
        assertEquals(AddPhotos.Line.ToFind(at(22, 11, 17)), rows.single().line)
    }

    @Test fun `a cover near the finds of two cards is still asked`() {
        val a001Find = find("fa", "a001", at(22, 11, 30))
        val t = AddPhotos.findTimes(listOf(c001Find, a001Find), emptyList(), listOf(at(22, 11, 40)))
        val p = AddPhotos.placeByPosition(listOf(cover("c", "十日町", at(22, 11, 40))), spots, t).single()
        assertNull(p.pick)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(listOf("a001", "c001"), p.cands.take(2).map { it.itemId })
    }

    @Test fun `a cover near only a card photo of the batch, or a stamp near a find, is still asked`() {
        val card = AddPhotos.P("k", SharedPhoto("k", takenAt = at(22, 11, 30)), false, null, null,
            listOf(AddPhotos.Cand("c001", "十日町市 C001", "Tokamachi-shi C001", AddPhotos.Why.CODE)), 0, PhotoBundle.CARD, at(22, 11, 30), null)
        val out = AddPhotos.placeByPosition(listOf(card, cover("c", "", at(22, 11, 40))), spots)
        assertEquals("c001", out[1].cands.first().itemId)
        assertNull(out[1].pick)
        val s = AddPhotos.placeByPosition(listOf(stamp("s", "", at(22, 14, 32))), spots, times(at(22, 14, 32))).single()
        assertEquals("furusato", s.cands.first().itemId)
        assertNull(s.pick)
    }

    @Test fun `a row asking about a visit says No name read only when nothing was read`() {
        // A cover reading its city near a card photo of the batch: asked, its row says no word about reading
        val card = AddPhotos.P("k", SharedPhoto("k", takenAt = at(22, 11, 30)), false, null, null,
            listOf(AddPhotos.Cand("c001", "十日町市 C001", "Tokamachi-shi C001", AddPhotos.Why.CODE)), 0, PhotoBundle.CARD, at(22, 11, 30), null)
        val read = AddPhotos.placeByPosition(listOf(card, cover("c", "十日町", at(22, 11, 40))), spots)[1]
        assertTrue(AddPhotos.needsLine(read) is AddPhotos.Line.SameVisit)
        assertEquals("十日町", read.stampRead)
        assertFalse(AddPhotos.saysNoName(read))
        // The Matsudai stamp with nothing clear read
        val s = AddPhotos.placeByPosition(listOf(stamp("s", "るるさとる", at(22, 14, 32))), spots, times(at(22, 14, 32))).single()
        assertTrue(AddPhotos.needsLine(s) is AddPhotos.Line.SameVisit)
        assertTrue(AddPhotos.saysNoName(s))
    }

    // ---- 2. The minutes from a find ----

    @Test fun `the minutes are told from the find's own time, not the same picture already on it`() {
        val s = AddPhotos.placeByPosition(listOf(stamp("s", "", at(22, 14, 32))), spots, times(at(22, 14, 32))).single()
        assertEquals(10, s.near?.minutes)
        val c = AddPhotos.placeByPosition(listOf(cover("c", "", at(22, 11, 43))), spots, times(at(22, 11, 43))).single()
        assertEquals(26, c.near?.minutes)
    }

    @Test fun `a find without a time of its own counts its other photos, else the same picture`() {
        val day = find("fd", "furusato", at(22, 12), Via.BULK)
        val other = AddPhotos.findTimes(listOf(day), listOf(photo("p1", "fd", at(22, 14, 32)), photo("p2", "fd", at(22, 14, 20))), listOf(at(22, 14, 32)))
        assertEquals(12, AddPhotos.placeByPosition(listOf(stamp("s", "", at(22, 14, 32))), spots, other).single().near?.minutes)
        val only = AddPhotos.findTimes(listOf(day), listOf(photo("p1", "fd", at(22, 14, 32))), listOf(at(22, 14, 32)))
        val p = AddPhotos.placeByPosition(listOf(stamp("s", "", at(22, 14, 32))), spots, only).single()
        assertEquals("furusato", p.cands.first().itemId)
        assertEquals(0, p.near?.minutes)
    }

    // ---- 3. A screenshot's time ----

    private val tagText = "09:44 BOO\n10P 獲得!\n十日町駅\nスタンプ獲得!\n2026.12.22"
    private fun screenshot(taken: Long?, text: String = tagText) = AddPhotos.build(SharedPhoto("t", takenAt = taken), text, true, null, known)

    @Test fun `a screenshot taken on its tag's day keeps its time and makes a timed find`() {
        val p = screenshot(at(22, 9, 44))
        assertEquals(at(22, 9, 44), p.date)
        assertTrue(AddPhotos.timed(p))
    }

    @Test fun `a screenshot with no time of its own takes the clock at the top of its screen on the tag's day`() {
        val p = screenshot(null)
        assertEquals(at(22, 9, 44), p.date)
        assertEquals(at(22, 9, 44), p.photo.takenAt)
        assertTrue(AddPhotos.timed(p))
        // no clock read: the tag's day, untimed, as before
        val noClock = screenshot(null, "十日町駅\n2026.12.22")
        assertEquals(AddPhotos.tagDate("2026.12.22"), noClock.date)
        assertFalse(AddPhotos.timed(noClock))
    }

    @Test fun `a screenshot taken days after its tag counts on the tag's day`() {
        val p = screenshot(at(25, 20, 10))
        assertEquals(AddPhotos.tagDate("2026.12.22"), p.date)
        assertFalse(AddPhotos.timed(p))
    }

    @Test fun `the time in a file's name, a Pixel's in UTC`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val want = LocalDateTime.of(2026, 12, 22, 9, 44, 12).atZone(tokyo).toInstant().toEpochMilli()
        assertEquals(want, SharedPhotoReader.nameMillis("Screenshot_20261222-094412.png", tokyo))
        assertEquals(want, SharedPhotoReader.nameMillis("Screenshot_2026-12-22-09-44-12-123_com.app.png", tokyo))
        assertEquals(want, SharedPhotoReader.nameMillis("IMG_20261222_094412.jpg", tokyo))
        assertEquals(want, SharedPhotoReader.nameMillis("PXL_20261222_004412123.jpg", tokyo))
        assertNull(SharedPhotoReader.nameMillis("meguri_t_5_toka_ekitag.jpg", tokyo))
        assertNull(SharedPhotoReader.nameMillis("Screenshot_20261340-994412.png", tokyo))
        assertNull(SharedPhotoReader.nameMillis(null, tokyo))
    }

    // ---- 4. Two short lines per photo ----

    @Test fun `each photo has two lines under 100 characters, the text cut to 40`() {
        val long = "のまつだい 、ふるさと\n道253\n越後松代レ\n代細田の\nの駅ほつだいお\n道25°\n3号 越後\n202617/22(火"
        val ps = AddPhotos.placeByPosition(listOf(stamp("m", long, at(22, 14, 32)), cover("c", "国宝.\n十日町", at(22, 11, 43)), screenshot(null)),
            spots, times(at(22, 14, 32), at(22, 11, 43)))
        val lines = ps.flatMapIndexed { i, p -> AddPhotos.logLines(i + 1, ps.size, p) }
        assertEquals(6, lines.size)
        assertTrue(lines.joinToString("\n"), lines.all { it.length < 100 })
        assertEquals("Photo 1/3: needs you, Michi-no-Eki Matsudai Furusato Kaikan?, visit 10 min, 12-22 14:32, stamp", lines[0])
        assertEquals("Photo 2/3: ready, Tokamachi-shi C001, visit 26 min, 12-22 11:43, manhole cover", lines[2])
        assertTrue(lines[4], lines[4].endsWith("12-22 09:44, ekitag"))
        assertEquals(40, lines[1].substringAfter("\"").removeSuffix("\"").length)
        // in the screen's groups once planned
        val rows = AddPhotos.plan(ps, mapOf("c001" to AddPhotos.Before(ItemType.MANHOLE_CARD, c001Find, c001Photos)))
        val outcome = rows.first { it.first.uri == "c" }.outcome
        assertTrue(AddPhotos.logLines(2, 3, ps[1], outcome)[0].startsWith("Photo 2/3: adds photos, Tokamachi-shi C001"))
    }
}
