package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.EkitagScreen
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Region Pack v2.4 gives JR East's line-less Ekitag row line_name JR東日本 / JR East with an empty line_id, at 27
 * stations (second Poco pass, 2027-01-02). Such a tag is the line-less one everywhere a tag's line is read: its square,
 * and the "Which line?" question once collected, as with the old packs' blank line.
 */
class EkitagCompanyLineTest {
    private fun item(id: String, type: ItemType, key: String?, lineName: String? = null, parent: String? = null) =
        Item(id = id, type = type, catalogKey = key, nameJa = "上野駅", origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1,
            parentItemId = parent, lineName = lineName)

    private fun row(i: Item, found: Int = 0) = ItemRow(i, findCount = found, lastAt = null, photoUri = null)

    private val lines = listOf(Line("JR_YAMANOTE", "山手線", "Yamanote Line"), Line("METRO_GINZA", "東京メトロ銀座線", "Tokyo Metro Ginza Line"))
    private val stamp = item("s-jr", ItemType.EKI_STAMP, "EKI_STAMP:上野駅")
    private val old = item("t-jr", ItemType.EKITAG, "EKITAG:上野駅")
    private val v24Ja = old.copy(lineName = "JR東日本")
    private val v24En = old.copy(lineName = "JR East")
    private val metro = item("t-metro", ItemType.EKITAG, "EKITAG:上野駅:METRO", lineName = "東京メトロ銀座線", parent = "s-jr")

    @Test fun aCompanyNameIsNoLine() {
        assertNull(EkitagScreen.ownLine("JR東日本"))
        assertNull(EkitagScreen.ownLine("JR East"))
        assertNull(EkitagScreen.ownLine(" JR EAST "))
        assertNull(EkitagScreen.ownLine(""))
        assertNull(EkitagScreen.ownLine(null))
        assertEquals("山手線", EkitagScreen.ownLine("山手線"))
        assertEquals("東京メトロ銀座線", EkitagScreen.ownLine("東京メトロ銀座線"))
        // Only JR East has line-less rows: a line named as its company (ゆりかもめ, ニューシャトル) is a line
        assertEquals("ゆりかもめ", EkitagScreen.ownLine("ゆりかもめ"))
        assertEquals("ニューシャトル", EkitagScreen.ownLine("ニューシャトル"))
    }

    @Test fun aCollectedV24TagIsAskedWhichLine() {
        for (t in listOf(old, v24Ja, v24En, old.copy(lineName = ""))) {
            assertTrue(t.lineName.toString(), Places.asksLine(row(t, found = 1), lines))
            assertFalse(Places.asksLine(row(t), lines))
            assertFalse(Places.asksLine(row(t, found = 1), emptyList()))
        }
        // Once a line is picked, no more
        assertFalse(Places.asksLine(row(old.copy(lineName = "山手線"), found = 1), lines))
        assertFalse(Places.asksLine(row(metro, found = 1), lines))
        assertFalse(Places.asksLine(row(stamp, found = 1), lines))
    }

    @Test fun aV24TagHasTheLinelessSquare() {
        // Still to get: its square shows beside the Metro tag's, as the old pack's line-less tag does
        for (t in listOf(old, v24Ja)) {
            assertEquals(listOf("s-jr", "t-jr", "t-metro"), Places.stationThings(listOf(row(stamp), row(t), row(metro))).map { it.item.id })
        }
        // A collected one stands for the line-less tag: a second line-less tag gets no square of its own
        val second = item("t-jr2", ItemType.EKITAG, "EKITAG:上野駅2")
        for (t in listOf(old, v24Ja)) {
            assertEquals(listOf("s-jr", "t-jr"), Places.stationThings(listOf(row(stamp), row(t, found = 1), row(second))).map { it.item.id })
        }
    }
}
