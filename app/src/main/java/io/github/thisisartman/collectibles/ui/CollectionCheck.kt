package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import kotlinx.coroutines.launch

/** Noon local time on the day of [ms]. */
internal fun noonOf(ms: Long): Long = java.util.Calendar.getInstance().apply {
    timeInMillis = ms; set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * Tick pages, one group per page, swiping left and right; manhole cards first (owner, 2026-11-07). Two uses:
 *
 * - Bulk add (0.8.5, owner 2026-12-30; from + › Add and the welcome screen's Add manually): the whole catalogue, a
 *   search on top that filters the tiles, and at the bottom the day they were collected (today until another is
 *   picked; the whole batch gets it) and Add. Each one is a find on that day, with no place.
 * - "Already went?" on a trip ([tripDay], #46, owner item 9): only the route's things ([only]), saved as got on the
 *   day picked at the top.
 *
 * Undo in the note after Add takes the batch back off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionCheckScreen(
    vm: MainViewModel,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    only: Set<String>? = null,
    tripDay: Boolean = false,
) {
    val bulk = !tripDay
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val stations by vm.lineStations.collectAsStateWithLifecycle()
    val customTypes = LocalCustomTypes.current
    val labels = CheckGroups.Labels(
        manhole = stringResource(R.string.type_manhole_plural), eki = stringResource(R.string.type_eki_plural),
        goshuin = stringResource(R.string.type_goshuin), dam = stringResource(R.string.type_dam_plural),
        museum = stringResource(R.string.type_museum_plural), roadside = stringResource(R.string.type_roadside_plural),
        placeCard = stringResource(R.string.type_place_card_plural), ferry = stringResource(R.string.type_ferry_plural),
        otherStations = stringResource(R.string.book_other_stations), custom = stringResource(R.string.type_custom),
    )
    val groups = remember(rows, lines, stations, ja, customTypes, only, labels) {
        CheckGroups.build(rows, lines, stations, only, ja, labels) { id -> customTypes[id]?.name }
    }
    // Bulk add's search: stations, cards, places; ticks stay while the search changes
    var query by rememberSaveable { mutableStateOf("") }
    val shownGroups = remember(groups, query) { CheckGroups.filter(groups, query) }
    // Ticks per item id, kept while you swipe between pages
    var ticked by rememberSaveable { mutableStateOf(setOf<String>()) }
    val pager = rememberPagerState { shownGroups.size }
    LaunchedEffect(query) { if (pager.pageCount > 0) pager.scrollToPage(0) }
    val scope = rememberCoroutineScope()
    val undoText = stringResource(R.string.undo)
    val context = androidx.compose.ui.platform.LocalContext.current
    // The day: today unless you pick another (noon, so a time zone change keeps the date)
    var dayMs by rememberSaveable { mutableStateOf(noonOf(System.currentTimeMillis())) }
    var pickDay by remember { mutableStateOf(false) }
    val save: () -> Unit = {
        val ids = ticked
        // On the day picked; every find has a date (#194)
        vm.markOn(ids, dayMs) { made ->
            ticked = emptySet()
            scope.launch {
                val text = if (bulk) context.resources.getQuantityString(R.plurals.bulk_added, made.size, made.size)
                else context.getString(R.string.check_added_count, made.size)
                val r = snackbar.showSnackbar(text, actionLabel = undoText, duration = SnackbarDuration.Long)
                if (r == SnackbarResult.ActionPerformed) vm.removeFinds(made)
            }
        }
    }

    Column(Modifier.fillMaxSize().then(if (bulk) Modifier.imePadding() else Modifier)) {
        TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(stringResource(if (tripDay) R.string.trip_already_title else R.string.bulk_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
            actions = {
                if (tripDay) androidx.compose.material3.AssistChip(
                    onClick = { pickDay = true },
                    label = { Text(dateText(dayMs)) },
                    leadingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.padding(end = 8.dp),
                )
            },
        )
        if (pickDay) {
            val state = androidx.compose.material3.rememberDatePickerState(
                initialSelectedDateMillis = Dates.pickerDay(dayMs),
                selectableDates = object : androidx.compose.material3.SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = Dates.notFuture(utcTimeMillis, System.currentTimeMillis())
                },
            )
            androidx.compose.material3.DatePickerDialog(
                onDismissRequest = { pickDay = false },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        state.selectedDateMillis?.let { dayMs = Dates.noonFromPicker(it) }
                        pickDay = false
                    }) { Text(stringResource(android.R.string.ok)) }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { pickDay = false }) { Text(stringResource(android.R.string.cancel)) } },
            ) { androidx.compose.material3.DatePicker(state) }
        }
        if (groups.isEmpty()) {
            Text(stringResource(R.string.check_nothing), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        if (bulk) TextField(
            value = query, onValueChange = { query = it.take(80) }, singleLine = true,
            placeholder = { Text(stringResource(R.string.onb_have_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nearby_search_clear)) }
            },
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        Text(
            stringResource(if (tripDay) R.string.trip_already_hint else R.string.bulk_hint),
            Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (shownGroups.isEmpty()) {
            Text(stringResource(R.string.edit_search_none), Modifier.weight(1f).fillMaxWidth().padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            val g = shownGroups[page]
            Column(Modifier.fillMaxSize()) {
                val have = g.rows.count { it.collected }
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.count, have + g.rows.count { !it.collected && it.item.id in ticked }, g.rows.size), style = MaterialTheme.typography.labelLarge)
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(96.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(g.rows, key = { it.item.id }) { r ->
                        val on = r.item.id in ticked
                        Column(
                            Modifier.tapShape(enabled = !r.collected, role = Role.Checkbox) {
                                ticked = if (on) ticked - r.item.id else ticked + r.item.id
                            }.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (r.collected || !on) Mark(r, 64.dp)
                                else Surface(Modifier.size(64.dp), shape = CircleShape, color = colorOf(r.item)) {
                                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, contentDescription = null, tint = LocalTypeColors.current.onSeal, modifier = Modifier.size(32.dp)) }
                                }
                                // Bulk add: what you have already carries a small check (mockup 5), and can't be ticked
                                if (bulk && r.collected) Surface(
                                    Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(22.dp),
                                    shape = CircleShape, color = MaterialTheme.colorScheme.primary,
                                ) {
                                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp)) }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                tileName(r.item.shortName(ja)), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = if (bulk && r.collected) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                            )
                        }
                    }
                }
            }
        }
        // Page dots: where you are among the groups
        if (shownGroups.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
            val shown = shownGroups.size.coerceAtMost(12)
            repeat(shown) { i ->
                val current = i == pager.currentPage.coerceAtMost(shown - 1)
                Surface(Modifier.padding(3.dp).size(if (current) 9.dp else 7.dp), shape = CircleShape,
                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant) {}
            }
        }
        if (bulk) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            // The day for the whole batch, and Add (mockups 5 and 6)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                val today = stringResource(R.string.bulk_today)
                val day = CheckGroups.dayLabel(dayMs, System.currentTimeMillis(), today) { Dates.day(context, it) }
                OutlinedButton(onClick = { pickDay = true }, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f, fill = false).heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.bulk_collected, day), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(12.dp))
                Button(enabled = ticked.isNotEmpty(), onClick = save, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (ticked.isEmpty()) stringResource(R.string.bulk_add_none) else pluralStringResource(R.plurals.bulk_add, ticked.size, ticked.size), maxLines = 1)
                }
            }
        } else Button(
            enabled = ticked.isNotEmpty(),
            onClick = save,
            modifier = Modifier.fillMaxWidth().padding(12.dp).heightIn(min = 48.dp),
        ) {
            Text(if (ticked.isEmpty()) stringResource(R.string.check_tick_some) else pluralStringResource(R.plurals.check_add, ticked.size, ticked.size))
        }
    }
}
