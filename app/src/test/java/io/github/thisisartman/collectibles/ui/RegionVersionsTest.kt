package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.RegionPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A version per region on the Catalogue rows (#394), with fake pack lists and no network. */
class RegionVersionsTest {
    private fun index(niigataSha: String = "aa", tokyoSha: String = "dd", regions: String? = """{"JP-15":"2.1.0","JP-13":"1.0.3"}""") =
        RegionPacks.parse(
            """{"format":1,"version":"2026-12-31",${regions?.let { "\"regions\":$it," } ?: ""}"packs":[
            {"id":"JP-15/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-15","prefecture":"新潟県","prefecture_en":"Niigata","items":48,"file":"JP-15-manhole.csv.gz","bytes":4800,"sha256":"$niigataSha"},
            {"id":"JP-15/map","kind":"map","core":true,"code":"JP-15","prefecture":"新潟県","prefecture_en":"Niigata","file":"JP-15-map.pmtiles","bytes":900,"sha256":"cc"},
            {"id":"JP-13/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-13","prefecture":"東京都","prefecture_en":"Tokyo","items":101,"file":"JP-13-manhole.csv.gz","bytes":11800,"sha256":"$tokyoSha"}
        ]}""",
        )

    private val installed = mapOf("JP-15/manhole" to "aa", "JP-15/map" to "cc", "JP-13/manhole" to "dd")

    @Test fun readsTheVersionsAndOlderIndexesHaveNone() {
        assertEquals(mapOf("JP-15" to "2.1.0", "JP-13" to "1.0.3"), index().regions)
        assertTrue(index(regions = null).regions.isEmpty())
        // A value that is not a version is left out, not a crash
        assertEquals(mapOf("JP-13" to "1.0.3"), index(regions = """{"JP-15":"2026-12-31","JP-13":"1.0.3"}""").regions)
    }

    @Test fun aRegionUpToDateTakesTheIndexVersion() {
        assertEquals(mapOf("JP-15" to "2.1.0", "JP-13" to "1.0.3"), RegionPacks.knownVersions(index(), installed, emptyMap()))
        // Not on the phone: no version recorded
        assertEquals(mapOf("JP-15" to "2.1.0"), RegionPacks.knownVersions(index(), installed - "JP-13/manhole", emptyMap()))
    }

    @Test fun aRegionWithAnUpdateWaitingKeepsItsVersion() {
        val newer = index(niigataSha = "aa2", regions = """{"JP-15":"2.2.0","JP-13":"1.0.3"}""")
        val known = RegionPacks.knownVersions(newer, installed, mapOf("JP-15" to "2.1.0"))
        assertEquals("2.1.0", known["JP-15"])
        assertEquals(Pair("2.1", "2.2"), CatalogueRegions.versionChange("JP-15", newer, known, installed))
        // After the update the phone matches, so it takes 2.2.0 and the row no longer shows a change
        val after = RegionPacks.knownVersions(newer, installed + ("JP-15/manhole" to "aa2"), known)
        assertEquals("2.2.0", after["JP-15"])
        assertNull(CatalogueRegions.versionChange("JP-15", newer, after, installed + ("JP-15/manhole" to "aa2")))
    }

    @Test fun fallsBackWhenAVersionIsUnknown() {
        // Installed before versions: nothing recorded, so the row says Update available
        assertNull(CatalogueRegions.versionChange("JP-15", index(niigataSha = "aa2"), emptyMap(), installed))
        // An index without versions
        assertNull(CatalogueRegions.versionChange("JP-15", index(regions = null), mapOf("JP-15" to "2.1.0"), installed))
        assertNull(CatalogueRegions.versionChange("JP-15", null, mapOf("JP-15" to "2.1.0"), installed))
        assertNull(CatalogueRegions.versionChange(null, index(), mapOf("JP-15" to "2.0.0"), installed))
        // Not newer (the file changed but the version did not move): no numbers either
        assertNull(CatalogueRegions.versionChange("JP-15", index(), mapOf("JP-15" to "2.1.0"), installed))
        assertNull(CatalogueRegions.versionChange("JP-15", index(), mapOf("JP-15" to "3.0.0"), installed))
    }

    @Test fun aRemovedRegionShowsNoVersions() {
        // Niigata removed: its finds keep it on the phone, so its row may say Update available, but the version
        // recorded before no longer says what is here
        val newer = index(niigataSha = "aa2", regions = """{"JP-15":"2.2.0","JP-13":"1.0.3"}""")
        val gone = installed - "JP-15/manhole" - "JP-15/map"
        assertNull(CatalogueRegions.versionChange("JP-15", newer, mapOf("JP-15" to "2.1.0"), gone))
    }

    @Test fun versionsCompareByNumberAndShowShort() {
        val i = index(regions = """{"JP-15":"2.10.0","JP-13":"1.0.4"}""")
        assertEquals(Pair("2.9", "2.10"), CatalogueRegions.versionChange("JP-15", i, mapOf("JP-15" to "2.9.0"), installed))
        assertEquals(Pair("1.0.3", "1.0.4"), CatalogueRegions.versionChange("JP-13", i, mapOf("JP-13" to "1.0.3"), installed))
        assertEquals("3.0", CatalogueRegions.shortVersion("3.0.0"))
        assertEquals("2.1.3", CatalogueRegions.shortVersion("2.1.3"))
    }
}
