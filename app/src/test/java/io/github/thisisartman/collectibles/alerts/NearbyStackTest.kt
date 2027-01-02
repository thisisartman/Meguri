package io.github.thisisartman.collectibles.alerts

import io.github.thisisartman.collectibles.alerts.NearbyStack.Kind
import io.github.thisisartman.collectibles.alerts.NearbyStack.Summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * #363, option B (owner, 2026-12-31): Nearby alerts stack under one summary, "3 places nearby"; Get off, the
 * two-minute station alert, Travelling Alerts and the job notifications stay on their own.
 */
class NearbyStackTest {
    @Test fun `only nearby alerts and their Collected follow-up stack`() {
        assertEquals(NearbyStack.GROUP, NearbyStack.group(Kind.NEAR))
        // The Collected notification takes the alert's place, so it stays in the stack
        assertEquals(NearbyStack.GROUP, NearbyStack.group(Kind.LOGGED))
        for (k in listOf(Kind.GET_OFF, Kind.DWELL, Kind.TRIP, Kind.JOB, Kind.PHOTO, Kind.NUDGE, Kind.UPDATE, Kind.BACKUP)) {
            assertNull(k.name, NearbyStack.group(k))
        }
    }

    @Test fun `every alert that stays on its own is in a group of its own, never ungrouped`() {
        // Poco, 2027-01-01: Android bundled the ungrouped Get off and two-minute alerts into one card
        assertEquals(NearbyStack.GROUP, NearbyStack.groupOf(Kind.NEAR, 16))
        assertEquals(NearbyStack.GROUP, NearbyStack.groupOf(Kind.LOGGED, 24))
        val alone = listOf(Kind.GET_OFF to AlertNotifier.GET_OFF_ID, Kind.DWELL to 32, Kind.DWELL to 40, Kind.TRIP to AlertNotifier.TRIP_ID,
            Kind.JOB to 7217, Kind.PHOTO to 48, Kind.NUDGE to AlertNotifier.NUDGE_ID, Kind.UPDATE to AlertNotifier.UPDATE_ID,
            Kind.BACKUP to AlertNotifier.BACKUP_FAILED_ID, Kind.BACKUP to AlertNotifier.BACKUP_REMIND_ID)
        val groups = alone.map { (k, id) -> NearbyStack.groupOf(k, id) }
        assertEquals(groups.size, groups.toSet().size)
        assertTrue(groups.none { it == NearbyStack.GROUP })
        // They are never counted in the Nearby stack
        assertEquals(setOf(16), NearbyStack.stacked(mapOf(16 to NearbyStack.GROUP, 12 to groups.first(), 32 to groups[1])))
    }

    @Test fun `the summary has an id of its own, clear of every other notification`() {
        val taken = setOf(AlertNotifier.TRIP_ID, AlertNotifier.NUDGE_ID, AlertNotifier.UPDATE_ID, AlertNotifier.GET_OFF_ID,
            AlertNotifier.BACKUP_FAILED_ID, AlertNotifier.BACKUP_REMIND_ID, 7217)
        assertTrue(NearbyStack.SUMMARY_ID !in taken)
        // Item notifications start at 16
        assertTrue(NearbyStack.SUMMARY_ID < 16)
        assertTrue((0 until 500).map { AlertNotifier.notificationId("item$it") }.none { it == NearbyStack.SUMMARY_ID })
    }

    private val a = 100; private val b = 200; private val c = 300

    @Test fun `the stack counts its alerts, not the summary or other notifications`() {
        val active = mapOf(a to NearbyStack.GROUP, b to NearbyStack.GROUP, NearbyStack.SUMMARY_ID to NearbyStack.GROUP, AlertNotifier.GET_OFF_ID to null)
        assertEquals(setOf(a, b), NearbyStack.stacked(active))
    }

    @Test fun `a notification just posted or just removed counts before the phone lists it`() {
        val active = mapOf(a to NearbyStack.GROUP)
        assertEquals(setOf(a, b), NearbyStack.stacked(active, posted = b))
        assertEquals(emptySet<Int>(), NearbyStack.stacked(active, removed = listOf(a)))
        // The station alert takes an alert's place out of the stack
        assertEquals(setOf(b), NearbyStack.stacked(mapOf(a to NearbyStack.GROUP, b to NearbyStack.GROUP), removed = listOf(a)))
    }

    @Test fun `one alert shows alone, a second brings the summary`() {
        assertEquals(Summary.LEAVE, NearbyStack.summary(count = 1, shown = false))
        assertEquals(Summary.POST, NearbyStack.summary(count = 2, shown = false))
        assertEquals(Summary.POST, NearbyStack.summary(count = 3, shown = true))
    }

    @Test fun `the summary stays while one alert is left and goes with the last`() {
        // Taking the summary away would take its last alert with it, so it is updated instead
        assertEquals(Summary.POST, NearbyStack.summary(count = 1, shown = true))
        assertEquals(Summary.CANCEL, NearbyStack.summary(count = 0, shown = true))
        assertEquals(Summary.CANCEL, NearbyStack.summary(count = 0, shown = false))
    }

    @Test fun `an alert taken away never brings a summary back`() {
        // Clear all: the phone may still list two alerts for a moment after the summary went
        assertEquals(Summary.LEAVE, NearbyStack.summary(count = 2, shown = false, mayShow = false))
        assertEquals(Summary.POST, NearbyStack.summary(count = 2, shown = true, mayShow = false))
        assertEquals(Summary.CANCEL, NearbyStack.summary(count = 0, shown = true, mayShow = false))
    }

    @Test fun `the summary opens Nearby, and only the app's own pages open`() {
        assertEquals(NearbyStack.PAGE, io.github.thisisartman.collectibles.ui.AppRequest.openPage(NearbyStack.PAGE)?.page)
        assertNotNull(io.github.thisisartman.collectibles.ui.AppRequest.openPage(io.github.thisisartman.collectibles.ui.MoreStart.DATA))
        assertNull(io.github.thisisartman.collectibles.ui.AppRequest.openPage("settings"))
    }

    private fun plurals(path: String, name: String): Map<String, String> {
        val block = Regex("""<plurals name="$name">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).find(File(path).readText())
            ?.groupValues?.get(1) ?: return emptyMap()
        return Regex("""<item quantity="(\w+)">(.*?)</item>""").findAll(block).associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test fun `the summary says how many places, short, in English and Japanese`() {
        val en = plurals("src/main/res/values/strings.xml", "nearby_stack")
        val ja = plurals("src/main/res/values-ja/strings.xml", "nearby_stack")
        assertEquals("%d place nearby", en["one"])
        assertEquals("%d places nearby", en["other"])
        assertEquals("近くに%dか所", ja["other"])
    }
}
