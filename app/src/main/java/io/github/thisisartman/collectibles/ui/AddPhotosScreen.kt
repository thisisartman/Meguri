package io.github.thisisartman.collectibles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.AddPhotos
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.PhotoKind
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ORANGE = Color(0xFFF0A44B)
private val GREEN = Color(0xFF5DBB8A)

/** The "From your photos" card at the top of New collectible (the add-photos mockup, step 1). */
@Composable
fun FromYourPhotosCard(onPick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth().clickable(onClick = onPick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PhotoLibrary, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.addp_from_photos), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Explain(stringResource(R.string.addp_from_photos_sub))
            Spacer(Modifier.height(12.dp))
            Button(onClick = onPick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.addp_choose)) }
        }
    }
}

/**
 * Add photos (owner, 2026-12-06; the add-photos mockup): the photos picked are read on the phone, then shown in
 * sections ([AddPhotos.groups]). Nothing is added until the pinned button. A tap on a photo opens it to change
 * what it is, its type or its date, or to skip it.
 */
@Composable
fun AddPhotosScreen(vm: MainViewModel, onClose: () -> Unit, onFinished: () -> Unit, onBook: () -> Unit, onCatalogue: (() -> Unit)? = null) {
    val ja = isJapanese()
    val context = LocalContext.current
    val state by vm.addPhotos.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val byId = remember(rows) { rows.associateBy { it.item.id } }
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val allLines by vm.lines.collectAsStateWithLifecycle()
    // A station's stamps and Ekitags told apart by their line (owner, 2026-12-22)
    val lineOf = remember(rows, lineStations, allLines, ja) { StationLineLabel.labels(rows, lineStations, allLines, ja) }
    var unticked by remember { mutableStateOf(setOf<String>()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<MainViewModel.AddPhotosResult?>(null) }
    val scope = rememberCoroutineScope()
    // The pointing bubble shows the first 3 times the review has photos to check (owner's hint rule)
    val prefs = remember { context.getSharedPreferences("tips", android.content.Context.MODE_PRIVATE) }
    var tipCounted by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf(prefs.getInt("addp_tip", 0) < 3) }

    val result = done
    if (result != null) { FinishedScreen(result, onDone = onFinished, onBook = onBook); return }
    val st = state ?: return
    val photos = st.shots
    val reading = photos == null
    val gs = AddPhotos.groups(photos.orEmpty())
    val check = gs.filter { it.section == AddPhotos.Section.CHECK }
    val ready = gs.filter { it.section == AddPhotos.Section.READY }
    val own = gs.filter { it.section == AddPhotos.Section.OWN }
    val skipped = photos.orEmpty().filter { it.skipped }
    val ticked = (ready + own).filter { it.key !in unticked }
    val stop = { if (reading || ticked.isNotEmpty()) confirm = true else { vm.endAddPhotos(); onClose() } }
    BackHandler(enabled = sheet == null && custom == null, onBack = stop)
    fun name(c: AddPhotos.Cand?) = c?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa }
    val toggle = { k: String -> unticked = if (k in unticked) unticked - k else unticked + k }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 56.dp)) {
                IconButton(onClick = stop) { Icon(Icons.Filled.Close, stringResource(R.string.addp_close_desc)) }
                Spacer(Modifier.width(4.dp))
                Text(pluralStringResource(R.plurals.addp_title, st.total, st.total), style = MaterialTheme.typography.headlineSmall)
            }
            if (reading) {
                Text(stringResource(R.string.addp_reading, st.read.coerceIn(1, st.total.coerceAtLeast(1)), st.total), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { if (st.total == 0) 0f else st.read.toFloat() / st.total }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            } else Explain(stringResource(R.string.addp_ticked))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ready.size + own.size > 0) CountChip(stringResource(R.string.addp_n_ready, ready.size + own.size), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                if (check.isNotEmpty()) CountChip(stringResource(R.string.addp_n_check, check.size), Color(0xFF4A3A22), ORANGE)
            }
            note?.let {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (check.isNotEmpty()) {
                Section(stringResource(R.string.addp_check), stringResource(R.string.addp_check_sub), ORANGE)
                if (tip) {
                    if (!tipCounted) { tipCounted = true; prefs.edit().putInt("addp_tip", prefs.getInt("addp_tip", 0) + 1).apply() }
                    InfoBubble(stringResource(R.string.addp_tip)) { tip = false }
                }
                check.forEach { g ->
                    GroupCard(g, false, byId, ja, onPhoto = { sheet = it }, onCustom = { custom = it }, onRegion = onCatalogue, regionUpdate = st.regionUpdate) { sheet = g.shots.first().uri }
                }
            }
            if (ready.isNotEmpty()) {
                Section(stringResource(R.string.addp_ready), stringResource(R.string.addp_ready_sub))
                ready.forEach { g -> GroupCard(g, g.key !in unticked, byId, ja, onPhoto = { sheet = it }) { toggle(g.key) } }
            }
            if (own.isNotEmpty()) {
                Section(stringResource(R.string.addp_own), stringResource(R.string.addp_own_sub))
                own.forEach { g -> GroupCard(g, g.key !in unticked, byId, ja, onPhoto = { sheet = it }) { toggle(g.key) } }
            }
            if (skipped.isNotEmpty()) {
                Section(stringResource(R.string.addp_skipped), stringResource(R.string.addp_skipped_sub))
                skipped.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Thumb(p, 40)
                        Spacer(Modifier.width(12.dp))
                        Text(name(p.chosen) ?: p.read ?: stringResource(R.string.addp_photo), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { vm.updateAddPhoto(p.uri) { it.copy(skipped = false) } }) { Text(stringResource(R.string.addp_put_back)) }
                    }
                }
            }
            if (!reading && gs.isEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.addp_all_skipped), style = MaterialTheme.typography.titleSmall)
                Explain(stringResource(R.string.addp_all_skipped_sub))
            }
        }
        // The action stays on screen (owner's rule: key actions pinned)
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
            Button(
                onClick = {
                    adding = true
                    scope.launch { done = vm.commitAddPhotos(ticked); adding = false }
                },
                enabled = !reading && ticked.isNotEmpty() && !adding,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 52.dp),
            ) {
                if (adding) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(if (ticked.isEmpty()) stringResource(R.string.addp_nothing) else pluralStringResource(R.plurals.addp_add, ticked.size, ticked.size))
            }
        }
    }

    val movedReady = stringResource(R.string.addp_moved_ready)
    val movedOwn = stringResource(R.string.addp_moved_own)
    val skippedOne = stringResource(R.string.addp_skipped_one)
    val customAdded = stringResource(R.string.addp_custom_added)
    sheet?.let { uri ->
        val p = photos?.firstOrNull { it.uri == uri }
        if (p == null) sheet = null
        else androidx.compose.runtime.key(uri) {
            OnePhotoSheet(p, rows, ja, lineOf,
                onClose = { sheet = null },
                onDone = { np ->
                    val was = p.section
                    vm.updateAddPhoto(uri) { np }; sheet = null
                    unticked = unticked - np.key
                    if (np.section != was) note = when (np.section) {
                        AddPhotos.Section.OWN -> movedOwn.format(name(np.chosen))
                        AddPhotos.Section.READY -> movedReady.format(name(np.chosen))
                        else -> null
                    }
                },
                onSkip = { vm.updateAddPhoto(uri) { it.copy(skipped = true) }; sheet = null; note = skippedOne },
                onCustom = { sheet = null; custom = uri })
        }
    }
    custom?.let { uri ->
        val p = photos?.firstOrNull { it.uri == uri }
        if (p == null) custom = null
        else CustomSpotSheet(p, ja, onClose = { custom = null }, onSave = { spot, kind, placeKind, date ->
            custom = null
            vm.updateAddPhoto(uri) {
                val cands = it.cands.filter { c -> c.itemId != null } + AddPhotos.Cand(null, spot, null, AddPhotos.Why.CUSTOM)
                it.copy(cands = cands, pick = cands.lastIndex, kind = kind, placeKind = placeKind, date = date, problem = null)
            }
            unticked = unticked - "own:$spot"
            note = customAdded.format(spot)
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

@Composable
private fun Explain(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
private fun Thumb(p: AddPhotos.P, size: Int, flag: Boolean = false, onClick: (() -> Unit)? = null) {
    Box {
        Box(
            Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF4F2EE))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            PhotoThumb(p.preview ?: p.uri, size.dp, fallback = { Icon(Icons.Filled.Image, null, Modifier.size((size / 2).dp), tint = Color.Gray) })
        }
        if (flag) Box(
            Modifier.align(Alignment.TopEnd).padding(2.dp).size(20.dp).clip(CircleShape).background(ORANGE),
            contentAlignment = Alignment.Center,
        ) { Text("?", color = Color(0xFF2A2010), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun InfoBubble(text: String, onDismiss: () -> Unit) {
    val bg = MaterialTheme.colorScheme.inverseSurface
    Column {
        Surface(shape = RoundedCornerShape(12.dp), color = bg) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.TouchApp, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.inverseOnSurface)
                Spacer(Modifier.width(8.dp))
                Text(text, color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.addp_got_it), tint = MaterialTheme.colorScheme.inverseOnSurface) }
            }
        }
        Canvas(Modifier.padding(start = 30.dp).size(width = 20.dp, height = 10.dp)) {
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, bg)
        }
    }
}

@Composable
private fun CountChip(text: String, bg: Color, fg: Color) {
    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Section(title: String, explain: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Spacer(Modifier.height(18.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = color)
    Explain(explain)
    Spacer(Modifier.height(8.dp))
}

/** "24 May 2026" (owner's date form); 2026年5月24日 in Japanese. */
internal fun addpDay(ms: Long, ja: Boolean): String =
    SimpleDateFormat(if (ja) "yyyy年M月d日" else "d MMM yyyy", if (ja) Locale.JAPANESE else Locale.ENGLISH).format(Date(ms))

/** "1 card", "2 station stamps": by the photos' type and the item picked ([AddPhotos.count]). */
@Composable
private fun kindCount(kind: String, type: io.github.thisisartman.collectibles.data.ItemType?, n: Int): String = pluralStringResource(
    when (AddPhotos.count(kind, type)) {
        AddPhotos.Count.EKITAG -> R.plurals.addp_kn_ekitag
        AddPhotos.Count.STATION_STAMP -> R.plurals.addp_kn_stamp
        AddPhotos.Count.STAMP -> R.plurals.addp_kn_stamp_any
        AddPhotos.Count.CARD -> R.plurals.addp_kn_card
        AddPhotos.Count.COVER -> R.plurals.addp_kn_cover
        AddPhotos.Count.GOSHUIN -> R.plurals.addp_kn_goshuin
        AddPhotos.Count.PHOTO -> R.plurals.addp_kn_other
    }, n, n,
)

/** The grey line under a card's name: type and count, then the date or dates. */
@Composable
private fun noteFor(g: AddPhotos.Group, ja: Boolean, type: io.github.thisisartman.collectibles.data.ItemType?): String {
    val t = kindCount(g.shots.first().kind, type, g.shots.size)
    return when (val d = AddPhotos.dates(g)) {
        AddPhotos.Dates.None -> stringResource(R.string.addp_l_undated, t)
        is AddPhotos.Dates.One -> stringResource(R.string.addp_l_collected, t, addpDay(d.day, ja))
        is AddPhotos.Dates.Same -> stringResource(if (d.all) R.string.addp_l_all else R.string.addp_l_both, t, addpDay(d.day, ja))
        is AddPhotos.Dates.Two -> stringResource(R.string.addp_l_two, t, addpDay(d.first, ja), addpDay(d.second, ja))
        is AddPhotos.Dates.OneUndated -> stringResource(R.string.addp_l_one_undated, t, addpDay(d.day, ja))
        is AddPhotos.Dates.Many -> stringResource(R.string.addp_l_dates, t, d.days)
    }
}

@Composable
private fun problemText(p: AddPhotos.P): String? = when (AddPhotos.shownProblem(p)) {
    AddPhotos.Problem.NOT_EKITAG -> stringResource(R.string.addp_why_not_ekitag)
    AddPhotos.Problem.NO_MATCH -> stringResource(R.string.addp_why_no_match)
    AddPhotos.Problem.NO_TEXT -> stringResource(R.string.addp_why_no_text)
    AddPhotos.Problem.UNSURE -> nearText(p) ?: if (p.cands.firstOrNull()?.why == AddPhotos.Why.CLOSE) stringResource(R.string.addp_why_close) else stringResource(R.string.addp_why_unsure)
    AddPhotos.Problem.NOT_ON_PHONE -> stringResource(R.string.addp_why_not_on_phone)
    AddPhotos.Problem.WEAK -> stringResource(R.string.addp_why_weak)
    null -> null
}

/** Why a photo without a name is offered its place: "Taken 30 m from Tokamachi Station" (owner, 2026-12-22). */
@Composable
private fun nearText(p: AddPhotos.P): String? {
    val n = p.near ?: return null
    val ja = isJapanese()
    val place = p.cands.firstOrNull { it.itemId == n.itemId }?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: return null
    return when {
        n.metres != null -> stringResource(R.string.addp_why_near, n.metres, place)
        AddPhotos.saysMinutes(n) -> stringResource(R.string.addp_why_near_time, n.minutes ?: 0, n.other.orEmpty())
        else -> null
    }
}

@Composable
private fun GroupCard(
    g: AddPhotos.Group, on: Boolean, byId: Map<String, ItemRow>, ja: Boolean,
    onPhoto: (String) -> Unit, onCustom: ((String) -> Unit)? = null,
    onRegion: (() -> Unit)? = null, regionUpdate: Map<String, Boolean> = emptyMap(), onTick: () -> Unit,
) {
    val first = g.shots.first()
    val isCheck = g.section == AddPhotos.Section.CHECK
    val c = first.chosen
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = if (isCheck) Alignment.Top else Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                g.shots.take(3).forEach { s -> Thumb(s, 56, flag = isCheck) { onPhoto(s.uri) } }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    c?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: first.read ?: first.stampRead ?: stringResource(R.string.addp_no_name),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(noteFor(g, ja, c?.itemId?.let { byId[it]?.item?.type }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (g.section == AddPhotos.Section.OWN) Explain(stringResource(R.string.addp_custom_line), GREEN)
                if (c?.itemId != null && byId[c.itemId]?.collected == true) Explain(stringResource(R.string.addp_already), GREEN)
                if (isCheck) problemText(first)?.let { Explain(it, ORANGE) }
                // A name read clearly, in a region not on the phone or out of date: that region's download (owner, 2026-12-22)
                val region = first.region
                if (isCheck && first.problem == AddPhotos.Problem.NOT_ON_PHONE && region != null && onRegion != null) {
                    val label = prefectureName(region, ja)
                    TextButton(onClick = onRegion, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(stringResource(if (regionUpdate[region] == true) R.string.addp_region_update else R.string.addp_region_download, label))
                    }
                }
                if (isCheck && first.screenshot && onCustom != null) {
                    TextButton(onClick = { onCustom(first.uri) }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text(stringResource(R.string.addp_add_custom)) }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(40.dp).clip(CircleShape).then(
                    if (on) Modifier.background(MaterialTheme.colorScheme.primary)
                    else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
                ).clickable(onClick = onTick),
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(Icons.Filled.Check, stringResource(R.string.addp_ticked_desc), tint = MaterialTheme.colorScheme.onPrimary) }
        }
    }
}

// With no item picked (owner, 2026-12-22): a stamp of any kind (a station's, a roadside station's, a museum's), a
// cover, an Ekitag, a goshuin; once an item is picked the chips are its own squares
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
internal fun DateDialog(date: Long?, onClose: () -> Unit, onPick: (Long) -> Unit) {
    // The picker works in UTC days; a day picked is kept at noon here, as a find with a day and no time
    val utc = date?.let {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = it }
        java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear(); set(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utc ?: System.currentTimeMillis(),
        // No days after today
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = Dates.notFuture(utcTimeMillis, System.currentTimeMillis())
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
    ) { DatePicker(state, title = { Text(stringResource(R.string.addp_collected), Modifier.padding(start = 24.dp, top = 16.dp)) }) }
}

/** One photo: what was read, "What is it?", its type and its date (the mockup's step 3). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnePhotoSheet(
    p: AddPhotos.P, rows: List<ItemRow>, ja: Boolean, lineOf: Map<String, String>, onClose: () -> Unit, onDone: (AddPhotos.P) -> Unit,
    onSkip: () -> Unit, onCustom: () -> Unit,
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
    // The Type follows the item picked until the person picks a Type (owner, 2026-12-22)
    var kindChosen by remember { mutableStateOf(false) }
    var lastPick by remember { mutableStateOf(p.pick) }
    androidx.compose.runtime.LaunchedEffect(pick) {
        if (pick == lastPick) return@LaunchedEffect
        lastPick = pick
        typeOf(pick)?.let { t -> kind = AddPhotos.kindFor(t, kind, kindChosen, p.screenshot) }
    }
    val pickedType = typeOf(pick)
    // The Types the picked item has squares for, named as its page names them; with none picked, the usual four
    val kindChips: List<Pair<String, String>> = if (pickedType != null) {
        (photoKinds(pickedType) + PhotoKind.OTHER).distinct().map { it to stringResource(kindLabel(pickedType, it)) }
    } else (KINDS.take(2) + (io.github.thisisartman.collectibles.data.PhotoBundle.CARD to R.string.kind_card) + KINDS.drop(2)).map { (k, label) -> k to stringResource(label) }
    // Back or a tap outside asks before dropping a change (owner, 2026-12-07, trial board 4B), as New collectible does
    var askDiscard by remember { mutableStateOf(false) }
    val changed = date != p.date || pick != p.pick || kind != startKind || cands != p.cands
    val close = { if (changed) askDiscard = true else onClose() }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = close)) {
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
                        Text(stringResource(R.string.addp_read_from), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(p.read ?: p.stampRead ?: stringResource(R.string.addp_no_name_found), style = MaterialTheme.typography.titleLarge,
                            color = if ((p.read ?: p.stampRead) == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        // The same day the card shows: the tag's date, else the photo's own (trial 0.8.2)
                        Text(p.date?.let { addpDay(it, ja) } ?: stringResource(R.string.addp_date_none), style = MaterialTheme.typography.titleMedium,
                            color = if (p.date == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(if (p.screenshot) R.string.addp_screenshot else R.string.addp_photo), style = MaterialTheme.typography.labelMedium, color = GREEN)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.addp_what), style = MaterialTheme.typography.titleSmall)
                Explain(stringResource(if (cands.isEmpty()) R.string.addp_none else R.string.addp_best))
                cands.forEachIndexed { i, m ->
                    Row(Modifier.fillMaxWidth().clickable { pick = i }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(pick == i, { pick = i })
                        Column {
                            Text(if (ja) m.nameJa else m.nameRomaji ?: m.nameJa)
                            val why = when (m.why) {
                                AddPhotos.Why.NAME -> stringResource(R.string.addp_why_name)
                                AddPhotos.Why.CLOSE -> stringResource(R.string.addp_why_close)
                                AddPhotos.Why.CODE -> stringResource(R.string.addp_why_code)
                                AddPhotos.Why.ALSO_HAS -> stringResource(R.string.addp_why_also, m.part.orEmpty())
                                AddPhotos.Why.READ -> stringResource(R.string.addp_read_from)
                                AddPhotos.Why.PICKED -> stringResource(R.string.addp_why_picked)
                                AddPhotos.Why.CUSTOM -> stringResource(R.string.addp_add_custom)
                                AddPhotos.Why.NEAR -> nearText(p) ?: stringResource(R.string.addp_why_unsure)
                            }
                            Explain(if (m.inList) why else stringResource(R.string.addp_custom_suffix, why))
                        }
                    }
                }
                // Search the phone's own list (the mockup's OpenStreetMap search page is not built yet)
                OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.addp_search)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (query.isNotBlank()) {
                    val hits = remember(query, rows) {
                        rows.map { it to it.item.searchScore(query) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(5).map { it.first }
                    }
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
                if (p.screenshot) TextButton(onClick = onCustom, contentPadding = PaddingValues(horizontal = 0.dp)) { Text(stringResource(R.string.addp_add_custom)) }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.addp_type), style = MaterialTheme.typography.titleSmall)
                Explain(stringResource(R.string.addp_type_sub))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kindChips.forEach { (k, label) -> FilterChip(kind == k, { kind = k; kindChosen = true }, { Text(label) }) }
                }
                Spacer(Modifier.height(12.dp))
                CollectedRow(date, ja) { dateOpen = true }
                Explain(stringResource(when {
                    date == null -> R.string.addp_no_date
                    date == p.tagDate -> R.string.addp_from_tag
                    date == p.photo.takenAt -> R.string.addp_from_photo
                    else -> R.string.addp_by_you
                }))
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onSkip) { Text(stringResource(R.string.addp_skip)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        val chosen = pick?.let { cands.getOrNull(it) }
                        onDone(p.copy(cands = cands, pick = pick, kind = kind, date = date, problem = if (chosen != null) null else p.problem))
                    }) { Text(stringResource(R.string.addp_done)) }
                }
            }
        }
    }
    if (dateOpen) DateDialog(date, onClose = { dateOpen = false }) { date = it }
    if (askDiscard) DiscardChangesDialog(onDiscard = { askDiscard = false; onClose() }, onKeep = { askDiscard = false })
}

/** "Add as a custom spot": name, type, what the place is, date; Save puts it in Ready, uncategorised. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomSpotSheet(p: AddPhotos.P, ja: Boolean, onClose: () -> Unit, onSave: (String, String, String, Long?) -> Unit) {
    BackHandler(onBack = onClose)
    var name by remember { mutableStateOf(p.chosen?.takeIf { it.itemId == null }?.nameJa ?: p.read.orEmpty()) }
    var kind by remember { mutableStateOf(p.kind) }
    var placeKind by remember { mutableStateOf(p.placeKind ?: PlaceKind.STATION.name) }
    var date by remember { mutableStateOf(p.date) }
    var dateOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose)) {
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp)) {
                Text(stringResource(R.string.addp_add_custom), style = MaterialTheme.typography.titleLarge)
                Explain(stringResource(R.string.addp_custom_sub))
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(name, { name = it.take(80) }, label = { Text(stringResource(R.string.addp_name)) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    isError = name.isBlank(), supportingText = { if (name.isBlank()) Text(stringResource(R.string.addp_needs_name)) })
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.addp_type), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KINDS.forEach { (k, label) -> FilterChip(kind == k, { kind = k }, { Text(stringResource(label)) }) }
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

@Composable
private fun FinishedScreen(r: MainViewModel.AddPhotosResult, onDone: () -> Unit, onBook: () -> Unit) {
    BackHandler(onBack = onDone)
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.CheckCircle, null, Modifier.size(56.dp), tint = GREEN)
        Spacer(Modifier.height(16.dp))
        val items = r.inList + r.custom
        Text(pluralStringResource(R.plurals.addp_added, items, items), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        if (r.inList > 0) Text(pluralStringResource(R.plurals.addp_in_regions, r.inList, r.inList))
        if (r.custom > 0) Text(pluralStringResource(R.plurals.addp_customs, r.custom, r.custom))
        Text(pluralStringResource(R.plurals.addp_photos, r.photos, r.photos), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.addp_done)) }
        TextButton(onClick = onBook) { Text(stringResource(R.string.addp_open_book)) }
    }
}
