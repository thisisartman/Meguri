package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item pages, Task 5.5: a station's lines as labels in their colours, every one opening its line page (owner, 2026-12-30). */
class LineLabelsTest {
    private val iiyama = Line("jr-iiyama", "飯山線", "JR Iiyama Line", "JR東日本", colour = 0xFF2E8B57)
    private val hokuhoku = Line("hokuhoku", "ほくほく線", "Hokuhoku Line", "北越急行")
    private val joetsu = Line("joetsu", "上越線", "Joetsu Line", "JR東日本", colour = 0xFF1E90FF)
    private val lines = listOf(iiyama, hokuhoku, joetsu)
    private val stations = listOf(
        LineStation("jr-iiyama", "eki-jr", 20), LineStation("hokuhoku", "eki-hokuhoku", 5), LineStation("joetsu", "eki-echigo", 3),
    )
    private val tokamachiIds = setOf("eki-jr", "eki-hokuhoku", "tag-tokamachi")

    @Test fun tokamachiHasIiyamaAndHokuhokuInTheOrderTheLinesCome() =
        assertEquals(listOf("jr-iiyama", "hokuhoku"), lineLabels(tokamachiIds, lines, stations).map { it.line.id })

    @Test fun everyLineThroughTheStationIsALabelNoneGreyed() {
        assertFalse(LineLabelChoices.GREY_EMPTY_LINES)
        assertEquals(hereLines(tokamachiIds, lines, stations).size, lineLabels(tokamachiIds, lines, stations).size)
    }

    @Test fun aLineWithoutAColourDrawsNeutral() {
        val labels = lineLabels(tokamachiIds, lines, stations)
        assertEquals(0xFF2E8B57, labels[0].drawn)
        assertEquals(NEUTRAL_LINE_COLOUR, labels[1].drawn)
    }

    @Test fun eachStampKnowsItsOwnLines() {
        val here = hereLines(tokamachiIds, lines, stations)
        val of = linesByItem(tokamachiIds, here, stations)
        assertEquals(listOf("jr-iiyama"), of["eki-jr"]!!.map { it.id })
        assertTrue(of["tag-tokamachi"]!!.isEmpty())
    }

    @Test fun anEkitagLineIsNamedAsTheAppNamesIt() {
        val here = hereLines(tokamachiIds, lines, stations)
        assertEquals("Hokuhoku Line", tagLineName("ほくほく線", here, ja = false))
        assertEquals("どこかの線", tagLineName("どこかの線", here, ja = false))
    }

    @Test fun lightColoursTakeDarkTextDarkColoursWhite() {
        assertEquals(0xFF000000, textOnLine(0xFFFFD400))
        assertEquals(0xFFFFFFFF, textOnLine(0xFF1E3A8A))
    }
}
