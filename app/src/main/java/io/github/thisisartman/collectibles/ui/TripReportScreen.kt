package io.github.thisisartman.collectibles.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.ReportRow
import io.github.thisisartman.collectibles.data.TripReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the report image shows, already in the app's language and the theme's colours. */
private data class ReportSpec(
    val title: String,
    val subtitle: String?,
    val countText: String,
    val kinds: List<Pair<String, Int>>, // label, colour
    val lines: List<ReportLine>,
    /** Every find of the day, for "+N more": the image counts the lines it could draw (#278). */
    val total: Int,
    val moreFmt: String,
    /** "Caught up: 3": the day's finds with no time, counted on one line after the rest (2026-12-22); null when none. */
    val caughtUp: String? = null,
    val photos: List<String>,
    val bg: Int, val fg: Int, val muted: Int, val accent: Int,
    val footer: String,
    val sep: String,
)

/** One find on the image: its name and type, so a station's stamp and its Ekitag read apart (#147). */
private data class ReportLine(val name: String, val type: String, val time: String, val color: Int)

/**
 * Trip report (#61): pick a day with finds; share it as a story image (portrait 9:16, owner 2026-11-06) or as a CSV
 * (owner 2026-11-07: image, maybe CSV, no PDF). A trip is one day (owner, #46).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripReportScreen(
    vm: MainViewModel, startDay: Long? = null, onBack: () -> Unit,
    /** On a tablet (#151): what shows behind the report's sheet (the map). */
    backdrop: @Composable () -> Unit = {},
) {
    val ja = isJapanese()
    val context = LocalContext.current
    val times by vm.findTimes.collectAsStateWithLifecycle()
    val days = remember(times) { TripReport.days(times) }
    // The day it was opened on (a Timeline day header), else the newest
    var day by rememberSaveable { mutableStateOf(startDay) }
    val chosen = TripReport.shownDay(day, days)
    val rowsById by vm.rows.collectAsStateWithLifecycle()
    val items = remember(rowsById) { rowsById.associateBy { it.item.id } }
    val finds by remember(chosen) { chosen?.let { vm.findsBetween(it, TripReport.nextDay(it)) } ?: flowOf(emptyList()) }.collectAsState(emptyList())
    val customTypes = LocalCustomTypes.current
    // Every find of the day, catch-ups too (owner, 2026-12-22: Timeline, Trip report and My book agree); those with no
    // time are counted under "Caught up" ([TripReport.lines])
    val reported = remember(finds, items) { finds.filter { items[it.find.itemId] != null } }
    val rows = remember(reported, items, customTypes) {
        reported.mapNotNull { f -> items[f.find.itemId]?.item?.let { i -> ReportRow(f.find, i, i.customTypeId?.let { customTypes[it]?.name }) } }
    }
    val reportLines = remember(rows) { TripReport.lines(rows) }
    // The route Trip mode ran with that day, if it ran (#276); planning a route alone doesn't name a day
    val ran = remember(chosen) { chosen?.let { vm.tripRanOn(it) } }

    // Everything the image needs, resolved here so the drawing code needs no Compose
    val scheme = MaterialTheme.colorScheme
    val types = LocalTypeColors.current
    // Finds, as the day chip counts them (#278); the kinds line counts copies
    val found = rows.size
    val countText = pluralStringResource(R.plurals.finds, found, found)
    val sepText = sep()
    val kindFmt = stringResource(R.string.trip_report_kind)
    val moreFmt = stringResource(R.string.trip_report_more)
    val caughtUpFmt = stringResource(R.string.trip_report_caught_up)
    val footer = stringResource(R.string.trip_report_footer)
    // Every type's label, read here rather than from the context later (lint: LocalContextGetResourceValueCall)
    val typeLabels = ItemType.entries.associateWith { stringResource(it.label()) }
    val typeNames = mapOf(
        ItemType.MANHOLE_CARD to stringResource(R.string.type_manhole), ItemType.EKI_STAMP to stringResource(R.string.type_eki),
        ItemType.EKITAG to stringResource(R.string.type_ekitag), ItemType.GOSHUIN to stringResource(R.string.type_goshuin),
        ItemType.CUSTOM to stringResource(R.string.type_custom),
        ItemType.DAM_CARD to stringResource(R.string.type_dam), ItemType.MUSEUM_STAMP to stringResource(R.string.type_museum),
        ItemType.ROADSIDE_STATION to stringResource(R.string.type_roadside),
        ItemType.PLACE_CARD to stringResource(R.string.type_place_card), ItemType.FERRY_STAMP to stringResource(R.string.type_ferry),
    )
    fun colorFor(r: ReportRow): Int = (r.item.customTypeId?.let { customTypes[it] }?.takeIf { r.item.type == ItemType.CUSTOM }?.let { androidx.compose.ui.graphics.Color(it.color) } ?: types.of(r.item.type)).toArgb()
    val spec = remember(rows, chosen, ja, scheme) {
        if (chosen == null || rows.isEmpty()) null else {
            val time = Dates.timeFormat()
            val shown = reportLines.timed.take(MAX_LINES)
            // The route Trip mode ran with that day names the trip; any other day is just its date (#276)
            val routeLine = ran?.let { (from, to) ->
                // A road stop is kept by its name, "=" before it (driving trips, 2026-12-09)
                fun end(e: String) = if (e.startsWith("=")) e.drop(1) else items[e]?.item?.displayName(ja)
                listOfNotNull(end(from), end(to)).takeIf { it.size == 2 }?.joinToString(" → ")
            }
            ReportSpec(
                title = Dates.day(context, chosen), subtitle = routeLine, countText = countText,
                kinds = TripReport.byKind(rows).map { (k, n) ->
                    val sample = rows.first { (it.collection ?: it.item.type.name) == k }
                    kindFmt.format(sample.collection ?: typeNames[sample.item.type] ?: k, n) to colorFor(sample)
                },
                lines = shown.map { r ->
                    ReportLine(
                        r.item.displayName(ja), r.collection ?: typeNames[r.item.type] ?: typeLabels.getValue(r.item.type),
                        r.find.acquiredAt?.takeIf { TripReport.hasTime(r.find) }?.let { time.format(Date(it)) }.orEmpty(), colorFor(r),
                    )
                },
                total = reportLines.timed.size, moreFmt = moreFmt,
                caughtUp = reportLines.caughtUp.takeIf { it > 0 }?.let { caughtUpFmt.format(it) },
                // The photos of the finds it counts, the same finds as its count
                photos = reported.flatMap { f -> f.photos.filter { !it.missing }.map { it.contentUri } }.take(6),
                bg = scheme.surface.toArgb(), fg = scheme.onSurface.toArgb(), muted = scheme.onSurfaceVariant.toArgb(), accent = scheme.primary.toArgb(),
                footer = footer, sep = sepText,
            )
        }
    }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var sharing by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(spec) { image = spec?.let { s -> withContext(Dispatchers.Default) { render(context, s) } } }

    @Composable
    fun None() = Text(stringResource(R.string.trip_report_none), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

    @Composable
    fun DayChips() {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(days, key = { it.first }) { (d, n) ->
                FilterChip(selected = d == chosen, onClick = { day = d }, label = { Text(stringResource(R.string.trip_report_day, shortDateText(d), pluralStringResource(R.plurals.timeline_count, n, n))) },
                    modifier = Modifier.heightIn(min = 48.dp))
            }
        }
    }

    // The chosen day's report: the image preview, then Share CSV and Share image. [fill] gives the preview the rest of
    // the height; without it an upright tablet's sheet is only as tall as the report
    @Composable
    fun ColumnScope.Report(fill: Boolean) {
        // Top-aligned under the day chips: centred, a short report left a gap that looked like a failed load (review TR1, #324)
        Box(Modifier.weight(1f, fill = fill).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            image?.let { bmp ->
                Image(bmp.asImageBitmap(), contentDescription = spec?.let { it.title + ", " + it.countText },
                    // An outline, so the card reads as a card when its colour matches the page (light mode review)
                    modifier = Modifier.aspectRatio(bmp.width.toFloat() / bmp.height).clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                enabled = rows.isNotEmpty() && chosen != null,
                onClick = { chosen?.let { shareCsv(context, it, rows) } },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_table), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.trip_report_share_csv))
            }
            Button(
                enabled = image != null && chosen != null && !sharing,
                onClick = {
                    val b = image; val c = chosen
                    if (b != null && c != null) scope.launch {
                        // A full-size PNG takes a moment: written off the main thread, with a spinner meanwhile (#279)
                        sharing = true
                        try {
                            val f = withContext(Dispatchers.IO) { writePng(context, c, b) }
                            share(context, f, "image/png", context.getString(R.string.trip_report_share_image))
                        } finally { sharing = false }
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                if (sharing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(painterResource(R.drawable.ic_image), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.trip_report_share_image))
            }
        }
    }

    val wide = rememberWideLayout()
    if (wide == null) Column(Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(stringResource(R.string.trip_report)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
        )
        if (days.isEmpty()) {
            None()
            return@Column
        }
        DayChips()
        Report(fill = true)
    }
    // Tablets (#151, B): sideways the days on the left and the chosen day's report on the right; upright the day chips
    // and then the report, in a sheet as tall as they need
    else WidePanes(
        wide, pageOpen = false, backdrop = backdrop,
        list = {
            WideSheetTitle(stringResource(R.string.trip_report), onBack = onBack)
            when {
                // Nothing yet: upright the note sits in the sheet; sideways it goes in the middle of the right pane, so half
                // the sheet is not left blank (layout pass, 2026-12-01)
                days.isEmpty() -> if (wide.singlePane) None()
                wide.singlePane -> { DayChips(); Report(fill = false) }
                else -> LazyColumn(Modifier.weight(1f)) {
                    items(days, key = { it.first }) { (d, n) ->
                        val selected = d == chosen
                        Text(
                            stringResource(R.string.trip_report_day, shortDateText(d), pluralStringResource(R.plurals.timeline_count, n, n)),
                            Modifier.fillMaxWidth()
                                // The day shown beside the list, highlighted as Settings' section is
                                .tapShape()
                                .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                                .selectable(selected = selected, role = Role.Tab, onClick = { day = d })
                                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 16.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        },
        page = {
            if (days.isNotEmpty()) Report(fill = true)
            else androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { None() }
        },
    )
}

private const val MAX_LINES = 10
private const val W = 1080
internal const val H = 1920

/** Draws the 1080 × 1920 story image. */
private fun render(context: Context, s: ReportSpec): Bitmap {
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(s.bg)
    val pad = 96f
    fun paint(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    fun fit(text: String, p: Paint, width: Float): String {
        if (p.measureText(text) <= width) return text
        var t = text
        while (t.isNotEmpty() && p.measureText("$t…") > width) t = t.dropLast(1)
        return "$t…"
    }
    // A gold band across the top
    c.drawRect(0f, 0f, W.toFloat(), 24f, Paint().apply { color = s.accent })
    var y = 220f
    c.drawText(fit(s.title, paint(64f, s.fg, bold = true), W - 2 * pad), pad, y, paint(64f, s.fg, bold = true))
    s.subtitle?.let { y += 76f; c.drawText(fit(it, paint(44f, s.muted), W - 2 * pad), pad, y, paint(44f, s.muted)) }
    y += 150f
    c.drawText(s.countText, pad, y, paint(110f, s.accent, bold = true))
    y += 40f
    // What kinds, as coloured dots
    var x = pad
    y += 50f
    s.kinds.forEach { (label, color) ->
        val p = paint(38f, s.fg)
        val w = 36f + p.measureText(label) + 40f
        if (x + w > W - pad) { x = pad; y += 60f }
        c.drawCircle(x + 12f, y - 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        c.drawText(label, x + 36f, y, p)
        x += w
    }
    y += 50f
    // Up to six photos in a 3 × 2 grid
    val thumbs = s.photos.mapNotNull { uri ->
        io.github.thisisartman.collectibles.photo.PhotoStore.thumbnail(context, uri, 400)
    }
    if (thumbs.isNotEmpty()) {
        val gap = 18f
        val cell = (W - 2 * pad - 2 * gap) / 3
        thumbs.forEachIndexed { i, t ->
            val left = pad + (i % 3) * (cell + gap)
            val top = y + (i / 3) * (cell + gap)
            val save = c.save()
            val r = RectF(left, top, left + cell, top + cell)
            c.clipPath(android.graphics.Path().apply { addRoundRect(r, 24f, 24f, android.graphics.Path.Direction.CW) })
            // Centre-crop to a square
            val side = minOf(t.width, t.height)
            val src = android.graphics.Rect((t.width - side) / 2, (t.height - side) / 2, (t.width + side) / 2, (t.height + side) / 2)
            c.drawBitmap(t, src, r, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restoreToCount(save)
        }
        y += ((thumbs.size + 2) / 3) * (cell + gap) + 20f
    }
    // The finds, with the time of each
    val nameP = paint(42f, s.fg)
    val timeP = paint(36f, s.muted)
    val bottom = H - 200f
    val typeP = paint(34f, s.muted)
    var drawn = 0
    for ((name, type, time, color) in s.lines) {
        val tw = timeP.measureText(time)
        val room = W - 2 * pad - 60f - tw - 30f
        val suffix = s.sep + type
        // One line when the name and its type fit; otherwise the name keeps the line and the type goes under it (#278)
        val oneLine = nameP.measureText(name + suffix) <= room
        val step = if (oneLine) 70f else 116f
        // Keeps room for the "+N more" line while finds are still left after this one
        if (y + step > bottom - (if (drawn + 1 < s.total) 64f else 0f) - (if (s.caughtUp != null) 64f else 0f)) break
        y += 70f
        c.drawCircle(pad + 12f, y - 14f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        if (oneLine) c.drawText(name + suffix, pad + 44f, y, nameP)
        else {
            c.drawText(fit(name, nameP, room), pad + 44f, y, nameP)
            y += 46f
            c.drawText(type, pad + 44f, y, typeP)
        }
        c.drawText(time, W - pad - tw, y - (if (oneLine) 0f else 46f), timeP)
        drawn++
    }
    // Every find the image leaves out is counted, also the ones that didn't fit (#278)
    (s.total - drawn).takeIf { it > 0 }?.let { left -> y += 64f; c.drawText(s.moreFmt.format(left), pad + 44f, y, paint(38f, s.muted)) }
    // The catch-ups, counted on one line (2026-12-22): part of the day's count, with no time to list them by
    s.caughtUp?.let { y += 64f; c.drawText(fit(it, paint(38f, s.muted), W - 2 * pad - 44f), pad + 44f, y, paint(38f, s.muted)) }
    // As tall as what is on it (finding 15): one find no longer leaves most of a story image empty
    val h = reportHeight(y)
    c.drawText(s.footer, pad, h - 110f, paint(40f, s.accent, bold = true))
    if (h >= H) return bmp
    return Bitmap.createBitmap(bmp, 0, 0, W, h).also { if (it !== bmp) bmp.recycle() }
}

/** The image's height for content ending at [contentBottom]: room for the footer, at least 4:5, at most 9:16. */
internal fun reportHeight(contentBottom: Float): Int = (contentBottom + REPORT_FOOTER_SPACE).toInt().coerceIn(REPORT_MIN_H, H)

internal const val REPORT_MIN_H = 1350
private const val REPORT_FOOTER_SPACE = 230f

private fun sharedFile(context: Context, name: String): File = File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, name) }

private fun fileName(day: Long, ext: String) = "meguri-trip-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(day)) + "." + ext

private fun share(context: Context, file: File, type: String, title: String) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

private fun writePng(context: Context, day: Long, bmp: Bitmap): File {
    val f = sharedFile(context, fileName(day, "png"))
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return f
}

private fun shareCsv(context: Context, day: Long, rows: List<ReportRow>) {
    val f = sharedFile(context, fileName(day, "csv"))
    // A byte-order mark, so spreadsheet apps read the Japanese names as UTF-8
    f.writeText("﻿" + TripReport.csv(rows), Charsets.UTF_8)
    share(context, f, "text/csv", context.getString(R.string.trip_report_share_csv))
}
