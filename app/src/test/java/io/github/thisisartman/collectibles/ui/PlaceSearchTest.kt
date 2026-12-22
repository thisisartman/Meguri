package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CatalogRow
import io.github.thisisartman.collectibles.data.Csv
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Places in Nearby's search (owner, 2026-12-22: "when I search for a place in the search, I want a location item too so
 * that I tap and it zooms to that location on the map"): prefectures, cities and stations from what is on the phone.
 */
class PlaceSearchTest {
    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText())
        .map { CatalogRow.from(it).getOrThrow() }
        .distinctBy { it.catalogKey }
        .mapIndexed { i, r -> ItemRow(r.toItem(null, "id$i", 0L), 0, null, null) }
    private val index = PlaceSearch.index(rows)

    private fun row(id: String, type: ItemType, ja: String, romaji: String?, pref: String?, town: String?, lat: Double, lng: Double) =
        ItemRow(Item(id, type, nameJa = ja, nameRomaji = romaji, prefecture = pref, municipality = town, lat = lat, lng = lng, origin = Origin.SEED, createdAt = 0, updatedAt = 0), 0, null, null)

    @Test fun niigataListsPrefectureCityAndStationInThatOrder() {
        val hits = PlaceSearch.search(index, "Niigata")
        assertEquals(
            listOf(PlaceLevel.PREFECTURE to "新潟県", PlaceLevel.CITY to "新潟市", PlaceLevel.STATION to "新潟駅"),
            hits.take(3).map { it.kind to it.nameJa },
        )
    }

    @Test fun japaneseFindsTheSamePlaces() {
        val hits = PlaceSearch.search(index, "新潟")
        assertEquals(listOf("新潟県", "新潟市", "新潟駅"), hits.take(3).map { it.nameJa })
    }

    @Test fun anExactNameComesBeforeALongerOne() {
        // Nagaoka Station and Nagaoka City are exact; Kita-Nagaoka and the like only contain it
        val hits = PlaceSearch.search(index, "Nagaoka")
        assertEquals(listOf("長岡市", "長岡駅"), hits.take(2).map { it.nameJa })
    }

    @Test fun aStationsStampAndEkitagAreOnePlace() {
        val stations = PlaceSearch.search(index, "Urasa").filter { it.kind == PlaceLevel.STATION && it.nameJa == "浦佐駅" }
        assertEquals(1, stations.size)
    }

    @Test fun cityNamesInEnglishComeFromTheCards() {
        val city = index.first { it.kind == PlaceLevel.CITY && it.nameJa == "新潟市" }
        assertEquals("Niigata City", city.nameEn)
        assertEquals("新潟県", city.prefecture)
        assertEquals("Niigata City", PlaceSearch.englishTown("Niigata-shi"))
        assertEquals("Yuzawa Town", PlaceSearch.englishTown("Yuzawa-machi"))
        assertNull(PlaceSearch.englishTown("Niigata-ken"))
        // A design card names the town plainly ("Nagaoka · Kaen doki"); the Japanese name says it is a city
        assertEquals("Nagaoka City", PlaceSearch.cityEnglish("長岡市", "Nagaoka"))
        assertEquals("Nagaoka City", index.first { it.kind == PlaceLevel.CITY && it.nameJa == "長岡市" }.nameEn)
        assertNull(PlaceSearch.cityEnglish("長岡市", "Tokyo 23"))
        // A station with its town in the catalogue carries it, named in English from the same cards
        val small = listOf(
            row("s", ItemType.EKI_STAMP, "長岡駅", "Nagaoka Station", "新潟県", "長岡市", 37.447, 138.851),
            row("c", ItemType.MANHOLE_CARD, "長岡市 火焔土器", "Nagaoka · Kaen doki", "新潟県", "長岡市", 37.44, 138.85),
        )
        val station = PlaceSearch.index(small).first { it.kind == PlaceLevel.STATION }
        assertEquals("長岡市", station.town)
        assertEquals("Nagaoka City", station.townEn)
    }

    @Test fun thePlacesListIsShort() {
        // "eki" would match well over a thousand stations; the collectibles stay in view under a few places
        assertTrue(PlaceSearch.search(index, "eki").size <= PlaceSearch.LIMIT)
        assertTrue(PlaceSearch.search(index, "").isEmpty())
    }

    @Test fun eachPlaceKnowsWhereToMoveTheMap() {
        val small = listOf(
            row("a", ItemType.EKI_STAMP, "新潟駅", "Niigata Station", "新潟県", null, 37.912, 139.061),
            row("b", ItemType.EKITAG, "新潟駅", "Niigata Station", "新潟県", null, 37.912, 139.061),
            row("c", ItemType.MANHOLE_CARD, "新潟市 A001", "Niigata-shi A001", "新潟県", "新潟市", 37.90, 139.02),
            row("d", ItemType.MANHOLE_CARD, "新潟市 B001", "Niigata-shi B001", "新潟県", "新潟市", 37.80, 139.10),
            row("e", ItemType.MANHOLE_CARD, "長岡市 A001", "Nagaoka-shi A001", "新潟県", "長岡市", 37.44, 138.85),
        )
        val idx = PlaceSearch.index(small)
        val station = idx.first { it.kind == PlaceLevel.STATION }
        val go = PlaceSearch.target(station)
        assertEquals(37.912, go.lat, 1e-9)
        assertEquals(PlaceSearch.STATION_ZOOM, go.zoom!!, 0.0)
        val city = PlaceSearch.target(idx.first { it.kind == PlaceLevel.CITY && it.nameJa == "新潟市" })
        // Its cards' area, framed
        assertNull(city.zoom)
        assertEquals(37.80, city.south, 1e-9); assertEquals(37.90, city.north, 1e-9)
        val pref = idx.first { it.kind == PlaceLevel.PREFECTURE }
        assertEquals(37.44, PlaceSearch.target(pref).south, 1e-9)
        assertNotNull(pref.nameEn)
        assertEquals("Niigata Prefecture", pref.nameEn)
    }
}
