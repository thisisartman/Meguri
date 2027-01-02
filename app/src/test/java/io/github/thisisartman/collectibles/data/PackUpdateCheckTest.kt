package io.github.thisisartman.collectibles.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The daily region pack check (#394), with a fake pack list and no network. */
class PackUpdateCheckTest {
    private fun index(version: String = "2026-12-31", niigataManhole: String = "aa2", niigataMap: String = "cc", tokyo: String = "dd", saitama: String = "ee2") =
        RegionPacks.parse(
            """{"format":1,"version":"$version","packs":[
            {"id":"JP-15/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-15","prefecture":"新潟県","prefecture_en":"Niigata","items":48,"file":"JP-15-manhole.csv.gz","bytes":4800,"sha256":"$niigataManhole"},
            {"id":"JP-15/map","kind":"map","core":true,"code":"JP-15","prefecture":"新潟県","prefecture_en":"Niigata","file":"JP-15-map.pmtiles","bytes":900,"sha256":"$niigataMap"},
            {"id":"JP-11/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-11","prefecture":"埼玉県","prefecture_en":"Saitama","items":30,"file":"JP-11-manhole.csv.gz","bytes":3000,"sha256":"$saitama"},
            {"id":"JP-13/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-13","prefecture":"東京都","prefecture_en":"Tokyo","items":101,"file":"JP-13-manhole.csv.gz","bytes":11800,"sha256":"$tokyo"}
        ]}""",
        )

    /** Niigata (manhole and map) and Tokyo on the phone; Saitama not downloaded. */
    private val installed = mapOf("JP-15/manhole" to "aa", "JP-15/map" to "cc", "JP-13/manhole" to "dd")

    private class Calls { var fetched = 0; val posted = mutableListOf<List<PackUpdateCheck.Region>>() }

    private fun run(on: Boolean = true, canPost: Boolean = true, told: String? = null, index: PackIndex? = index(), have: Map<String, String> = installed): Pair<PackUpdateCheck.Outcome, Calls> {
        val calls = Calls()
        val outcome = runBlocking {
            PackUpdateCheck.run(on, canPost, told, { have }, { calls.fetched++; index }, { calls.posted += it })
        }
        return outcome to calls
    }

    @Test fun switchOffNeverAsks() {
        val (outcome, calls) = run(on = false)
        assertEquals(PackUpdateCheck.Outcome.Off, outcome)
        assertEquals(0, calls.fetched)
        assertTrue(calls.posted.isEmpty())
    }

    @Test fun noNotificationsAllowedAsksNothing() {
        val (outcome, calls) = run(canPost = false)
        assertEquals(PackUpdateCheck.Outcome.Muted, outcome)
        assertEquals(0, calls.fetched)
    }

    @Test fun offlineTellsNothing() {
        val (outcome, calls) = run(index = null)
        assertEquals(PackUpdateCheck.Outcome.Offline, outcome)
        assertTrue(calls.posted.isEmpty())
    }

    @Test fun onlyRegionsOnThePhoneWithANewerPackAreNamed() {
        val (outcome, calls) = run()
        // Niigata's manhole pack changed; Saitama changed too but is not on the phone; Tokyo is the same
        assertEquals(listOf("JP-15"), calls.posted.single().map { it.code })
        assertTrue(outcome is PackUpdateCheck.Outcome.Told)
    }

    @Test fun aRegionIsNamedOnceAndAChangedMapCounts() {
        val (_, calls) = run(index = index(niigataMap = "cc2", tokyo = "dd2"))
        assertEquals(listOf("Niigata", "Tokyo"), calls.posted.single().map { it.en })
    }

    @Test fun nothingNewTellsNothing() {
        val (outcome, calls) = run(index = index(niigataManhole = "aa"))
        assertEquals(PackUpdateCheck.Outcome.NoUpdates, outcome)
        assertTrue(calls.posted.isEmpty())
    }

    @Test fun theSameListIsNotToldTwice() {
        val (first, _) = run()
        val key = (first as PackUpdateCheck.Outcome.Told).key
        val (second, calls) = run(told = key)
        assertEquals(PackUpdateCheck.Outcome.AlreadyTold, second)
        assertTrue(calls.posted.isEmpty())
    }

    @Test fun aNewerListIsToldAgainEvenOnTheSameDay() {
        val key = PackUpdateCheck.key(index())
        // Same date, but Tokyo's pack changed since: a new list
        val (outcome, calls) = run(told = key, index = index(tokyo = "dd2"))
        assertTrue(outcome is PackUpdateCheck.Outcome.Told)
        assertEquals(listOf("JP-15", "JP-13"), calls.posted.single().map { it.code })
        assertNotEquals(key, PackUpdateCheck.key(index(tokyo = "dd2")))
        assertNotEquals(key, PackUpdateCheck.key(index(version = "2027-01-01")))
        assertEquals(key, PackUpdateCheck.key(index()))
    }

    @Test fun namesInEnglishAndJapanese() {
        val regions = PackUpdateCheck.regionsWithUpdates(index(saitama = "ee"), installed + ("JP-11/manhole" to "ee0") + ("JP-13/manhole" to "d0"))
        assertEquals("Saitama, Tokyo", PackUpdateCheck.names(regions.filter { it.code != "JP-15" }, ja = false, separator = ", "))
        assertEquals("新潟県、埼玉県、東京都", PackUpdateCheck.names(regions, ja = true, separator = "、"))
        assertFalse(regions.isEmpty())
    }
}
