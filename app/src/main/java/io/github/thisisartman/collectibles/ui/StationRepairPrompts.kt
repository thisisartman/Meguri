package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.StationRepair
import java.util.Date

/**
 * The station repair's questions (owner, 2026-12-22), one at a time over the app: "Link 'Tokamachi Station' to
 * 十日町駅?", then for a station with several lines, which line each photo of its old finds is (as the Ekitag's
 * "Which line?" sheet asks). Each is asked once; Keep apart and Leave as is are remembered.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StationRepairPrompts(vm: MainViewModel) {
    val q by vm.repair.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val questions = q ?: return
    val ja = isJapanese()
    val items = remember(questions) { questions.data.items.associateBy { it.id } }
    val link = questions.links.firstOrNull()
    if (link != null) {
        val user = items[link.userItemId] ?: return
        val cat = items[link.catalogItemId] ?: return
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.repair_link_title, user.displayName(ja), cat.displayName(ja))) },
            text = { Text(stringResource(R.string.repair_link_text)) },
            confirmButton = { TextButton(onClick = { vm.answerLink(link, true) }) { Text(stringResource(R.string.repair_link_yes)) } },
            dismissButton = { TextButton(onClick = { vm.answerLink(link, false) }) { Text(stringResource(R.string.repair_link_no)) } },
        )
        return
    }
    // One station at a time: every old find there in one sheet
    val station = questions.regroups.firstOrNull()?.stationItemId ?: return
    val here = questions.regroups.filter { it.stationItemId == station }
    val entries = here.flatMap { it.entries }
    val picked = remember(questions) { mutableStateMapOf<String, String>().apply { entries.forEach { e -> e.preset?.let { put(e.photo.id, it) } } } }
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
    // Answered by its buttons only: a swipe does not hide it
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden })
    ModalBottomSheet(onDismissRequest = {}, sheetState = state) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.repair_lines_title), style = MaterialTheme.typography.titleLarge)
                Text(items[station]?.displayName(ja).orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                OutlinedButton(onClick = { vm.answerLines(here, null) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.repair_lines_leave)) }
                Button(
                    onClick = { vm.answerLines(here, picked.toMap()) },
                    enabled = entries.all { picked[it.photo.id] != null },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.edit_save)) }
            }
        }
    }
}
