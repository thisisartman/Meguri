package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.ItemType
import org.junit.Assert.assertEquals
import org.junit.Test

/** My book grouped (owner, 2026-12-15, board 17). */
class BookGroupsTest {
    private fun k(type: ItemType, got: Int, custom: String? = null) =
        BookKinds.Kind(custom?.let { "custom:$it" } ?: type.name, type, custom, got, 10, 1)

    @Test fun kindsSitInTheirGroupsInOrderWithPlacesLast() {
        val kinds = listOf(
            k(ItemType.MANHOLE_CARD, 12), k(ItemType.EKI_STAMP, 34), k(ItemType.EKITAG, 22), k(ItemType.GOSHUIN, 7),
            k(ItemType.PLACE, 3), k(ItemType.CUSTOM, 1, "ropeway"), k(ItemType.CUSTOM, 6, "omamori"),
        )
        val groups = BookKinds.byGroup(kinds) { id -> if (id == "ropeway") CollectibleGroup.CARDS else CollectibleGroup.OWN }
        assertEquals(listOf(CollectibleGroup.STAMPS, CollectibleGroup.CARDS, CollectibleGroup.OWN, null), groups.map { it.group })
        // Order inside a group is My book's order, your own after the built-in ones
        // Ekitag is in Stamps, after station stamps (owner, 2027-01-02)
        assertEquals(listOf("EKI_STAMP", "EKITAG", "GOSHUIN"), groups[0].kinds.map { it.key })
        assertEquals(listOf("MANHOLE_CARD", "custom:ropeway"), groups[1].kinds.map { it.key })
        assertEquals(listOf(63, 13, 6, 3), groups.map { it.collected })
    }

    @Test fun emptyGroupsAreLeftOut() {
        val groups = BookKinds.byGroup(listOf(k(ItemType.DAM_CARD, 2))) { CollectibleGroup.OWN }
        assertEquals(listOf(CollectibleGroup.CARDS), groups.map { it.group })
    }
}
