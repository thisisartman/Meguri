package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Card photos in Add photos, from the Poco retest of 0.8.5 (2027-01-02): a blurry card filed as a manhole cover, and a
 * card picked by part of its code whose sheet said No name found. Texts written for the tests.
 */
class CardRetestFixesTest {
    private val nagaoka = listOf("A001", "B001").map { s ->
        PhotoSuggest.Known("nagaoka-$s", ItemType.MANHOLE_CARD, "長岡市 $s", "Nagaoka-shi $s", code = "15-202-$s", prefecture = "新潟県")
    }
    private val known = nagaoka + PhotoSuggest.Known("chiyoda-f001", ItemType.MANHOLE_CARD, "千代田区 F001", "Chiyoda-ku F001", code = "13-100-F001", prefecture = "東京都")

    private fun build(text: String, cover: Boolean = false, card: Boolean = false, preview: String? = null): AddPhotos.P {
        val s = PhotoSuggest.suggest(text, false, known)
        val cut = card || preview != null
        return AddPhotos.withLook(AddPhotos.build(SharedPhoto("content://p"), text, false, s, known, cover = cover, card = cut), cover, preview, card = card)
    }

    // ---- 1. A blurry card is a card ----

    // The card cut from the photo decides, whatever was read and whatever round picture is in it
    @Test fun aCardCutWithNothingReadIsACard() {
        val p = build("", cover = false, preview = "card.jpg")
        assertEquals(PhotoBundle.CARD, p.kind)
        assertEquals(PhotoBundle.CARD, p.looks)
        assertFalse(PhotoSuggest.isCover(circle = true, cut = true, text = ""))
    }

    // A blurred position, its marks read as other signs: still a card's position, so never a cover
    @Test fun aBlurredPositionStillSaysCard() {
        assertTrue(CardCode.looksLikeCard("135˚12'34.5\"E"))
        assertTrue(CardCode.looksLikeCard("35゜12'34.5\"N"))
        assertTrue(CardCode.looksLikeCard("135°12´34.5\"E"))
        assertTrue(CardCode.looksLikeCard("135°12‘34.5“E"))
        assertTrue(CardCode.looksLikeCard("135°12'3O.5\"E"))
        assertTrue(CardCode.looksLikeCard("135º12ʼ34.5〃E"))
        assertFalse(PhotoSuggest.isCover(circle = true, cut = false, text = "謎のまち\n35˚12'34.5\"N"))
    }

    @Test fun aBlurredCardTakenForACoverStartsOnCard() {
        val p = build("謎のまち\n135˚12'34.5\"E", cover = true)
        assertEquals(PhotoBundle.CARD, p.kind)
        assertEquals(PhotoBundle.CARD, p.looks)
    }

    // A real cover stays a cover: a round picture, no card cut, nothing a card prints
    @Test fun aCoverPhotoStaysACover() {
        val p = build("おすい\n2019", cover = true)
        assertEquals(PhotoKind.MANHOLE, p.kind)
        assertEquals(PhotoKind.MANHOLE, p.looks)
        assertFalse(CardCode.looksLikeCard("おすい\n2019\n12°"))
        assertFalse(CardCode.looksLikeCard("汚水 1995年 12月"))
    }

    // ---- 2. The sheet says what was read off a card picked by part of its code ----

    @Test fun partOfACodeWithTheTownSaysWhatWasRead() {
        val p = build("新潟県\n長岡市\n202-A001\n37°12'34.5\"N")
        assertEquals("nagaoka-A001", p.chosen?.itemId)
        assertEquals("長岡市 202-A001", p.stampRead)
        assertEquals("長岡市 202-A001", AddPhotos.sheetRead(p))
        assertFalse(AddPhotos.saysNoNameFound(p))
    }

    @Test fun partOfACodeWithoutTheTownSaysThePart() {
        val p = build("15-?02-B001\n37°12'34.5\"N")
        assertEquals("nagaoka-B001", p.chosen?.itemId)
        assertEquals("15-?02-B001", p.stampRead)
    }

    // Several cards fit the part read: each offered, and the sheet still says what was read
    @Test fun partOfACodeOfferedSaysWhatWasRead() {
        val text = "新潟県\n長岡市\n37°12'34.5\"N\n-B001"
        val two = known + PhotoSuggest.Known("nagaoka-B001b", ItemType.MANHOLE_CARD, "長岡市 B001 (復刻)", "Nagaoka-shi B001 (reissue)", code = "15-203-B001", prefecture = "新潟県")
        val p = AddPhotos.build(SharedPhoto("content://p"), text, false, PhotoSuggest.suggest(text, false, two), two, card = true)
        assertTrue(p.cands.size >= 2)
        assertEquals("長岡市 B001", p.stampRead)
    }

    // A match made with nothing shown as read: the sheet never says No name found beside it
    @Test fun aMatchNeverSaysNoNameFound() {
        val matched = AddPhotos.P(
            "content://p", SharedPhoto("content://p"), false, null, null,
            listOf(AddPhotos.Cand("nagaoka-A001", "長岡市 A001", "Nagaoka-shi A001", AddPhotos.Why.CODE)), 0,
            PhotoKind.STAMP, null, null,
        )
        assertNull(AddPhotos.sheetRead(matched))
        assertFalse(AddPhotos.saysNoNameFound(matched))
        val nothing = matched.copy(cands = emptyList(), pick = null)
        assertTrue(AddPhotos.saysNoNameFound(nothing))
    }

    // A whole code read is shown as read, as before
    @Test fun aWholeCodeIsShownAsRead() {
        val p = build("13-100-F001\n東京都\n千代田区")
        assertNotNull(p.chosen)
        assertEquals("13-100-F001", AddPhotos.sheetRead(p))
    }
}
