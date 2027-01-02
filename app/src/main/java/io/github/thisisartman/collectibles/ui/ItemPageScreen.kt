package io.github.thisisartman.collectibles.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab as TabItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoBundle
import io.github.thisisartman.collectibles.data.PhotoKind
import io.github.thisisartman.collectibles.data.ReportKind
import kotlinx.coroutines.launch

/**
 * One page for every place and every collectible (item pages, Phase 4; owner 2026-12-22 to 2026-12-30, Round 5): a top
 * bar with Back, the name, the map and ⋮; the top picture beside the box or across the top by its shape ([topLayout]);
 * the box with the name, a few standard lines ([boxLines]) and the type marks ([typeMarks]); the tabs ([tabs]: Info, a
 * place's collectibles, Photos), always opening on Info; and a fixed bar at the bottom ([barActions]).
 *
 * [itemPage] is the item route (`item/{id}`, a collectible's own page); otherwise [id] names any thing at a place and
 * the place's page opens, with [openArg] a find row's ask for one of its collectibles ([focusTarget]). [onOpenItem]
 * opens a collectible's own page from the grid; [onShowOnMap] shows a thing on the map; [onOpenLine] a line's page.
 * [backToInfo] lets Back on a tab other than Info go to Info first ([tabBack]); Nearby's tablet sheet turns it off
 * while a pin card is open, which Back closes first.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemPageScreen(
    vm: MainViewModel, id: String, itemPage: Boolean, openArg: String?, onBack: () -> Unit, inSheet: Boolean = false,
    backToInfo: Boolean = true,
    onOpenItem: (String) -> Unit = {}, onShowOnMap: ((ItemRow) -> Unit)? = null, onOpenLine: ((String) -> Unit)? = null,
) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val here by vm.here.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val stations by vm.lineStations.collectAsStateWithLifecycle()
    // The place's things as last seen: removing the thing the page was opened for still finds the place by the rest
    var known by remember { mutableStateOf(listOf<String>()) }
    val place = remember(rows, id, known) { Places.placeOf(rows, listOf(id) + known) }
    LaunchedEffect(place) { place?.let { p -> known = p.things.map { it.item.id } } }
    // A find row's ask (Timeline, search) for one collectible of a shared place opens its own page over the place, once
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(place, openArg) {
        val p = place ?: return@LaunchedEffect
        if (focused) return@LaunchedEffect
        focused = true
        // The item route is that collectible's page already: its ask is used up here
        if (itemPage) Places.FindFocus.takeAsk(id) else focusTarget(p, openArg)?.let(onOpenItem)
    }
    if (place == null) {
        TopAppBar(
            windowInsets = if (inSheet) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
            title = { },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
        )
        return
    }
    val page = remember(place, id, itemPage) { pageOf(place, if (itemPage) id else null) }
    val ids = place.things.map { it.item.id }
    // Each thing's finds, by its id: its photos, and the latest find that a new photo goes on
    val findsById by remember(ids) {
        kotlinx.coroutines.flow.combine(ids.map { vm.finds(it) }) { all -> ids.zip(all.toList()).toMap() }
    }.collectAsStateWithLifecycle(emptyMap())
    // A Place shows its own place picture, as on the ring (#293); a station's stamp and Ekitag share one photo set
    val shown = remember(place.things) { place.things.map { Places.ownPicture(it) } }
    fun shownOf(r: ItemRow) = shown.firstOrNull { it.item.id == r.item.id } ?: r
    val one = (page as? PageOf.One)?.let { shownOf(it.row) }
    val main = shownOf(mainRow(page))
    val photo = LocalPhoto.current
    val context = LocalContext.current
    val confirm = rememberConfirm()
    val scope = rememberCoroutineScope()
    val ekitagLabel = sep() + stringResource(R.string.type_ekitag)
    fun named(who: ItemRow) = who.item.displayName(ja).let { if (who.item.type == ItemType.EKITAG) it + ekitagLabel else it }
    var editTag by rememberSaveable { mutableStateOf<String?>(null) }
    val atStation = place.kind == PlaceKind.STATION

    // The photo actions per section: a photo goes on the latest find, and with none yet, adding a photo collects the
    // thing first. On a station an Ekitag screenshot goes on the Ekitag
    fun actionsFor(s: PhotoSection): FindPhotoActions {
        val target = findsById[s.main.item.id]?.firstOrNull()?.find?.id
        val tagTarget = s.ekitag?.let { findsById[it.item.id]?.firstOrNull()?.find?.id }
        // Else the thing the photo's kind is at the station ([KindRoute], owner 2026-12-31): a stamp photo on an
        // Ekitag's square goes on the station's stamp, an Ekitag photo on a stamp's square on the station's Ekitag
        fun owner(kind: String): Pair<ItemRow, String?> {
            if (s.ekitag != null && kind == PhotoKind.EKITAG) return s.ekitag to tagTarget
            val to = io.github.thisisartman.collectibles.data.KindRoute.route(s.main.item, kind, shown.map { it.item })
            val who = (to as? io.github.thisisartman.collectibles.data.KindRoute.To.Item)?.id?.let { tid -> shown.firstOrNull { it.item.id == tid } } ?: s.main
            return if (who.item.id == s.main.item.id) s.main to target else who to findsById[who.item.id]?.firstOrNull()?.find?.id
        }
        return FindPhotoActions(
            takePhoto = { kind ->
                val (who, t) = owner(kind)
                // Collected already: the latest find, or a find of its own for a second stamp or tag (2026-12-22)
                if (t != null) vm.cameraFind(who.item.id, named(who), kind) { fid, isNew -> photo.capture(fid, newFind = isNew) }
                // A cover of a card not collected: a cover find, the card still to get (owner, 2026-12-31)
                else if (io.github.thisisartman.collectibles.data.CoverFind.starts(who.item.type, kind, who.collected)) vm.coverCamera(who.item.id) { fid -> photo.capture(fid, newFind = true) }
                else vm.gotIt(who, named(who)) { fid -> vm.nextPhotoKind(fid, kind); photo.capture(fid, newFind = true) }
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
            setLabel = vm::setPhotoLabel,
            remove = vm::removePhoto,
            setCover = { pid -> vm.setCover(s.main.item.id, pid) },
            edit = vm::editPhoto,
        )
    }
    fun thingActions(t: ItemRow) = actionsFor(PhotoSection(t, null))
    // Choose photo: which thing and kind, kept so the gallery's answer still lands if the page is rebuilt
    var pickFor by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        val p = pickFor
        pickFor = null
        val t = p?.substringBefore('|')?.let { tid -> shown.firstOrNull { it.item.id == tid } }
        if (uri != null && p != null && t != null) thingActions(t).pickPhoto(uri, p.substringAfter('|'))
    }
    fun choose(t: ItemRow, kind: String = defaultKind(t.item.type)) {
        pickFor = t.item.id + "|" + kind
        pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    var tab by rememberSaveable(page::class.simpleName, id) { mutableStateOf(openingTab(page, pageCollected(page))) }
    // Back on Photos or the collectibles tab goes to Info first; on Info it leaves the page (owner, 2026-12-31). Composed
    // here, ahead of the sheets and dialogs below, so anything open over the page still closes first
    androidx.activity.compose.BackHandler(enabled = backToInfo && tabBack(tab) != null) { tabBack(tab)?.let { tab = it } }
    // A collectible's own page, from a grid or a chip: the place's own page when it would be this same page again
    fun open(t: ItemRow) { if (pageOf(place, t.item.id) is PageOf.One && t.item.id != one?.item?.id) onOpenItem(t.item.id) else tab = Tab.INFO }
    // Collected at once, dated today; from a square or a chip its own page opens to add a photo or change the day
    fun collect(t: ItemRow, openIt: Boolean) { confirm(); vm.gotIt(t, named(t)); if (openIt) open(t) }
    // Collected on a day before today (owner, 2026-12-15): the calendar beside Collect, or a station square's menu
    fun collectOn(t: ItemRow, day: Long, openIt: Boolean) { confirm(); vm.gotItOn(t, named(t), day); if (openIt) open(t) }
    fun hasPhoto(t: ItemRow) = findsById[t.item.id].orEmpty().any { it.photos.isNotEmpty() }
    // Hold Collect or a chip: the camera; still to collect, it is collected with the photo. An Ekitag is a screenshot,
    // so the photo picker, not the camera (owner, 2026-12-08)
    fun camera(t: ItemRow) {
        if (hasPhoto(t)) { open(t); return }
        confirm()
        val kind = defaultKind(t.item.type)
        val latest = findsById[t.item.id]?.firstOrNull()?.find?.id
        if (t.item.type == ItemType.EKITAG) { choose(t); return }
        if (latest != null) { vm.nextPhotoKind(latest, kind); photo.capture(latest) }
        else vm.gotIt(t, named(t)) { fid -> vm.nextPhotoKind(fid, kind); photo.capture(fid) }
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

    // Every line through the station, each operator's stamp on its own lines (2026-12-22: Iiyama and Hokuhoku at Tokamachi)
    val placeIds = ids.toSet()
    val hereLines = remember(lines, stations, placeIds) { io.github.thisisartman.collectibles.ui.hereLines(placeIds, lines, stations) }
    fun lineLabel(l: Line) = lineName(l, ja)
    val linesById = remember(hereLines, stations, ids) { linesByItem(ids, hereLines, stations) }
    fun tagLine(name: String?) = tagLineName(name, hereLines, ja)
    // What is at each line here (owner, 2027-01-02): a stamp and an Ekitag mark per line; a line with neither waits in
    // the menu's Hidden lines, and a hold on a line sets it. Only on a station's own page
    val lineMarks by vm.lineMarks.collectAsStateWithLifecycle()
    val stationKey = remember(place.things, page) {
        if (atStation && page is PageOf.APlace) io.github.thisisartman.collectibles.data.LineAvailability.stationKey(place.things.map { it.item }) else null
    }
    val lineHere = remember(hereLines, place.things, stations, lineMarks, stationKey) {
        if (stationKey == null) emptyMap() else io.github.thisisartman.collectibles.data.LineAvailability.of(hereLines, place.things, stations, lineMarks)
    }
    val shownLines = remember(hereLines, lineHere) { io.github.thisisartman.collectibles.data.LineAvailability.visible(hereLines, lineHere) }
    val hiddenLines = remember(hereLines, lineHere) { io.github.thisisartman.collectibles.data.LineAvailability.hidden(hereLines, lineHere) }
    var showHidden by rememberSaveable(place.id) { mutableStateOf(false) }
    var markLine by rememberSaveable(place.id) { mutableStateOf<String?>(null) }

    // The top picture: a place's own picture, or the collectible's photo, else a manhole card's catalogue picture
    val cards by io.github.thisisartman.collectibles.photo.CardPictures.have.collectAsStateWithLifecycle()
    val pictureUri = when (page) {
        is PageOf.APlace -> Places.picture(place.things)
        is PageOf.One -> one?.photoUri ?: one?.item?.code?.takeIf { it in cards && one.item.type == ItemType.MANHOLE_CARD }
            ?.let { io.github.thisisartman.collectibles.photo.CardPictures.uri(context, it) }
    }
    val hero = photoOf(pictureUri)
    // Edit, reports and Remove act on the page's main thing; Remove on a place page only where it is the one thing there
    var editing by rememberSaveable(main.item.id) { mutableStateOf(false) }
    var suggest by rememberSaveable(main.item.id) { mutableStateOf<MissingName?>(null) }
    var confirmRemove by remember(main.item.id) { mutableStateOf(false) }
    val own = main.item.origin == Origin.USER
    val canRemove = (own || main.collected) && (page is PageOf.One || place.things.size == 1)
    if (editing) ItemEditSheet(main.item, vm, onDismiss = { editing = false; suggest = null }, suggest = suggest)
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text(stringResource(if (own) R.string.item_remove_title else R.string.item_remove_collection_title)) },
        text = { Text(stringResource(if (own) R.string.item_remove_text else R.string.item_remove_collection_text)) },
        confirmButton = {
            TextButton(onClick = {
                confirmRemove = false
                // The page closes once removed, back to where it was opened (Poco, 2027-01-01: it stayed open showing
                // the removed thing as collected)
                vm.removeItem(main.item.id, alsoItem = own) { onBack() }
            }) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.cancel)) } },
    )
    var reporting by remember { mutableStateOf<Pair<io.github.thisisartman.collectibles.data.Item, ReportKind>?>(null) }
    reporting?.let { (item, kind) ->
        ReportSheet(item, kind, onDismiss = { reporting = null }, onSent = { vm.log.i("Report", "Sent the ${kind.name.lowercase()} report") })
    }
    var addingPhoto by remember { mutableStateOf<ItemRow?>(null) }
    addingPhoto?.let { t ->
        PhotoSourceDialog(
            stringResource(R.string.place_add_photo),
            onCamera = { addingPhoto = null; thingActions(t).takePhoto(defaultKind(t.item.type)) },
            onGallery = { addingPhoto = null; choose(t) },
            onDismiss = { addingPhoto = null },
        )
    }
    if (showHidden && hiddenLines.isNotEmpty()) HiddenLinesSheet(
        hiddenLines.map { LineLabel(it, it.colour) }, ja, onOpenLine?.let { o -> { l: Line -> showHidden = false; o(l.id) } },
        onMark = { l -> markLine = l.id }, onDismiss = { showHidden = false },
    )
    val marking = markLine?.let { id -> hereLines.firstOrNull { it.id == id } }
    if (marking != null && stationKey != null) LineMarkSheet(
        LineLabel(marking, marking.colour), Places.name(place, ja), lineHere[marking.id] ?: io.github.thisisartman.collectibles.data.LineHere(false, false), ja,
        onSet = { stamp, ekitag -> confirm(); vm.setLineMark(stationKey, marking.id, stamp, ekitag) },
        onOpen = onOpenLine?.let { o -> { markLine = null; showHidden = false; o(marking.id) } },
        onDismiss = { markLine = null },
    )
    // Add a photo: an Ekitag is a screenshot, so straight to the photo picker
    fun addPhoto(t: ItemRow) { if (t.item.type == ItemType.EKITAG) choose(t) else addingPhoto = t }

    val stationTitle = stringResource(R.string.station_title)
    val title = when (page) {
        is PageOf.APlace -> Places.name(place, ja)
        is PageOf.One -> when (page.row.item.type) {
            ItemType.EKI_STAMP -> stringResource(R.string.page_title_stamp, page.row.item.tileLabel(ja))
            ItemType.EKITAG -> stringResource(R.string.page_title_ekitag, page.row.item.tileLabel(ja))
            ItemType.MANHOLE_CARD -> page.row.item.code?.takeIf { it.isNotBlank() } ?: page.row.item.cardTitle(ja).first
            else -> page.row.item.displayName(ja)
        }
    }
    val boxName = when (page) {
        is PageOf.APlace -> Places.name(place, ja)
        is PageOf.One -> page.at?.takeIf { page.row.item.type == ItemType.EKI_STAMP || page.row.item.type == ItemType.EKITAG }?.let { Places.name(it, ja) }
            ?: page.row.item.cardTitle(ja).first
    }
    val allFinds = remember(findsById) { findsById.values.flatten() }
    // A station's box names the lines its page lists, so its "+N more" counts those only
    val boxLines = remember(page, allFinds, hereLines, shownLines, linesById, ja) {
        boxLines(page, allFinds, if (page is PageOf.APlace) shownLines else hereLines, linesById, ja)
    }
    val marks = remember(page) { typeMarks(page) }

    // Tips on the first place page: what the squares and Collect do, and Cover directions where there is a card (#224)
    val hasCard = place.things.any { it.item.type == ItemType.MANHOLE_CARD }
    TipHost(
        TipId.PLACE,
        listOfNotNull(
            TipLine(Icons.Filled.Add, null, stringResource(if (atStation) R.string.tip_station_tiles else R.string.tip_place_tiles)),
            TipLine(Icons.Filled.Check, null, stringResource(if (atStation) R.string.tip_station_collect else R.string.tip_place_collect)),
            if (hasCard) TipLine(Icons.Outlined.Directions, stringResource(R.string.item_cover_directions_plain), stringResource(R.string.tip_place_cover)) else null,
        ),
        enabled = true,
    )

    // The tag's line read from its screenshot, for Yes on its page and as the pick in Change
    val tagOpen = (editTag ?: one?.item?.id)?.let { tid -> shown.firstOrNull { it.item.id == tid && it.item.type == ItemType.EKITAG } }
    val tagShot = tagOpen?.let { t -> findsById[t.item.id].orEmpty().flatMap { it.photos }.firstOrNull { it.role == PhotoKind.EKITAG && !it.missing }?.contentUri }
    var lineGuess by remember(tagShot) { mutableStateOf<String?>(null) }
    var lineReading by remember(tagShot) { mutableStateOf(tagShot != null) }
    LaunchedEffect(tagShot) {
        if (tagShot != null && hereLines.isNotEmpty()) lineGuess = vm.readTagLine(context, Uri.parse(tagShot), hereLines)?.let(::lineLabel)
        lineReading = false
    }
    editTag?.let { tid ->
        val subs by vm.subTypes.collectAsStateWithLifecycle()
        WhichTagSheet(
            stationName = place.anchor.item.displayName(ja), lines = hereLines.map(::lineLabel), guessed = io.github.thisisartman.collectibles.data.EkitagScreen.ownLine(tagOpen?.item?.lineName) ?: lineGuess, reading = lineReading,
            designs = io.github.thisisartman.collectibles.data.CollectibleGroups.subsOf(ItemType.EKITAG.name, subs), ja = ja,
            onNewDesign = { name -> vm.addSubType(name, ItemType.EKITAG.name, "ekitag") },
            onSave = { line, sub, note -> confirm(); vm.changeTag(tid, line, sub, note); editTag = null },
            onDismiss = { editTag = null },
        )
    }

    // Labels typed on photos anywhere, offered again at the same kind of place (Task 5.7)
    val customTypes = LocalCustomTypes.current
    val labelRows by vm.photoLabels.collectAsStateWithLifecycle()
    val usedLabels = remember(labelRows, customTypes) {
        labelRows.map { r ->
            UsedLabel(r.label, r.type, io.github.thisisartman.collectibles.data.isCardKind(r.type, io.github.thisisartman.collectibles.data.CollectibleGroups.ofItem(r.type, r.customTypeId?.let { customTypes[it] })))
        }
    }

    val scroll = rememberScrollState()
    var tabsAt by remember { mutableIntStateOf(0) }
    val collected = pageCollected(page)
    // A custom spot's merge: asked on the page, and after Skip still in the ⋮ menu (owner, 2027-01-02)
    val pageMerge = rememberPageMerge(vm, place?.things.orEmpty().map { it.item })
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = if (inSheet) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
            actions = {
                // Shows the thing on the map (owner, round 3 part 2)
                if (onShowOnMap != null && main.item.lat != null && main.item.lng != null) IconButton(onClick = { onShowOnMap(main) }) {
                    Icon(Icons.Outlined.Map, contentDescription = stringResource(R.string.page_show_on_map))
                }
                PageMenu(
                    extra = { close ->
                        PageMergeMenuItem(pageMerge, ja, close)
                        // Lines with nothing to collect here (owner, 2027-01-02); none hidden, no item
                        if (hiddenLines.isNotEmpty()) DropdownMenuItem(
                            text = { Text(stringResource(R.string.lines_hidden_menu, hiddenLines.size)) },
                            onClick = { close(); showHidden = true },
                        )
                    },
                    onEdit = { suggest = null; editing = true },
                    onReport = { kind -> reporting = main.item to kind },
                    removeLabel = if (canRemove) (if (own) R.string.item_remove else R.string.item_remove_collection) else null,
                    onRemove = { confirmRemove = true },
                )
            },
        )
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val width = maxWidth
                TopPicture(
                    pictureUri, width, hero?.first, page,
                    onEdit = { p -> tidyEdit = p to EditStart.NONE },
                    onAdd = { addPhoto(photoTarget(page)) },
                ) { boxModifier ->
                    ItemBox(
                        boxName, boxLines, marks,
                        onName = { tab = Tab.INFO; scope.launch { scroll.animateScrollTo(tabsAt) } },
                        modifier = boxModifier.tipAnchor(TipId.PLACE).tourTarget(TourStep.PLACE),
                    )
                }
            }
            hero?.takeIf { (p, type) -> untidied(type, p) && p.id !in tidy.notNow }?.let { (p, type) ->
                TidyBubble(
                    boost = PhotoBundle.cropsStamp(type, p.role),
                    onCrop = { tidyEdit = p to EditStart.AUTO_CROP },
                    onBoost = { tidyEdit = p to EditStart.BOOST },
                    onNotNow = { tidy.dismiss(p.id) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            // A custom spot whose place a region download or update brought: Merge or Skip (owner, 2027-01-02).
            // Merged, the page follows its finds to the catalogue's item
            PageMergeCard(pageMerge, vm, ja, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { target -> known = known + target }
            val pageTabs = tabs(page)
            PrimaryTabRow(
                selectedTabIndex = pageTabs.indexOf(tab).coerceAtLeast(0),
                modifier = Modifier.padding(top = 12.dp).onGloballyPositioned { tabsAt = it.positionInParent().y.toInt() },
                containerColor = Color.Transparent,
            ) {
                pageTabs.forEach { t ->
                    TabItem(
                        selected = t == tab, onClick = { tab = t },
                        modifier = if (t == Tab.PHOTOS) Modifier.tourTarget(TourStep.PHOTO) else Modifier,
                        text = {
                            Text(
                                when (t) {
                                    Tab.INFO -> stringResource(R.string.page_tab_info)
                                    Tab.PHOTOS -> stringResource(R.string.item_photos)
                                    Tab.COLLECTIBLES -> stringResource(
                                        when (collectiblesTabName(page as PageOf.APlace)) {
                                            CollectiblesName.STAMPS_AND_EKITAGS -> R.string.page_tab_stamps_ekitags
                                            CollectiblesName.STAMPS -> R.string.nearby_tab_stamps
                                            CollectiblesName.CARDS -> R.string.nearby_tab_cards
                                            CollectiblesName.COLLECTIBLES -> R.string.nearby_view_collectibles
                                        },
                                    )
                                },
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                when (tab) {
                    Tab.INFO -> if (one != null) {
                        OneInfo(
                            one, vm, findsById[one.item.id].orEmpty(),
                            onSuggest = { m -> suggest = m; editing = true },
                            onEdit = { suggest = null; editing = true },
                            lines = (if (one.item.type == ItemType.EKITAG) hereLines.filter { l -> one.item.lineName == l.nameJa || one.item.lineName == l.nameRomaji } else linesById[one.item.id].orEmpty())
                                .map { LineLabel(it, it.colour) },
                            onOpenLine = onOpenLine,
                            lineAsk = if (Places.asksLine(one, hereLines))
                                LineAsk(lineGuess, lineReading, onYes = { l -> confirm(); vm.changeTag(one.item.id, l, one.item.subTypeId, null) }, onChange = { editTag = one.item.id })
                            else null,
                        )
                    } else PlaceInfo(
                        place, page, main, vm, ja,
                        counted = pageThings(page),
                        lines = shownLines.map { LineLabel(it, it.colour) },
                        lineMarks = lineHere.takeIf { stationKey != null },
                        onMarkLine = if (stationKey != null) { l: Line -> markLine = l.id } else null,
                        meters = here.fix?.let { Places.nearestM(place, it.lat, it.lng) },
                        finds = findsById[main.item.id].orEmpty(),
                        onOpenLine = onOpenLine,
                        onEdit = { suggest = null; editing = true },
                    )
                    Tab.COLLECTIBLES -> {
                        var picked by rememberSaveable(place.id) { mutableStateOf<String?>(null) }
                        val stationPhotoLabel = stringResource(R.string.tile_station_photo)
                        val tileNames = shown.associate { it.item.id to kindName(it.item) }
                        fun photosOf(t: ItemRow) = findsById[t.item.id].orEmpty().flatMap { it.photos }.filter { !it.missing }
                        val photoLabels = shown.flatMap { t -> photosOf(t).map { p -> p.id to stringResource(kindLabel(t.item.type, p.role)) } }.toMap()
                        val askLine = hereLines.isNotEmpty()
                        // Everything to collect here, one square each (a station's as its count has them), filtered by kind
                        val grid = remember(shown, atStation) { if (atStation) Places.stationThings(shown) else shown }
                        val filters = remember(page) { gridFilters(page) }
                        val tiles = remember(grid, picked, shown, findsById, ja, tileNames, photoLabels, askLine, hereLines, stations) {
                            val stamps = shown.filter { it.item.type == ItemType.EKI_STAMP }
                            stationSquares(
                                filtered(grid, picked), shown, ::photosOf,
                                name = { t -> tileNames.getValue(t.item.id) },
                                // A stamp says its lines where the station has a stamp for each operator
                                detail = { t ->
                                    if (t.item.type == ItemType.EKITAG) tagLine(io.github.thisisartman.collectibles.data.EkitagScreen.ownLine(t.item.lineName))
                                    else linesById[t.item.id].orEmpty().map(::lineLabel).takeIf { stamps.size > 1 && it.isNotEmpty() }?.joinToString(if (ja) "・" else ", ")
                                },
                                photoLabel = { ph -> photoLabels[ph.id] },
                                needsLine = { t -> askLine && Places.asksLine(t, hereLines) },
                                boosted = { t, ph -> io.github.thisisartman.collectibles.photo.BoostMark.on(t.item.type, ph) },
                                stationPhotoLabel = stationPhotoLabel,
                            ).copy(photos = emptyList())
                        }
                        val anyTag = atStation && grid.any { it.item.type == ItemType.EKITAG && it.collected }
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            if (filters.isNotEmpty()) FilterRow(filters, grid, picked) { picked = it }
                            StationTiles(
                                tiles,
                                modifier = Modifier.padding(top = 8.dp),
                                onOpen = { t -> open(t.row) },
                                onTake = { t -> actionsFor(PhotoSection(t.row, null)).takePhoto(defaultKind(t.row.item.type)) },
                                onChoose = { t -> choose(t.row, defaultKind(t.row.item.type)) },
                                morePlace = null,
                                onCollect = { t -> collect(t.row, openIt = true) },
                                // Collected on a past day: the same path as the calendar beside Collect
                                onCollectOn = { t, day -> collectOn(t.row, day, openIt = true) },
                                onNoneHere = { t -> vm.setNoneHere(t.row.item.id, true) },
                                // Tell the catalogue: the availability form, ending in a ready email (0.8.5; was a GitHub form)
                                onTellCatalogue = { t -> reporting = t.row.item to ReportKind.AVAILABILITY },
                                // + Ekitag: another tag here, through Which tag? (its line and design)
                                onAddTag = if (anyTag && picked == null) ({ choose(shown.first(), PhotoKind.EKITAG) }) else null,
                            )
                        }
                    }
                    Tab.PHOTOS -> if (one != null) {
                        val photos = findsById[one.item.id].orEmpty().flatMap { it.photos }
                        ItemPhotos(
                            one.item.type, photos, thingActions(one), coverId = one.item.coverPhotoId, shownUri = one.photoUri,
                            hasEkitag = one.item.type != ItemType.EKI_STAMP, hasStamp = one.item.type != ItemType.EKITAG,
                            group = groupOf(one.item), usedLabels = usedLabels,
                        )
                    } else {
                        val sections = remember(shown, rows) { photoSections(shown, rows) }
                        val stationLabel = stringResource(R.string.station_title)
                        val labels = sections.map { s -> if (s.ekitag != null) stationLabel else kindName(s.main.item) }
                        // Each thing's photos under its name; a picture stored on two things here shows once, under the first (#296)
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
                                    group = groupOf(s.main.item), usedLabels = usedLabels,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        // The fixed bar (spec, layout 2): before collecting Call, Report and Collect; after, Share, Add photo and Report
        val phone = main.item.placePhone?.takeIf { it.isNotBlank() }
        // The number the hours reader found, as the Open block dials it
        val readPhone = openBlock(main.item)?.phone
        val target = collectTarget(page)
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().then(if (inSheet) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            barActions(page, collected, phone != null).forEach { a ->
                when (a) {
                    BarAction.CALL -> FilledTonalButton(onClick = {
                        // Opens the dialer with the number filled in; no call permission needed
                        val number = readPhone ?: phone.orEmpty().filter { it.isDigit() || it == '+' }
                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) }
                    }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.item_call), maxLines = 1)
                    }
                    BarAction.REPORT -> OutlinedIconButton(onClick = { reporting = main.item to ReportKind.AVAILABILITY }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Flag, contentDescription = stringResource(R.string.page_report))
                    }
                    BarAction.COLLECT -> if (target != null) {
                        var pickDay by remember { mutableStateOf(false) }
                        Spacer(Modifier.weight(1f))
                        CollectButton(
                            onTap = { collect(target, openIt = false) },
                            onHold = { camera(target) },
                            holdLabel = if (target.item.type == ItemType.EKITAG) stringResource(R.string.place_chip_screenshot) else stringResource(R.string.place_chip_camera),
                        )
                        // Collected before today: the calendar beside Collect picks the day (owner, 2026-12-15)
                        FilledTonalIconButton(onClick = { pickDay = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.collected_on))
                        }
                        if (pickDay) DateDialog(null, onClose = { pickDay = false }) { day -> collectOn(target, day, openIt = false) }
                    }
                    BarAction.SHARE -> {
                        val item = main.item
                        val day = boxLines.firstNotNullOfOrNull { it as? BoxLine.Collected }?.day
                        val collectedLine = day?.let { stringResource(R.string.place_collected_on, dateText(it)) }
                        val text = shareText(title, item.code, item.placeName ?: item.municipality, collectedLine)
                        FilledTonalButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                            runCatching { context.startActivity(Intent.createChooser(send, null)) }
                        }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.page_share), maxLines = 1)
                        }
                    }
                    BarAction.ADD_PHOTO -> FilledTonalButton(onClick = { addPhoto(photoTarget(page)) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.place_add_photo), maxLines = 1)
                    }
                }
            }
        }
    }
}

/** The kind a photo taken or chosen from a chip, a square or the bar is kept as: an Ekitag's screenshot, else the thing's first. */
internal fun defaultKind(type: ItemType): String = if (type == ItemType.EKITAG) PhotoKind.EKITAG else photoKinds(type).first()

/** Collect in the bar: a tap collects, dated today; a hold opens the camera. TalkBack offers both. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectButton(onTap: () -> Unit, onHold: () -> Unit, holdLabel: String) {
    val c = MaterialTheme.colorScheme
    val label = stringResource(R.string.got_it)
    Surface(
        shape = CircleShape, color = c.primary, contentColor = c.onPrimary,
        modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape)
            .combinedClickable(onClickLabel = label, onLongClickLabel = holdLabel, role = Role.Button, onClick = onTap, onLongClick = onHold),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_collect), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** The top bar's ⋮: Edit, the three catalogue reports, and Remove where the page allows it. */
@Composable
private fun PageMenu(extra: @Composable (close: () -> Unit) -> Unit = {}, onEdit: () -> Unit, onReport: (ReportKind) -> Unit, removeLabel: Int?, onRemove: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options)) }
        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
            // Edit its name, place or position (owner, 2026-11-08)
            DropdownMenuItem(text = { Text(stringResource(R.string.edit_title)) }, onClick = { more = false; onEdit() })
            // Catalogue reports: a short form in Meguri that ends in a ready email (0.8.5; were GitHub forms, 0.6 #1)
            listOf(
                ReportKind.AVAILABILITY to R.string.report_availability,
                ReportKind.CORRECTION to R.string.report_correction,
                ReportKind.ADD to R.string.report_add,
            ).forEach { (kind, label) -> DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { more = false; onReport(kind) }) }
            // Remove (owner, 2026-11-09): a thing you added goes entirely; a catalogue thing leaves your collection
            removeLabel?.let { l -> DropdownMenuItem(text = { Text(stringResource(l)) }, onClick = { more = false; onRemove() }) }
            extra { more = false }
        }
    }
}

/**
 * The top: the picture beside the box (SIDE), across the top with the box under it (WIDE), or an empty slot with
 * "Add a photo" (EMPTY). The expand button, or a tap, opens it full size, with Edit for your own photo.
 */
@Composable
private fun TopPicture(
    uri: String?, width: Dp, ownPhoto: Photo?, page: PageOf, onEdit: (Photo) -> Unit, onAdd: () -> Unit,
    box: @Composable (Modifier) -> Unit,
) {
    val (bmp, done) = if (uri != null) rememberPicture(uri, 1200) else (null to true)
    val layout = when {
        uri == null || (done && bmp == null) -> TopLayout.EMPTY
        bmp == null -> TopLayout.SIDE
        else -> topLayout(bmp.width, bmp.height, screenDp = width.value.toInt())
    }
    var big by remember { mutableStateOf(false) }
    if (big && uri != null) FullscreenPhoto(
        uri, onClose = { big = false }, onEdit = ownPhoto?.let { p -> { big = false; onEdit(p) } },
        boosted = ownPhoto?.let { p ->
            val type = (page as? PageOf.One)?.row?.item?.type ?: ItemType.EKI_STAMP
            io.github.thisisartman.collectibles.photo.BoostMark.on(type, p)
        } == true,
    )
    val openLabel = stringResource(R.string.item_picture_open)
    val side = (width - 12.dp) / 2
    @Composable
    fun Picture(modifier: Modifier) {
        Box(modifier.clip(RoundedCornerShape(16.dp)).tapShape(RoundedCornerShape(16.dp), onClickLabel = openLabel) { big = true }, contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            else CircularProgressIndicator()
            IconButton(
                onClick = { big = true },
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.45f), contentColor = Color.White),
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
            ) { Icon(Icons.Outlined.OpenInFull, contentDescription = openLabel, modifier = Modifier.size(18.dp)) }
        }
    }
    when (layout) {
        TopLayout.WIDE -> Column(Modifier.fillMaxWidth()) {
            val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 2f
            Picture(Modifier.fillMaxWidth().aspectRatio(ratio))
            Spacer(Modifier.height(12.dp))
            box(Modifier.fillMaxWidth())
        }
        TopLayout.SIDE -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            // Drawn at its own shape, no wider than half the page and no taller than the box would need
            val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 1f
            val h = minOf(side / ratio, TOP_BOX_DP.dp * 1.4f)
            Box(Modifier.width(side), contentAlignment = Alignment.TopCenter) {
                Picture(Modifier.width(minOf(side, h * ratio)).height(h))
            }
            Spacer(Modifier.width(12.dp))
            box(Modifier.weight(1f))
        }
        TopLayout.EMPTY -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            val addLabel = stringResource(R.string.place_add_photo)
            Surface(
                Modifier.width(side).aspectRatio(1f).clip(RoundedCornerShape(16.dp)).tapShape(RoundedCornerShape(16.dp), onClickLabel = addLabel, onClick = onAdd),
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(addLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            box(Modifier.weight(1f))
        }
    }
}

/** The box: the name with an arrow that opens Info, the fact lines, and the type marks with their counts (owner, round 3). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemBox(name: String, lines: List<BoxLine>, marks: List<TypeMark>, onName: () -> Unit, modifier: Modifier) {
    val ja = isJapanese()
    val c = MaterialTheme.colorScheme
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = c.surfaceContainer) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            val openInfo = stringResource(R.string.page_open_info)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).tapShape(RoundedCornerShape(8.dp), onClickLabel = openInfo, onClick = onName),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.onSurfaceVariant)
            }
            Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                lines.forEach { l ->
                    when (l) {
                        is BoxLine.Collected -> BoxRow(Icons.Outlined.CheckCircle, dateText(l.day), c.primary)
                        is BoxLine.Tag -> {
                            val moreText = stringResource(R.string.lines_more, l.more)
                            val (names, count) = l.parts { moreText }
                            BoxRow(if (l.icon == TagIcon.LINE) Icons.AutoMirrored.Outlined.Label else Icons.Outlined.Info, names)
                            count?.let { BoxMore(it) }
                        }
                        is BoxLine.Location -> BoxRow(
                            Icons.Outlined.LocationOn,
                            if (ja) listOfNotNull(l.prefecture, l.city).joinToString("") else l.prefecture?.let { prefectureName(it, false) }.orEmpty(),
                        )
                        is BoxLine.Price -> BoxRow(Icons.Outlined.Info, stringResource(R.string.page_price, "%,d".format(l.yen)))
                        is BoxLine.Series -> Row(verticalAlignment = Alignment.CenterVertically) {
                            // The series as a badge on the tag line (owner, 2026-12-30; Round 5 draws 第1弾 there)
                            Surface(shape = RoundedCornerShape(6.dp), color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
                                Text(l.badge, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            l.code?.let { Spacer(Modifier.width(6.dp)); Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
            if (marks.isNotEmpty()) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                marks.forEachIndexed { i, m ->
                    if (i > 0 && marks[i - 1].placeKind) VerticalDivider(Modifier.height(20.dp).padding(horizontal = 2.dp))
                    TypeMarkIcon(m)
                }
            }
        }
    }
}

@Composable
private fun BoxRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    if (text.isBlank()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The lines left out, under the names ("+6 more", ほか6路線): never cut; at a large text size it wraps instead. */
@Composable
private fun BoxMore(text: String) {
    Text(text, Modifier.padding(start = 22.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A type mark: a rounded square for the place's kind, a circle for a kind of collectible, with its counts. */
@Composable
internal fun TypeMarkIcon(m: TypeMark) {
    val c = MaterialTheme.colorScheme
    val sample = m.sample
    val colour = if (sample != null) colorOf(sample.item) else c.tertiary
    val name = when {
        m.place != null -> stringResource(m.place.one())
        sample != null -> kindName(sample.item)
        else -> ""
    }
    val described = if (m.showCounts) stringResource(R.string.page_mark_counts, name, m.collected, m.toCollect) else name
    Box(Modifier.size(32.dp).semantics { contentDescription = described }) {
        Surface(
            Modifier.size(28.dp).align(Alignment.Center),
            shape = if (m.placeKind) RoundedCornerShape(8.dp) else CircleShape, color = colour.copy(alpha = 0.18f),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (m.place != null) Icon(m.place.icon(), contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
                else if (sample != null) Icon(painterResource(iconOf(sample.item)), contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
            }
        }
        if (m.showCounts) {
            // Collected in colour top right, still to collect in grey bottom right (owner, round 3)
            Text(
                m.collected.toString(), Modifier.align(Alignment.TopEnd).background(c.surfaceContainer, CircleShape).padding(horizontal = 2.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = colour, fontWeight = FontWeight.Bold,
            )
            Text(
                m.toCollect.toString(), Modifier.align(Alignment.BottomEnd).background(c.surfaceContainer, CircleShape).padding(horizontal = 2.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = c.onSurfaceVariant,
            )
        }
    }
}

/** The page's Open block now: none for one collected on the phone ([OpenBlock.forPage]); worked out again when the minute changes. */
@Composable
private fun pageOpen(page: PageOf, onPhone: Boolean): OpenBlock? {
    val item = mainRow(page).item
    val now = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Tokyo"))
    return remember(item.hoursText, item.closedDays, item.placePhone, onPhone, now.withSecond(0).withNano(0)) { OpenBlock.forPage(page, now, onPhone) }
}

/**
 * Info on a place page (item pages, Phase 5; Round 5): the lines as labels in their colours (a station), the name in
 * the other language with the kind, distance and how many are collected, the note, then Open, Way there and Ask at for
 * the place's main thing.
 */
@Composable
private fun PlaceInfo(
    place: Place, page: PageOf, main: ItemRow, vm: MainViewModel, ja: Boolean, counted: List<ItemRow>, lines: List<LineLabel>, meters: Double?,
    finds: List<FindWithPhotos>, onOpenLine: ((String) -> Unit)?, onEdit: () -> Unit,
    lineMarks: Map<String, io.github.thisisartman.collectibles.data.LineHere>? = null, onMarkLine: ((Line) -> Unit)? = null,
) {
    val item = main.item
    val group = groupOf(item)
    val onPhone = onPhoneOf(item)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (lines.isNotEmpty()) InfoSection(stringResource(R.string.info_lines), Modifier.padding(bottom = 8.dp)) {
            LineLabelRow(lines, ja, onOpenLine?.let { o -> { l: Line -> o(l.id) } }, marks = lineMarks, onMark = onMarkLine)
        }
        Places.name(place, !ja).takeIf { it != Places.name(place, ja) }?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            listOfNotNull(
                stringResource(place.kind.one()),
                distanceText(meters),
                stringResource(R.string.place_of, counted.count { it.collected }, counted.size),
            ).joinToString(sep()),
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NotesSection(item, main.collected)
        OpenSection(pageOpen(page, onPhone), item.placePhone)
        WayThereSection(
            item, lastConfirmed(main, finds, group, onPhone), card = io.github.thisisartman.collectibles.data.isCardKind(item.type, group),
            meters = meters, coverMeters = vm.distanceToCover(item),
        )
        staffLine(item.type, group, onPhone)?.let { AskAtSection(item, it, onEdit) }
    }
}

/**
 * Info on one collectible's page (item pages, Phase 5; Round 5): its names, its lines as labels (a station stamp, an
 * Ekitag) and design, the line asked for an Ekitag, the missing name to add, the day collected (to change) or None
 * here, a goshuin's price, the note, then Open, Way there (Hand-out place on a card), Ask at, and each time you
 * collected it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OneInfo(
    t: ItemRow, vm: MainViewModel, finds: List<FindWithPhotos>, onSuggest: (MissingName) -> Unit, onEdit: () -> Unit,
    lines: List<LineLabel>, onOpenLine: ((String) -> Unit)?, lineAsk: LineAsk?,
) {
    val ja = isJapanese()
    val tick = rememberTick()
    val item = t.item
    val name = item.displayName(ja)
    val group = groupOf(item)
    val onPhone = onPhoneOf(item)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ThingNameLines(item, ja)
        // Its lines as labels in their colours (Task 5.5); a line not in the station data, and the design, as chips (board 14)
        LineLabelRow(lines, ja, onOpenLine?.let { o -> { l: Line -> o(l.id) } }, Modifier.padding(top = 8.dp))
        val subs by vm.subTypes.collectAsStateWithLifecycle()
        val design = item.subTypeId?.let { sid -> subs.firstOrNull { it.id == sid } }
        val lineChip = io.github.thisisartman.collectibles.data.EkitagScreen.ownLine(item.lineName)?.takeIf { lines.isEmpty() }
        if (lineChip != null || design != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                lineChip?.let { l -> androidx.compose.material3.SuggestionChip(onClick = {}, enabled = false, label = { Text(l) }) }
                design?.let { d -> androidx.compose.material3.SuggestionChip(onClick = {}, enabled = false, label = { Text(if (ja) d.nameJa ?: d.name else d.name) }) }
            }
        }
        lineAsk?.let { a -> LineSuggestion(a) }
        // Only an English or only a Japanese name: offer the other from OpenStreetMap (#297)
        NameGap.missing(item)?.let { m -> MissingNameLine(m) { onSuggest(m) } }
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
            // Found nothing at the place (owner, 2026-11-07): mark it, so it stops being "to collect"
            NoneHereRow(item, t.noneHere, onSet = { tick(); vm.setNoneHere(item.id, it) })
        }
        // A goshuin's listed price, or Unknown with Add price (Task 5.4)
        if (hasPriceRow(item.type)) PriceSection(priceRow(t, finds), onAdd = onEdit)
        NotesSection(item, t.collected)
        val page = PageOf.One(t, null)
        OpenSection(pageOpen(page, onPhone), item.placePhone)
        WayThereSection(
            item, lastConfirmed(t, finds, group, onPhone), card = io.github.thisisartman.collectibles.data.isCardKind(item.type, group),
            meters = vm.distanceTo(t), coverMeters = vm.distanceToCover(item),
        )
        staffLine(item.type, group, onPhone)?.let { AskAtSection(item, it, onEdit) }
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
