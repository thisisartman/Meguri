package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item pages, Task 5.6: the place's collectibles as one grid, with the kinds above it as filters with counts. */
class CollectiblesTabTest {
    private fun tag(id: String, line: String, found: Int = 0): ItemRow =
        row(id, ItemType.EKITAG, nameJa = "十日町駅", found = found).let { r -> r.copy(item = r.item.copy(lineName = line)) }

    // Tokamachi: the JR and Hokuhoku stamps (both collected) and an Ekitag for each line
    private val rows = listOf(
        row("eki-jr", ItemType.EKI_STAMP, found = 1, nameJa = "十日町駅"),
        row("eki-hokuhoku", ItemType.EKI_STAMP, found = 1, nameJa = "十日町駅"),
        tag("tag-iiyama", "飯山線", found = 1),
        tag("tag-hokuhoku", "ほくほく線"),
    )
    private val tokamachi = Places.placeOf(rows, "eki-jr")!!
    private val page = pageOf(tokamachi, null) as PageOf.APlace

    @Test fun tokamachiGridHasItsTwoStampsAndTwoEkitags() {
        val grid = collectibleGrid(tokamachi)
        assertEquals(setOf("eki-jr", "eki-hokuhoku", "tag-iiyama", "tag-hokuhoku"), grid.map { it.item.id }.toSet())
        assertEquals(Places.stationThings(tokamachi.things), grid)
    }

    @Test fun theEkitagFilterGivesTwoAndClearingGivesAll() {
        val grid = collectibleGrid(tokamachi)
        assertEquals(2, filtered(grid, ItemType.EKITAG.name).size)
        assertEquals(grid, filtered(grid, null))
    }

    @Test fun theFiltersAreTheBoxCirclesWithTheSameCounts() {
        val f = gridFilters(page)
        val circles = typeMarks(page).filter { !it.placeKind }
        assertEquals(circles, f)
        assertEquals(listOf(2 to 0, 1 to 1), f.map { it.collected to it.toCollect })
    }

    @Test fun marksCountWhatTheGridShows() {
        val circles = typeMarks(page).filter { !it.placeKind }
        assertEquals(collectibleGrid(tokamachi).count { !it.noneHere }, circles.sumOf { it.collected + it.toCollect })
    }

    @Test fun theLineSaysWhatIsShown() {
        val grid = collectibleGrid(tokamachi)
        assertEquals(FilterLine(FilterText.All(4), clearable = false), filterLine(grid, null))
        assertEquals(FilterLine(FilterText.OneKind(2, ItemType.EKITAG.name), clearable = true), filterLine(grid, ItemType.EKITAG.name))
    }

    // A roadside station is the place itself: its own stamp is a square in the grid (All) with no filter of its own,
    // and with nothing else there is nothing to filter, so no filter row
    @Test fun aRoadsideStationAloneShowsItsSquareAndNoFilters() {
        val kurosu = Places.placeOf(listOf(row("kurosu", ItemType.ROADSIDE_STATION, nameJa = "道の駅 くろす")), "kurosu")!!
        val p = pageOf(kurosu, null)
        assertEquals(listOf("kurosu"), collectibleGrid(kurosu).map { it.item.id })
        assertTrue(gridFilters(p).isEmpty())
        assertFalse(showsFilterRow(p))
    }

    @Test fun aRoadsideStationWithACardFiltersByTheCard() {
        val roadside = row("furusato", ItemType.ROADSIDE_STATION, lat = 37.14, lng = 138.62, nameJa = "道の駅 まつだいふるさと会館")
        val card = row("a001", ItemType.MANHOLE_CARD, lat = 37.14, lng = 138.62, nameJa = "十日町市 A001")
        val place = Places.placeOf(listOf(roadside, card), "furusato")!!
        val grid = collectibleGrid(place)
        assertEquals(setOf("furusato", "a001"), grid.map { it.item.id }.toSet())
        assertEquals(listOf("MANHOLE_CARD"), gridFilters(pageOf(place, null)).map { it.key })
        assertEquals(listOf("a001"), filtered(grid, ItemType.MANHOLE_CARD.name).map { it.item.id })
    }
}
