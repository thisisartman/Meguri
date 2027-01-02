package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    // Owner, 2027-01-02: Ekitag is a digital stamp, so Digital folds into Stamps
    @Test fun threeGroupsInOrder() {
        assertEquals(CollectibleGroup.ORDER, shelves.map { it.group })
        assertEquals(listOf("stamps", "cards", "own"), shelves.map { it.key })
    }

    @Test fun eachGroupCountsWhatIsInItAndHowManyCategories() {
        val stamps = shelves[0]
        // Station stamps, Ekitag, Museum stamps, Goshuin, Roadside stations, the built-in Ferry stamps (item pages,
        // 2026-12-21) and the Ferry stamps category of your own
        assertEquals(7, stamps.categories)
        assertEquals(9, stamps.collected)
        // Goshuin and your own have no fixed list, so they add to what you have but not to the total; Ekitag's list of 20 does
        assertEquals(395, stamps.total)
        // Manhole cards, dam cards, the built-in place cards and your own ropeway cards
        assertEquals(10, shelves[1].collected); assertEquals(268, shelves[1].total); assertEquals(4, shelves[1].categories)
        // Your own: Spots and omamori, a count with no total
        assertEquals(6, shelves[2].collected); assertNull(shelves[2].total); assertEquals(2, shelves[2].categories)
    }

    @Test fun categoriesWithNothingInThemAreListedToo() {
        val stamps = shelves[0].rows
        assertEquals(listOf("EKI_STAMP", "EKITAG", "GOSHUIN", "ROADSIDE_STATION", "MUSEUM_STAMP", "FERRY_STAMP", "custom:ferry"), stamps.map { it.key })
        // Ekitag keeps its own count inside Stamps
        val tag = stamps.first { it.key == "EKITAG" }
        assertEquals(0, tag.collected); assertEquals(20, tag.total)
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
        assertEquals(3, withSpots.size)
        val own = withSpots[2]
        assertEquals(listOf("PLACE", "custom:omamori"), own.rows.map { it.key })
        // Spots are open-ended: they add to Your own's count, not to a total
        assertNull(own.rows[0].total)
        assertEquals(9, own.collected); assertNull(own.total); assertEquals(2, own.categories)
        // Nowhere else
        assertEquals(listOf("own"), withSpots.filter { s -> s.rows.any { it.type == ItemType.PLACE } }.map { it.key })
    }

    @Test fun spotsShowInYourOwnBeforeYouHaveAny() {
        val own = shelves[2]
        assertEquals("PLACE", own.rows.first().key)
        assertEquals(0, own.rows.first().collected)
    }

    @Test fun aGroupKeyFindsItsGroup() {
        assertEquals(CollectibleGroup.OWN, BookShelves.groupOf("own"))
        assertEquals(CollectibleGroup.CARDS, BookShelves.groupOf("cards"))
        assertNull(BookShelves.groupOf("nothing"))
        // A Digital page kept from before the update (a tablet's open pages) opens Stamps
        assertEquals(CollectibleGroup.STAMPS, BookShelves.groupOf("digital"))
    }

    // A category of your own saved in Digital before the update is counted in Stamps, not lost or in Your own
    @Test fun aCategoryOfYourOwnSavedInDigitalIsCountedInStamps() {
        val old = io.github.thisisartman.collectibles.data.CollectionType("tags", "Rally tags", color = 1, icon = "collect", createdAt = 1, groupKey = "digital")
        val s = BookShelves.shelves(kinds + k(ItemType.CUSTOM, 3, 3, "tags"), custom + ("tags" to io.github.thisisartman.collectibles.data.CollectibleGroups.of(old)))
        assertEquals("custom:tags", s[0].rows.last().key)
        assertEquals(12, s[0].collected)
        assertTrue(s.drop(1).none { sh -> sh.rows.any { it.key == "custom:tags" } })
    }
}
