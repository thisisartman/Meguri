package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.TripReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The Timeline's days (#301): each day's finds together, newest day first and newest find first within a day. */
object TimelineDays {
    data class Day<T>(val start: Long, val entries: List<T>)

    fun <T> byDay(entries: List<T>, at: (T) -> Long, tz: TimeZone = TimeZone.getDefault()): List<Day<T>> =
        entries.groupBy { TripReport.dayStart(at(it), tz) }.entries.sortedByDescending { it.key }
            .map { (day, list) -> Day(day, list.sortedByDescending(at)) }

    /** My Book's Timeline square: the latest day, its [count], up to [max] of its things (newest first) and how many more. */
    data class Glance<T>(val start: Long, val count: Int, val shown: List<T>, val more: Int)

    /**
     * The latest of [days] for the square (0.8.5, owner 2026-12-30), or null with no finds. [count] is the day's one count
     * ([TripReport.countOn]), as the Timeline's own day header gives it; a thing found twice that day shows once.
     */
    fun <T> glance(days: List<Day<T>>, count: (Long) -> Int, max: Int = 3, key: (T) -> Any): Glance<T>? {
        val day = days.firstOrNull() ?: return null
        val n = count(day.start)
        val shown = day.entries.distinctBy(key).take(max)
        return Glance(day.start, n, shown, (n - shown.size).coerceAtLeast(0))
    }
}

/** Where the Timeline's line runs, from the page's start edge, and the room the content leaves for it. */
private val LINE_X = 28.dp
private val LINE_ROOM = 52.dp

/**
 * Timeline (M6, #301): a line down the page through the days, newest first. Each day is a node with its date and how
 * many were collected (a tap opens its trip report); that day's finds sit beside the line with their times (every
 * find has a day since #194). All on one side: alternating sides left too little room for names at phone width.
 * [inSheet]: in My book's tablet sheet, with its compact title row; [open] opens a find there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    vm: MainViewModel, nav: NavHostController, onBack: (() -> Unit)?,
    inSheet: Boolean = false, open: (BookPage) -> Unit = { nav.openBookPage(it) },
) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val byId = remember(rows) { rows.associateBy { it.item.id } }
    val finds by remember { vm.findsBetween(0L, Long.MAX_VALUE) }.collectAsState(emptyList())
    val times by vm.findTimes.collectAsStateWithLifecycle()
    val days = remember(finds, byId) {
        TimelineDays.byDay(
            finds.mapNotNull { f -> val at = f.find.acquiredAt ?: return@mapNotNull null; byId[f.find.itemId]?.let { Triple(at, f.find, it) } },
            at = { it.first },
        )
    }
    val time = remember { Dates.timeFormat() }
    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        if (inSheet) WideSheetTitle(stringResource(R.string.timeline_title), onBack)
        else TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(stringResource(R.string.timeline_title)) },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (days.isEmpty()) {
            Text(stringResource(R.string.timeline_empty), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        // Strong enough to read as a line in both themes (owner review, 2026-12-01: outlineVariant was too faint)
        val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        val node = MaterialTheme.colorScheme.primary
        LazyColumn(Modifier.weight(1f, fill = !inSheet), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            days.forEachIndexed { d, day ->
                val lastDay = d == days.lastIndex
                item(key = "d${day.start}") {
                    // The day's node on the line: its date and count; the line comes down from the day above
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .timelineLine(line, from = if (d == 0) 0.5f else 0f, to = 1f)
                            .drawBehind {
                                val c = Offset(lineX(LINE_X.toPx(), size.width, layoutDirection), size.height / 2)
                                drawCircle(line, radius = 9.dp.toPx(), center = c)
                                drawCircle(node, radius = 7.dp.toPx(), center = c)
                            }
                            .tapShape { nav.navigate("trip-report?day=${day.start}") }
                            .padding(start = LINE_ROOM, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(dateText(day.start), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        // The one count, as Trip report and My book give it (2026-12-22)
                        val n = TripReport.countOn(times, day.start)
                        Text(pluralStringResource(R.plurals.timeline_count, n, n), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(day.entries, key = { _, e -> e.second.id }) { i, (at, find, row) ->
                    // The very last find ends the line at its middle
                    val end = if (lastDay && i == day.entries.lastIndex) 0.5f else 1f
                    TimelineRow(row, if (TripReport.hasTime(find)) time.format(Date(at)) else null, ja, Modifier.timelineLine(line, 0f, end).timelineDot(line)) {
                        // A find opens its own item, also at a place shared with others (owner, 2026-12-22)
                        Places.FindFocus.ask(row.item.id)
                        open(BookPage.Item(row.item.id))
                    }
                }
            }
        }
    }
}

/** The Timeline's line down this row, from [from] to [to] of its height (0 is the top). */
private fun Modifier.timelineLine(color: androidx.compose.ui.graphics.Color, from: Float, to: Float, x: Dp = LINE_X): Modifier = drawBehind {
    val px = lineX(x.toPx(), size.width, layoutDirection)
    drawLine(color, Offset(px, size.height * from), Offset(px, size.height * to), strokeWidth = 3.dp.toPx())
}

/** A find's small dot on the Timeline's line, level with the middle of its row, so each find hangs off its day. */
private fun Modifier.timelineDot(color: androidx.compose.ui.graphics.Color, x: Dp = LINE_X): Modifier = drawBehind {
    drawCircle(color, radius = 4.dp.toPx(), center = Offset(lineX(x.toPx(), size.width, layoutDirection), size.height / 2))
}

/** The line's x from the start edge, mirrored right to left. */
private fun lineX(x: Float, width: Float, dir: androidx.compose.ui.unit.LayoutDirection) =
    if (dir == androidx.compose.ui.unit.LayoutDirection.Rtl) width - x else x

@Composable
private fun TimelineRow(row: ItemRow, time: String?, ja: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).tapShape(onClick = onOpen).padding(start = LINE_ROOM, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(row, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(row.item.displayName(ja), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(kindName(row.item), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (time != null) Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
