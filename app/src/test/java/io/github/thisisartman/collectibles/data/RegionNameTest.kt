package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A region's name in a notification is the one the Regions page shows (Poco, 2027-01-02: "Couldn't download Aichi,
 * Kyōto" while the row read "Kyoto"). The pack list's prefecture_en spells Kyōto and Ōsaka with macrons.
 */
class RegionNameTest {
    private val index = RegionPacks.parse("""{"format":1,"version":"2027-01-02","packs":[
        {"id":"JP-26/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-26","prefecture":"京都府","prefecture_en":"Kyōto","items":24,"file":"JP-26-manhole.csv.gz","bytes":2400,"sha256":"k2"},
        {"id":"JP-27/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-27","prefecture":"大阪府","prefecture_en":"Ōsaka","items":66,"file":"JP-27-manhole.csv.gz","bytes":6600,"sha256":"o2"},
        {"id":"JP-99/manhole","kind":"catalogue","type":"MANHOLE_CARD","core":true,"code":"JP-99","prefecture":"どこか","prefecture_en":"Dokoka","items":1,"file":"JP-99-manhole.csv.gz","bytes":100,"sha256":"d2"}
    ]}""")

    @Test fun namedAsTheRegionsPageNamesThem() {
        assertEquals("Kyoto", RegionPacks.regionName("京都府", ja = false, index))
        assertEquals("Osaka", RegionPacks.regionName("大阪府", ja = false, index))
        assertEquals("京都府", RegionPacks.regionName("京都府", ja = true, index))
        // A prefecture the app has no name for keeps the pack list's
        assertEquals("Dokoka", RegionPacks.regionName("どこか", ja = false, index))
        assertEquals("どこか", RegionPacks.regionName("どこか", ja = false, null))
    }

    @Test fun anUpdateNotificationNamesThemTheSame() {
        val installed = mapOf("JP-26/manhole" to "k1", "JP-27/manhole" to "o1")
        val regions = PackUpdateCheck.regionsWithUpdates(index, installed)
        assertEquals("Kyoto, Osaka", PackUpdateCheck.names(regions, ja = false, separator = ", "))
    }
}
