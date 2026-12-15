package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The line read from an Ekitag screenshot (owner, 2026-12-15: offered on the tag's page). */
class TagChoiceTest {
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
