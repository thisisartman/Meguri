package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Calendar

/** Poco check, 2027-01-02: a row that makes visits on two days said only "New visit, 20 Dec 2026". */
class AddPhotosDaysTest {
    private fun at(y: Int, m: Int, d: Int, h: Int = 13): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis

    @Test fun `two days of one month share the month`() {
        assertEquals("20 and 21 Dec 2026", addpDays(listOf(at(2026, 12, 20), at(2026, 12, 21)), ja = false))
        assertEquals("2026年12月20日・21日", addpDays(listOf(at(2026, 12, 20), at(2026, 12, 21)), ja = true))
    }

    @Test fun `three days, in order, each once`() {
        assertEquals("20, 21 and 22 Dec 2026", addpDays(listOf(at(2026, 12, 22), at(2026, 12, 20), at(2026, 12, 21), at(2026, 12, 21, 18)), ja = false))
        assertEquals("2026年12月20日・21日・22日", addpDays(listOf(at(2026, 12, 22), at(2026, 12, 20), at(2026, 12, 21)), ja = true))
    }

    @Test fun `days across a month or year keep their own month`() {
        assertEquals("31 Dec 2026 and 1 Jan 2027", addpDays(listOf(at(2026, 12, 31), at(2027, 1, 1)), ja = false))
        assertEquals("2026年12月31日・2027年1月1日", addpDays(listOf(at(2026, 12, 31), at(2027, 1, 1)), ja = true))
    }

    @Test fun `two visits on one day are one day`() =
        assertEquals("20 Dec 2026", addpDays(listOf(at(2026, 12, 20, 9), at(2026, 12, 20, 15)), ja = false))

    private fun string(path: String, name: String): String? =
        Regex("""<string name="$name">(.*?)</string>""").find(File(path).readText())?.groupValues?.get(1)

    @Test fun `the line in English and Japanese`() {
        assertEquals("New visits, %1\$s", string("src/main/res/values/strings.xml", "addp_line_new_visits"))
        assertEquals("新しい訪問、%1\$s", string("src/main/res/values-ja/strings.xml", "addp_line_new_visits"))
    }
}
