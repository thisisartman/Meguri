package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.BuildConfig
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CatalogueReport
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.Report
import io.github.thisisartman.collectibles.data.ReportIssue
import io.github.thisisartman.collectibles.data.ReportKind
import io.github.thisisartman.collectibles.data.ReportWhen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The longest note a report takes. */
private const val NOTE_MAX = 300

/** How the form names each issue (the email uses [ReportIssue.mailText], in English). */
private fun ReportIssue.label(): Int = when (this) {
    ReportIssue.OUT_OF_STOCK -> R.string.report_issue_out_of_stock
    ReportIssue.HOURS_WRONG -> R.string.report_issue_hours_wrong
    ReportIssue.NOT_HERE -> R.string.report_issue_not_here
    ReportIssue.MAP_WRONG -> R.string.report_issue_map_wrong
    ReportIssue.OTHER, ReportIssue.OTHER_CORRECTION -> R.string.report_issue_other
    ReportIssue.NAME -> R.string.report_issue_name
    ReportIssue.PLACE -> R.string.report_issue_place
    ReportIssue.HOURS -> R.string.report_issue_hours
    ReportIssue.CODE_OR_SERIES -> R.string.report_issue_code
    ReportIssue.NEW_ITEM -> R.string.report_issue_new_item
    ReportIssue.NEW_PLACE -> R.string.report_issue_new_place
}

private fun ReportKind.title(): Int = when (this) {
    ReportKind.AVAILABILITY -> R.string.report_availability
    ReportKind.CORRECTION -> R.string.report_correction
    ReportKind.ADD -> R.string.report_add
}

private fun ReportKind.question(): Int = when (this) {
    ReportKind.AVAILABILITY -> R.string.report_what_availability
    ReportKind.CORRECTION -> R.string.report_what_correction
    ReportKind.ADD -> R.string.report_what_add
}

private enum class WhenChoice { NOW, UNTIL, BETWEEN }

/**
 * A report from an item's page (spec, "Report availability" and "Reporting"; 0.8.5): what is wrong, when (availability
 * only: now, until a day, or from one day to another), an optional note, then the phone's mail app opens with a ready
 * email in a fixed format ([CatalogueReport]). Nothing is sent by Meguri. [onSent] runs only once a mail app opened.
 * Typed work is asked about before the sheet closes, as in Send feedback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(item: Item, kind: ReportKind, onDismiss: () -> Unit, onSent: () -> Unit = {}) {
    val context = LocalContext.current
    var issue by rememberSaveable { mutableStateOf<ReportIssue?>(null) }
    var choice by rememberSaveable { mutableStateOf(WhenChoice.NOW) }
    // Days as epoch days, so they survive the phone turning
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var to by rememberSaveable { mutableStateOf<Long?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val changed = issue != null || note.isNotBlank() || choice != WhenChoice.NOW
    var askDiscard by remember { mutableStateOf(false) }
    val sheetState = rememberGuardedSheetState(changed = { changed }, onAsk = { askDiscard = true })
    if (askDiscard) DiscardChangesDialog(onDiscard = { askDiscard = false; onDismiss() }, onKeep = { askDiscard = false })

    val whenAt: ReportWhen? = when (choice) {
        WhenChoice.NOW -> ReportWhen.Now
        WhenChoice.UNTIL -> to?.let { ReportWhen.Until(LocalDate.ofEpochDay(it)) }
        WhenChoice.BETWEEN -> if (from != null && to != null) {
            val a = minOf(from!!, to!!)
            val b = maxOf(from!!, to!!)
            ReportWhen.Between(LocalDate.ofEpochDay(a), LocalDate.ofEpochDay(b))
        } else null
    }
    val days = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    fun dayText(d: Long?) = d?.let { LocalDate.ofEpochDay(it).format(days) } ?: context.getString(R.string.report_pick_day)

    picking?.let { which ->
        DateDialog(
            (if (which == "from") from else to)?.let { LocalDate.ofEpochDay(it).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() },
            onClose = { picking = null },
            allowFuture = true,
            title = stringResource(if (which == "from") R.string.report_from else R.string.report_until),
        ) { ms ->
            val day = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
            if (which == "from") from = day else to = day
        }
    }

    ModalBottomSheet(onDismissRequest = { if (changed) askDiscard = true else onDismiss() }, sheetState = sheetState) {
        // Send stays on screen under the form, above the keyboard (owner's rule, 2026-11-20)
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text(stringResource(kind.title()), style = MaterialTheme.typography.headlineSmall)
                Text(
                    CatalogueReport.label(item), Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(kind.question()), Modifier.padding(top = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall)
                ReportIssue.of(kind).forEach { i ->
                    Choice(stringResource(i.label()), issue == i) { issue = i }
                }
                if (kind == ReportKind.AVAILABILITY) {
                    Text(stringResource(R.string.report_when), Modifier.padding(top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall)
                    Choice(stringResource(R.string.report_when_now), choice == WhenChoice.NOW) { choice = WhenChoice.NOW }
                    Choice(stringResource(R.string.report_when_until), choice == WhenChoice.UNTIL) { choice = WhenChoice.UNTIL; if (to == null) picking = "to" }
                    if (choice == WhenChoice.UNTIL) Row(Modifier.padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { picking = "to" }, Modifier.heightIn(min = 48.dp)) { Text(dayText(to)) }
                    }
                    Choice(stringResource(R.string.report_when_between), choice == WhenChoice.BETWEEN) { choice = WhenChoice.BETWEEN; if (from == null) picking = "from" }
                    if (choice == WhenChoice.BETWEEN) Row(Modifier.padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { picking = "from" }, Modifier.heightIn(min = 48.dp)) { Text(dayText(from)) }
                        Text("–", Modifier.padding(horizontal = 8.dp))
                        OutlinedButton(onClick = { picking = "to" }, Modifier.heightIn(min = 48.dp)) { Text(dayText(to)) }
                    }
                }
                OutlinedTextField(
                    note, { note = it.take(NOTE_MAX) }, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 96.dp),
                    label = { Text(stringResource(R.string.report_note)) },
                    supportingText = { Text("${note.length} / $NOTE_MAX") },
                )
                Text(
                    stringResource(R.string.report_intro), Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (failed) Text(stringResource(R.string.feedback_no_mail_app), Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                enabled = issue != null && whenAt != null,
                onClick = {
                    val r = Report(
                        issue = issue ?: return@Button, whenAt = whenAt ?: return@Button, note = note, item = item,
                        appVersion = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")", today = LocalDate.now(),
                    )
                    if (Feedback.sendMail(context, CatalogueReport.subject(r), CatalogueReport.body(r))) { onSent(); onDismiss() } else failed = true
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.feedback_send)) }
        }
    }
}

/** One choice in a list: the whole row is the touch target. */
@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).tapShape(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
