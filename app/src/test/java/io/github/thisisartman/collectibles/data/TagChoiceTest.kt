package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Board 13 A (owner, 2026-12-15): where an Ekitag screenshot added at a station goes, and the line read from it. */
class TagChoiceTest {
    private fun tag(id: String, line: String? = null, sub: String? = null, key: String? = null) = Item(
        id = id, type = ItemType.EKITAG, catalogKey = key, nameJa = "上野", origin = if (key != null) Origin.CSV_IMPORT else Origin.USER,
        createdAt = 1, updatedAt = 1, lineName = line, subTypeId = sub,
    )
    private val catalogue = tag("cat", key = "EKITAG:ueno")
    private val limited = CollectibleGroups.EKITAG_LIMITED

    @Test fun theFirstRegularScreenshotGoesOnTheStationsTag() {
        assertEquals(TagChoice.Target.Existing("cat"), TagChoice.target(catalogue, false, emptyList(), null, "Ginza Line"))
        assertEquals(TagChoice.Target.Existing("cat"), TagChoice.target(catalogue, false, emptyList(), null, null))
    }

    @Test fun aLimitedDesignIsATagOfYourOwnEvenBeforeTheRegularOne() {
        assertEquals(TagChoice.Target.New, TagChoice.target(catalogue, false, emptyList(), limited, "Ginza Line"))
    }

    @Test fun theSameTagAgainIsNotASecondTag() {
        val got = catalogue.copy(lineName = "Ginza Line")
        assertEquals(TagChoice.Target.Existing("cat"), TagChoice.target(got, true, emptyList(), null, "ginza line"))
        // Another line, Regular, once the station's tag is collected: one of your own
        assertEquals(TagChoice.Target.New, TagChoice.target(got, true, emptyList(), null, "Hibiya Line"))
        val hibiya = tag("own1", line = "Hibiya Line")
        assertEquals(TagChoice.Target.Existing("own1"), TagChoice.target(got, true, listOf(hibiya), null, "Hibiya Line"))
        // Same line, other design: not the same tag
        assertEquals(TagChoice.Target.New, TagChoice.target(got, true, listOf(hibiya), limited, "Hibiya Line"))
    }

    @Test fun aStationWithNoCatalogueTagGetsOneOfYourOwn() {
        assertEquals(TagChoice.Target.New, TagChoice.target(null, false, emptyList(), null, "Ginza Line"))
        val mine = tag("own2", line = "Ginza Line")
        assertEquals(TagChoice.Target.Existing("own2"), TagChoice.target(null, false, listOf(mine), null, "Ginza Line"))
    }

    private val lines = listOf(
        Line("l1", "銀座線", "Ginza Line", "東京メトロ"),
        Line("l2", "日比谷線", "Hibiya Line", "東京メトロ"),
        Line("l3", "山手線", "Yamanote Line", "JR東日本"),
    )

    @Test fun theLineIsReadFromTheScreenshotInEitherScript() {
        assertEquals("l2", TagChoice.guessLine("上野駅\n東京メトロ 日比谷線\n2026.12.14", lines)?.id)
        assertEquals("l1", TagChoice.guessLine("UENO  Ginza line  2026/12/14", lines)?.id)
        assertNull(TagChoice.guessLine("上野駅 2026.12.14", lines))
        assertNull(TagChoice.guessLine("", lines))
    }

    @Test fun lineNamesCompareWithoutTheirEnding() {
        assertEquals(TagChoice.norm("銀座線"), TagChoice.norm("銀座"))
        assertEquals(TagChoice.norm("Ginza Line"), TagChoice.norm("ginza"))
    }
}
