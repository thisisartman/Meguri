package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Owner, 2026-12-22 (Timeline of 22 Dec): the Matsudai roadside station, Tokamachi's card A001 (handed out there) and
 * Matsudai Station's stamp, all at one spot, each opened the same Matsudai Station page.
 */
class PlaceFocusTest {
    private fun row(id: String, type: ItemType, ja: String) = ItemRow(
        Item(id = id, type = type, nameJa = ja, origin = Origin.CSV_IMPORT, lat = 37.132214, lng = 138.613731, createdAt = 1, updatedAt = 1),
        findCount = 1, lastAt = null, photoUri = null,
    )

    private val rows = listOf(
        row("matsudai", ItemType.EKI_STAMP, "まつだい駅"),
        row("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館"),
        row("a001", ItemType.MANHOLE_CARD, "十日町市 A001"),
    )

    @Test fun `each find row opens its own thing at a shared place`() {
        // As a Timeline row does: the place by the find's item, opened for that item
        val opened = rows.map { r ->
            val place = Places.placeOf(rows, r.item.id)!!
            Places.focusOnOpen(place, r.item.id) ?: place.anchor.item.id
        }
        assertEquals(listOf("matsudai", "furusato", "a001"), opened)
    }

    @Test fun `only a find row asks for the card, once`() {
        Places.FindFocus.ask("furusato")
        org.junit.Assert.assertFalse(Places.FindFocus.take("a001"))
        org.junit.Assert.assertTrue(Places.FindFocus.take("furusato"))
        // A second open of the same page (a Places tile, a search result) opens no card
        org.junit.Assert.assertFalse(Places.FindFocus.take("furusato"))
    }

    @Test fun `a find row's ask on a place page opens the collectible's own page once, not again on return`() {
        val place = Places.placeOf(rows, "matsudai")!!
        Places.FindFocus.ask("a001")
        assertEquals("a001", focusTarget(place, "a001"))
        // Back on the place page: the ask is used up
        assertNull(focusTarget(place, "a001"))
        // A place opened with no ask (a Places tile names its first thing still to get) opens no page over it
        assertNull(focusTarget(place, "furusato"))
    }

    @Test fun `the page opened for its own title opens no card, and a thing elsewhere none`() {
        val place = Places.placeOf(rows, "matsudai")!!
        assertEquals("matsudai", place.anchor.item.id)
        assertNull(Places.focusOnOpen(place, "matsudai"))
        assertNull(Places.focusOnOpen(place, "somewhere-else"))
        assertNull(Places.focusOnOpen(place, null))
    }
}
