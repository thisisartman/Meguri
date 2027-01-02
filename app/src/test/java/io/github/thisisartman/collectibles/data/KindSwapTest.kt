package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.photo.PhotoSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Owner, 2026-12-31: adding things sometimes swapped the station stamp and the Ekitag (an Ekitag recorded as the
 * station's stamp, or the reverse), and a manhole cover photo and the manhole card. Each path that decided the wrong
 * thing, one test each.
 */
class KindSwapTest {
    private val stamp = PhotoSuggest.Known("toka-stamp", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", operator = "JR")
    private val tagJr = PhotoSuggest.Known("toka-tag-jr", ItemType.EKITAG, "十日町駅", "Tokamachi Station", operator = "JR")
    private val tagHokuetsu = PhotoSuggest.Known("toka-tag-hk", ItemType.EKITAG, "十日町駅", "Tokamachi Station", operator = "HOKUETSU")

    // A screenshot that is not the Ekitag app's "stamp acquired" screen (an older app screen, or a tag's history)
    private val shot = "09:44\n十日町駅\nTokamachi Sta.\n2026.12.22"

    // ---- Station stamp and Ekitag ----

    @Test fun `a screenshot of a station with an Ekitag per company never falls to the station's stamp`() {
        val known = listOf(stamp, tagJr, tagHokuetsu)
        val s = PhotoSuggest.suggest(shot, true, known)
        assertNotEquals(ItemType.EKI_STAMP, s?.type)
        val p = AddPhotos.build(SharedPhoto("s"), shot, true, s, known)
        assertNotEquals("toka-stamp", p.chosen?.itemId)
        assertTrue(p.cands.none { it.itemId == "toka-stamp" && p.pick != null })
    }

    @Test fun `a screenshot's station name ticks the Ekitag, never the stamp listed first`() {
        val p = AddPhotos.build(SharedPhoto("s"), shot, true, null, listOf(stamp, tagJr))
        assertEquals("toka-tag-jr", p.chosen?.itemId)
        assertEquals(PhotoKind.EKITAG, p.kind)
    }

    @Test fun `two companies' Ekitags of one name are asked, the first is never ticked`() {
        val p = AddPhotos.build(SharedPhoto("s"), shot, true, null, listOf(tagJr, tagHokuetsu))
        assertNull(p.pick)
        assertEquals(setOf("toka-tag-jr", "toka-tag-hk"), p.cands.mapNotNull { it.itemId }.toSet())
    }

    private fun item(id: String, type: ItemType, key: String? = null, line: String? = null) = Item(
        id = id, type = type, catalogKey = key, nameJa = "十日町駅", lat = 37.134697, lng = 138.755940,
        origin = Origin.SEED, createdAt = 0, updatedAt = 0, lineName = line,
    )

    private val stampItem = item("toka-stamp", ItemType.EKI_STAMP, "EKI_STAMP:十日町駅:JR")
    private val hkStampItem = item("toka-stamp-hk", ItemType.EKI_STAMP, "EKI_STAMP:十日町駅:HOKUETSU")
    private val tagJrItem = item("toka-tag-jr", ItemType.EKITAG, "EKITAG:十日町駅:JR")
    private val tagHkItem = item("toka-tag-hk", ItemType.EKITAG, "EKITAG:十日町駅:HOKUETSU")

    @Test fun `an Ekitag photo picked for a station's stamp goes on the station's Ekitag`() {
        assertEquals(KindRoute.To.Item("toka-tag-jr"), KindRoute.route(stampItem, PhotoKind.EKITAG, listOf(stampItem, tagJrItem)))
        // One per company: the stamp's own company's Ekitag
        assertEquals(KindRoute.To.Item("toka-tag-hk"), KindRoute.route(hkStampItem, PhotoKind.EKITAG, listOf(stampItem, hkStampItem, tagJrItem, tagHkItem)))
    }

    // The base's "No Ekitag in the catalogue yet" offer (owner, 2026-12-31) filed the screen on the station's stamp
    @Test fun `an Ekitag photo at a station with no Ekitag becomes an Ekitag of your own there, never the stamp`() {
        assertEquals(KindRoute.To.NewTag("toka-stamp"), KindRoute.route(stampItem, PhotoKind.EKITAG, listOf(stampItem)))
    }

    @Test fun `a stamp photo picked for an Ekitag goes on the station's stamp`() {
        assertEquals(KindRoute.To.Item("toka-stamp"), KindRoute.route(tagJrItem, PhotoKind.STAMP, listOf(stampItem, tagJrItem)))
        assertEquals(KindRoute.To.Item("toka-stamp-hk"), KindRoute.route(tagHkItem, PhotoKind.STAMP, listOf(stampItem, hkStampItem, tagJrItem, tagHkItem)))
        // Every other photo stays where it was picked
        assertEquals(KindRoute.To.Item("toka-stamp"), KindRoute.route(stampItem, PhotoKind.STAMP, listOf(stampItem, tagJrItem)))
        assertEquals(KindRoute.To.Item("toka-tag-jr"), KindRoute.route(tagJrItem, PhotoKind.PLACE, listOf(stampItem, tagJrItem)))
    }

    @Test fun `a stamp on paper shared to an Ekitag is not filed as the Ekitag's stamp`() {
        val d = PhotoSort.decide(ItemType.EKITAG, null, PhotoSort.Facts(stamp = true))
        assertNotEquals(PhotoKind.STAMP, d.kind)
    }

    @Test fun `the review counts an Ekitag picked for a station's stamp as a new Ekitag`() {
        val p = AddPhotos.build(SharedPhoto("s", takenAt = 1_000L), shot, true, null, listOf(stamp))
            .copy(cands = listOf(AddPhotos.Cand("toka-stamp", "十日町駅", null, AddPhotos.Why.PICKED)), pick = 0, problem = null)
        val collected = Acquisition("f", "toka-stamp", 500L, via = Via.MANUAL, createdAt = 500L)
        val row = AddPhotos.plan(listOf(p), mapOf("toka-stamp" to AddPhotos.Before(ItemType.EKI_STAMP, collected))).single()
        assertEquals(AddPhotos.Outcome.NEW, row.outcome)
        assertEquals(AddPhotos.Count.EKITAG, (row.line as AddPhotos.Line.Kind).count)
    }

    // As the catalogue keys them: the main company keeps the station's key, another company's is keyed by its code
    // and points to the main one (StationOperators)
    private val mainStamp = item("m-stamp", ItemType.EKI_STAMP, "EKI_STAMP:十日町駅")
    private val mainTag = item("m-tag", ItemType.EKITAG, "EKITAG:十日町駅", line = "飯山線")
    private val hkStamp = item("h-stamp", ItemType.EKI_STAMP, "EKI_STAMP:十日町駅:HOKUETSU").copy(parentItemId = "m-stamp")
    private val hkTag = item("h-tag", ItemType.EKITAG, "EKITAG:十日町駅:HOKUETSU").copy(parentItemId = "m-tag")

    @Test fun `with the catalogue's keys each stamp's Ekitag is its own company's`() {
        val here = listOf(mainStamp, mainTag, hkStamp, hkTag)
        assertEquals(KindRoute.To.Item("m-tag"), KindRoute.route(mainStamp, PhotoKind.EKITAG, here))
        assertEquals(KindRoute.To.Item("h-tag"), KindRoute.route(hkStamp, PhotoKind.EKITAG, here))
        assertEquals(KindRoute.To.Item("m-stamp"), KindRoute.route(mainTag, PhotoKind.STAMP, here))
        assertEquals(KindRoute.To.Item("h-stamp"), KindRoute.route(hkTag, PhotoKind.STAMP, here))
    }

    @Test fun `a station with Ekitags never gets another of your own for an Ekitag photo`() {
        // Two tags, neither the stamp's company nor main: one of them, not a new tag
        val other = item("o-tag", ItemType.EKITAG, "EKITAG:十日町駅:TOBU").copy(parentItemId = "x")
        val to = KindRoute.route(hkStamp, PhotoKind.EKITAG, listOf(hkStamp, other, hkTag.copy(id = "t2", catalogKey = "EKITAG:十日町駅:SEIBU")))
        assertTrue(to is KindRoute.To.Item)
    }

    // ---- Manhole cover and card ----

    @Test fun `a cover photographed for one card is no visit that ticks another card's cover`() {
        val spots = listOf(
            AddPhotos.Spot("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", 37.132612, 138.613829),
            AddPhotos.Spot("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", 37.141477, 138.755929),
        )
        // A001's cover photographed at 11:30, the card not collected: a cover find, quantity 0
        val coverFind = CoverFind.newFind("fa", "a001", 41_400_000L, timed = true, now = 41_400_000L)
        val coverPhoto = Photo("pa", "fa", "content://pa", PhotoKind.MANHOLE, 41_400_000L, createdAt = 41_400_000L)
        val times = AddPhotos.findTimes(listOf(coverFind), listOf(coverPhoto), listOf(42_000_000L))
        val p = AddPhotos.withLook(AddPhotos.build(SharedPhoto("c", takenAt = 42_000_000L), "", false, null, emptyList(), cover = true), cover = true, preview = null)
        val placed = AddPhotos.placeByPosition(listOf(p), spots, times).single()
        assertNull(placed.pick)
        assertEquals("a001", placed.cands.firstOrNull()?.itemId)
    }

    @Test fun `a cover photo picked for a station never becomes its stamp`() {
        assertNotEquals(PhotoKind.STAMP, AddPhotos.kindFor(ItemType.EKI_STAMP, PhotoKind.MANHOLE, chosen = false, screenshot = false))
    }

    @Test fun `a cover photo taken at a station is offered the card, never the station's stamp`() {
        val spots = listOf(
            AddPhotos.Spot("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
            AddPhotos.Spot("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", 37.134697, 138.755940),
        )
        val p = AddPhotos.build(SharedPhoto("c"), "", false, null, emptyList(), cover = true).let { AddPhotos.withLook(it, cover = true, preview = null) }
        assertEquals(listOf("c001"), AddPhotos.rankNear(p, spots, 37.134697 to 138.755940).map { it.id })
    }

    @Test fun `a cover photo of a card not collected is a find that does not collect it`() {
        assertTrue(CoverFind.starts(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, collected = false))
        assertFalse(CoverFind.starts(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, collected = true))
        assertFalse(CoverFind.starts(ItemType.MANHOLE_CARD, PhotoKind.STAMP, collected = false))
        val f = CoverFind.newFind("f", "c001", 1_000L, timed = true, now = 2_000L)
        assertFalse(CoverFind.counts(f))
        assertTrue(CoverFind.counts(FindChoice.newFind("g", "c001", 1_000L, timed = true, now = 2_000L)))
    }

    @Test fun `the card itself on a cover find collects it, another cover or a location photo does not`() {
        assertTrue(CoverFind.collects(ItemType.MANHOLE_CARD, PhotoKind.STAMP))
        assertTrue(CoverFind.collects(ItemType.MANHOLE_CARD, PhotoKind.PROOF))
        assertFalse(CoverFind.collects(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE))
        assertFalse(CoverFind.collects(ItemType.MANHOLE_CARD, PhotoKind.PLACE))
        assertFalse(CoverFind.collects(ItemType.MANHOLE_CARD, PhotoKind.OTHER))
    }

    @Test fun `a cover photo of a card not collected adds a photo in the review, it is not a new card`() {
        val p = AddPhotos.build(SharedPhoto("c", takenAt = 1_000L), "", false, null, emptyList(), cover = true)
            .let { AddPhotos.withLook(it, cover = true, preview = null) }
            .copy(cands = listOf(AddPhotos.Cand("c001", "十日町市 C001", null, AddPhotos.Why.PICKED)), pick = 0, problem = null)
        val row = AddPhotos.plan(listOf(p), mapOf("c001" to AddPhotos.Before(ItemType.MANHOLE_CARD, null))).single()
        assertEquals(AddPhotos.Outcome.ADDS, row.outcome)
        assertEquals(AddPhotos.Line.CoverOnly(1_000L), row.line)
    }
}
