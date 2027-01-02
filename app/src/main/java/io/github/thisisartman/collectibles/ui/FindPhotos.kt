package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.ui.draw.clip

import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind

/** What the item page's photos can do: add by camera or from the gallery (of a kind), change a photo's kind, remove it. */
class FindPhotoActions(
    val takePhoto: (kind: String) -> Unit,
    val pickPhoto: (uri: Uri, kind: String) -> Unit,
    val setKind: (photoId: String, kind: String) -> Unit,
    val remove: (photoId: String) -> Unit,
    // Choose the photo that stands for the item (owner, 2026-11-07); null goes back to the latest
    val setCover: (photoId: String?) -> Unit = {},
    // Crop, rotate or straighten a photo (#208); the answer says whether it was saved
    val edit: ((photoId: String, edit: io.github.thisisartman.collectibles.photo.PhotoEdit, done: (Boolean) -> Unit) -> Unit)? = null,
    // A photo's label (item pages, Task 5.7): its role, and your own label over it (null: the role's own name)
    val setLabel: ((photoId: String, role: String, label: String?) -> Unit)? = null,
)

/**
 * The photo kinds for a type, in order (owner, 2026-11-07: like Google Maps' "Add menu photos", one dotted square
 * per kind). The first is the collectible itself.
 */
fun photoKinds(
    type: ItemType,
    group: io.github.thisisartman.collectibles.data.CollectibleGroup? = io.github.thisisartman.collectibles.data.CollectibleGroups.of(type),
): List<String> {
    val kinds = when (type) {
        ItemType.EKI_STAMP, ItemType.EKITAG -> listOf(PhotoKind.STAMP, PhotoKind.EKITAG, PhotoKind.PLACE)
        ItemType.MANHOLE_CARD -> listOf(PhotoKind.STAMP, PhotoKind.MANHOLE, PhotoKind.PLACE)
        ItemType.GOSHUIN -> listOf(PhotoKind.STAMP, PhotoKind.PLACE)
        ItemType.CUSTOM, ItemType.DAM_CARD, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.PLACE_CARD, ItemType.FERRY_STAMP ->
            listOf(PhotoKind.STAMP, PhotoKind.PLACE)
        // Your own place: the place itself. Its Stamp and Goshuin squares are retired (#296, owner 2026-12-01): what it
        // hands out is a thing of its own at the place. Photos kept with those kinds still show, after the squares
        ItemType.PLACE -> listOf(PhotoKind.PLACE)
    }
    // Every card, built-in or your own, holds its back, in the square after the card's own (owner, 2026-12-21)
    return if (io.github.thisisartman.collectibles.data.isCardKind(type, group)) listOf(kinds.first(), PhotoKind.BACK) + kinds.drop(1) else kinds
}

/** Whether an item is collected on the phone ([io.github.thisisartman.collectibles.data.CollectibleGroups.onPhone]), with its category for one of your own. */
@Composable
fun onPhoneOf(item: io.github.thisisartman.collectibles.data.Item): Boolean =
    io.github.thisisartman.collectibles.data.CollectibleGroups.onPhone(item.type, LocalCustomTypes.current[item.customTypeId.orEmpty()])

/** An item's group, its category's for one of your own (for [photoKinds]: only cards have a Back square). */
@Composable
fun groupOf(item: io.github.thisisartman.collectibles.data.Item): io.github.thisisartman.collectibles.data.CollectibleGroup? =
    io.github.thisisartman.collectibles.data.CollectibleGroups.ofItem(item.type, LocalCustomTypes.current[item.customTypeId.orEmpty()])

/**
 * The item page's squares: one per kind in [kinds] with the first photo of that kind (or empty to add one), then
 * every other photo in the order added. A photo of a kind the type no longer has (a Place's old Stamp or Goshuin
 * photo, #296) is never dropped: it is one of the rest, under its own kind's name. Pure, for tests.
 */
internal fun photoSlots(type: ItemType, photos: List<Photo>, kinds: List<String>): Pair<List<Pair<String, Photo?>>, List<Photo>> {
    val sorted = photos.sortedBy { it.createdAt }
    val slots = kinds.map { k -> k to sorted.firstOrNull { sameKind(it.role, k, type) } }
    val shown = slots.mapNotNull { it.second }.map { it.id }.toSet()
    return slots to sorted.filter { it.id !in shown }
}

/** The extra photos split into those of a square's kind (by kind, in order added) and the rest. Pure, for tests. */
internal fun groupExtras(type: ItemType, kinds: List<String>, extra: List<Photo>): Pair<Map<String, List<Photo>>, List<Photo>> {
    val byKind = kinds.associateWith { k -> extra.filter { sameKind(it.role, k, type) } }.filterValues { it.isNotEmpty() }
    val placed = byKind.values.flatten().map { it.id }.toSet()
    return byKind to extra.filter { it.id !in placed }
}

@androidx.annotation.StringRes
fun kindLabel(type: ItemType, kind: String): Int = when (kind) {
    PhotoKind.STAMP -> when (type) {
        ItemType.EKI_STAMP, ItemType.EKITAG -> R.string.kind_station_stamp
        ItemType.MANHOLE_CARD -> R.string.kind_card
        ItemType.GOSHUIN -> R.string.kind_goshuin
        ItemType.CUSTOM -> R.string.kind_item
        ItemType.DAM_CARD, ItemType.PLACE_CARD -> R.string.kind_card
        ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.PLACE, ItemType.FERRY_STAMP -> R.string.photo_kind_stamp
    }
    PhotoKind.GOSHUIN -> R.string.kind_goshuin
    PhotoKind.EKITAG -> R.string.kind_ekitag
    PhotoKind.MANHOLE -> R.string.kind_manhole
    PhotoKind.BACK -> R.string.kind_back
    PhotoKind.SIGN -> R.string.kind_sign
    PhotoKind.PLACE -> when (type) {
        ItemType.EKI_STAMP, ItemType.EKITAG -> R.string.kind_station
        ItemType.GOSHUIN -> R.string.kind_shrine
        ItemType.MANHOLE_CARD, ItemType.CUSTOM, ItemType.DAM_CARD, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.PLACE,
        ItemType.PLACE_CARD, ItemType.FERRY_STAMP -> R.string.kind_place
    }
    // 0.3's "proof" was an Ekitag screenshot or a card photo
    PhotoKind.PROOF -> if (type == ItemType.MANHOLE_CARD) R.string.kind_card else R.string.kind_ekitag
    else -> R.string.photo_kind_other
}

// A goshuin's photo filed as "goshuin" (shares, older files) fills the goshuin's own square, kind stamp: without this the
// page showed an empty Goshuin square beside a filled one (phone pass F3, 2026-12-01)
internal fun sameKind(a: String, b: String, type: ItemType): Boolean =
    a == b || (a == PhotoKind.PROOF && b == (if (type == ItemType.MANHOLE_CARD) PhotoKind.STAMP else PhotoKind.EKITAG)) ||
        (type == ItemType.GOSHUIN && a == PhotoKind.GOSHUIN && b == PhotoKind.STAMP)

// Three to a row on a phone (3 x 96 + 2 x 10 + 2 x 16 = 340 dp, inside a 360 dp screen)
/** The photo square's side: fitted to the screen so a row of up to four squares fits on one line (owner, 2026-11-08). */
private val LocalSlot = androidx.compose.runtime.compositionLocalOf { 96.dp }

/**
 * The item's photos as squares: each kind for the type has a square, filled with your photo or dotted with a
 * camera and a caption to add one; extra photos follow, then "Other photo". Tap an empty square to add, a photo
 * to change its kind or remove it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemPhotos(
    type: ItemType, photos: List<Photo>, actions: FindPhotoActions, coverId: String? = null, shownUri: String? = null,
    // A station without an Ekitag has no Ekitag screenshot slot (#153), unless one was added before
    hasEkitag: Boolean = true,
    // An Ekitag's own sheet (0.8.3) has no Station stamp square, unless a stamp photo was kept on it before
    hasStamp: Boolean = true,
    // The squares' side margin; the place page's sheet is padded already
    edge: androidx.compose.ui.unit.Dp = 16.dp,
    // The item's group (its category's for one of your own): a card has a Back square
    group: io.github.thisisartman.collectibles.data.CollectibleGroup? = io.github.thisisartman.collectibles.data.CollectibleGroups.of(type),
    // Labels typed on photos anywhere (Task 5.7): those at the same kind of place join the Label sheet's choices
    usedLabels: List<UsedLabel> = emptyList(),
) {
    var adding by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Photo?>(null) }
    var fullscreen by remember { mutableStateOf<String?>(null) }
    // The photo being edited (#208), from the full-screen view
    var cropping by remember { mutableStateOf<Photo?>(null) }
    val edit = actions.edit
    fullscreen?.let { u ->
        // The edit icon only for one of this item's own photos in the app (not a gallery address before it is copied)
        val p = photos.firstOrNull { it.contentUri == u }?.takeIf { edit != null && io.github.thisisartman.collectibles.photo.PhotoStore.isApp(it.contentUri) }
        val boosted = photos.firstOrNull { it.contentUri == u }?.let { io.github.thisisartman.collectibles.photo.BoostMark.on(type, it) } == true
        FullscreenPhoto(u, onClose = { fullscreen = null }, onEdit = p?.let { ph -> { cropping = ph } }, boosted = boosted)
    }
    cropping?.let { p ->
        // Filter (#295) only where the app cleans a stamp on the way in: never a card or a goshuin page
        val cleanable = io.github.thisisartman.collectibles.data.PhotoBundle.cropsStamp(type, p.role)
        if (edit != null) PhotoEditScreen(p, cleanable = cleanable, onCancel = { cropping = null }, onSave = { e, done ->
            edit(p.id, e) { ok ->
                done(ok)
                // The saved copy has a new address, so the full-screen view of the old one closes; the photo's dialog shows the new one
                if (ok) fullscreen = null
            }
        })
    }
    // Saved, so the gallery's answer keeps its kind when Android restarts Meguri meanwhile (2026-12-14 log)
    var pendingKind by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PhotoKind.STAMP) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) actions.pickPhoto(uri, pendingKind)
    }
    val sorted = photos.sortedBy { it.createdAt }
    val kinds = photoKinds(type, group).filter { k ->
        (k != PhotoKind.EKITAG || hasEkitag || sorted.any { sameKind(it.role, k, type) }) &&
            (k != PhotoKind.STAMP || hasStamp || sorted.any { sameKind(it.role, k, type) })
    }
    // One square per kind (the first photo of that kind, or empty), then the rest of the photos, then "Other"
    val (slots, extra) = photoSlots(type, photos, kinds)

    // A grid that wraps to the screen, not a sideways strip: every kind is visible without scrolling
    // (map-app study, 2026-11-07: the strip cut off "Other photo")
    // Up to four squares per line, sized to the screen (owner, 2026-11-08: "smaller to fit on the same line")
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = edge)) {
    val count = (slots.size + extra.size + 1).coerceAtMost(5)
    val gap = 8.dp
    val slot = ((maxWidth - gap * (count - 1)) / count).coerceIn(64.dp, 96.dp)
    androidx.compose.runtime.CompositionLocalProvider(LocalSlot provides slot) {
    FlowRow(
        Modifier,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // A second photo of a kind sits right after that kind's square, not after the empty squares (S24 finding 4)
        val (byKind, rest) = groupExtras(type, kinds, extra)
        slots.forEach { (kind, p) ->
            val label = stringResource(kindLabel(type, kind))
            if (p != null) PhotoSquare(p, shownLabel(p, label) + if (p.id == coverId) " ★" else "", type, onOpen = { fullscreen = p.contentUri }) { editing = p }
            else EmptySquare(label) { adding = kind }
            byKind[kind].orEmpty().forEach { e -> PhotoSquare(e, shownLabel(e, label) + if (e.id == coverId) " ★" else "", type, onOpen = { fullscreen = e.contentUri }) { editing = e } }
        }
        rest.forEach { p -> PhotoSquare(p, shownLabel(p, photoLabel(type, p.role)) + if (p.id == coverId) " ★" else "", type, onOpen = { fullscreen = p.contentUri }) { editing = p } }
        // Once there is an Other photo, the add square says "Another photo" so two squares don't share a name
        EmptySquare(stringResource(if (extra.any { isOther(it.role) }) R.string.photo_another else R.string.photo_kind_other)) { adding = PhotoKind.OTHER }
    }
    }
    }

    adding?.let { kind ->
        PhotoSourceDialog(
            title = stringResource(R.string.photo_add_kind, stringResource(kindLabel(type, kind))),
            onCamera = { adding = null; actions.takePhoto(kind) },
            onGallery = {
                adding = null
                pendingKind = kind
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { adding = null },
        )
    }

    editing?.let { e ->
        // As the photo is now: an edit gives it a new address (#208)
        val p = photos.firstOrNull { it.id == e.id } ?: e
        val card = io.github.thisisartman.collectibles.data.isCardKind(type, group)
        val choices = remember(type, card, usedLabels, p.id) {
            // The photo's own role is always a choice, so an older kind (a Place's Goshuin, an Other photo) is kept
            val base = labelChoices(type, card, usedLabels)
            val own = currentChoice(p)
            if (own in base) base else base + own
        }
        var picked by remember(p.id) { mutableStateOf(currentChoice(p)) }
        var typing by remember(p.id) { mutableStateOf("") }
        var confirmRemove by remember(p.id) { mutableStateOf(false) }
        val choice = typing.trim().takeIf { it.isNotEmpty() }?.let { LabelChoice.Typed(it) } ?: picked
        if (confirmRemove) AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.photo_remove_title)) },
            text = { Text(stringResource(R.string.photo_remove_note)) },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; actions.remove(p.id); editing = null }) {
                    Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.cancel)) } },
        )
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.label_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Card size, whole, with fullscreen a tap away (owner, 2026-11-08)
                    LargePhoto(
                        p.contentUri,
                        // Edit straight from here (owner, 2026-11-28); only for a photo the app has its own copy of
                        onEdit = if (edit != null && io.github.thisisartman.collectibles.photo.PhotoStore.isApp(p.contentUri)) ({ cropping = p }) else null,
                        boosted = io.github.thisisartman.collectibles.photo.BoostMark.on(type, p),
                        onFullscreen = { fullscreen = p.contentUri },
                    )
                    LabelChoices(type, choices, picked, typing, onPick = { picked = it; typing = "" }, onType = { typing = it })
                    // The photo shown for this item on tiles, in lists and on its page
                    val isCover = p.id == coverId
                    // With none chosen, the first photo of the main kind is shown (S24 finding 3); say so, and offer to keep it
                    if (!isCover && coverId == null && p.contentUri == shownUri) {
                        Text(
                            stringResource(R.string.photo_cover_auto), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isCover) {
                        InkOutlinedButton(onClick = { actions.setCover(null); editing = null }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.photo_cover_clear))
                        }
                    } else {
                        androidx.compose.material3.FilledTonalButton(onClick = { actions.setCover(p.id); editing = null }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(if (coverId == null && p.contentUri == shownUri) R.string.photo_cover_keep else R.string.photo_cover_set))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val (role, label) = applyLabel(p, choice)
                    val set = actions.setLabel
                    if (role != p.role || label != p.label) { if (set != null) set(p.id, role, label) else actions.setKind(p.id, role) }
                    editing = null
                }) { Text(stringResource(R.string.photo_done)) }
            },
            dismissButton = {
                // What removing does is a tooltip on the button (long press), not a line in the dialog (owner, 2026-11-09)
                @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                androidx.compose.material3.TooltipBox(
                    positionProvider = androidx.compose.material3.TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text(stringResource(R.string.photo_remove_note)) } },
                    state = androidx.compose.material3.rememberTooltipState(),
                ) {
                    TextButton(onClick = { confirmRemove = true }) {
                        Text(stringResource(R.string.photo_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }
}

/** Camera or gallery, for one kind of photo: full-width buttons, the camera first (owner, 2026-11-07). */
@Composable
fun PhotoSourceDialog(title: String, onCamera: () -> Unit, onGallery: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = onCamera, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_add_photo), contentDescription = null, modifier = Modifier.size(18.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.photo_take))
                }
                androidx.compose.material3.FilledTonalButton(onClick = onGallery, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.photo_pick))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The Photo button's menu (owner, 2026-11-07): a vertical list of the kinds for this type; picking one asks camera
 * or gallery. [onCamera], when given, puts a camera button on each row that opens the camera for that kind
 * straight away (#240): tile, Add photo, camera, three taps instead of four.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PhotoKindMenu(type: ItemType, expanded: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit, onCamera: ((String) -> Unit)? = null, group: io.github.thisisartman.collectibles.data.CollectibleGroup? = io.github.thisisartman.collectibles.data.CollectibleGroups.of(type)) {
    // A Material bottom sheet with a list, not a floating menu (owner, 2026-11-07)
    if (!expanded) return
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.photo_add_title),
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        (photoKinds(type, group) + PhotoKind.OTHER).forEach { k ->
            androidx.compose.material3.ListItem(
                headlineContent = { Text(stringResource(kindLabel(type, k))) },
                leadingContent = { KindAddIcon(type, k) },
                trailingContent = onCamera?.let { cam ->
                    {
                        val label = stringResource(kindLabel(type, k))
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = { onDismiss(); cam(k) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_add_photo),
                                contentDescription = stringResource(R.string.photo_take) + ": " + label,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                },
                modifier = Modifier.tapShape { onDismiss(); onPick(k) }.padding(horizontal = 8.dp),
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
    }
}

/** The label a photo square shows: your own label when you typed one, else [fallback] (its kind's name). */
private fun shownLabel(p: Photo, fallback: String): String = p.label?.trim()?.takeIf { it.isNotEmpty() } ?: fallback

/**
 * A photo square (item pages, Task 5.7; owner round 4): the photo, with what it is in white on a dark gradient strip at
 * its foot. A tap on the photo opens it full size ([onOpen]); a tap on the strip opens the Label sheet ([onLabel]).
 */
@Composable
private fun PhotoSquare(p: Photo, label: String, type: ItemType, onOpen: () -> Unit, onLabel: () -> Unit) {
    val SLOT = LocalSlot.current
    // Boost image on: a small mark in the corner, read out with the square (owner, 2026-12-18)
    val boosted = io.github.thisisartman.collectibles.photo.BoostMark.on(type, p)
    val shape = RoundedCornerShape(SLOT * 0.16f)
    Box(Modifier.size(SLOT).clip(shape)) {
        Box(Modifier.fillMaxSize().tapShape(shape, onClickLabel = stringResource(R.string.item_picture_open), onClick = onOpen).spoken(stringResource(R.string.a11y_photo_kind, label))) {
            PhotoThumb(p.contentUri, SLOT, fallback = { MissingPhoto(SLOT) })
        }
        if (boosted) BoostBadge(Modifier.align(Alignment.TopEnd).padding(4.dp), 18.dp)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.75f))))
                .tapShape(onClickLabel = stringResource(R.string.label_change, label), onClick = onLabel)
                .padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

/** A dotted square with a camera and the kind's name: tap to add that photo. */
@Composable
private fun EmptySquare(label: String, onClick: () -> Unit) {
    val dash = LocalTypeColors.current.dash
    val SLOT = LocalSlot.current
    val add = stringResource(R.string.photo_add_kind, label)
    Column(
        Modifier.width(SLOT).tapShape(onClick = onClick).spoken(add),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(SLOT), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 2.dp.toPx()
                drawRoundRect(
                    color = dash,
                    topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(SLOT.toPx() * 0.16f),
                    style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                )
            }
            Icon(painterResource(R.drawable.ic_add_photo), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

/** The icon for a kind of photo: the collectible's own symbol, the station, the Ekitag, or a plain photo. */
fun kindIcon(type: ItemType, kind: String): Int = when (kind) {
    PhotoKind.STAMP -> when (type) {
        ItemType.EKI_STAMP, ItemType.EKITAG -> R.drawable.ic_type_station
        ItemType.MANHOLE_CARD -> R.drawable.ic_type_manhole
        ItemType.GOSHUIN -> R.drawable.ic_type_goshuin
        ItemType.DAM_CARD -> R.drawable.ic_type_dam
        ItemType.MUSEUM_STAMP -> R.drawable.ic_type_museum
        ItemType.ROADSIDE_STATION -> R.drawable.ic_type_roadside
        ItemType.CUSTOM -> R.drawable.ic_add_photo
        ItemType.PLACE -> R.drawable.ic_type_stamp
        ItemType.PLACE_CARD -> R.drawable.ic_type_place_card
        ItemType.FERRY_STAMP -> R.drawable.ic_type_ferry
    }
    PhotoKind.GOSHUIN -> R.drawable.ic_type_goshuin
    PhotoKind.EKITAG -> R.drawable.ic_type_ekitag
    PhotoKind.MANHOLE -> R.drawable.ic_type_manhole
    PhotoKind.BACK -> R.drawable.ic_type_card
    PhotoKind.PLACE -> when (type) {
        ItemType.EKI_STAMP, ItemType.EKITAG -> R.drawable.ic_type_station
        ItemType.GOSHUIN -> R.drawable.ic_type_shrine
        ItemType.DAM_CARD -> R.drawable.ic_type_dam
        ItemType.MUSEUM_STAMP -> R.drawable.ic_type_museum
        ItemType.ROADSIDE_STATION -> R.drawable.ic_type_roadside
        else -> R.drawable.ic_add_photo
    }
    PhotoKind.PROOF -> if (type == ItemType.EKI_STAMP || type == ItemType.EKITAG) R.drawable.ic_type_ekitag else R.drawable.ic_add_photo
    else -> R.drawable.ic_add_photo
}

/** A kind's icon with a small plus: "add a photo of this". */
@Composable
fun KindAddIcon(type: ItemType, kind: String) {
    Box(Modifier.size(28.dp)) {
        Icon(painterResource(kindIcon(type, kind)), contentDescription = null, modifier = Modifier.size(24.dp).align(Alignment.Center))
        if (kindIcon(type, kind) != R.drawable.ic_add_photo) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(13.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.material.icons.Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(11.dp)) }
        }
    }
}

/** A named Other photo keeps its name after this prefix in photo.role. */
const val OTHER_PREFIX = "other:"

fun isOther(role: String) = role == PhotoKind.OTHER || role.startsWith(OTHER_PREFIX)

/** The words for a photo's kind: its own name for a named Other photo. */
@Composable
fun photoLabel(type: ItemType, role: String): String =
    if (role.startsWith(OTHER_PREFIX)) role.removePrefix(OTHER_PREFIX) else stringResource(kindLabel(type, role))

/** In place of a photo that can no longer be found (deleted from the gallery before Meguri kept copies). */
@Composable
private fun MissingPhoto(size: androidx.compose.ui.unit.Dp) {
    Column(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.16f)).background(MaterialTheme.colorScheme.surfaceVariant),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(R.drawable.ic_image), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Text(stringResource(R.string.photo_missing), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
