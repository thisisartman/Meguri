package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A station with JR East's Ekitag (a row without a line) and another railway's (a row with one), as at Ueno and Omiya
 * in the 2027-01 packs: after a pack import and the start-up pass over the app's own catalogue, each Ekitag still
 * shows its own row's date and line. The pass used to key the other railway's row alone, so it took the station's own
 * key and wrote its date and line onto JR East's Ekitag (phone check, 2027-01-02).
 */
class EkitagRowsImportTest {
    private var n = 0
    private val header = listOf("type", "name_ja", "name_romaji", "prefecture", "lat", "lng", "notes", "line_id", "line_name_ja")

    private fun row(type: ItemType, line: String?, lineName: String?, notes: String?, vararg extra: Pair<String, String>) =
        header.zip(listOf(type.name, "架空駅", "Kaku Station", "東京都", "35.7", "139.7", notes ?: "", line ?: "", lineName ?: "")).toMap() + extra

    private val stamp = row(ItemType.EKI_STAMP, null, null, null)
    private val jrPack = row(ItemType.EKITAG, null, null, "Ekitag since 2023-09-01 (JR East).", "availability" to "confirmed")
    private val otherPack = row(ItemType.EKITAG, "KAKU_MAIN", "架空本線", "Ekitag since 2025-08-01 (Kaku Railway).", "availability" to "confirmed")
    private val jrApp = row(ItemType.EKITAG, null, null, "Ekitag since 2023-09-01 (JR East). Map data.", "source_url" to "https://example.org/jr")
    private val otherApp = row(ItemType.EKITAG, "KAKU_MAIN", "架空本線", "Ekitag since 2025-08-01 (Kaku Railway). Map data.", "source_url" to "https://example.org/kaku")

    /** One import as [CatalogAndBackup] does it: keys over the whole file, then the items, only [only] written. */
    private fun import(db: MutableMap<String?, Item>, maps: List<Map<String, String>>, only: Set<String>? = null) {
        val rows = maps.map { CatalogRow.from(it).getOrThrow() }
        db += CatalogImportPlan.items(rows, StationOperators.keys(rows), db, 1L, only) { "id${n++}" }
    }

    private fun startPass(db: MutableMap<String?, Item>) {
        val pass = StationOperators.tagPass(listOf(stamp, jrApp, otherApp), db::containsKey)
        if (pass.rows.isNotEmpty()) import(db, pass.rows, pass.keys)
    }

    @Test fun jrEastsEkitagKeepsItsOwnRowAfterTheStartUpPass() {
        val db = LinkedHashMap<String?, Item>()
        import(db, listOf(stamp))
        import(db, listOf(jrPack, otherPack))
        startPass(db)
        val jr = db.getValue("EKITAG:架空駅")
        assertEquals("Ekitag since 2023-09-01 (JR East).", jr.notes)
        assertNull(jr.lineName)
        assertNull(jr.sourceUrl)
    }

    @Test fun theOtherRailwaysEkitagKeepsThePacksRow() {
        val db = LinkedHashMap<String?, Item>()
        import(db, listOf(stamp))
        import(db, listOf(jrPack, otherPack))
        startPass(db)
        val other = db.getValue("EKITAG:架空駅:KAKU")
        assertEquals("Ekitag since 2025-08-01 (Kaku Railway).", other.notes)
        assertEquals("架空本線", other.lineName)
        assertEquals(db.getValue("EKI_STAMP:架空駅").id, other.parentItemId)
    }

    @Test fun thePassStillAddsAnEkitagThePhoneLacks() {
        // A phone with only JR East's tag: the pass adds the other railway's, under its own key, pointing to the station
        val db = LinkedHashMap<String?, Item>()
        import(db, listOf(stamp))
        import(db, listOf(jrPack))
        startPass(db)
        assertEquals("Ekitag since 2023-09-01 (JR East).", db.getValue("EKITAG:架空駅").notes)
        val other = db.getValue("EKITAG:架空駅:KAKU")
        assertEquals("架空本線", other.lineName)
        assertEquals(db.getValue("EKI_STAMP:架空駅").id, other.parentItemId)
    }

    @Test fun thePassLeavesStationsThePhoneDoesNotHave() {
        val db = LinkedHashMap<String?, Item>()
        startPass(db)
        assertFalse(db.keys.any { it?.startsWith("EKITAG:") == true })
    }
}
