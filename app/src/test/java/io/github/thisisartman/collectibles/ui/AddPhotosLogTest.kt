package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.AddPhotos
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PhotoBundle
import io.github.thisisartman.collectibles.data.PhotoKind
import io.github.thisisartman.collectibles.data.SharedPhoto
import io.github.thisisartman.collectibles.debug.FileLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Add photos in the detailed log, as found on the phone (round 11): a card photo (A001, Card in its sheet) was logged as
 * "stamp", and one photo's two lines came out the wrong way round in a log read sorted by its text.
 */
class AddPhotosLogTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun shot(kind: String, item: String? = "a001", screenshot: Boolean = false) = AddPhotos.P(
        "content://p", SharedPhoto("content://p", takenAt = 1_000L), screenshot = screenshot, read = null, tagDate = null,
        cands = listOfNotNull(item?.let { AddPhotos.Cand(it, "十日町市 A001", "Tokamachi-shi A001", AddPhotos.Why.CODE) }),
        pick = item?.let { 0 }, kind = kind, date = 1_000L, problem = null, text = "IOY 新潟県 十日町市",
    )

    @Test fun `a card photo is logged as the card its sheet shows`() {
        val line = AddPhotos.logLines(2, 6, shot(PhotoKind.STAMP), AddPhotos.Outcome.ADDS, ItemType.MANHOLE_CARD)[0]
        assertTrue(line, line.endsWith(", card"))
        assertTrue(AddPhotos.logLines(2, 6, shot(PhotoBundle.CARD), AddPhotos.Outcome.ADDS, ItemType.MANHOLE_CARD)[0].endsWith(", card"))
        // A station's stamp is its station stamp; with nothing picked, the type as picked
        assertTrue(AddPhotos.logLines(1, 1, shot(PhotoKind.STAMP), null, ItemType.EKI_STAMP)[0].endsWith(", station stamp"))
        assertTrue(AddPhotos.logLines(1, 1, shot(PhotoKind.STAMP, item = null))[0].endsWith(", stamp"))
        assertTrue(AddPhotos.logLines(1, 1, shot(PhotoKind.MANHOLE, item = null))[0].endsWith(", manhole cover"))
    }

    private fun strings(path: String): Map<String, String> =
        Regex("""<string name="([^"]+)">(.*?)</string>""").findAll(File(path).readText()).associate { it.groupValues[1] to it.groupValues[2] }

    @Test fun `the type logged is the label the sheet shows, for every type of item`() {
        val en = strings("src/main/res/values/strings.xml")
        val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        for (type in ItemType.entries) for (kind in listOf(PhotoKind.STAMP, PhotoKind.MANHOLE, PhotoKind.EKITAG, PhotoKind.PLACE, PhotoKind.GOSHUIN, PhotoBundle.CARD)) {
            val p = shot(kind)
            // What the sheet starts on for this item, named as it names it
            val shown = AddPhotos.kindFor(type, kind, false, false)
            val label = en.getValue(names.getValue(kindLabel(type, shown))).lowercase()
            assertEquals("$type $kind", label, AddPhotos.typeWord(p, type))
        }
    }

    @Test fun `a photo's two lines keep their order when the log is read sorted by its text`() {
        // The phone's clock in one millisecond for the whole batch, as on the Poco
        val log = FileLog(File(tmp.root, "logs"), clock = { 1_766_400_000_000L })
        val written = mutableListOf<String>()
        val outcomes = AddPhotos.Outcome.entries.map<AddPhotos.Outcome, AddPhotos.Outcome?> { it } + null
        outcomes.forEachIndexed { i, o ->
            AddPhotos.logLines(i + 1, outcomes.size, shot(PhotoKind.STAMP), o, ItemType.MANHOLE_CARD).forEach { log.d("AddPhotos", it); written += it }
        }
        // Skipped and ready too, the words that sort around "read"
        AddPhotos.logLines(9, 9, shot(PhotoKind.STAMP).copy(skipped = true)).forEach { log.d("AddPhotos", it); written += it }
        val lines = log.readAll().lineSequence().filter { it.isNotEmpty() }.toList()
        assertEquals(written, lines.map { it.substringAfter("D/AddPhotos: ") })
        // What it says first is first, its text second
        assertTrue(written[0].startsWith("Photo 1/"))
        assertTrue(written[1].startsWith("Photo 1/${outcomes.size} read"))
        assertEquals(lines, lines.sorted())
    }
}
