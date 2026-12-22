package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trip's station picker search (round 6 on the phone: one letter froze the app for minutes). */
class StationSearchTest {
    private data class S(val ja: String, val en: String, val lat: Double, val lng: Double)

    private fun dist(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double =
        Math.hypot(aLat - bLat, aLng - bLng) * 111_000

    private fun entries(list: List<S>) = StationSearch.entries(list, { listOf(it.ja, it.en) }, { it.en }) { it.lat to it.lng }

    private fun many(n: Int): List<S> = List(n) { i ->
        val name = "Station${i % 97}ou-${i}"
        S("駅名$i", "$name Station", 35.0 + (i % 50) * 0.01, 139.0 + (i / 50) * 0.01)
    }

    @Test fun keyIsPure() {
        val names = listOf("Urasa Station, Minamiuonuma", "浦佐駅", "Nagaoka Sta.", "Tōkyō", "Kita-Nagaoka", "")
        val first = names.map(MapsLink::stationKey)
        repeat(3) { assertEquals(first, names.map(MapsLink::stationKey)) }
        assertEquals("urasa", MapsLink.stationKey("Urasa Station, Minamiuonuma"))
        assertEquals("浦佐", MapsLink.stationKey("浦佐駅"))
        assertEquals("tokyo", MapsLink.stationKey("Tōkyō"))
        assertEquals("kitanagaoka", MapsLink.stationKey("Kita-Nagaoka"))
    }

    @Test fun sortingThreeThousandStationsIsQuick() {
        val list = many(3000)
        // Once to warm the JVM, then timed: keys once for the list, then a search for each letter typed
        StationSearch.rank(entries(list), "s", 35.0 to 139.0, ::dist)
        val t0 = System.nanoTime()
        val e = entries(list)
        val one = StationSearch.rank(e, "s", 35.0 to 139.0, ::dist)
        val two = StationSearch.rank(e, "st", 35.0 to 139.0, ::dist)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("took $ms ms", ms < 200)
        assertEquals(StationSearch.LIMIT, one.size)
        assertEquals(StationSearch.LIMIT, two.size)
    }

    @Test fun exactNamesFirstThenStartsThenNearest() {
        val list = listOf(
            S("新潟大学前駅", "Niigata Daigaku-mae Station", 37.87, 138.94),
            S("新潟駅", "Niigata Station", 37.91, 139.06),
            S("東新潟駅", "Higashi-Niigata Station", 37.93, 139.10),
            S("越後赤塚駅", "Echigo-Akatsuka Station", 37.85, 138.90),
        )
        val got = StationSearch.rank(entries(list), "niigata", 37.85 to 138.90, ::dist).map { it.en }
        assertEquals(listOf("Niigata Station", "Niigata Daigaku-mae Station", "Higashi-Niigata Station"), got)
        // In Japanese too
        assertEquals("新潟駅", StationSearch.rank(entries(list), "新潟", null, ::dist).first().ja)
    }

    @Test fun emptySearchListsAllNearestFirst() {
        val list = listOf(S("遠駅", "Far Station", 36.0, 139.0), S("近駅", "Near Station", 35.0, 139.0))
        assertEquals(listOf("Near Station", "Far Station"), StationSearch.rank(entries(list), " ", 35.0 to 139.0, ::dist).map { it.en })
    }
}
