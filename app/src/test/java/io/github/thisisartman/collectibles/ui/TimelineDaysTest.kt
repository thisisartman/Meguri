package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** The Timeline's days (#301): finds grouped by the local day, newest day first, newest find first within a day. */
class TimelineDaysTest {
    private val tokyo = TimeZone.getTimeZone("Asia/Tokyo")

    private fun at(day: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance(tokyo).apply {
        clear(); set(2026, Calendar.NOVEMBER, day, hour, minute)
    }.timeInMillis

    @Test fun `finds group by day, newest day and newest find first`() {
        val finds = listOf("a" to at(28, 9), "b" to at(30, 8), "c" to at(28, 17), "d" to at(30, 21))
        val days = TimelineDays.byDay(finds, { it.second }, tokyo)
        assertEquals(listOf(at(30, 0), at(28, 0)), days.map { it.start })
        assertEquals(listOf("d", "b"), days[0].entries.map { it.first })
        assertEquals(listOf("c", "a"), days[1].entries.map { it.first })
    }

    @Test fun `just before and just after midnight are two days`() {
        val finds = listOf("late" to at(29, 23, 59), "early" to at(30, 0, 0))
        val days = TimelineDays.byDay(finds, { it.second }, tokyo)
        assertEquals(2, days.size)
        assertEquals(listOf("early"), days[0].entries.map { it.first })
        assertEquals(listOf("late"), days[1].entries.map { it.first })
    }

    @Test fun `no finds, no days`() {
        assertEquals(0, TimelineDays.byDay(emptyList<Pair<String, Long>>(), { it.second }, tokyo).size)
    }

    // My Book's Timeline square (0.8.5): the latest day, its count, up to three of its finds and how many more
    @Test fun `the square shows the latest day with three of its finds and the rest as more`() {
        val finds = listOf("a" to at(28, 9), "b" to at(30, 8), "c" to at(30, 9), "d" to at(30, 10), "e" to at(30, 11), "f" to at(30, 12))
        val days = TimelineDays.byDay(finds, { it.second }, tokyo)
        val glance = TimelineDays.glance(days, count = { 5 }, key = { it.first })!!
        assertEquals(at(30, 0), glance.start)
        assertEquals(5, glance.count)
        assertEquals(listOf("f", "e", "d"), glance.shown.map { it.first })
        assertEquals(2, glance.more)
    }

    @Test fun `the square shows a thing found twice that day once`() {
        val finds = listOf("a" to at(30, 8), "a" to at(30, 9), "b" to at(30, 10))
        val days = TimelineDays.byDay(finds, { it.second }, tokyo)
        val glance = TimelineDays.glance(days, count = { 3 }, key = { it.first })!!
        assertEquals(listOf("b", "a"), glance.shown.map { it.first })
        assertEquals(1, glance.more)
    }

    @Test fun `with no finds the square has no day`() {
        assertEquals(null, TimelineDays.glance(emptyList<TimelineDays.Day<Pair<String, Long>>>(), count = { 0 }, key = { it.first }))
    }
}
