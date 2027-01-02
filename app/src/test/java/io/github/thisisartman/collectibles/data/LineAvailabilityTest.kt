package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.ui.LineLabel
import io.github.thisisartman.collectibles.ui.foldLines
import io.github.thisisartman.collectibles.ui.shownLineLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Per-line availability on station pages (owner, 2027-01-02, for 0.8.5): each line shows a stamp mark and an Ekitag
 * mark for what is there for it; a line with neither goes to Hidden lines; your mark wins over the catalogue both ways.
 * Ueno as the catalogue has it: JR East's stamp on 8 JR lines, Tokyo Metro's on Ginza and Hibiya, JR East's Ekitag with
 * no line, Tokyo Metro's Ekitag on the Ginza Line.
 */
class LineAvailabilityTest {
    private fun item(id: String, type: ItemType, key: String?, parent: String? = null, lineName: String? = null, noneHereAt: Long? = null) =
        Item(id = id, type = type, catalogKey = key, nameJa = "上野駅", origin = Origin.CSV_IMPORT, createdAt = 1, updatedAt = 1,
            parentItemId = parent, lineName = lineName, noneHereAt = noneHereAt)

    private fun row(i: Item, found: Int = 0) = ItemRow(i, findCount = found, lastAt = null, photoUri = null)

    private val jrLines = listOf(
        Line("JR_JOETSU_SHINKANSEN", "上越新幹線", "Joetsu Shinkansen", colour = 0xFF008000),
        Line("JR_KEIHIN_TOHOKU", "京浜東北線", "Keihin-Tohoku Line", colour = 0xFF00BFFF),
        Line("JR_UTSUNOMIYA", "宇都宮線", "Utsunomiya Line", colour = 0xFFF68B1E),
        Line("JR_YAMANOTE", "山手線", "Yamanote Line", colour = 0xFFB1CB39),
        Line("JR_JOBAN", "常磐線", "Joban Line", colour = 0xFF00B261),
        Line("JR_TOHOKU_SHINKANSEN", "東北新幹線", "Tohoku Shinkansen", colour = 0xFF008000),
        Line("JR_HOKURIKU_SHINKANSEN", "北陸新幹線", "Hokuriku Shinkansen"),
        Line("JR_TAKASAKI", "高崎線", "Takasaki Line", colour = 0xFFF68B1E),
    )
    private val ginza = Line("METRO_GINZA", "東京メトロ銀座線", "Tokyo Metro Ginza Line", colour = 0xFFFF9500)
    private val hibiya = Line("METRO_HIBIYA", "東京メトロ日比谷線", "Tokyo Metro Hibiya Line", colour = 0xFFB5B5AC)
    private val lines = jrLines + ginza + hibiya

    private val jrStamp = item("s-jr", ItemType.EKI_STAMP, "EKI_STAMP:上野駅")
    private val metroStamp = item("s-metro", ItemType.EKI_STAMP, "EKI_STAMP:上野駅:METRO", parent = "s-jr")
    private val jrTag = item("t-jr", ItemType.EKITAG, "EKITAG:上野駅")
    private val metroTag = item("t-metro", ItemType.EKITAG, "EKITAG:上野駅:METRO", parent = "s-jr", lineName = "東京メトロ銀座線")
    private val stations = jrLines.mapIndexed { i, l -> LineStation(l.id, "s-jr", i) } +
        LineStation(ginza.id, "s-metro", 16) + LineStation(hibiya.id, "s-metro", 18)
    private val ueno = listOf(row(jrStamp), row(metroStamp), row(jrTag), row(metroTag))

    private fun here(things: List<ItemRow> = ueno, marks: List<LineMark> = emptyList()) = LineAvailability.of(lines, things, stations, marks)
    private fun mark(lineId: String, stamp: Boolean?, ekitag: Boolean?, key: String = "EKI_STAMP:上野駅") =
        LineAvailability.marked(null, key, lineId, stamp, ekitag, 5)!!

    @Test fun uenoByTheCatalogueShowsEveryLineWithItsMarks() {
        val h = here()
        jrLines.forEach { assertEquals(it.id, LineHere(stamp = true, ekitag = true), h[it.id]) }
        assertEquals(LineHere(stamp = true, ekitag = true), h[ginza.id])
        // Tokyo Metro's Ekitag is the Ginza Line's, so Hibiya has the stamp only
        assertEquals(LineHere(stamp = true, ekitag = false), h[hibiya.id])
        assertEquals(lines, LineAvailability.visible(lines, h))
        assertTrue(LineAvailability.hidden(lines, h).isEmpty())
    }

    @Test fun aJrTagWithItsPickedLineStillCountsForEveryJrLine() {
        // Collected and given a line (the line ask): the other JR lines keep their Ekitag mark
        val picked = listOf(row(jrStamp), row(metroStamp), row(jrTag.copy(lineName = "山手線"), found = 1), row(metroTag))
        val h = here(picked)
        jrLines.forEach { assertTrue(it.id, h.getValue(it.id).ekitag) }
        assertFalse(h.getValue(hibiya.id).ekitag)
    }

    @Test fun noStampMarkedOnHibiyaHidesItAndAMarkOfHereBringsItBack() {
        val none = here(marks = listOf(mark(hibiya.id, stamp = false, ekitag = null)))
        assertEquals(LineHere(stamp = false, ekitag = false, stampMarked = true), none[hibiya.id])
        assertEquals(listOf(hibiya), LineAvailability.hidden(lines, none))
        assertEquals(lines - hibiya, LineAvailability.visible(lines, none))
        // Here for the stamp, or for an Ekitag the catalogue doesn't list, moves it back
        assertTrue(here(marks = listOf(mark(hibiya.id, stamp = true, ekitag = null)))[hibiya.id]!!.any)
        val tag = here(marks = listOf(mark(hibiya.id, stamp = false, ekitag = true)))
        assertEquals(LineHere(stamp = false, ekitag = true, stampMarked = true, ekitagMarked = true), tag[hibiya.id])
        assertTrue(LineAvailability.hidden(lines, tag).isEmpty())
    }

    @Test fun noStampOnAJrLineKeepsItThroughItsEkitag() {
        val h = here(marks = listOf(mark("JR_YAMANOTE", stamp = false, ekitag = null)))
        assertEquals(LineHere(stamp = false, ekitag = true, stampMarked = true), h["JR_YAMANOTE"])
        assertTrue(LineAvailability.hidden(lines, h).isEmpty())
        // Both marked Not here: hidden
        assertEquals(listOf(jrLines[3]), LineAvailability.hidden(lines, here(marks = listOf(mark("JR_YAMANOTE", false, false)))))
    }

    @Test fun noneHereOnAStampCountsAsNoStampUnlessALineIsMarkedHere() {
        val metroNone = listOf(row(jrStamp), row(metroStamp.copy(noneHereAt = 9)), row(jrTag), row(metroTag))
        val h = here(metroNone)
        assertEquals(LineHere(stamp = false, ekitag = true), h[ginza.id])
        assertEquals(listOf(hibiya), LineAvailability.hidden(lines, h))
        // Your mark wins over None here
        assertTrue(here(metroNone, listOf(mark(hibiya.id, stamp = true, ekitag = null)))[hibiya.id]!!.stamp)
        // Collected after all: the stamp counts again
        assertTrue(here(listOf(row(jrStamp), row(metroStamp.copy(noneHereAt = 9), found = 1), row(jrTag), row(metroTag)))[hibiya.id]!!.stamp)
    }

    @Test fun marksAreKeptPerStationByTheMainStampsKey() {
        assertEquals("EKI_STAMP:上野駅", LineAvailability.stationKey(ueno.map { it.item }))
        // Another station's mark on the same line doesn't count here
        val other = here(marks = listOf(mark(hibiya.id, false, false, key = "EKI_STAMP:日比谷駅")))
        assertTrue(LineAvailability.hidden(lines, other).isEmpty())
        // A station of your own, with no key: its id
        assertEquals("own1", LineAvailability.stationKey(listOf(item("own1", ItemType.EKI_STAMP, null))))
        assertNull(LineAvailability.stationKey(listOf(jrTag)))
    }

    @Test fun settingAndClearingAMark() {
        val m = LineAvailability.marked(null, "k", "L", stamp = false, ekitag = null, now = 3)!!
        assertEquals(LineMark("k", "L", stamp = false, ekitag = null, updatedAt = 3), m)
        assertEquals(LineMark("k", "L", stamp = false, ekitag = true, updatedAt = 4), LineAvailability.marked(m, "k", "L", false, true, 4))
        // Use the catalogue for both: the row goes
        assertNull(LineAvailability.marked(m, "k", "L", null, null, 5))
    }

    @Test fun theFoldCountsOnlyTheLinesShown() {
        val labels = lines.map { LineLabel(it, it.colour) }
        // All 10 by the catalogue: 4 and +6 more
        assertEquals(6, foldLines(shownLineLabels(labels, here()), open = false).more)
        // Hibiya hidden: 4 and +5 more, and Hibiya is not behind the button either
        val h = here(marks = listOf(mark(hibiya.id, false, null)))
        val shown = shownLineLabels(labels, h)
        assertEquals(9, shown.size)
        assertEquals(5, foldLines(shown, open = false).more)
        assertFalse(foldLines(shown, open = true).shown.any { it.line.id == hibiya.id })
        // Six hidden: the 4 left show with no button
        val six = here(marks = (jrLines.take(5) + hibiya).map { mark(it.id, false, false) })
        assertFalse(foldLines(shownLineLabels(labels, six), open = false).folds)
    }

    // Region Pack v2.4 gives JR East's line-less Ekitag row the company as its line name (line_id empty), 27 stations
    private val v24Ja = jrTag.copy(lineName = "JR東日本")
    private val v24En = jrTag.copy(lineName = "JR East")

    @Test fun aV24JrEastTagNamedForTheCompanyCountsForEveryJrLine() {
        for (t in listOf(v24Ja, v24En)) {
            val h = here(listOf(row(jrStamp), row(metroStamp), row(t), row(metroTag)))
            jrLines.forEach { assertEquals(it.id + " " + t.lineName, LineHere(stamp = true, ekitag = true), h[it.id]) }
            assertEquals(LineHere(stamp = true, ekitag = true), h[ginza.id])
            assertEquals(LineHere(stamp = true, ekitag = false), h[hibiya.id])
        }
        // The old packs' blank line name, and no line at all, the same
        for (t in listOf(jrTag.copy(lineName = ""), jrTag.copy(lineName = " "), jrTag)) {
            val h = here(listOf(row(jrStamp), row(metroStamp), row(t), row(metroTag)))
            jrLines.forEach { assertTrue(it.id, h.getValue(it.id).ekitag) }
            assertFalse(h.getValue(hibiya.id).ekitag)
        }
    }

    @Test fun aCompanyNamedTagHasNoLineOfItsOwn() {
        assertNull(LineAvailability.tagLine(v24Ja))
        assertNull(LineAvailability.tagLine(v24En))
        assertNull(LineAvailability.tagLine(jrTag))
        assertNull(LineAvailability.tagLine(jrTag.copy(lineName = " ")))
        assertEquals("山手線", LineAvailability.tagLine(jrTag.copy(lineName = "山手線")))
        assertEquals("東京メトロ銀座線", LineAvailability.tagLine(metroTag))
    }
}
