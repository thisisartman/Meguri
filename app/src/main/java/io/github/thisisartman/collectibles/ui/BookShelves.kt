package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.CollectibleGroups
import io.github.thisisartman.collectibles.data.ItemType

/**
 * My Book's categories folded into their groups (owner, 2026-12-22: "we collapse the overall categories we see in my
 * book page to each top level category", mockup 07): one tile per group on My Book, each opening its own page with its
 * categories. Every group shows, and every category in it, also those with nothing in them yet, so a new category of
 * your own has a place at once. Spots (Places) are the first row of Your own, with no tile of their own.
 */
object BookShelves {
    /** One category on a group's page. [total] is null where there is no fixed list (goshuin, museum stamps, your own). */
    data class Row(val key: String, val type: ItemType, val customTypeId: String?, val collected: Int, val total: Int?)

    data class Shelf(val group: CollectibleGroup, val rows: List<Row>) {
        val key: String get() = keyOf(group)
        val collected: Int get() = rows.sumOf { it.collected }
        /** What the fixed lists add up to; null when no category in the group has one. */
        val total: Int? get() = rows.mapNotNull { it.total }.takeIf { it.isNotEmpty() }?.sum()
        val categories: Int get() = rows.size
    }

    /** How a count reads: "8 of 311", "6 collected", or "None yet". */
    enum class Count { OF, COLLECTED, NONE }

    fun count(collected: Int, total: Int?): Count = when {
        total != null && total > 0 -> Count.OF
        collected > 0 -> Count.COLLECTED
        else -> Count.NONE
    }

    fun keyOf(g: CollectibleGroup): String = g.key ?: "own"

    /** A page kept from before Digital folded into Stamps (2027-01-02) opens Stamps. */
    fun groupOf(key: String): CollectibleGroup? =
        if (key == CollectibleGroup.LEGACY_DIGITAL) CollectibleGroup.STAMPS else CollectibleGroup.ORDER.firstOrNull { keyOf(it) == key }

    /**
     * The three groups in order. [kinds]: what My Book counts ([BookKinds.kinds]); [custom]: your own top-level categories,
     * oldest first, with their group. Built-in categories in My Book's order, then Spots (in Your own), then your own.
     */
    fun shelves(kinds: List<BookKinds.Kind>, custom: List<Pair<String, CollectibleGroup>>): List<Shelf> {
        val byKey = kinds.associateBy { it.key }
        return CollectibleGroup.ORDER.map { g ->
            val builtIn = BookKinds.ORDER.filter { it != ItemType.PLACE && CollectibleGroups.of(it) == g }.map { t ->
                val k = byKey[t.name]
                Row(t.name, t, null, k?.collected ?: 0, k?.total?.takeIf { !BookKinds.openEnded(t) })
            }
            // Spots sit in Your own, first (owner, 2026-12-22: "pointless to have them as a separate thing from your own
            // customizations"); like your own categories they count up with no total
            val spots = if (g == CollectibleGroup.OWN) listOf(Row(ItemType.PLACE.name, ItemType.PLACE, null, byKey[ItemType.PLACE.name]?.collected ?: 0, null)) else emptyList()
            // Your own have no catalogue: what you add is what you have, so they count up with no total
            val own = custom.filter { it.second == g }.map { (id, _) ->
                Row("custom:$id", ItemType.CUSTOM, id, byKey["custom:$id"]?.collected ?: 0, null)
            }
            Shelf(g, builtIn + spots + own)
        }
    }
}
