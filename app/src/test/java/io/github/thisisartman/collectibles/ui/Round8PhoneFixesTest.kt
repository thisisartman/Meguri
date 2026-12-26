package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.AddPhotos
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Round 8 on the phone (Poco, 2026-12-22): Nearby search, the Matsudai Station page and Add photos. */
class Round8PhoneFixesTest {
    private fun row(id: String, type: ItemType, ja: String, finds: Int = 0, line: String? = null) = ItemRow(
        Item(id = id, type = type, nameJa = ja, origin = Origin.CSV_IMPORT, lat = 37.132214, lng = 138.613731, lineName = line, createdAt = 1, updatedAt = 1),
        findCount = finds, lastAt = null, photoUri = null,
    )

    // Matsudai Station's stamp and Ekitag, the roadside station around it and a card handed out there, at one spot
    private val matsudai = listOf(
        row("stamp", ItemType.EKI_STAMP, "まつだい駅", finds = 1),
        row("tag", ItemType.EKITAG, "まつだい駅", finds = 1),
        row("tag2", ItemType.EKITAG, "まつだい駅"),
        row("furusato", ItemType.ROADSIDE_STATION, "道の駅 まつだいふるさと会館"),
    )

    @Test fun `a search result opens the tapped thing, the place's own thing too`() {
        val place = Places.placeOf(matsudai, "stamp")!!
        assertEquals("stamp", place.anchor.item.id)
        Places.FindFocus.ask("stamp", anchorToo = true)
        val ask = Places.FindFocus.takeAsk("stamp")!!
        assertEquals("stamp", Places.focusOnOpen(place, "stamp", ask.anchorToo))
        assertEquals("furusato", Places.focusOnOpen(place, "furusato", anchorToo = true))
        // Taken once
        assertNull(Places.FindFocus.takeAsk("stamp"))
        // A find row (Timeline) still opens no card for the place's own thing
        Places.FindFocus.ask("stamp")
        assertFalse(Places.FindFocus.takeAsk("stamp")!!.anchorToo)
        assertNull(Places.focusOnOpen(place, "stamp"))
    }

    @Test fun `a station page counts the things it has squares for`() {
        val things = Places.stationThings(matsudai)
        // The stamp, the Ekitag you have (the second, not collected and of no line, has no square) and the roadside station
        assertEquals(listOf("stamp", "tag", "furusato"), things.map { it.item.id })
        assertEquals(2, things.count { it.collected })
        assertEquals(3, things.size)
    }

    @Test fun `a station with no Ekitag collected still shows one`() {
        val things = Places.stationThings(listOf(row("s", ItemType.EKI_STAMP, "十日町駅"), row("t1", ItemType.EKITAG, "十日町駅"), row("t2", ItemType.EKITAG, "十日町駅")))
        assertEquals(listOf("s", "t1"), things.map { it.item.id })
        // One per line where the catalogue has a tag for each line
        val byLine = Places.stationThings(listOf(row("t1", ItemType.EKITAG, "十日町駅", line = "飯山線"), row("t2", ItemType.EKITAG, "十日町駅", line = "ほくほく線")))
        assertEquals(listOf("t1", "t2"), byLine.map { it.item.id })
    }

    // "Taken 0 min from your … photo" told nothing; since the 0.8.4 rework the row asks "Same visit as …?" instead
    @Test fun `a photo near in time asks whether it is the same visit`() {
        val c = AddPhotos.Cand("a001", "十日町市 A001", null, AddPhotos.Why.NEAR)
        val p = AddPhotos.P("u", io.github.thisisartman.collectibles.data.SharedPhoto("u"), false, null, null, listOf(c), null, "other", null,
            AddPhotos.Problem.UNSURE, near = AddPhotos.Near("a001", null, 0, "十日町市 A001", "a001"))
        assertEquals(AddPhotos.Line.SameVisit(c), AddPhotos.needsLine(p))
        assertEquals(AddPhotos.Line.Away(30), AddPhotos.needsLine(p.copy(near = AddPhotos.Near("a001", 30))))
    }
}
