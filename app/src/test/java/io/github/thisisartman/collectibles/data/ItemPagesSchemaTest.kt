package io.github.thisisartman.collectibles.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Item pages, part 1 (schema v12): where in the building, the hand-out status, the official hand-out text, the listed
 * price (owner, 2026-12-30), a photo's own label, a line's colour, and the card details table. Additions only, so every
 * v11 row and every older backup stays as it was.
 */
class ItemPagesSchemaTest {
    private val schemas = "schemas/io.github.thisisartman.collectibles.data.CollectiblesDb"

    @Test fun v12AddsNullableColumnsAndOneTable() {
        assertEquals(11 to 12, CollectiblesDb.MIGRATION_11_12.startVersion to CollectiblesDb.MIGRATION_11_12.endVersion)
        assertEquals(12, CollectiblesDb.VERSION)
        assertTrue(CollectiblesDb.MIGRATIONS.last() === CollectiblesDb.MIGRATION_11_12)
        val alters = CollectiblesDb.SQL_11_12.filter { it.startsWith("ALTER") }
        assertEquals(7, alters.size)
        assertTrue(alters.none { "NOT NULL" in it || "DEFAULT" in it })
        listOf("building_spot", "handout_status", "handout_since", "official_text", "label").forEach { c -> assertTrue(c, alters.any { "`$c` TEXT" in it }) }
        assertTrue(alters.any { "ALTER TABLE `item` ADD COLUMN `price_yen` INTEGER" in it })
        assertTrue(alters.any { "ALTER TABLE `line` ADD COLUMN `colour` INTEGER" in it })
        assertTrue(CollectiblesDb.SQL_11_12.any { "CREATE TABLE IF NOT EXISTS `item_detail`" in it && "ON DELETE CASCADE" in it })
        assertTrue(CollectiblesDb.SQL_11_12.any { "CREATE INDEX IF NOT EXISTS `index_item_detail_item_id`" in it })
    }

    @Test fun theExportedV12SchemaMatchesTheMigration() {
        val f = File("$schemas/12.json")
        org.junit.Assume.assumeTrue("schema not exported yet", f.isFile)
        val db = JSONObject(f.readText()).getJSONObject("database")
        assertEquals(12, db.getInt("version"))
        val entities = db.getJSONArray("entities")
        val byName = (0 until entities.length()).associate { entities.getJSONObject(it).let { e -> e.getString("tableName") to e } }
        val detail = byName.getValue("item_detail")
        assertEquals(detail.getString("createSql").replace("\${TABLE_NAME}", "item_detail"), CollectiblesDb.SQL_11_12.single { it.startsWith("CREATE TABLE IF NOT EXISTS `item_detail`") })
        val index = detail.getJSONArray("indices").getJSONObject(0).getString("createSql").replace("\${TABLE_NAME}", "item_detail")
        assertEquals(index, CollectiblesDb.SQL_11_12.single { it.startsWith("CREATE INDEX") })
        fun nullable(table: String, column: String) {
            val fields = byName.getValue(table).getJSONArray("fields")
            val field = (0 until fields.length()).map { fields.getJSONObject(it) }.single { it.getString("columnName") == column }
            assertTrue("$table.$column nullable", !field.optBoolean("notNull", false))
        }
        listOf("building_spot", "handout_status", "handout_since", "official_text", "price_yen").forEach { nullable("item", it) }
        nullable("photo", "label"); nullable("line", "colour"); nullable("item_detail", "sure")
    }

    // What an older backup goes through on restore (readBackup opens it with MIGRATIONS): Room refuses the database
    // when any table differs from what it expects, and the backup would read as damaged. So the v11 database, after
    // SQL_11_12, must have exactly the tables, columns, indices and foreign keys of a fresh v12 one.
    @Test fun aV11DatabaseMigratesToExactlyV12() {
        val f12 = File("$schemas/12.json")
        org.junit.Assume.assumeTrue("schema not exported yet", f12.isFile)
        val old = build(File("$schemas/11.json"))
        old.exec("INSERT INTO item (id, type, catalog_key, name_ja, origin, created_at, updated_at) VALUES ('i1', 'MANHOLE_CARD', 'MANHOLE_CARD:15-100-A001', '新潟市 A001', 'CSV_IMPORT', 1, 1)")
        old.exec("INSERT INTO acquisition (id, item_id, acquired_at, before_app, via, created_at, quantity, cost_yen) VALUES ('f1', 'i1', 5, 0, 'MANUAL', 5, 1, 300)")
        old.exec("INSERT INTO photo (id, acquisition_id, content_uri, role, missing, created_at) VALUES ('p1', 'f1', 'app:photos/p1.webp', 'stamp', 0, 9)")
        old.exec("INSERT INTO line (id, name_ja) VALUES ('l1', '飯山線')")
        old.exec("INSERT INTO line_station (line_id, item_id, seq) VALUES ('l1', 'i1', 1)")
        CollectiblesDb.SQL_11_12.forEach { old.exec(it) }
        val fresh = build(f12)
        assertEquals(tables(fresh), tables(old))
        for (t in tables(fresh)) {
            assertEquals("$t columns", columns(fresh, t), columns(old, t))
            assertEquals("$t indices", indices(fresh, t), indices(old, t))
            assertEquals("$t foreign keys", keys(fresh, t), keys(old, t))
        }
        // The rows are as they were; the new fields are empty
        assertEquals("新潟市 A001", old.one("SELECT name_ja FROM item WHERE id = 'i1'"))
        listOf("building_spot", "handout_status", "handout_since", "official_text", "price_yen").forEach { assertNull(it, old.one("SELECT $it FROM item WHERE id = 'i1'")) }
        assertEquals("300", old.one("SELECT cost_yen FROM acquisition WHERE id = 'f1'"))
        assertNull(old.one("SELECT label FROM photo WHERE id = 'p1'"))
        assertNull(old.one("SELECT colour FROM line WHERE id = 'l1'"))
        assertEquals("0", old.one("SELECT COUNT(*) FROM item_detail"))
        // A detail goes with its item (the key cascades); a detail for no item is refused
        old.exec("INSERT INTO item_detail (id, item_id, label_key, value, source, seq) VALUES ('d1', 'i1', 'lot', '003', 'card', 0)")
        assertTrue(runCatching { old.exec("INSERT INTO item_detail (id, item_id, label_key, value, source, seq) VALUES ('d2', 'nope', 'lot', '1', 'card', 0)") }.isFailure)
        old.exec("DELETE FROM line_station"); old.exec("DELETE FROM photo"); old.exec("DELETE FROM acquisition"); old.exec("DELETE FROM item")
        assertEquals("0", old.one("SELECT COUNT(*) FROM item_detail"))
        old.close(); fresh.close()
    }

    @Test fun aReloadKeepsWhatIsYours() {
        val mine = row().toItem(null, "i1", 1).copy(buildingSpot = "改札横", priceYen = 500, handoutStatus = "suspended", handoutSince = "2026-11-07")
        // A pack without sources (it has availability) is the catalogue's whole say on the status, as on notes
        val after = row(mapOf("availability" to "confirmed")).toItem(mine, "x", 2)
        assertEquals("改札横", after.buildingSpot)
        assertEquals(500, after.priceYen)
        assertNull(after.handoutStatus)
        assertNull(after.handoutSince)
        // An older pack (no availability, no new columns) leaves everything as it was
        val older = row().toItem(mine, "x", 2)
        assertEquals("suspended", older.handoutStatus)
        assertEquals("2026-11-07", older.handoutSince)
        // A pack that gives a value sets it
        val given = row(mapOf("building_spot" to "ボックス内", "price_yen" to "300", "handout_status" to "ended", "handout_since" to "2026-12-01", "official_text" to "配布終了")).toItem(mine, "x", 2)
        assertEquals("ボックス内", given.buildingSpot)
        assertEquals(300, given.priceYen)
        assertEquals("ended", given.handoutStatus)
        assertEquals("2026-12-01", given.handoutSince)
        assertEquals("配布終了", given.officialText)
    }

    @Test fun oddValuesInTheNewColumnsAreLeftOut() {
        // Only the two statuses Meguri knows, a real day and a whole number of yen: anything else leaves the field empty
        val r = row(mapOf("handout_status" to "maybe", "handout_since" to "soon", "price_yen" to "five hundred")).toItem(null, "i1", 1)
        assertNull(r.handoutStatus); assertNull(r.handoutSince); assertNull(r.priceYen)
        // The row itself still loads
        assertEquals("15-100-A001", r.code)
    }

    @Test fun aStatusChangeCountsAsAChange() {
        val item = row().toItem(null, "i1", 1)
        assertTrue(catalogRowChanges(item, item.copy(handoutStatus = "ended")))
        assertTrue(catalogRowChanges(item, item.copy(priceYen = 300)))
    }

    @Test fun aLineColourComesFromThePack() {
        assertEquals(0xFF00A0DE, CatalogRow.lineColour("#00A0DE"))
        assertEquals(0xFF00A0DE, CatalogRow.lineColour("00a0de"))
        assertNull(CatalogRow.lineColour("blue"))
        assertNull(CatalogRow.lineColour(null))
        val r = row(mapOf("line_id" to "l1", "line_name_ja" to "飯山線", "line_seq" to "3", "line_colour" to "#E85298"))
        assertEquals(0xFFE85298, r.lineColour)
    }

    // --- helpers

    private fun row(extra: Map<String, String> = emptyMap()) =
        CatalogRow.from(mapOf("type" to "MANHOLE_CARD", "name_ja" to "新潟市 A001", "code" to "15-100-A001", "lat" to "37.92", "lng" to "139.05") + extra).getOrThrow()

    private fun build(f: File): Connection {
        val c = DriverManager.getConnection("jdbc:sqlite::memory:")
        c.exec("PRAGMA foreign_keys = ON")
        val db = JSONObject(f.readText()).getJSONObject("database")
        val entities = db.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            c.exec(e.getString("createSql").replace("\${TABLE_NAME}", table))
            val idx = e.optJSONArray("indices") ?: continue
            for (j in 0 until idx.length()) c.exec(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
        }
        return c
    }

    private fun Connection.exec(sql: String) { createStatement().use { it.execute(sql) } }

    private fun Connection.one(sql: String): String? = createStatement().use { st -> st.executeQuery(sql).use { if (it.next()) it.getString(1) else "no row" } }

    private fun Connection.rows(sql: String, vararg cols: String): Set<List<String?>> =
        createStatement().use { st -> st.executeQuery(sql).use { r -> buildSet { while (r.next()) add(cols.map { r.getString(it) }) } } }

    private fun tables(c: Connection) = c.rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'", "name").map { it[0]!! }.toSet()

    // By name, not position: ALTER TABLE adds a column at the end, and Room matches columns by name
    private fun columns(c: Connection, t: String) = c.rows("PRAGMA table_info(`$t`)", "name", "type", "notnull", "dflt_value", "pk")

    private fun indices(c: Connection, t: String): Set<List<String?>> =
        c.rows("PRAGMA index_list(`$t`)", "name", "unique").filter { !it[0]!!.startsWith("sqlite_autoindex") }.map { i ->
            i + c.rows("PRAGMA index_info(`${i[0]}`)", "seqno", "name").sortedBy { it[0]!!.toInt() }.map { it[1] }
        }.toSet()

    private fun keys(c: Connection, t: String) = c.rows("PRAGMA foreign_key_list(`$t`)", "table", "from", "to", "on_update", "on_delete")
}
