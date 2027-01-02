package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Add photos' Collected picker opened on 31 Dec at 05:30 on 1 Jan in Japan (Poco, 2027-01-01): it was given the time
 * now, which the picker reads as a UTC day. It opens on today, or the photo's day, by the local calendar.
 */
class PickerStartTest {
    private val tokyo = TimeZone.getTimeZone("Asia/Tokyo")
    private fun utcDay(y: Int, m: Int, d: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, m - 1, d) }.timeInMillis
    private fun tokyoAt(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance(tokyo).apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

    @Test fun `with no day the picker opens on today by the local calendar`() {
        assertEquals(utcDay(2027, 1, 1), Dates.pickerStart(null, tokyoAt(2027, 1, 1, 5, 30), tokyo))
    }

    @Test fun `with a day the picker opens on it`() {
        assertEquals(utcDay(2026, 12, 29), Dates.pickerStart(tokyoAt(2026, 12, 29, 8, 0), tokyoAt(2027, 1, 1, 5, 30), tokyo))
    }
}
