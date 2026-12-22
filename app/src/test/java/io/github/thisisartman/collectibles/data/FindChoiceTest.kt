package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Which find a photo of something already collected goes on (2026-12-22, Tokamachi). */
class FindChoiceTest {
    private val tz = TimeZone.getTimeZone("Asia/Tokyo")
    private fun at(h: Int, m: Int, day: Int = 22) = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis
    private val morning = Acquisition(id = "f", itemId = "st", acquiredAt = at(9, 48), via = Via.MANUAL, createdAt = at(9, 48))
    private val stamp = Photo(id = "p", acquisitionId = "f", contentUri = "x", role = PhotoKind.STAMP, takenAt = at(9, 48), createdAt = at(9, 48))

    @Test fun aSecondStampHoursLaterStartsItsOwnFind() {
        assertFalse(FindChoice.joins(morning, listOf(stamp), at(13, 59), timed = true, ItemType.EKI_STAMP, PhotoKind.STAMP, tz))
    }

    @Test fun aSecondEkitagHoursLaterStartsItsOwnFind() {
        val tag = stamp.copy(role = PhotoKind.EKITAG)
        assertFalse(FindChoice.joins(morning, listOf(tag), at(13, 58), timed = true, ItemType.EKITAG, PhotoKind.EKITAG, tz))
    }

    @Test fun aRetakeMinutesLaterOrAPlacePhotoOnTheVisitJoins() {
        assertTrue(FindChoice.joins(morning, listOf(stamp), at(9, 55), timed = true, ItemType.EKI_STAMP, PhotoKind.STAMP, tz))
        assertTrue(FindChoice.joins(morning, listOf(stamp), at(10, 10), timed = true, ItemType.EKI_STAMP, PhotoKind.PLACE, tz))
    }

    // Round 7 on the phone: card photos added to a card collected that morning went onto the morning find
    @Test fun aPhotoTakenHoursAfterTheFindIsAFindOfItsOwnThatDay() {
        assertFalse(FindChoice.joins(morning, listOf(stamp), at(13, 55), timed = true, ItemType.EKI_STAMP, PhotoKind.PLACE, tz))
        val card = stamp.copy(takenAt = at(9, 50))
        assertFalse(FindChoice.joins(morning, listOf(card), at(15, 0), timed = true, ItemType.MANHOLE_CARD, PhotoKind.STAMP, tz))
        // Within the visit: by the find's own time when its photos have none
        assertTrue(FindChoice.joins(morning, emptyList(), at(10, 5), timed = true, ItemType.MANHOLE_CARD, PhotoKind.STAMP, tz))
        assertFalse(FindChoice.joins(morning, emptyList(), at(11, 0), timed = true, ItemType.MANHOLE_CARD, PhotoKind.STAMP, tz))
        // A photo with only a day still joins that day; a catch-up with no times takes the day's photos
        assertTrue(FindChoice.joins(morning, listOf(card), at(12, 0), timed = false, ItemType.MANHOLE_CARD, PhotoKind.STAMP, tz))
        assertTrue(FindChoice.joins(morning.copy(via = Via.BULK, acquiredAt = at(12, 0)), emptyList(), at(16, 0), timed = true, ItemType.MANHOLE_CARD, PhotoKind.STAMP, tz))
    }

    @Test fun anotherDayStartsItsOwnFindAndNoDayJoins() {
        assertFalse(FindChoice.joins(morning, listOf(stamp), at(12, 0, day = 23), timed = false, ItemType.EKI_STAMP, PhotoKind.STAMP, tz))
        assertTrue(FindChoice.joins(morning, listOf(stamp), null, timed = false, ItemType.EKI_STAMP, PhotoKind.STAMP, tz))
    }

    @Test fun aPhotoTimedFindKeepsItsTimeAndIsNotACatchUp() {
        val f = FindChoice.newFind("n", "st", at(11, 17), timed = true, now = at(20, 0))
        assertEquals(at(11, 17), f.acquiredAt)
        assertEquals(Via.MANUAL, f.via)
        assertTrue(TripReport.hasTime(f))
    }

    @Test fun aCatchUpWithNoTimeIsBulk() {
        assertEquals(Via.BULK, FindChoice.newFind("n", "st", null, timed = false, now = at(20, 0)).via)
        assertEquals(Via.BULK, FindChoice.newFind("n", "st", at(12, 0), timed = false, now = at(20, 0)).via)
    }

    @Test fun tripReportCountsCatchUpsUnderCaughtUp() {
        val item = Item(id = "st", type = ItemType.EKI_STAMP, nameJa = "x", origin = Origin.USER, createdAt = 0, updatedAt = 0)
        val rows = listOf(ReportRow(morning, item), ReportRow(morning.copy(id = "b", via = Via.BULK), item))
        val l = TripReport.lines(rows)
        assertEquals(1, l.timed.size)
        assertEquals(1, l.caughtUp)
        assertEquals(2, l.total)
    }
}
