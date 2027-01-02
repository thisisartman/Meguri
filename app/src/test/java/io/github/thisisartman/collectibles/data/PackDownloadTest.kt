package io.github.thisisartman.collectibles.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Region downloads continue where they stopped (Poco pass 5: Cancel then Download again, and Retry, restarted at 0):
 * the request each time, what is done with each server answer, and which part files are kept.
 */
class PackDownloadTest {
    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val body = ByteArray(1_000) { (it % 251).toByte() }

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        dir = Files.createTempDirectory("packs").toFile()
    }

    @After fun tearDown() {
        server.shutdown()
        dir.deleteRecursively()
    }

    private fun url() = server.url("/JP-15-map.pmtiles").toString()
    private fun bytes(from: Int, to: Int = body.size) = Buffer().write(body.copyOfRange(from, to))
    private fun partWith(n: Int) = File(dir, "JP-15-map.pmtiles.0123456789ab.part").apply { writeBytes(body.copyOfRange(0, n)) }
    private fun fetch(part: File, stop: () -> Boolean = { false }, seen: MutableList<Long> = mutableListOf()) =
        PackDownload.fetch(url(), part, body.size.toLong(), "Meguri/test", stop) { seen += it }

    // ---------------------------------------------------------------- the request
    @Test fun aPartFileAsksForTheRestWithARange() {
        val part = partWith(400)
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 400-999/1000").setBody(bytes(400)))
        fetch(part)
        assertEquals("bytes=400-", server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun noPartFileAsksForTheWholeFile() {
        val part = File(dir, "JP-15-map.pmtiles.0123456789ab.part")
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0)))
        fetch(part)
        assertNull(server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun aPartAsLongAsTheFileStartsAgain() {
        // Nothing left to ask for: a whole part that failed its check is fetched again, not appended to
        val part = partWith(1_000)
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0)))
        fetch(part)
        assertNull(server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun theProgressStartsFromThePart() {
        // The row reads where it stopped (75%), not 0%
        val part = partWith(750)
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 750-999/1000").setBody(bytes(750)))
        val seen = mutableListOf<Long>()
        fetch(part, seen = seen)
        assertEquals(750L, seen.first())
        assertEquals(1_000L, seen.last())
    }

    // ---------------------------------------------------------------- the server's answers
    @Test fun aWholeFileAnswerStartsThePartAgain() {
        // A server that ignores ranges (200): the part is written from the start, not appended to
        val part = partWith(400)
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0)))
        fetch(part)
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun aRefusedRangeAsksAgainForTheWholeFile() {
        val part = partWith(400)
        server.enqueue(MockResponse().setResponseCode(416))
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0)))
        fetch(part)
        assertEquals("bytes=400-", server.takeRequest().getHeader("Range"))
        assertNull(server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun aRangeFromElsewhereAsksAgainForTheWholeFile() {
        val part = partWith(400)
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 0-999/1000").setBody(bytes(0)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0)))
        fetch(part)
        assertEquals(2, server.requestCount)
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun aServerErrorFailsAndKeepsThePart() {
        val part = partWith(400)
        server.enqueue(MockResponse().setResponseCode(503))
        try { fetch(part); fail("should fail") } catch (_: IOException) {}
        assertEquals(400L, part.length())
    }

    // ---------------------------------------------------------------- what is kept
    @Test fun cancelKeepsThePart() {
        val part = File(dir, "JP-15-map.pmtiles.0123456789ab.part")
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0)))
        var reads = 0
        try { fetch(part, stop = { reads++ > 0 }); fail("should stop") } catch (_: RegionPacks.Stopped) {}
        assertTrue(part.exists())
    }

    @Test fun aDroppedConnectionKeepsWhatCame() {
        val part = File(dir, "JP-15-map.pmtiles.0123456789ab.part")
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(bytes(0, 600)).setHeader("Content-Length", "1000")
                .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END),
        )
        try { fetch(part); fail("should fail") } catch (_: IOException) {}
        assertEquals(600L, part.length())
        // Retry then continues from there
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 600-999/1000").setBody(bytes(600)))
        server.takeRequest()
        fetch(part)
        assertEquals("bytes=600-", server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, part.readBytes())
    }

    @Test fun aFileShorterThanTheIndexSaysFailsAndKeepsThePart() {
        // The connection ended cleanly part way: it is continued, not checked and thrown away
        val part = File(dir, "JP-15-map.pmtiles.0123456789ab.part")
        server.enqueue(MockResponse().setResponseCode(200).setBody(bytes(0, 600)))
        try { fetch(part); fail("should fail") } catch (_: IOException) {}
        assertEquals(600L, part.length())
    }

    @Test fun moreThanTheIndexSaysDeletesThePart() {
        val part = File(dir, "JP-15-map.pmtiles.0123456789ab.part")
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(ByteArray(1_500))))
        try { fetch(part); fail("should fail") } catch (_: SafeFiles.TooBig) {}
        assertFalse(part.exists())
    }

    // ---------------------------------------------------------------- part names
    private fun pack(file: String, sha: String) = Pack(
        id = "JP-15/map", kind = "map", type = null, core = false, code = "JP-15", prefecture = "新潟県", prefectureEn = "Niigata",
        items = 0, file = file, bytes = 1_000, sha256 = sha,
    )

    @Test fun thePartIsNamedAfterTheVersion() {
        val old = pack("JP-15-map.pmtiles", "aaaaaaaaaaaa" + "0".repeat(52))
        val new = pack("JP-15-map.pmtiles", "bbbbbbbbbbbb" + "0".repeat(52))
        assertEquals("JP-15-map.pmtiles.aaaaaaaaaaaa.part", PackDownload.partName(old))
        assertTrue(PackDownload.partName(old) != PackDownload.partName(new))
        assertTrue(SafeFiles.plainName(PackDownload.partName(new)))
    }

    @Test fun partsOfAFileAreFoundWhateverTheVersion() {
        assertTrue(PackDownload.isPartOf("JP-15-map.pmtiles.aaaaaaaaaaaa.part", "JP-15-map.pmtiles"))
        assertTrue(PackDownload.isPartOf("JP-15-map.pmtiles.part", "JP-15-map.pmtiles"))
        assertFalse(PackDownload.isPartOf("JP-15-map.pmtiles", "JP-15-map.pmtiles"))
        assertFalse(PackDownload.isPartOf("JP-1-map.pmtiles.aaaaaaaaaaaa.part", "JP-15-map.pmtiles"))
    }

    @Test fun aPartOfAnOlderVersionOrNoPackIsStale() {
        val current = pack("JP-15-map.pmtiles", "bbbbbbbbbbbb" + "0".repeat(52))
        val index = PackIndex("1", listOf(current))
        val names = listOf(
            "JP-15-map.pmtiles.bbbbbbbbbbbb.part", // this version: kept to continue
            "JP-15-map.pmtiles.aaaaaaaaaaaa.part", // replaced by a newer version
            "JP-15-map.pmtiles.part", // before parts had versions
            "JP-15-map.pmtiles", "index.json",
        )
        assertEquals(listOf("JP-15-map.pmtiles.aaaaaaaaaaaa.part", "JP-15-map.pmtiles.part"), PackDownload.staleParts(names, index))
        assertEquals(listOf("JP-15-map.pmtiles.bbbbbbbbbbbb.part", "JP-15-map.pmtiles.aaaaaaaaaaaa.part", "JP-15-map.pmtiles.part"), PackDownload.staleParts(names, null))
    }
}
