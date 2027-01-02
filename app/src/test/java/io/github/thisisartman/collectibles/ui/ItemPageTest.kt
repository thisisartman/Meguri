package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.ui.BarAction.ADD_PHOTO
import io.github.thisisartman.collectibles.ui.BarAction.CALL
import io.github.thisisartman.collectibles.ui.BarAction.COLLECT
import io.github.thisisartman.collectibles.ui.BarAction.REPORT
import io.github.thisisartman.collectibles.ui.BarAction.SHARE
import io.github.thisisartman.collectibles.ui.Tab.COLLECTIBLES
import io.github.thisisartman.collectibles.ui.Tab.INFO
import io.github.thisisartman.collectibles.ui.Tab.PHOTOS
import io.github.thisisartman.collectibles.ui.TopLayout.EMPTY
import io.github.thisisartman.collectibles.ui.TopLayout.SIDE
import io.github.thisisartman.collectibles.ui.TopLayout.WIDE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item pages, Phase 4 (plan 2026-12-21, owner's answers 2026-12-26 and 2026-12-30): one page for every place and collectible. */
class ItemPageTest {
    companion object {
        fun row(
            id: String, type: ItemType, lat: Double? = 37.1332, lng: Double? = 138.7613, found: Int = 0, nameJa: String = id,
            municipality: String? = null, prefecture: String? = "新潟県", address: String? = null, priceYen: Int? = null,
            series: String? = null, code: String? = null, phone: String? = null, firstAt: Long? = null, customTypeId: String? = null,
        ) = ItemRow(
            Item(
                id = id, type = type, nameJa = nameJa, origin = Origin.CSV_IMPORT, lat = lat, lng = lng, createdAt = 1, updatedAt = 1,
                municipality = municipality, prefecture = prefecture, address = address, priceYen = priceYen, series = series, code = code,
                placePhone = phone, customTypeId = customTypeId,
            ),
            findCount = found, lastAt = firstAt, photoUri = null, firstAt = firstAt,
        )

        // Tokamachi Station: the JR stamp, the Hokuhoku stamp and an Ekitag, all at the station's spot
        val tokamachiRows = listOf(
            row("eki-jr", ItemType.EKI_STAMP, found = 1, nameJa = "十日町駅", municipality = "十日町市", firstAt = 1_000L),
            row("eki-hokuhoku", ItemType.EKI_STAMP, found = 1, nameJa = "十日町駅", municipality = "十日町市", firstAt = 2_000L),
            row("tag-tokamachi", ItemType.EKITAG, nameJa = "十日町駅"),
        )
        // Matsudai: a roadside station with Tokamachi's card A001 handed out there, away from any station
        val matsudaiRoadside = row("furusato", ItemType.ROADSIDE_STATION, lat = 37.1400, lng = 138.6200, nameJa = "道の駅 まつだいふるさと会館")
        val a001Card = row("a001", ItemType.MANHOLE_CARD, lat = 37.1400, lng = 138.6200, nameJa = "十日町市 A001", code = "15-210-A001", series = "第1弾")
        val loneCard = row("b002", ItemType.MANHOLE_CARD, lat = 37.5000, lng = 138.9000, nameJa = "長岡市 B002", code = "15-202-B002")
        val kurosuTenStamp = row("kurosu", ItemType.ROADSIDE_STATION, lat = 36.9000, lng = 139.9000, nameJa = "道の駅 くろす")
        val all = tokamachiRows + listOf(matsudaiRoadside, a001Card, loneCard, kurosuTenStamp)

        fun placeOf(vararg r: ItemRow): Place = Places.placeOf(all, r.first().item.id)!!
        val tokamachi: Place get() = Places.placeOf(all, "eki-jr")!!
    }

    @Test fun aStationIsAPlaceWithThreeTabs() = assertEquals(listOf(INFO, COLLECTIBLES, PHOTOS), tabs(pageOf(tokamachi, null)))
    @Test fun aStampOpenedFromTheGridHasTwoTabs() = assertEquals(listOf(INFO, PHOTOS), tabs(pageOf(tokamachi, openId = "eki-hokuhoku")))
    @Test fun aLoneCardIsOneCollectible() = assertTrue(pageOf(placeOf(loneCard), null) is PageOf.One)
    @Test fun aRoadsideStationWithACardIsAPlace() = assertTrue(pageOf(placeOf(matsudaiRoadside, a001Card), null) is PageOf.APlace)
    @Test fun aRoadsideStationWithOneStampStillHasThreeTabs() = assertEquals(listOf(INFO, COLLECTIBLES, PHOTOS), tabs(pageOf(placeOf(kurosuTenStamp), null)))
    @Test fun noTabIsCalledVisitOrYours() = Tab.entries.forEach { assertFalse(it.name in setOf("VISIT", "YOURS", "HAND_OUT", "CARD")) }
    @Test fun pagesOpenOnInfo() {
        assertEquals(INFO, openingTab(pageOf(tokamachi, null), false))
        assertEquals(INFO, openingTab(pageOf(placeOf(loneCard), null), true))
        assertEquals(INFO, openingTab(pageOf(tokamachi, "eki-jr"), true))
    }

    // The item route (a collectible's own page) and the place route keep apart: the first thing a Places tile names is not a page of its own
    @Test fun aCollectibleOpenedByItselfIsItsOwnPage() {
        val p = pageOf(tokamachi, "eki-jr") as PageOf.One
        assertEquals("eki-jr", p.row.item.id)
        assertEquals(tokamachi.id, p.at?.id)
        // The card handed out at the roadside station, and the roadside station opened by itself
        assertEquals("a001", (pageOf(placeOf(matsudaiRoadside), "a001") as PageOf.One).row.item.id)
        // The roadside station is the place itself: opened by itself (a pin, a list), it opens the place page with its card
        assertTrue(pageOf(placeOf(matsudaiRoadside), "furusato") is PageOf.APlace)
    }

    @Test fun aSpotWithAGoshuinOpensItsPlaceAndTheGoshuinItsOwnPage() {
        val goshuin = row("hakkai-goshuin", ItemType.GOSHUIN, lat = 37.05, lng = 138.85, nameJa = "八海山尊神社")
        val spot = row("hakkai-spot", ItemType.PLACE, lat = 37.05, lng = 138.85, nameJa = "八海山ロープウェー")
        val p = Places.placeOf(all + goshuin + spot, "hakkai-spot")!!
        assertTrue(pageOf(p, "hakkai-spot") is PageOf.APlace)
        assertEquals("hakkai-goshuin", (pageOf(p, "hakkai-goshuin") as PageOf.One).row.item.id)
        assertEquals("hakkai-spot", mainRow(pageOf(p, null)).item.id)
    }

    @Test fun aShrineWithAGoshuinIsNotCalledStamps() {
        val hakusan = Place(listOf(row("hakusan", ItemType.GOSHUIN, nameJa = "白山神社")))
        assertEquals(CollectiblesName.COLLECTIBLES, collectiblesTabName(pageOf(hakusan, null) as PageOf.APlace))
    }

    @Test fun aPlaceWithOneThingIsItsPlacePageAlsoOpenedByThatThing() {
        assertTrue(pageOf(placeOf(kurosuTenStamp), "kurosu") is PageOf.APlace)
        // A lone card stays one collectible with no place of its own
        val one = pageOf(placeOf(loneCard), "b002") as PageOf.One
        assertNull(one.at)
    }

    @Test fun aThingFromElsewhereOpensThePlace() = assertTrue(pageOf(tokamachi, "somewhere-else") is PageOf.APlace)

    @Test fun theMiddleTabIsNamedForWhatThePlaceHolds() {
        assertEquals(CollectiblesName.STAMPS_AND_EKITAGS, collectiblesTabName(pageOf(tokamachi, null) as PageOf.APlace))
        assertEquals(CollectiblesName.STAMPS, collectiblesTabName(pageOf(placeOf(kurosuTenStamp), null) as PageOf.APlace))
        assertEquals(CollectiblesName.COLLECTIBLES, collectiblesTabName(pageOf(placeOf(matsudaiRoadside), null) as PageOf.APlace))
    }

    // Task 4.2: a picture whose shape fits half the screen sits beside the box; a wider one goes across the top
    @Test fun portraitCardRoundStampSquareTagAndTallPageSitBeside() {
        listOf(600 to 860, 800 to 800, 500 to 500, 600 to 900).forEach { (w, h) -> assertEquals("$w x $h", SIDE, topLayout(w, h, screenDp = 360, boxDp = 200)) }
    }
    @Test fun theMatsudaiOvalGoesWide() = assertEquals(WIDE, topLayout(1600, 700, screenDp = 360, boxDp = 200))
    @Test fun noPictureIsAnEmptySlot() {
        assertEquals(EMPTY, topLayout(null, null, 360, 200))
        assertEquals(EMPTY, topLayout(0, 500, 360, 200))
    }
    @Test fun aSlightlyWidePictureGoesWideOnAPhoneButSitsBesideOnATablet() {
        assertEquals(WIDE, topLayout(1200, 1000, screenDp = 360, boxDp = 200))
        assertEquals(SIDE, topLayout(1200, 1000, screenDp = 600, boxDp = 200))
    }

    // Task 4.4: the bottom bar before and after collecting
    @Test fun barBeforeAndAfterCollecting() {
        val card = pageOf(placeOf(loneCard), null)
        assertEquals(listOf(CALL, REPORT, COLLECT), barActions(card, collected = false, hasPhone = true))
        assertEquals(listOf(SHARE, ADD_PHOTO, REPORT), barActions(card, collected = true, hasPhone = true))
        assertEquals(listOf(REPORT, COLLECT), barActions(pageOf(tokamachi, "tag-tokamachi"), false, hasPhone = false))
    }

    @Test fun aPlaceCountsAsCollectedWhenAnyOfItsThingsIs() {
        assertTrue(pageCollected(pageOf(tokamachi, null)))
        assertFalse(pageCollected(pageOf(tokamachi, "tag-tokamachi")))
        assertFalse(pageCollected(pageOf(placeOf(kurosuTenStamp), null)))
    }

    @Test fun collectOnAPlaceTakesTheFirstThingStillToCollect() {
        assertEquals("tag-tokamachi", collectTarget(pageOf(tokamachi, null))?.item?.id)
        assertEquals("eki-jr", collectTarget(pageOf(tokamachi, "eki-jr"))?.item?.id)
        assertEquals("kurosu", collectTarget(pageOf(placeOf(kurosuTenStamp), null))?.item?.id)
    }

    @Test fun theMainThingOfAPlaceIsThePlaceItself() {
        // The roadside station speaks for the place, not the card that sorts first
        assertEquals("furusato", mainRow(pageOf(placeOf(matsudaiRoadside), null)).item.id)
        // A station: its first stamp, as the place's own order has it
        assertEquals(tokamachi.anchor.item.id, mainRow(pageOf(tokamachi, null)).item.id)
        assertEquals("a001", mainRow(pageOf(placeOf(matsudaiRoadside), "a001")).item.id)
    }

    // The map button on a page: the map takes the thing to show once
    @Test fun theMapShowsTheAskedThingOnce() {
        MapPick.ask("eki-jr")
        assertEquals("eki-jr", MapPick.take())
        assertNull(MapPick.take())
    }

    @Test fun shareSaysNameCodePlaceAndDay() {
        assertEquals("十日町市 A001\n15-210-A001\nまつだい\nCollected 1 Jan", shareText("十日町市 A001", "15-210-A001", "まつだい", "Collected 1 Jan"))
        assertEquals("Hakusan Shrine", shareText("Hakusan Shrine", null, "Hakusan Shrine", null))
    }

    @Test fun itemRouteIsAWidePageSheet() = assertEquals(RouteSheet.SIDE, WideRoutes.sheetOf(WideRoutes.ITEM))
}
