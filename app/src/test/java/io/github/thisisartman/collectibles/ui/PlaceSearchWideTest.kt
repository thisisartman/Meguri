package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CatalogRow
import io.github.thisisartman.collectibles.data.Csv
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.Municipalities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Place search over every municipality in Japan, offline (owner, 2026-12-22: "our list of available and searchable
 * locations needs to be widened"), from the app's own list (assets/places/municipalities.csv).
 */
class PlaceSearchWideTest {
    private val towns = Municipalities.parse(File("src/main/assets/places/municipalities.csv").readText())
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText())
        .map { CatalogRow.from(it).getOrThrow() }
        .distinctBy { it.catalogKey }
        .mapIndexed { i, r -> ItemRow(r.toItem(null, "id$i", 0L), 0, null, null) }

    @Test fun `the list covers the country`() {
        // About 1,700 cities, towns and villages and Tokyo's 23 wards
        assertTrue("only ${towns.size}", towns.size > 1_600)
        assertEquals(23, towns.count { it.kind == Municipalities.Kind.WARD && it.prefecture == "東京都" })
        assertEquals(47, towns.map { it.prefecture }.distinct().size)
        assertTrue(towns.all { it.lat in 20.0..46.0 && it.lng in 122.0..154.0 })
    }

    @Test fun `Tokamachi finds the city, with nothing of it on the phone`() {
        val index = PlaceSearch.index(emptyList(), towns)
        val hit = PlaceSearch.search(index, "Tokamachi").first()
        assertEquals("十日町市", hit.nameJa)
        assertEquals("新潟県", hit.prefecture)
        assertEquals(PlaceLevel.CITY, hit.kind)
        assertEquals("Tokamachi City", hit.nameEn)
    }

    @Test fun `Setagaya finds the ward`() {
        val hit = PlaceSearch.search(PlaceSearch.index(emptyList(), towns), "Setagaya").first()
        assertEquals("世田谷区", hit.nameJa)
        assertEquals("東京都", hit.prefecture)
    }

    @Test fun `a village with no catalogue items is found and has a position`() {
        val index = PlaceSearch.index(rows, towns)
        // Otoineppu, Hokkaido: nothing of it in the catalogue
        val hit = PlaceSearch.search(index, "Otoineppu").first()
        assertEquals("音威子府村", hit.nameJa)
        assertEquals(0, hit.items)
        assertTrue(hit.lat in 44.6..44.9 && hit.lng in 142.1..142.4)
        // 檜原村 in Tokyo is found in Japanese too
        assertEquals("檜原村", PlaceSearch.search(index, "檜原村").first().nameJa)
        val go = PlaceSearch.target(hit)
        assertTrue(go.zoom != null || go.north > go.south)
    }

    @Test fun `a town the catalogue has is listed once, with its items`() {
        val index = PlaceSearch.index(rows, towns)
        val cityRows = rows.filter { it.item.municipality == "長岡市" && it.item.lat != null }
        val nagaoka = index.filter { it.key == "city:新潟県:長岡市" }
        assertEquals(1, nagaoka.size)
        assertEquals(cityRows.size, nagaoka.single().items)
        // A city the catalogue has items in is still fitted to them, not dropped on the list's point
        val niigata = index.single { it.key == "city:新潟県:新潟市" }
        if (niigata.items > 1) assertTrue(PlaceSearch.target(niigata).zoom == null || niigata.north > niigata.south)
        // No town listed twice in its prefecture
        val cities = index.filter { it.kind == PlaceLevel.CITY }
        assertEquals(cities.size, cities.map { it.prefecture to it.nameJa }.distinct().size)
        // Exact names first, places of the prefecture, city and station levels as before
        assertEquals("新潟県", PlaceSearch.search(index, "Niigata").first().nameJa)
    }
}
