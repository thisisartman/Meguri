package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item pages, Task 5.3: where to ask, and one Japanese sentence to show the staff (owner, 2026-12-30). */
class AskAtTest {
    @Test fun aManholeCardAsksForTheCard() =
        assertEquals(StaffLine("マンホールカードをください", R.string.staff_card_meaning), staffLine(ItemType.MANHOLE_CARD, CollectibleGroup.CARDS))

    @Test fun stampsAskWhereTheStampIs() {
        listOf(ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION).forEach {
            assertEquals(it.name, StaffLine("スタンプはどこですか？", R.string.staff_stamp_meaning), staffLine(it, CollectibleGroup.STAMPS))
        }
    }

    @Test fun aGoshuinAsksForTheGoshuin() =
        assertEquals(StaffLine("御朱印をお願いします", R.string.staff_goshuin_meaning), staffLine(ItemType.GOSHUIN, CollectibleGroup.STAMPS))

    @Test fun damPlaceCardsAndFerryStampsAskAtTheCounter() {
        listOf(ItemType.DAM_CARD to CollectibleGroup.CARDS, ItemType.PLACE_CARD to CollectibleGroup.CARDS, ItemType.FERRY_STAMP to CollectibleGroup.STAMPS).forEach { (t, g) ->
            assertEquals(t.name, R.string.staff_counter_meaning, staffLine(t, g)!!.meaning)
            assertEquals(t.name, COUNTER_LINE_JA, staffLine(t, g)!!.ja)
        }
    }

    @Test fun anEkitagAndASpotGetNone() {
        // In Stamps since 2027-01-02, but collected on the phone: nothing to ask
        assertNull(staffLine(ItemType.EKITAG, CollectibleGroup.STAMPS))
        assertNull(staffLine(ItemType.PLACE, null))
    }

    @Test fun yourOwnCategoriesFollowTheirGroup() {
        assertEquals(R.string.staff_stamp_meaning, staffLine(ItemType.CUSTOM, CollectibleGroup.STAMPS)!!.meaning)
        assertEquals(R.string.staff_counter_meaning, staffLine(ItemType.CUSTOM, CollectibleGroup.CARDS)!!.meaning)
        // One of your own collected on the phone (saved in Digital, or with the Ekitag icon) has none, in Stamps too
        assertNull(staffLine(ItemType.CUSTOM, CollectibleGroup.STAMPS, onPhone = true))
        assertNull(staffLine(ItemType.CUSTOM, CollectibleGroup.OWN))
    }

    @Test fun anEmptySpotAsksToAdd() {
        assertTrue(AskAtChoices.EMPTY_SPOT_ASKS)
        assertEquals(AskSpot.ToAdd, askSpot(row("s", ItemType.EKI_STAMP).item))
        assertEquals(AskSpot.ToAdd, askSpot(row("s", ItemType.EKI_STAMP).item.copy(buildingSpot = "  ")))
        assertEquals(AskSpot.Known("改札横"), askSpot(row("s", ItemType.EKI_STAMP).item.copy(buildingSpot = " 改札横 ")))
    }

    @Test fun anEkitagHasNoAskAtBlock() {
        assertEquals(false, hasAskAt(row("t", ItemType.EKITAG).item, CollectibleGroup.STAMPS))
        assertEquals(true, hasAskAt(row("s", ItemType.EKI_STAMP).item, CollectibleGroup.STAMPS))
    }
}
