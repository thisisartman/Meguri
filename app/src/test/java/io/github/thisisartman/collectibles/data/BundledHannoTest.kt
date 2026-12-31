package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Hanno, Higashi-Hanno and Kawagoe in the catalogue that ships in the app (owner, 2026-12-31: Hanno "is not on my
 * application at all", "Seibu line for hanno"; the Ekitag at Higashi-Hanno, Hanno and Kawagoe could not be added).
 */
class BundledHannoTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).map { CatalogRow.from(it).getOrThrow() }
    private val keyed = StationOperators.keys(rows)
    private var n = 0
    private val items = CatalogImportPlan.items(rows, keyed, emptyMap(), 1000L) { "new-${n++}" }
    private val stations = StationOperators.linePlan(rows, keyed) { items[it]?.id }.stations

    @Test fun hannoIsAStationStampOnTheSeibuIkebukuroLine() {
        val hanno = items.getValue("EKI_STAMP:飯能駅")
        assertEquals(ItemType.EKI_STAMP, hanno.type)
        assertEquals("埼玉県", hanno.prefecture)
        assertEquals("飯能市", hanno.municipality)
        assertNotNull(hanno.lat)
        val onLine = stations.filter { it.lineId == "SEIBU_IKEBUKURO" }.sortedBy { it.seq }
        val at = onLine.indexOfFirst { it.itemId == hanno.id }
        assertTrue("Hanno is on the Seibu Ikebukuro Line", at >= 0)
        // Higashi-Hanno's Seibu stamp is the next station along the line
        assertEquals(items.getValue("EKI_STAMP:東飯能駅:SEIBU").id, onLine[at + 1].itemId)
    }

    @Test fun higashiHannoHannoAndKawagoeHaveAnEkitag() {
        mapOf("東飯能駅" to "飯能市", "飯能駅" to "飯能市", "川越駅" to "川越市").forEach { (name, city) ->
            val tag = items["EKITAG:$name"]
            assertNotNull(name, tag)
            assertEquals(name, ItemType.EKITAG, tag!!.type)
            assertEquals(name, city, tag.municipality)
            val stamp = items.getValue("EKI_STAMP:$name")
            assertEquals(name, stamp.lat to stamp.lng, tag.lat to tag.lng)
        }
    }

    @Test fun everyStationRowNamesItsCity() {
        val blank = rows.filter { (it.type == ItemType.EKI_STAMP || it.type == ItemType.EKITAG) && it.municipality.isNullOrBlank() }
        assertEquals(blank.take(10).joinToString { it.nameJa }, 0, blank.size)
    }
}
