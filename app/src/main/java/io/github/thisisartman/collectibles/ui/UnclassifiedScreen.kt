package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.StationRepair
import io.github.thisisartman.collectibles.data.Unclassified
import java.util.Date

/**
 * Unclassified finds (owner, 2026-12-22), opened from its row on My Book: the station repair's questions as a quiet
 * list, in place of questions over the app at start. A spot of your own that matches a catalogue station has Link and
 * Keep apart on its row; a station whose old finds need a line opens the Which line is each? sheet. An answered one
 * leaves the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnclassifiedScreen(vm: MainViewModel, onBack: (() -> Unit)?, inSheet: Boolean = false) {
    val q by vm.repair.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val ja = isJapanese()
    val entries = remember(q) { q?.let { Unclassified.entries(it.links, it.regroups) }.orEmpty() }
    val items = remember(q) { q?.data?.items.orEmpty().associateBy { it.id } }
    var openStation by rememberSaveable { mutableStateOf<String?>(null) }
    // Custom spots whose place a region brought (owner, 2027-01-02), asked here too, before the station questions
    val offers by vm.customOffers.collectAsStateWithLifecycle()
    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        if (inSheet) WideSheetTitle(stringResource(R.string.book_unclassified), onBack)
        else TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(stringResource(R.string.book_unclassified)) },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (entries.isEmpty() && offers.isEmpty()) {
            Text(stringResource(R.string.unclassified_done), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Text(
            stringResource(R.string.unclassified_text), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(Modifier.weight(1f, fill = !inSheet), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(offers, key = { "merge:" + it.match.key }) { o ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.custom_merge_q_region, o.target.displayName(ja), o.spot.displayName(ja)), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.custom_merge_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.answerCustom(o.match, false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.custom_merge_no)) }
                        Button(onClick = { vm.answerCustom(o.match, true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.custom_merge_yes)) }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            items(entries, key = { it.key }) { e ->
                when (e) {
                    is Unclassified.Entry.Link -> {
                        val user = items[e.link.userItemId]
                        val cat = items[e.link.catalogItemId]
                        if (user != null && cat != null) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            // The person's own name for it, then the catalogue station's Japanese and English names once each (round 6)
                            Text(stringResource(R.string.repair_link_title, user.displayName(ja), Unclassified.stationNames(cat.nameJa, cat.nameRomaji)), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.repair_link_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { vm.answerLink(e.link, false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.repair_link_no)) }
                                Button(onClick = { vm.answerLink(e.link, true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.repair_link_yes)) }
                            }
                        }
                    }
                    is Unclassified.Entry.Lines -> ListItem(
                        headlineContent = { Text(items[e.stationItemId]?.displayName(ja).orEmpty()) },
                        supportingContent = { Text(pluralStringResource(R.plurals.unclassified_lines, e.photos, e.photos)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        modifier = Modifier.tapShape { openStation = e.stationItemId },
                    )
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    val station = openStation
    val questions = q
    if (station != null && questions != null) {
        val here = Unclassified.lines(entries, station)
        // Answered (or gone after a restore): the sheet closes, the row has left the list
        if (here == null) openStation = null
        else RepairLinesSheet(
            questions, here, lines,
            onLeave = { vm.answerLines(here.regroups, null); openStation = null },
            onClose = { openStation = null },
            onSave = { picked -> vm.answerLines(here.regroups, picked); openStation = null },
        )
    }
}

/**
 * Which line is each photo of one station's old finds (as the Ekitag's "Which line?" sheet asks). Save splits them;
 * Leave as is keeps them as they are; a swipe down closes it and the station stays on the list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RepairLinesSheet(
    questions: io.github.thisisartman.collectibles.data.CollectionRepository.RepairQuestions,
    station: Unclassified.Entry.Lines, lines: List<Line>,
    onLeave: () -> Unit, onClose: () -> Unit, onSave: (Map<String, String>) -> Unit,
) {
    val ja = isJapanese()
    val items = remember(questions) { questions.data.items.associateBy { it.id } }
    val entries = station.regroups.flatMap { it.entries }
    val picked = remember(station.key) { mutableStateMapOf<String, String>().apply { entries.forEach { e -> e.preset?.let { put(e.photo.id, it) } } } }
    fun lineLabel(l: Line) = if (ja) l.nameJa else l.nameRomaji ?: l.nameJa
    val byId = lines.associateBy { it.id }
    val stampName = stringResource(R.string.type_eki)
    val tagName = stringResource(R.string.type_ekitag)
    fun label(o: StationRepair.Option): String = when {
        o.lineIds.isNotEmpty() -> o.lineIds.mapNotNull { byId[it]?.let(::lineLabel) }.joinToString(if (ja) "・" else ", ").ifEmpty { stampName }
        o.lineName != null -> lines.firstOrNull { it.nameJa == o.lineName || it.nameRomaji == o.lineName }?.let(::lineLabel) ?: o.lineName
        else -> if (o.type == ItemType.EKITAG) tagName else stampName
    }
    val time = remember { Dates.timeFormat() }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = state) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.repair_lines_title), style = MaterialTheme.typography.titleLarge)
                Text(items[station.stationItemId]?.displayName(ja).orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.repair_lines_text), style = MaterialTheme.typography.bodyMedium)
                entries.forEach { e ->
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhotoThumb(e.photo.contentUri, 64.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(kindLabel(ItemType.EKI_STAMP, e.photo.role)), style = MaterialTheme.typography.labelLarge)
                            e.photo.takenAt?.let { Text(shortDateText(it) + sep() + time.format(Date(it)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        e.options.forEach { o ->
                            FilterChip(selected = picked[e.photo.id] == o.itemId, onClick = { picked[e.photo.id] = o.itemId }, label = { Text(label(o)) })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            // Pinned, as on Which line?
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onLeave, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.repair_lines_leave)) }
                Button(
                    onClick = { onSave(picked.toMap()) },
                    enabled = entries.all { picked[it.photo.id] != null },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.edit_save)) }
            }
        }
    }
}
