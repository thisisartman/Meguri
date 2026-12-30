package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.gestures.draggable
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.animateContentSize
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoBundle
import io.github.thisisartman.collectibles.data.PhotoKind
import io.github.thisisartman.collectibles.data.ReportKind

/**
 * A place's page (#192), by any thing at it: since 0.8.5 the one page for every place and collectible
 * ([ItemPageScreen]), opened for the place. [openArg] is a find row's ask for one of its collectibles, whose own page
 * then opens over it.
 */
@Composable
fun PlaceScreen(
    vm: MainViewModel, id: String, openArg: String?, onBack: () -> Unit, inSheet: Boolean = false,
    onOpenItem: (String) -> Unit = {}, onShowOnMap: ((ItemRow) -> Unit)? = null,
) = ItemPageScreen(vm, id, itemPage = false, openArg = openArg, onBack = onBack, inSheet = inSheet, onOpenItem = onOpenItem, onShowOnMap = onShowOnMap)

/**
 * A stamp photo the app has not tidied: kept whole (no cut, so no original kept) and never boosted or turned down.
 * Photos from before originals were kept (schema v7) may have been cut, so they are left alone.
 */
internal fun untidied(type: ItemType, p: Photo): Boolean =
    PhotoBundle.cropsStamp(type, p.role) && p.originalUri == null && p.cleaned == null && !p.missing &&
        p.createdAt >= io.github.thisisartman.collectibles.photo.EditOriginal.ORIGINALS_SINCE

/** The photos whose "Tidy this photo?" was answered Not now, kept on the phone so it does not come back. */
internal class TidyNotNow(val notNow: Set<String>, val dismiss: (String) -> Unit)

@Composable
internal fun rememberTidyNotNow(context: Context): TidyNotNow {
    val prefs = remember { context.getSharedPreferences("place_page", Context.MODE_PRIVATE) }
    var set by remember { mutableStateOf(prefs.getStringSet("tidy_not_now", emptySet()).orEmpty().toSet()) }
    return TidyNotNow(set) { id -> set = set + id; prefs.edit().putStringSet("tidy_not_now", set).apply() }
}

/**
 * A thing to collect, as a chip (board 7): still to get, "+" and its kind; collected, gold with a check; none here,
 * plain. Tap collects it (or opens it once collected); hold opens the camera. TalkBack offers both as actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ThingChip(t: ItemRow, label: String, onTap: () -> Unit, onHold: () -> Unit, holdLabel: String) {
    val c = MaterialTheme.colorScheme
    val shape = CircleShape
    val bg = if (t.collected) c.primary else if (t.noneHere) Color.Transparent else c.surfaceContainerHighest
    val fg = if (t.collected) c.onPrimary else if (t.noneHere) c.onSurfaceVariant else c.onSurface
    val icon = when {
        t.collected -> Icons.Filled.Check
        t.noneHere -> Icons.Outlined.DoNotDisturbOn
        else -> Icons.Filled.Add
    }
    val state = stringResource(if (t.collected) R.string.state_collected else if (t.noneHere) noneHereLabel(t.item.type) else R.string.state_to_get)
    val tapLabel = if (t.collected || t.noneHere) stringResource(R.string.place_chip_open, label) else stringResource(R.string.quick_collect_action, label)
    Surface(
        shape = shape, color = bg, contentColor = fg,
        border = if (t.collected) null else BorderStroke(1.dp, if (t.noneHere) c.outlineVariant else c.outline),
        modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(shape)
            .combinedClickable(
                onClickLabel = tapLabel, onLongClickLabel = holdLabel,
                onClick = onTap, onLongClick = onHold,
            )
            .semantics { stateDescription = state },
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (t.collected || t.noneHere) fg else c.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (t.collected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        }
    }
}

/** "Tidy this photo?" under a photo the app kept whole: Crop, Boost (stamps), or Not now; a caret points up at it. */
@Composable
internal fun TidyBubble(boost: Boolean, onCrop: () -> Unit, onBoost: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.primaryContainer
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.padding(start = 28.dp).size(18.dp, 9.dp)) {
            drawPath(Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height); close() }, bg)
        }
        Surface(shape = RoundedCornerShape(16.dp), color = bg, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
            Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.tidy_title), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onCrop) {
                    Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.tidy_crop))
                }
                if (boost) TextButton(onClick = onBoost) { Text(stringResource(R.string.tidy_boost)) }
                IconButton(onClick = onNotNow) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.tidy_not_now), modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

/** One set of photos on the place page: a thing, or a station's stamp with its Ekitag (as on the station page). */
internal class PhotoSection(val main: ItemRow, val ekitag: ItemRow?)

/** The place's things as photo sections: a station's Ekitag folds into its stamp when both are at the place. */
internal fun photoSections(things: List<ItemRow>, rows: List<ItemRow>): List<PhotoSection> {
    val ids = things.map { it.item.id }.toSet()
    return things.mapNotNull { t ->
        val pair = stationPair(rows, t.item.id)
        when {
            t.item.type == ItemType.EKITAG && pair != null && pair.first.item.id in ids -> null
            t.item.type == ItemType.EKI_STAMP -> PhotoSection(t, pair?.second?.takeIf { it.item.id in ids })
            else -> PhotoSection(t, null)
        }
    }
}


/** A tag's line asked on its page: the line read from its screenshot (null: none read), Yes, or Change. */
class LineAsk(val guess: String?, val reading: Boolean, val onYes: (String) -> Unit, val onChange: () -> Unit)

@Composable
internal fun LineSuggestion(a: LineAsk) {
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    a.guess != null -> stringResource(R.string.tag_line_q, a.guess)
                    a.reading -> stringResource(R.string.tag_reading)
                    else -> stringResource(R.string.tile_which_line)
                },
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            )
            if (a.guess != null) TextButton(onClick = { a.onYes(a.guess) }) { Text(stringResource(R.string.tag_yes)) }
            TextButton(onClick = a.onChange) { Text(stringResource(if (a.guess != null) R.string.tag_change else R.string.tag_pick)) }
        }
    }
}
