package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * The Add photos rework (0.8.4, owner 2026-12-23, round 2 option B): rows grouped by what will happen (Needs you, New,
 * Adds photos), one plain line each, no row ticks, and the Add button counting the photos it puts in.
 */
class AddPhotosReworkTest {
    private fun at(day: Int, h: Int, m: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis

    private fun cand(id: String, why: AddPhotos.Why = AddPhotos.Why.NAME) = AddPhotos.Cand(id, id + "駅", id.replaceFirstChar { it.uppercase() }, why)

    /** A photo taken at [taken] (its date too), matched surely to [item] unless [sure] is false. */
    private fun shot(
        uri: String, item: String?, taken: Long? = at(22, 13), kind: String = PhotoKind.STAMP, sure: Boolean = true,
        read: String? = null, problem: AddPhotos.Problem? = null,
    ) = AddPhotos.P(
        uri, SharedPhoto(uri, takenAt = taken), screenshot = false, read = read, tagDate = null,
        cands = listOfNotNull(item?.let { cand(it, if (sure) AddPhotos.Why.NAME else AddPhotos.Why.CLOSE) }),
        pick = if (item != null && sure) 0 else null, kind = kind, date = taken,
        problem = problem ?: if (item != null && sure) null else AddPhotos.Problem.UNSURE,
    )

    private fun find(id: String, item: String, at: Long, via: Via = Via.MANUAL) = Acquisition(id, item, at, via = via, createdAt = at)
    private fun photo(find: String, at: Long, role: String = PhotoKind.STAMP) = Photo("p$find", find, "content://$find", role, at, createdAt = at)

    @Test fun `something not collected yet is New, with its type and day`() {
        val rows = AddPhotos.plan(listOf(shot("a", "matsudai")), mapOf("matsudai" to AddPhotos.Before(ItemType.ROADSIDE_STATION, null)))
        assertEquals(AddPhotos.Outcome.NEW, rows.single().outcome)
        assertEquals(AddPhotos.Line.Kind(AddPhotos.Count.STAMP, 0, at(22, 13)), rows.single().line)
        assertNull(rows.single().cover)
    }

    @Test fun `a photo within 30 minutes of a find joins it, and the picture shown stays`() {
        val f = find("f1", "tag", at(22, 9, 44))
        val before = mapOf("tag" to AddPhotos.Before(ItemType.EKITAG, f, listOf(photo("f1", at(22, 9, 44), PhotoKind.EKITAG)), cover = "content://cover"))
        val row = AddPhotos.plan(listOf(shot("a", "tag", at(22, 10, 0), PhotoKind.PLACE)), before).single()
        assertEquals(AddPhotos.Outcome.ADDS, row.outcome)
        assertEquals(AddPhotos.Line.ToFind(at(22, 9, 44)), row.line)
        assertEquals("content://cover", row.cover)
    }

    @Test fun `a photo of something collected, on another day or long after the find, adds photos as a new visit`() {
        val f = find("f1", "card", at(6, 12), via = Via.BULK)
        val before = mapOf("card" to AddPhotos.Before(ItemType.MANHOLE_CARD, f, emptyList(), cover = "content://cover"))
        val otherDay = AddPhotos.plan(listOf(shot("a", "card", at(22, 13), PhotoKind.MANHOLE)), before).single()
        assertEquals(AddPhotos.Outcome.ADDS, otherDay.outcome)
        assertEquals(AddPhotos.Line.NewVisit(at(22, 13)), otherDay.line)
        // Its picture stays: something collected keeps the picture it shows
        assertEquals("content://cover", otherDay.cover)

        val timed = find("f2", "stamp", at(22, 9))
        val later = mapOf("stamp" to AddPhotos.Before(ItemType.EKI_STAMP, timed, listOf(photo("f2", at(22, 9)))))
        val second = AddPhotos.plan(listOf(shot("b", "stamp", at(22, 13))), later).single()
        assertEquals(AddPhotos.Outcome.ADDS, second.outcome)
        assertEquals(AddPhotos.Line.NewVisit(at(22, 13)), second.line)
        val within = AddPhotos.plan(listOf(shot("c", "stamp", at(22, 9, 20), PhotoKind.PLACE)), later).single()
        assertEquals(AddPhotos.Outcome.ADDS, within.outcome)
        assertEquals(AddPhotos.Line.ToFind(at(22, 9)), within.line)
    }

    @Test fun `something collected is never New (Poco check, C001 a day later)`() {
        // C001 collected on 22 Dec; its photo of 23 Dec went under New and its sheet said New find
        val f = find("f1", "c001", at(22, 14, 22))
        val before = mapOf("c001" to AddPhotos.Before(ItemType.MANHOLE_CARD, f, listOf(photo("f1", at(22, 14, 22))), cover = "content://c001"))
        val row = AddPhotos.plan(listOf(shot("a", "c001", at(23, 10), PhotoKind.MANHOLE)), before).single()
        assertEquals(AddPhotos.Outcome.ADDS, row.outcome)
        assertEquals(AddPhotos.Line.NewVisit(at(23, 10)), row.line)
        // Two photos, one within 30 minutes of the find and one the next day: still Adds photos, a new visit that day
        val mixed = AddPhotos.plan(listOf(shot("b", "c001", at(22, 14, 30), PhotoKind.PLACE), shot("c", "c001", at(23, 10), PhotoKind.MANHOLE)), before).single()
        assertEquals(AddPhotos.Outcome.ADDS, mixed.outcome)
        assertEquals(AddPhotos.Line.NewVisit(at(23, 10)), mixed.line)
    }

    // Poco check, 2027-01-02: two Tokamachi Ekitag screens of 20 and 21 Dec made two visits, and the card named only 20 Dec
    @Test fun `a row that makes visits on two days names both days`() {
        val f = find("f1", "tag", at(1, 12))
        val before = mapOf("tag" to AddPhotos.Before(ItemType.EKITAG, f, listOf(photo("f1", at(1, 12), PhotoKind.EKITAG))))
        val row = AddPhotos.plan(listOf(shot("a", "tag", at(20, 13), PhotoKind.EKITAG), shot("b", "tag", at(21, 13), PhotoKind.EKITAG)), before).single()
        assertEquals(AddPhotos.Outcome.ADDS, row.outcome)
        assertEquals(AddPhotos.Line.NewVisit(at(20, 13), listOf(at(20, 13), at(21, 13))), row.line)
        // One day stays as it was
        val one = AddPhotos.plan(listOf(shot("c", "tag", at(20, 13), PhotoKind.EKITAG)), before).single()
        assertEquals(AddPhotos.Line.NewVisit(at(20, 13)), one.line)
    }

    @Test fun `Cover photo stays only on Adds photos rows`() {
        // Not collected, though it has a picture (a card picture from the catalogue): no cover line. A cover photo of a
        // card not collected adds a photo and leaves the card to get (owner, 2026-12-31), so it is no New card
        val row = AddPhotos.plan(listOf(shot("a", "a001", kind = PhotoKind.MANHOLE)),
            mapOf("a001" to AddPhotos.Before(ItemType.MANHOLE_CARD, null, cover = "content://card"))).single()
        assertEquals(AddPhotos.Outcome.ADDS, row.outcome)
        assertEquals(AddPhotos.Line.CoverOnly(at(22, 13)), row.line)
        assertNull(row.cover)
        // The card itself on a card not collected is New, and no cover line
        val card = AddPhotos.plan(listOf(shot("c", "a001", kind = PhotoKind.STAMP)),
            mapOf("a001" to AddPhotos.Before(ItemType.MANHOLE_CARD, null, cover = "content://card"))).single()
        assertEquals(AddPhotos.Outcome.NEW, card.outcome)
        assertNull(card.cover)
        // Collected without a picture: no cover line either
        val f = find("f1", "a001", at(22, 13))
        assertNull(AddPhotos.plan(listOf(shot("b", "a001", at(22, 13, 5))), mapOf("a001" to AddPhotos.Before(ItemType.MANHOLE_CARD, f))).single().cover)
    }

    @Test fun `a roadside stamp is a stamp, never a station stamp, also while its item is loading`() {
        assertEquals(AddPhotos.Count.STAMP, AddPhotos.count(PhotoKind.STAMP, null))
        assertEquals(AddPhotos.Count.STAMP, AddPhotos.count(PhotoKind.STAMP, ItemType.ROADSIDE_STATION))
        val rows = AddPhotos.plan(listOf(shot("a", "matsudai")), emptyMap(), typeOf = { ItemType.ROADSIDE_STATION })
        assertEquals(AddPhotos.Line.Kind(AddPhotos.Count.STAMP, 0, at(22, 13)), rows.single().line)
        val station = AddPhotos.plan(listOf(shot("b", "tokamachi")), emptyMap(), typeOf = { ItemType.EKI_STAMP })
        assertEquals(AddPhotos.Line.Kind(AddPhotos.Count.STATION_STAMP, 0, at(22, 13)), station.single().line)
    }

    @Test fun `the detailed log has two short lines per photo, what was made of it and the text read`() {
        val p = shot("a", "kurosu", sure = false, read = "クロステン十日町").copy(text = "道の駅\nクロステン十日町\r\n2026\u000b" + "あ".repeat(500))
        val (line, text) = AddPhotos.logLines(2, 6, p)
        assertEquals("Photo 2/6: needs you, Kurosu?, close name, 12-22 13:00, stamp", line)
        // the text read, cut to 40 characters
        assertTrue(text, text.startsWith("Photo 2/6 read \"道の駅 / クロステン十日町 / 2026 / あ"))
        assertEquals(40, text.substringAfter("\"").removeSuffix("\"").length)
        assertFalse(line + text, (line + text).any { it.isISOControl() })
    }

    @Test fun `a photo with only a day joins a find of that day`() {
        val f = find("f1", "card", at(6, 12), via = Via.BULK)
        val p = shot("a", "card", null, PhotoKind.STAMP).copy(date = at(6, 12))
        val row = AddPhotos.plan(listOf(p), mapOf("card" to AddPhotos.Before(ItemType.MANHOLE_CARD, f))).single()
        assertEquals(AddPhotos.Outcome.ADDS, row.outcome)
        assertEquals(AddPhotos.Line.ToFind(at(6, 12)), row.line)
    }

    @Test fun `two photos of one new thing are one New row, and the second joins the find the first makes`() {
        val rows = AddPhotos.plan(
            listOf(shot("a", "kurosu", at(22, 13, 41)), shot("b", "kurosu", at(22, 13, 44), PhotoKind.PLACE)),
            mapOf("kurosu" to AddPhotos.Before(ItemType.ROADSIDE_STATION, null)),
        )
        assertEquals(1, rows.size)
        assertEquals(AddPhotos.Outcome.NEW, rows[0].outcome)
        assertEquals(AddPhotos.Line.Kind(AddPhotos.Count.STAMP, 1, at(22, 13, 41)), rows[0].line)
        assertEquals(2, rows[0].photos)
    }

    @Test fun `a photo not sure needs you, and says why plainly`() {
        val unsure = shot("a", "kurosu", sure = false, read = "クロステン十日町")
        val row = AddPhotos.plan(listOf(unsure), emptyMap()).single()
        assertEquals(AddPhotos.Outcome.NEEDS_YOU, row.outcome)
        assertEquals(AddPhotos.Line.ReadAs("クロステン十日町"), row.line)
        assertEquals(AddPhotos.Line.Close, AddPhotos.needsLine(shot("b", "kurosu", sure = false)))
        assertEquals(AddPhotos.Line.Unknown, AddPhotos.needsLine(shot("c", null)))
        val notHere = shot("d", null, problem = AddPhotos.Problem.NOT_ON_PHONE, read = "十日町駅")
            .copy(cands = listOf(AddPhotos.Cand(null, "十日町駅", null, AddPhotos.Why.READ)))
        assertEquals(AddPhotos.Line.NotInRegions, AddPhotos.needsLine(notHere))
        assertFalse(AddPhotos.canSayYes(notHere))
        assertEquals(AddPhotos.Line.Unclear, AddPhotos.needsLine(shot("e", null, problem = AddPhotos.Problem.WEAK, read = "宮駅")))
        val away = shot("f", "tokamachi", sure = false).copy(near = AddPhotos.Near("tokamachi", 30))
        assertEquals(AddPhotos.Line.Away(30), AddPhotos.needsLine(away))
    }

    @Test fun `a custom spot is part of New`() {
        val own = shot("a", null).copy(cands = listOf(AddPhotos.Cand(null, "新駅", null, AddPhotos.Why.CUSTOM)), pick = 0, problem = null)
        val row = AddPhotos.plan(listOf(own), emptyMap()).single()
        assertEquals(AddPhotos.Outcome.NEW, row.outcome)
        assertEquals(AddPhotos.Line.Custom, row.line)
    }

    @Test fun `rows show Needs you first, then New, then Adds photos`() {
        val f = find("f1", "tag", at(22, 13))
        val rows = AddPhotos.plan(
            listOf(shot("a", "tag", at(22, 13, 5), PhotoKind.PLACE), shot("b", "matsudai"), shot("c", "kurosu", sure = false)),
            mapOf("tag" to AddPhotos.Before(ItemType.EKITAG, f), "matsudai" to AddPhotos.Before(ItemType.ROADSIDE_STATION, null)),
        )
        assertEquals(listOf(AddPhotos.Outcome.NEEDS_YOU, AddPhotos.Outcome.NEW, AddPhotos.Outcome.ADDS), rows.map { it.outcome })
    }

    @Test fun `Add counts the photos in New and Adds photos, not those that need you or are skipped`() {
        val f = find("f1", "tag", at(22, 13))
        val ps = listOf(
            shot("a", "kurosu"), shot("b", "kurosu", at(22, 13, 3), PhotoKind.PLACE), shot("c", "tag", at(22, 13, 5)),
            shot("d", "x", sure = false), shot("e", "matsudai").copy(skipped = true),
        )
        val rows = AddPhotos.plan(ps, mapOf("tag" to AddPhotos.Before(ItemType.EKITAG, f)))
        assertEquals(3, AddPhotos.addCount(rows))
    }

    @Test fun `Skip takes a photo out of its group and Put back brings it back`() {
        val ps = listOf(shot("a", "kurosu"), shot("b", "matsudai"))
        val skipped = ps.map { if (it.uri == "b") it.copy(skipped = true) else it }
        val rows = AddPhotos.plan(skipped, emptyMap())
        assertEquals(listOf("kurosu"), rows.map { it.itemId })
        assertEquals(1, AddPhotos.addCount(rows))
        val back = skipped.map { if (it.uri == "b") it.copy(skipped = false) else it }
        assertEquals(2, AddPhotos.addCount(AddPhotos.plan(back, emptyMap())))
        // A photo that needs you can be skipped too: it leaves Needs you
        val unsure = listOf(shot("c", "x", sure = false).copy(skipped = true))
        assertTrue(AddPhotos.plan(unsure, emptyMap()).isEmpty())
    }

    @Test fun `Yes in the row takes the best guess, the type follows it, and the row then counts`() {
        val unsure = shot("a", "kurosu", sure = false, kind = PhotoKind.OTHER)
        assertTrue(AddPhotos.canSayYes(unsure))
        assertEquals(0, AddPhotos.addCount(AddPhotos.plan(listOf(unsure), emptyMap())))
        val yes = AddPhotos.answerYes(unsure, ItemType.ROADSIDE_STATION)
        assertEquals(0, yes.pick)
        assertNull(yes.problem)
        assertEquals(PhotoKind.STAMP, yes.kind)
        val row = AddPhotos.plan(listOf(yes), mapOf("kurosu" to AddPhotos.Before(ItemType.ROADSIDE_STATION, null))).single()
        assertEquals(AddPhotos.Outcome.NEW, row.outcome)
        assertEquals(1, AddPhotos.addCount(listOf(row)))
        assertFalse(AddPhotos.canSayYes(yes))
    }

    @Test fun `Same visit as asks about the thing Yes picks`() {
        val spots = listOf(
            AddPhotos.Spot("tokamachi", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.1300, 138.7550),
            AddPhotos.Spot("kurosu", ItemType.ROADSIDE_STATION, "道の駅クロステン十日町", "Kurosu Ten Tokamachi", 37.1301, 138.7551),
        )
        val anchor = AddPhotos.P(
            "a", SharedPhoto("a", 37.1301, 138.7551, at(22, 13, 41)), false, null, null,
            listOf(AddPhotos.Cand("kurosu", "道の駅クロステン十日町", "Kurosu Ten Tokamachi", AddPhotos.Why.NAME)), 0, PhotoKind.STAMP, at(22, 13, 41), null,
        )
        val sign = AddPhotos.P("b", SharedPhoto("b", takenAt = at(22, 13, 44)), false, null, null, emptyList(), null, PhotoKind.OTHER, at(22, 13, 44), AddPhotos.Problem.NOT_EKITAG)
        val placed = AddPhotos.placeByPosition(listOf(anchor, sign), spots)[1]
        assertEquals("kurosu", placed.cands.first().itemId)
        val line = AddPhotos.needsLine(placed)
        assertTrue(line is AddPhotos.Line.SameVisit)
        assertEquals("kurosu", (line as AddPhotos.Line.SameVisit).cand.itemId)
        assertEquals("kurosu", AddPhotos.answerYes(placed, ItemType.ROADSIDE_STATION).chosen?.itemId)
    }
}
