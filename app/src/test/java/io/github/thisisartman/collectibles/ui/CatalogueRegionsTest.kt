package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Pack
import io.github.thisisartman.collectibles.data.PackIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Settings › Catalogue as one list of regions, with Download all and a queue (#321). */
class CatalogueRegionsTest {
    private fun cat(code: String, pref: String, type: ItemType, core: Boolean = true, sha: String = "$code-$type") =
        Pack("$code/$type", "catalogue", type, core, code, pref, pref, 10, "$code-$type.csv.gz", 1_000, sha)
    private fun map(code: String, pref: String, sha: String = "$code-map") =
        Pack("$code/map", "map", null, true, code, pref, pref, 0, "$code-map.pmtiles", 30_000_000, sha)

    // Niigata: cards, a stamp pack that is not main, and a map. Gunma: stations only, no map. Tokyo: cards and a map
    private val index = PackIndex(
        "v",
        listOf(
            cat("JP-15", "新潟県", ItemType.MANHOLE_CARD), cat("JP-15", "新潟県", ItemType.ROADSIDE_STATION, core = false), map("JP-15", "新潟県"),
            cat("JP-10", "群馬県", ItemType.EKI_STAMP),
            cat("JP-13", "東京都", ItemType.MANHOLE_CARD), map("JP-13", "東京都"),
        ),
    )
    private fun have(vararg packs: Pack) = packs.associate { it.id to it.sha256 }
    private fun p(id: String) = index.packs.single { it.id == id }

    @Test fun `row state from what is on the phone`() {
        val niigata = index.of("新潟県")
        assertEquals(RegionState.NOT_DOWNLOADED, CatalogueRegions.baseState(niigata, emptyMap(), local = false))
        // Cards and stamps from before region downloads, or the app's own copy, with a pack on the server: no record of
        // the version here, so it reads Update available (owner, 2026-12-22), not On this phone
        assertEquals(RegionState.UPDATE_AVAILABLE, CatalogueRegions.baseState(niigata, emptyMap(), local = true))
        assertEquals(RegionState.DOWNLOADED_NO_MAP, CatalogueRegions.baseState(niigata, have(p("JP-15/MANHOLE_CARD")), local = true))
        assertEquals(RegionState.DOWNLOADED, CatalogueRegions.baseState(niigata, have(p("JP-15/MANHOLE_CARD"), p("JP-15/map")), local = true))
        // A region without a map is simply downloaded (#162)
        assertEquals(RegionState.DOWNLOADED, CatalogueRegions.baseState(index.of("群馬県"), have(p("JP-10/EKI_STAMP")), local = true))
        // Only the map came down: the main pack is missing (#134)
        assertEquals(RegionState.PARTIAL, CatalogueRegions.baseState(niigata, have(p("JP-15/map")), local = false))
        // A newer file on the server, for the cards or the map
        val old = mapOf("JP-15/MANHOLE_CARD" to "old", "JP-15/map" to "JP-15-map")
        assertEquals(RegionState.UPDATE_AVAILABLE, CatalogueRegions.baseState(niigata, old, local = true))
        assertEquals(RegionState.UPDATE_AVAILABLE, CatalogueRegions.baseState(niigata, mapOf("JP-15/MANHOLE_CARD" to "JP-15-MANHOLE_CARD", "JP-15/map" to "old"), local = true))
        // A prefecture loaded from a file with no download for it
        assertEquals(RegionState.ON_PHONE, CatalogueRegions.baseState(emptyList(), emptyMap(), local = true))
    }

    @Test fun `the queue shows on the rows`() {
        val q = RegionQueue(RegionJob("新潟県", true), listOf(RegionJob("東京都", false)))
        assertEquals(RegionState.DOWNLOADING, CatalogueRegions.state("新潟県", RegionState.NOT_DOWNLOADED, q))
        assertEquals(RegionState.WAITING, CatalogueRegions.state("東京都", RegionState.DOWNLOADED, q))
        assertEquals(RegionState.DOWNLOADED, CatalogueRegions.state("群馬県", RegionState.DOWNLOADED, q))
    }

    @Test fun `waiting for wi-fi and a failed download show on their rows (0_8_5)`() {
        val q = RegionQueue(RegionJob("新潟県", true), emptyList())
        assertEquals(RegionState.WAITING_WIFI, CatalogueRegions.state("埼玉県", RegionState.NOT_DOWNLOADED, q, wifi = setOf("埼玉県")))
        assertEquals(RegionState.FAILED, CatalogueRegions.state("千葉県", RegionState.PARTIAL, q, failed = setOf("千葉県")))
        // In the queue again (Retry, or Wi-Fi came): the queue wins
        assertEquals(RegionState.DOWNLOADING, CatalogueRegions.state("新潟県", RegionState.NOT_DOWNLOADED, q, wifi = setOf("新潟県"), failed = setOf("新潟県")))
        assertEquals(RegionState.DOWNLOADED, CatalogueRegions.state("群馬県", RegionState.DOWNLOADED, q, wifi = setOf("埼玉県"), failed = setOf("千葉県")))
    }

    @Test fun `a region that fails keeps Retry while the next one downloads (Poco pass 5)`() {
        // Niigata downloading, Aichi waiting, then the server drops
        val niigata = RegionJob("新潟県", true)
        val aichi = RegionJob("愛知県", false)
        var q = RegionQueue(niigata, listOf(aichi))
        var failed = CatalogueRegions.afterRun(emptyMap(), niigata, RegionRun.FAILED)
        q = CatalogueRegions.next(q)
        assertEquals(RegionState.FAILED, CatalogueRegions.state("新潟県", RegionState.ON_PHONE, q, failed = failed.keys))
        assertEquals(RegionState.DOWNLOADING, CatalogueRegions.state("愛知県", RegionState.NOT_DOWNLOADED, q, failed = failed.keys))
        // Aichi fails too: both rows say so, each with Retry
        failed = CatalogueRegions.afterRun(failed, aichi, RegionRun.FAILED)
        q = CatalogueRegions.next(q)
        assertEquals(RegionState.FAILED, CatalogueRegions.state("新潟県", RegionState.ON_PHONE, q, failed = failed.keys))
        assertEquals(RegionState.FAILED, CatalogueRegions.state("愛知県", RegionState.NOT_DOWNLOADED, q, failed = failed.keys))
        // Retry keeps the map that was asked for
        assertEquals(niigata, failed["新潟県"])
    }

    @Test fun `a region waiting behind a failure still reads Waiting`() {
        val niigata = RegionJob("新潟県", true)
        val q = RegionQueue(RegionJob("愛知県", false), listOf(RegionJob("東京都", false)))
        val failed = CatalogueRegions.afterRun(emptyMap(), niigata, RegionRun.FAILED)
        assertEquals(RegionState.WAITING, CatalogueRegions.state("東京都", RegionState.NOT_DOWNLOADED, q, failed = failed.keys))
    }

    @Test fun `retrying one region leaves the other failures on their rows`() {
        val niigata = RegionJob("新潟県", true)
        val aichi = RegionJob("愛知県", false)
        val failed = CatalogueRegions.afterRun(CatalogueRegions.afterRun(emptyMap(), niigata, RegionRun.FAILED), aichi, RegionRun.FAILED)
        val after = CatalogueRegions.afterAdd(failed, listOf(aichi))
        assertEquals(setOf("新潟県"), after.keys)
    }

    @Test fun `a region that installs or is cancelled is no longer failed`() {
        val niigata = RegionJob("新潟県", true)
        val failed = CatalogueRegions.afterRun(emptyMap(), niigata, RegionRun.FAILED)
        assertTrue(CatalogueRegions.afterRun(failed, niigata, RegionRun.DONE).isEmpty())
        // Cancel while it ran again: its part is kept, and the row goes back to what is on the phone
        assertTrue(CatalogueRegions.afterRun(failed, niigata, RegionRun.STOPPED).isEmpty())
    }

    @Test fun `regions on this phone come first, each group in index order`() {
        val base = mapOf(
            "新潟県" to RegionState.NOT_DOWNLOADED, "群馬県" to RegionState.DOWNLOADED, "東京都" to RegionState.NOT_DOWNLOADED,
            "埼玉県" to RegionState.ON_PHONE, "京都府" to RegionState.UPDATE_AVAILABLE,
        )
        assertEquals(
            listOf("群馬県", "埼玉県", "京都府", "新潟県", "東京都"),
            CatalogueRegions.sorted(listOf("新潟県", "群馬県", "東京都", "埼玉県", "京都府")) { base.getValue(it) },
        )
        // A region downloading keeps its place: the sort uses what is on the phone, not the queue
        assertFalse(CatalogueRegions.onPhone(RegionState.NOT_DOWNLOADED))
        assertTrue(CatalogueRegions.onPhone(RegionState.PARTIAL))
    }

    @Test fun `queue runs in order, without doubles`() {
        var q = CatalogueRegions.add(RegionQueue(), listOf(RegionJob("新潟県", true), RegionJob("東京都", true)))
        q = CatalogueRegions.add(q, listOf(RegionJob("新潟県", false), RegionJob("群馬県", false)))
        assertEquals(listOf("新潟県", "東京都", "群馬県"), q.waiting.map { it.prefecture })
        assertTrue(q.waiting.first().withMap) // asking again without the map doesn't drop it
        q = CatalogueRegions.next(q)
        assertEquals("新潟県", q.running?.prefecture)
        assertEquals(listOf("東京都", "群馬県"), q.waiting.map { it.prefecture })
        // Downloading now: asking again adds nothing; asking for its map gives it a second turn
        assertEquals(q, CatalogueRegions.add(q, listOf(RegionJob("新潟県", true))))
        q = CatalogueRegions.next(CatalogueRegions.next(q))
        assertEquals("群馬県", q.running?.prefecture)
        q = CatalogueRegions.next(q)
        assertTrue(q.isEmpty)
    }

    @Test fun `asking for the map adds it to a waiting region, or a turn after the running one`() {
        var q = RegionQueue(RegionJob("新潟県", false), listOf(RegionJob("東京都", false)))
        q = CatalogueRegions.add(q, listOf(RegionJob("東京都", true), RegionJob("新潟県", true)))
        assertEquals(listOf(RegionJob("東京都", true), RegionJob("新潟県", true)), q.waiting)
    }

    @Test fun `cancel takes a waiting region out, and says when it is the one downloading`() {
        val q = RegionQueue(RegionJob("新潟県", true), listOf(RegionJob("東京都", true), RegionJob("群馬県", false), RegionJob("新潟県", true)))
        val after = CatalogueRegions.cancel(q, "東京都")
        assertEquals(listOf("群馬県", "新潟県"), after.waiting.map { it.prefecture })
        assertFalse(CatalogueRegions.stopsRunning(q, "東京都"))
        // The one downloading: the caller stops it; its second turn goes too
        assertTrue(CatalogueRegions.stopsRunning(q, "新潟県"))
        assertEquals(listOf("東京都", "群馬県"), CatalogueRegions.cancel(q, "新潟県").waiting.map { it.prefecture })
        assertEquals(q.running, CatalogueRegions.cancel(q, "新潟県").running)
    }

    @Test fun `a job downloads only what is missing or changed`() {
        val ids = { j: RegionJob, inst: Map<String, String> -> CatalogueRegions.packsFor(j, index, inst).map { it.id } }
        // New region: main packs, the map when ticked, never the optional stamp pack
        assertEquals(listOf("JP-15/MANHOLE_CARD", "JP-15/map"), ids(RegionJob("新潟県", true), emptyMap()))
        assertEquals(listOf("JP-15/MANHOLE_CARD"), ids(RegionJob("新潟県", false), emptyMap()))
        // Add the map to a region already here
        assertEquals(listOf("JP-15/map"), ids(RegionJob("新潟県", true), have(p("JP-15/MANHOLE_CARD"))))
        // Update: the changed files only, the map included when it is here, even without asking for it
        val old = mapOf("JP-15/MANHOLE_CARD" to "JP-15-MANHOLE_CARD", "JP-15/ROADSIDE_STATION" to "old", "JP-15/map" to "old")
        assertEquals(listOf("JP-15/ROADSIDE_STATION", "JP-15/map"), ids(RegionJob("新潟県", false), old))
    }

    @Test fun `download all and update all`() {
        val inst = have(p("JP-10/EKI_STAMP")) + ("JP-13/MANHOLE_CARD" to "old")
        // Niigata is new, so it comes with its map off mobile data; Gunma and Tokyo are here
        assertEquals(listOf(RegionJob("新潟県", true)), CatalogueRegions.downloadAll(index, inst, emptySet(), metered = false))
        // RG2: on mobile data the map starts unticked
        assertEquals(listOf(RegionJob("新潟県", false)), CatalogueRegions.downloadAll(index, inst, emptySet(), metered = true))
        // Gunma has no map, so none is asked for
        assertEquals(listOf(RegionJob("群馬県", false)), CatalogueRegions.downloadAll(index, have(p("JP-15/MANHOLE_CARD"), p("JP-13/MANHOLE_CARD")), emptySet(), metered = false))
        assertEquals(listOf(RegionJob("東京都", false)), CatalogueRegions.updateAll(index, inst))
        assertEquals(1_000L, CatalogueRegions.bytes(CatalogueRegions.updateAll(index, inst), index, inst))
    }

    @Test fun `regions on the phone without a download are updates, so the top button reads Update all`() {
        // The owner's round 5 phone: every region on the phone from before, none recorded as downloaded. It said
        // "Download all (131 kB)" while each row said On this phone
        val local = setOf("新潟県", "群馬県", "東京都")
        assertEquals(emptyList<RegionJob>(), CatalogueRegions.downloadAll(index, emptyMap(), local, metered = false))
        val up = CatalogueRegions.updateAll(index, emptyMap(), local)
        assertEquals(listOf("新潟県", "群馬県", "東京都"), up.map { it.prefecture })
        // Cards and stamps only: the main packs, not the map or the optional pack
        assertEquals(3_000L, CatalogueRegions.bytes(up, index, emptyMap()))
        assertEquals(1_000L, CatalogueRegions.updateBytes("新潟県", index, emptyMap(), local))
        // A row whose pack matches the server has no update
        val same = have(p("JP-10/EKI_STAMP"))
        assertEquals(RegionState.DOWNLOADED, CatalogueRegions.baseState(index.of("群馬県"), same, local = true))
        assertEquals(0L, CatalogueRegions.updateBytes("群馬県", index, same, local))
        // One with a different checksum is an update; one not on the phone is a download
        assertEquals(RegionState.UPDATE_AVAILABLE, CatalogueRegions.baseState(index.of("群馬県"), mapOf("JP-10/EKI_STAMP" to "old"), local = true))
        assertEquals(listOf(RegionJob("新潟県", true)), CatalogueRegions.downloadAll(index, same, setOf("群馬県"), metered = false).take(1))
    }

    private fun strings(path: String): Map<String, String> =
        Regex("""<(string|plurals) name="([^"]+)">(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(File(path).readText()).associate { it.groupValues[2] to it.groupValues[3] }

    /** English and Japanese say the same things, with the same numbered parts. */
    @Test fun `english and japanese match`() {
        val en = strings("src/main/res/values/strings_catalogue.xml")
        val ja = strings("src/main/res/values-ja/strings_catalogue.xml")
        assertEquals(en.keys, ja.keys)
        val slots = Regex("""%(\d)\$[ds]""")
        for (k in en.keys) {
            assertEquals(k, slots.findAll(en.getValue(k)).map { it.value }.toSortedSet(), slots.findAll(ja.getValue(k)).map { it.value }.toSortedSet())
        }
    }
}
