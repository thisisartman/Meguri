package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.photo.CardTrim
import io.github.thisisartman.collectibles.photo.PhotoSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A Type picked by hand in Add photos is kept (owner, 2027-01-01): an Ekitag screen put on a station's stamp, a stamp on
 * paper put on an Ekitag, a card photo put on as the cover. The row says what the picture looks like, with a tap to
 * switch to that kind; nothing changes unless it is tapped.
 */
class HandPickedTypeTest {
    private fun photo(kind: String, looks: (AddPhotos.P) -> AddPhotos.P) =
        looks(AddPhotos.P("u", SharedPhoto("u"), false, null, null, listOf(AddPhotos.Cand("s", "十日町駅", null, AddPhotos.Why.PICKED)), 0, kind, null, null))

    @Test fun `the picture's own kind is kept beside the Type`() {
        val screen = AddPhotos.withLook(photo(PhotoKind.EKITAG) { it.copy(screenshot = true) }, cover = false, preview = null)
        assertEquals(PhotoKind.EKITAG, screen.looks)
        assertEquals(PhotoKind.STAMP, AddPhotos.withLook(photo(PhotoKind.OTHER) { it }, false, null, stamp = true).looks)
        assertEquals(PhotoKind.MANHOLE, AddPhotos.withLook(photo(PhotoKind.OTHER) { it }, true, null).looks)
        assertEquals(PhotoBundle.CARD, AddPhotos.withLook(photo(PhotoKind.OTHER) { it }, false, "cut.jpg").looks)
        assertNull(AddPhotos.withLook(photo(PhotoKind.OTHER) { it }, false, null).looks)
    }

    @Test fun `a note only when the Type picked differs from what the picture looks like`() {
        val screen = AddPhotos.withLook(photo(PhotoKind.EKITAG) { it.copy(screenshot = true) }, cover = false, preview = null)
        // Not picked by hand: no note
        assertNull(AddPhotos.looksOther(screen))
        assertNull(AddPhotos.looksOther(screen.copy(kind = PhotoKind.STAMP)))
        // Picked by hand: Station stamp for an Ekitag screen says so; Ekitag for it says nothing
        val asStamp = screen.copy(kind = PhotoKind.STAMP, kindChosen = true)
        assertEquals(PhotoKind.EKITAG, AddPhotos.looksOther(asStamp))
        assertNull(AddPhotos.looksOther(screen.copy(kindChosen = true)))
        // A photo that looks like nothing in particular never has a note
        assertNull(AddPhotos.looksOther(photo(PhotoKind.STAMP) { it.copy(kindChosen = true) }))
        // A card on its card's Card square is the card
        val card = AddPhotos.withLook(photo(PhotoKind.STAMP) { it }, false, "cut.jpg").copy(kindChosen = true)
        assertNull(AddPhotos.looksOther(card))
        assertEquals(PhotoBundle.CARD, AddPhotos.looksOther(card.copy(kind = PhotoKind.MANHOLE)))
    }

    @Test fun `tapping the note switches to the kind it looks like`() {
        val screen = AddPhotos.withLook(photo(PhotoKind.EKITAG) { it.copy(screenshot = true) }, cover = false, preview = null)
        val switched = AddPhotos.useLook(screen.copy(kind = PhotoKind.STAMP, kindChosen = true))
        assertEquals(PhotoKind.EKITAG, switched.kind)
        assertFalse(switched.kindChosen)
        assertNull(AddPhotos.looksOther(switched))
    }

    @Test fun `a Type picked by hand is filed as picked, not by the picture`() {
        val shot = PhotoSort.Facts(screenshot = true)
        assertEquals(PhotoKind.EKITAG, PhotoSort.decide(ItemType.EKI_STAMP, PhotoKind.STAMP, shot).kind)
        assertEquals(PhotoKind.STAMP, PhotoSort.decide(ItemType.EKI_STAMP, PhotoKind.STAMP, shot, asked = true).kind)
        // A whole card photographed as the cover stays the cover when picked so
        val card = PhotoSort.Facts(card = CardTrim.Result.OK)
        assertEquals(PhotoKind.STAMP, PhotoSort.decide(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, card).kind)
        assertEquals(PhotoKind.MANHOLE, PhotoSort.decide(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, card, asked = true).kind)
        // A card picked by hand is still its Card square on a card, and has none elsewhere
        assertEquals(PhotoKind.STAMP, PhotoSort.decide(ItemType.MANHOLE_CARD, PhotoBundle.CARD, card, asked = true).kind)
        assertEquals(PhotoKind.OTHER, PhotoSort.decide(ItemType.EKI_STAMP, PhotoBundle.CARD, PhotoSort.Facts(), asked = true).kind)
    }
}
