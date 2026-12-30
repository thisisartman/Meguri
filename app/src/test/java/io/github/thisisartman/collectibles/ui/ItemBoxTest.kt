package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Acquisition
import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.ui.BoxLine.Collected
import io.github.thisisartman.collectibles.ui.BoxLine.Location
import io.github.thisisartman.collectibles.ui.BoxLine.Tag
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.a001Card
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.all
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.loneCard
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.matsudaiRoadside
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.placeOf
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.row
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.tokamachi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item pages, Task 4.3: the box beside the picture, a few standard lines and icon-only type marks with counts. */
class ItemBoxTest {
    private val iiyama = Line("jr-iiyama", "飯山線", "JR Iiyama Line")
    private val hokuhoku = Line("hokuhoku", "ほくほく線", "Hokuhoku Line")
    private val lines = listOf(iiyama, hokuhoku)
    private val stampLines = mapOf("eki-jr" to listOf(iiyama), "eki-hokuhoku" to listOf(hokuhoku))
    private val finds = emptyList<FindWithPhotos>()

    private fun find(itemId: String, at: Long?, costYen: Int? = null) = FindWithPhotos(
        Acquisition(id = "f-$itemId-$at", itemId = itemId, acquiredAt = at, costYen = costYen, via = io.github.thisisartman.collectibles.data.Via.MANUAL, createdAt = 1), emptyList(),
    )

    private val stampPage get() = pageOf(tokamachi, "eki-hokuhoku")
    private fun goshuin(priceYen: Int?) = pageOf(Place(listOf(row("hakusan", ItemType.GOSHUIN, nameJa = "白山神社", priceYen = priceYen))), null)

    @Test fun aStationStampBox() {
        val box = boxLines(stampPage, finds, lines, stampLines, false)
        assertEquals(listOf(Collected::class, Tag::class, Location::class), box.map { it::class })
        assertEquals("Hokuhoku Line", (box[1] as Tag).text)
        assertEquals(TagIcon.LINE, (box[1] as Tag).icon)
    }
    @Test fun aStationNamesItsLines() =
        assertEquals("JR Iiyama Line, Hokuhoku Line", (boxLines(pageOf(tokamachi, null), finds, lines, stampLines, false).single { it is Tag } as Tag).text)
    @Test fun notCollectedHasNoCollectedLine() = assertTrue(boxLines(pageOf(tokamachi, "tag-tokamachi"), finds, lines, stampLines, false).none { it is Collected })
    @Test fun theCollectedDayIsTheFirstFind() {
        val day = (boxLines(stampPage, listOf(find("eki-hokuhoku", 5_000L), find("eki-hokuhoku", 3_000L)), lines, stampLines, false).first() as Collected).day
        assertEquals(3_000L, day)
        // Without finds loaded, the row's first find
        assertEquals(2_000L, (boxLines(stampPage, finds, lines, stampLines, false).first() as Collected).day)
    }
    @Test fun aGoshuinWithoutPriceLeavesThePriceLineOut() = assertTrue(boxLines(goshuin(priceYen = null), finds, lines, emptyMap(), false).none { it is BoxLine.Price })
    @Test fun aGoshuinWithPriceShowsIt() = assertEquals(500, (boxLines(goshuin(priceYen = 500), finds, lines, emptyMap(), false).single { it is BoxLine.Price } as BoxLine.Price).yen)
    @Test fun aFindsCostIsNotThePrice() = assertTrue(boxLines(goshuin(priceYen = null), listOf(find("hakusan", 1L, costYen = 300)), lines, emptyMap(), false).none { it is BoxLine.Price })
    @Test fun noCityStillGivesALocation() {
        // Hand-added and several Niigata stations have no municipality: the city comes from the address
        val station = row("nocity", ItemType.EKI_STAMP, nameJa = "十日町駅", municipality = null, address = "新潟県十日町市旭町1")
        val loc = boxLines(pageOf(Place(listOf(station)), null), finds, lines, emptyMap(), true).single { it is Location } as Location
        assertEquals("十日町市", loc.city)
        assertEquals("新潟県", loc.prefecture)
    }
    @Test fun withNoPlaceKnownTheLocationIsLeftOut() {
        val spot = row("spot", ItemType.PLACE, prefecture = null)
        assertTrue(boxLines(pageOf(Place(listOf(spot)), null), finds, lines, emptyMap(), true).none { it is Location })
    }
    @Test fun inEnglishTheLocationIsThePrefecture() {
        val loc = boxLines(stampPage, finds, lines, stampLines, false).single { it is Location } as Location
        assertNull(loc.city)
        assertEquals("新潟県", loc.prefecture)
    }
    @Test fun aManholeCardShowsItsSeriesOnTheTagLine() {
        val box = boxLines(pageOf(placeOf(loneCard), null), finds, lines, emptyMap(), true)
        assertTrue(box.none { it is BoxLine.Series })
        val s = boxLines(pageOf(placeOf(matsudaiRoadside), "a001"), finds, lines, emptyMap(), true).single { it is BoxLine.Series } as BoxLine.Series
        assertEquals("第1弾" to "15-210-A001", s.badge to s.code)
    }

    @Test fun tokamachiMarks() {
        val m = typeMarks(pageOf(tokamachi, null))
        assertEquals(listOf("station", "EKI_STAMP", "EKITAG"), m.map { it.key }); assertTrue(m[0].placeKind)
        assertEquals(2 to 0, m[1].collected to m[1].toCollect)
        assertTrue(m[1].showCounts)
        assertTrue(!m[2].showCounts)
    }
    @Test fun aCardAtARoadsideStation() = assertEquals(listOf("roadside", "MANHOLE_CARD"), typeMarks(pageOf(placeOf(matsudaiRoadside, a001Card), "a001")).map { it.key })
    @Test fun aLoneManholeCardHasOnlyItsCircle() = assertEquals(listOf("MANHOLE_CARD"), typeMarks(pageOf(placeOf(loneCard), null)).map { it.key })
    @Test fun aRoadsideStationPageMarksThePlaceThenItsCard() = assertEquals(listOf("roadside", "MANHOLE_CARD"), typeMarks(pageOf(placeOf(matsudaiRoadside), null)).map { it.key })
    @Test fun marksCountWhatTheGridShows() {
        val p = pageOf(tokamachi, null) as PageOf.APlace
        val counted = typeMarks(p).filter { !it.placeKind }.sumOf { it.collected + it.toCollect }
        assertEquals(Places.stationThings(p.place.things).count { !it.noneHere }, counted)
    }
    @Test fun yourOwnCategoriesEachHaveTheirOwnMark() {
        val a = row("c1", ItemType.CUSTOM, lat = 35.0, lng = 135.0, customTypeId = "pins")
        val b = row("c2", ItemType.CUSTOM, lat = 35.0, lng = 135.0, customTypeId = "coins", found = 1)
        val p = Places.placeOf(all + a + b, "c1")!!
        assertEquals(listOf("other", "custom:coins", "custom:pins"), typeMarks(pageOf(p, null)).map { it.key }.let { listOf(it[0]) + it.drop(1).sorted() })
    }


    // Task 5.4: Info's Price row is the listed price, else Unknown with Add price, collected or not; never a find's cost
    @Test fun thePriceRowIsTheListedPrice() {
        val r = row("hakusan", ItemType.GOSHUIN, priceYen = 500)
        assertEquals(PriceRow.Known(500), priceRow(r, finds))
    }

    @Test fun noListedPriceIsUnknownCollectedOrNot() {
        assertEquals(PriceRow.Unknown, priceRow(row("hakusan", ItemType.GOSHUIN), finds))
        assertEquals(PriceRow.Unknown, priceRow(row("hakusan", ItemType.GOSHUIN, found = 1), listOf(find("hakusan", 1L))))
    }

    @Test fun aFindsCostAloneGivesUnknown() =
        assertEquals(PriceRow.Unknown, priceRow(row("hakusan", ItemType.GOSHUIN, found = 1), listOf(find("hakusan", 1L, costYen = 300))))

    @Test fun onlyAGoshuinHasAPriceRow() {
        assertTrue(hasPriceRow(ItemType.GOSHUIN))
        assertFalse(hasPriceRow(ItemType.EKI_STAMP))
        assertFalse(hasPriceRow(ItemType.MANHOLE_CARD))
    }
}
