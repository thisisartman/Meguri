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
        // plus 586 on every line with stations in Tokyo, with their Saitama stations (2026-12-22)
        // plus 74 on the Saitama lines the Tokyo pass did not reach (2026-12-22)
        // plus 117 on every line with stations in Gunma (2027-01-02)
        assertEquals(1210, keys.size)
    }

    @Test fun chichibuRailwayRunsHanyuToMitsumineguchi() {
        // the line's stations; its Ekitag rows carry the line but no line_seq
        val line = rows.filter { it.lineId == "CHICHIBU_MAIN" && it.lineSeq != null }.sortedBy { it.lineSeq }
        assertEquals(38, line.size)
        assertEquals("羽生駅" to 1, line.first().nameJa to line.first().lineSeq)
        assertEquals("三峰口駅" to 38, line.last().nameJa to line.last().lineSeq)
        // Hirosegawara is a freight yard with no passenger trains
        assertTrue(line.none { it.nameJa == "広瀬川原駅" })
        // Hanyu, Kumagaya and Yorii are each one item with the lines they meet
        mapOf(
            "羽生駅" to setOf("CHICHIBU_MAIN", "TOBU_SKYTREE"),
            "熊谷駅" to setOf("CHICHIBU_MAIN", "JR_TAKASAKI", "JR_JOETSU_SHINKANSEN", "JR_HOKURIKU_SHINKANSEN"),
            "寄居駅" to setOf("CHICHIBU_MAIN", "JR_HACHIKO", "TOBU_TOJO"),
            "越生駅" to setOf("JR_HACHIKO", "TOBU_OGOSE"),
            "大宮駅" to setOf("JR_KEIHIN_TOHOKU", "JR_SAIKYO", "JR_KAWAGOE", "JR_TAKASAKI", "JR_UTSUNOMIYA", "JR_TOHOKU_SHINKANSEN",
                "JR_JOETSU_SHINKANSEN", "JR_HOKURIKU_SHINKANSEN", "TOBU_URBAN_PARK", "NEW_SHUTTLE"),
        ).forEach { (name, ids) ->
            val rows = rows.filter { it.type == ItemType.EKI_STAMP && it.catalogKey == key(name) }
            assertEquals(name, ids, rows.map { it.lineId }.toSet())
            assertEquals(name, 1, rows.map { Triple(it.nameJa, it.lat, it.lng) }.toSet().size)
        }
    }

    @Test fun omiyaToKamiKumagayaOnLocalLinesChangesToTheChichibuRailwayAtKumagaya() {
        val r = graph.route(key("大宮駅"), key("上熊谷駅"), avoid = RailGraph.SHINKANSENS)!!
        assertEquals(listOf("JR_TAKASAKI", "CHICHIBU_MAIN"), r.map { it.lineId })
        assertEquals(key("熊谷駅"), r[0].stations.last())
        assertEquals(listOf("熊谷駅", "上熊谷駅"), r[1].stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun ikebukuroToSeibuChichibuChangesAtAgano() {
        val r = graph.route(key("池袋駅"), key("西武秩父駅"))!!
        assertEquals(listOf("SEIBU_IKEBUKURO", "SEIBU_CHICHIBU"), r.map { it.lineId })
        assertEquals(listOf("吾野駅", "西吾野駅", "正丸駅", "芦ヶ久保駅", "横瀬駅", "西武秩父駅"), r[1].stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun otemachiIsOneItemOnItsFiveSubwayLines() {
        val rows = rows.filter { it.type == ItemType.EKI_STAMP && it.catalogKey == key("大手町駅") }
        assertEquals(setOf("METRO_MARUNOUCHI", "METRO_TOZAI", "METRO_CHIYODA", "METRO_HANZOMON", "TOEI_MITA"), rows.map { it.lineId }.toSet())
        assertEquals(1, rows.map { Triple(it.nameJa, it.lat, it.lng) }.toSet().size)
        assertEquals(mapOf("METRO_MARUNOUCHI" to 18, "METRO_TOZAI" to 9, "METRO_CHIYODA" to 11, "METRO_HANZOMON" to 8, "TOEI_MITA" to 9),
            rows.associate { it.lineId to it.lineSeq })
    }

    @Test fun asakaToIkebukuroRidesTheTojoLine() {
        // #322: Asaka is on no line the app carried before
        val r = graph.route(key("朝霞駅"), key("池袋駅"))!!
        assertEquals(listOf("TOBU_TOJO"), r.map { it.lineId })
        assertEquals(listOf("朝霞駅", "和光市駅", "成増駅", "下赤塚駅", "東武練馬駅", "上板橋駅", "ときわ台駅", "中板橋駅", "大山駅", "下板橋駅", "北池袋駅", "池袋駅"),
            r.single().stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun ikebukuroToAsakusaChangesAtUeno() {
        val r = graph.route(key("池袋駅"), key("浅草駅"))!!
        assertEquals(listOf("JR_YAMANOTE", "METRO_GINZA"), r.map { it.lineId })
        assertEquals(key("上野駅"), r[0].stations.last())
        assertEquals(listOf("上野駅", "稲荷町駅", "田原町駅", "浅草駅"), r[1].stations.map { it.removePrefix("EKI_STAMP:") })
    }

    @Test fun sameNameStationsApartAreItemsOfTheirOwn() {
        // A station of the same name far from the other is not a transfer: its key names its line
        assertEquals(setOf("METRO_GINZA", "TOEI_ASAKUSA", "TOBU_SKYTREE"), rows.filter { it.catalogKey == key("浅草駅") }.map { it.lineId }.toSet())
        assertEquals(listOf("TSUKUBA_EXPRESS"), rows.filter { it.catalogKey == "EKI_STAMP:浅草駅 (つくばエクスプレス)" }.map { it.lineId })
        assertEquals(listOf("TOEI_MITA"), rows.filter { it.catalogKey == "EKI_STAMP:白山駅 (都営三田線)" }.map { it.lineId })
        assertEquals("新潟県", rows.first { it.catalogKey == key("白山駅") }.prefecture)
        assertEquals(listOf("YURIKAMOME"), rows.filter { it.catalogKey == "EKI_STAMP:青海駅 (ゆりかもめ)" }.map { it.lineId })
        // The Arakawa tram's Waseda stop is not the Tozai Line's Waseda
        assertEquals(listOf("METRO_TOZAI"), rows.filter { it.catalogKey == key("早稲田駅") }.map { it.lineId })
        assertEquals(listOf("TOEI_ARAKAWA"), rows.filter { it.catalogKey == key("早稲田停留場") }.map { it.lineId })
    }

    @Test fun localLinesOnlyLeaveOutTheTokaidoShinkansen() {
        assertEquals(listOf(RailGraph.TOKAIDO_SHINKANSEN), graph.route(key("東京駅"), key("品川駅"))!!.map { it.lineId })
        // The Tokaido and Yokosuka lines tie on local lines: both stop at Shimbashi
        val local = graph.route(key("東京駅"), key("品川駅"), avoid = RailGraph.SHINKANSENS)!!.single()
        assertTrue(local.lineId in setOf("JR_TOKAIDO", "JR_YOKOSUKA"))
        assertEquals(listOf("東京駅", "新橋駅", "品川駅"), local.stations.map { it.removePrefix("EKI_STAMP:") })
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
        // An Ekitag for each line (owner, 2026-12-22: Hokuetsu Express has its own), each found at the station the
        // way the others are: same place as the stamp row
        val tags = rows.filter { it.type == ItemType.EKITAG && it.nameJa == "十日町駅" }
        assertEquals(listOf("JR_IIYAMA", "HOKUETSU_HOKUHOKU"), tags.map { it.lineId })
        tags.forEach { tag ->
            assertEquals(stamp.first().lat, tag.lat)
            assertEquals(stamp.first().lng, tag.lng)
            assertEquals(null, tag.lineSeq)
        }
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
