package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow

/**
 * One tile on a station page (owner, 2026-12-15, board 16): a collectible, or the station photo. Collected tiles are
 * large with their picture, a check and the day; empty ones are small and light.
 */
data class StationTile(
    val key: String,
    val row: ItemRow,
    val label: String,
    val detail: String?,
    val pictureUri: String?,
    val dayMs: Long?,
    val collected: Boolean,
    val stationPhoto: Boolean = false,
    /** An Ekitag whose line is not set yet: a small Which line? under it opens its page, where it is asked. */
    val needsLine: Boolean = false,
    /** Its photo has Boost image on: a small mark in the corner (owner, 2026-12-18). */
    val boosted: Boolean = false,
    /** A photo that is no collectible of its own (a second photo of a thing, a station photo): in the photo row, unticked. */
    val photoOnly: Boolean = false,
)

/**
 * A station page's squares, split (round 9 on the phone: Matsudai Station said "2 of 3" beside five squares, four
 * ticked, since a card's cover photo and the station photo had squares like the collectibles): [collectibles], one
 * square for each thing the page counts, so its "N of M" is what they show; and [photos], the photos that are no
 * collectible of their own (a second photo of a thing, such as a card's cover, and the station photos), shown apart.
 */
data class StationSquares(val collectibles: List<StationTile>, val photos: List<StationTile>)

/**
 * The squares of a station page ([StationSquares]). [things] are what the page counts ([Places.stationThings]), each
 * one square: its first photo that is not a station photo, else empty. Every other photo of theirs, and the station
 * photos of everything at the spot ([all]), go in the photo row; with no station photo yet, an empty Station photo
 * square there. Pure, for tests.
 */
fun stationSquares(
    things: List<ItemRow>, all: List<ItemRow>, photosOf: (ItemRow) -> List<io.github.thisisartman.collectibles.data.Photo>,
    name: (ItemRow) -> String, detail: (ItemRow) -> String?, photoLabel: (io.github.thisisartman.collectibles.data.Photo) -> String?,
    needsLine: (ItemRow) -> Boolean, boosted: (ItemRow, io.github.thisisartman.collectibles.data.Photo) -> Boolean,
    stationPhotoLabel: String,
): StationSquares {
    val place = io.github.thisisartman.collectibles.data.PhotoKind.PLACE
    val squares = mutableListOf<StationTile>()
    val photos = mutableListOf<StationTile>()
    things.forEach { t ->
        val ps = photosOf(t).filter { it.role != place }
        // Not collected, its photos are no picture of it: a card with only its cover photographed stays empty and
        // unticked, the cover under Your photos (owner, 2026-12-31; [io.github.thisisartman.collectibles.data.CoverFind])
        val first = ps.firstOrNull()?.takeIf { t.collected }
        squares += if (first == null) StationTile(t.item.id, t, name(t), detail(t), null, t.lastAt, t.collected, needsLine = needsLine(t))
        else StationTile(first.id, t, name(t), detail(t), first.contentUri, first.takenAt ?: t.lastAt, true, needsLine = needsLine(t), boosted = boosted(t, first))
        (if (first == null) ps else ps.drop(1)).forEach { ph ->
            photos += StationTile(ph.id, t, photoLabel(ph) ?: name(t), null, ph.contentUri, ph.takenAt ?: t.lastAt, true, photoOnly = true, boosted = boosted(t, ph))
        }
    }
    val main = all.firstOrNull { it.item.type == io.github.thisisartman.collectibles.data.ItemType.EKI_STAMP } ?: all.firstOrNull() ?: things.firstOrNull()
    val placePhotos = all.flatMap { t -> photosOf(t).filter { it.role == place }.map { t to it } }
    if (placePhotos.isEmpty()) { if (main != null) photos += StationTile("station-photo", main, stationPhotoLabel, null, null, null, false, stationPhoto = true, photoOnly = true) }
    else placePhotos.forEach { (t, ph) -> photos += StationTile(ph.id, t, stationPhotoLabel, null, ph.contentUri, ph.takenAt ?: t.lastAt, true, stationPhoto = true, photoOnly = true) }
    return StationSquares(squares, photos)
}

private val BIG = 96.dp
private val SMALL = 64.dp
/** Room under a small tile for a name such as Station stamp on two lines. */
private val LABEL = 84.dp

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StationTiles(
    squares: StationSquares,
    onOpen: (StationTile) -> Unit,
    onCollect: (StationTile) -> Unit,
    onCollectOn: (StationTile, Long) -> Unit,
    onNoneHere: (StationTile) -> Unit,
    onTellCatalogue: (StationTile) -> Unit,
    onAddTag: (() -> Unit)?,
    onTake: (StationTile) -> Unit,
    onChoose: (StationTile) -> Unit,
    morePlace: StationTile?,
    modifier: Modifier = Modifier,
) {
    var reporting by remember { mutableStateOf<StationTile?>(null) }
    // Collected before today: the day is picked as with the calendar beside Collect on a place page (owner, 2026-12-18)
    var pickDay by remember { mutableStateOf<StationTile?>(null) }
    // An empty tile asks how (owner, 2026-12-15): a photo taken already is chosen from the gallery. An Ekitag is a
    // screenshot, so it goes straight to the gallery (owner, 2026-12-08: no camera for it)
    var adding by remember { mutableStateOf<StationTile?>(null) }
    fun add(t: StationTile) { if (!t.stationPhoto && t.row.item.type == io.github.thisisartman.collectibles.data.ItemType.EKITAG) onChoose(t) else adding = t }
    // The collectibles, one square each, as the page's count has them; then the photos apart (round 9 on the phone).
    // One Column, so Your photos sits under the squares whatever holds this (round 10 on the phone: inside a Box the
    // photo row was drawn over the squares and took their taps)
    val photoTiles = squares.photos
    Column(modifier) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        squares.collectibles.forEach { t -> Tile(t, { if (it.collected) onOpen(it) else add(it) }, onCollect, onCollectOn = { pickDay = t }, onReport = { reporting = t }) }
        if (onAddTag != null) Column(Modifier.width(LABEL), horizontalAlignment = Alignment.CenterHorizontally) {
            EmptyBox(SMALL, Modifier.clickable(onClickLabel = stringResource(R.string.tile_add_tag)) { onAddTag() }) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Text(stringResource(R.string.type_ekitag), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (photoTiles.isNotEmpty() || morePlace != null) {
        Text(
            stringResource(R.string.place_your_photos), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            photoTiles.forEach { t -> Tile(t, { if (it.collected) onOpen(it) else add(it) }, onCollect, onCollectOn = { pickDay = t }, onReport = { reporting = t }) }
            // Another photo of the place: its own tile (owner, 2026-12-15)
            if (morePlace != null) Column(Modifier.width(LABEL), horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyBox(SMALL, Modifier.clickable(onClickLabel = stringResource(R.string.tile_add_photo)) { adding = morePlace }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Text(stringResource(R.string.tile_station_photo), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    }
    adding?.let { t ->
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { adding = null }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(t.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.place_take_photo)) },
                    leadingContent = { Icon(Icons.Outlined.PhotoCamera, null) },
                    modifier = Modifier.clickable { adding = null; onTake(t) },
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.place_choose_photo)) },
                    leadingContent = { Icon(Icons.Outlined.Image, null) },
                    modifier = Modifier.clickable { adding = null; onChoose(t) },
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
    pickDay?.let { t -> DateDialog(null, onClose = { pickDay = null }) { day -> onCollectOn(t, day) } }
    // Report availability (owner, 2026-12-15: both): mark it on this phone, or tell the catalogue
    reporting?.let { t ->
        AlertDialog(
            onDismissRequest = { reporting = null },
            title = { Text(stringResource(R.string.report_availability)) },
            text = { Text(stringResource(R.string.tile_report_text)) },
            confirmButton = { TextButton(onClick = { onTellCatalogue(t); reporting = null }) { Text(stringResource(R.string.tile_tell_catalogue)) } },
            dismissButton = { TextButton(onClick = { onNoneHere(t); reporting = null }) { Text(stringResource(R.string.none_here)) } },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Tile(t: StationTile, onOpen: (StationTile) -> Unit, onCollect: (StationTile) -> Unit, onCollectOn: () -> Unit, onReport: () -> Unit) {
    // A photo that is no collectible is small and has no check: only collectibles are ticked (round 9 on the phone)
    val size = if (t.collected && !t.photoOnly) BIG else SMALL
    var menu by remember { mutableStateOf(false) }
    // Holding the tile opens the same menu as its arrow (owner, 2026-12-18: holding an empty tile did nothing)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tap = Modifier.combinedClickable(
        onLongClickLabel = stringResource(R.string.tile_actions),
        onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true },
        onClick = { onOpen(t) },
    )
    Column(Modifier.width(maxOf(size, LABEL)), horizontalAlignment = Alignment.CenterHorizontally) {
        if (t.collected) {
            Box(Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).then(tap)) {
                t.pictureUri?.let { u ->
                    val (bmp, _) = rememberPicture(u, 300)
                    if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = t.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                if (!t.photoOnly) Icon(
                    Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.state_collected), tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)),
                )
                if (t.boosted && t.pictureUri != null) BoostBadge(Modifier.align(Alignment.BottomEnd).padding(4.dp))
                // The day, small, on the picture; no word for it (owner, 2026-12-15); none on a small photo square
                if (!t.photoOnly) t.dayMs?.let { d ->
                    Text(
                        shortDateText(d), style = MaterialTheme.typography.labelSmall, color = Color.White,
                        modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        } else EmptyBox(size, tap) {
            val tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            if (t.stationPhoto) Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = tint)
            else Icon(androidx.compose.ui.res.painterResource(typeIcon(t.row.item.type)), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        }
        // The name with a small arrow; the arrow opens what you can do with it (actions only)
        Box {
            Row(Modifier.clickable(onClickLabel = stringResource(R.string.tile_actions)) { menu = true }.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false)) {
                    Text(t.label, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    // The line on two lines when it needs them (round 11 on the phone: "Hokuhoku Li…" under Tokamachi's tiles)
                    t.detail?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (t.collected) DropdownMenuItem(
                    text = { Text(stringResource(R.string.tile_details)) }, leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                    onClick = { menu = false; onOpen(t) },
                ) else DropdownMenuItem(
                    text = { Text(stringResource(R.string.tile_collect)) }, leadingIcon = { Icon(Icons.Filled.CheckCircle, null) },
                    onClick = { menu = false; onCollect(t) },
                )
                // The station photo is a photo, not a collectible: no day to pick for it
                if (!t.collected && !t.stationPhoto) DropdownMenuItem(
                    text = { Text(stringResource(R.string.collected_on)) }, leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                    onClick = { menu = false; onCollectOn() },
                )
                // A station photo is yours to take; there is nothing to report about it
                if (!t.photoOnly) DropdownMenuItem(
                    text = { Text(stringResource(R.string.report_availability)) }, leadingIcon = { Icon(Icons.Outlined.Info, null) },
                    onClick = { menu = false; onReport() },
                )
            }
        }
        // Under the name, in its own space (it sat on top of a two-line name)
        if (t.needsLine) Text(
            stringResource(R.string.tile_which_line), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp).clickable { onOpen(t) }
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyBox(size: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    val line = MaterialTheme.colorScheme.outline
    Box(
        modifier.size(size).clip(RoundedCornerShape(14.dp)).drawBehind {
            drawRoundRect(
                line.copy(alpha = 0.6f), cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
            )
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}
