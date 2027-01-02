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
    private val mihon = listOf("A001", "B001").map { s ->
        PhotoSuggest.Known("mihon-$s", ItemType.MANHOLE_CARD, "見本市 $s", "Mihon-shi $s", code = "39-298-$s", prefecture = "高知県")
    }
    private val known = mihon + PhotoSuggest.Known("kaku-f002", ItemType.MANHOLE_CARD, "架空区 F002", "Kaku-ku F002", code = "13-199-F002", prefecture = "東京都")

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
        val p = build("高知県\n見本市\n298-A001\n33°12'34.5\"N")
        assertEquals("mihon-A001", p.chosen?.itemId)
        assertEquals("見本市 298-A001", p.stampRead)
        assertEquals("見本市 298-A001", AddPhotos.sheetRead(p))
        assertFalse(AddPhotos.saysNoNameFound(p))
    }

    @Test fun partOfACodeWithoutTheTownSaysThePart() {
        val p = build("39-?98-B001\n33°12'34.5\"N")
        assertEquals("mihon-B001", p.chosen?.itemId)
        assertEquals("39-?98-B001", p.stampRead)
    }

    // Several cards fit the part read: each offered, and the sheet still says what was read
    @Test fun partOfACodeOfferedSaysWhatWasRead() {
        val text = "高知県\n見本市\n33°12'34.5\"N\n-B001"
        val two = known + PhotoSuggest.Known("mihon-B001b", ItemType.MANHOLE_CARD, "見本市 B001 (復刻)", "Mihon-shi B001 (reissue)", code = "39-299-B001", prefecture = "高知県")
        val p = AddPhotos.build(SharedPhoto("content://p"), text, false, PhotoSuggest.suggest(text, false, two), two, card = true)
        assertTrue(p.cands.size >= 2)
        assertEquals("見本市 B001", p.stampRead)
    }

    // A match made with nothing shown as read: the sheet never says No name found beside it
    @Test fun aMatchNeverSaysNoNameFound() {
        val matched = AddPhotos.P(
            "content://p", SharedPhoto("content://p"), false, null, null,
            listOf(AddPhotos.Cand("mihon-A001", "見本市 A001", "Mihon-shi A001", AddPhotos.Why.CODE)), 0,
            PhotoKind.STAMP, null, null,
        )
        assertNull(AddPhotos.sheetRead(matched))
        assertFalse(AddPhotos.saysNoNameFound(matched))
        val nothing = matched.copy(cands = emptyList(), pick = null)
        assertTrue(AddPhotos.saysNoNameFound(nothing))
    }

    // A whole code read is shown as read, as before
    @Test fun aWholeCodeIsShownAsRead() {
        val p = build("13-199-F002\n東京都\n架空区")
        assertNotNull(p.chosen)
        assertEquals("13-199-F002", AddPhotos.sheetRead(p))
    }
}
