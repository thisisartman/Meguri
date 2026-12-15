package io.github.thisisartman.collectibles.alerts

import io.github.thisisartman.collectibles.data.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Two minutes at a station (board 11). */
class DwellRulesTest {
    private val stamp = DwellRules.Spot("s", ItemType.EKI_STAMP, 37.9122, 139.0613)
    private val tag = DwellRules.Spot("t", ItemType.EKITAG, 37.9125, 139.0615) // about 40 m away
    private val farTag = DwellRules.Spot("f", ItemType.EKITAG, 37.9300, 139.0613) // about 2 km away
    private val manhole = DwellRules.Spot("m", ItemType.MANHOLE_CARD, 37.9122, 139.0613)

    @Test fun askedOnlyAfterTwoMinutesInside() {
        val clock = DwellRules.Tracker()
        assertTrue(clock.update(setOf("s"), 0L).isEmpty())
        assertTrue(clock.update(setOf("s"), DwellRules.DWELL_MS - 1).isEmpty())
        assertEquals(setOf("s"), clock.update(setOf("s"), DwellRules.DWELL_MS))
    }

    @Test fun leavingStartsTheClockAgain() {
        val clock = DwellRules.Tracker()
        clock.update(setOf("s"), 0L)
        clock.update(emptySet(), 60_000L)
        assertTrue(clock.update(setOf("s"), DwellRules.DWELL_MS).isEmpty())
        assertEquals(setOf("s"), clock.update(setOf("s"), 60_000L + 2 * DwellRules.DWELL_MS))
    }

    @Test fun theStationsStampAndEkitagGoTogether() {
        val group = DwellRules.atStation(tag, listOf(stamp, tag, farTag, manhole))
        assertEquals(setOf("s", "t"), group.map { it.id }.toSet())
    }

    @Test fun theStampLeadsAndKindsReadEkitagThenStamp() {
        val group = listOf(tag, stamp)
        assertEquals("s", DwellRules.lead(group)?.id)
        assertEquals(listOf(ItemType.EKITAG, ItemType.EKI_STAMP), DwellRules.kinds(group))
        assertEquals("t", DwellRules.lead(listOf(tag))?.id)
        assertEquals(listOf(ItemType.EKITAG), DwellRules.kinds(listOf(tag)))
        assertNull(DwellRules.lead(emptyList()))
    }

    @Test fun onceADayPerStation() {
        val tz = TimeZone.getTimeZone("Asia/Tokyo")
        val morning = 1_765_670_400_000L // 2025-12-14 09:00 JST
        val today = DwellRules.dayKey(morning, tz)
        val tomorrow = DwellRules.dayKey(morning + 24 * 60 * 60_000L, tz)
        val group = listOf(stamp, tag)
        assertTrue(DwellRules.askedToday(group, mapOf("t" to today), today))
        assertFalse(DwellRules.askedToday(group, mapOf("t" to today), tomorrow))
        assertFalse(DwellRules.askedToday(group, emptyMap(), today))
    }

    @Test fun movingFastIsNotStaying() {
        // 200 m in 10 s is 72 km/h; 20 m in 10 s is walking
        assertTrue(DwellRules.fast(37.9122, 139.0613, 0L, 37.9140, 139.0613, 10_000L, 10f, 10f))
        assertFalse(DwellRules.fast(37.9122, 139.0613, 0L, 37.91238, 139.0613, 10_000L, 10f, 10f))
        // Too close in time to tell
        assertFalse(DwellRules.fast(37.9122, 139.0613, 0L, 37.9140, 139.0613, 2_000L, 10f, 10f))
    }

    @Test fun aJumpyPositionInsideTheStationIsNotFast() {
        // 55 m in 10 s would be 20 km/h, but each position is only good to 25 m: standing still
        assertFalse(DwellRules.fast(37.9122, 139.0613, 0L, 37.91270, 139.0613, 10_000L, 25f, 25f))
        // No accuracy given: 20 m each is assumed
        assertFalse(DwellRules.fast(37.9122, 139.0613, 0L, 37.91270, 139.0613, 10_000L))
    }

    @Test
    fun waitingWhileTheTwoMinutesRunThenNot() {
        val t = DwellRules.Tracker()
        assertFalse(t.waiting(0))
        t.update(setOf("a"), 0)
        assertTrue(t.waiting(60_000))
        t.update(setOf("a"), DwellRules.DWELL_MS)
        assertFalse(t.waiting(DwellRules.DWELL_MS))
        t.update(emptySet(), DwellRules.DWELL_MS + 1)
        assertFalse(t.waiting(DwellRules.DWELL_MS + 1))
    }
}
