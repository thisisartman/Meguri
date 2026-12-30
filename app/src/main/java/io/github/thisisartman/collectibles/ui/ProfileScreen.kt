package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.TripReport
import java.util.Calendar

/** Totals shown at the top of the profile page. */
data class ProfileTotals(val finds: Int, val kinds: Int, val today: Int)

/**
 * Finds counts every collection (duplicates too); today counts the finds made today. With [findTimes] (every find's
 * time) today is the one count Timeline and Trip report give ([TripReport.countOn], 2026-12-22); without, the items
 * collected today.
 */
fun profileTotals(rows: List<ItemRow>, now: Long = System.currentTimeMillis(), findTimes: List<Long>? = null): ProfileTotals {
    val start = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val got = rows.filter { it.collected }
    return ProfileTotals(
        finds = got.sumOf { it.findCount },
        kinds = got.map { it.item.type }.distinct().size,
        today = findTimes?.let { TripReport.countOn(it, TripReport.dayStart(now)) } ?: got.count { (it.lastAt ?: 0) >= start },
    )
}

/**
 * The top of My book (was the profile page, #72; merged into My book, owner 2026-11-08): the totals, then two squares
 * side by side (0.8.5, owner 2026-12-30): My Map, your finds on a small map, opening the full map; and Timeline, the
 * latest day with its count and a few of its finds, opening the Timeline ([onTimeline]; beside My book on a tablet,
 * [timelineSelected] while it shows there). The groups and their progress follow below, in My book's own sections.
 */
@Composable
fun BookSummary(vm: MainViewModel, nav: NavHostController, timelineSelected: Boolean = false, onTimeline: () -> Unit = { nav.openBookPage(BookPage.Timeline) }) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val times by vm.findTimes.collectAsStateWithLifecycle()
    val totals = remember(rows, times) { profileTotals(rows, findTimes = times) }
    val pins = remember(rows) { rows.filter { it.collected }.mapNotNull { it.toPin() } }
    // The Timeline's own days, from the same finds, so the square and the page agree
    val byId = remember(rows) { rows.associateBy { it.item.id } }
    val finds by remember { vm.findsBetween(0L, Long.MAX_VALUE) }.collectAsState(emptyList())
    val glance = remember(finds, byId, times) {
        val days = TimelineDays.byDay(
            finds.mapNotNull { f -> val at = f.find.acquiredAt ?: return@mapNotNull null; byId[f.find.itemId]?.let { at to it } },
            at = { it.first },
        )
        TimelineDays.glance(days, count = { TripReport.countOn(times, it) }, key = { it.second.item.id })
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Surface(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Total(totals.finds, pluralStringResource(R.plurals.profile_finds, totals.finds), Modifier.weight(1f))
                // Collections started (owner, 2026-11-08: "kinds" didn't say anything)
                val started = remember(rows) { rows.filter { it.collected }.map { r -> r.item.customTypeId ?: r.item.type.name }.distinct().size }
                Total(started, pluralStringResource(R.plurals.profile_collections, started), Modifier.weight(1f))
                Total(totals.today, stringResource(R.string.profile_today), Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val openMap = { nav.openMap(MapSection.COLLECTED) }
            // My Map: with no finds yet, the map without dots
            SummarySquare(stringResource(R.string.map_title_collected), selected = false, onClick = openMap, modifier = Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(SQUARE_BODY).clip(RoundedCornerShape(12.dp))) {
                    // With no finds there are no pins to frame: all of Japan, and framed afresh once the first find comes
                    androidx.compose.runtime.key(pins.isEmpty()) {
                        MeguriMap(pins, null, Modifier.fillMaxSize(), interactive = false, onPinTap = { openMap() }, onMapTap = openMap, memoryKey = null, inCard = true, startOnJapan = pins.isEmpty())
                    }
                }
            }
            SummarySquare(stringResource(R.string.timeline_title), selected = timelineSelected, onClick = onTimeline, modifier = Modifier.weight(1f)) {
                // The day at the top, a few of its finds at the bottom of the square
                Column(Modifier.fillMaxWidth().heightIn(min = SQUARE_BODY), verticalArrangement = Arrangement.SpaceBetween) {
                    if (glance == null) {
                        Text(stringResource(R.string.book_no_finds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                            Spacer(Modifier.width(8.dp))
                            Text(dateText(glance.start), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            pluralStringResource(R.plurals.timeline_count, glance.count, glance.count), Modifier.padding(start = 18.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (glance != null) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        glance.shown.forEach { (_, row) -> Mark(row, 30.dp) }
                        if (glance.more > 0) Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                            Text("+${glance.more}", Modifier.padding(horizontal = 6.dp, vertical = 8.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
        // Recently collected moved into each kind's page (B1, 2026-11-08)
        Spacer(Modifier.height(8.dp))
    }
}

/** How tall the small map and the Timeline's day are inside their squares. */
private val SQUARE_BODY = 120.dp

/** One of My book's two squares: its title and an arrow, then [content]; the whole square opens its page. */
@Composable
private fun SummarySquare(title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    // Surface's own onClick: the press stays inside its rounded square (#316)
    Surface(
        onClick = onClick, modifier = modifier.then(if (selected) Modifier.semantics { this.selected = true } else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.padding(end = 8.dp)) { content() }
        }
    }
}

@Composable
private fun Total(value: Int, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
