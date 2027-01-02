package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineHere
import io.github.thisisartman.collectibles.data.LineStation
import io.github.thisisartman.collectibles.data.StationOperators

/**
 * A station's lines as labels (item pages, Task 5.5; owner round 4 option A, answers 2026-12-26 and 2026-12-30): each
 * line through the station in its official colour (from OpenStreetMap through the packs, `Line.colour`), neutral where
 * none is given, side by side, every one opening its line page. There is no greyed "nothing to collect here" state:
 * on a station's page a line with nothing to collect leaves the list for Hidden lines (owner, 2027-01-02).
 */
data class LineLabel(val line: Line, val colour: Long?) {
    /** The colour the label is drawn in: the line's own, else neutral. */
    val drawn: Long get() = colour ?: NEUTRAL_LINE_COLOUR
}

/** One place for the owner's answers on line labels. */
object LineLabelChoices {
    /** Owner, 2026-12-30 (answer 7): lines with nothing to collect are not greyed; every label is drawn and opens. */
    const val GREY_EMPTY_LINES = false
}

/** The colour of a line with none given (owner, 2026-12-26: official colours where available, neutral otherwise). */
const val NEUTRAL_LINE_COLOUR = 0xFF6B7280

/** Every line with a station row for one of [placeIds], in the order [lines] comes (a `Line` has no order of its own). */
fun hereLines(placeIds: Set<String>, lines: List<Line>, stations: List<LineStation>): List<Line> =
    lines.filter { l -> stations.any { it.lineId == l.id && it.itemId in placeIds } }

/** The labels of the lines through the place, each in its colour. */
fun lineLabels(placeIds: Set<String>, lines: List<Line>, stations: List<LineStation>): List<LineLabel> =
    hereLines(placeIds, lines, stations).map { LineLabel(it, it.colour) }

/** Each thing's own lines among [here], by its id: a station has a stamp per operator, each on its lines. */
fun linesByItem(ids: Collection<String>, here: List<Line>, stations: List<LineStation>): Map<String, List<Line>> =
    ids.associateWith { iid -> here.filter { l -> stations.any { it.lineId == l.id && it.itemId == iid } } }

/** A line's name in the app's language. */
fun lineName(l: Line, ja: Boolean): String = if (ja) l.nameJa else l.nameRomaji ?: l.nameJa

/** An Ekitag's line, kept as text, named as the app names that line when it passes here, else as written. */
fun tagLineName(name: String?, here: List<Line>, ja: Boolean): String? =
    name?.let { n -> here.firstOrNull { it.nameJa == n || it.nameRomaji == n }?.let { lineName(it, ja) } ?: n }

/** Black or white text on a line's colour, whichever reads better (relative luminance, WCAG). */
fun textOnLine(argb: Long): Long {
    fun ch(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    val l = 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    // Contrast with white (1.05 / (l + 0.05)) against contrast with black ((l + 0.05) / 0.05)
    return if (1.05 / (l + 0.05) >= (l + 0.05) / 0.05) 0xFFFFFFFF else 0xFF000000
}

/** The most lines a station's page shows before "+N more" (owner, 2027-01-02, Ueno: "max 4, the rest in a (+ more)"). */
const val LINES_SHOWN = 4

/**
 * A long line list in the order it folds: the station's main operator's lines first (JR when JR is there, else the
 * operator with the most lines, as [StationOperators.mainOf]), then lines with their own colour, then by Japanese name,
 * so both languages show the same lines first. The list's own order (the line table's by name) says nothing of a station.
 */
fun stationLineOrder(labels: List<LineLabel>): List<LineLabel> {
    if (labels.isEmpty()) return labels
    val byOperator = labels.groupBy({ StationOperators.operatorOf(it.line.id) }, { it.line.id }).mapValues { it.value.toSet() }
    val main = StationOperators.mainOf(byOperator)
    return labels.sortedWith(compareBy({ StationOperators.operatorOf(it.line.id) != main }, { it.colour == null }, { it.line.nameJa }))
}

/** What a line list shows: [shown], how many wait behind "+N more" ([more]), and whether it folds at all ([folds]). */
data class LineFold(val shown: List<LineLabel>, val more: Int, val folds: Boolean)

/** 4 lines or fewer show as they come; more fold to the first [max] in [stationLineOrder], or all of them when [open]. */
fun foldLines(labels: List<LineLabel>, open: Boolean, max: Int = LINES_SHOWN): LineFold {
    if (labels.size <= max) return LineFold(labels, 0, false)
    val ordered = stationLineOrder(labels)
    return if (open) LineFold(ordered, 0, true) else LineFold(ordered.take(max), ordered.size - max, true)
}

/** The labels a station's page lists: lines with a stamp or an Ekitag there ([LineHere.any]); the rest are in Hidden lines. */
fun shownLineLabels(labels: List<LineLabel>, here: Map<String, LineHere>): List<LineLabel> = labels.filter { here[it.line.id]?.any != false }

/**
 * The row of line labels; a tap opens that line's page. More than 4 fold behind "+N more", and "Show less" folds them back.
 * With [marks] (a station's page, owner 2027-01-02), each label starts with a stamp mark and an Ekitag mark for what is
 * there for that line, in place of the station icon, and a hold ([onMark]) sets what is here.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LineLabelRow(
    labels: List<LineLabel>, ja: Boolean, onOpen: ((Line) -> Unit)?, modifier: Modifier = Modifier,
    marks: Map<String, LineHere>? = null, onMark: ((Line) -> Unit)? = null,
) {
    if (labels.isEmpty()) return
    // Folded again on each station and each list of lines
    var open by rememberSaveable(labels.joinToString(",") { it.line.id }) { mutableStateOf(false) }
    val fold = foldLines(labels, open)
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fold.shown.forEach { l ->
            val bg = Color(l.drawn)
            val fg = Color(textOnLine(l.drawn))
            val name = lineName(l.line, ja)
            val open = stringResource(R.string.line_open, name)
            val markLabel = stringResource(R.string.line_mark_set)
            val m = marks?.get(l.line.id)
            val spokenMarks = listOfNotNull(
                stringResource(R.string.line_mark_stamp_here).takeIf { m?.stamp == true },
                stringResource(R.string.line_mark_ekitag_here).takeIf { m?.ekitag == true },
            ).joinToString(sep())
            val tap = when {
                onOpen != null && onMark != null -> Modifier.clip(RoundedCornerShape(50)).combinedClickable(
                    onClickLabel = open, onLongClickLabel = markLabel, onClick = { onOpen(l.line) }, onLongClick = { onMark(l.line) },
                )
                onOpen != null -> Modifier.tapShape(RoundedCornerShape(50), onClickLabel = open) { onOpen(l.line) }
                else -> Modifier
            }
            Surface(
                shape = RoundedCornerShape(50), color = bg, contentColor = fg,
                modifier = Modifier.clip(RoundedCornerShape(50)).then(tap)
                    .then(if (spokenMarks.isNotEmpty()) Modifier.semantics { stateDescription = spokenMarks } else Modifier),
            ) {
                Row(Modifier.heightIn(min = 36.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (m == null) Icon(painterResource(R.drawable.ic_type_station), contentDescription = null, modifier = Modifier.size(16.dp))
                    else LineMarks(m)
                    Spacer(Modifier.width(6.dp))
                    Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (onOpen != null) Icon(Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (fold.folds) {
            // Outlined and neutral, as tall as a label, so it reads as a button and not as another line
            val text = if (open) stringResource(R.string.lines_show_less) else stringResource(R.string.lines_more, fold.more)
            Surface(
                shape = RoundedCornerShape(50), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.clip(RoundedCornerShape(50)).tapShape(RoundedCornerShape(50), role = Role.Button) { open = !open },
            ) {
                Row(Modifier.heightIn(min = 36.dp).padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** A line's marks: the stamp icon when a stamp is there, the Ekitag (phone) icon when an Ekitag is; icons, no words. */
@Composable
fun LineMarks(m: LineHere, size: androidx.compose.ui.unit.Dp = 16.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (m.stamp) Icon(painterResource(R.drawable.ic_type_stamp), contentDescription = null, modifier = Modifier.size(size))
        if (m.ekitag) Icon(painterResource(R.drawable.ic_type_ekitag), contentDescription = null, modifier = Modifier.size(size))
        if (!m.any) Icon(painterResource(R.drawable.ic_type_station), contentDescription = null, modifier = Modifier.size(size))
    }
}
