package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The rail graph built from the catalogue that ships in the app, keyed the way the import keys stations. */
class BundledRailTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).map { CatalogRow.from(it).getOrThrow() }
    private val graph = RailGraph(
        rows.filter { it.lineId != null && it.lineSeq != null }.groupBy { it.lineId!! }
            .mapValues { (_, l) -> l.sortedBy { it.lineSeq }.map { it.catalogKey } },
    )
    private fun key(name: String) = "EKI_STAMP:$name"

    @Test fun eachStationIsOneKeyAcrossLines() {
        // Transfer stations must be one item, or changes of train silently break
        listOf("宮内駅", "東三条駅", "吉田駅", "新潟駅", "長岡駅", "浦佐駅").forEach { assertTrue(it, graph.has(key(it))) }
        val keys = rows.filter { it.type == ItemType.EKI_STAMP }.map { it.catalogKey }.toSet()
        // 92 stations before the Shinkansen (96 rows, four of them a second line's row) plus Jomo-Kogen, plus Kamitokoro (opened 2025-03)
        // plus 217 JR East stations in Saitama and Tokyo (#65, 2026-11-08)
        // plus 122 Niigata stations on the rest of its lines (2026-12-22)
        assertEquals(433, keys.size)
    }

    @Test fun everyNiigataLineChangesTrainsWhereTheyMeet() {
        // Each of these is one item on all its lines, so Trip can change trains there
        val lines = mapOf(
            "十日町駅" to setOf("JR_IIYAMA", "HOKUETSU_HOKUHOKU"),
            "六日町駅" to setOf("JR_JOETSU", "HOKUETSU_HOKUHOKU"),
            "越後湯沢駅" to setOf("JR_JOETSU", "JR_JOETSU_SHINKANSEN", "JR_GALA_YUZAWA"),
            "直江津駅" to setOf("JR_SHINETSU", "ETR_MYOKO_HANEUMA", "ETR_NIHONKAI_HISUI"),
            "新潟駅" to setOf("JR_ECHIGO", "JR_SHINETSU", "JR_HAKUSHIN", "JR_JOETSU_SHINKANSEN"),
            "新津駅" to setOf("JR_SHINETSU", "JR_UETSU", "JR_BANETSU_WEST"),
            "新発田駅" to setOf("JR_HAKUSHIN", "JR_UETSU"),
            "越後川口駅" to setOf("JR_JOETSU", "JR_IIYAMA"),
            "長岡駅" to setOf("JR_SHINETSU", "JR_JOETSU_SHINKANSEN"),
            "糸魚川駅" to setOf("JR_OITO", "JR_HOKURIKU_SHINKANSEN", "ETR_NIHONKAI_HISUI"),
            "上越妙高駅" to setOf("JR_HOKURIKU_SHINKANSEN", "ETR_MYOKO_HANEUMA"),
            "犀潟駅" to setOf("JR_SHINETSU", "HOKUETSU_HOKUHOKU"),
            "小出駅" to setOf("JR_JOETSU", "JR_TADAMI"),
            "坂町駅" to setOf("JR_UETSU", "JR_YONESAKA"),
        )
        lines.forEach { (name, ids) ->
            val rows = rows.filter { it.type == ItemType.EKI_STAMP && it.nameJa == name }
            assertEquals(name, ids, rows.map { it.lineId }.toSet())
            // One item: every row of the station carries the same key and position
            assertEquals(name, 1, rows.map { Triple(it.catalogKey, it.lat, it.lng) }.toSet().size)
        }
    }

    @Test fun tokamachiIsOnBothLinesWithItsEkitag() {
        val stamp = rows.filter { it.catalogKey == key("十日町駅") }
        assertEquals(mapOf("JR_IIYAMA" to 26, "HOKUETSU_HOKUHOKU" to 5), stamp.associate { it.lineId to it.lineSeq })
        // The Ekitag is found at the station the way the others are: same place as the stamp row
        val tag = rows.single { it.type == ItemType.EKITAG && it.nameJa == "十日町駅" }
        assertEquals(stamp.first().lat, tag.lat)
        assertEquals(stamp.first().lng, tag.lng)
    }

    @Test fun echigoYuzawaToTokamachiChangesAtMuikamachi() {
        val r = graph.route(key("越後湯沢駅"), key("十日町駅"))!!
        assertEquals(listOf("JR_JOETSU", "HOKUETSU_HOKUHOKU"), r.map { it.lineId })
        assertEquals(listOf("越後湯沢駅", "石打駅", "大沢駅", "上越国際スキー場前駅", "塩沢駅", "六日町駅"), r[0].stations.map { it.removePrefix("EKI_STAMP:") })
        assertEquals(listOf("六日町駅", "魚沼丘陵駅", "美佐島駅", "しんざ駅", "十日町駅"), r[1].stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun localLinesOnlyLeaveOutTheHokurikuShinkansen() {
        assertEquals(listOf(RailGraph.HOKURIKU_SHINKANSEN), graph.route(key("上越妙高駅"), key("糸魚川駅"))!!.map { it.lineId })
        val r = graph.route(key("上越妙高駅"), key("糸魚川駅"), avoid = RailGraph.SHINKANSENS)!!
        assertEquals(listOf("ETR_MYOKO_HANEUMA", "ETR_NIHONKAI_HISUI"), r.map { it.lineId })
        assertEquals(key("直江津駅"), r[0].stations.last())
    }

    @Test fun shinetsuLineNowStartsAtNaoetsu() {
        val line = rows.filter { it.lineId == "JR_SHINETSU" }.sortedBy { it.lineSeq }
        assertEquals(listOf("直江津駅" to 1, "宮内駅" to 22, "新潟駅" to 42),
            line.filter { it.nameJa in setOf("直江津駅", "宮内駅", "新潟駅") }.map { it.nameJa to it.lineSeq })
        assertEquals(42, line.size)
    }

    @Test fun tokyoToUrasaRidesTheShinkansenFromTokyo() {
        val r = graph.route(key("東京駅"), key("浦佐駅"))!!
        assertEquals(listOf(RailGraph.SHINKANSEN), r.map { it.lineId })
        assertEquals(listOf("東京駅", "上野駅", "大宮駅", "熊谷駅", "本庄早稲田駅", "高崎駅", "上毛高原駅", "越後湯沢駅", "浦佐駅"), r.single().stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun shinjukuToKawagoeOnLocalLines() {
        val r = graph.route(key("新宿駅"), key("川越駅"), avoid = setOf(RailGraph.SHINKANSEN))
        assertNotNull(r)
        assertEquals(key("川越駅"), r!!.last().stations.last())
    }

    @Test fun damCardsFromTheMlitList() {
        // Niigata's 33 dams on the MLIT list of 2026-01-16, less Okumiomote (not handed out: road closed)
        // plus Saitama's 12 and Tokyo's 2 (added 2026-11-08), all handed out
        val dams = rows.filter { it.type == ItemType.DAM_CARD }
        assertEquals(mapOf("新潟県" to 32, "埼玉県" to 12, "東京都" to 2), dams.groupingBy { it.prefecture }.eachCount())
        assertEquals(dams.size, dams.map { it.catalogKey }.toSet().size)
        assertTrue(dams.none { it.nameJa == "奥三面ダム" })
        assertTrue(dams.all { it.sourceUrl!!.startsWith("https://www.mlit.go.jp/") && "国土交通省" in it.notes.orEmpty() })
        // 城川 and 山本調整池 (Niigata) have no position found
        assertEquals(dams.size - 2, dams.count { it.lat != null && it.lng != null })
    }

    @Test fun roadsideStationsFromTheMlitList() {
        // MLIT 道の駅 list of 2026-09-04: Niigata 42, Saitama 21, Tokyo 1
        val r = rows.filter { it.type == ItemType.ROADSIDE_STATION }
        assertEquals(mapOf("新潟県" to 42, "埼玉県" to 21, "東京都" to 1), r.groupingBy { it.prefecture }.eachCount())
        assertEquals(r.size, r.map { it.catalogKey }.toSet().size)
        assertTrue(r.all { it.nameJa.startsWith("道の駅") && "国土交通省" in it.notes.orEmpty() })
        // 風の丘米山 and 越後川口 have no position in OSM
        assertEquals(r.size - 2, r.count { it.lat != null && it.lng != null })
    }

    @Test fun urasaToNiigataRidesTheShinkansen() {
        val r = graph.route(key("浦佐駅"), key("新潟駅"))!!
        assertEquals(listOf(RailGraph.SHINKANSEN), r.map { it.lineId })
        assertEquals(listOf("浦佐駅", "長岡駅", "燕三条駅", "新潟駅"), r.single().stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun localLinesOnlyChangeAtMiyauchi() {
        val r = graph.route(key("浦佐駅"), key("新潟駅"), avoid = setOf(RailGraph.SHINKANSEN))!!
        assertEquals(listOf("JR_JOETSU", "JR_SHINETSU"), r.map { it.lineId })
        assertEquals(key("宮内駅"), r[0].stations.last())
    }

    @Test fun yahikoToNiigataFindsAWay() {
        val r = graph.route(key("弥彦駅"), key("新潟駅"), avoid = setOf(RailGraph.SHINKANSEN))
        assertNotNull(r)
        assertEquals(key("新潟駅"), r!!.last().stations.last())
    }
}
