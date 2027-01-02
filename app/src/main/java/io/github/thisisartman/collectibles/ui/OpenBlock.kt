package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.OpeningHours
import java.time.DayOfWeek
import java.time.LocalDateTime

/** One day of the week row: whether the place is open that day (null when that day can't be read), and if it is today. */
data class DayOpen(val day: DayOfWeek, val open: Boolean?, val today: Boolean)

/**
 * What an item's Open block shows (item pages, spec "Open now and call"; plan Task 2.1): the status read from the
 * hours text, whether it may vary, the week's open days Monday to Sunday, the hours and closed days as written, and
 * the number Call dials. Hours the reader can't take keep their text and Call, with no status and no week.
 */
data class OpenBlock(
    val status: OpeningHours.Status?,
    val approximate: Boolean,
    val week: List<DayOpen>?,
    /** The hours text and closed days as written, one under the other; always shown, read or not. */
    val rawText: String?,
    /** Digits and "+" only, ready for the dialer. */
    val phone: String?,
) {
    companion object {
        /** Null when there is nothing to show: no hours, no closed days and no phone number. */
        fun of(item: Item, at: LocalDateTime): OpenBlock? {
            val raw = listOfNotNull(item.hoursText, item.closedDays).filter { it.isNotBlank() }.joinToString("\n").ifEmpty { null }
            val phone = item.placePhone?.filter { it.isDigit() || it == '+' }?.ifEmpty { null }
            if (raw == null && phone == null) return null
            val schedule = OpeningHours.parse(item.hoursText, item.closedDays)
            val today = at.toLocalDate()
            return OpenBlock(
                status = schedule?.let { OpeningHours.status(it, at) },
                approximate = schedule?.approximate == true,
                // The reader answers every day of a text it takes, so a day's open is never null today; an unread
                // text has no week at all
                week = schedule?.let { s -> OpeningHours.weekDays(s, today).map { (d, open) -> DayOpen(d.dayOfWeek, open, d == today) } },
                rawText = raw,
                phone = phone,
            )
        }
    }
}
