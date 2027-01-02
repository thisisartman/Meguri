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
import io.github.thisisartman.collectibles.data.CatalogueReport
import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoBundle
import io.github.thisisartman.collectibles.data.PhotoKind

/**
 * The place page (0.8.3, owner approved boards 5 to 7, 2026-12-08), the one page for every thing at a place: its
 * picture large at the top (a station's Ekitag cut out plain, else the first stamp photo; one the app has not tidied
 * offers Crop and Boost), the name in the app's language first with the other under it and the kind beside it, the
 * prefecture as a chip, the address with Directions, then a chip per thing to collect. A tap on a chip collects it,
 * dated today, and opens its sheet (its small page: the date to change, a photo to take or choose, its photos, facts,
 * finds, and Edit, reports and Remove in its ⋮ menu); a hold collects it with the camera; a tap on a gold chip opens
 * its sheet again. Every thing's sheet is also in the ⋮ over the picture, so one not collected yet still shows its
 * hours, None here and reports. Your photos sit at the bottom. [openArg] is the thing the page was opened for.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaceScreen(vm: MainViewModel, id: String, openArg: String?, onBack: () -> Unit, inSheet: Boolean = false) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val here by vm.here.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val stations by vm.lineStations.collectAsStateWithLifecycle()
    // The thing whose sheet is open; state on this page, so Back closes the sheet, then the page
    var sheetFor by rememberSaveable { mutableStateOf<String?>(null) }
    // The place's things as last seen: removing the thing the page was opened for still finds the place by the rest
    var known by remember { mutableStateOf(listOf<String>()) }
    // Grouped as on Nearby, from the same list, so the page shows the same place and the same count
    val place = remember(rows, id, openArg, sheetFor, known) { Places.placeOf(rows, listOfNotNull(sheetFor, openArg, id) + known) }
    LaunchedEffect(place) { place?.let { p -> known = p.things.map { it.item.id } } }
    // Opened from a find row (Timeline) for one thing of a shared place: that thing's own card
    // opens over the page, once (owner, 2026-12-22: the Matsudai roadside station, Tokamachi's card A001 and Matsudai
    // Station's stamp all opened the same station page)
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(place, openArg) {
        val p = place ?: return@LaunchedEffect
        if (focused) return@LaunchedEffect
        focused = true
        Places.FindFocus.takeAsk(openArg)?.let { a -> Places.focusOnOpen(p, openArg, a.anchorToo)?.let { sheetFor = it } }
    }
    Column(Modifier.fillMaxSize()) {
        // The first place page: the chips, and Cover directions where there is a manhole card (#224)
        val hasCard = place?.things?.any { it.item.type == ItemType.MANHOLE_CARD } == true
        // A station shows tiles, not chips: an empty tile adds a photo, the arrow beside its name collects
        val tilesHere = place?.things?.any { it.item.type == ItemType.EKI_STAMP || it.item.type == ItemType.EKITAG } == true
        TipHost(
            TipId.PLACE,
            listOfNotNull(
                TipLine(Icons.Filled.Add, null, stringResource(if (tilesHere) R.string.tip_station_tiles else R.string.tip_place_tiles)),
                TipLine(Icons.Filled.Check, null, stringResource(if (tilesHere) R.string.tip_station_collect else R.string.tip_place_collect)),
                if (hasCard) TipLine(Icons.Outlined.Directions, stringResource(R.string.item_cover_directions_plain), stringResource(R.string.tip_place_cover)) else null,
            ),
            enabled = place != null,
        )
        // In the tablet's Nearby sheet (#151, option A): a compact row with Back and the kind. On the phone no top bar
        // (owner, 2026-12-08, board 9): Back sits on the picture
        if (inSheet) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            Box(Modifier.weight(1f)) {
                Text(place?.let { stringResource(it.kind.one()) } ?: "", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else if (place == null) TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
        )
        if (place == null) return@Column
        val ids = place.things.map { it.item.id }
        // Each thing's finds, by its id: its photos, and the latest find that a new photo goes on
        val findsById by remember(ids) {
            kotlinx.coroutines.flow.combine(ids.map { vm.finds(it) }) { all -> ids.zip(all.toList()).toMap() }
        }.collectAsStateWithLifecycle(emptyMap())
        // A Place shows its own place picture, as on the ring (#293); a station's stamp and Ekitag share one photo set
        val shown = remember(place.things) { place.things.map { Places.ownPicture(it) } }
        val sections = remember(shown, rows) { photoSections(shown, rows) }
        val photo = LocalPhoto.current
        val context = LocalContext.current
        val confirm = rememberConfirm()
        val ekitagLabel = sep() + stringResource(R.string.type_ekitag)
        fun named(who: ItemRow) = who.item.displayName(ja).let { if (who.item.type == ItemType.EKITAG) it + ekitagLabel else it }
        // A tag's line and design, changed on its page (Change opens the tag sheet; owner, 2026-12-15)
        var editTag by rememberSaveable { mutableStateOf<String?>(null) }
        val atStation = shown.any { it.item.type == ItemType.EKI_STAMP || it.item.type == ItemType.EKITAG }
        // What the count and the ring go by: on a station, the things it has squares for (round 8 on the phone)
        val counted = if (atStation) Places.stationThings(shown) else place.things
        // The photo actions per section: a photo goes on the latest find, and with none yet, adding a photo collects
        // the thing first. On a station an Ekitag screenshot goes on the Ekitag
        fun actionsFor(s: PhotoSection): FindPhotoActions {
            val target = findsById[s.main.item.id]?.firstOrNull()?.find?.id
            val tagTarget = s.ekitag?.let { findsById[it.item.id]?.firstOrNull()?.find?.id }
            // Else the thing the photo's kind is at the station ([KindRoute], owner 2026-12-31): a stamp photo on an
            // Ekitag's square goes on the station's stamp, an Ekitag photo on a stamp's square on the station's Ekitag
            fun owner(kind: String): Pair<ItemRow, String?> {
                if (s.ekitag != null && kind == PhotoKind.EKITAG) return s.ekitag to tagTarget
                val to = io.github.thisisartman.collectibles.data.KindRoute.route(s.main.item, kind, shown.map { it.item })
                val who = (to as? io.github.thisisartman.collectibles.data.KindRoute.To.Item)?.id?.let { id -> shown.firstOrNull { it.item.id == id } } ?: s.main
                return if (who.item.id == s.main.item.id) s.main to target else who to findsById[who.item.id]?.firstOrNull()?.find?.id
            }
            return FindPhotoActions(
                takePhoto = { kind ->
                    val (who, t) = owner(kind)
                    // Collected already: the latest find, or a find of its own for a second stamp or tag (2026-12-22)
                    if (t != null) vm.cameraFind(who.item.id, named(who), kind) { id, isNew -> photo.capture(id, newFind = isNew) }
                    // A cover of a card not collected: a cover find, the card still to get (owner, 2026-12-31)
                    else if (io.github.thisisartman.collectibles.data.CoverFind.starts(who.item.type, kind, who.collected)) vm.coverCamera(who.item.id) { id -> photo.capture(id, newFind = true) }
                    else vm.gotIt(who, named(who)) { id -> vm.nextPhotoKind(id, kind); photo.capture(id, newFind = true) }
                },
                pickPhoto = { uri, kind ->
                    if (kind == PhotoKind.EKITAG && atStation) {
                        // At once on the tag without a picture, else a new tag here (owner, 2026-12-15: keep it instant)
                        val (who, _) = owner(kind)
                        val onto = who.takeIf { w -> w.item.type == ItemType.EKITAG && findsById[w.item.id].orEmpty().none { it.photos.isNotEmpty() } }
                        vm.fileTagNow(context, uri, place.anchor.item, onto?.item?.id, named(who))
                    } else {
                        val (who, t) = owner(kind)
                        if (t != null) vm.addItemPhoto(context, who.item.id, named(who), uri, kind)
                        else vm.collectFromGallery(who, named(who), context, uri, kind)
                    }
                },
                setKind = vm::setPhotoKind,
                remove = vm::removePhoto,
                setCover = { id -> vm.setCover(s.main.item.id, id) },
                edit = vm::editPhoto,
            )
        }
        fun thingActions(t: ItemRow) = actionsFor(PhotoSection(t, null))
        // Choose photo in a sheet: which thing and kind, kept so the gallery's answer still lands if the sheet closes
        var pickFor by rememberSaveable { mutableStateOf<String?>(null) }
        val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
            val p = pickFor
            pickFor = null
            val t = p?.substringBefore('|')?.let { tid -> shown.firstOrNull { it.item.id == tid } }
            if (uri != null && p != null && t != null) thingActions(t).pickPhoto(uri, p.substringAfter('|'))
        }
        fun choose(t: ItemRow) {
            pickFor = t.item.id + "|" + defaultKind(t.item.type)
            pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        // Tap a chip: collected at once, dated today, and its sheet opens to add a photo or change the day (board 7)
        fun collect(t: ItemRow) { confirm(); vm.gotIt(t, named(t)); sheetFor = t.item.id }
        // Collected on a day before today (owner, 2026-12-15): from the sheet's calendar, or a station tile's menu
        fun collectOn(t: ItemRow, day: Long) { confirm(); vm.gotItOn(t, named(t), day); sheetFor = t.item.id }
        // Hold a chip: the camera; still to get, it is collected with the photo (backing out of the camera undoes it)
        // Backing out of the camera keeps it collected, dated today (owner, 2026-12-08), unlike Take photo on a thing
        // still to get elsewhere (S24 finding 7), so the find is not marked new
        // A thing with a photo already just opens its sheet; an Ekitag is a screenshot, so the photo picker, not the
        // camera (owner, 2026-12-08)
        fun hasPhoto(t: ItemRow) = findsById[t.item.id].orEmpty().any { it.photos.isNotEmpty() }
        fun camera(t: ItemRow) {
            if (hasPhoto(t)) { sheetFor = t.item.id; return }
            confirm()
            val kind = defaultKind(t.item.type)
            val latest = findsById[t.item.id]?.firstOrNull()?.find?.id
            if (t.item.type == ItemType.EKITAG) {
                // Collected when Which tag? is saved, on the tag the screenshot turns out to be (board 13 A)
                choose(t)
                return
            }
            if (latest != null) { vm.nextPhotoKind(latest, kind); photo.capture(latest) }
            else vm.gotIt(t, named(t)) { id -> vm.nextPhotoKind(id, kind); photo.capture(id) }
        }
        @Composable
        fun holdLabel(t: ItemRow, label: String) = when {
            hasPhoto(t) -> stringResource(R.string.place_chip_open, label)
            t.item.type == ItemType.EKITAG -> stringResource(R.string.place_chip_screenshot)
            else -> stringResource(R.string.place_chip_camera)
        }

        // Tidy this photo? (owner, 2026-12-08): Crop or Boost opens the edit screen doing it; Not now is remembered
        val tidy = rememberTidyNotNow(context)
        var tidyEdit by remember { mutableStateOf<Pair<Photo, EditStart>?>(null) }
        tidyEdit?.let { (p, how) ->
            val type = shown.firstOrNull { t -> findsById[t.item.id].orEmpty().any { f -> f.photos.any { it.id == p.id } } }?.item?.type ?: ItemType.EKI_STAMP
            PhotoEditScreen(
                p, cleanable = PhotoBundle.cropsStamp(type, p.role), opening = how,
                onCancel = { tidyEdit = null },
                onSave = { e, done -> vm.editPhoto(p.id, e) { ok -> done(ok); if (ok) tidyEdit = null } },
            )
        }
        fun photoOf(uri: String?): Pair<Photo, ItemType>? = uri?.let { u ->
            shown.firstNotNullOfOrNull { t -> findsById[t.item.id].orEmpty().firstNotNullOfOrNull { f -> f.photos.firstOrNull { it.contentUri == u } }?.let { it to t.item.type } }
        }

        val meters = here.fix?.let { Places.nearestM(place, it.lat, it.lng) }
        // Every line through the station, each operator's stamp on its own lines (2026-12-22: Iiyama and Hokuhoku at Tokamachi)
        val placeIds = place.things.map { it.item.id }.toSet()
        val hereLines = lines.filter { l -> stations.any { it.lineId == l.id && it.itemId in placeIds } }
        fun lineLabel(l: io.github.thisisartman.collectibles.data.Line) = if (ja) l.nameJa else l.nameRomaji ?: l.nameJa
        // A stamp's lines, and a tag's line as stored (Japanese from the catalogue) in the app's language
        fun linesOf(itemId: String) = hereLines.filter { l -> stations.any { it.lineId == l.id && it.itemId == itemId } }.map(::lineLabel)
        fun tagLine(name: String?) = name?.let { n -> hereLines.firstOrNull { it.nameJa == n || it.nameRomaji == n }?.let(::lineLabel) ?: n }
        val lineNames = hereLines.map(::lineLabel)
        val stationLabel = stringResource(R.string.station_title)
        val labels = sections.map { s -> if (s.ekitag != null) stationLabel else kindName(s.main.item) }
        val kinds = shown.map { kindName(it.item) }
        fun chipLabel(i: Int) = if (kinds.count { it == kinds[i] } > 1) shown[i].item.displayName(ja) else kinds[i]
        val heroUri = Places.picture(place.things)
        val hero = photoOf(heroUri)
        // The cover swipes through the collectibles' pictures (owner, 2026-12-15, board 16): the cover first, one page
        // per collected thing with a picture; the chip says whose it is, and a tap opens that thing
        val coverNames = shown.associate { it.item.id to kindName(it.item) }
        val coverPages = remember(heroUri, shown, findsById, coverNames, ja) {
            fun owns(t: ItemRow, u: String) = t.coverUri == u || t.firstPhotoUri == u || t.photoUri == u ||
                findsById[t.item.id].orEmpty().any { f -> f.photos.any { it.contentUri == u } }
            val first = heroUri?.let { u ->
                val who = shown.firstOrNull { owns(it, u) } ?: shown.firstOrNull { it.collected } ?: place.anchor
                CoverPage(u, coverNames[who.item.id] ?: who.item.displayName(ja), who.item.id)
            }
            val rest = shown.filter { it.collected && it.item.id != first?.itemId }.mapNotNull { t ->
                (t.coverUri ?: t.firstPhotoUri)?.let { CoverPage(it, coverNames[t.item.id] ?: t.item.displayName(ja), t.item.id) }
            }
            (listOfNotNull(first) + rest).distinctBy { it.uri }
        }
        // Every thing's sheet from the picture's ⋮, collected or not: its hours, None here, Edit and the reports
        val heroMenu: @Composable () -> Unit = {
            var more by remember { mutableStateOf(false) }
            Box {
                IconButton(
                    onClick = { more = true },
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.45f), contentColor = Color.White),
                ) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    shown.forEachIndexed { i, t ->
                        DropdownMenuItem(
                            text = { Text(if (shown.size == 1) stringResource(R.string.place_details) else stringResource(R.string.place_details_of, chipLabel(i))) },
                            onClick = { more = false; sheetFor = t.item.id },
                        )
                    }
                }
            }
        }
        val body: @Composable () -> Unit = {
            hero?.takeIf { (p, type) -> untidied(type, p) && p.id !in tidy.notNow }?.let { (p, type) ->
                TidyBubble(
                    boost = PhotoBundle.cropsStamp(type, p.role),
                    onCrop = { tidyEdit = p to EditStart.AUTO_CROP },
                    onBoost = { tidyEdit = p to EditStart.BOOST },
                    onNotNow = { tidy.dismiss(p.id) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            run {
                PlaceHeader(
                    place.anchor.item, Places.name(place, ja), Places.name(place, !ja).takeIf { it != Places.name(place, ja) },
                    place.kind.icon(), stringResource(place.kind.one()),
                    details = listOfNotNull(
                        lineNames.takeIf { it.isNotEmpty() }?.joinToString(if (ja) "・" else ", "),
                        distanceText(meters),
                        // A station counts the things it has squares for (round 8 on the phone: "2 of 3" beside two squares)
                        stringResource(R.string.place_of, counted.count { it.collected }, counted.size),
                    ).joinToString(sep()),
                    meters = vm.distanceTo(place.anchor),
                )
            }
            // A custom spot whose place a region download or update brought: Merge or Not the same (owner, 2027-01-02).
            // Merged, the page follows its finds to the catalogue's item
            val offers by vm.customOffers.collectAsStateWithLifecycle()
            place.things.firstNotNullOfOrNull { t -> offers.firstOrNull { it.match.spotId == t.item.id } }?.let { o ->
                val mergedText = stringResource(R.string.custom_merge_done, o.target.displayName(ja))
                CustomSpotMergeCard(
                    o, ja, onItemPage = true, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    onAnswer = { merge ->
                        if (merge) known = known + o.target.id
                        vm.answerCustom(o.match, merge) {
                            if (merge) android.widget.Toast.makeText(context, mergedText, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
            // A station (owner, 2026-12-15, board 16): its stamp, one Ekitag (more only when you add them) and the
            // station photo as tiles; collected ones large with picture and day, the rest small and light
            if (atStation) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).tipAnchor(TipId.PLACE).tourTarget(TourStep.PLACE)) {
                val stationPhotoLabel = stringResource(R.string.tile_station_photo)
                val tileNames = shown.associate { it.item.id to kindName(it.item) }
                fun photosOf(t: ItemRow) = findsById[t.item.id].orEmpty().flatMap { it.photos }.filter { !it.missing }
                val photoLabels = shown.flatMap { t -> photosOf(t).map { p -> p.id to stringResource(kindLabel(t.item.type, p.role)) } }.toMap()
                val askLine = hereLines.isNotEmpty()
                // One square per collectible the count has (its first photo, else empty); a second photo of a thing (a
                // card's cover) and the station photos in a photo row apart, unticked (round 9 on the phone: five squares
                // beside "2 of 3")
                val tiles = remember(shown, findsById, ja, tileNames, photoLabels, askLine, hereLines, stations) {
                    val stamps = shown.filter { it.item.type == ItemType.EKI_STAMP }
                    // Its stamps, one Ekitag (Tokamachi, 2026-12-22), then anything else at the spot, as the count has them
                    val squares = stationSquares(
                        Places.stationThings(shown), shown, ::photosOf,
                        name = { t -> tileNames.getValue(t.item.id) },
                        // A stamp says its lines where the station has a stamp for each operator
                        detail = { t ->
                            if (t.item.type == ItemType.EKITAG) tagLine(t.item.lineName)
                            else linesOf(t.item.id).takeIf { stamps.size > 1 && it.isNotEmpty() }?.joinToString(if (ja) "・" else ", ")
                        },
                        photoLabel = { ph -> photoLabels[ph.id] },
                        needsLine = { t -> askLine && t.collected && t.item.type == ItemType.EKITAG && t.item.lineName == null },
                        boosted = { t, ph -> io.github.thisisartman.collectibles.photo.BoostMark.on(t.item.type, ph) },
                        stationPhotoLabel = stationPhotoLabel,
                    )
                    squares
                }
                val anyTag = tiles.collectibles.any { it.row.item.type == ItemType.EKITAG && it.collected }
                val placeTile = tiles.photos.lastOrNull { it.stationPhoto }
                StationTiles(
                    tiles,
                    modifier = Modifier.tourTarget(TourStep.PHOTO),
                    onOpen = { t -> sheetFor = t.row.item.id },
                    onTake = { t ->
                        val kind = if (t.stationPhoto) PhotoKind.PLACE else defaultKind(t.row.item.type)
                        actionsFor(PhotoSection(t.row, null)).takePhoto(kind)
                    },
                    onChoose = { t ->
                        pickFor = t.row.item.id + "|" + (if (t.stationPhoto) PhotoKind.PLACE else defaultKind(t.row.item.type))
                        pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    morePlace = placeTile?.takeIf { it.collected },
                    onCollect = { t -> if (t.stationPhoto) actionsFor(PhotoSection(t.row, null)).takePhoto(PhotoKind.PLACE) else collect(t.row) },
                    // Collected on a past day: the same path as the calendar beside Collect in a thing's sheet
                    onCollectOn = { t, day -> collectOn(t.row, day) },
                    onNoneHere = { t -> vm.setNoneHere(t.row.item.id, true) },
                    onTellCatalogue = { t ->
                        vm.log.i("Report", "Opened the availability form")
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(CatalogueReport.url(CatalogueReport.Kind.AVAILABILITY, t.row.item)))) }
                    },
                    // + Ekitag: another tag here, through Which tag? (its line and design)
                    onAddTag = if (anyTag) ({
                        pickFor = shown.first().item.id + "|" + PhotoKind.EKITAG
                        pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) else null,
                )
            } else run {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).tipAnchor(TipId.PLACE).tourTarget(TourStep.PLACE)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shown.forEachIndexed { i, t ->
                            ThingChip(
                                t, chipLabel(i),
                                onTap = { if (t.collected || t.noneHere) sheetFor = t.item.id else collect(t) },
                                onHold = { camera(t) }, holdLabel = holdLabel(t, chipLabel(i)),
                            )
                        }
                    }
                    if (shown.any { !it.collected }) Text(
                        stringResource(R.string.place_chip_hint), Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // On a station the tiles are its photos (owner, 2026-12-15); each thing's page keeps all of its own
            if (!atStation) {
            Box(Modifier.tourTarget(TourStep.PHOTO)) { SectionTitle(stringResource(R.string.place_your_photos)) }
            // Each thing's photos under its name: tap a photo to see it, change its kind, make it the cover or remove
            // it; tap a dotted square to add one. A picture stored on two things here shows once, under the first (#296)
            val sectionPhotos = io.github.thisisartman.collectibles.data.SamePhoto.once(
                sections.map { s ->
                    findsById[s.main.item.id].orEmpty().flatMap { it.photos } +
                        s.ekitag?.let { e -> findsById[e.item.id].orEmpty().flatMap { it.photos } }.orEmpty()
                },
            )
            sections.forEachIndexed { i, s ->
                androidx.compose.runtime.key("photos-" + s.main.item.id) {
                    if (sections.size > 1) {
                        val label = labels[i].let { l -> if (labels.count { it == l } > 1) l + sep() + s.main.item.displayName(ja) else l }
                        Text(
                            label, Modifier.padding(start = 16.dp, end = 16.dp, top = if (i == 0) 0.dp else 12.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ItemPhotos(
                        s.main.item.type, sectionPhotos[i], actionsFor(s), coverId = s.main.item.coverPhotoId, shownUri = s.main.photoUri,
                        // A station without an Ekitag here has no Ekitag screenshot square (#153)
                        hasEkitag = s.main.item.type != ItemType.EKI_STAMP || s.ekitag != null,
                    )
                }
            }
            }
            Spacer(Modifier.height(24.dp))
        }

        if (inSheet) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            PlaceHero(heroUri, coverPages, counted, onOpen = { id -> sheetFor = id }, menu = heroMenu)
            body()
        } else FixedHeroPage(heroUri, coverPages, counted, onOpen = { id -> sheetFor = id }, onBack = onBack, menu = heroMenu, body = body)

        // The tag's line read from its screenshot, for Yes on its page and as the pick in Change
        val tagOpen = (editTag ?: sheetFor)?.let { id -> shown.firstOrNull { it.item.id == id && it.item.type == ItemType.EKITAG } }
        val tagShot = tagOpen?.let { t -> findsById[t.item.id].orEmpty().flatMap { it.photos }.firstOrNull { it.role == PhotoKind.EKITAG && !it.missing }?.contentUri }
        var lineGuess by remember(tagShot) { mutableStateOf<String?>(null) }
        var lineReading by remember(tagShot) { mutableStateOf(tagShot != null) }
        LaunchedEffect(tagShot) {
            if (tagShot != null && hereLines.isNotEmpty()) lineGuess = vm.readTagLine(context, android.net.Uri.parse(tagShot), hereLines)?.let(::lineLabel)
            lineReading = false
        }
        editTag?.let { id ->
            val subs by vm.subTypes.collectAsStateWithLifecycle()
            val station = place.anchor.item
            WhichTagSheet(
                stationName = station.displayName(ja), lines = hereLines.map(::lineLabel), guessed = tagOpen?.item?.lineName ?: lineGuess, reading = lineReading,
                designs = io.github.thisisartman.collectibles.data.CollectibleGroups.subsOf(ItemType.EKITAG.name, subs), ja = ja,
                onNewDesign = { name -> vm.addSubType(name, ItemType.EKITAG.name, "ekitag") },
                onSave = { line, sub, note -> confirm(); vm.changeTag(id, line, sub, note); editTag = null },
                onDismiss = { editTag = null },
            )
        }
        val open = sheetFor?.let { sid -> shown.firstOrNull { it.item.id == sid } }
        if (open != null) {
            val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(onDismissRequest = { sheetFor = null }, sheetState = state) {
                val finds = findsById[open.item.id].orEmpty()
                val own = photoOf(open.photoUri)?.first?.takeIf { p -> finds.any { f -> f.photos.any { it.id == p.id } } }
                ThingSheet(
                    open, vm, finds, thingActions(open),
                    onCollect = { collect(open) },
                    onCollectOn = { day -> collectOn(open, day) },
                    onTake = { thingActions(open).takePhoto(defaultKind(open.item.type)) },
                    onChoose = { choose(open) },
                    tidyPhoto = own?.takeIf { untidied(open.item.type, it) && it.id !in tidy.notNow },
                    onTidy = { p, how -> tidyEdit = p to how },
                    onNotNow = { tidy.dismiss(it) },
                    onClose = { sheetFor = null },
                    // Your own thing removed: the page closes when it was the only one, else its sheet does
                    onRemoved = { sheetFor = null; if (place.things.size == 1) onBack() },
                    // Its line, asked here (owner, 2026-12-15): the line read from the screenshot, Yes or Change
                    lineAsk = if (open.item.type == ItemType.EKITAG && open.collected && open.item.lineName == null && hereLines.isNotEmpty())
                        LineAsk(lineGuess, lineReading, onYes = { l -> confirm(); vm.changeTag(open.item.id, l, open.item.subTypeId, null) }, onChange = { editTag = open.item.id })
                    else null,
                )
            }
        }
    }
}

/** The kind a photo taken or chosen from a chip or sheet is kept as: an Ekitag's screenshot, else the thing's first. */
private fun defaultKind(type: ItemType): String = if (type == ItemType.EKITAG) PhotoKind.EKITAG else photoKinds(type).first()

/**
 * A stamp photo the app has not tidied: kept whole (no cut, so no original kept) and never boosted or turned down.
 * Photos from before originals were kept (schema v7) may have been cut, so they are left alone.
 */
internal fun untidied(type: ItemType, p: Photo): Boolean =
    PhotoBundle.cropsStamp(type, p.role) && p.originalUri == null && p.cleaned == null && !p.missing &&
        p.createdAt >= io.github.thisisartman.collectibles.photo.EditOriginal.ORIGINALS_SINCE

/** The photos whose "Tidy this photo?" was answered Not now, kept on the phone so it does not come back. */
private class TidyNotNow(val notNow: Set<String>, val dismiss: (String) -> Unit)

@Composable
private fun rememberTidyNotNow(context: Context): TidyNotNow {
    val prefs = remember { context.getSharedPreferences("place_page", Context.MODE_PRIVATE) }
    var set by remember { mutableStateOf(prefs.getStringSet("tidy_not_now", emptySet()).orEmpty().toSet()) }
    return TidyNotNow(set) { id -> set = set + id; prefs.edit().putStringSet("tidy_not_now", set).apply() }
}

/**
 * The phone's place page (owner, 2026-12-08, board 9): the picture edge to edge and square, fixed at the top and
 * reaching up under the status bar, with Back and ⋮ on it; the page is a sheet with round top corners that scrolls up
 * over the picture, and can always scroll far enough to cover it. No picture yet: a lower band with the ring. Back and
 * ⋮ fade as the sheet comes up to them (the phone's back gesture still works).
 */
@Composable
private fun ColumnScope.FixedHeroPage(
    uri: String?, pages: List<CoverPage>, things: List<ItemRow>, onOpen: (String) -> Unit, onBack: () -> Unit, menu: @Composable () -> Unit, body: @Composable () -> Unit,
) {
    val openPicture = stringResource(R.string.item_picture_open)
    // Not saved: coming back to the page starts on the cover again (owner, 2026-12-15)
    val pageCount by androidx.compose.runtime.rememberUpdatedState(pages.size.coerceAtLeast(1))
    val pager = remember { androidx.compose.foundation.pager.PagerState(0) { pageCount } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density)
    val scroll = rememberScrollState()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val heroH = if (uri != null) maxWidth else maxWidth / 2
        val pageH = maxHeight
        val overlap = 24.dp
        val (bmp, done) = if (uri != null) rememberPicture(uri, 1200) else (null to true)
        // Behind everything, the colour at the picture's bottom edge, so pulling the sheet down or its round corners
        // never show another colour under the picture (owner, 2026-12-08)
        val edgeColour = remember(bmp) { bmp?.let { bottomEdgeColour(it) } }
        if (edgeColour != null) Box(Modifier.fillMaxSize().background(edgeColour))
        // The picture, fixed; drawn up under the status bar, with a light shade there so the clock stays readable
        Box(
            Modifier.fillMaxWidth().layout { m, c ->
                val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, heroH.roundToPx() + statusTop))
                layout(c.maxWidth, heroH.roundToPx()) { p.place(0, -statusTop) }
            }.background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().padding(top = with(density) { statusTop.toDp() }), contentAlignment = Alignment.Center) {
                if (uri != null && pages.isNotEmpty()) {
                    // Swiped from the gap above the page (it lies over the picture), so the pager takes no touches itself
                    androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = false) { i ->
                        CoverImage(pages[i.coerceAtMost(pages.size - 1)].uri, things)
                    }
                    CoverMarks(pages, pager.currentPage, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = overlap + 10.dp))
                } else if (uri != null) when {
                    bmp != null -> Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    done -> SectorRing(things, 120.dp, asPlace = true)
                    else -> CircularProgressIndicator()
                } else SectorRing(things, 96.dp, asPlace = true)
            }
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(with(density) { statusTop.toDp() } + 24.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent))),
            )
        }
        // The page, scrolling over the picture: the gap above it opens the picture
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(
                Modifier.fillMaxWidth().height(heroH - overlap).then(
                    if (uri != null) Modifier
                        .draggable(
                            androidx.compose.foundation.gestures.rememberDraggableState { d -> pager.dispatchRawDelta(-d) },
                            androidx.compose.foundation.gestures.Orientation.Horizontal,
                            onDragStopped = { v ->
                                val from = pager.settledPage
                                val to = when { v < -400f -> from + 1; v > 400f -> from - 1; else -> pager.currentPage }
                                scope.launch { pager.animateScrollToPage(to.coerceIn(0, pages.size.coerceAtLeast(1) - 1)) }
                            },
                        )
                        .clickable(onClickLabel = openPicture, role = androidx.compose.ui.semantics.Role.Image) {
                            pages.getOrNull(pager.currentPage)?.let { onOpen(it.itemId) }
                        } else Modifier,
                ),
            )
            Column(
                Modifier.fillMaxWidth().heightIn(min = pageH)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MaterialTheme.colorScheme.background)
                    .padding(top = 8.dp),
            ) { body() }
        }
        // Back and ⋮ on the picture, fading as the sheet's edge reaches them
        val edge = with(density) { (heroH - overlap).toPx() } - scroll.value
        val below = with(density) { 64.dp.toPx() }
        val shown = ((edge - below) / with(density) { 24.dp.toPx() }).coerceIn(0f, 1f)
        if (shown > 0f) Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).alpha(shown),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.45f), contentColor = Color.White),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            menu()
        }
    }
}

/** The average colour of [bmp]'s bottom rows, opaque: what fills the page behind a fixed picture. */
private fun bottomEdgeColour(bmp: android.graphics.Bitmap): Color {
    val rows = 4.coerceAtMost(bmp.height)
    val step = (bmp.width / 64).coerceAtLeast(1)
    var r = 0L; var g = 0L; var b = 0L; var n = 0L
    for (y in bmp.height - rows until bmp.height) for (x in 0 until bmp.width step step) {
        val c = bmp.getPixel(x, y)
        r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
    }
    return Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}

/** The place's picture, large, with the ⋮ menu over its corner; no picture yet, the place's ring. Tap to see it whole. */
@Composable
private fun PlaceHero(uri: String?, pages: List<CoverPage>, things: List<ItemRow>, onOpen: (String) -> Unit, menu: @Composable () -> Unit) {
    val openPicture = stringResource(R.string.item_picture_open)
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Box(
            // Square, as stamps and Ekitags are (a wider frame cut a round stamp's top and bottom off, 2026-12-08);
            // no picture yet, a low band with the ring
            Modifier.heightIn(max = if (uri != null) 340.dp else 180.dp).aspectRatio(if (uri != null) 1f else 2f).clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (uri != null && pages.isNotEmpty()) {
                val pageCount by androidx.compose.runtime.rememberUpdatedState(pages.size)
                val pager = remember { androidx.compose.foundation.pager.PagerState(0) { pageCount } }
                androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                    val pg = pages[i.coerceAtMost(pages.size - 1)]
                    CoverImage(pg.uri, things, Modifier.fillMaxSize().tapShape(RoundedCornerShape(20.dp), onClickLabel = openPicture) { onOpen(pg.itemId) })
                }
                CoverMarks(pages, pager.currentPage, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp))
            } else SectorRing(things, 96.dp, asPlace = true)
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { menu() }
        }
    }
}

/**
 * The name in the app's language, large, with the other language under it and the kind beside it (board 6); the
 * prefecture (and city, in Japanese) as a chip with the lines, distance and count, and a round Directions button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceHeader(item: Item, name: String, other: String?, kindIcon: androidx.compose.ui.graphics.vector.ImageVector, kind: String, details: String, meters: Double?) {
    val ja = isJapanese()
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                other?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            // The kind as a muted chip, like the place chip (owner, 2026-12-08)
            Surface(Modifier.padding(start = 12.dp, top = 4.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(kindIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(kind, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        // No address line (owner, 2026-12-08: "city, prefecture is enough with the directions button"): the chip, the
        // lines and distance, and Directions at the row's end
        val toPlace = item.lat != null && item.lng != null && (meters == null || meters >= HERE_M)
        // The place chip with Directions right after it, the chip's height (owner's hand edit on board 9, 2026-12-08);
        // the button is drawn 30 dp but takes taps over 48 dp. The lines and distance on the line under them
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val pref = item.prefecture?.takeIf { it.isNotBlank() }
            if (pref != null) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    // The city in Japanese only: the catalogue has no English city names, so English shows the prefecture
                    val town = item.municipality?.takeIf { ja && it.isNotBlank() }
                    Text(listOfNotNull(prefectureName(pref, ja), town).joinToString(" "), style = MaterialTheme.typography.labelLarge)
                }
            }
            // Standing at the place, directions help nobody
            if (toPlace) {
                val label = distanceText(meters)?.let { stringResource(R.string.item_directions, it) } ?: stringResource(R.string.item_directions_plain)
                Box(
                    // 48 dp to tap, pulled left so the drawn button sits 8 dp after the chip (9 dp margin inside the 48)
                    Modifier.offset(x = if (pref != null) (-1).dp else (-9).dp).size(48.dp).clip(CircleShape)
                        .clickable(onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button) { openDirections(context, item, meters) },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(Modifier.size(30.dp), shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_directions), contentDescription = label,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        if (details.isNotBlank()) Text(
            details, Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A thing to collect, as a chip (board 7): still to get, "+" and its kind; collected, gold with a check; none here,
 * plain. Tap collects it (or opens it once collected); hold opens the camera. TalkBack offers both as actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThingChip(t: ItemRow, label: String, onTap: () -> Unit, onHold: () -> Unit, holdLabel: String) {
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
private fun TidyBubble(boost: Boolean, onCrop: () -> Unit, onBoost: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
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

/**
 * One thing's small page, in a sheet (board 7, owner 2026-12-08: "the tiny mini page of the Ekitag, the mini page for
 * the station stamp"): its picture and name with a check once collected; the day it was collected, to change; "Add a
 * photo?" with Take photo and Choose photo until it has one, then its photos with a "+"; "Tidy this photo?" for a stamp
 * the app kept whole; still to get, None here and Collect. Then where to get it, directions, its finds (how many,
 * what you paid, remove), and Edit, the catalogue reports and Remove in its ⋮ menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThingSheet(
    t: ItemRow, vm: MainViewModel, finds: List<FindWithPhotos>, actions: FindPhotoActions,
    onCollect: () -> Unit, onCollectOn: (Long) -> Unit, onTake: () -> Unit, onChoose: () -> Unit,
    tidyPhoto: Photo?, onTidy: (Photo, EditStart) -> Unit, onNotNow: (String) -> Unit,
    onClose: () -> Unit, onRemoved: () -> Unit,
    lineAsk: LineAsk? = null,
) {
    val ja = isJapanese()
    val context = LocalContext.current
    val tick = rememberTick()
    val item = t.item
    val name = item.displayName(ja)
    val own = item.origin == Origin.USER
    var editing by rememberSaveable(item.id) { mutableStateOf(false) }
    // Opened from "Add the Japanese name" (#297): the sheet starts at its place search, for that name only
    var suggest by rememberSaveable(item.id) { mutableStateOf<MissingName?>(null) }
    var confirmRemove by remember(item.id) { mutableStateOf(false) }
    if (editing) ItemEditSheet(item, vm, onDismiss = { editing = false; suggest = null }, suggest = suggest)
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(if (own) R.string.item_remove_title else R.string.item_remove_collection_title)) },
            text = { Text(stringResource(if (own) R.string.item_remove_text else R.string.item_remove_collection_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    vm.removeItem(item.id, alsoItem = own) { if (own) onRemoved() }
                }) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val photos = finds.flatMap { it.photos }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 4.dp, bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Your photo, else the card's own picture, else its type mark; a picture opens full screen, with Edit
            var big by remember { mutableStateOf(false) }
            val cards by io.github.thisisartman.collectibles.photo.CardPictures.have.collectAsStateWithLifecycle()
            val picture = t.photoUri ?: item.code?.takeIf { it in cards && item.type == ItemType.MANHOLE_CARD }
                ?.let { io.github.thisisartman.collectibles.photo.CardPictures.uri(context, it) }
            val openPicture = stringResource(R.string.item_picture_open)
            Mark(
                t, 64.dp,
                if (picture != null) Modifier.tapShape(RoundedCornerShape(64.dp * 0.22f), onClickLabel = openPicture) { big = true }
                    .semantics { contentDescription = openPicture } else Modifier,
            )
            val ownPhoto = if (picture == null || !io.github.thisisartman.collectibles.photo.PhotoStore.isApp(picture)) null
            else photos.firstOrNull { it.contentUri == picture }
            if (big && picture != null) FullscreenPhoto(
                picture, onClose = { big = false }, onEdit = ownPhoto?.let { p -> { big = false; onTidy(p, EditStart.NONE) } },
                boosted = ownPhoto?.let { io.github.thisisartman.collectibles.photo.BoostMark.on(item.type, it) } == true,
            )
            Spacer(Modifier.width(12.dp))
            // A station's stamp or Ekitag is named after the station, which the page already says: its sheet leads with
            // what it is, "Station stamp", and the station under it (owner, 2026-12-09)
            val stampOfStation = item.type == io.github.thisisartman.collectibles.data.ItemType.EKI_STAMP ||
                item.type == io.github.thisisartman.collectibles.data.ItemType.EKITAG
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (stampOfStation) kindName(item) else item.cardTitle(ja).first, Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (t.collected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.state_collected), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
                // A tag or stamp with its line (board 14): "Ueno Station, Ginza Line"
                val sub = if (stampOfStation) item.cardTitle(ja).first + (item.lineName?.let { ", $it" } ?: "") else kindName(item)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ThingMenu(t, onEdit = { suggest = null; editing = true }, onRemove = { confirmRemove = true }, vm)
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.place_close)) }
        }
        Column(Modifier.padding(end = 12.dp)) {
            ThingNameLines(item, ja)
            // Its line and design as chips (board 14); Regular shows no design chip
            val subs by vm.subTypes.collectAsStateWithLifecycle()
            val design = item.subTypeId?.let { id -> subs.firstOrNull { it.id == id } }
            if (item.lineName != null || design != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.lineName?.let { l -> androidx.compose.material3.SuggestionChip(onClick = {}, enabled = false, label = { Text(l) }) }
                    design?.let { d -> androidx.compose.material3.SuggestionChip(onClick = {}, enabled = false, label = { Text(if (ja) d.nameJa ?: d.name else d.name) }) }
                }
            }
            lineAsk?.let { a -> LineSuggestion(a) }
            // Only an English or only a Japanese name: offer the other from OpenStreetMap (#297)
            NameGap.missing(item)?.let { m -> MissingNameLine(m) { suggest = m; editing = true } }
            tidyPhoto?.let { p ->
                TidyBubble(
                    boost = PhotoBundle.cropsStamp(item.type, p.role),
                    onCrop = { onTidy(p, EditStart.AUTO_CROP) }, onBoost = { onTidy(p, EditStart.BOOST) }, onNotNow = { onNotNow(p.id) },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            val latest = finds.firstOrNull()?.find
            if (t.collected && latest != null) {
                // The day of the latest find changes here; a day before collecting is picked with the calendar beside Collect
                var pickDay by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.place_collected_on, latest.acquiredAt?.let { dateText(it) } ?: stringResource(R.string.find_date_unavailable)),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                    )
                    IconButton(onClick = { pickDay = true }) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.place_change_date)) }
                }
                if (pickDay) DateDialog(latest.acquiredAt, onClose = { pickDay = false }) { day -> vm.setFindDate(latest.id, day) }
            } else if (!t.collected) {
                // Found nothing at the place (owner, 2026-11-07): mark it, so it stops being "to get"
                NoneHereRow(item, t.noneHere, onSet = { tick(); vm.setNoneHere(item.id, it) })
                // Collected before today: the calendar beside Collect picks the day (owner, 2026-12-15)
                var pickCollectDay by remember { mutableStateOf(false) }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onCollect, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(painterResource(R.drawable.ic_collect), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.got_it), maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton(onClick = { pickCollectDay = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.collected_on))
                    }
                }
                if (pickCollectDay) DateDialog(null, onClose = { pickCollectDay = false }) { day -> onCollectOn(day) }
            }
            if (t.collected && photos.isEmpty()) {
                Text(stringResource(R.string.place_photo_q), Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // An Ekitag is a screenshot from its app: no camera (owner, 2026-12-08), so Choose is the one button
                    if (item.type == ItemType.EKITAG) Button(onClick = onChoose, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.place_choose_photo), maxLines = 1)
                    } else {
                        Button(onClick = onTake, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.place_take_photo), maxLines = 1)
                        }
                        FilledTonalButton(onClick = onChoose, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.place_choose_photo), maxLines = 1)
                        }
                    }
                }
            }
        }
        if (photos.isNotEmpty()) {
            Text(
                stringResource(R.string.item_photos), Modifier.padding(top = 16.dp, bottom = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(Modifier.padding(end = 12.dp)) {
                ItemPhotos(
                    item.type, photos, actions, coverId = item.coverPhotoId, shownUri = t.photoUri,
                    hasEkitag = item.type != ItemType.EKI_STAMP, hasStamp = item.type != ItemType.EKITAG, edge = 0.dp,
                )
            }
        }
        Column(Modifier.padding(end = 12.dp)) {
            if (hasFacts(context, item, t.collected)) Facts(item, Modifier.fillMaxWidth().padding(top = 12.dp), collected = t.collected)
            val meters = vm.distanceTo(t)
            val toPlace = item.lat != null && item.lng != null && (meters == null || meters >= HERE_M)
            // A card's cover, where the card says it is (#203)
            val cLat = item.coverLat
            val cLng = item.coverLng
            val coverMeters = vm.distanceToCover(item)
            val toCover = (item.type == ItemType.MANHOLE_CARD || item.type == ItemType.DAM_CARD) && cLat != null && cLng != null &&
                (coverMeters == null || coverMeters >= HERE_M)
            if (toPlace || toCover) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (toPlace) FilledTonalButton(onClick = { openDirections(context, item, meters) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_directions), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(distanceText(meters)?.let { stringResource(R.string.item_directions, it) } ?: stringResource(R.string.item_directions_plain), maxLines = 1)
                }
                if (toCover && cLat != null && cLng != null) OutlinedButton(onClick = { openCoverDirections(context, cLat, cLng, coverMeters) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(painterResource(if (item.type == ItemType.DAM_CARD) R.drawable.ic_type_dam else R.drawable.ic_type_manhole), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val dam = item.type == ItemType.DAM_CARD
                    Text(
                        distanceText(coverMeters)?.let { stringResource(if (dam) R.string.item_dam_directions else R.string.item_cover_directions, it) }
                            ?: stringResource(if (dam) R.string.item_dam_directions_plain else R.string.item_cover_directions_plain),
                        maxLines = 1,
                    )
                }
            }
            // Each time you collected it, newest first: tap one for how many and what you paid; Map; remove
            if (finds.isNotEmpty()) {
                Text(
                    stringResource(R.string.item_your_record), Modifier.padding(top = 16.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Cost only where something is paid: goshuin, and your own collections that note it (owner, 2026-11-07)
                val custom = item.customTypeId?.let { LocalCustomTypes.current[it] }
                val hasCost = item.type == ItemType.GOSHUIN || (item.type == ItemType.CUSTOM && custom?.hasCost == true)
                finds.forEach { f ->
                    androidx.compose.runtime.key(f.find.id) {
                        CollectionRow(
                            f, ja, name, onRemoveFind = { vm.removeFind(f.find.id) },
                            hasCost = hasCost, onQuantity = { vm.setQuantity(f.find.id, it) }, onCost = { vm.setCost(f.find.id, it) },
                            onSetDate = { vm.setFindDate(f.find.id, it) },
                        )
                    }
                }
            }
        }
    }
}

/** The card's ⋮ menu: Edit, the three catalogue reports, and Remove (your own thing) or Remove from collection. */
@Composable
private fun ThingMenu(t: ItemRow, onEdit: () -> Unit, onRemove: () -> Unit, vm: MainViewModel) {
    val context = LocalContext.current
    val own = t.item.origin == Origin.USER
    var more by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { more = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
            // Edit its name, place or position (owner, 2026-11-08)
            DropdownMenuItem(text = { Text(stringResource(R.string.edit_title)) }, onClick = { more = false; onEdit() })
            // Catalogue reports (0.6, #1): the form on GitHub opens with this thing filled in
            listOf(
                CatalogueReport.Kind.AVAILABILITY to R.string.report_availability,
                CatalogueReport.Kind.CORRECTION to R.string.report_correction,
                CatalogueReport.Kind.ADD to R.string.report_add,
            ).forEach { (kind, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        more = false
                        vm.log.i("Report", "Opened the ${kind.name.lowercase()} form")
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(CatalogueReport.url(kind, t.item)))) }
                    },
                )
            }
            // Remove (owner, 2026-11-09): a thing you added goes entirely; a catalogue thing leaves your collection
            if (own || t.collected) DropdownMenuItem(
                text = { Text(stringResource(if (own) R.string.item_remove else R.string.item_remove_collection)) },
                onClick = { more = false; onRemove() },
            )
        }
    }
}

/** One set of photos on the place page: a thing, or a station's stamp with its Ekitag (as on the station page). */
private class PhotoSection(val main: ItemRow, val ekitag: ItemRow?)

/** The place's things as photo sections: a station's Ekitag folds into its stamp when both are at the place. */
private fun photoSections(things: List<ItemRow>, rows: List<ItemRow>): List<PhotoSection> {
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


/** One page of a place's cover: a collected thing's picture, what it is, and the thing a tap opens. */
data class CoverPage(val uri: String, val label: String, val itemId: String)

@Composable
private fun CoverImage(uri: String, things: List<ItemRow>, modifier: Modifier = Modifier.fillMaxSize()) {
    val (bmp, done) = rememberPicture(uri, 1200)
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            bmp != null -> Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            done -> SectorRing(things, 120.dp, asPlace = true)
            else -> CircularProgressIndicator()
        }
    }
}

/**
 * The cover's chip and dots, on the picture (owner, 2026-12-15): the chip stays where it is and changes size, its
 * name fading to the next; the dots count only the things with a picture.
 */
@Composable
private fun CoverMarks(pages: List<CoverPage>, page: Int, modifier: Modifier) {
    val p = pages.getOrNull(page) ?: return
    Box(modifier) {
        Surface(
            Modifier.align(Alignment.BottomStart).widthIn(max = 200.dp).animateContentSize(),
            shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), contentColor = Color.White,
        ) {
            androidx.compose.animation.Crossfade(p.label, label = "cover chip") { t ->
                Text(t, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        if (pages.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pages.indices.forEach { i ->
                Box(Modifier.size(if (i == page) 8.dp else 6.dp).background(Color.White.copy(alpha = if (i == page) 1f else 0.6f), CircleShape))
            }
        }
    }
}


/** A tag's line asked on its page: the line read from its screenshot (null: none read), Yes, or Change. */
class LineAsk(val guess: String?, val reading: Boolean, val onYes: (String) -> Unit, val onChange: () -> Unit)

@Composable
private fun LineSuggestion(a: LineAsk) {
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
