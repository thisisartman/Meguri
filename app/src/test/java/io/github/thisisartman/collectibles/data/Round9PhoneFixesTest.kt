package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Add photos, from the round 9 test on the Poco (2026-12-23): the Matsudai roadside stamp, Kurosu Ten's stamp and
 * Tokamachi Station's stamp, added with the A001 card, all got the same three offers (Matsudai Station, Michi-no-Eki
 * Matsudai Furusato Kaikan, Tokamachi-shi A001), each said No name found and started on Other.
 */
class Round9PhoneFixesTest {
    private val known = listOf(
        PhotoSuggest.Known("matsudai", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station"),
        PhotoSuggest.Known("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
        PhotoSuggest.Known("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi"),
        PhotoSuggest.Known("a001", ItemType.MANHOLE_CARD, "十日町市", "Tokamachi-shi A001", code = "15-210-A001"),
    )

    // Matsudai: the station, the roadside station around it and the card handed out there, one spot; Kurosu Ten and
    // Tokamachi Station a long way off
    private val spots = listOf(
        AddPhotos.Spot("matsudai", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station", 37.132214, 138.613731),
        AddPhotos.Spot("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan", 37.132400, 138.613900),
        AddPhotos.Spot("a001", ItemType.MANHOLE_CARD, "十日町市", "Tokamachi-shi A001", 37.132300, 138.613800),
        AddPhotos.Spot("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi", 37.1290, 138.7610),
        AddPhotos.Spot("toka", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station", 37.134697, 138.755940),
    )

    private val at = 1_798_000_000_000L

    private fun card(takenAt: Long = at) = AddPhotos.build(
        SharedPhoto("card", takenAt = takenAt), "15-210-A001", false,
        PhotoSuggest.Suggestion(PhotoSuggest.Rule.CARD, ItemType.MANHOLE_CARD, PhotoSuggest.Target.Existing("a001"), PhotoBundle.CARD), known,
    )

    private fun stamp(uri: String, text: String, takenAt: Long? = at, lat: Double? = null, lng: Double? = null, shape: Boolean = true) =
        AddPhotos.withLook(AddPhotos.build(SharedPhoto(uri, lat, lng, takenAt), text, false, null, known), cover = false, preview = null, stamp = shape)

    @Test fun `a read of 道の駅 alone is no name, so the reader keeps reading`() {
        assertFalse(ReadName.namesSomething("道の駅"))
        assertFalse(ReadName.namesSomething("適の駅\nROUTE 117"))
        assertFalse(ReadName.namesSomething(""))
        assertTrue(ReadName.namesSomething("道の駅まつだい"))
        // A misread 道の駅 with the name after it is a name
        assertTrue(ReadName.namesSomething("適の駅まつだい"))
        assertTrue(ReadName.namesSomething("十日町駅"))
    }

    @Test fun `each stamp photo is offered what its own text says`() {
        val matsudai = stamp("m", "道の駅まつだい ふるさと会館\n国道253号 越後松代棚田の里")
        assertEquals(listOf("furusato"), matsudai.cands.map { it.itemId })
        // Kurosu Ten's name as printed round its stamp: クロステン for クロス10
        val kurosu = stamp("k", "クロステン十日町")
        assertEquals(listOf("kurosu"), kurosu.cands.map { it.itemId })
        assertEquals(listOf("kurosu"), stamp("k2", "道の駅\nクロステン十日町").cands.map { it.itemId })
        // Only part of the name read is no clear read (owner, 2026-12-23)
        assertTrue(stamp("k3", "適の駅\n十日町\nROUTE 117").cands.isEmpty())
        val toka = stamp("t", "JR東日本\n十日町駅")
        assertEquals(listOf("toka"), toka.cands.map { it.itemId })
        // All start on Stamp, none ticked
        for (p in listOf(matsudai, kurosu, toka)) {
            assertEquals(PhotoKind.STAMP, p.kind)
            assertNull(p.pick)
        }
        // A roadside stamp's text starts on Stamp even when nothing on the phone matches
        assertEquals(PhotoKind.STAMP, AddPhotos.build(SharedPhoto("r"), "道の駅\n国道117号", false, null, known).kind)
    }

    @Test fun `the batch replayed gives no card for a stamp and no shared list`() {
        // The card ticked by its code, the three stamps with the same time and no position
        val batch = listOf(
            card(),
            stamp("m", "道の駅まつだい ふるさと会館\n国道253号"),
            stamp("k", "クロステン十日町"),
            stamp("t", "JR東日本\n十日町駅"),
        )
        assertEquals("a001", batch[0].chosen?.itemId)
        val out = AddPhotos.placeByPosition(batch, spots)
        assertEquals(listOf("furusato"), out[1].cands.map { it.itemId })
        assertEquals(listOf("kurosu"), out[2].cands.map { it.itemId })
        assertEquals(listOf("toka"), out[3].cands.map { it.itemId })
        assertTrue(out.drop(1).none { p -> p.cands.any { it.itemId == "a001" } })
        assertEquals(3, out.drop(1).map { p -> p.cands.map { it.itemId } }.distinct().size)
    }

    @Test fun `a stamp with nothing read does not borrow a card's place or a shared time`() {
        // Five minutes after the card: a card is handed out and photographed anywhere, so its place says nothing
        val later = AddPhotos.placeByPosition(listOf(card(), stamp("s", "", takenAt = at + 5 * 60_000L)), spots)
        assertTrue(later[1].cands.isEmpty())
        assertNull(later[1].near)
        // An Ekitag screenshot of Matsudai taken at the very same second as two stamp photos: times copied together
        val tagKnown = known + PhotoSuggest.Known("matsudai-tag", ItemType.EKITAG, "まつだい駅", "Matsudai Station")
        val tag = AddPhotos.build(SharedPhoto("tag", takenAt = at), "まつだい駅\n2026.12.22", true,
            PhotoSuggest.Suggestion(PhotoSuggest.Rule.EKITAG, ItemType.EKITAG, PhotoSuggest.Target.Existing("matsudai-tag"), PhotoKind.EKITAG), tagKnown)
        val withTag = spots + AddPhotos.Spot("matsudai-tag", ItemType.EKITAG, "まつだい駅", "Matsudai Station", 37.132214, 138.613731)
        val same = AddPhotos.placeByPosition(listOf(tag, stamp("a", ""), stamp("b", "")), withTag)
        assertTrue(same.drop(1).all { it.cands.isEmpty() })
        // Four minutes apart, the screenshot's place is offered, stamps only, no card
        val apart = AddPhotos.placeByPosition(listOf(tag, stamp("c", "", takenAt = at + 4 * 60_000L)), withTag)
        assertEquals(listOf("matsudai", "furusato"), apart[1].cands.map { it.itemId })
        assertEquals(4, apart[1].near?.minutes)
    }

    @Test fun `offers by position are ranked by kind and distance, never by part of a name read`() {
        // Taken at Matsudai, the photo itself placed there
        val lat = 37.132250; val lng = 138.613760
        // Nothing read: stamps, the railway station first as before, and no card for a stamp
        val plain = AddPhotos.placeByPosition(listOf(stamp("p", "", lat = lat, lng = lng)), spots).single()
        assertEquals(listOf("matsudai", "furusato"), plain.cands.map { it.itemId })
        // A roadside stamp's text (国道 read, no name): the roadside station first
        val road = AddPhotos.placeByPosition(listOf(stamp("r", "国道253号", lat = lat, lng = lng)), spots).single()
        assertEquals(listOf("furusato", "matsudai"), road.cands.map { it.itemId })
        assertEquals("furusato", road.near?.itemId)
        // Part of a name read (ふるさ) changes nothing: as with nothing read (owner, 2026-12-23)
        val partRead = stamp("f", "ふるさ", lat = lat, lng = lng)
        assertTrue(partRead.cands.isEmpty())
        val part = AddPhotos.placeByPosition(listOf(partRead), spots).single()
        assertEquals(listOf("matsudai", "furusato"), part.cands.map { it.itemId })
        // A photo that is not a stamp and lies by the card's cover: the card is offered for its cover
        val cover = AddPhotos.withLook(AddPhotos.build(SharedPhoto("c", lat, lng, at), "", false, null, known), cover = true, preview = null)
        assertTrue(AddPhotos.placeByPosition(listOf(cover), spots).single().cands.any { it.itemId == "a001" })
    }

    @Test fun `a stamp found by its shape starts on Stamp, a cover or card stays as found`() {
        val blank = AddPhotos.build(SharedPhoto("s"), "", false, null, known)
        assertEquals(PhotoKind.OTHER, blank.kind)
        assertEquals(PhotoKind.STAMP, AddPhotos.withLook(blank, cover = false, preview = null, stamp = true).kind)
        assertEquals(PhotoKind.MANHOLE, AddPhotos.withLook(blank, cover = true, preview = null, stamp = true).kind)
        assertEquals(PhotoBundle.CARD, AddPhotos.withLook(blank, cover = false, preview = "file:///c.jpg", stamp = true).kind)
        assertEquals(PhotoKind.OTHER, AddPhotos.withLook(blank, cover = false, preview = null, stamp = false).kind)
    }

    @Test fun `クロス10 and クロステン read alike`() {
        assertEquals(listOf("kurosu"), ReadName.clear("クロステン十日町", known, setOf(ItemType.ROADSIDE_STATION)).map { it.id })
        assertEquals(listOf("kurosu"), ReadName.clear("クロス１０十日町", known, setOf(ItemType.ROADSIDE_STATION)).map { it.id })
        // Part of the name is nothing: クロス10 alone, or 十日町 alone (also a town and a station)
        assertTrue(ReadName.clear("クロス10", known, setOf(ItemType.ROADSIDE_STATION)).isEmpty())
        assertTrue(ReadName.clear("十日町", known, setOf(ItemType.ROADSIDE_STATION)).isEmpty())
    }
}
