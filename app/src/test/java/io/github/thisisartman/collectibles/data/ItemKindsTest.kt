package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.photoKinds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Item pages, part 1 (spec 2026-12-21, owner's answers after the builder check): place cards (mountain, ropeway and
 * similar cards) and ferry stamps are built-in kinds; every card kind, built-in or your own, holds a Back photo; a
 * station's Sign is a label only, never a square of its own.
 */
class ItemKindsTest {
    @Test fun newKindsSitInTheirGroups() {
        assertEquals(CollectibleGroup.CARDS, CollectibleGroups.of(ItemType.PLACE_CARD))
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(ItemType.FERRY_STAMP))
        // Stored by name, so they are appended: nothing stored before moves
        assertEquals(ItemType.entries.size - 2, ItemType.entries.indexOf(ItemType.PLACE_CARD))
        assertEquals(ItemType.entries.size - 1, ItemType.entries.indexOf(ItemType.FERRY_STAMP))
    }

    @Test fun everyCardKindHasABackSlot() {
        listOf(ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD).forEach { assertTrue(it.name, PhotoKind.BACK in photoKinds(it)) }
        assertTrue(PhotoKind.BACK in photoKinds(ItemType.CUSTOM, CollectibleGroup.CARDS))
        assertFalse(PhotoKind.BACK in photoKinds(ItemType.CUSTOM, CollectibleGroup.STAMPS))
        assertFalse(PhotoKind.BACK in photoKinds(ItemType.CUSTOM))
        assertFalse(PhotoKind.BACK in photoKinds(ItemType.FERRY_STAMP))
        assertEquals(PhotoKind.STAMP, photoKinds(ItemType.PLACE_CARD).first())
        // The Back square follows the card's own square (plan, Task 5.7: Card, Back, Cover, Hand-out place)
        assertEquals(listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.MANHOLE, PhotoKind.PLACE), photoKinds(ItemType.MANHOLE_CARD))
    }

    @Test fun cardKinds() {
        assertTrue(isCardKind(ItemType.MANHOLE_CARD, CollectibleGroups.of(ItemType.MANHOLE_CARD)))
        assertTrue(isCardKind(ItemType.PLACE_CARD, null))
        assertTrue(isCardKind(ItemType.CUSTOM, CollectibleGroup.CARDS))
        assertFalse(isCardKind(ItemType.CUSTOM, CollectibleGroup.STAMPS))
        assertFalse(isCardKind(ItemType.FERRY_STAMP, CollectibleGroup.STAMPS))
    }

    @Test fun aSignIsALabelNotASquare() {
        ItemType.entries.forEach { assertFalse(it.name, PhotoKind.SIGN in photoKinds(it)) }
    }

    @Test fun aBackOrASignIsNeverTheDisplayPicture() {
        assertFalse(AutoCover.makesCover(ItemType.PLACE_CARD, PhotoKind.BACK))
        assertFalse(AutoCover.makesCover(ItemType.MANHOLE_CARD, PhotoKind.BACK))
        assertFalse(AutoCover.makesCover(ItemType.EKI_STAMP, PhotoKind.SIGN))
        assertTrue(AutoCover.makesCover(ItemType.PLACE_CARD, PhotoKind.STAMP))
        assertTrue(AutoCover.makesCover(ItemType.FERRY_STAMP, PhotoKind.STAMP))
    }
}
