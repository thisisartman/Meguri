package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Card photos in Add photos (Poco check of 0.8.5, 2027-01-01: of 10 card photos only one was read). A card is told by
 * what every card prints, whatever its frame colour: its code and the cover's position. A part of a code is enough
 * with the town printed on the card; a card of a region not on the phone says so. Texts written for the tests.
 */
class CardPhotosTest {
    private val nagaoka = listOf("A001", "B001", "C001", "D001", "H001").map { s ->
        PhotoSuggest.Known("nagaoka-$s", ItemType.MANHOLE_CARD, "長岡市 $s", "Nagaoka-shi $s", code = "15-202-$s", prefecture = "新潟県")
    }
    private val known = nagaoka + listOf(
        PhotoSuggest.Known("chiyoda-f001", ItemType.MANHOLE_CARD, "千代田区 F001", "Chiyoda-ku F001", code = "13-100-F001", prefecture = "東京都"),
        PhotoSuggest.Known("niigata-a001", ItemType.MANHOLE_CARD, "新潟市 A001", "Niigata-shi A001", code = "15-100-A001", prefecture = "新潟県"),
        PhotoSuggest.Known("nagaoka-st", ItemType.EKI_STAMP, "長岡駅", "Nagaoka Station", prefecture = "新潟県"),
    )

    private fun build(text: String, cover: Boolean = false, card: Boolean = false): AddPhotos.P {
        val s = PhotoSuggest.suggest(text, false, known)
        return AddPhotos.withLook(AddPhotos.build(SharedPhoto("content://p"), text, false, s, known, cover = cover, card = card), cover, null, card = card)
    }

    // ---- 1. A card by what it prints, whatever its frame ----

    @Test fun theCoversPositionSaysCard() {
        assertTrue(CardCode.looksLikeCard("静岡県\n熱海市\n35°01'12.3\"N\n139°02'34.5\"E"))
        assertTrue(CardCode.looksLikeCard("133°10'20.3\"E"))
        assertTrue(CardCode.looksLikeCard("34°11′22.3″N"))
    }

    @Test fun aCodeOrPartOfOneSaysCard() {
        assertTrue(CardCode.looksLikeCard("22-205-A001"))
        assertTrue(CardCode.looksLikeCard("新潟県 長岡市 202-A001"))
        assertTrue(CardCode.looksLikeCard("マンホールカード"))
    }

    // A cover prints its town and its words, never a position or a code
    @Test fun aCoversTextIsNoCard() {
        assertFalse(CardCode.looksLikeCard("汚水\n福山市\nFUKUYAMA CASTLE"))
        assertFalse(CardCode.looksLikeCard("おすい\n長岡市\n2019"))
        assertFalse(CardCode.looksLikeCard(""))
    }

    @Test fun aRoundPictureWithACardsPositionIsACardNotACover() {
        assertFalse(PhotoSuggest.isCover(circle = true, cut = false, text = "広島県\n福山市\n34°12'34.5\"N"))
        assertTrue(PhotoSuggest.isCard(cut = false, text = "広島県\n福山市\n34°12'34.5\"N"))
    }

    @Test fun aCoverOnThePavementStaysACover() {
        assertTrue(PhotoSuggest.isCover(circle = true, cut = false, text = "汚水\n福山市"))
        assertFalse(PhotoSuggest.isCard(cut = false, text = "汚水\n福山市"))
        // A card cut from the photo is a card, round cover picture or not
        assertFalse(PhotoSuggest.isCover(circle = true, cut = true, text = ""))
    }

    @Test fun aCardPhotoTakenForACoverStartsOnCard() {
        val p = build("新潟県\n長岡市\n37°12'34.5\"N\n138°23'45.6\"E", cover = true)
        assertEquals(PhotoBundle.CARD, p.kind)
        assertEquals(PhotoBundle.CARD, p.looks)
    }

    // The owner's rule stays: a cover photo (no card printed in it) is a cover, never the card
    @Test fun aCoverWithItsTownPrintedStaysACover() {
        val p = build("おすい\n長岡市", cover = true)
        assertEquals(PhotoKind.MANHOLE, p.kind)
        assertEquals(AddPhotos.Why.CITY, p.cands.first().why)
        assertNull(p.pick)
    }

    // ---- 2. A whole code read is a card ----

    @Test fun aWholeCodeReadIsACardEvenWhenThePictureLooksLikeACover() {
        val p = build("13-100-F001\n東京都\n千代田区", cover = true)
        assertEquals(PhotoKind.STAMP, p.kind)
        assertEquals(PhotoBundle.CARD, p.looks)
        assertEquals("chiyoda-f001", p.chosen?.itemId)
    }

    @Test fun aWholeCodeOfACardNotOnThePhoneIsStillACard() {
        val p = build("静岡県\n熱海市\n22-205-A001", cover = true)
        assertEquals(PhotoBundle.CARD, p.kind)
        assertEquals(PhotoBundle.CARD, p.looks)
    }

    // ---- 3. Part of a code with the town printed ----

    @Test fun partOfACodeWithTheTownPicksTheCard() {
        val p = build("新潟県\n長岡市\n202-A001\n37°12'34.5\"N")
        assertEquals("nagaoka-A001", p.chosen?.itemId)
        assertEquals(PhotoBundle.CARD, p.looks)
    }

    @Test fun aCodeWithADigitMissingAndTheTownPicksTheCard() {
        val p = build("新潟県\n長岡市\n15-?02-B001")
        assertEquals("nagaoka-B001", p.chosen?.itemId)
    }

    // The prefecture's number and the letter part, with the town: Niigata-shi has an A001 too, the town decides
    @Test fun theTownDecidesBetweenTwoA001s() {
        val p = build("新潟県\n新潟市\n15-1?0-A001")
        assertEquals("niigata-a001", p.chosen?.itemId)
    }

    // The town's cards when the letter part was not read: offered, the person picks
    @Test fun theTownAloneOnACardOffersItsCards() {
        val p = build("新潟県\n長岡市\n37°12'34.5\"N\n138°23'45.6\"E")
        assertNull(p.pick)
        assertEquals(AddPhotos.Problem.UNSURE, p.problem)
        assertTrue(p.cands.isNotEmpty())
        assertTrue(p.cands.all { it.itemId!!.startsWith("nagaoka-") && it.itemId != "nagaoka-st" })
    }

    // Two cards fit what was read: asked, never picked
    @Test fun twoCardsThatFitAreAsked() {
        val two = known + PhotoSuggest.Known("nagaoka-A002", ItemType.MANHOLE_CARD, "長岡市 A001 (復刻)", "Nagaoka-shi A001 (reissue)", code = "15-203-A001", prefecture = "新潟県")
        val text = "新潟県\n長岡市\n-A001"
        val p = AddPhotos.build(SharedPhoto("content://p"), text, false, PhotoSuggest.suggest(text, false, two), two, card = true)
        assertNull(p.pick)
        assertTrue(p.cands.size >= 2)
        assertEquals(AddPhotos.Problem.UNSURE, p.problem)
    }

    // A letter part alone, with no town or number read, is too little to pick from
    @Test fun aLetterPartAloneIsNotEnough() {
        assertTrue(PhotoSuggest.cardsByParts("-A001", known).isEmpty())
    }

    // ---- 4. A card of a region not on the phone ----

    @Test fun aCodesFirstTwoDigitsAreItsPrefecture() {
        assertEquals("静岡県", CardCode.prefectureOf("22-205-A001"))
        assertEquals("北海道", CardCode.prefectureOf("01-100-A001"))
        assertEquals("沖縄県", CardCode.prefectureOf("47-201-A001"))
        assertNull(CardCode.prefectureOf("00-102-B001"))
        assertNull(CardCode.prefectureOf("48-100-A001"))
    }

    @Test fun aCardOfARegionNotOnThePhoneSaysWhatWasRead() {
        val p = build("静岡県\n熱海市\n22-205-A001")
        assertEquals("22-205-A001", p.stampRead)
        assertEquals("22-205-A001", p.cardRead)
        assertEquals(AddPhotos.Problem.NOT_ON_PHONE, p.problem)
        assertEquals("静岡県", p.region)
        assertFalse(AddPhotos.saysNoName(p))
    }

    @Test fun itsLineSaysTheRegionIsNotInMeguriYet() {
        val p = build("静岡県\n熱海市\n22-205-A001").copy(regionPublished = false)
        assertEquals(AddPhotos.Line.CardNotInMeguri("静岡県"), AddPhotos.needsLine(p))
    }

    @Test fun aPublishedRegionOffersItsDownload() {
        val p = build("静岡県\n熱海市\n22-205-A001").copy(regionPublished = true)
        assertEquals(AddPhotos.Line.CardOfRegion("静岡県"), AddPhotos.needsLine(p))
        assertTrue(AddPhotos.offersRegion(p))
    }

    // With no word from the server on what is published, it says whose card it is and claims nothing more
    @Test fun unknownWhetherPublishedSaysOnlyWhoseCardItIs() {
        val p = build("静岡県\n熱海市\n22-205-A001")
        assertEquals(AddPhotos.Line.CardOfRegion("静岡県"), AddPhotos.needsLine(p))
        // and offers no download it can't be sure of
        assertFalse(AddPhotos.offersRegion(p))
    }

    // No code read, its prefecture and town printed (Poco check of 0.8.5: 福井県 敦賀市 read, No name read)
    @Test fun aCardWithNoCodeReadOfARegionNotOnThePhoneSaysItsTown() {
        assertEquals("福井県" to "敦賀市", CardCode.placeOnCard("35°11'22.3\"N\n136°22'33.4\"E\n福井県\n敦賀市"))
        val p = build("福井県\n敦賀市\n35°11'22.3\"N").copy(regionPublished = false)
        assertEquals("敦賀市", p.stampRead)
        assertEquals("福井県", p.region)
        assertEquals(AddPhotos.Line.CardNotInMeguri("福井県"), AddPhotos.needsLine(p))
    }

    // Only its town read, no prefecture: the town as read; its prefecture is looked up by name on the phone
    @Test fun aCardWithOnlyItsTownReadSaysTheTown() {
        val p = build("岡山市\n34°12'34.5\"N\n133°23'45.6\"E")
        assertEquals("岡山市", p.stampRead)
        assertEquals(AddPhotos.Problem.NOT_ON_PHONE, p.problem)
        assertFalse(AddPhotos.saysNoName(p))
        assertEquals(AddPhotos.Line.CardNotInMeguri("岡山県"), AddPhotos.needsLine(p.copy(region = "岡山県", regionPublished = false)))
    }

    // A card of a prefecture on the phone whose code nothing has (a new card, or a misread number)
    @Test fun aCodeNothingHasInARegionOnThePhone() {
        val p = build("新潟県\n15-999-Z001").copy(region = null)
        assertEquals("15-999-Z001", p.stampRead)
        assertEquals(AddPhotos.Line.CardNotInCatalogue, AddPhotos.needsLine(p))
        assertFalse(AddPhotos.offersRegion(p))
    }
}
