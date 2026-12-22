package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The owner's Add photos cases (round 5 dev copy, 2026-12-22): the phone's Niigata pack was out of date, so Tokamachi
 * was missing; an Ekitag read as 十日町駅 was offered as Muikamachi Station, ミい駅 (まつだい駅 misread) was ticked as a new
 * spot, and six photos without a name were left with nothing.
 */
class AddPhotosOwnerCasesTest {
    // Niigata as the owner's phone had it: Muikamachi and Matsudai, no Tokamachi
    private val known = listOf(
        PhotoSuggest.Known("muika-tag", ItemType.EKITAG, "六日町駅", "Muikamachi Station", prefecture = "新潟県"),
        PhotoSuggest.Known("muika-stamp", ItemType.EKI_STAMP, "六日町駅", "Muikamachi Station", prefecture = "新潟県"),
        PhotoSuggest.Known("matsudai-stamp", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station", prefecture = "新潟県"),
        PhotoSuggest.Known("echigo", ItemType.EKI_STAMP, "越後湯沢駅", "Echigo-Yuzawa Station", prefecture = "新潟県"),
    )

    /** Read as the app does: the suggester over the whole batch, then the review. */
    private fun review(vararg shots: Triple<SharedPhoto, String, Boolean>, k: List<PhotoSuggest.Known> = known): List<AddPhotos.P> {
        val found = PhotoSuggest.suggestAll(shots.map { PhotoSuggest.Read(it.second, it.third) }, k)
        return shots.mapIndexed { i, s -> AddPhotos.build(s.first, s.second, s.third, found[i], k) }
    }

    private fun one(text: String, screenshot: Boolean = true, k: List<PhotoSuggest.Known> = known) =
        review(Triple(SharedPhoto("u"), text, screenshot), k = k).single()

    @Test fun `an Ekitag read as Tokamachi is never Muikamachi`() {
        val p = one("JR東日本\n十日町駅\n2026.12.20")
        assertEquals("十日町駅", p.read)
        assertNotEquals(AddPhotos.Section.READY, p.section)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(AddPhotos.Problem.NOT_ON_PHONE, p.problem)
        assertTrue(p.cands.none { it.itemId == "muika-tag" || it.itemId == "muika-stamp" })
        // Its own name is there to make a spot of, but only on a tap
        assertNull(p.pick)
        assertTrue(p.cands.any { it.itemId == null && it.nameJa == "十日町駅" })
    }

    @Test fun `once Tokamachi is on the phone, the same read goes to it`() {
        val k = known + PhotoSuggest.Known("toka-tag", ItemType.EKITAG, "十日町駅", "Tokamachi Station", prefecture = "新潟県")
        val p = one("JR東日本\n十日町駅\n2026.12.20", k = k)
        assertEquals(AddPhotos.Section.READY, p.section)
        assertEquals("toka-tag", p.chosen?.itemId)
    }

    @Test fun `a stamp photo read as Tokamachi is not put under Ready as Muikamachi`() {
        val p = one("十日町駅\n飯山線", screenshot = false)
        assertNotEquals(AddPhotos.Section.READY, p.section)
    }

    @Test fun `a weak read is checked, unticked, with the read shown`() {
        // ミい駅 was まつだい駅 misread: three letters off, so not offered as Matsudai, and never ticked as a new spot
        val p = one("ミい駅\n2026.12.20")
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertNull(p.pick)
        assertEquals(AddPhotos.Problem.WEAK, p.problem)
        assertEquals("ミい駅", p.read)
        assertTrue(p.cands.any { it.itemId == null && it.nameJa == "ミい駅" })
    }

    @Test fun `a one letter kana misread finds the station, offered not ticked`() {
        val p = one("まつたい駅\n2026.12.20")
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals("matsudai-stamp", p.cands.first().itemId)
        assertEquals(AddPhotos.Why.CLOSE, p.cands.first().why)
        val q = one("まりだい駅\n2026.12.20")
        assertEquals("matsudai-stamp", q.cands.first().itemId)
        assertNull(q.pick)
    }

    @Test fun `read names against known names`() {
        val r = ReadName.match("十日町駅", known)
        assertTrue(r.exact.isEmpty()); assertTrue(r.near.isEmpty())
        assertEquals(listOf("matsudai-stamp"), ReadName.match("まつたい駅", known).near.map { it.id })
        assertEquals(listOf("matsudai-stamp"), ReadName.match("マツダイ駅", known).near.map { it.id })
        assertEquals(listOf("muika-tag", "muika-stamp"), ReadName.match("六日町駅", known).exact.map { it.id })
        // A kanji that differs is another place, also a long name two letters off
        assertTrue(ReadName.match("越前湯沢駅", known).near.isEmpty())
        assertTrue(ReadName.weak("ミい駅"))
        assertTrue(ReadName.weak("宮駅"))
        assertTrue(ReadName.weak("A1駅"))
        assertFalse(ReadName.weak("十日町駅"))
        assertFalse(ReadName.weak("京王よみうりランド駅"))
        assertFalse(ReadName.weak("霞ケ関駅"))
    }

    @Test fun `the region of a name not on the phone`() {
        val stations = mapOf(StationMatch.foldJa("十日町") to "新潟県")
        assertEquals("新潟県", AddPhotos.regionFor("十日町駅", stations, emptyList()))
        assertEquals("新潟県", AddPhotos.regionFor("十日町駅", emptyMap(), listOf("十日町市" to "新潟県")))
        // Two prefectures with a town of that name: not guessed
        assertNull(AddPhotos.regionFor("府中駅", emptyMap(), listOf("府中市" to "東京都", "府中市" to "広島県")))
        assertNull(AddPhotos.regionFor("宮駅", stations, emptyList()))
    }

    // Positions: Tokamachi Station 37.134697, 138.755940; Muikamachi 37.067214, 138.875727
    private val spots = listOf(
        AddPhotos.Spot("toka-stamp", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
        AddPhotos.Spot("toka-hokuetsu", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
        AddPhotos.Spot("muika-stamp", ItemType.EKI_STAMP, "六日町駅", "Muikamachi Station", 37.067214, 138.875727),
        // A card handed out in town, its cover beside the station
        AddPhotos.Spot("toka-card", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", 37.1300, 138.7600, coverLat = 37.1349, coverLng = 138.7559),
        AddPhotos.Spot("kiyotsu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-eki Cross10 Tokamachi", 37.1290, 138.7610),
    )

    private fun unnamed(uri: String, lat: Double?, lng: Double?, at: Long?) =
        AddPhotos.build(SharedPhoto(uri, lat, lng, at), "", false, null, known)

    @Test fun `a photo without a name is offered the place it was taken by`() {
        // 30 m north of Tokamachi Station
        val p = AddPhotos.placeByPosition(listOf(unnamed("a", 37.134967, 138.755940, 1_000L)), spots).single()
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertNull(p.pick)
        assertEquals("toka-stamp", p.near?.itemId)
        assertEquals(30, p.near?.metres?.let { (it + 5) / 10 * 10 })
        // The station's stamps and the card whose cover is there, stamps first
        assertEquals(listOf("toka-stamp", "toka-hokuetsu", "toka-card"), p.cands.map { it.itemId })
        assertTrue(p.cands.all { it.why == AddPhotos.Why.NEAR })
        // Taken 8 m from the card's cover, nearer than anything else: a cover photo
        assertEquals(PhotoKind.MANHOLE, p.kind)
    }

    @Test fun `nothing is offered when no place is clearly nearest or near at all`() {
        // Between two stations 200 m apart, 89 m from one and 111 m from the other: neither is clear
        val two = listOf(
            AddPhotos.Spot("a", ItemType.EKI_STAMP, "甲駅", null, 37.0, 138.0),
            AddPhotos.Spot("b", ItemType.ROADSIDE_STATION, "道の駅 乙", null, 37.0018, 138.0),
        )
        val mid = AddPhotos.placeByPosition(listOf(unnamed("m", 37.0008, 138.0, 1L)), two).single()
        assertNull(mid.near)
        assertTrue(mid.cands.isEmpty())
        // Out in the fields, a kilometre from anything
        val far = AddPhotos.placeByPosition(listOf(unnamed("f", 37.10, 138.70, 1L)), spots).single()
        assertNull(far.near)
    }

    @Test fun `a photo without a position takes the place of the batch photo taken minutes before`() {
        val k = known + PhotoSuggest.Known("toka-tag", ItemType.EKITAG, "十日町駅", "Tokamachi Station", prefecture = "新潟県")
        val tag = AddPhotos.build(SharedPhoto("t", takenAt = 0L), "十日町駅\n2026.12.20", true,
            PhotoSuggest.Suggestion(PhotoSuggest.Rule.EKITAG, ItemType.EKITAG, PhotoSuggest.Target.Existing("toka-tag"), PhotoKind.EKITAG), k)
            .copy(photo = SharedPhoto("t", takenAt = 10 * 60_000L))
        val withTag = spots + AddPhotos.Spot("toka-tag", ItemType.EKITAG, "十日町駅", "Tokamachi Station", 37.134697, 138.755940)
        val stamp = unnamed("s", null, null, 14 * 60_000L)
        val late = unnamed("l", null, null, 60 * 60_000L)
        val out = AddPhotos.placeByPosition(listOf(tag, stamp, late), withTag)
        assertEquals(AddPhotos.Section.READY, out[0].section)
        assertEquals("toka-stamp", out[1].near?.itemId)
        assertEquals(4, out[1].near?.minutes)
        assertEquals("十日町駅", out[1].near?.other)
        assertNull(out[1].pick)
        // Fifty minutes later is not the same visit
        assertNull(out[2].near)
    }
}
