package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.OpeningHours.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * More of the real hours texts in the region packs (v2.3.1), each shape with its own texts (2026-12-31): exceptions
 * after ただし, dotted day lists, nth weekdays with a holiday rule, labelled day kinds, a season that only closes
 * earlier, and the texts that must stay as written because a reading could say "open" at a closed door.
 *
 * Days used: 2026-10-12 and 2026-11-23 are holiday Mondays; 2026-09-21 to 09-23 are three holidays in a row.
 */
class OpeningHoursShapesTest {
    private fun read(h: String, c: String? = null): OpeningHours.Schedule = assertNotNull(h, OpeningHours.parse(h, c)).let { OpeningHours.parse(h, c)!! }
    private fun at(day: String, time: String = "12:00") = LocalDateTime.parse(day + "T" + time)
    private fun closedOn(h: String, vararg days: String) {
        val s = read(h); days.forEach { assertEquals("$h, $it", Status.ClosedToday, OpeningHours.status(s, at(it))) }
    }
    private fun openOn(h: String, vararg days: String) {
        val s = read(h)
        days.forEach { val st = OpeningHours.status(s, at(it)); assertTrue("$h, $it: $st", st is Status.OpenUntil || st == Status.OpenToday) }
    }
    private fun until(h: String, day: String, time: String, close: String) =
        assertEquals("$h, $day $time", Status.OpenUntil(LocalTime.parse(close)), OpeningHours.status(read(h), at(day, time)))

    // Aichi, Kyoto, Osaka: "9:00～17:00 ただし、年末年始はお休みです" (the exception is the closed days)

    @Test fun exceptionsAfterTadashiAreTheClosedDays() {
        val yearEnd = "9：00～17：00 ただし、年末年始はお休みです"
        closedOn(yearEnd, "2026-12-30", "2027-01-03"); openOn(yearEnd, "2026-12-28", "2027-01-04", "2026-11-21")
        until(yearEnd, "2026-11-18", "16:00", "17:00")
        val monday = "10：00～17：00 ただし、月曜日と年末年始（12/29〜1/3）はお休みです"
        closedOn(monday, "2026-11-16", "2026-11-23"); openOn(monday, "2026-11-17")
        closedOn("9:00～17:00 ただし、年末年始（12月29日～1月3日）は配布を行っていません", "2027-01-03")
        val moved = "9:30～16:30 ただし、月曜日（祝日の場合は翌平日）、年末年始（12/29～1/3）はお休みです"
        closedOn(moved, "2026-11-16", "2026-10-13"); openOn(moved, "2026-10-12")
        val unlessHoliday = "9：00～17：00 ただし、毎週月曜日（祝日を除く）、年末年始、臨時休館日はお休みです"
        closedOn(unlessHoliday, "2026-11-16"); openOn(unlessHoliday, "2026-11-23", "2026-11-17")
        assertTrue(read(unlessHoliday).approximate)
        val weekend = "8：45～17：00 ただし、土日、祝日、年末年始はお休みです"
        closedOn(weekend, "2026-11-21", "2026-11-22", "2026-11-23"); openOn(weekend, "2026-11-24")
        // "休館日は、… です" says the same thing
        val museum = "9：30～17：00（入館は16：30まで） ただし休館日は、毎週水曜日（水曜日が休日の場合は翌日）及び年末年始（12/29～1/3）です"
        closedOn(museum, "2026-11-18", "2026-09-24"); openOn(museum, "2026-09-23")
    }

    @Test fun anExplicitYearEndRangeIsTheOnlyYearEndClosing() {
        val short = "9：00～18：00 ただし、年末年始（12/31～1/1）はお休みです"
        openOn(short, "2026-12-30", "2027-01-02"); closedOn(short, "2026-12-31", "2027-01-01")
        val nextYear = "10:00～18:00 ただし、毎月第2水曜日（祝日にあたる場合は翌日）及び年末年始（12月29日～翌1月3日）はお休みです"
        closedOn(nextYear, "2026-11-11", "2027-01-03"); openOn(nextYear, "2026-11-18", "2027-01-04")
        closedOn("9：00～17：00（年中無休 12月28日～1月4日のみ休園）", "2026-12-28"); openOn("9：00～17：00（年中無休 12月28日～1月4日のみ休園）", "2026-12-27")
        val hyphen = "10:00～18:00 ただし、年末年始（12/29-1/3）はお休みです"
        closedOn(hyphen, "2027-01-03"); openOn(hyphen, "2027-01-04")
        val kara = "10:00～17:00 ただし、月曜日（その日が祝日に当たる時は翌平日）、12/29から1/3まではお休みです"
        closedOn(kara, "2026-10-13", "2026-12-30"); openOn(kara, "2026-10-12")
        until("9：00－17：00 ただし、年末年始はお休みです", "2026-11-18", "12:00", "17:00")
    }

    @Test fun dottedWeekendIsOpenEveryDay() {
        openOn("8:30～17:00（土・日・祝日を含む）", "2026-11-21", "2026-11-22", "2026-11-23")
        val yearEnd = "9:00～17:00 （土・日・祝日含む。年末年始は配布しません。）"
        openOn(yearEnd, "2026-11-21"); closedOn(yearEnd, "2026-12-30")
        openOn("8:30～17:00 （土・日・祝日を含む）水源管理所玄関のインターホンを押してください。", "2026-11-22")
        // A vending machine: open all day, every day
        val machine = OpeningHours.parse("24時間(自動配布機) （土・日・祝日を含む）", null)!!
        assertEquals(Status.OpenToday, OpeningHours.status(machine, at("2026-11-22", "03:00")))
        assertEquals(Status.OpenToday, OpeningHours.status(machine, at("2026-11-18", "23:59")))
    }

    @Test fun nthWeekdaysWithAHolidayRule() {
        val h = "9:00～17:00（第2・第4月曜（祝日なら翌日）、12/29～1/3を除く）"
        closedOn(h, "2026-12-14", "2026-12-28"); openOn(h, "2026-12-21", "2026-12-07")
        // 10/12, the 2nd Monday, is Sports Day: open, and closed on Tuesday instead
        openOn(h, "2026-10-12"); closedOn(h, "2026-10-13"); openOn(h, "2026-10-14")
        assertFalse(read(h).approximate)
        val open = "9:00～17:00（第1・第3月曜（休日は開館）、12/29～1/3を除く）"
        closedOn(open, "2026-11-02", "2026-11-16"); openOn(open, "2026-09-21", "2026-11-09")
        assertFalse(read(open).approximate)
        closedOn("9:00～20:00（第1・第3・第5月曜（祝休日なら翌日）、12/29～1/3を除く）", "2026-11-30")
        closedOn("8:45～16:30（第2水曜（祝日なら翌営業日）、1/1～1/3を除く）", "2026-11-11")
        closedOn("9:00～17:00（第1・第3月曜、祝日、振替休日、12/29～1/3、臨時休館日を除く）", "2026-11-02", "2026-11-23")
        val comma = "9:00〜21:00 ただし、第2・第4月曜日（祝日のときは翌日）、年末年始（12/29〜1/3）はお休みです"
        closedOn(comma, "2026-11-09"); openOn(comma, "2026-11-16")
    }

    @Test fun weekdayHolidayWordings() {
        // Closed that weekday; when it is a holiday, the day after instead
        listOf(
            "9:00～18:00（火曜（祝日・振替休日なら翌日）を除く）" to ("2026-09-22" to "2026-11-17"),
            "9:00〜17:30 ただし、毎週月曜日（祝休日の場合はその翌日）、年末年始（12/29～1/3）はお休みです。" to ("2026-10-12" to "2026-10-13"),
            "9:00～17:15 ただし、毎週月曜日（月曜が休日の場合は次の日）、年末年始（12/29～1/3）はお休みです" to ("2026-10-12" to "2026-10-13"),
            "9:00～16：30 ただし、毎週月曜日（祝日・休日の場合は翌平日）及び年末年始（12月29日～1月3日）はお休みです" to ("2026-10-12" to "2026-10-13"),
            "9:30～16:30 ただし、月曜日（月曜日が祝日の場合は翌日）、年末年始はお休みです" to ("2026-10-12" to "2026-10-13"),
            "10:00～18:00 ただし、火曜日休館（祝日の場合は翌平日）、年末年始はお休みです" to ("2026-09-22" to "2026-11-17"),
            "9：30～17：00 ただし、水曜日（水曜日が祝休日の場合は開館、翌平日が休館となります）と年末年始はお休みです" to ("2026-09-23" to "2026-09-24"),
        ).forEach { (h, days) ->
            openOn(h, days.first); closedOn(h, days.second)
        }
        // Closed that weekday unless it is a holiday
        listOf(
            "9:00～16:30 ただし、月曜日（祝日の場合は開館）、年末年始、臨時休館はお休みです",
            "9：00～17：00 ただし、毎週月曜日（祝日の場合は開館）、年末年始はお休みです",
            "10：00～18：00 ただし、毎週木曜日（祝日を除く）、年末年始はお休みです",
        ).forEach { h -> if ("木" in h) { closedOn(h, "2026-11-19"); openOn(h, "2026-11-18") } else openOn(h, "2026-11-23") }
        closedOn("9：30～16：30 ただし、水曜日（祝日の場合は営業）はお休みです", "2026-11-18")
        openOn("9：30～16：30 ただし、水曜日（祝日の場合は営業）はお休みです", "2026-09-23")
        // Read before (2026-12-30) as closed on every holiday too; 祝日を除く means the holiday Monday is open
        openOn("10:00～17:00（月曜（祝日を除く）、12/29～1/3を除く）", "2026-10-12")
        closedOn("10:00～17:00（月曜（祝日を除く）、12/29～1/3を除く）", "2026-11-16")
        openOn("9:00～17:00（水曜（祝日を除く）、12/29～1/3を除く）", "2026-09-23", "2026-10-12")
    }

    @Test fun theDayAfterAHoliday() {
        val h = "9:00～17:00 ただし、毎週月曜日、祝日の翌日、年末年始（12月29日～1月3日）はお休みです"
        closedOn(h, "2026-11-24", "2026-02-12"); openOn(h, "2026-02-11", "2026-11-25")
        // 9/22 and 9/23 are holidays after holidays: open, as the text says (土日祝なら開館); 9/24 is closed
        val open = "9:00～17:00（月曜（祝日なら翌日）、祝日の翌日（土日祝なら開館）、第4火曜（祝日なら開館）、12/27～1/5を除く）"
        openOn(open, "2026-09-22", "2026-09-23"); closedOn(open, "2026-09-24", "2026-11-24")
        // The 4th Tuesday is closed unless it is a holiday
        closedOn(open, "2026-12-22")
        // A Saturday after a Friday holiday (3/20) is open: 土日は開園
        val park = "10:00～16:00（月曜・第3火曜（祝日なら翌日）、祝日の翌日（土日は開園）、12/27～1/5を除く）"
        closedOn(park, "2026-02-12", "2026-11-17"); openOn(park, "2026-03-21", "2026-11-18")
    }

    @Test fun labelledDayKinds() {
        val h = "【平日】9：00～17：30 【休日】9：00～17：00 ただし、年末年始（12/29～1/3）はお休みです"
        until(h, "2026-11-18", "17:15", "17:30")
        assertTrue(OpeningHours.status(read(h), at("2026-11-21", "17:15")) is Status.ClosedForToday)
        assertTrue(OpeningHours.status(read(h), at("2026-11-23", "17:15")) is Status.ClosedForToday) // a holiday Monday
        closedOn(h, "2026-12-30")
        val sunday = "【平日】9:00～16:00 【土祝】9:00～17：00 ただし、日曜日、年末年始は休みです"
        closedOn(sunday, "2026-11-22"); until(sunday, "2026-11-21", "16:30", "17:00")
        until("平日：8:30～17:00 土日祝日：10:00～16:00", "2026-11-21", "12:00", "16:00")
        until("【平日】9：00～16：00 【土日祝】9：00～16：00 ただし、年末年始（12/29～1/3）はお休みです", "2026-11-22", "12:00", "16:00")
    }

    @Test fun aBreakSplitsTheHours() {
        val h = "9：00～21：00（12：00～13：00、18：00～19：00は除く） ただし、毎週水曜日及び年末年始はお休みです"
        until(h, "2026-11-19", "11:00", "12:00")
        assertEquals(Status.OpensAt(LocalTime.of(13, 0)), OpeningHours.status(read(h), at("2026-11-19", "12:30")))
        assertEquals(Status.OpensAt(LocalTime.of(19, 0)), OpeningHours.status(read(h), at("2026-11-19", "18:30")))
        until(h, "2026-11-19", "19:30", "21:00")
        closedOn(h, "2026-11-18")
        val rest = "10：30～16：30 (休憩時間11:30～12:30) ただし、1/1～1/3はお休みです。また、臨時休業の場合があります。"
        assertEquals(Status.OpensAt(LocalTime.of(12, 30)), OpeningHours.status(read(rest), at("2026-11-19", "12:00")))
        assertTrue(read(rest).approximate)
        // Read before (2026-12-30) with the break as open hours
        assertEquals(Status.OpensAt(LocalTime.of(13, 0)), OpeningHours.status(read("平日 8:30～17:15（12:00～13:00を除く）"), at("2026-11-19", "12:30")))
    }

    @Test fun otherHoursForSomeKindsOfDay() {
        // Read before (2026-12-31) as closed on weekends, and open all winter
        val h = "8:30～17:15（土・日・祝日は9:00～16:00） ※冬期期間（例年12月～4月）は県道・市道閉鎖の為、配付はしていません。"
        until(h, "2026-11-18", "16:30", "17:15")
        until(h, "2026-11-21", "12:00", "16:00")
        assertTrue(OpeningHours.status(read(h), at("2026-11-23", "16:30")) is Status.ClosedForToday)
        closedOn(h, "2026-12-02", "2027-04-28"); openOn(h, "2027-05-06")
        assertTrue(read(h).approximate)
    }

    @Test fun smallerShapes() {
        val sunMon = "12:00～19:00（日・月・祝日、年末年始を除く）"
        closedOn(sunMon, "2026-11-22", "2026-11-16", "2026-11-23"); openOn(sunMon, "2026-11-17", "2026-11-21")
        closedOn("10:00～21:00（第2・第4水曜は配布なし）", "2026-11-11", "2026-11-25"); openOn("10:00～21:00（第2・第4水曜は配布なし）", "2026-11-18")
        val plain = "10：00～17：00 （入館は16：30まで） 毎週月曜日（月曜日が祝日の場合は翌日）と、年末年始（12/28～1/4）はお休みです"
        closedOn(plain, "2026-11-16", "2026-10-13", "2026-12-28"); until(plain, "2026-10-12", "12:00", "16:30")
        // Closed days of another building or a check day: read, with may vary
        val plaza = "9:30～17:00（祝日・休日、12/28～1/4、しのざき文化プラザの休館日を除く）"
        closedOn(plaza, "2026-11-23"); openOn(plaza, "2026-11-22"); assertTrue(read(plaza).approximate)
        listOf(
            "10：00～19：00 ただし、枚方モールの休館日はお休みです",
            "9:00～17:00（休館日（年末年始、館内清掃日など）を除く）",
            "平日・土 10:00～21:30／日祝 10:00～20:00（エキュート立川の営業時間で変わることあり）",
            "10:30～18:00（12/31～1/2、施設点検日（4月・11月の指定日）を除く）",
        ).forEach { h -> assertTrue(h, read(h).approximate) }
        until("平日・土 10:00～21:30／日祝 10:00～20:00（エキュート立川の営業時間で変わることあり）", "2026-11-22", "12:00", "20:00")
        closedOn("10:30～18:00（12/31～1/2、施設点検日（4月・11月の指定日）を除く）", "2027-01-01")
    }

    @Test fun aSeasonThatClosesEarlier() {
        val h = "9:00～17:30（12～2月は17:00まで、年末年始を除く）"
        assertTrue(OpeningHours.status(read(h), at("2026-12-02", "17:15")) is Status.ClosedForToday)
        until(h, "2026-11-18", "17:15", "17:30")
        until(h, "2027-02-24", "10:00", "17:00")
    }

    @Test fun lastEntryIsTheClosingTime() {
        // A stamp inside a museum: after the last entry there is no way in
        val h = "10:00～18:00（入館は17:30まで。月曜（祝日なら翌日）、12/28～1/4を除く）"
        until(h, "2026-11-18", "12:00", "17:30")
        assertTrue(OpeningHours.status(read(h), at("2026-11-18", "17:45")) is Status.ClosedForToday)
        until("9:00～17:00（最終入園16:30。水曜、12/29～1/1を除く）", "2026-11-19", "12:00", "16:30")
    }

    @Test fun closedDaysWeCantNameMayVary() {
        listOf(
            "9:00～17:00（建物の閉館日を除く）",
            "11:00～18:00（閉館日を除く）",
            "10:00～19:00（年末年始、棚卸などの臨時休業日を除く）",
            "9:30～18:30（年末年始、都庁点検日を除く）",
            "10:00～17:00（年中無休。メンテナンスや行事で休館あり）",
            "平日 10:00～19:30／土日祝 10:00～17:30（月曜（休日なら次の平日）、年末年始、特別整理期間を除く）",
        ).forEach { h -> assertTrue(h, read(h).approximate) }
        closedOn("9:00～16:00（平日のみ）", "2026-11-21")
        val weekdays = OpeningHours.parse("9:00～16:00（平日のみ） 土日・祝日・年末年始は配布しません", "土日・祝日・年末年始")!!
        assertEquals(Status.ClosedToday, OpeningHours.status(weekdays, at("2026-11-23")))
        assertEquals(Status.OpenUntil(LocalTime.of(16, 0)), OpeningHours.status(weekdays, at("2026-11-24")))
    }

    /**
     * Texts that must stay as written (2026-12-31): each has a part a reading would get wrong (other hours after ただし, a hand-out somewhere else, a day range, a moved day that may come before, a
     * season with its own closed days, labelled blocks with their own exceptions).
     */
    @Test fun trapsStayUnread() {
        listOf(
            "9:00～20:00 ただし、年末年始は9:30～18:00",
            "9：00～17：30 ただし、土日、祝日、年末年始は警備室で配布します",
            "9：00～17：00 ただし、6月～10月及び2月の月曜日はお休みです",
            "10:00～16:00（月曜（祝休日ならその直近の平日）、12/27～1/5を除く）",
            "9:00～16:00 （土・日・祝祭日および年末年始も配布します）",
            "10：00～15：00（年中無休） ただし、お盆、年末はお休みです",
            "【平日】8：30～17：15 ただし、土日祝日及び年末年始(12/29～1/3)はお休みです 【土日祝日】9：00～17：00 ただし、月曜日及び年末年始(12/29～1/3)はお休みです",
            "【平日】9：00〜17：30 【土日祝（月曜日は除く）】10：00〜17：00",
            "【火曜日～土曜日】9:30～20:30 【日曜日】9:30～16:30 ただし、休館日の月曜日（月曜日が祝日の場合は、翌平日）と年末年始はお休みです",
            "【月曜日以外】9：00～17：00 年末年始（12月29日～1月3日）はお休みです 【月曜日】9：00～16：00 祝日、年末年始（12月29日～1月3日）はお休みです",
            "平日 9:00～18:00（10～3月は17:00まで）／土日祝 10:00～15:00（月曜・木曜（祝日なら翌日）、年末年始を除く）",
            "10:00～19:00（土日祝は18:00まで） ただし、毎週月曜日（祝日の場合は火曜日）、国民の祝日の翌日、毎月最終の火曜日（祝日の場合は水曜日）、年末年始、特別整理日はお休みです。",
            "9:00～17:00（土曜、日曜以外の祝日を除く）",
            "9:00～17:00（月曜（祝日なら翌日も）、祝日、年末年始を除く）",
            "9:00～16:30（月曜（祝日なら翌日。11～3月は無休）、年末年始を除く）",
            "10:00～18:00（月曜を除く。年末年始は短縮）",
            "10:00～18:00 ただし、毎月1日（1日が土・日・祝日の場合は翌平日）及び年末年始（12/29-1/3）はお休みです",
            "9:00～17:00（GW期間は平日も配布）",
            "10:00～16:30（月曜（祝日なら火・水曜）、祝日の翌日（土日なら翌週火曜）、12/29～1/3、展示替えの臨時休館を除く）",
            "9:00～16:30（月曜（祝日は開館）、祝日の翌日（土日は開館）、第4金曜（企画展中は開館）、12/28～1/3を除く）",
            "①10:00～19:30 定休日　火曜日; ②（平日）9:00～16:00 （土・日・祝）9:00～17:00",
            "【平日】 8：45～16：00（水曜日は8：45～20：00） 【休日】 8：30～17：15",
            "9:00～17:00（土・日・祝日を含む） ※冬期間(12月～4月第一週まで)は大石ダムインフォメーションハウス閉館のため管理支所にて配布します。",
        ).forEach { h -> assertNull(h, OpeningHours.parse(h, null)) }
    }
}
