package io.github.thisisartman.collectibles.ui

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #266: which map style Nearby draws, and a style load that was cancelled. */
class MapStyleRulesTest {
    // Only Tokyo downloaded
    private fun inTokyo(lat: Double, lng: Double) = lat in 35.5..35.9 && lng in 139.5..140.0
    private val niigata = 37.9162 to 139.0364

    @Test fun aColdStartInNiigataTurnsToTheOnlineMapOnceThePositionComes() {
        // Review C7: no position and no pins yet, so the Tokyo pack is picked...
        assertTrue(MapStyleRules.offline(available = true, at = null, covers = ::inTokyo))
        // ...and the position arriving must change the key the choice is remembered under, so it is made again
        assertNotEquals(MapStyleRules.rough(null), MapStyleRules.rough(niigata))
        assertFalse(MapStyleRules.offline(available = true, at = niigata, covers = ::inTokyo))
        assertTrue(MapStyleRules.offline(available = true, at = 35.6812 to 139.7671, covers = ::inTokyo))
        assertFalse(MapStyleRules.offline(available = false, at = 35.6812 to 139.7671, covers = ::inTokyo))
        // With a connection, the online map even inside a downloaded one: the offline style is blank past its edges
        assertFalse(MapStyleRules.offline(available = true, at = 35.6812 to 139.7671, online = true, covers = ::inTokyo))
        assertFalse(MapStyleRules.offline(available = true, at = null, online = true, covers = ::inTokyo))
    }

    @Test fun walkingAroundKeepsTheSameKey() {
        // A few hundred metres between fixes: the style is not worked out again on every fix
        assertEquals(MapStyleRules.rough(37.9162 to 139.0364), MapStyleRules.rough(37.9140 to 139.0391))
    }

    @Test fun aCancelledStyleLoadStopsThere() = runBlocking {
        // Review C13: a cancelled load must not go on to set the style on the map
        var setStyle = false
        val job = launch {
            MapStyleRules.loadOrNull { delay(10_000); "{}" }
            setStyle = true
        }
        delay(50)
        job.cancelAndJoin()
        assertFalse(setStyle)
    }

    @Test fun aStyleThatFailsToLoadIsNull() = runBlocking {
        assertNull(MapStyleRules.loadOrNull<String> { throw java.io.IOException("no pack") })
        assertEquals("{}", MapStyleRules.loadOrNull { "{}" })
    }

    private fun json(s: String) = com.google.gson.JsonParser.parseString(s)

    @Test fun legacyAndExpressionFiltersAreToldApart() {
        // The offline pack's rail layer, and filters in both syntaxes
        assertTrue(MapStyleRules.isLegacyFilter(json("""["==", "kind", "rail"]""")))
        assertTrue(MapStyleRules.isLegacyFilter(json("""["all", ["has", "is_tunnel"], ["in", "kind", "other", "path"]]""")))
        assertTrue(MapStyleRules.isLegacyFilter(json("""["!has", "is_tunnel"]""")))
        assertFalse(MapStyleRules.isLegacyFilter(json("""["==", ["get", "kind"], "rail"]""")))
        assertFalse(MapStyleRules.isLegacyFilter(json("""["all", ["has", "is_tunnel"], ["==", ["get", "kind"], "highway"], ["!", ["has", "is_link"]]]""")))
        assertFalse(MapStyleRules.isLegacyFilter(null))
    }

    @Test fun aRailFilterIsSplitInItsOwnSyntax() {
        // Look C (2026-12-31): open-air track and tunnels, each one filter MapLibre reads in one syntax
        val (open, tunnel) = MapStyleRules.railFilters(json("""["==", "kind", "rail"]"""))
        assertTrue(MapStyleRules.isLegacyFilter(json(open)))
        assertTrue(MapStyleRules.isLegacyFilter(json(tunnel)))
        assertTrue("\"!has\"" in open && "\"kind\"" in open)
        assertTrue("\"is_tunnel\"" in tunnel && "\"kind\"" in tunnel)
        assertFalse("[\"get\"" in open + tunnel)

        val (open2, tunnel2) = MapStyleRules.railFilters(json("""["==", ["get", "class"], "rail"]"""))
        assertFalse(MapStyleRules.isLegacyFilter(json(open2)))
        assertFalse(MapStyleRules.isLegacyFilter(json(tunnel2)))
        assertTrue(open2.contains("[\"!\""))

        // No filter of its own: the tunnel test alone
        val (open3, tunnel3) = MapStyleRules.railFilters(null)
        assertTrue(json(open3).asJsonArray[0].asString == "all")
        assertTrue(json(tunnel3).asJsonArray[0].asString == "any")
    }
}
