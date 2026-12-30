package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CatalogRow
import io.github.thisisartman.collectibles.data.Csv
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.location.distanceM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Nearby's search list over the catalogue that ships in the app, from a phone at Urasa (owner, 2026-12-20: "Tokyo 23"
 * never listed Tokyo 23-ku A001, since the list kept only the 8 nearest of the 29 equal matches).
 */
class SearchListTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText())
        .map { CatalogRow.from(it).getOrThrow() }
        .distinctBy { it.catalogKey }
        .mapIndexed { i, r -> ItemRow(r.toItem(null, "id$i", 0L), 0, null, null) }

    private fun fromUrasa(r: ItemRow): Double? {
        val lat = r.item.lat ?: return null
        val lng = r.item.lng ?: return null
        return distanceM(37.1694, 138.9200, lat, lng)
    }

    private fun codes(query: String, kind: ItemType? = null) = searchList(rows, query, kind, ::fromUrasa).map { it.item.code }

    @Test fun everyTokyo23kuCardIsListed() {
        val found = codes("Tokyo 23")
        val all = rows.filter { it.item.nameRomaji.orEmpty().startsWith("Tokyo 23-ku") }.map { it.item.code }
        assertTrue(all.size > 8)
        assertTrue("13-100-A001" in found)
        assertTrue(found.containsAll(all))
    }

    @Test fun theCodeComesFirst() {
        assertEquals("13-100-A001", codes("13-100-A001").first())
    }

    @Test fun everyCardIsFoundByItsName() {
        for (r in rows.filter { it.item.type == ItemType.MANHOLE_CARD }) {
            val name = r.item.nameRomaji ?: r.item.nameJa
            assertTrue(name, r.item.code in codes(name, ItemType.MANHOLE_CARD))
        }
    }

    @Test fun emptyQueryListsNothing() {
        assertTrue(codes("  ").isEmpty())
    }
}
