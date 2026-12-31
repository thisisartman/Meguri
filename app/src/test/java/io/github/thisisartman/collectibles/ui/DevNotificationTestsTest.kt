package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.DataJob
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DevNotificationTestsTest {
    private fun item(id: String, type: ItemType, nameJa: String, lat: Double? = 37.0) =
        Item(id = id, type = type, nameJa = nameJa, lat = lat, lng = lat?.let { 138.9 }, origin = Origin.SEED, createdAt = 0L, updatedAt = 0L)

    @Test
    fun neverInTheReleaseBuild() {
        // The release build: not a debug build, and the app's own id with no .dev
        assertFalse(DevNotificationTests.gate(debugBuild = false, applicationId = "io.github.thisisartman.collectibles"))
    }

    @Test
    fun inTheDevBuilds() {
        // The debug build, and the release build's dev copy (devRelease: not debuggable, id ends in .dev)
        assertTrue(DevNotificationTests.gate(debugBuild = true, applicationId = "io.github.thisisartman.collectibles.dev"))
        assertTrue(DevNotificationTests.gate(debugBuild = false, applicationId = "io.github.thisisartman.collectibles.dev"))
    }

    @Test
    fun picksTheCatalogueStationsFirst() {
        val items = listOf(
            item("a", ItemType.EKI_STAMP, "高崎駅"),
            item("urasa", ItemType.EKI_STAMP, "浦佐駅"),
            item("urasa-tag", ItemType.EKITAG, "浦佐駅"),
            item("nagaoka", ItemType.EKI_STAMP, "長岡駅"),
            item("yuzawa", ItemType.EKI_STAMP, "越後湯沢駅"),
            item("niigata", ItemType.EKI_STAMP, "新潟駅"),
            item("niigata-2", ItemType.EKI_STAMP, "新潟駅"),
        )
        val s = DevNotificationTests.pick(items)
        assertEquals("urasa", s.station?.id)
        assertEquals("urasa-tag", s.ekitag?.id)
        assertEquals(listOf("nagaoka", "yuzawa", "niigata"), s.nearby.map { it.id })
        assertEquals("yuzawa", s.routeFrom?.id)
        assertEquals("niigata", s.routeTo?.id)
    }

    @Test
    fun withoutTheNamedStationsAnyPlacesDo() {
        val items = listOf(
            item("nowhere", ItemType.EKI_STAMP, "無座標駅", lat = null),
            item("s1", ItemType.EKI_STAMP, "高崎駅"),
            item("t1", ItemType.EKITAG, "井野駅"),
            item("s2", ItemType.EKI_STAMP, "井野駅"),
            item("m1", ItemType.MANHOLE_CARD, "前橋市"),
            item("g1", ItemType.GOSHUIN, "榛名神社"),
        )
        val s = DevNotificationTests.pick(items)
        // A station that has its Ekitag beats the first one
        assertEquals("s2", s.station?.id)
        assertEquals("t1", s.ekitag?.id)
        // Three different places with a position, no Ekitag and not the station itself
        assertEquals(listOf("s1", "m1", "g1"), s.nearby.map { it.id })
        assertNull(s.routeFrom)
    }

    @Test
    fun nothingOnThePhoneGivesNoSamples() {
        val s = DevNotificationTests.pick(emptyList())
        assertNull(s.station)
        assertTrue(s.nearby.isEmpty())
    }

    @Test
    fun aRowSaysWhyItCannotPost() {
        assertEquals("Notifications are off for Meguri in the phone's settings", DevNotificationTests.blocked(false, true, true))
        assertEquals("Off in Settings › Notifications", DevNotificationTests.blocked(true, false, true))
        assertEquals("No sample place: the catalogue isn't on the phone yet", DevNotificationTests.blocked(true, true, false))
        assertEquals("other", DevNotificationTests.blocked(true, true, true, "other"))
        assertNull(DevNotificationTests.blocked(true, true, true))
    }

    @Test
    fun theTripRunsUntilTheEndOfToday() {
        val now = Calendar.getInstance().apply { set(2027, Calendar.JANUARY, 1, 9, 30, 12) }
        val end = Calendar.getInstance().apply { timeInMillis = DevNotificationTests.endOfDay(now.timeInMillis) }
        assertEquals(1, end.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, end.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, end.get(Calendar.MINUTE))
    }

    @Test
    fun theSampleRegionsAreSaitamaAndTokyo() {
        assertEquals(listOf("Saitama", "Tokyo"), DevNotificationTests.PACK_REGIONS.map { it.en })
    }

    @Test
    fun theSampleJobsAreABackupUnderWayAndAFinishedRestore() {
        val run = DevNotificationTests.SAMPLE_RUN
        assertEquals(DataJob.BACKUP, run.job)
        assertEquals(45, run.done)
        assertEquals(120, run.total)
        // The progress bar is drawn from the run, so it shows part way, not spinning
        assertEquals(45f / 120f, DataJobText.fraction(run)!!, 0.001f)
        val done = DevNotificationTests.sampleDone(1_000L)
        assertEquals(DataJob.RESTORE, done.job)
        assertTrue(done.ok)
        assertEquals(97, done.finds)
        assertFalse(DevNotificationTests.sampleFailed(1_000L).ok)
    }
}
