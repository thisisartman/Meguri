package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Groups, sub-categories and an item's line (owner, 2026-12-15, boards 13-17; schema v11). */
class CollectibleGroupsTest {
    private fun cat(id: String, icon: String, group: String? = null, parent: String? = null, at: Long = 1) =
        CollectionType(id, id, color = 1, icon = icon, createdAt = at, groupKey = group, parentType = parent)

    @Test fun builtInCategoriesSitInTheOwnersGroups() {
        val stamps = listOf(ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP, ItemType.GOSHUIN, ItemType.ROADSIDE_STATION)
        stamps.forEach { assertEquals(it.name, CollectibleGroup.STAMPS, CollectibleGroups.of(it)) }
        listOf(ItemType.MANHOLE_CARD, ItemType.DAM_CARD).forEach { assertEquals(CollectibleGroup.CARDS, CollectibleGroups.of(it)) }
        // Ekitag is a digital stamp (owner, 2027-01-02): it sits in Stamps
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(ItemType.EKITAG))
        // Places hold collectibles; a category of your own carries its own group
        assertNull(CollectibleGroups.of(ItemType.PLACE))
        assertNull(CollectibleGroups.of(ItemType.CUSTOM))
        // Every type is answered for, so a new one cannot slip through unplaced
        assertEquals(ItemType.entries.size, ItemType.entries.count { CollectibleGroups.of(it) != null || it in setOf(ItemType.PLACE, ItemType.CUSTOM) })
    }

    @Test fun yourOwnCategoryTakesThePickedGroupElseItsIcon() {
        assertEquals(CollectibleGroup.CARDS, CollectibleGroups.of(cat("ropeway", "collect", group = "cards")))
        assertEquals(CollectibleGroup.OWN, CollectibleGroups.of(cat("pins", "card", group = "nonsense")))
        // Made before groups existed: the icon decides, as the card/stamp split already did
        assertEquals(CollectibleGroup.CARDS, CollectibleGroups.of(cat("a", "manhole")))
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(cat("b", "goshuin")))
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(cat("c", "ekitag")))
        assertEquals(CollectibleGroup.OWN, CollectibleGroups.of(cat("d", "collect")))
        assertEquals(listOf(CollectibleGroup.STAMPS, CollectibleGroup.CARDS, CollectibleGroup.OWN), CollectibleGroup.ORDER)
    }

    // Owner, 2027-01-02: Digital folds into Stamps. A category of your own saved in Digital keeps "digital" in the
    // database and in backups; read back, it sits in Stamps, never in Your own
    @Test fun aCategorySavedInDigitalNowSitsInStamps() {
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroup.ofKey("digital"))
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(cat("tags", "collect", group = "digital")))
        assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.ofItem(ItemType.CUSTOM, cat("tags", "collect", group = "digital")))
        // The stored value is left as it was
        assertEquals("digital", cat("tags", "collect", group = "digital").groupKey)
    }

    @Test fun whatIsCollectedOnThePhone() {
        assertTrue(CollectibleGroups.onPhone(ItemType.EKITAG, null))
        listOf(ItemType.EKI_STAMP, ItemType.GOSHUIN, ItemType.MANHOLE_CARD, ItemType.PLACE, ItemType.CUSTOM).forEach {
            assertTrue(it.name, !CollectibleGroups.onPhone(it, null))
        }
        // Your own: one saved in Digital, and one from before groups with the Ekitag icon (both sat in Digital)
        assertTrue(CollectibleGroups.onPhone(cat("a", "collect", group = "digital")))
        assertTrue(CollectibleGroups.onPhone(cat("b", "ekitag")))
        assertTrue(CollectibleGroups.onPhone(ItemType.CUSTOM, cat("a", "collect", group = "digital")))
        // Paper ones are not, also one made in Stamps with the Ekitag icon: it kept its Open block and Ask at before
        assertTrue(!CollectibleGroups.onPhone(cat("c", "ekitag", group = "stamps")))
        assertTrue(!CollectibleGroups.onPhone(cat("d", "stamp", group = "stamps")))
        assertTrue(!CollectibleGroups.onPhone(cat("e", "ekitag", group = "cards")))
        assertTrue(!CollectibleGroups.onPhone(cat("f", "collect")))
    }

    @Test fun subCategoriesHangUnderABuiltInTypeOrYourOwnCategory() {
        val all = listOf(
            cat("late", "ekitag", parent = "EKITAG", at = 5), cat("early", "ekitag", parent = "EKITAG", at = 2),
            cat("ropeway", "collect", group = "cards"), cat("night", "collect", parent = "ropeway"),
        )
        assertEquals(listOf("early", "late"), CollectibleGroups.subsOf("EKITAG", all).map { it.id })
        assertEquals(listOf("night"), CollectibleGroups.subsOf("ropeway", all).map { it.id })
        assertTrue(CollectibleGroups.subsOf("EKI_STAMP", all).isEmpty())
        assertTrue(CollectibleGroups.isSub(all[0]) && !CollectibleGroups.isSub(all[2]))
    }

    @Test fun ekitagStartsWithTwoSubCategoriesAddedOnce() {
        val first = CollectibleGroups.missingBuiltIns(emptyList(), 100, seeded = false)
        assertEquals(listOf("Limited edition", "Custom design"), first.map { it.name })
        assertTrue(first.all { it.parentType == "EKITAG" })
        // Already there: nothing twice
        assertTrue(CollectibleGroups.missingBuiltIns(first, 200, seeded = false).isEmpty())
        // Removed by you after the first start: not brought back
        assertTrue(CollectibleGroups.missingBuiltIns(emptyList(), 300, seeded = true).isEmpty())
    }

    @Test fun v11AddsFourNullableColumns() {
        assertEquals(10 to 11, CollectiblesDb.MIGRATION_10_11.startVersion to CollectiblesDb.MIGRATION_10_11.endVersion)
        assertEquals(4, CollectiblesDb.SQL_10_11.size)
        assertTrue(CollectiblesDb.SQL_10_11.none { "NOT NULL" in it || "DEFAULT" in it })
        // v12 (item pages) follows it
        assertTrue(CollectiblesDb.MIGRATION_10_11 in CollectiblesDb.MIGRATIONS)
    }

    @Test fun theExportedV11SchemaHasTheColumnsAsTheMigrationAddsThem() {
        val dir = "schemas/io.github.thisisartman.collectibles.data.CollectiblesDb/"
        val f = File(dir + "11.json")
        org.junit.Assume.assumeTrue("schema not exported yet", f.isFile)
        val text = f.readText()
        fun table(name: String) = text.substringAfter("\"tableName\": \"$name\"").substringBefore("\"tableName\"")
        for ((t, col) in listOf("item" to "sub_type_id", "item" to "line_name", "collection_type" to "group_key", "collection_type" to "parent_type")) {
            val field = table(t).substringAfter("\"columnName\": \"$col\"", "").substringBefore("}")
            assertTrue("$t.$col", field.contains("\"affinity\": \"TEXT\""))
            assertTrue("$t.$col nullable", !field.contains("\"notNull\": true"))
            assertTrue(CollectiblesDb.SQL_10_11.any { it.contains("`$t`") && it.contains("`$col` TEXT") })
        }
        assertTrue("`sub_type_id`" !in File(dir + "10.json").readText())
    }

    @Test fun theBackupListsCarryTheNewColumns() {
        val i = Item(id = "i1", type = ItemType.EKITAG, nameJa = "上野", origin = Origin.USER, createdAt = 1, updatedAt = 1, subTypeId = CollectibleGroups.EKITAG_LIMITED, lineName = "Ginza Line")
        val items = CatalogAndBackup.itemsCsv(listOf(i)).trimEnd('\n').split("\n").map { Csv.parse(it).single() }
        assertEquals(CollectibleGroups.EKITAG_LIMITED, items[1][items[0].indexOf("sub_type_id")])
        assertEquals("Ginza Line", items[1][items[0].indexOf("line_name")])
        val cats = CatalogAndBackup.categoriesCsv(listOf(cat("night", "collect", group = "cards", parent = "ropeway")))
            .trimEnd('\n').split("\n").map { Csv.parse(it).single() }
        assertEquals("cards", cats[1][cats[0].indexOf("group_key")])
        assertEquals("ropeway", cats[1][cats[0].indexOf("parent_type")])
    }
}
