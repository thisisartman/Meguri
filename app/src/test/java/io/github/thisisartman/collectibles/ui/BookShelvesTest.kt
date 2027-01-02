package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * My Book's categories folded into their groups (owner, 2026-12-22: "we collapse the overall categories we see in my
 * book page to each top level category"), with the numbers of the approved mockup (07 My Book groups).
 */
class BookShelvesTest {
    private fun k(type: ItemType, got: Int, total: Int?, custom: String? = null) =
        BookKinds.Kind(custom?.let { "custom:$it" } ?: type.name, type, custom, got, total, 1)

    // What the mockup shows: 8 of 311 station stamps, 1 goshuin, 0 of 64 roadside stations, no museum stamps, and a
    // Ferry stamps category of your own with nothing in it; 10 manhole cards, an Ekitag list of 20, 6 of your own
    private val kinds = listOf(
        k(ItemType.MANHOLE_CARD, 10, 222), k(ItemType.EKI_STAMP, 8, 311), k(ItemType.EKITAG, 0, 20), k(ItemType.GOSHUIN, 1, null),
        k(ItemType.DAM_CARD, 0, 46), k(ItemType.ROADSIDE_STATION, 0, 64), k(ItemType.CUSTOM, 6, 6, "omamori"),
    )
    private val custom = listOf("ferry" to CollectibleGroup.STAMPS, "ropeway" to CollectibleGroup.CARDS, "omamori" to CollectibleGroup.OWN)
    private val shelves = BookShelves.shelves(kinds, custom)

    @Test fun fourGroupsInOrder() {
        assertEquals(CollectibleGroup.ORDER, shelves.map { it.group })
        assertEquals(listOf("stamps", "cards", "digital", "own"), shelves.map { it.key })
    }

    @Test fun eachGroupCountsWhatIsInItAndHowManyCategories() {
        val stamps = shelves[0]
        // Station stamps, Museum stamps, Goshuin, Roadside stations, the built-in Ferry stamps (item pages, 2026-12-21)
        // and the Ferry stamps category of your own
        assertEquals(6, stamps.categories)
        assertEquals(9, stamps.collected)
        // Goshuin and your own have no fixed list, so they add to what you have but not to the total
        assertEquals(375, stamps.total)
        // Manhole cards, dam cards, the built-in place cards and your own ropeway cards
        assertEquals(10, shelves[1].collected); assertEquals(268, shelves[1].total); assertEquals(4, shelves[1].categories)
        assertEquals(0, shelves[2].collected); assertEquals(20, shelves[2].total); assertEquals(1, shelves[2].categories)
        // Your own: Spots and omamori, a count with no total
        assertEquals(6, shelves[3].collected); assertNull(shelves[3].total); assertEquals(2, shelves[3].categories)
    }

    @Test fun categoriesWithNothingInThemAreListedToo() {
        val stamps = shelves[0].rows
        assertEquals(listOf("EKI_STAMP", "GOSHUIN", "ROADSIDE_STATION", "MUSEUM_STAMP", "FERRY_STAMP", "custom:ferry"), stamps.map { it.key })
        assertEquals(listOf("MANHOLE_CARD", "DAM_CARD", "PLACE_CARD", "custom:ropeway"), shelves[1].rows.map { it.key })
        val museum = stamps.first { it.key == "MUSEUM_STAMP" }
        assertEquals(0, museum.collected); assertNull(museum.total)
        assertEquals(BookShelves.Count.NONE, BookShelves.count(museum.collected, museum.total))
    }

    @Test fun howACountReads() {
        assertEquals(BookShelves.Count.OF, BookShelves.count(8, 311))
        assertEquals(BookShelves.Count.OF, BookShelves.count(0, 64))
        assertEquals(BookShelves.Count.COLLECTED, BookShelves.count(1, null))
        assertEquals(BookShelves.Count.NONE, BookShelves.count(0, null))
    }

    // Owner, 2026-12-22: Spots go inside Your own, not on a tile of their own
    @Test fun spotsAreTheFirstRowOfYourOwnAndNoTileOfTheirOwn() {
        val withSpots = BookShelves.shelves(kinds + k(ItemType.PLACE, 3, null), custom)
        assertEquals(4, withSpots.size)
        val own = withSpots[3]
        assertEquals(listOf("PLACE", "custom:omamori"), own.rows.map { it.key })
        // Spots are open-ended: they add to Your own's count, not to a total
        assertNull(own.rows[0].total)
        assertEquals(9, own.collected); assertNull(own.total); assertEquals(2, own.categories)
        // Nowhere else
        assertEquals(listOf("own"), withSpots.filter { s -> s.rows.any { it.type == ItemType.PLACE } }.map { it.key })
    }

    @Test fun spotsShowInYourOwnBeforeYouHaveAny() {
        val own = shelves[3]
        assertEquals("PLACE", own.rows.first().key)
        assertEquals(0, own.rows.first().collected)
    }

    @Test fun aGroupKeyFindsItsGroup() {
        assertEquals(CollectibleGroup.OWN, BookShelves.groupOf("own"))
        assertEquals(CollectibleGroup.CARDS, BookShelves.groupOf("cards"))
        assertNull(BookShelves.groupOf("nothing"))
    }
}
