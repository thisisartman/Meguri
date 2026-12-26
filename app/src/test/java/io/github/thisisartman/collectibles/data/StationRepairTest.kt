package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.profileTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** The repair of finds from before stations had a stamp per operator (owner's day at Tokamachi, 2026-12-22). */
class StationRepairTest {
    private val tz = TimeZone.getTimeZone("Asia/Tokyo")
    private fun at(h: Int, m: Int, s: Int = 0, ms: Int = 0, day: Int = 22) = Calendar.getInstance(tz).apply {
        clear(); set(2026, Calendar.DECEMBER, day, h, m, s); set(Calendar.MILLISECOND, ms)
    }.timeInMillis
    private val dayStart = at(0, 0)
    private val updated = at(8, 0, day = 23)

    private fun item(id: String, type: ItemType, name: String = "十日町駅", origin: Origin = Origin.CSV_IMPORT, parent: String? = null,
                     line: String? = null, lat: Double? = 37.134697, created: Long = 1) =
        Item(id = id, type = type, nameJa = name, nameRomaji = "Tokamachi Station".takeIf { name == "十日町駅" }, lat = lat, lng = lat?.let { 138.75594 },
            origin = origin, parentItemId = parent, lineName = line, createdAt = created, updatedAt = created, catalogKey = if (origin == Origin.USER) null else "$type:$id")
    private fun find(id: String, item: String, at: Long, via: Via = Via.MANUAL) = Acquisition(id = id, itemId = item, acquiredAt = at, via = via, createdAt = at)
    private fun photo(id: String, find: String, role: String, taken: Long?) = Photo(id = id, acquisitionId = find, contentUri = "file://$id", role = role, takenAt = taken, createdAt = (taken ?: 0) + 5000)

    /** The owner's backup of 2026-12-22 14:35 as it would be after the update brought the Hokuhoku stamp and tag. */
    private fun ownersDay(): StationRepair.Data {
        val items = listOf(
            item("jr", ItemType.EKI_STAMP),
            item("hk", ItemType.EKI_STAMP, parent = "jr", created = updated),
            item("tag-jr", ItemType.EKITAG, line = "飯山線"),
            item("tag-hk", ItemType.EKITAG, parent = "jr", line = "ほくほく線", created = updated),
            item("own", ItemType.EKI_STAMP, name = "Tokamachi Station", origin = Origin.USER, lat = null, created = at(9, 48, 48)),
            item("c001", ItemType.MANHOLE_CARD, name = "十日町市 C001", lat = null),
            item("a001", ItemType.MANHOLE_CARD, name = "十日町市 A001", lat = null),
            item("kurosu", ItemType.ROADSIDE_STATION, name = "クロス10", lat = null),
            item("matsudai", ItemType.ROADSIDE_STATION, name = "まつだい", lat = null),
        )
        val finds = listOf(
            find("toka", "own", at(9, 48, 51, 665), Via.BULK),
            find("c", "c001", at(11, 17, 25), Via.BULK),
            find("k", "kurosu", at(13, 41, 19)),
            find("m", "matsudai", at(14, 22, 29)),
            find("a", "a001", at(14, 27, 48)),
        )
        val photos = listOf(
            photo("e1", "toka", PhotoKind.EKITAG, at(9, 44, 54)),
            photo("s1", "toka", PhotoKind.STAMP, at(9, 48, 51, 667)),
            photo("pl", "toka", PhotoKind.PLACE, at(13, 55, 32)),
            photo("e2", "toka", PhotoKind.EKITAG, at(13, 58, 47)),
            photo("s2", "toka", PhotoKind.STAMP, at(13, 59, 30)),
            photo("cs", "c", PhotoKind.STAMP, at(11, 17, 25, 888)),
            photo("ks", "k", PhotoKind.STAMP, at(13, 41, 28)),
        )
        return StationRepair.Data(items, finds, photos, listOf(LineStation("JR_IIYAMA", "jr", 26), LineStation("HOKUETSU_HOKUHOKU", "hk", 5)))
    }

    private var n = 0
    private fun newId() = "new-${n++}"
    private fun countOn(d: StationRepair.Data) = TripReport.countOn(d.finds.mapNotNull { it.acquiredAt }, dayStart, tz)

    /** The whole repair with the owner's answers: link, then Tokamachi's photos by line. */
    private fun repaired(): Pair<StationRepair.Data, Set<String>> {
        var d = ownersDay()
        d = StationRepair.applyTo(d, StationRepair.retimes(d, tz).flatMap { StationRepair.changes(it) })
        StationRepair.links(d).forEach { l -> d = StationRepair.applyTo(d, StationRepair.changes(d, l)) }
        val done = mutableSetOf<String>()
        StationRepair.regroups(d, tz = tz).forEach { r ->
            val answers = r.auto ?: mapOf("s1" to "jr", "s2" to "hk", "e1" to "tag-jr", "e2" to "tag-hk").filterKeys { k -> r.entries.any { it.photo.id == k } }
            d = StationRepair.applyTo(d, StationRepair.changes(d, r, answers, updated, ::newId, tz))
            done += r.findId
        }
        return d to done
    }

    @Test fun catchUpsTimedFromAPhotoAreTimed() {
        val r = StationRepair.retimes(ownersDay(), tz)
        assertEquals(setOf("toka", "c"), r.map { it.findId }.toSet())
        assertEquals(at(11, 17, 25, 888), r.first { it.findId == "c" }.at)
    }

    @Test fun aBatchOfCatchUpsOrADayPickedByHandStays() {
        val d = ownersDay()
        val batch = d.copy(
            finds = d.finds + find("b1", "a001", at(8, 41, 24, 447), Via.BULK) + find("b2", "c001", at(8, 41, 24, 447), Via.BULK) + find("noon", "kurosu", at(12, 0), Via.BULK),
            photos = d.photos + photo("b1p", "b1", PhotoKind.STAMP, at(8, 41, 24, 900)) + photo("np", "noon", PhotoKind.STAMP, at(12, 0, 0, 300)),
        )
        val ids = StationRepair.retimes(batch, tz).map { it.findId }
        assertFalse("b1" in ids)
        assertFalse("noon" in ids)
    }

    @Test fun yourOwnStationIsOfferedForLinking() {
        val l = StationRepair.links(ownersDay())
        assertEquals(listOf(StationRepair.Link("own", "jr")), l)
        assertTrue(StationRepair.links(ownersDay(), declined = setOf("own")).isEmpty())
    }

    @Test fun tokamachiIsAskedOnceNotBeforeTheLinkIsAnswered() {
        val d = ownersDay()
        assertTrue(StationRepair.regroups(d, waiting = setOf("own"), tz = tz).none { it.findId == "toka" })
        val linked = StationRepair.applyTo(d, StationRepair.changes(d, StationRepair.links(d).single()))
        val r = StationRepair.regroups(linked, tz = tz).single()
        assertTrue(r.ask)
        assertEquals(setOf("jr", "hk"), r.entries.first { it.photo.id == "s1" }.options.map { it.itemId }.toSet())
        assertEquals(setOf("tag-jr", "tag-hk"), r.entries.first { it.photo.id == "e1" }.options.map { it.itemId }.toSet())
    }

    @Test fun ownersDayIsEightFindsAndEveryCountAgrees() {
        assertEquals(5, countOn(ownersDay()))
        val (d, _) = repaired()
        assertEquals(8, countOn(d))
        val toka = d.finds.filter { it.itemId in setOf("jr", "hk", "tag-jr", "tag-hk") }
        assertEquals(setOf("jr", "hk", "tag-jr", "tag-hk"), toka.map { it.itemId }.toSet())
        assertTrue(toka.none { it.via == Via.BULK })
        assertEquals(at(9, 44, 54), toka.single { it.itemId == "tag-jr" }.acquiredAt)
        assertEquals(at(13, 59, 30), toka.single { it.itemId == "hk" }.acquiredAt)
        assertEquals(at(9, 48, 51, 667), toka.single { it.itemId == "jr" }.acquiredAt)
        assertFalse(d.items.any { it.id == "own" })
        // Every photo kept, each on the find of what it shows; the place photo with the afternoon visit
        assertEquals(ownersDay().photos.map { it.id }.toSet(), d.photos.map { it.id }.toSet())
        val findOf = d.photos.associate { it.id to d.finds.first { f -> f.id == it.acquisitionId }.itemId }
        assertEquals("hk", findOf["s2"]); assertEquals("tag-hk", findOf["e2"]); assertEquals("tag-hk", findOf["pl"])
        // Timeline, Trip report and My book: one count
        val times = d.finds.mapNotNull { it.acquiredAt }
        val report = TripReport.lines(d.finds.filter { TripReport.dayStart(it.acquiredAt!!, tz) == dayStart }
            .map { f -> ReportRow(f, d.items.first { it.id == f.itemId }) })
        assertEquals(8, report.total)
        assertEquals(0, report.caughtUp)
        assertEquals(8, TripReport.days(times, tz).first { it.first == dayStart }.second)
        val rows = d.items.map { i -> ItemRow(i, d.finds.count { it.itemId == i.id }, d.finds.filter { it.itemId == i.id }.mapNotNull { it.acquiredAt }.maxOrNull(), null) }
        val tz0 = TimeZone.getDefault()
        try {
            TimeZone.setDefault(tz)
            assertEquals(8, profileTotals(rows, at(20, 0), times).today)
        } finally { TimeZone.setDefault(tz0) }
    }

    @Test fun theRepairIsIdempotent() {
        val (d, done) = repaired()
        assertTrue(StationRepair.retimes(d, tz).isEmpty())
        assertTrue(StationRepair.links(d).isEmpty())
        assertTrue(StationRepair.regroups(d, done, tz = tz).isEmpty())
    }

    @Test fun aTagOnAStampOfOneLineGoesToItsTagAtItsTime() {
        val items = listOf(item("st", ItemType.EKI_STAMP, name = "大宮駅", lat = 35.9), item("tg", ItemType.EKITAG, name = "大宮駅", lat = 35.9))
        val d = StationRepair.Data(items, listOf(find("f", "st", at(22, 11, 2))),
            listOf(photo("s", "f", PhotoKind.STAMP, at(22, 8, 26)), photo("e", "f", PhotoKind.EKITAG, at(22, 9, 41))))
        val r = StationRepair.regroups(d, tz = tz).single()
        assertFalse(r.ask)
        val after = StationRepair.applyTo(d, StationRepair.changes(d, r, r.auto!!, updated, ::newId, tz))
        assertEquals(2, after.finds.size)
        val tag = after.finds.single { it.itemId == "tg" }
        assertEquals(at(22, 9, 41), tag.acquiredAt)
        assertEquals(Via.MANUAL, tag.via)
        assertTrue(StationRepair.regroups(after, tz = tz).isEmpty())
    }

    @Test fun aStampFindMadeByAnEkitagScreenshotBecomesTheTagsFind() {
        // Kawagoe: the find was made from the screenshot, nothing else on it
        val items = listOf(item("st", ItemType.EKI_STAMP, name = "川越駅", lat = 35.9), item("tg", ItemType.EKITAG, name = "川越駅", lat = 35.9))
        val d = StationRepair.Data(items, listOf(find("f", "st", at(19, 48, 39))), listOf(photo("e", "f", PhotoKind.EKITAG, at(19, 48, 39, 603))))
        val r = StationRepair.regroups(d, tz = tz).single()
        val after = StationRepair.applyTo(d, StationRepair.changes(d, r, r.auto!!, updated, ::newId, tz))
        assertEquals(listOf("tg"), after.finds.map { it.itemId })
    }

    @Test fun aStampCollectedOnADayKeepsItsFindWhenItsScreenshotCameLater() {
        // Kita-Toda: collected on a day picked by hand (noon), the screenshot from that evening
        val items = listOf(item("st", ItemType.EKI_STAMP, name = "北戸田駅", lat = 35.8), item("tg", ItemType.EKITAG, name = "北戸田駅", lat = 35.8))
        val d = StationRepair.Data(items, listOf(find("f", "st", at(12, 0), Via.BULK)), listOf(photo("e", "f", PhotoKind.EKITAG, at(17, 51, 18))))
        val r = StationRepair.regroups(d, tz = tz).single()
        val after = StationRepair.applyTo(d, StationRepair.changes(d, r, r.auto!!, updated, ::newId, tz))
        assertEquals(setOf("st", "tg"), after.finds.map { it.itemId }.toSet())
        assertEquals(at(12, 0), after.finds.single { it.itemId == "st" }.acquiredAt)
    }

    @Test fun aScreenshotWhereTheStationHasNoTagMakesATagOfYourOwn() {
        val items = listOf(item("st", ItemType.EKI_STAMP, name = "上野駅", lat = 35.7))
        val d = StationRepair.Data(items, listOf(find("f", "st", at(16, 36, 23))),
            listOf(photo("s", "f", PhotoKind.STAMP, at(16, 36, 30)), photo("e", "f", PhotoKind.EKITAG, at(16, 38, 50))))
        val r = StationRepair.regroups(d, tz = tz).single()
        val after = StationRepair.applyTo(d, StationRepair.changes(d, r, r.auto!!, updated, ::newId, tz))
        val tag = after.items.single { it.type == ItemType.EKITAG }
        assertEquals(Origin.USER, tag.origin)
        assertEquals(35.7, tag.lat!!, 0.0)
        assertEquals(tag.id, after.finds.single { it.id != "f" }.itemId)
    }

    @Test fun aCatchUpLeftWholeStaysACatchUp() {
        // Asakusabashi: one of a batch of catch-ups, its stamp photo added a minute later; answered with its own stamp
        val d = ownersDay()
        val f = find("batch", "jr", at(8, 41, 24, 447, day = 1), Via.BULK).copy(createdAt = at(8, 41, 24, day = 1))
        val withBatch = d.copy(finds = d.finds + f, photos = d.photos + photo("bp", "batch", PhotoKind.STAMP, at(8, 42, 29, day = 1)))
        val r = StationRepair.regroups(withBatch, tz = tz).single { it.findId == "batch" }
        assertTrue(r.ask)
        val after = StationRepair.applyTo(withBatch, StationRepair.changes(withBatch, r, mapOf("bp" to "jr"), updated, ::newId, tz))
        assertEquals(Via.BULK, after.finds.single { it.id == "batch" }.via)
    }

    @Test fun aScreenshotGoesOnTheTagOfYourOwnAlreadyThere() {
        // Ueno: a tag of your own named 上野駅 with no position (from a photo file), and a design tag
        val items = listOf(
            item("st", ItemType.EKI_STAMP, name = "上野駅", lat = 35.7),
            item("mine", ItemType.EKITAG, name = "上野駅", origin = Origin.USER, lat = null),
            item("design", ItemType.EKITAG, name = "上野駅", origin = Origin.USER, lat = null).copy(subTypeId = "sub:ekitag:limited"),
        )
        val d = StationRepair.Data(items, listOf(find("f", "st", at(16, 36, 23))),
            listOf(photo("s", "f", PhotoKind.STAMP, at(16, 36, 30)), photo("e", "f", PhotoKind.EKITAG, at(16, 38, 50))))
        val r = StationRepair.regroups(d, tz = tz).single()
        val after = StationRepair.applyTo(d, StationRepair.changes(d, r, r.auto!!, updated, ::newId, tz))
        assertEquals(3, after.items.size)
        assertEquals("mine", after.finds.single { it.id != "f" }.itemId)
    }

    @Test fun aStationOfOneLineSplitsOnlyVisitsOfTheSameDay() {
        val items = listOf(item("st", ItemType.EKI_STAMP, name = "吉田駅", lat = 37.6))
        // A stamp photographed again weeks later (a photo file) is the same stamp: no split
        val later = StationRepair.Data(items, listOf(find("f", "st", at(11, 45, 28, day = 6))),
            listOf(photo("s1", "f", PhotoKind.STAMP, at(11, 45, 33, day = 6)), photo("s2", "f", PhotoKind.STAMP, at(8, 43, 16, day = 28))))
        assertTrue(StationRepair.regroups(later, tz = tz).isEmpty())
        // Two visits hours apart on the find's day: two finds, no question
        val twice = StationRepair.Data(items, listOf(find("f", "st", at(9, 0))),
            listOf(photo("s1", "f", PhotoKind.STAMP, at(9, 0, 5)), photo("s2", "f", PhotoKind.STAMP, at(14, 0))))
        val r = StationRepair.regroups(twice, tz = tz).single()
        assertFalse(r.ask)
        val after = StationRepair.applyTo(twice, StationRepair.changes(twice, r, r.auto!!, updated, ::newId, tz))
        assertEquals(listOf(at(9, 0), at(14, 0)), after.finds.mapNotNull { it.acquiredAt }.sorted())
    }
}
