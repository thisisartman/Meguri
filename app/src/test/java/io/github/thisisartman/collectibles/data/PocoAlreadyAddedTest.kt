package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Already added by look, as the Poco check of the 0.8.5 build found it (2027-01-01): a stamp read as 八色駅 was put
 * under Already added to Kawagoe Station, and an Ekitag screen from another day under Already added to its station.
 * A look only counts on a thing the photo's own read name names, and on a screen only on the day the screen shows.
 */
class PocoAlreadyAddedTest {
    private val kawagoe = PhotoSuggest.Known("kawagoe", ItemType.EKI_STAMP, "川越駅", "Kawagoe Station", prefecture = "埼玉県")
    private val yairo = PhotoSuggest.Known("yairo", ItemType.EKI_STAMP, "八色駅", "Yairo Station", prefecture = "新潟県")
    private val tokaTag = PhotoSuggest.Known("toka-tag", ItemType.EKITAG, "十日町駅", "Tokamachi Station", prefecture = "新潟県")
    private val known = listOf(kawagoe, yairo, tokaTag)

    private fun noon(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis

    private fun stamp(cands: List<AddPhotos.Cand>) = AddPhotos.P(
        "u", SharedPhoto("u"), false, null, null, cands, if (cands.isEmpty()) null else 0, PhotoKind.STAMP, null, null,
    )

    private fun screen(day: String) = listOf("12:41", "エリアで探す", "十日町駅", "10P", "獲得！", "十日町駅", "スタンプ獲得！", day, "×").joinToString("\n")

    @Test fun `a stamp read as Yairo that looks like Kawagoe's stamp is not Already added to Kawagoe`() {
        val p = stamp(listOf(AddPhotos.Cand("yairo", "八色駅", "Yairo Station", AddPhotos.Why.NAME)))
        val (on, off) = AddPhotos.lookCounts(p, AddPhotos.Already("kawagoe", byLook = true), known)
        assertNull(on)
        assertEquals("Kawagoe Station", off)
        assertEquals(AddPhotos.Section.READY, p.copy(already = on, lookOff = off).section)
    }

    @Test fun `a look on the thing the read name names, a photo with no name read, and the same file still count`() {
        val named = stamp(listOf(AddPhotos.Cand("kawagoe", "川越駅", "Kawagoe Station", AddPhotos.Why.NAME)))
        assertNotNull(AddPhotos.lookCounts(named, AddPhotos.Already("kawagoe", byLook = true), known).first)
        // Not offered by id but of the same name (the station's stamp read, its Ekitag looked like)
        val sameName = stamp(listOf(AddPhotos.Cand("other-kawagoe", "川越駅", null, AddPhotos.Why.NAME)))
        assertNotNull(AddPhotos.lookCounts(sameName, AddPhotos.Already("kawagoe", byLook = true), known).first)
        assertNotNull(AddPhotos.lookCounts(stamp(emptyList()), AddPhotos.Already("kawagoe", byLook = true), known).first)
        // Offered only by where it was taken: no name was read, so the look counts
        val near = stamp(listOf(AddPhotos.Cand("yairo", "八色駅", null, AddPhotos.Why.NEAR)))
        assertNotNull(AddPhotos.lookCounts(near, AddPhotos.Already("kawagoe", byLook = true), known).first)
        val yairoStamp = stamp(listOf(AddPhotos.Cand("yairo", "八色駅", null, AddPhotos.Why.NAME)))
        assertNotNull(AddPhotos.lookCounts(yairoStamp, AddPhotos.Already("kawagoe", byLook = false), known).first)
    }

    @Test fun `an Ekitag screen of another day is not Already added to its station`() {
        val p = AddPhotos.build(SharedPhoto("s"), screen("2026.12.29"), true, null, known)
        assertEquals("toka-tag", p.chosen?.itemId)
        val stored = AddPhotos.Already("toka-tag", byLook = true, day = noon(2026, 12, 30))
        val (on, off) = AddPhotos.lookCounts(p, stored, known)
        assertNull(on)
        assertEquals("Tokamachi Station", off)
        // The same day's screen, or a find with no day, still counts; the same file always does
        assertNotNull(AddPhotos.lookCounts(p, stored.copy(day = noon(2026, 12, 29) + 3_600_000L), known).first)
        assertNotNull(AddPhotos.lookCounts(p, stored.copy(day = null), known).first)
        assertNotNull(AddPhotos.lookCounts(p, stored.copy(byLook = false), known).first)
    }

    @Test fun `the stored look carries its find's day`() {
        val photo = Photo(id = "ph", acquisitionId = "f1", contentUri = "content://a", createdAt = 0)
        val stored = AddPhotos.storedLooks(listOf(photo), mapOf("f1" to "toka-tag"), mapOf("content://a" to 7L), mapOf("f1" to noon(2026, 12, 30)))
        assertEquals(noon(2026, 12, 30), stored.single().day)
        assertEquals(noon(2026, 12, 30), AddPhotos.alreadyIn(null, null, 7L, stored)?.day)
    }

    @Test fun `two screens of one station from two days in one batch are both added`() {
        val a = AddPhotos.build(SharedPhoto("a"), screen("2026.12.29"), true, null, known).copy(look = 0x0F0F0F0FL)
        val b = AddPhotos.build(SharedPhoto("b"), screen("2026.12.30"), true, null, known).copy(look = 0x0F0F0F0FL)
        val rows = AddPhotos.plan(listOf(a, b), emptyMap())
        assertEquals(2, rows.filter(AddPhotos::adds).sumOf { it.photos })
        assertTrue(rows.none { it.outcome == AddPhotos.Outcome.ALREADY })
        // Two copies of one day's screen are still one photo
        val c = AddPhotos.build(SharedPhoto("c"), screen("2026.12.29"), true, null, known).copy(look = 0x0F0F0F0FL)
        assertEquals(1, AddPhotos.plan(listOf(a, c), emptyMap()).filter(AddPhotos::adds).sumOf { it.photos })
    }

    @Test fun `No date on the tag shows only for a tag`() {
        val shot = AddPhotos.build(SharedPhoto("s"), screen("2026.12.29"), true, null, known)
        assertTrue(AddPhotos.saysNoTagDate(shot, PhotoKind.EKITAG))
        assertTrue(AddPhotos.saysNoTagDate(stamp(emptyList()), PhotoKind.EKITAG))
        assertFalse(AddPhotos.saysNoTagDate(stamp(emptyList()), PhotoKind.STAMP))
        assertFalse(AddPhotos.saysNoTagDate(stamp(emptyList()), PhotoKind.MANHOLE))
    }
}
