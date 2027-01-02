package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A blurry card's position read with its minutes mark lost (Poco recheck of 0.8.5, 2027-01-02: a blurry card was still
 * filed as a manhole cover). Texts and positions written for the tests.
 */
class CardPositionCueTest {
    private fun card(text: String) = CardCode.looksLikeCard(text)

    // A longitude in Japan with E after it, the minutes mark lost or any mark for the degree
    @Test fun aLongitudeWithItsMinutesMarkLostSaysCard() {
        assertTrue(card("136°2215.4\"E"))
        assertTrue(card("136°2215.4E"))
        assertTrue(card("136*2215.4\"E"))
        assertTrue(card("136.2215.4″E"))
        assertTrue(card("136 2215 E"))
        assertTrue(card("どこかのまち、-\n77886622\n141°0748.1\"E"))
    }

    // Every mark dropped: a longitude or latitude still counts with its E or N
    @Test fun aPositionWithNoMarksSaysCardByItsEOrN() {
        assertTrue(card("1362215.4E"))
        assertTrue(card("3814275N"))
        assertTrue(card("38°1427.5\"N"))
    }

    // Both halves read with no marks and no E or N: a card's position by the pair
    @Test fun bothHalvesWithNoMarksSayCard() {
        assertTrue(card("3814275\n1362215"))
        assertTrue(card("381427.5 1362215.4"))
    }

    @Test fun aBlurryCardWithItsPositionHalfReadStartsOnCard() {
        val text = "どこかのまち、-\n77886622\n141°0748.1\"E"
        val p = AddPhotos.withLook(AddPhotos.build(SharedPhoto("content://p"), text, false, null, emptyList(), cover = true), true, null)
        assertEquals(PhotoBundle.CARD, p.kind)
        assertFalse(PhotoSuggest.isCover(circle = true, cut = false, text = text))
    }

    // Half a position with neither E, N nor the other half is not enough
    @Test fun halfAPositionAloneIsNot() {
        assertFalse(card("3814275"))
        assertFalse(card("136°2215.4"))
        assertFalse(card("1362215"))
        // Outside Japan, or minutes and seconds past 59
        assertFalse(card("99°2215.4\"E"))
        assertFalse(card("160°2215.4\"E"))
        assertFalse(card("136°7215.4\"E"))
        assertFalse(card("50°1427.5\"N"))
    }

    // What a cover's ironwork and lid say: numbers, dates, phone numbers, standards
    @Test fun coverTextIsNot() {
        listOf(
            "2024.5.1", "20240501", "令和6年5月1日", "2019.12.31 設置",
            "TEL 0258-12-3456", "03-3555-1234", "0120-123-456",
            "250kN", "EN124 D400", "φ600 T-25", "JIS A 5506", "T-14 1350 NE",
            "おすい\n2019", "汚水 1995年 12月", "雨水 No.1402251",
            "1402 2513", "140 2251 3", "SEWER 1998 1402",
        ).forEach { assertFalse(it, card(it)) }
    }
}
