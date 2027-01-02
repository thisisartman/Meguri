package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.LineLabel
import io.github.thisisartman.collectibles.ui.NEUTRAL_LINE_COLOUR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Line colours in the catalogue that ships in the app (line_colours.py): OpenStreetMap's `colour` tags (2026-12-30), and
 * Japanese Wikipedia where OSM has none or several (data/line-colour-sources.json, 2026-12-31).
 */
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

    @Test fun linesOsmLeftOpenTakeTheWikipediaColour() {
        // 日本の鉄道ラインカラー一覧: JR East Niigata branch colours (Joetsu sky blue, Hakushin pink), Chuo Rapid vermilion,
        // Joban emerald green; 東北新幹線: JR East green; 東武伊勢崎線: the Skytree Line blue, which the Kameido Line shares
        assertEquals(setOf(0xFF00B3E6), coloursOf("JR_JOETSU"))
        assertEquals(setOf(0xFFF387B7), coloursOf("JR_HAKUSHIN"))
        assertEquals(setOf(0xFFF15A22), coloursOf("JR_CHUO"))
        assertEquals(setOf(0xFF00B261), coloursOf("JR_JOBAN"))
        assertEquals(setOf(0xFF008000), coloursOf("JR_TOHOKU_SHINKANSEN"))
        assertEquals(setOf(0xFF0067C0), coloursOf("TOBU_SKYTREE"))
        assertEquals(coloursOf("TOBU_SKYTREE"), coloursOf("TOBU_KAMEIDO"))
    }

    @Test fun aBranchTakesItsLinesColour() {
        assertEquals(coloursOf("METRO_MARUNOUCHI"), coloursOf("METRO_MARUNOUCHI_HONANCHO"))
        assertEquals(setOf(0xFFF62E36), coloursOf("METRO_MARUNOUCHI"))
    }

    @Test fun noColourOrConflictingColoursStayNeutral() {
        // Cable car with no stated colour (Takao), sources that disagree (Hokuhoku: red or purple), JR West's section of
        // the Oito Line (no line colours), two OSM oranges and only "orange" on Wikipedia (Tobu Nikko)
        listOf("TAKAO_CABLE", "HOKUETSU_HOKUHOKU", "JR_OITO", "TOBU_NIKKO").forEach { assertEquals(it, setOf<Long?>(null), coloursOf(it)) }
        val hokuhoku = Line("HOKUETSU_HOKUHOKU", "ほくほく線", "Hokuhoku Line", colour = coloursOf("HOKUETSU_HOKUHOKU").single())
        assertEquals(NEUTRAL_LINE_COLOUR, LineLabel(hokuhoku, hokuhoku.colour).drawn)
        val ginza = Line("METRO_GINZA", "東京メトロ銀座線", colour = coloursOf("METRO_GINZA").single())
        assertEquals(0xFFFF9500, LineLabel(ginza, ginza.colour).drawn)
    }

    @Test fun everyRowOfALineCarriesOneValueAndOnlyLineRowsHaveOne() {
        rows.filter { it.lineId != null }.groupBy { it.lineId }.forEach { (id, l) -> assertEquals(id, 1, l.map { it.lineColour }.toSet().size) }
        rows.filter { it.lineId == null }.forEach { assertNull(it.catalogKey, it.lineColour) }
        // 99, plus seven Gunma lines (2027-01-02): Ryomo, Shin'etsu to Yokokawa, Agatsuma, Tobu Koizumi and its Ota branch, Kiryu, Sano
        assertEquals(106, rows.mapNotNull { r -> r.lineId?.takeIf { r.lineColour != null } }.toSet().size)
    }
}
