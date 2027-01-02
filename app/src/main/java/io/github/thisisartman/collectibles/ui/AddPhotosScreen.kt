package io.github.thisisartman.collectibles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.AddPhotos
import io.github.thisisartman.collectibles.data.EkitagScreen
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PhotoBundle
import io.github.thisisartman.collectibles.data.PhotoKind
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ORANGE = Color(0xFFF0A44B)
private val GREEN = Color(0xFF5DBB8A)

/**
 * One of the two ways to add many at once, side by side at the top of New collectible: "From your photos" (the
 * add-photos mockup, step 1) and "Bulk add" (0.8.5, owner 2026-12-30). The same size, the button at the bottom.
 */
@Composable
fun AddWayCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, button: String, onPick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary), modifier = modifier.clickable(onClick = onPick),
    ) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Explain(text)
            Spacer(Modifier.height(12.dp).weight(1f))
            Button(onClick = onPick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(button, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/**
 * Add photos (owner, 2026-12-06; reworked for 0.8.4, owner 2026-12-23, round 2 option B and Flow): the photos picked
 * are read on the phone, then shown grouped by what will happen ([AddPhotos.plan]): Needs you, New, Adds photos, the
 * group names pinned while scrolling. No row ticks: every row in New and Adds photos is added; a photo is left out
 * with Skip in its sheet. Rows that need you are answered in place (Yes, Change, Name it) or skipped. After Add the
 * screen stays as the list of what was added: a row opens its item's page, Back returns here, Done closes it.
 */
@Composable
fun AddPhotosScreen(
    vm: MainViewModel, onClose: () -> Unit, onFinished: () -> Unit, onOpenItem: (String) -> Unit, onCatalogue: (() -> Unit)? = null,
) {
    val state by vm.addPhotos.collectAsStateWithLifecycle()
    val st = state ?: return
    if (st.phase == AddPhotosState.Phase.RESULT) AddedList(vm, st, onClose = { vm.endAddPhotos(); onFinished() }, onOpenItem = onOpenItem)
    else Review(vm, st, onClose, onCatalogue)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Review(vm: MainViewModel, st: AddPhotosState, onClose: () -> Unit, onCatalogue: (() -> Unit)?) {
    val ja = isJapanese()
    val context = LocalContext.current
    val rowsNow by vm.rows.collectAsStateWithLifecycle()
    val byId = remember(rowsNow) { rowsNow.associateBy { it.item.id } }
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val allLines by vm.lines.collectAsStateWithLifecycle()
    // A station's stamps and Ekitags told apart by their line (owner, 2026-12-22)
    val lineOf = remember(rowsNow, lineStations, allLines, ja) { StationLineLabel.labels(rowsNow, lineStations, allLines, ja) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf<String?>(null) }
    // The name typed in a photo's sheet, for the custom spot sheet to start with (owner, 2027-01-02)
    var customName by remember { mutableStateOf("") }
    // "Skipped N photos." after a Skip, counted from the list as it is now (Poco check: it said 1 after 5 skips)
    var skipNote by remember { mutableStateOf(AddPhotos.SkipNote()) }
    var confirm by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The pointing bubble shows the first 3 times the review has photos that need you (owner's hint rule)
    val prefs = remember { context.getSharedPreferences("tips", android.content.Context.MODE_PRIVATE) }
    var tipCounted by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf(prefs.getInt("addp_tip", 0) < 3) }

    val photos = st.shots
    val reading = st.phase == AddPhotosState.Phase.READING
    val rows = remember(photos, st.before, byId) { st.rows(typeOf = { byId[it]?.item?.type }) }
    val needs = rows.filter { it.outcome == AddPhotos.Outcome.NEEDS_YOU }
    val fresh = rows.filter { it.outcome == AddPhotos.Outcome.NEW }
    val adds = rows.filter { it.outcome == AddPhotos.Outcome.ADDS }
    val already = rows.filter { it.outcome == AddPhotos.Outcome.ALREADY }
    val skipped = photos.orEmpty().filter { it.skipped }
    val count = AddPhotos.addCount(rows)
    val stop = { if (reading || count > 0) confirm = true else { vm.endAddPhotos(); onClose() } }
    BackHandler(enabled = sheet == null && custom == null, onBack = stop)
    val typeOf = { id: String? -> id?.let { byId[it]?.item?.type } }
    val yes = { p: AddPhotos.P -> vm.updateAddPhoto(p.uri) { AddPhotos.answerYes(it, typeOf(it.cands.firstOrNull()?.itemId)) } }
    // A row's "Looks like …" note tapped: the photo takes the kind it looks like
    val useLook = { p: AddPhotos.P -> vm.updateAddPhoto(p.uri) { AddPhotos.useLook(it) } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 56.dp)) {
                    IconButton(onClick = stop) { Icon(Icons.Filled.Close, stringResource(R.string.addp_close_desc)) }
                    Spacer(Modifier.width(4.dp))
                    Text(pluralStringResource(R.plurals.addp_title, st.total, st.total), style = MaterialTheme.typography.headlineSmall)
                }
                if (reading) {
                    Text(stringResource(R.string.addp_reading, st.read.coerceIn(1, st.total.coerceAtLeast(1)), st.total), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { if (st.total == 0) 0f else st.read.toFloat() / st.total }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                }
                val skippedNow = skipNote.shown(photos.orEmpty())
                if (skippedNow != null) pluralStringResource(R.plurals.addp_skipped_n, skippedNow, skippedNow).let {
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(Modifier.width(8.dp))
                            Text(it, color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (needs.isNotEmpty()) {
                groupHeader(R.string.addp_g_needs, needs.size, ORANGE)
                if (tip) item {
                    if (!tipCounted) { tipCounted = true; prefs.edit().putInt("addp_tip", prefs.getInt("addp_tip", 0) + 1).apply() }
                    InfoBubble(stringResource(R.string.addp_tip)) { tip = false }
                }
                items(needs, key = { "n:" + it.group.key }) { r ->
                    ReviewRow(r, byId, ja, onUseLook = useLook, onOpen = { sheet = r.first.uri }, onYes = { yes(r.first) },
                        onCustom = { customName = ""; custom = r.first.uri }, onRegion = onCatalogue, regionUpdate = st.regionUpdate)
                }
            }
            if (fresh.isNotEmpty()) {
                groupHeader(R.string.addp_g_new, fresh.sumOf { it.photos }, GREEN)
                items(fresh, key = { "w:" + it.group.key }) { r -> ReviewRow(r, byId, ja, onUseLook = useLook, onOpen = { sheet = r.first.uri }) }
            }
            if (adds.isNotEmpty()) {
                groupHeader(R.string.addp_g_adds, adds.sumOf { it.photos }, null)
                items(adds, key = { "a:" + it.group.key }) { r -> ReviewRow(r, byId, ja, onUseLook = useLook, onOpen = { sheet = r.first.uri }) }
            }
            // Photos in Meguri already (owner, 2026-12-26): plain rows, left out of Add; a row's sheet offers Add anyway
            if (already.isNotEmpty()) {
                groupHeader(R.string.addp_g_already, already.size, Color.Unspecified)
                items(already, key = { "d:" + it.group.key }) { r ->
                    val p = r.first
                    val on = p.already?.itemId?.let { byId[it]?.item }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { sheet = p.uri }.heightIn(min = 56.dp).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(p, 40)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(on?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: stringResource(R.string.addp_photo),
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Explain(lineText(r.line, ja))
                        }
                    }
                }
            }
            if (skipped.isNotEmpty()) {
                groupHeader(R.string.addp_skipped, skipped.size, Color.Unspecified)
                items(skipped, key = { "s:" + it.uri }) { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Thumb(p, 40)
                        Spacer(Modifier.width(12.dp))
                        Text(nameOf(p.chosen, ja) ?: p.read ?: stringResource(R.string.addp_photo), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { vm.updateAddPhoto(p.uri) { it.copy(skipped = false) }; skipNote = skipNote.putBack(skipped.size - 1) }) { Text(stringResource(R.string.addp_put_back)) }
                    }
                }
            }
            if (!reading && rows.isEmpty()) item {
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.addp_all_skipped), style = MaterialTheme.typography.titleSmall)
                Explain(stringResource(R.string.addp_all_skipped_sub))
            }
        }
        // The action stays on screen (owner's rule: key actions pinned); it counts the photos it adds
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
            Button(
                onClick = {
                    adding = true
                    scope.launch { vm.commitAddPhotos(rows); adding = false }
                },
                enabled = !reading && count > 0 && !adding,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 52.dp),
            ) {
                if (adding) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(if (count == 0) stringResource(R.string.addp_nothing) else pluralStringResource(R.plurals.addp_add, count, count))
            }
        }
    }

    sheet?.let { uri ->
        val p = photos?.firstOrNull { it.uri == uri }
        if (p == null) sheet = null
        else androidx.compose.runtime.key(uri) {
            OnePhotoSheet(p, rowsNow, st.before, ja, lineOf,
                onClose = { sheet = null },
                onDone = { np -> vm.updateAddPhoto(uri) { np }; sheet = null },
                onSkip = { vm.updateAddPhoto(uri) { it.copy(skipped = true) }; sheet = null; skipNote = skipNote.skipped() },
                onPicked = vm::addPhotosLoad,
                onCustom = { typed -> sheet = null; customName = typed; custom = uri },
                // Add anyway: the photo is then like any other, and the sheet stays open to check it
                onAnyway = { vm.updateAddPhoto(uri) { it.copy(addAnyway = true) } })
        }
    }
    custom?.let { uri ->
        val p = photos?.firstOrNull { it.uri == uri }
        if (p == null) custom = null
        else CustomSpotSheet(p, ja, customName, onClose = { custom = null }, onSave = { spot, kind, placeKind, date ->
            custom = null
            vm.updateAddPhoto(uri) {
                val cands = it.cands.filter { c -> c.itemId != null } + AddPhotos.Cand(null, spot, null, AddPhotos.Why.CUSTOM)
                it.copy(cands = cands, pick = cands.lastIndex, kind = kind, placeKind = placeKind, date = date, problem = null)
            }
        })
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.addp_stop_title)) },
        text = { Text(stringResource(R.string.addp_stop_text)) },
        confirmButton = { TextButton(onClick = { confirm = false; vm.endAddPhotos(); onClose() }) { Text(stringResource(R.string.addp_stop)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.addp_keep)) } },
    )
}

/**
 * After Add (round 2 Flow): "Added N photos" in the same groups, each row opening its item's page. The list is kept in
 * the view model, so Back from the page finds it at the same place; Done and the cross close it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddedList(vm: MainViewModel, st: AddPhotosState, onClose: () -> Unit, onOpenItem: (String) -> Unit) {
    val ja = isJapanese()
    val rowsNow by vm.rows.collectAsStateWithLifecycle()
    val byId = remember(rowsNow) { rowsNow.associateBy { it.item.id } }
    // A find removed from its page after Add leaves the list (Poco retest of 0.8.5: Back still listed it)
    androidx.compose.runtime.LaunchedEffect(rowsNow) { vm.dropGoneAdded() }
    BackHandler(onBack = onClose)
    val added = st.added.orEmpty()
    val fresh = added.filter { it.row.outcome == AddPhotos.Outcome.NEW }
    val adds = added.filter { it.row.outcome == AddPhotos.Outcome.ADDS }
    val list = rememberLazyListState(st.scrollIndex, st.scrollOffset)
    val open = { a: AddPhotos.Added ->
        vm.addPhotosOpening(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        onOpenItem(a.itemId)
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 56.dp)) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.addp_close_list)) }
                    Spacer(Modifier.width(4.dp))
                    Text(pluralStringResource(R.plurals.addp_added, st.photosAdded, st.photosAdded), style = MaterialTheme.typography.headlineSmall)
                }
            }
            if (fresh.isNotEmpty()) {
                groupHeader(R.string.addp_g_new, fresh.sumOf { it.row.photos }, GREEN)
                items(fresh, key = { "w:" + it.itemId }) { a -> AddedRow(a, byId, ja) { open(a) } }
            }
            if (adds.isNotEmpty()) {
                groupHeader(R.string.addp_g_adds, adds.sumOf { it.row.photos }, null)
                items(adds, key = { "a:" + it.itemId }) { a -> AddedRow(a, byId, ja) { open(a) } }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 52.dp)) {
                Text(stringResource(R.string.addp_done))
            }
        }
    }
}

/** A group's name and how many photos it holds, pinned while its rows scroll under it; [color] null for the gold one. */
@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.groupHeader(title: Int, n: Int, color: Color?) = stickyHeader(key = "h:$title") {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            color = when (color) { null -> MaterialTheme.colorScheme.primary; Color.Unspecified -> MaterialTheme.colorScheme.onSurfaceVariant; else -> color })
        Text(n.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun nameOf(c: AddPhotos.Cand?, ja: Boolean): String? = c?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa }

@Composable
private fun Explain(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
private fun Thumb(p: AddPhotos.P, size: Int, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF4F2EE))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        PhotoThumb(p.preview ?: p.uri, size.dp, fallback = { Icon(Icons.Filled.Image, null, Modifier.size((size / 2).dp), tint = Color.Gray) })
    }
}

@Composable
private fun InfoBubble(text: String, onDismiss: () -> Unit) {
    val bg = MaterialTheme.colorScheme.inverseSurface
    Column(Modifier.padding(bottom = 4.dp)) {
        Surface(shape = RoundedCornerShape(12.dp), color = bg) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.TouchApp, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.inverseOnSurface)
                Spacer(Modifier.width(8.dp))
                Text(text, color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.addp_tip_hide), tint = MaterialTheme.colorScheme.inverseOnSurface) }
            }
        }
        Canvas(Modifier.padding(start = 30.dp).size(width = 20.dp, height = 10.dp)) {
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, bg)
        }
    }
}

/** "24 May 2026" (owner's date form); 2026年5月24日 in Japanese. */
internal fun addpDay(ms: Long, ja: Boolean): String =
    SimpleDateFormat(if (ja) "yyyy年M月d日" else "d MMM yyyy", if (ja) Locale.JAPANESE else Locale.ENGLISH).format(Date(ms))

/**
 * Several days, each once and in order (Poco check, 2027-01-02): "20 and 21 Dec 2026", 2026年12月20日・21日; days of
 * one month share it, others keep their own ("31 Dec 2026 and 1 Jan 2027").
 */
internal fun addpDays(days: List<Long>, ja: Boolean): String {
    val loc = if (ja) Locale.JAPANESE else Locale.ENGLISH
    val byDay = oneEachDay(days)
    val oneMonth = byDay.map { SimpleDateFormat("yyyyMM", Locale.US).format(Date(it)) }.distinct().size == 1
    val parts = byDay.mapIndexed { i, ms ->
        when {
            !oneMonth -> addpDay(ms, ja)
            ja -> SimpleDateFormat(if (i == 0) "yyyy年M月d日" else "d日", loc).format(Date(ms))
            else -> SimpleDateFormat(if (i == byDay.lastIndex) "d MMM yyyy" else "d", loc).format(Date(ms))
        }
    }
    return if (ja || parts.size == 1) parts.joinToString("・") else parts.dropLast(1).joinToString(", ") + " and " + parts.last()
}

/** How many calendar days [days] fall on: two visits on one day stay "New visit, 20 Dec 2026". */
internal fun addpDayCount(days: List<Long>): Int = oneEachDay(days).size

private fun oneEachDay(days: List<Long>): List<Long> = days.sorted().distinctBy { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(it)) }

/** "Stamp", "Manhole cover": what a row's photos are, by their type and the item picked ([AddPhotos.count]). */
@Composable
private fun kindWord(count: AddPhotos.Count): String = stringResource(
    when (count) {
        AddPhotos.Count.EKITAG -> R.string.addp_k_ekitag
        AddPhotos.Count.STATION_STAMP -> R.string.addp_k_stamp
        AddPhotos.Count.STAMP -> R.string.photo_kind_stamp
        AddPhotos.Count.CARD -> R.string.kind_card
        AddPhotos.Count.COVER -> R.string.kind_manhole
        AddPhotos.Count.GOSHUIN -> R.string.addp_k_goshuin
        AddPhotos.Count.PHOTO -> R.string.addp_photo
    },
)

/** The row's one plain line ([AddPhotos.Line]); [withDay] false after Add, where the find is already made. */
@Composable
private fun lineText(line: AddPhotos.Line, ja: Boolean, withDay: Boolean = true): String = when (line) {
    is AddPhotos.Line.Kind -> {
        val what = if (line.more == 0) kindWord(line.count)
        else pluralStringResource(R.plurals.addp_line_more, line.more, kindWord(line.count), line.more)
        if (withDay && line.day != null) stringResource(R.string.addp_line_day, what, addpDay(line.day, ja)) else what
    }
    is AddPhotos.Line.ToFind -> line.day?.let { stringResource(R.string.addp_line_to_find, addpDay(it, ja)) } ?: stringResource(R.string.addp_line_to_latest)
    is AddPhotos.Line.NewVisit -> if (addpDayCount(line.days) > 1) {
        stringResource(R.string.addp_line_new_visits, addpDays(line.days, ja))
    } else line.day?.let { stringResource(R.string.addp_line_new_visit, addpDay(it, ja)) } ?: stringResource(R.string.addp_line_new_visit_undated)
    AddPhotos.Line.Custom -> stringResource(R.string.addp_line_custom)
    is AddPhotos.Line.ReadAs -> stringResource(R.string.addp_line_read_as, line.read)
    is AddPhotos.Line.SameVisit -> stringResource(R.string.addp_line_same_visit, nameOf(line.cand, ja).orEmpty())
    is AddPhotos.Line.Away -> stringResource(R.string.addp_line_away, line.metres)
    AddPhotos.Line.Close -> stringResource(R.string.addp_line_close)
    AddPhotos.Line.NotInRegions -> stringResource(R.string.addp_line_not_in_regions)
    AddPhotos.Line.Unclear -> stringResource(R.string.addp_line_unclear)
    AddPhotos.Line.Unknown -> stringResource(R.string.addp_line_unknown)
    AddPhotos.Line.WhichCompany -> stringResource(R.string.addp_line_which_company)
    AddPhotos.Line.NoEkitag -> stringResource(R.string.addp_line_no_ekitag)
    AddPhotos.Line.NotInCatalogue -> stringResource(R.string.addp_line_not_in_catalogue)
    is AddPhotos.Line.CardOfRegion -> stringResource(R.string.addp_line_card_of, prefectureName(line.prefecture, ja))
    is AddPhotos.Line.CardNotInMeguri -> prefectureName(line.prefecture, ja).let { stringResource(R.string.addp_line_card_not_in_meguri, it) }
    AddPhotos.Line.CardNotInCatalogue -> stringResource(R.string.addp_line_card_not_in_catalogue)
    AddPhotos.Line.Already -> stringResource(R.string.addp_g_already)
    is AddPhotos.Line.CoverOnly -> line.day?.takeIf { withDay }?.let { stringResource(R.string.addp_line_cover_only, addpDay(it, ja)) }
        ?: stringResource(R.string.addp_line_cover_only_undated)
}

/** The place's kind as a rounded square, for the place an item of [type] is at; null for a thing with no place. */
private fun placeIcon(type: ItemType?, item: Item?, placeKind: String?): Int? = when (type) {
    ItemType.EKI_STAMP, ItemType.EKITAG -> R.drawable.ic_type_station
    ItemType.ROADSIDE_STATION -> R.drawable.ic_type_roadside
    ItemType.MUSEUM_STAMP -> R.drawable.ic_type_museum
    ItemType.DAM_CARD -> R.drawable.ic_type_dam
    ItemType.FERRY_STAMP -> R.drawable.ic_type_ferry
    ItemType.GOSHUIN -> goshuinIcon(item?.nameJa.orEmpty())
    ItemType.PLACE -> spotIcon(item?.spotKind())
    null -> placeKind?.let { k -> runCatching { PlaceKind.valueOf(k) }.getOrNull() }?.let { spotIcon(it) }
    else -> null
}

/** The collectible as a circle, by the photo's type ([kind]) and the item's [type]; none for a plain photo. */
private fun thingIcon(type: ItemType?, kind: String): Int? = when (kind) {
    PhotoKind.STAMP -> when (type) {
        ItemType.MANHOLE_CARD -> R.drawable.ic_type_manhole
        ItemType.DAM_CARD, ItemType.PLACE_CARD -> R.drawable.ic_type_card
        ItemType.GOSHUIN -> R.drawable.ic_type_goshuin
        else -> R.drawable.ic_type_stamp
    }
    PhotoBundle.CARD -> R.drawable.ic_type_card
    PhotoKind.MANHOLE -> R.drawable.ic_type_manhole
    PhotoKind.EKITAG -> R.drawable.ic_type_ekitag
    PhotoKind.GOSHUIN -> R.drawable.ic_type_goshuin
    else -> null
}

/**
 * The kind marks as on the item pages (round 2): the place as a rounded square, a thin divider, the collectible as a
 * circle. Small, filled faintly and without an outline, so they read as labels and never as buttons.
 */
@Composable
private fun KindMarks(type: ItemType?, item: Item?, kind: String, placeKind: String?) {
    val color = item?.let { colorOf(it) } ?: type?.let { LocalTypeColors.current.of(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant
    val place = placeIcon(type, item, placeKind)
    val thing = thingIcon(type, kind)
    if (place == null && thing == null) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
        place?.let { Mark(it, color, RoundedCornerShape(5.dp)) }
        if (place != null && thing != null) Box(Modifier.padding(horizontal = 5.dp).size(width = 1.dp, height = 12.dp).background(MaterialTheme.colorScheme.outlineVariant))
        thing?.let { Mark(it, color, CircleShape) }
    }
}

@Composable
private fun Mark(icon: Int, color: Color, shape: androidx.compose.ui.graphics.Shape) {
    Box(Modifier.size(18.dp).clip(shape).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(12.dp), tint = color)
    }
}

/** A row of the review: picture, name, kind marks and one plain line; rows that need you are answered in place. */
@Composable
private fun ReviewRow(
    r: AddPhotos.Row, byId: Map<String, ItemRow>, ja: Boolean, onUseLook: (AddPhotos.P) -> Unit, onOpen: () -> Unit, onYes: (() -> Unit)? = null,
    onCustom: (() -> Unit)? = null, onRegion: (() -> Unit)? = null, regionUpdate: Map<String, Boolean> = emptyMap(),
) {
    val p = r.first
    val needs = r.outcome == AddPhotos.Outcome.NEEDS_YOU
    val best = p.cands.firstOrNull()
    val shownItem = (if (needs) best?.itemId else p.chosen?.itemId)?.let { byId[it]?.item }
    val title = when {
        !needs -> nameOf(p.chosen, ja).orEmpty()
        // Something read but no name from it: the photo's kind, nothing about reading (Poco check of addphotos4)
        r.line is AddPhotos.Line.SameVisit -> if (AddPhotos.saysNoName(p)) stringResource(R.string.addp_no_name)
            else kindWord(AddPhotos.count(p.kind, shownItem?.type))
        best?.inList == true -> stringResource(R.string.addp_ask, nameOf(best, ja).orEmpty())
        else -> p.read ?: p.stampRead ?: stringResource(R.string.addp_no_name)
    }
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = if (needs) Alignment.Top else Alignment.CenterVertically) {
            Thumb(p, 56)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    KindMarks(shownItem?.type, shownItem, p.kind, p.placeKind.takeIf { p.chosen?.itemId == null && p.chosen != null })
                    Explain(lineText(r.line, ja))
                }
                r.cover?.let { CoverStays(it) }
                // A Type picked by hand that the picture does not look like: kept, with a tap to switch (owner, 2027-01-01)
                AddPhotos.looksOther(p)?.let { looks ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Explain(stringResource(looksLabel(looks)))
                        TextButton(onClick = { onUseLook(p) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(stringResource(R.string.addp_looks_switch)) }
                    }
                }
                if (needs) {
                    // A name read clearly, in a region not on the phone or out of date: that region's download (owner, 2026-12-22)
                    // (a card's code read too, unless Meguri has no download for its region: Poco check of 0.8.5)
                    val region = p.region
                    if (AddPhotos.offersRegion(p) && region != null && onRegion != null) {
                        TextButton(onClick = onRegion, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text(stringResource(if (regionUpdate[region] == true) R.string.addp_region_update else R.string.addp_region_download, prefectureName(region, ja)))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        if (onYes != null && AddPhotos.canSayYes(p)) {
                            FilledTonalButton(onClick = onYes, contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.heightIn(min = 40.dp)) {
                                Icon(Icons.Filled.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.addp_yes))
                            }
                            OutlinedButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.heightIn(min = 40.dp)) {
                                Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.addp_change))
                            }
                        } else {
                            OutlinedButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.heightIn(min = 40.dp)) {
                                Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.addp_name_it))
                            }
                        }
                    }
                    // Any photo with no match, camera photos too (owner, 2027-01-02; 0.8.4 offered it for screenshots only)
                    if (onCustom != null && AddPhotos.offersCustom(p)) {
                        TextButton(onClick = onCustom, contentPadding = PaddingValues(horizontal = 0.dp)) { Text(stringResource(R.string.addp_add_custom)) }
                    }
                }
            }
        }
    }
}

/** What a picture looks like, for its row's note ([AddPhotos.looksOther]). */
private fun looksLabel(kind: String): Int = when (kind) {
    PhotoKind.EKITAG -> R.string.addp_looks_ekitag
    PhotoKind.MANHOLE -> R.string.addp_looks_cover
    PhotoBundle.CARD -> R.string.addp_looks_card
    else -> R.string.addp_looks_stamp
}

/** The longest name a spot of your own takes, as New collectible. */
private const val NAME_MAX = 80

/** "Cover photo stays", with the picture it keeps. */
@Composable
private fun CoverStays(uri: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(4.dp))) { PhotoThumb(uri, 22.dp) }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Explain(stringResource(R.string.addp_cover_stays))
    }
}

/** A row of the list after Add: the item's page opens on tap, so it shows the arrow that says so. */
@Composable
private fun AddedRow(a: AddPhotos.Added, byId: Map<String, ItemRow>, ja: Boolean, onOpen: () -> Unit) {
    val p = a.row.first
    val item = byId[a.itemId]?.item
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpen).heightIn(min = 64.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(p, 48)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: nameOf(p.chosen, ja).orEmpty(), style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                KindMarks(item?.type, item, p.kind, p.placeKind)
                Explain(lineText(a.row.line, ja, withDay = false))
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// With no item picked (owner, 2026-12-22): a stamp of any kind (a station's, a roadside station's, a museum's), a
// cover, an Ekitag, a goshuin; once an item is picked the types are its own squares
private val KINDS = listOf(
    PhotoKind.EKITAG to R.string.addp_k_ekitag, PhotoKind.STAMP to R.string.photo_kind_stamp,
    PhotoKind.MANHOLE to R.string.kind_manhole,
    PhotoKind.GOSHUIN to R.string.addp_k_goshuin, PhotoKind.OTHER to R.string.addp_k_other,
)

private val PLACE_KINDS = listOf(
    PlaceKind.STATION to R.string.addp_pk_station, PlaceKind.CITY to R.string.addp_pk_city, PlaceKind.SHRINE to R.string.addp_pk_shrine,
    PlaceKind.ROADSIDE to R.string.addp_pk_roadside, PlaceKind.DAM to R.string.addp_pk_dam, PlaceKind.OTHER to R.string.addp_pk_other,
)

@Composable
private fun CollectedRow(date: Long?, ja: Boolean, onOpen: () -> Unit) {
    Text(stringResource(R.string.addp_collected), style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(date?.let { addpDay(it, ja) } ?: stringResource(R.string.addp_date_none), Modifier.weight(1f),
            color = if (date == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        TextButton(onClick = onOpen) { Text(stringResource(if (date == null) R.string.addp_add_date else R.string.addp_change)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateDialog(date: Long?, onClose: () -> Unit, allowFuture: Boolean = false, title: String? = null, onPick: (Long) -> Unit) {
    // The picker works in UTC days; a day picked is kept at noon here, as a find with a day and no time
    // Opens on the photo's day, else today, by the local calendar (Poco, 2027-01-01: it opened on 31 Dec on 1 Jan)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = Dates.pickerStart(date, System.currentTimeMillis()),
        // No days after today for a find; a report's "until" may be any day (allowFuture)
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || Dates.notFuture(utcTimeMillis, System.currentTimeMillis())
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    val u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms }
                    onPick(java.util.Calendar.getInstance().apply {
                        clear(); set(u.get(java.util.Calendar.YEAR), u.get(java.util.Calendar.MONTH), u.get(java.util.Calendar.DAY_OF_MONTH), 12, 0)
                    }.timeInMillis)
                }
                onClose()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } },
    ) { DatePicker(state, title = { Text(title ?: stringResource(R.string.addp_collected), Modifier.padding(start = 24.dp, top = 16.dp)) }) }
}

/**
 * One photo (round 1 "Add photos sheet", plainer words): what was read, a line on what will happen that follows the
 * answers, "What is it?" with the best guess first, Search your regions, Type with icons, Collected, Skip and Done.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun OnePhotoSheet(
    p: AddPhotos.P, rows: List<ItemRow>, before: Map<String, AddPhotos.Before>, ja: Boolean, lineOf: Map<String, String>,
    onClose: () -> Unit, onDone: (AddPhotos.P) -> Unit, onSkip: () -> Unit, onCustom: (String) -> Unit,
    onPicked: (String) -> Unit = {}, onAnyway: () -> Unit = {},
) {
    var dateOpen by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(p.date) }
    var cands by remember { mutableStateOf(p.cands) }
    var pick by remember { mutableStateOf(p.pick) }
    val typeOf = { i: Int? -> i?.let { cands.getOrNull(it)?.itemId }?.let { id -> rows.firstOrNull { it.item.id == id }?.item?.type } }
    // The item picked from the start sets the Type too (round 7 on the phone: a card read by its code opened with no Type)
    val startKind = remember { typeOf(p.pick)?.let { t -> AddPhotos.kindFor(t, p.kind, false, p.screenshot) } ?: p.kind }
    var kind by remember { mutableStateOf(startKind) }
    var query by remember { mutableStateOf("") }
    // What a custom spot picked here is (owner, 2027-01-02): as before, else the one its Type is
    var placeKind by remember { mutableStateOf(p.placeKind) }
    // The Type follows the item picked until the person picks a Type (owner, 2026-12-22)
    var kindChosen by remember { mutableStateOf(p.kindChosen) }
    var lastPick by remember { mutableStateOf(p.pick) }
    androidx.compose.runtime.LaunchedEffect(pick) {
        if (pick == lastPick) return@LaunchedEffect
        lastPick = pick
        typeOf(pick)?.let { t -> kind = AddPhotos.kindFor(t, kind, kindChosen, p.screenshot) }
        // Its finds, so the line at the top says whether it adds to a find you have (Poco check: C001 said New find)
        pick?.let { cands.getOrNull(it)?.itemId }?.let(onPicked)
    }
    val pickedType = typeOf(pick)
    // The Types the picked item has squares for, named as its page names them; with none picked, the usual ones
    val kindChips: List<Pair<String, String>> = if (pickedType != null) {
        (photoKinds(pickedType) + PhotoKind.OTHER).distinct().map { it to stringResource(kindLabel(pickedType, it)) }
    } else (KINDS.take(2) + (PhotoBundle.CARD to R.string.kind_card) + KINDS.drop(2)).map { (k, label) -> k to stringResource(label) }
    // Back or a tap outside asks before dropping a change (owner, 2026-12-07, trial board 4B), as New collectible does
    var askDiscard by remember { mutableStateOf(false) }
    val changed = date != p.date || pick != p.pick || kind != startKind || cands != p.cands || placeKind != p.placeKind
    val close = { if (changed) askDiscard = true else onClose() }
    val answered = p.copy(cands = cands, pick = pick, kind = kind, date = date, problem = if (pick?.let { cands.getOrNull(it) } != null) null else p.problem,
        kindChosen = kindChosen, placeKind = placeKind)
    // What will happen, from the same plan as the review's groups, following the answers
    val will = remember(answered, before, rows) {
        AddPhotos.plan(listOf(answered), before, typeOf = { id -> rows.firstOrNull { it.item.id == id }?.item?.type }).firstOrNull()
    }
    // Search results sit above the keyboard and come into view as you type (Poco check: they were under it)
    val resultsAt = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = close).imePadding()) {
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp)) {
                Text(stringResource(R.string.addp_this_photo), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                Row {
                    Thumb(p, 112)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        // What was read, as the row says it; No name found only with nothing picked (Poco retest of 0.8.5:
                        // No name found beside Card number matches)
                        val readHere = AddPhotos.sheetRead(answered)
                        if (readHere != null || AddPhotos.saysNoNameFound(answered)) {
                            Text(stringResource(R.string.addp_read_from), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(readHere ?: stringResource(R.string.addp_no_name_found), style = MaterialTheme.typography.titleLarge,
                                color = if (readHere == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        }
                        // The same day the row shows: the tag's date, else the photo's own (trial 0.8.2)
                        Text(p.date?.let { addpDay(it, ja) } ?: stringResource(R.string.addp_date_none), style = MaterialTheme.typography.titleMedium,
                            color = if (p.date == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                }
                // In Meguri already (owner, 2026-12-26): where it is, and Add anyway; nothing else until then
                if (p.leftOut) {
                    val on = p.already?.itemId?.let { id -> rows.firstOrNull { it.item.id == id }?.item }
                    Spacer(Modifier.height(12.dp))
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                on?.let { stringResource(R.string.addp_already_on, if (ja) it.nameJa else it.nameRomaji ?: it.nameJa) }
                                    ?: stringResource(R.string.addp_g_already),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Explain(stringResource(R.string.addp_already_sub))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row {
                        Spacer(Modifier.weight(1f))
                        Button(onClick = onAnyway) { Text(stringResource(R.string.addp_add_anyway)) }
                    }
                } else {
                    will?.takeIf { it.outcome != AddPhotos.Outcome.NEEDS_YOU }?.let { w ->
                        Spacer(Modifier.height(12.dp))
                        val item = w.itemId?.let { id -> rows.firstOrNull { it.item.id == id }?.item }
                        val name = item?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: nameOf(answered.chosen, ja).orEmpty()
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                KindMarks(item?.type, item, kind, answered.placeKind.takeIf { item == null })
                                Text(
                                    when {
                                        w.line == AddPhotos.Line.Custom -> stringResource(R.string.addp_will_custom, name)
                                        w.outcome == AddPhotos.Outcome.ADDS -> lineText(w.line, ja).let { stringResource(R.string.addp_will_adds, name, it) }
                                        else -> stringResource(R.string.addp_will_new, name)
                                    },
                                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.addp_what), style = MaterialTheme.typography.titleSmall)
                    // A card's code read that no card on the phone has: whose card it is, as its row says (Poco check of 0.8.5)
                    if (cands.isEmpty()) Explain(if (p.cardRead != null) lineText(AddPhotos.needsLine(p), ja) else stringResource(R.string.addp_none))
                    cands.forEachIndexed { i, m ->
                        Row(Modifier.fillMaxWidth().clickable { pick = i }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(pick == i, { pick = i })
                            Column {
                                Text(nameOf(m, ja).orEmpty())
                                val why = when (m.why) {
                                    // One company's Ekitag or stamp of several of one name: the company says which
                                    AddPhotos.Why.NAME -> EkitagScreen.operator(m.part)?.let { o -> if (ja) o.ja else o.en }
                                        ?.let { stringResource(R.string.addp_cand_name_company, it) } ?: stringResource(R.string.addp_cand_name)
                                    AddPhotos.Why.CLOSE -> stringResource(R.string.addp_cand_close)
                                    AddPhotos.Why.CODE -> stringResource(R.string.addp_cand_code)
                                    AddPhotos.Why.ALSO_HAS -> stringResource(R.string.addp_cand_also, m.part.orEmpty())
                                    AddPhotos.Why.READ, AddPhotos.Why.CUSTOM -> stringResource(R.string.addp_line_custom)
                                    AddPhotos.Why.PICKED -> stringResource(R.string.addp_cand_picked)
                                    // Taken for sure (a cover by its card's find): no question
                                    AddPhotos.Why.VISIT -> if (p.chosen == m) stringResource(R.string.addp_cand_visit)
                                        else lineText(AddPhotos.Line.SameVisit(m), ja)
                                    AddPhotos.Why.CITY -> stringResource(R.string.addp_cand_city)
                                    AddPhotos.Why.NEAR -> AddPhotos.needsLine(p.copy(cands = listOf(m) + p.cands.filter { it != m }))
                                        .takeIf { it is AddPhotos.Line.SameVisit || it is AddPhotos.Line.Away }?.let { lineText(it, ja) }
                                        ?: stringResource(R.string.addp_cand_near)
                                }
                                Explain(why)
                            }
                        }
                    }
                    // Search the phone's own list
                    OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.addp_search)) }, singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth())
                    val hits = remember(query, rows) {
                        if (query.isBlank()) emptyList()
                        else rows.map { it to it.item.searchScore(query) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(5).map { it.first }
                    }
                    androidx.compose.runtime.LaunchedEffect(hits) { if (hits.isNotEmpty()) resultsAt.bringIntoView() }
                    Column(Modifier.bringIntoViewRequester(resultsAt)) {
                        hits.forEach { r ->
                            Row(Modifier.fillMaxWidth().clickable {
                                val at = cands.indexOfFirst { it.itemId == r.item.id }
                                if (at >= 0) pick = at
                                else { cands = cands + AddPhotos.Cand(r.item.id, r.item.nameJa, r.item.nameRomaji, AddPhotos.Why.PICKED); pick = cands.lastIndex }
                                query = ""
                            }.heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(if (ja) r.item.nameJa else r.item.nameRomaji ?: r.item.nameJa)
                                    Explain(listOfNotNull(stringResource(r.item.type.pluralLabel()), lineOf[r.item.id]).joinToString(sep()))
                                }
                            }
                        }
                    }
                    // A name typed with no match (owner, 2027-01-02): offered as a custom spot of the Type picked below
                    if (query.isNotBlank() && hits.isEmpty()) {
                        Explain(stringResource(R.string.addp_no_match_typed, query.trim()))
                        FilledTonalButton(
                            onClick = {
                                val np = AddPhotos.asCustom(answered, query, kind)
                                cands = np.cands; pick = np.pick; placeKind = np.placeKind; query = ""
                            },
                            modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.AddLocationAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.addp_add_custom))
                        }
                    } else if (AddPhotos.offersCustom(p)) {
                        // Any photo with no match, camera photos too (0.8.4: screenshots only); the sheet takes the name typed
                        TextButton(onClick = { onCustom(query.trim()) }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text(stringResource(R.string.addp_add_custom)) }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.addp_type), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        kindChips.forEach { (k, label) ->
                            val icon = thingIcon(pickedType, k) ?: if (k == PhotoKind.PLACE) placeIcon(pickedType, null, null) else null
                            FilterChip(kind == k, { kind = k; kindChosen = true }, { Text(label) },
                                leadingIcon = { Icon(painterResource(icon ?: R.drawable.ic_add_photo), null, Modifier.size(18.dp)) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    CollectedRow(date, ja) { dateOpen = true }
                    // "No date on the tag" only for a tag: a stamp or a cover has no tag (Poco, 2027-01-01)
                    when {
                        date == null -> if (AddPhotos.saysNoTagDate(p, kind)) R.string.addp_no_date else null
                        date == p.tagDate -> R.string.addp_from_tag
                        date == p.photo.takenAt -> R.string.addp_from_photo
                        else -> R.string.addp_by_you
                    }?.let { Explain(stringResource(it)) }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = onSkip) { Text(stringResource(R.string.addp_skip)) }
                        Spacer(Modifier.weight(1f))
                        // A name typed with no match is added as a custom spot: Done is never a dead button (owner, 2027-01-02)
                        Button(onClick = { onDone(AddPhotos.done(answered, query, hits.size, kind)) }) { Text(stringResource(R.string.addp_done)) }
                    }
                }
            }
        }
    }
    if (dateOpen) DateDialog(date, onClose = { dateOpen = false }) { date = it }
    if (askDiscard) DiscardChangesDialog(onDiscard = { askDiscard = false; onClose() }, onKeep = { askDiscard = false })
}

/** "Add as a custom spot": name, type, what the place is, date; Save puts it in New as a new custom spot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomSpotSheet(p: AddPhotos.P, ja: Boolean, typed: String, onClose: () -> Unit, onSave: (String, String, String, Long?) -> Unit) {
    BackHandler(onBack = onClose)
    var name by remember { mutableStateOf(typed.ifBlank { p.chosen?.takeIf { it.itemId == null }?.nameJa ?: p.read.orEmpty() }.take(NAME_MAX)) }
    var kind by remember { mutableStateOf(p.kind) }
    // What the place is starts from the photo's Type (a goshuin's is a shrine or temple), no longer always Station
    var placeKind by remember { mutableStateOf(p.placeKind ?: AddPhotos.customPlaceKind(p.kind)) }
    var date by remember { mutableStateOf(p.date) }
    var dateOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose).imePadding()) {
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp)) {
                Text(stringResource(R.string.addp_add_custom), style = MaterialTheme.typography.titleLarge)
                Explain(stringResource(R.string.addp_custom_sub))
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(name, { name = it.take(NAME_MAX) }, label = { Text(stringResource(R.string.addp_name)) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    isError = name.isBlank(), supportingText = {
                        // How much of the limit is used, once near it (Poco, 2027-01-01: typing stopped at 80 without a word)
                        if (name.isBlank()) Text(stringResource(R.string.addp_needs_name))
                        else if (name.length >= NAME_MAX - 20) Text("${name.length} / $NAME_MAX")
                    })
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.addp_type), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Card too, as in the photo's sheet (owner, 2027-01-02: Stamp, Goshuin, Ekitag, Card, Manhole cover, Other)
                    (KINDS.take(2) + (PhotoBundle.CARD to R.string.kind_card) + KINDS.drop(2)).forEach { (k, label) -> FilterChip(kind == k, { kind = k }, { Text(stringResource(label)) }) }
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.addp_place_kind), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PLACE_KINDS.forEach { (k, label) -> FilterChip(placeKind == k.name, { placeKind = k.name }, { Text(stringResource(label)) }) }
                }
                Spacer(Modifier.height(14.dp))
                CollectedRow(date, ja) { dateOpen = true }
                Spacer(Modifier.height(16.dp))
                Row {
                    OutlinedButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { onSave(name.trim(), kind, placeKind, date) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.addp_save)) }
                }
            }
        }
    }
    if (dateOpen) DateDialog(date, onClose = { dateOpen = false }) { date = it }
}
