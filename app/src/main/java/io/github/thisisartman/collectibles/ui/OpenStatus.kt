package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.format.TextStyle
import java.util.Locale
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.OpeningHours.Status
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One short line from the item's hours text, and whether it means you can't get it now; null when the text can't be read. */
data class OpenLine(val text: String, val closed: Boolean)

/** Japan time, whatever the phone's zone: the places are in Japan. */
private val JAPAN: ZoneId = ZoneId.of("Asia/Tokyo")
private val HM = DateTimeFormatter.ofPattern("H:mm")

/** The item's Open block now, worked out again only when its hours, closed days or number change, or the minute does. */
@Composable
fun openBlock(item: Item, now: LocalDateTime = LocalDateTime.now(JAPAN)): OpenBlock? =
    remember(item.hoursText, item.closedDays, item.placePhone, now.withSecond(0).withNano(0)) { OpenBlock.of(item, now) }

@Composable
fun openLine(item: Item, now: LocalDateTime = LocalDateTime.now(JAPAN)): OpenLine? = openLine(openBlock(item, now))

/**
 * The week's open days, Monday to Sunday, as in the Round 5 drawing: an open day in full colour, a closed day faint
 * and struck through, today in bold on a tint. Read aloud as one line ("Open: Mon, Tue…. Closed: Wed").
 */
@Composable
fun WeekRow(week: List<DayOpen>, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val name = { d: DayOpen -> d.day.getDisplayName(TextStyle.SHORT, locale) }
    val openDays = week.filter { it.open == true }.joinToString(", ", transform = name)
    val closedDays = week.filter { it.open == false }.joinToString(", ", transform = name)
    val said = listOfNotNull(
        openDays.ifEmpty { null }?.let { stringResource(R.string.open_week_open, it) },
        closedDays.ifEmpty { null }?.let { stringResource(R.string.open_week_closed, it) },
    ).joinToString(". ")
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        week.forEach { d ->
            val closed = d.open == false
            Text(
                name(d),
                Modifier.weight(1f)
                    .background(if (d.today) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (d.today) FontWeight.Bold else FontWeight.Normal,
                    textDecoration = if (closed) TextDecoration.LineThrough else null,
                ),
                color = when {
                    closed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    d.today -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** The status line of an Open block; null when its hours can't be read (then only the text and Call show). */
@Composable
fun openLine(block: OpenBlock?): OpenLine? {
    val status = block?.status ?: return null
    val line = when (status) {
        is Status.OpenUntil -> OpenLine(stringResource(R.string.open_until, status.close.format(HM)), false)
        is Status.OpensAt -> OpenLine(stringResource(R.string.open_at, status.open.format(HM)), true)
        is Status.ClosedForToday -> OpenLine(stringResource(R.string.open_closed_for_today), true)
        Status.ClosedToday -> OpenLine(stringResource(R.string.open_closed_today), true)
        Status.OpenToday -> OpenLine(stringResource(R.string.open_today), false)
    }
    return if (block.approximate) line.copy(text = line.text + stringResource(R.string.open_may_vary)) else line
}
