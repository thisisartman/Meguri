package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Line
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Station pages fold long line lists (owner, 2027-01-02, after Ueno on a phone: "ueno page needs collapsible lines. too
 * many lines. max 4, the rest in a (+ more)."): at most 4 lines, then "+N more"; opened, every line and "Show less".
 */
class StationLinesFoldTest {
    private fun label(id: String, ja: String, en: String, colour: Long?) = LineLabel(Line(id, ja, en, colour = colour), colour)

    // Ueno's 10 lines as Region Packs v2.3.1 (JP-13) and line-colours.json give them, in the page's old order (name_ja)
    private val ueno = listOf(
        label("JR_JOETSU_SHINKANSEN", "上越新幹線", "Joetsu Shinkansen", 0xFF008000),
        label("JR_KEIHIN_TOHOKU", "京浜東北線", "Keihin-Tohoku Line", 0xFF00BFFF),
        label("JR_UTSUNOMIYA", "宇都宮線", "Utsunomiya Line", 0xFFF68B1E),
        label("JR_YAMANOTE", "山手線", "Yamanote Line", 0xFFB1CB39),
        label("JR_JOBAN", "常磐線", "Joban Line", 0xFF00B261),
        label("JR_TOHOKU_SHINKANSEN", "東北新幹線", "Tohoku Shinkansen", 0xFF008000),
        label("METRO_GINZA", "東京メトロ銀座線", "Tokyo Metro Ginza Line", 0xFFFF9500),
        label("METRO_HIBIYA", "東京メトロ日比谷線", "Tokyo Metro Hibiya Line", 0xFFB5B5AC),
        label("JR_HOKURIKU_SHINKANSEN", "北陸新幹線", "Hokuriku Shinkansen", null),
        label("JR_TAKASAKI", "高崎線", "Takasaki Line", 0xFFF68B1E),
    )

    private val kichijoji = listOf(
        label("KEIO_INOKASHIRA", "京王井の頭線", "Keio Inokashira Line", 0xFF083476),
        label("JR_CHUO_SOBU", "中央・総武線各駅停車", "Chuo-Sobu Line (Local)", 0xFFFFD700),
        label("JR_CHUO", "中央線快速", "Chuo Line (Rapid)", 0xFFF15A22),
    )

    @Test fun fourLinesOrFewerAreUnchangedWithNoButton() {
        for (n in 0..4) {
            val some = kichijoji.take(n.coerceAtMost(3)) + ueno.take((n - 3).coerceAtLeast(0))
            val f = foldLines(some, open = false)
            assertEquals(some, f.shown)
            assertEquals(0, f.more)
            assertFalse(f.folds)
        }
    }

    @Test fun nineLinesShowFourAndFiveMore() {
        val nine = ueno.take(9)
        val f = foldLines(nine, open = false)
        assertEquals(4, f.shown.size)
        assertEquals(5, f.more)
        assertTrue(f.folds)
    }

    @Test fun openShowsEveryLineThenFoldsBack() {
        val open = foldLines(ueno, open = true)
        assertEquals(10, open.shown.size)
        assertEquals(ueno.toSet(), open.shown.toSet())
        assertEquals(0, open.more)
        assertTrue(open.folds)
        val folded = foldLines(ueno, open = false)
        assertEquals(open.shown.take(4), folded.shown)
        assertEquals(6, folded.more)
    }

    @Test fun uenoShowsJrFirstThenColouredThenByJapaneseName() {
        // Main operator JR first; Hokuriku Shinkansen has no colour so it ends JR's lines; Tokyo Metro after JR
        assertEquals(
            listOf(
                "JR_JOETSU_SHINKANSEN", "JR_KEIHIN_TOHOKU", "JR_UTSUNOMIYA", "JR_YAMANOTE", "JR_JOBAN", "JR_TOHOKU_SHINKANSEN",
                "JR_TAKASAKI", "JR_HOKURIKU_SHINKANSEN", "METRO_HIBIYA", "METRO_GINZA",
            ),
            stationLineOrder(ueno).map { it.line.id },
        )
        assertEquals(
            listOf("Joetsu Shinkansen", "Keihin-Tohoku Line", "Utsunomiya Line", "Yamanote Line"),
            foldLines(ueno.shuffled(java.util.Random(7)), open = false).shown.map { it.line.nameRomaji },
        )
    }

    @Test fun aStampsBoxLineNamesFourAndCountsTheRest() {
        val stamp = ItemPageTest.row("ueno-jr", io.github.thisisartman.collectibles.data.ItemType.EKI_STAMP, nameJa = "上野駅")
        val jr = ueno.filter { it.line.id.startsWith("JR_") }.map { it.line }
        val page = pageOf(Place(listOf(stamp)), "ueno-jr")
        val tag = boxLines(page, emptyList(), jr, mapOf("ueno-jr" to jr), ja = false).single { it is BoxLine.Tag } as BoxLine.Tag
        assertEquals("Joetsu Shinkansen, Keihin-Tohoku Line, Utsunomiya Line, Yamanote Line", tag.text)
        assertEquals(4, tag.more)
    }

    @Test fun withoutJrTheOperatorWithMostLinesComesFirst() {
        val five = listOf(
            label("TOBU_SKYTREE", "東武スカイツリーライン", "Tobu Skytree Line", 0xFF0F6CC3),
            label("METRO_HANZOMON", "東京メトロ半蔵門線", "Tokyo Metro Hanzomon Line", 0xFF8F76D6),
            label("METRO_GINZA", "東京メトロ銀座線", "Tokyo Metro Ginza Line", 0xFFFF9500),
            label("TOEI_ASAKUSA", "都営浅草線", "Toei Asakusa Line", 0xFFE85298),
            label("METRO_HIBIYA", "東京メトロ日比谷線", "Tokyo Metro Hibiya Line", 0xFFB5B5AC),
        )
        assertEquals(listOf("METRO_HANZOMON", "METRO_HIBIYA", "METRO_GINZA", "TOBU_SKYTREE"), foldLines(five, open = false).shown.map { it.line.id })
    }
}
