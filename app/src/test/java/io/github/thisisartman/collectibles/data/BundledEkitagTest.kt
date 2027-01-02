package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Ekitag stations of Saitama, Tokyo and Gunma, and the other operators' tags in Niigata, in the catalogue that
 * ships in the app (2026-12-31, from jeki's releases: tools/trip-catalog/data/ekitag-stations.json). Each operator's
 * tag at a station is its own item, as at Tokamachi.
 */
class BundledEkitagTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).map { CatalogRow.from(it).getOrThrow() }
    private val keyed = StationOperators.keys(rows)
    private var n = 0
    private val items = CatalogImportPlan.items(rows, keyed, emptyMap(), 1000L) { "new-${n++}" }
    private val tags = items.values.filter { it.type == ItemType.EKITAG }

    @Test fun eachPrefectureHasAtLeastTheTagsAdded() {
        val byPref = tags.groupingBy { it.prefecture }.eachCount()
        mapOf("新潟県" to 65, "埼玉県" to 228, "東京都" to 364, "群馬県" to 8).forEach { (pref, count) ->
            assertTrue("$pref has ${byPref[pref]} Ekitags", (byPref[pref] ?: 0) >= count)
        }
    }

    @Test fun knownTagsArePresentWithTheirOperator() {
        listOf(
            "EKITAG:新宿駅", "EKITAG:新宿駅:ODAKYU", "EKITAG:池袋駅", "EKITAG:池袋駅:METRO", "EKITAG:池袋駅:TOBU", "EKITAG:池袋駅:SEIBU",
            "EKITAG:青海駅 (ゆりかもめ)", "EKITAG:羽田空港第3ターミナル駅", "EKITAG:大宮駅:NEW", "EKITAG:鉄道博物館駅", "EKITAG:三峰口駅",
            "EKITAG:高崎駅", "EKITAG:水上駅", "EKITAG:直江津駅", "EKITAG:十日町駅:HOKUETSU", "EKITAG:東飯能駅:SEIBU", "EKITAG:川越駅:TOBU",
        ).forEach { assertNotNull(it, items[it]) }
        assertEquals("東京都", items.getValue("EKITAG:青海駅 (ゆりかもめ)").prefecture)
        assertEquals("新潟県", items.getValue("EKITAG:青海駅").prefecture)
        assertEquals("群馬県", items.getValue("EKITAG:高崎駅").prefecture)
    }

    @Test fun hannoTagIsSeibus() {
        val hanno = rows.single { it.type == ItemType.EKITAG && it.nameJa == "飯能駅" }
        assertEquals("SEIBU_IKEBUKURO", hanno.lineId)
    }

    @Test fun everyTagSitsOnItsStation() {
        tags.filter { it.prefecture in setOf("埼玉県", "東京都", "群馬県") }.forEach { tag ->
            // EKITAG:池袋駅:SEIBU and EKITAG:青海駅 (ゆりかもめ) sit on EKI_STAMP:池袋駅 and EKI_STAMP:青海駅 (ゆりかもめ)
            val station = items.getValue("EKI_STAMP:" + tag.catalogKey!!.removePrefix("EKITAG:").substringBefore(":"))
            assertEquals(tag.catalogKey, station.lat to station.lng, tag.lat to tag.lng)
            assertEquals(tag.catalogKey, station.municipality, tag.municipality)
        }
    }

    @Test fun anotherOperatorsTagPointsToTheStation() {
        val seibu = items.getValue("EKITAG:池袋駅:SEIBU")
        assertEquals(items.getValue("EKI_STAMP:池袋駅").id, seibu.parentItemId)
    }
}
