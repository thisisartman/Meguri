package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineStation
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Bulk add (0.8.5, owner 2026-12-30): the whole catalogue as tile pages by group, a search over them, one day for all. */
class BulkAddTest {
    private fun row(
        id: String, type: ItemType, name: String, pref: String? = null, code: String? = null,
        origin: Origin = Origin.CSV_IMPORT, custom: String? = null, collected: Boolean = false, town: String? = null,
    ) = ItemRow(
        Item(
            id = id, type = type, nameJa = name, nameRomaji = name, code = code, prefecture = pref, municipality = town,
            origin = origin, customTypeId = custom, createdAt = 1, updatedAt = 1,
        ),
        findCount = if (collected) 1 else 0, lastAt = if (collected) 1L else null, photoUri = null,
    )

    private val labels = CheckGroups.Labels(
        manhole = "Manhole cards", eki = "Station stamps", goshuin = "Goshuin", dam = "Dam cards", museum = "Museum stamps",
        roadside = "Roadside stations", placeCard = "Place cards", ferry = "Ferry stamps", otherStations = "Other stations", custom = "Your own",
    )

    private val rows = listOf(
        row("m-tokyo", ItemType.MANHOLE_CARD, "Minato-ku A001", pref = "東京都", code = "A001"),
        row("m-niigata-b", ItemType.MANHOLE_CARD, "Tokamachi-shi C001", pref = "新潟県", code = "C001", town = "Tokamachi-shi"),
        row("m-niigata-a", ItemType.MANHOLE_CARD, "Agano-shi A001", pref = "新潟県", code = "A001", town = "Agano-shi"),
        row("e-1", ItemType.EKI_STAMP, "Tokamachi Station"),
        row("e-2", ItemType.EKITAG, "Echigo-Yuzawa Station"),
        row("e-loose", ItemType.EKI_STAMP, "Kawagoe Station"),
        row("dam", ItemType.DAM_CARD, "Miyanaka Dam"),
        row("mine", ItemType.GOSHUIN, "A shrine I added", origin = Origin.USER),
        row("own", ItemType.CUSTOM, "Pin badge", origin = Origin.USER, custom = "badges"),
    )
    private val lines = listOf(Line("hokuhoku", "北越急行ほくほく線", "Hokuhoku Line"))
    private val stations = listOf(LineStation("hokuhoku", "e-2", 2), LineStation("hokuhoku", "e-1", 1))

    private fun build(only: Set<String>? = null) =
        CheckGroups.build(rows, lines, stations, only, ja = false, labels = labels, customName = { if (it == "badges") "Badges" else null })

    @Test fun `the whole catalogue is grouped, cards by prefecture in Japan's order, stations by line`() {
        val groups = build()
        assertEquals(
            listOf("Manhole cards, Tokyo", "Manhole cards, Niigata", "Station stamps, Hokuhoku Line", "Station stamps, Other stations", "Dam cards", "Badges"),
            groups.map { it.title },
        )
        // Cards by code, a line's stations in their order along it
        assertEquals(listOf("m-niigata-a", "m-niigata-b"), groups[1].rows.map { it.item.id })
        assertEquals(listOf("e-1", "e-2"), groups[2].rows.map { it.item.id })
    }

    @Test fun `things you added yourself have their find already, except your own categories`() {
        val ids = build().flatMap { g -> g.rows.map { it.item.id } }
        assertTrue("mine" !in ids)
        assertTrue("own" in ids)
    }

    @Test fun `Already went keeps to the route's things`() {
        assertEquals(listOf("Station stamps, Hokuhoku Line"), build(only = setOf("e-1", "e-2")).map { it.title })
    }

    @Test fun `no search shows every group`() {
        val groups = build()
        assertEquals(groups, CheckGroups.filter(groups, ""))
        assertEquals(groups, CheckGroups.filter(groups, "   "))
    }

    @Test fun `a search keeps the tiles that match and drops groups with none`() {
        val found = CheckGroups.filter(build(), "Tokamachi")
        assertEquals(listOf("Manhole cards, Niigata", "Station stamps, Hokuhoku Line"), found.map { it.title })
        assertEquals(listOf("m-niigata-b"), found[0].rows.map { it.item.id })
        assertEquals(listOf("e-1"), found[1].rows.map { it.item.id })
    }

    @Test fun `a search for a place or a group's name keeps that whole group`() {
        val found = CheckGroups.filter(build(), "Niigata")
        assertEquals(listOf("Manhole cards, Niigata"), found.map { it.title })
        assertEquals(2, found[0].rows.size)
    }

    @Test fun `the date button says Today, or the day picked`() {
        val tz = TimeZone.getTimeZone("Asia/Tokyo")
        fun at(y: Int, m: Int, d: Int, h: Int) = Calendar.getInstance(tz).apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis
        val now = at(2026, 12, 30, 9)
        assertEquals("Today", CheckGroups.dayLabel(at(2026, 12, 30, 12), now, "Today", tz) { "date" })
        assertEquals("3 Mar 2024", CheckGroups.dayLabel(at(2024, 3, 3, 12), now, "Today", tz) { "3 Mar 2024" })
        assertEquals("date", CheckGroups.dayLabel(at(2026, 12, 29, 12), now, "Today", tz) { "date" })
    }
}
