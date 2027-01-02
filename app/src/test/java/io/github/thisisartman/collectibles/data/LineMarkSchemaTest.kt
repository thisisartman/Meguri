package io.github.thisisartman.collectibles.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Line marks (owner, 2027-01-02, for 0.8.5): one small table, `line_mark`, added to schema 12 while 12 is unreleased
 * (0.8.4 shipped 11). A v11 phone gets it with the rest of 12; a phone on an earlier 0.8.5 test build, already at a 12
 * without it, gets it before Room opens the database ([CollectiblesDb.old12Repair]), so its finds stay and it opens.
 */
class LineMarkSchemaTest {
    private val schemas = "schemas/io.github.thisisartman.collectibles.data.CollectiblesDb"
    private val f12 = File("$schemas/12.json")

    @Test fun theMigrationToV12CreatesTheLineMarkTable() {
        val create = CollectiblesDb.SQL_11_12.single { "`line_mark`" in it }
        assertTrue(create.startsWith("CREATE TABLE IF NOT EXISTS `line_mark`"))
        assertTrue("PRIMARY KEY(`station_key`, `line_id`)" in create)
        // Stamp and Ekitag may be empty (the catalogue's say)
        assertTrue("`stamp` INTEGER," in create && "`ekitag` INTEGER," in create)
    }

    @Test fun theExportedSchemaMatchesTheMigration() {
        org.junit.Assume.assumeTrue("schema not exported yet", f12.isFile)
        val e = entity("line_mark")
        assertEquals(e.getString("createSql").replace("\${TABLE_NAME}", "line_mark"), CollectiblesDb.SQL_11_12.single { "`line_mark`" in it })
    }

    @Test fun existingV11DataComesThroughAndTakesMarks() {
        org.junit.Assume.assumeTrue("schema not exported yet", f12.isFile)
        val c = build(File("$schemas/11.json"))
        c.exec("INSERT INTO item (id, type, catalog_key, name_ja, origin, created_at, updated_at) VALUES ('s1', 'EKI_STAMP', 'EKI_STAMP:上野駅', '上野駅', 'CSV_IMPORT', 1, 1)")
        c.exec("INSERT INTO acquisition (id, item_id, acquired_at, before_app, via, created_at, quantity) VALUES ('f1', 's1', 5, 0, 'MANUAL', 5, 1)")
        c.exec("INSERT INTO line (id, name_ja) VALUES ('METRO_HIBIYA', '東京メトロ日比谷線')")
        c.exec("INSERT INTO line_station (line_id, item_id, seq) VALUES ('METRO_HIBIYA', 's1', 18)")
        CollectiblesDb.SQL_11_12.forEach { c.exec(it) }
        assertEquals("1", c.one("SELECT COUNT(*) FROM acquisition"))
        assertEquals("1", c.one("SELECT COUNT(*) FROM line_station"))
        assertEquals("0", c.one("SELECT COUNT(*) FROM line_mark"))
        c.exec("INSERT INTO line_mark (station_key, line_id, stamp, ekitag, updated_at) VALUES ('EKI_STAMP:上野駅', 'METRO_HIBIYA', 0, NULL, 7)")
        assertEquals("0", c.one("SELECT stamp FROM line_mark"))
        assertEquals(null, c.one("SELECT ekitag FROM line_mark"))
        // One mark per station and line
        assertTrue(runCatching { c.exec("INSERT INTO line_mark (station_key, line_id, updated_at) VALUES ('EKI_STAMP:上野駅', 'METRO_HIBIYA', 8)") }.isFailure)
        // A catalogue reload that drops the line keeps the mark (no foreign key)
        c.exec("DELETE FROM line_station"); c.exec("DELETE FROM line")
        assertEquals("1", c.one("SELECT COUNT(*) FROM line_mark"))
        c.close()
    }

    @Test fun anEarlierTestBuildsV12GetsTheTableAndRoomChecksItAfresh() {
        org.junit.Assume.assumeTrue("schema not exported yet", f12.isFile)
        // A 12 from before line marks: every v12 table but line_mark, with Room's identity table
        val old = build(f12, skip = "line_mark")
        old.exec("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
        old.exec("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'old')")
        old.exec("INSERT INTO item (id, type, catalog_key, name_ja, origin, created_at, updated_at) VALUES ('s1', 'EKI_STAMP', 'EKI_STAMP:上野駅', '上野駅', 'CSV_IMPORT', 1, 1)")
        val repair = CollectiblesDb.old12Repair(12, tables(old))
        assertTrue(repair.isNotEmpty())
        repair.forEach { old.exec(it) }
        val fresh = build(f12)
        // Exactly a fresh 12's tables; Room's identity table goes, so Room checks the tables and writes its own
        assertEquals(tables(fresh), tables(old))
        assertEquals(columns(fresh, "line_mark"), columns(old, "line_mark"))
        assertEquals("1", old.one("SELECT COUNT(*) FROM item"))
        // Nothing to do on a current 12, on 11 (the migration does it), or on a newer schema
        assertEquals(emptyList<String>(), CollectiblesDb.old12Repair(12, tables(old)))
        assertEquals(emptyList<String>(), CollectiblesDb.old12Repair(11, setOf("item")))
        assertEquals(emptyList<String>(), CollectiblesDb.old12Repair(13, setOf("item")))
        old.close(); fresh.close()
    }

    @Test fun addFromABackupBringsTheMarksThisPhoneLacks() {
        val stamp = Item(id = "p1", type = ItemType.EKI_STAMP, catalogKey = "EKI_STAMP:上野駅", nameJa = "上野駅", origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1)
        val mine = LineMark("EKI_STAMP:上野駅", "JR_YAMANOTE", stamp = false, updatedAt = 3)
        val phone = AllRows(listOf(stamp), emptyList(), emptyList(), emptyList(), emptyList(), lineMarks = listOf(mine))
        val theirs = LineMark("EKI_STAMP:上野駅", "JR_YAMANOTE", stamp = true, updatedAt = 9)
        val hibiya = LineMark("EKI_STAMP:上野駅", "METRO_HIBIYA", stamp = false, updatedAt = 4)
        val backup = AllRows(listOf(stamp.copy(id = "b1")), emptyList(), emptyList(), emptyList(), emptyList(), lineMarks = listOf(theirs, hibiya))
        val ops = BackupMerge.plan(phone, backup).resolve(emptyMap(), 10)
        // This phone's own mark stays; the one it lacks comes along
        assertEquals(listOf(hibiya), ops.newLineMarks)
        assertTrue(!ops.isEmpty)
    }

    // --- helpers

    private fun entity(name: String): JSONObject {
        val entities = JSONObject(f12.readText()).getJSONObject("database").getJSONArray("entities")
        return (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == name }
    }

    private fun build(f: File, skip: String? = null): Connection {
        val c = DriverManager.getConnection("jdbc:sqlite::memory:")
        c.exec("PRAGMA foreign_keys = ON")
        val entities = JSONObject(f.readText()).getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            if (table == skip) continue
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

    private fun columns(c: Connection, t: String) = c.rows("PRAGMA table_info(`$t`)", "name", "type", "notnull", "dflt_value", "pk")
}
