package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.LineLabel
import io.github.thisisartman.collectibles.ui.NEUTRAL_LINE_COLOUR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Line colours in the catalogue that ships in the app, from OpenStreetMap's `colour` tags (line_colours.py, 2026-12-30). */
class BundledLineColoursTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).map { CatalogRow.from(it).getOrThrow() }
    private fun coloursOf(lineId: String) = rows.filter { it.lineId == lineId }.also { assertTrue(lineId, it.isNotEmpty()) }.map { it.lineColour }.toSet()

    @Test fun knownLinesTakeTheirOsmColour() {
        // route_master 1139468 JR山手線, 8026077 東京メトロ銀座線, 8019854 都営浅草線, 9288983 東急東横線 (read 2026-12-30)
        assertEquals(setOf(0xFFB1CB39), coloursOf("JR_YAMANOTE"))
        assertEquals(setOf(0xFFFF9500), coloursOf("METRO_GINZA"))
        assertEquals(setOf(0xFFE85298), coloursOf("TOEI_ASAKUSA"))
        assertEquals(setOf(0xFFDA0442), coloursOf("TOKYU_TOYOKO"))
    }

    @Test fun aBranchTakesItsLinesColour() {
        assertEquals(coloursOf("METRO_MARUNOUCHI"), coloursOf("METRO_MARUNOUCHI_HONANCHO"))
        assertEquals(setOf(0xFFF62E36), coloursOf("METRO_MARUNOUCHI"))
    }

    @Test fun noColourOrConflictingColoursStayNeutral() {
        // No colour tag in OSM (Joetsu Line), more than one (Chuo Rapid: #F15620 and #F49824), only the word "blue" (Kameido)
        listOf("JR_JOETSU", "JR_CHUO", "TOBU_KAMEIDO").forEach { assertEquals(it, setOf<Long?>(null), coloursOf(it)) }
        val joetsu = Line("JR_JOETSU", "上越線", "Joetsu Line", colour = coloursOf("JR_JOETSU").single())
        assertEquals(NEUTRAL_LINE_COLOUR, LineLabel(joetsu, joetsu.colour).drawn)
        val ginza = Line("METRO_GINZA", "東京メトロ銀座線", colour = coloursOf("METRO_GINZA").single())
        assertEquals(0xFFFF9500, LineLabel(ginza, ginza.colour).drawn)
    }

    @Test fun everyRowOfALineCarriesOneValueAndOnlyLineRowsHaveOne() {
        rows.filter { it.lineId != null }.groupBy { it.lineId }.forEach { (id, l) -> assertEquals(id, 1, l.map { it.lineColour }.toSet().size) }
        rows.filter { it.lineId == null }.forEach { assertNull(it.catalogKey, it.lineColour) }
        assertEquals(73, rows.mapNotNull { r -> r.lineId?.takeIf { r.lineColour != null } }.toSet().size)
    }
}
