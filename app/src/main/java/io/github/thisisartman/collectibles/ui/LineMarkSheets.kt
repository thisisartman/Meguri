package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineHere

/**
 * Hidden lines (owner, 2027-01-02): a station's lines with nothing to collect there, from the page menu. Each opens its
 * line page; the icon at its end sets what is here ([LineMarkSheet]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenLinesSheet(lines: List<LineLabel>, ja: Boolean, onOpen: ((Line) -> Unit)?, onMark: (Line) -> Unit, onDismiss: () -> Unit) {
    // No half-open stop: one Back closes it however long the list
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 24.dp)) {
            Text(stringResource(R.string.lines_hidden), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.lines_hidden_sub), Modifier.padding(top = 4.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            lines.forEach { l ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        LineLabelRow(listOf(l), ja, onOpen?.let { o -> { line: Line -> onDismiss(); o(line) } }, marks = mapOf(l.line.id to LineHere(false, false)))
                    }
                    IconButton(onClick = { onMark(l.line) }) {
                        Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.line_mark_set_for, lineName(l.line, ja)), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/**
 * What is at one line at this station (owner, 2027-01-02): a station stamp and an Ekitag, each Here or Not here, over
 * the catalogue; Use the catalogue drops your mark. Not here for both moves the line to Hidden lines, Here moves it back.
 * [onSet] gets the stamp and Ekitag marks to keep (null: the catalogue's).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineMarkSheet(
    label: LineLabel, stationName: String, here: LineHere, ja: Boolean,
    onSet: (stamp: Boolean?, ekitag: Boolean?) -> Unit, onOpen: (() -> Unit)?, onDismiss: () -> Unit,
) {
    val stampMark = here.stamp.takeIf { here.stampMarked }
    val tagMark = here.ekitag.takeIf { here.ekitagMarked }
    // No half-open stop (second Poco pass, 2027-01-02): a mark adds Use the catalogue, the sheet grew past half the
    // screen, and the first Back only took it half open
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            // The line as on the page, without a tap: the sheet's title
            LineLabelRow(listOf(label), ja, onOpen = null, marks = mapOf(label.line.id to here))
            Text(
                stationName, Modifier.padding(top = 8.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MarkRow(R.drawable.ic_type_stamp, stringResource(R.string.line_mark_stamp), here.stamp, here.stampMarked,
                onPick = { onSet(it, tagMark) }, onCatalogue = { onSet(null, tagMark) })
            MarkRow(R.drawable.ic_type_ekitag, stringResource(R.string.type_ekitag), here.ekitag, here.ekitagMarked,
                onPick = { onSet(stampMark, it) }, onCatalogue = { onSet(stampMark, null) })
            if (onOpen != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                FilledTonalButton(onClick = { onDismiss(); onOpen() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.line_mark_open_line))
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarkRow(icon: Int, name: String, on: Boolean, marked: Boolean, onPick: (Boolean) -> Unit, onCatalogue: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(if (marked) R.string.line_mark_yours else R.string.line_mark_from_catalogue),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val choices = listOf(true to stringResource(R.string.line_mark_here), false to stringResource(R.string.line_mark_not_here))
            SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 220.dp)) {
                choices.forEachIndexed { i, (value, text) ->
                    SegmentedButton(selected = on == value, onClick = { onPick(value) }, shape = SegmentedButtonDefaults.itemShape(i, choices.size)) {
                        Text(text, maxLines = 1)
                    }
                }
            }
        }
        if (marked) TextButton(onClick = onCatalogue, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.line_mark_use_catalogue))
        }
    }
}
