package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CollectionType

/**
 * Which tag? (owner, 2026-12-15, board 13 A): the line, the design and a note in one sheet, saved with one button.
 * The line read from the screenshot is picked already, and still shown so it can be changed.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WhichTagSheet(
    stationName: String,
    lines: List<String>,
    guessed: String?,
    reading: Boolean,
    designs: List<CollectionType>,
    ja: Boolean,
    onNewDesign: (String) -> Unit,
    onSave: (line: String?, sub: String?, note: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var line by rememberSaveable { mutableStateOf<String?>(null) }
    var other by rememberSaveable { mutableStateOf(false) }
    var otherText by rememberSaveable { mutableStateOf("") }
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf(false) }
    // The guess picks a line once it arrives, unless one was picked by hand meanwhile
    LaunchedEffect(guessed) { if (guessed != null && line == null && !other) line = guessed }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.tag_which_title), style = MaterialTheme.typography.titleLarge)
                Text(stationName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.tag_line), style = MaterialTheme.typography.labelLarge)
                if (reading) Text(stringResource(R.string.tag_line_reading), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lines.forEach { l ->
                        FilterChip(selected = !other && line == l, onClick = { other = false; line = if (line == l) null else l }, label = { Text(l) })
                    }
                    FilterChip(selected = other, onClick = { other = !other }, label = { Text(stringResource(R.string.tag_line_other)) })
                }
                if (other) OutlinedTextField(otherText, { otherText = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.tag_line_other_hint)) })
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.tag_design), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sub == null, onClick = { sub = null }, label = { Text(stringResource(R.string.tag_design_regular)) })
                    designs.forEach { d ->
                        FilterChip(selected = sub == d.id, onClick = { sub = d.id }, label = { Text(if (ja) d.nameJa ?: d.name else d.name) })
                    }
                    AssistChip(onClick = { naming = true }, label = { Text(stringResource(R.string.tag_design_new)) },
                        leadingIcon = { Icon(Icons.Outlined.Add, null) })
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.edit_notes)) }, minLines = 2)
                Spacer(Modifier.height(12.dp))
            }
            // Pinned, so Save stays on screen with the keyboard up
            Button(
                onClick = { onSave(if (other) otherText.trim().ifEmpty { null } else line, sub, note.trim().ifEmpty { null }) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            ) { Text(stringResource(R.string.edit_save)) }
        }
    }
    if (naming) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(R.string.tag_design_new_title)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.tag_design_new_hint)) }) },
            confirmButton = { TextButton(onClick = { onNewDesign(name.trim()); naming = false }, enabled = name.isNotBlank()) { Text(stringResource(R.string.tag_add)) } },
            dismissButton = { TextButton(onClick = { naming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
