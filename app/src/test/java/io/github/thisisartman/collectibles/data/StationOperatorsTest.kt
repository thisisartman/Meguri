package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A station with several operators (owner, 2026-12-22): a stamp per operator and an Ekitag per line, at Tokamachi. */
class StationOperatorsTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).map { CatalogRow.from(it).getOrThrow() }
    private val keyed = StationOperators.keys(rows)
    private var n = 0
    private fun plan(existing: Map<String?, Item> = emptyMap()) = CatalogImportPlan.items(rows, keyed, existing, 1000L) { "new-${n++}" }

    @Test fun operatorIsTheLineIdsFirstPart() {
        assertEquals("JR", StationOperators.operatorOf("JR_IIYAMA"))
        assertEquals("HOKUETSU", StationOperators.operatorOf("HOKUETSU_HOKUHOKU"))
        assertEquals("YURIKAMOME", StationOperators.operatorOf("YURIKAMOME"))
    }

    @Test fun tokamachiGivesAStampForEachOperator() {
        val items = plan()
        val stamps = items.values.filter { it.type == ItemType.EKI_STAMP && it.nameJa == "十日町駅" }
        assertEquals(setOf("EKI_STAMP:十日町駅", "EKI_STAMP:十日町駅:HOKUETSU"), stamps.map { it.catalogKey }.toSet())
        val main = items.getValue("EKI_STAMP:十日町駅")
        assertNull(main.parentItemId)
        assertEquals(main.id, items.getValue("EKI_STAMP:十日町駅:HOKUETSU").parentItemId)
    }

    @Test fun tokamachiGivesAnEkitagForEachLine() {
        val items = plan()
        val jr = items.getValue("EKITAG:十日町駅")
        val hk = items.getValue("EKITAG:十日町駅:HOKUETSU")
        assertEquals("飯山線", jr.lineName)
        assertEquals("ほくほく線", hk.lineName)
        assertEquals(items.getValue("EKI_STAMP:十日町駅").id, hk.parentItemId)
    }

    @Test fun eachLinePointsToItsOperatorsStamp() {
        val items = plan()
        val p = StationOperators.linePlan(rows, keyed) { items[it]?.id }
        val main = items.getValue("EKI_STAMP:十日町駅").id
        val hk = items.getValue("EKI_STAMP:十日町駅:HOKUETSU").id
        assertTrue(p.stations.any { it.lineId == "JR_IIYAMA" && it.itemId == main })
        assertTrue(p.stations.any { it.lineId == "HOKUETSU_HOKUHOKU" && it.itemId == hk })
        assertTrue(p.stations.none { it.lineId == "HOKUETSU_HOKUHOKU" && it.itemId == main })
        // The row the old import wrote, Hokuhoku on the JR item, is taken away
        assertTrue("HOKUETSU_HOKUHOKU" to main in p.stale)
    }

    @Test fun trainsStillChangeAtTokamachi() {
        val items = plan()
        val p = StationOperators.linePlan(rows, keyed) { items[it]?.id }
        val graph = RailGraph.from(p.stations, RailGraph.stationsOf(items.values.toList()))
        val from = items.getValue("EKI_STAMP:土市駅").id
        val to = items.getValue("EKI_STAMP:まつだい駅").id
        val route = graph.route(from, to)
        assertNotNull(route)
        assertEquals(listOf("JR_IIYAMA", "HOKUETSU_HOKUHOKU"), route!!.map { it.lineId })
        assertEquals(items.getValue("EKI_STAMP:十日町駅").id, route[0].stations.last())
    }

    @Test fun anItemCollectedBeforeKeepsItsIdAndFinds() {
        // The item from the old import, with a find on it: same key, same id after the new import
        val old = Item(id = "old-tokamachi", type = ItemType.EKI_STAMP, catalogKey = "EKI_STAMP:十日町駅", nameJa = "十日町駅", origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1)
        val items = plan(mapOf(old.catalogKey to old))
        assertEquals("old-tokamachi", items.getValue("EKI_STAMP:十日町駅").id)
        assertEquals(1L, items.getValue("EKI_STAMP:十日町駅").createdAt)
        assertEquals("old-tokamachi", items.getValue("EKI_STAMP:十日町駅:HOKUETSU").parentItemId)
        assertNotEquals("old-tokamachi", items.getValue("EKI_STAMP:十日町駅:HOKUETSU").id)
    }

    @Test fun aStationOfOneOperatorStaysOneItem() {
        // Urasa: Joetsu Line and Joetsu Shinkansen, both JR
        val items = plan()
        assertEquals(1, items.values.count { it.type == ItemType.EKI_STAMP && it.nameJa == "浦佐駅" })
        assertEquals(1, items.values.count { it.type == ItemType.EKITAG && it.nameJa == "浦佐駅" })
        assertNull(items.getValue("EKITAG:浦佐駅").lineName)
    }

    @Test fun withoutJrTheOperatorWithMostLinesKeepsTheKey() {
        // Otemachi: four Tokyo Metro lines and the Toei Mita Line
        val items = plan()
        val main = items.getValue("EKI_STAMP:大手町駅")
        val toei = items.getValue("EKI_STAMP:大手町駅:TOEI")
        assertEquals(main.id, toei.parentItemId)
        assertTrue(items.keys.none { it == "EKI_STAMP:大手町駅:METRO" })
    }

    @Test fun aPackUpdateKeepsTheOtherOperatorsStamp() {
        val items = plan()
        val hk = items.getValue("EKI_STAMP:十日町駅:HOKUETSU")
        val p = StationOperators.linePlan(rows, keyed) { items[it]?.id }
        val prune = PackPrune.plan(listOf(hk.id to hk.catalogKey), emptyList(), keyed.map { it.key }.toSet(), p.stations.map { it.lineId to it.itemId }.toSet(), complete = true)
        assertTrue(prune.itemIds.isEmpty())
    }

    @Test fun stationsAlreadyOnThePhoneSplitAsTheImportWould() {
        // The phone before the update: one Tokamachi item on both lines (a pack, or a restored backup)
        val old = Item(id = "old", type = ItemType.EKI_STAMP, catalogKey = "EKI_STAMP:十日町駅", nameJa = "十日町駅", lat = 37.1, lng = 138.7, origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1)
        val ls = listOf(LineStation("JR_IIYAMA", "old", 26), LineStation("HOKUETSU_HOKUHOKU", "old", 5))
        val s = StationOperators.splitExisting(listOf(old), ls, 1000L) { "child" }
        val child = s.items.single()
        assertEquals("EKI_STAMP:十日町駅:HOKUETSU", child.catalogKey)
        assertEquals("old", child.parentItemId)
        assertEquals(listOf(LineStation("HOKUETSU_HOKUHOKU", "child", 5)), s.add)
        assertEquals(listOf("HOKUETSU_HOKUHOKU" to "old"), s.remove)
        // Done again with the child there: nothing new
        val again = StationOperators.splitExisting(listOf(old, child), s.add + LineStation("JR_IIYAMA", "old", 26), 2000L) { "x" }
        assertTrue(again.items.isEmpty() && again.add.isEmpty())
        // The import then finds the same items by key
        val items = plan(mapOf(old.catalogKey to old, child.catalogKey to child))
        assertEquals("child", items.getValue("EKI_STAMP:十日町駅:HOKUETSU").id)
    }

    @Test fun aKeyGivenInTheFileIsNeverSplit() {
        val r = listOf(
            CatalogRow.from(mapOf("type" to "EKI_STAMP", "catalog_key" to "X:1", "name_ja" to "某駅", "line_id" to "JR_A", "line_seq" to "1")).getOrThrow(),
            CatalogRow.from(mapOf("type" to "EKI_STAMP", "catalog_key" to "X:1", "name_ja" to "某駅", "line_id" to "TOBU_B", "line_seq" to "1")).getOrThrow(),
        )
        assertEquals(listOf("X:1", "X:1"), StationOperators.keys(r).map { it.key })
    }
}
