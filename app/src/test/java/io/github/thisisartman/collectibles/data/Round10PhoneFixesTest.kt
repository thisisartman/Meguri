package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Add photos, from the round 10 test on the Poco (2026-12-23): Tokamachi Station's stamp, with 十日町 printed on it,
 * said No name found and offered nothing; Matsudai's roadside stamp said "Name matches" under "No name found"; the A001
 * card sat under Sure matches while its sheet said "Close match, check it".
 */
class Round10PhoneFixesTest {
    private val known = listOf(
        PhotoSuggest.Known("matsudai", ItemType.EKI_STAMP, "まつだい駅", "Matsudai Station"),
        // Two operators' stamps of one name, as the catalogue has them
        PhotoSuggest.Known("toka-jr", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("toka-hk", ItemType.EKI_STAMP, "十日町駅", "Tokamachi Station"),
        PhotoSuggest.Known("iiyama", ItemType.EKI_STAMP, "飯山駅", "Iiyama Station"),
        PhotoSuggest.Known("niigata", ItemType.EKI_STAMP, "新潟駅", "Niigata Station"),
        PhotoSuggest.Known("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館", "Michi-no-Eki Matsudai Furusato Kaikan"),
        PhotoSuggest.Known("kurosu", ItemType.ROADSIDE_STATION, "道の駅 クロス10十日町", "Michi-no-Eki Kurosu Ten Tokamachi"),
        PhotoSuggest.Known("a001", ItemType.MANHOLE_CARD, "十日町市", "Tokamachi-shi A001", code = "15-210-A001"),
    )

    private fun stamp(text: String, shape: Boolean = true): AddPhotos.P {
        val s = PhotoSuggest.suggestAll(listOf(PhotoSuggest.Read(text, false, stamp = shape)), known).single()
        return AddPhotos.build(SharedPhoto("p"), text, false, s, known, stamp = shape)
    }

    @Test fun `Tokamachi Station's stamp with 十日町 and no 駅 offers Tokamachi Station`() {
        val p = stamp("十日町")
        assertEquals(listOf("Tokamachi Station"), p.cands.map { it.nameRomaji })
        assertTrue(p.cands.single().itemId!!.startsWith("toka"))
        assertEquals(AddPhotos.Why.NAME, p.cands.single().why)
        assertEquals("十日町", p.stampRead)
        // Offered, not ticked: without 駅 it could still be the town
        assertNull(p.pick)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(PhotoKind.STAMP, p.kind)
    }

    @Test fun `a line or a prefecture beside it is no station`() {
        val p = stamp("JR東日本\n飯山線\n十日町\n新潟県")
        assertEquals(listOf("Tokamachi Station"), p.cands.map { it.nameRomaji })
        // 飯山 and 新潟 only as parts of 飯山線 and 新潟県
        assertTrue(stamp("飯山線 新潟県").cands.isEmpty())
    }

    @Test fun `a photo without a stamp's shape is not given a station from a bare name`() {
        assertTrue(stamp("十日町", shape = false).cands.isEmpty())
    }

    @Test fun `roadside stamps keep their roadside station and never get the station`() {
        // Round 9: クロステン十日町 without 道の駅 is Kurosu Ten
        val k = stamp("クロステン十日町")
        assertEquals("kurosu", k.cands.first().itemId)
        assertTrue(k.cands.none { it.itemId?.startsWith("toka") == true })
        // Round 7: the town name round a roadside stamp is not the station
        val r = stamp("道の駅\n十日町\nROUTE 117")
        assertTrue(r.cands.none { it.itemId?.startsWith("toka") == true })
        assertEquals("kurosu", r.cands.first().itemId)
    }

    @Test fun `a roadside station sharing part of the text is a close match, and the part read is shown`() {
        // Only part of Kurosu Ten's name read on a roadside stamp
        val p = stamp("道の駅\n十日町")
        val c = p.cands.single { it.itemId == "kurosu" }
        assertEquals(AddPhotos.Why.CLOSE, c.why)
        assertTrue(p.stampRead.orEmpty().contains("十日町"))
    }

    @Test fun `Matsudai's whole name inside the text is shown as read beside Name matches`() {
        val p = stamp("国道253号\nまつだいふるさと会館")
        val c = p.cands.first()
        assertEquals("furusato", c.itemId)
        if (c.why == AddPhotos.Why.NAME) assertNotNull(p.read ?: p.stampRead)
        assertEquals("まつだいふるさと会館", p.read ?: p.stampRead)
    }

    @Test fun `a card found by its number is ticked with the number as its reason`() {
        val s = PhotoSuggest.Suggestion(PhotoSuggest.Rule.CARD, ItemType.MANHOLE_CARD, PhotoSuggest.Target.Existing("a001"), PhotoBundle.CARD)
        val p = AddPhotos.build(SharedPhoto("card"), "15-210-A001", false, s, known)
        assertEquals(AddPhotos.Section.READY, p.section)
        assertEquals(AddPhotos.Why.CODE, p.chosen!!.why)
        assertEquals("15-210-A001", p.stampRead)
    }

    @Test fun `a ticked photo never says close match, and a name match always shows what was read`() {
        val card = PhotoSuggest.Suggestion(PhotoSuggest.Rule.CARD, ItemType.MANHOLE_CARD, PhotoSuggest.Target.Existing("a001"), PhotoBundle.CARD)
        val all = listOf(
            AddPhotos.build(SharedPhoto("card"), "15-210-A001", false, card, known),
            stamp("十日町"), stamp("十日町駅"), stamp("まつだい駅"), stamp("道の駅 まつだいふるさと会館"), stamp("道の駅\n十日町"),
            stamp("クロステン十日町"), stamp("国道253号\nまつだいふるさと会館"), stamp("JR東日本\n飯山線\n十日町\n新潟県"),
        )
        all.forEach { p ->
            if (p.section == AddPhotos.Section.READY) assertFalse(p.text, p.chosen!!.why == AddPhotos.Why.CLOSE)
            if (p.cands.any { it.why == AddPhotos.Why.NAME }) assertNotNull(p.text, p.read ?: p.stampRead)
        }
    }

    @Test fun `the reader stops turning only at a name it can place`() {
        // A misread station name is not enough: the turns go on
        assertFalse(AddPhotos.namesKnown("越役田駅", known))
        // 道の駅 with part of a name read: go on
        assertFalse(AddPhotos.namesKnown("道の駅クロスす新潟県", known))
        // Names on the phone, and a card number, stop it
        assertTrue(AddPhotos.namesKnown("十日町駅", known))
        assertTrue(AddPhotos.namesKnown("道の駅まつだいふるさと会館", known))
        assertTrue(AddPhotos.namesKnown("15-210-A001", known))
        // A bare town name alone does not stop it: the roadside stamp's 道の駅 may still be read
        assertFalse(AddPhotos.namesKnown("十日町", known))
    }
}
