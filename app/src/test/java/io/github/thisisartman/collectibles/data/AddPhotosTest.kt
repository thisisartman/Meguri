package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AddPhotosTest {
    private val known = listOf(
        PhotoSuggest.Known("kashiwazaki", ItemType.EKITAG, "柏崎駅", "Kashiwazaki Station"),
        PhotoSuggest.Known("omiya", ItemType.EKITAG, "大宮駅", "Omiya Station"),
        PhotoSuggest.Known("omiyakoen", ItemType.EKI_STAMP, "大宮公園駅", "Omiya-koen Station"),
    )

    private fun shot(uri: String, text: String, screenshot: Boolean = true, item: String? = null, taken: Long? = null) = AddPhotos.build(
        SharedPhoto(uri, takenAt = taken), text, screenshot,
        item?.let { PhotoSuggest.Suggestion(PhotoSuggest.Rule.EKITAG, ItemType.EKITAG, PhotoSuggest.Target.Existing(it), PhotoKind.EKITAG) },
        known,
    )

    @Test fun readsTheStationNameOnlyOffAScreenshot() {
        assertEquals("新潟駅", AddPhotos.readName("JR東日本\n新 潟 駅\n2026.05.24", true))
        assertNull(AddPhotos.readName("新潟駅", false))
        assertNull(AddPhotos.readName("大宮", true))
    }

    // Trial 0.8.2 (S23): 大宮駅 misread as 宮駅 was ticked as a new spot
    @Test fun aOneLetterNameIsNotTickedAsASpot() {
        val p = shot("m", "宮駅 2026.11.29")
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertTrue(p.cands.any { it.itemId == null && it.nameJa == "宮駅" })
    }

    // Trial 0.8.2: a sign read before the tag's name (みどりの窓口前駅) showed as the name, and a loose match said "Name matches"
    @Test fun theMatchedNameOnTheTagIsWhatWasRead() {
        val p = shot("s", "みどりの窓口前駅\n大宮駅\n2026.11.29", item = "omiya")
        assertEquals("大宮駅", p.read)
        assertEquals(AddPhotos.Why.NAME, p.cands[0].why)
        // 大官 is 大宮 with a look-alike letter: the name printed on it, so ticked, and its reason agrees (round 10 on the
        // phone: a ticked photo said "Close match, check it")
        val loose = shot("t", "大官駅 2026.11.29", item = "omiya")
        assertEquals(AddPhotos.Section.READY, loose.section)
        assertEquals(AddPhotos.Why.NAME, loose.cands[0].why)
    }

    // Trial 0.8.2: a screenshot the suggester sent to its station-stamp rule showed as "station stamp"
    @Test fun aScreenshotIsAlwaysAnEkitag() {
        val p = AddPhotos.build(SharedPhoto("k"), "大宮駅", true,
            PhotoSuggest.Suggestion(PhotoSuggest.Rule.EKITAG, ItemType.EKI_STAMP, PhotoSuggest.Target.Existing("omiyakoen"), PhotoKind.STAMP), known)
        assertEquals(PhotoKind.EKITAG, p.kind)
    }

    // Trial 0.8.2 (S23): a Yahiko Ekitag listed "Yahiko Station" twice, the second being the station stamp of the same name
    @Test fun aSameNamedItemIsNotListedTwice() {
        val k = known + PhotoSuggest.Known("yahikostamp", ItemType.EKI_STAMP, "柏崎駅", "Kashiwazaki Station")
        val p = AddPhotos.build(SharedPhoto("y"), "柏崎駅 2026.11.07", true,
            PhotoSuggest.Suggestion(PhotoSuggest.Rule.EKITAG, ItemType.EKITAG, PhotoSuggest.Target.Existing("kashiwazaki"), PhotoKind.EKITAG), k)
        assertEquals(1, p.cands.count { it.nameJa == "柏崎駅" })
    }

    @Test fun readsTheTagDate() {
        val c = Calendar.getInstance().apply { timeInMillis = AddPhotos.tagDate("2026.05.24")!! }
        assertEquals(2026, c.get(Calendar.YEAR)); assertEquals(4, c.get(Calendar.MONTH)); assertEquals(24, c.get(Calendar.DAY_OF_MONTH))
        assertNull(AddPhotos.tagDate("2026.13.40"))
        assertNull(AddPhotos.tagDate("2026.02.30"))
        assertNull(AddPhotos.tagDate("no date"))
    }

    @Test fun sureMatchIsReady() {
        val p = shot("a", "柏崎駅 2026.04.03", item = "kashiwazaki")
        assertEquals(AddPhotos.Section.READY, p.section)
        assertEquals("kashiwazaki", p.key)
        assertEquals(p.tagDate, p.date)
    }

    // Owner, 2026-12-22: a spot of your own is only ever made on the person's tap; a name not on the phone is checked
    @Test fun unknownStationOnAScreenshotIsOfferedAsASpotNotTicked() {
        val p = shot("c", "京王よみうりランド駅 2026.07.12")
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(AddPhotos.Problem.NOT_ON_PHONE, p.problem)
        assertTrue(p.cands.any { it.itemId == null && it.nameJa == "京王よみうりランド駅" })
        assertEquals("STATION", p.placeKind)
    }

    @Test fun aNameSharedWithListedStationsIsChecked() {
        val p = shot("o", "大宮駅 2026.07.15")
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(AddPhotos.Problem.UNSURE, p.problem)
        assertTrue(p.cands.any { it.itemId == "omiyakoen" })
    }

    @Test fun aPlainPhotoIsNeverACustomSpot() {
        val p = shot("d", "京王よみうりランド駅", screenshot = false, taken = 5L)
        assertEquals(AddPhotos.Section.CHECK, p.section)
        assertEquals(AddPhotos.Problem.NOT_EKITAG, p.problem)
        assertEquals(5L, p.date)
        assertEquals(PhotoKind.OTHER, p.kind)
    }

    @Test fun cardsGroupByItem() {
        val ps = listOf(
            shot("a", "柏崎駅 2026.04.03", item = "kashiwazaki"),
            shot("b", "柏崎駅 2026.04.03", item = "kashiwazaki"),
            shot("c", "京王よみうりランド駅 2026.07.12"),
            shot("d", "", screenshot = false).copy(skipped = true),
        )
        val g = AddPhotos.groups(ps)
        assertEquals(listOf(AddPhotos.Section.READY, AddPhotos.Section.CHECK), g.map { it.section })
        assertEquals(2, g[0].shots.size)
        assertTrue(AddPhotos.dates(g[0]) is AddPhotos.Dates.Same)
    }

    @Test fun twoDaysReadAsTwo() {
        val ps = listOf(shot("a", "柏崎駅 2026.01.04", item = "kashiwazaki"), shot("b", "柏崎駅 2026.04.03", item = "kashiwazaki"))
        assertTrue(AddPhotos.dates(AddPhotos.groups(ps)[0]) is AddPhotos.Dates.Two)
    }
}
