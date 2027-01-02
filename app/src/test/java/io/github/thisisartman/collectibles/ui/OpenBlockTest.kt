package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.OpeningHours.Status
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Item pages, Task 2.1: what the Open block shows, from real hours texts in the region packs (v2.3.1, 2026-12-30).
 * Read hours give a status and the week's open days; hours that can't be read show as written, with no week, and
 * Call stays whenever there is a number.
 */
class OpenBlockTest {
    private fun item(hours: String?, closed: String? = null, phone: String? = null) = Item(
        id = "i", type = ItemType.MANHOLE_CARD, nameJa = "x", hoursText = hours, closedDays = closed, placePhone = phone,
        origin = Origin.SEED, createdAt = 0, updatedAt = 0,
    )
    private fun at(s: String) = LocalDateTime.parse(s)
    private val tue = at("2026-12-22T10:00")
    private val a001 = "10:00～17:00（水曜、年末年始を除く。営業日は施設に確認）"

    @Test fun checkWithThePlaceIsReadAsMayVary() {
        val b = OpenBlock.of(item(a001), at("2026-12-24T10:00"))!!
        assertEquals(Status.OpenUntil(LocalTime.of(17, 0)), b.status)
        assertTrue(b.approximate)
        assertEquals(a001, b.rawText)
    }

    @Test fun theWeekRowMarksWednesdayClosed() {
        val w = OpenBlock.of(item(a001), tue)!!.week!!
        assertEquals(DayOfWeek.entries.toList(), w.map { it.day })
        assertEquals(listOf(true, true, false, true, true, true, true), w.map { it.open })
        assertEquals(listOf(false, true, false, false, false, false, false), w.map { it.today })
    }

    @Test fun theExceptionStaysAsWrittenUnderTheStatus() {
        val h = "9：00～17：00 ただし、毎週月曜日（祝日を除く）、年末年始、臨時休館日はお休みです"
        val b = OpenBlock.of(item(h), tue)!!
        assertEquals(Status.OpenUntil(LocalTime.of(17, 0)), b.status)
        assertTrue(b.approximate) // 臨時休館日: "dates may vary"
        assertEquals(h, b.rawText)
        assertEquals(listOf(false, true, true, true, true, true, true), b.week!!.map { it.open })
    }

    @Test fun unreadHoursShowAsWrittenWithCallAndNoWeek() {
        val b = OpenBlock.of(item("要予約、詳しくはお問い合わせください", phone = "025-378-4101"), tue)!!
        assertNull(b.status); assertNull(b.week); assertFalse(b.approximate)
        assertEquals("要予約、詳しくはお問い合わせください", b.rawText)
        assertEquals("0253784101", b.phone)
    }

    @Test fun nothingToShowHidesTheBlock() {
        assertNull(OpenBlock.of(item(hours = null, closed = null, phone = null), tue))
        assertNull(OpenBlock.of(item(hours = " ", closed = "", phone = " "), tue))
        // A number alone still gives Call
        val call = OpenBlock.of(item(hours = null, phone = "+81 3-1234-5678"), tue)!!
        assertEquals("+81312345678", call.phone); assertNull(call.rawText); assertNull(call.week)
    }

    @Test fun hoursAndClosedDaysShowTogether() {
        val b = OpenBlock.of(item("", "（土日祝日及び年末年始は配布していません）"), tue)!!
        assertEquals("（土日祝日及び年末年始は配布していません）", b.rawText)
        assertEquals(Status.OpenToday, b.status)
        assertEquals(listOf(true, true, true, true, true, false, false), b.week!!.map { it.open })
        assertEquals("8:30～17:00\n土日祝", OpenBlock.of(item("8:30～17:00", "土日祝"), tue)!!.rawText)
    }

    /** The common shapes the reader takes, each with the week it gives: (hours, a day in the week, Mon..Sun open). */
    @Test fun commonShapesGiveTheirWeek() {
        val all = List(7) { true }
        listOf(
            Triple("9:00～17:00", "2026-12-22", all),
            Triple("8:30～17:00 （土日祝日を含む）", "2026-12-22", all),
            Triple("9:00～17:00（年中無休）", "2026-12-22", all),
            Triple("9:00～17:00（土日祝、年末年始を除く）", "2026-12-22", listOf(true, true, true, true, true, false, false)),
            Triple("平日 9:00～17:00", "2026-12-22", listOf(true, true, true, true, true, false, false)),
            // Year end: 12/28 open, 12/29 to 1/3 closed
            Triple("9:00～17:00（年末年始を除く）", "2026-12-30", listOf(true, false, false, false, false, false, false)),
            Triple("10:00～19:00（12/29～1/3を除く）", "2026-12-30", listOf(true, false, false, false, false, false, false)),
            // Sports Day Monday 2026-10-12: open that Monday, closed Tuesday instead
            Triple("9:00～16:30（月曜（祝日なら翌日）、年末年始を除く）", "2026-10-14", listOf(true, false, true, true, true, true, true)),
            // Labour Thanksgiving Monday 2026-11-23 is closed (祝日), and Wednesday and Thursday every week
            Triple("10:00～17:30（水曜、木曜、祝日、年末年始を除く。臨時休業あり）", "2026-11-25", listOf(false, true, false, false, true, true, true)),
            Triple("10:00～21:00（営業日は店舗のページで確認）", "2026-12-22", all),
            Triple("平日・土 9:00～21:00／日祝 9:00～18:00（第2木曜、月末、12/29～1/3は休館）", "2026-11-12", listOf(true, true, true, false, true, true, true)),
            // Read since 2026-12-31: the 2nd and 4th Monday, the exception after ただし, a weekend list with dots
            Triple("9:00～17:00（第2・第4月曜（祝日なら翌日）、12/29～1/3を除く）", "2026-12-14", listOf(false, true, true, true, true, true, true)),
            Triple("9：00～17：00 ただし、年末年始はお休みです", "2026-12-30", listOf(true, false, false, false, false, false, false)),
            Triple("8:30～17:00（土・日・祝日を含む）", "2026-12-22", all),
        ).forEach { (hours, day, open) ->
            val b = OpenBlock.of(item(hours), at(day + "T12:00"))
            assertNotNull(hours, b?.status)
            assertEquals(hours, open, b!!.week!!.map { it.open })
            assertEquals(hours, 1, b.week.count { it.today })
        }
    }

    /** Real texts the reader leaves as written (one per kind of wording it doesn't take): no status, no week, Call kept. */
    @Test fun unreadShapesKeepTheTextAndCall() {
        listOf(
            "①10:00～19:30 定休日　火曜日; ②（平日）9:00～16:00 （土・日・祝）9:00～17:00", // two counters
            "平日 9:00～17:00／土日祝・年末年始 10:00～15:00（土日祝・年末年始は予約が必要）",
            "9:00～17:00（土曜、日曜以外の祝日を除く）",
            "9:00～16:00（最終入場時間まで。季節で変わる）",
            "ダム施設見学に参加いただいた方にお渡ししています（ダム管理所での配布は行っていません）。",
        ).forEach { hours ->
            val b = OpenBlock.of(item(hours, phone = "0257-00-0000"), tue)!!
            assertNull(hours, b.status); assertNull(hours, b.week)
            assertEquals(hours, b.rawText)
            assertEquals("0257000000", b.phone)
        }
    }


    // Task 5.1: an Ekitag is collected on the phone, so its page has no Open block; a stamp with a number has one
    @Test fun anEkitagHasNoOpenBlock() {
        val tag = ItemPageTest.row("tag", ItemType.EKITAG, phone = "025-700-0000")
        assertNull(OpenBlock.forPage(PageOf.One(tag, null), tue))
        val stamp = ItemPageTest.row("stamp", ItemType.EKI_STAMP, phone = "025-700-0000")
        assertNotNull(OpenBlock.forPage(PageOf.One(stamp, null), tue))
    }

    @Test fun aDigitalCategoryOfYourOwnHasNoOpenBlockEither() {
        val own = ItemPageTest.row("own", ItemType.CUSTOM, phone = "025-700-0000", customTypeId = "c1")
        assertNull(OpenBlock.forPage(PageOf.One(own, null), tue, io.github.thisisartman.collectibles.data.CollectibleGroup.DIGITAL))
        assertNotNull(OpenBlock.forPage(PageOf.One(own, null), tue, io.github.thisisartman.collectibles.data.CollectibleGroup.STAMPS))
    }
}
