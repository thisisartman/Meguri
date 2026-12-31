package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.text.withStyle
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin

/** Nearby, layout B (owner's pick, 2026-11-06): the map fills the screen and a sheet of tiles sits over it. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NearbyScreen(
    vm: MainViewModel, nav: NavHostController, onLog: () -> Unit = {}, focusSearch: Int = 0, nearbyAgain: Int = 0, expandSheet: Int = 0, locationBlocked: Boolean = false, onAllowLocation: () -> Unit,
    /** One-handed mode's island (#306): Search and My location, each tick acting once, as [focusSearch]. */
    openSearch: Int = 0, locate: Int = 0,
) {
    val ja = isJapanese()
    val here by vm.here.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Tablets (#151): null on phones, which keep the bottom sheet. The tablet's sheet stop is saved, so a turn keeps it
    val wide = rememberWideLayout()
    val hand = Handedness.hand(ctx)
    var wideStop by rememberSaveable { mutableStateOf(SheetStop.HALF) }
    // Phones (#287): the bottom sheet pulled down to its handle, so the map has the screen
    var phoneStowed by rememberSaveable { mutableStateOf(false) }
    // Tablets (#151, option A): a place opens in the sheet over the list, which stays as it was underneath (scroll,
    // tabs, search). Its thing and open card are saved, so a turn of the tablet keeps it open; Back returns the sheet
    // to the height it had before
    var placeId by rememberSaveable { mutableStateOf<String?>(null) }
    var placeOpenArg by rememberSaveable { mutableStateOf<String?>(null) }
    var stopBefore by rememberSaveable { mutableStateOf(SheetStop.HALF) }
    fun leavePlace() { placeId = null; placeOpenArg = null; wideStop = stopBefore }
    // Distances follow you while Nearby is on screen, not only on return to the app (finding 41); restarts once
    // location is allowed
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val allowedNow = LocationAccess.has(ctx)
    // The phone's location switch: off and on again while the app is open restarts following, and asks for a fresh
    // position at once (trial 0.8.2, F4.16: distances stayed wrong until a restart)
    var locationOn by remember { mutableStateOf(locationSwitchOn(ctx)) }
    androidx.compose.runtime.DisposableEffect(ctx) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) { locationOn = locationSwitchOn(c) }
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, receiver,
            android.content.IntentFilter(android.location.LocationManager.PROVIDERS_CHANGED_ACTION),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(lifecycle, allowedNow, locationOn) {
        if (allowedNow && locationOn) {
            vm.refreshPosition()
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { vm.followPosition() }
        } else if (!locationOn) vm.locationSwitchedOff()
    }
    // Read from the collected position, so a tile's distance redraws when it moves
    fun distTo(r: ItemRow): Double? {
        val f = here.fix ?: return null
        val lat = r.item.lat ?: return null
        val lng = r.item.lng ?: return null
        return io.github.thisisartman.collectibles.location.distanceM(f.lat, f.lng, lat, lng)
    }
    var tab by rememberSaveable { mutableStateOf(MapSection.STAMPS) }
    var kind by rememberSaveable { mutableStateOf<ItemType?>(null) }
    var byName by rememberSaveable { mutableStateOf(false) }
    // Tiles per row, 3 to 6, from − and + in the sort menu; kept between opens (#225)
    val columns = NearbyPrefs.columns(ctx)
    var sortOpen by remember { mutableStateOf(false) }
    val sizeLabel = stringResource(R.string.nearby_tile_size)
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val searching = query.isNotBlank()
    // One-handed upright (#306): the sheet's search bar shows once the island's Search opens it, until closed
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    // + → Search (owner, 2026-11-09): focus the bar so the keyboard comes up; the wait lets the sheet close first
    // Each tick acts once: coming back to Nearby later must not bring the keyboard up again
    var searchDone by rememberSaveable { mutableIntStateOf(focusSearch) }
    androidx.compose.runtime.LaunchedEffect(focusSearch) {
        if (focusSearch > searchDone) {
            searchDone = focusSearch
            // Tablets: Nearby brings a sheet pulled down to its handle back up first (owner, 2026-11-30), and leaves a
            // place open in the sheet for the list, whose search bar it was covering
            if (wide != null && wideStop == SheetStop.STOWED) { wideStop = SheetStop.HALF; return@LaunchedEffect }
            // Phones the same (#287): a tap on Nearby brings the stowed sheet back; the next one opens search
            if (wide == null && phoneStowed) { phoneStowed = false; return@LaunchedEffect }
            if (wide != null && placeId != null) { leavePlace(); return@LaunchedEffect }
            // One-handed upright (#306) the bar shows only once opened
            if (wide != null && wide.oneHanded && wide.portrait) searchOpen = true
            kotlinx.coroutines.delay(250); runCatching { focusRequester.requestFocus() }
        }
    }
    // One-handed (#306, option C): Search on the island opens the search bar in the sheet in one tap, leaving a place
    // open in it and raising the sheet to at least half
    var openSearchDone by rememberSaveable { mutableIntStateOf(openSearch) }
    androidx.compose.runtime.LaunchedEffect(openSearch) {
        if (openSearch > openSearchDone) {
            openSearchDone = openSearch
            if (placeId != null) leavePlace()
            wideStop = OneHanded.raiseForSearch(wideStop)
            // Sideways the bar is always at the top of the sheet, so there is nothing to open
            if (wide?.portrait == true) searchOpen = true
            kotlinx.coroutines.delay(250); runCatching { focusRequester.requestFocus() }
        }
    }

    val custom = LocalCustomTypes.current
    val inTab = remember(rows, tab, custom) { rows.filter { tab.has(it.item, custom) } }
    val kinds = remember(inTab) { inTab.map { it.item.type }.distinct().sortedBy { it.ordinal } }
    // Search results by type (owner, 2026-11-07): All, or one type, as chips under the search bar
    var searchKind by rememberSaveable { mutableStateOf<ItemType?>(null) }
    var searchFocused by remember { mutableStateOf(false) }
    var listOpen by rememberSaveable { mutableStateOf(false) }
    var fitTick by remember { mutableIntStateOf(0) }
    // Places in search (owner, 2026-12-22): prefectures, cities and stations from what is on the phone, offline. One
    // picked moves the map there and the tiles follow it, nearest to it first, until it is cleared. Worked out off the
    // main thread, and only while a search or a picked place needs it
    var lookKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Made at start in the background, so the first search has its Places too (round 6 on the phone); a search shown
    // before it arrives is worked out again when it does
    LaunchedEffect(Unit) { vm.startPlaceIndex(ctx) }
    val placeIndex by vm.placeIndex.collectAsStateWithLifecycle()
    val lookingAt = lookKey?.let { k -> placeIndex.firstOrNull { it.key == k } }
    var goTo by remember { mutableStateOf<MapGoTo?>(null) }
    // Each increase moves the map back to you (My location; leaving a picked place)
    var recenter by remember { mutableIntStateOf(0) }
    // Nearest to the picked place while there is one, else to you
    fun sortDist(r: ItemRow): Double? {
        val p = lookingAt ?: return vm.distanceTo(r)
        val lat = r.item.lat ?: return null
        val lng = r.item.lng ?: return null
        return io.github.thisisartman.collectibles.location.distanceM(p.lat, p.lng, lat, lng)
    }
    // A search looks through everything (both tabs, every type), with the shared search: names, code, town, place.
    // Worked out in the background a moment after the last letter, the list before it staying meanwhile (round 7 on
    // the phone: each letter took 2.4 s on the main thread and one was lost); the names are folded once per rows
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val allLines by vm.lines.collectAsStateWithLifecycle()
    val searchIndex by androidx.compose.runtime.produceState<SearchIndex?>(null, rows) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { SearchIndex.of(rows) }
    }
    val found by androidx.compose.runtime.produceState(NearbyFound.NONE, searchIndex, query, searchKind, here, lineStations, allLines, ja, placeIndex) {
        val q = query.trim()
        if (q.isEmpty()) { value = NearbyFound.NONE; return@produceState }
        val index = searchIndex ?: return@produceState
        kotlinx.coroutines.delay(NEARBY_SEARCH_WAIT_MS)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val f = index.find(q, searchKind) { vm.distanceTo(it) }
            NearbyFound(
                q, f.rows, f.kinds,
                // A station's stamps and Ekitags told apart by their line (owner, 2026-12-22)
                StationLineLabel.labels(f.rows, lineStations, allLines, ja),
                // Places first in the list, a few at most; not while one category is picked, which narrows to collectibles
                if (searchKind != null) emptyList() else PlaceSearch.search(placeIndex, q),
            )
        }
    }
    val matchKinds = found.kinds
    val searchLines = found.lines
    val placeHits = if (query.isBlank()) emptyList() else found.places
    val browsing = remember(inTab, kind, byName, here, ja, lookingAt) {
        val k = inTab.filter { kind == null || it.item.type == kind }
        // Places where you found nothing go last
        if (byName) k.sortedWith(compareBy<ItemRow> { it.noneHere }.thenBy { it.item.displayName(ja).lowercase() })
        else k.sortedWith(compareBy<ItemRow> { it.noneHere }.thenBy { sortDist(it) ?: Double.MAX_VALUE }.thenBy { it.item.displayName(ja) })
    }
    val shown = if (query.isNotBlank()) found.rows else browsing
    // Places or Collectibles (#192, owner approved round 3, 2026-11-26), remembered between opens; a search lists
    // things, as before, whichever view is on
    var view by rememberSaveable { mutableStateOf(NearbyPrefs.view(ctx)) }
    val pickView = { v: NearbyView -> view = v; NearbyPrefs.setView(ctx, v) }
    // The tour's Nearby and hold steps talk about Places and a place's tile (#236)
    LaunchedEffect(Tour.step) { if ((Tour.step == TourStep.NEARBY || Tour.step == TourStep.HOLD) && view != NearbyView.PLACES) pickView(NearbyView.PLACES) }
    val grouped = NearbyPrefs.groupByKind(ctx)
    val names = NearbyPrefs.namesOnSwitch(ctx)
    val placesShown = view == NearbyView.PLACES && !searching
    // Worked out on the phone from what is there; sorted again as you move
    val places = remember(rows) { Places.group(rows) }
    fun placeDist(p: Place): Double? = here.fix?.let { Places.nearestM(p, it.lat, it.lng) }
    val placeList = remember(places, here, byName, ja, lookingAt) {
        Places.sorted(places, byName, ja) { p -> lookingAt?.let { Places.nearestM(p, it.lat, it.lng) } ?: placeDist(p) }
    }
    val pinsNearby = remember(shown, placesShown, rows) {
        (if (placesShown) rows else shown).filter { !it.noneHere }.mapNotNull { it.toPin() }
    }

    val pickedRow = rows.firstOrNull { it.item.id == picked }

    // Read from the one query that also carries the rows: a separate "loaded" flag could arrive first, while the rows
    // were still the empty start value, and flashed the welcome card on every cold start (seen on the emulator, 2026-11-08)
    val loadedRows by vm.rowsOrNull.collectAsStateWithLifecycle()
    val tick = rememberTick()
    val noCatalogue = loadedRows?.none { it.item.origin != Origin.USER } ?: false
    // The resting sheet shows the header and one whole row of tiles (name lines and distance too),
    // measured, so it fits at any text size and tile size. 300 dp until the first measure.
    val density = LocalDensity.current
    var handlePx by remember { mutableIntStateOf(0) }
    var gridTopPx by remember { mutableIntStateOf(0) }
    var rowPx by remember { mutableIntStateOf(0) }
    // Group by kind puts a heading above the first row of places: it counts too (#192)
    var headPx by remember { mutableIntStateOf(0) }
    val headAbove = if (placesShown && grouped) headPx else 0
    val restingPeek = if (handlePx > 0 && gridTopPx > 0 && rowPx > 0) {
        with(density) { (handlePx + gridTopPx + headAbove + rowPx).toDp() } + 12.dp
    } else 300.dp
    // Taller while the welcome shows, so both of its buttons are in view without dragging
    // Search owns the screen (owner, 2026-11-07): the sheet tucks away as soon as search is tapped, and while its
    // results show in the dropdown
    val dropdownShown = searchFocused || (searching && listOpen)
    // The onboarding (#81) runs in this sheet while there is no catalogue; it sizes the sheet step by step
    val onboarding = rememberOnboardingState()
    val ctxOnb = androidx.compose.ui.platform.LocalContext.current
    // Read off the main thread (#269 P3: the 87 KB file was parsed on the first open); only the setup steps use it
    val prefectures by androidx.compose.runtime.produceState(emptyList<io.github.thisisartman.collectibles.data.Prefecture>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PrefectureAsset.all(ctxOnb) }
    }
    // "I have a catalogue file" opens the file picker straight away, the same CSV load as in Settings (finding 36).
    // Registered here, not in the onboarding branch, which leaves the screen once the catalogue has loaded
    val more: MoreViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    // The onboarding's "I have a Meguri backup" (owner, 2026-12-02), and how far a restore is while it runs
    val restoreBackup = rememberOnboardingRestore(more)
    val dataRun by more.jobs.running.collectAsStateWithLifecycle()
    val restoringText = dataRun?.takeIf { it.job == io.github.thisisartman.collectibles.data.DataJob.RESTORE }
        ?.let { DataJobText.progressText(ctxOnb.resources, it) }
    // The picker and closing sheet carry on after the catalogue has loaded (#81 O3). The loading step stays too: the
    // first pack fills the catalogue long before the last one is in (#134)
    val loadingRegions = onboarding.step == OnboardingStep.LOADING
    val inOnboarding = noCatalogue || onboarding.afterLoad || loadingRegions
    // Onboarding: the sheet sits at its content's height (measured), up to the step's cap, and snaps there
    val onbMax = onboardingPeek(onboarding)
    var onbContentPx by remember(onboarding.step) { mutableIntStateOf(0) }
    val onbPeek = if (onbContentPx > 0 && onboarding.step != OnboardingStep.HAVE) with(density) { (handlePx + onbContentPx).toDp() } + 16.dp else onbMax
    // The resting height eases to its new size, so the sheet no longer jumps when the Stamps / Cards tabs come and
    // go with Places and Collectibles (#225)
    // Phones (#287): pulled below its resting height the sheet stows to its handle, a little over the handle's height.
    // Never during the onboarding, nor while search's results own the screen
    val stowedPeek = if (handlePx > 0) with(density) { handlePx.toDp() } + PhoneSheet.STOWED_EXTRA_DP.dp else PhoneSheet.STOWED_FALLBACK_DP.dp
    val canStowNow = wide == null && PhoneSheet.canStow(inOnboarding, dropdownShown)
    val stowedNow = wide == null && phoneStowed && !inOnboarding
    // Stowing jumps the sheet's resting place, so Material's own settle carries a let-go sheet straight down to it;
    // coming back eases up as the resting height always has (#225)
    val restingEased by androidx.compose.animation.core.animateDpAsState(
        if (stowedNow) stowedPeek else restingPeek.coerceIn(220.dp, 480.dp),
        if (stowedNow) androidx.compose.animation.core.snap() else Motion.sheetSpec, label = "peek",
    )
    val peek = if (dropdownShown && !inOnboarding) 0.dp else if (inOnboarding) onbPeek.coerceAtMost(onbMax) else restingEased
    // The sheet can be pulled below its resting height (Material's hidden stop), but never hides: a let-go there, or
    // TalkBack's dismiss, stows it to its handle instead. Read through state, so the one remembered check stays current
    val canStowState = androidx.compose.runtime.rememberUpdatedState(canStowNow)
    val stowedState = androidx.compose.runtime.rememberUpdatedState(phoneStowed)
    val confirmSheet = remember {
        { v: androidx.compose.material3.SheetValue ->
            if (v != androidx.compose.material3.SheetValue.Hidden) true
            else {
                if (PhoneSheet.stowsOnHide(stowedState.value, canStowState.value)) phoneStowed = true
                false
            }
        }
    }
    val sheet = rememberBottomSheetScaffoldState(
        bottomSheetState = androidx.compose.material3.rememberStandardBottomSheetState(skipHiddenState = false, confirmValueChange = confirmSheet),
    )
    // The picker (#81 O3) opens expanded; pulled down, the map shows what it lists and frames it (idle while covered)
    val picking = onboarding.step == OnboardingStep.HAVE
    val sheetScope = androidx.compose.runtime.rememberCoroutineScope()
    // Stowed from full height, the sheet would settle back to full: lower it to its new resting place, the handle
    LaunchedEffect(phoneStowed) { if (phoneStowed && wide == null) runCatching { sheet.bottomSheetState.partialExpand() } }
    // Opened to full in any way (a hold on Nearby, dragged up), the sheet is no longer stowed: lowering it comes back to
    // the resting height. Hidden should never be reached; if it is, it becomes the handle
    LaunchedEffect(sheet.bottomSheetState.currentValue) {
        when (sheet.bottomSheetState.currentValue) {
            androidx.compose.material3.SheetValue.Expanded -> phoneStowed = false
            androidx.compose.material3.SheetValue.Hidden -> {
                if (canStowState.value) phoneStowed = true
                runCatching { sheet.bottomSheetState.partialExpand() }
            }
            else -> {}
        }
    }
    // Never stowed during the onboarding, which runs in this sheet
    LaunchedEffect(inOnboarding) { if (inOnboarding) phoneStowed = false }
    // The tour's Nearby and hold steps point into the list, so it comes back up for them
    LaunchedEffect(Tour.step) { if (Tour.step == TourStep.NEARBY || Tour.step == TourStep.HOLD) phoneStowed = false }
    // Back, one step at a time (PhoneSheet.backStep): a tapped pin's card (seen on the Poco, 2026-11-09: Back left the
    // app with the card open); the search, empty or not (S23 run, 2026-11-09; owner, 2026-11-29: tapping Nearby again
    // focuses an empty search, which hides the sheet, and Back only closed the keyboard); a full-screen sheet down to
    // its resting height (review B1, 2026-11-29: the #248 pattern); a stowed sheet back up (#287). Then it leaves
    // A picked place (2026-12-22) ends with the search: the tiles go back to you, and so does the map when it knows where
    val clearSearch = {
        if (lookKey != null && here.fix != null) recenter++
        query = ""; listOpen = false; focus.clearFocus(); searchOpen = false; lookKey = null
    }
    val phoneBack = if (wide != null) null else PhoneSheet.backStep(
        pinOpen = picked != null, searching = searching || searchFocused || lookKey != null,
        full = sheet.bottomSheetState.currentValue == androidx.compose.material3.SheetValue.Expanded,
        stowed = stowedNow, inOnboarding = inOnboarding,
    )
    androidx.activity.compose.BackHandler(enabled = phoneBack != null) {
        when (phoneBack) {
            PhoneBack.PIN -> picked = null
            PhoneBack.SEARCH -> clearSearch()
            PhoneBack.LOWER -> sheetScope.launch { runCatching { sheet.bottomSheetState.partialExpand() } }
            PhoneBack.SHOW -> phoneStowed = false
            null -> {}
        }
    }
    // Tablets (#151, #288): one step at a time, in WideLayout.backStep's order: the pin's card, the place in the
    // sheet, the search, then a full sheet down to half
    val wideBack = if (wide == null) null else WideLayout.backStep(
        pinOpen = picked != null, placeOpen = placeId != null, searching = searching || searchFocused || searchOpen || lookKey != null,
        // One-handed sideways (#306) the sheet is always full height, so there is nothing to lower
        full = wideStop == SheetStop.FULL && !(wide.oneHanded && !wide.portrait), inOnboarding = inOnboarding,
    )
    androidx.activity.compose.BackHandler(enabled = wideBack != null) {
        when (wideBack) {
            WideBack.PIN -> picked = null
            WideBack.PLACE -> leavePlace()
            WideBack.SEARCH -> clearSearch()
            WideBack.LOWER -> wideStop = SheetStop.HALF
            null -> {}
        }
    }
    // Tablets (#151, option A): a place opens in the sheet, replacing the list, and the map moves to it; at least
    // half height (a full sheet stays full). Phones open the place page, as before
    fun openHere(id: String, open: String?) {
        if (placeId == null) stopBefore = wideStop
        picked = null; focus.clearFocus(); listOpen = false
        placeId = id; placeOpenArg = open
        wideStop = WideLayout.placeStop(wideStop, wide?.portrait == true)
    }
    // Back steps through the onboarding (seen on the emulator: it left the app mid-picker and the picks were lost)
    androidx.activity.compose.BackHandler(enabled = inOnboarding && onboarding.step != OnboardingStep.START) {
        when (onboarding.step) {
            OnboardingStep.ALREADY -> onboarding.step = OnboardingStep.START
            // After "Add manually", Back returns to "How do you want to bring it in?"
            OnboardingStep.PERMISSIONS, OnboardingStep.REGIONS ->
                onboarding.step = if (onboarding.already) OnboardingStep.ALREADY else OnboardingStep.START
            // "N added to My book": Back does what its Done does (review B3, 2026-11-29)
            OnboardingStep.FINISHED -> { onboarding.step = OnboardingStep.START; onboarding.already = false }
            else -> {} // picker, loading, finish: stay
        }
    }
    LaunchedEffect(picking) { if (picking) { if (wide != null) wideStop = SheetStop.FULL else runCatching { sheet.bottomSheetState.expand() } } }
    // Upright on a tablet, searching raises the sheet to full height (above the keyboard), and leaving an empty search
    // puts it back where it was (owner, 2026-12-01: the search field was hidden behind the keyboard)
    var raisedFrom by remember { mutableStateOf<SheetStop?>(null) }
    LaunchedEffect(searchFocused, wide?.portrait) {
        if (wide?.portrait != true) return@LaunchedEffect
        if (searchFocused && wideStop != SheetStop.FULL && placeId == null) { raisedFrom = wideStop; wideStop = SheetStop.FULL }
        else if (!searchFocused && query.isEmpty()) { raisedFrom?.let { wideStop = it }; raisedFrom = null }
    }
    // Nearby tapped again on Nearby (owner, 2026-12-02): stowed comes back, a place goes back to the list, a search
    // steps aside (as Back does), else search opens (owner, 2026-12-15). Each tick acts once, as focusSearch
    var againDone by rememberSaveable { mutableIntStateOf(nearbyAgain) }
    LaunchedEffect(nearbyAgain) {
        if (nearbyAgain > againDone) {
            againDone = nearbyAgain
            val stowed = if (wide != null) wideStop == SheetStop.STOWED else phoneStowed
            val full = if (wide != null) wideStop == SheetStop.FULL else sheet.bottomSheetState.currentValue == androidx.compose.material3.SheetValue.Expanded
            // Any search ends, also its "N found" sheet with the list closed (trial 0.8.2 F5.10, on all three phones: the
            // tap only raised the sheet and the search stayed)
            when (NearbyAgain.step(stowed, wide != null && placeId != null, searchFocused || searching || searchOpen || lookKey != null, full)) {
                NearbyAgain.Step.RAISE -> if (wide != null) wideStop = SheetStop.HALF else phoneStowed = false
                NearbyAgain.Step.LEAVE_PLACE -> leavePlace()
                NearbyAgain.Step.CLOSE_SEARCH -> clearSearch()
                NearbyAgain.Step.SEARCH -> {
                    // The list's search bar, as + → Search (one-handed upright shows the bar first, #306)
                    if (wide != null && wide.oneHanded && wide.portrait) searchOpen = true
                    kotlinx.coroutines.delay(250); runCatching { focusRequester.requestFocus() }
                }
            }
        }
    }
    // Closing the keyboard on an empty search leaves the search (owner, 2026-12-02): the list comes back on the first
    // Back, where before the field kept focus and hid the list until a second Back
    val imeUp = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    LaunchedEffect(imeUp) { if (!imeUp && searchFocused && query.isBlank()) clearSearch() }
    // Tablets: the onboarding runs in the sheet, so it is never pulled down to its handle meanwhile
    LaunchedEffect(inOnboarding, wide != null) { if (inOnboarding && wide != null && wideStop == SheetStop.STOWED) wideStop = SheetStop.HALF }
    // A hold on Nearby in the bottom bar opens the list to full screen (#223), once per hold
    var expandDone by rememberSaveable { mutableIntStateOf(expandSheet) }
    LaunchedEffect(expandSheet) {
        if (expandSheet > expandDone) {
            expandDone = expandSheet; focus.clearFocus()
            if (wide != null) wideStop = SheetStop.FULL else runCatching { sheet.bottomSheetState.expand() }
        }
    }
    // When the onboarding ends the sheet settles to its resting height, so the map shows (owner's S23 run, 2026-11-10:
    // it stayed fully up from the picker)
    var wasOnboarding by remember { mutableStateOf(inOnboarding) }
    LaunchedEffect(inOnboarding) {
        if (wasOnboarding && !inOnboarding) {
            if (wide != null) wideStop = SheetStop.HALF else runCatching { sheet.bottomSheetState.partialExpand() }
            // The setup is done: offer the first-run tour, once (#236)
            Tour.offerAfterSetup(ctx)
        }
        wasOnboarding = inOnboarding
    }
    val sheetDown = sheet.bottomSheetState.currentValue == androidx.compose.material3.SheetValue.PartiallyExpanded
    // While Trip mode runs with a planned route (owner, 2026-12-09): the route, and what is within the trip's radius of
    // where you get on and off; things between stations are left out. "Show everything" in the sheet brings back the rest
    val alertsVm: AlertsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val tripUntil by alertsVm.settings.tripUntil.collectAsStateWithLifecycle()
    val tripPlan by vm.tripPlan.collectAsStateWithLifecycle()
    val onTrip = tripPlan != null && tripUntil > System.currentTimeMillis()
    var tripAll by rememberSaveable { mutableStateOf(false) }
    val tripRoute = remember(tripPlan) { tripPlan?.path.orEmpty() }
    val tripPins = remember(tripPlan, rows) {
        val ids = tripPlan?.atStopIds.orEmpty()
        rows.filter { it.item.id in ids && !it.noneHere }.mapNotNull { it.toPin() }
    }
    val route = if (onTrip && !picking) tripRoute else emptyList()
    // The map frames the trip's stops when the trip view comes up (Poco, 2026-12-09: it stayed where it was)
    LaunchedEffect(onTrip, tripAll, tripPins.size) { if (onTrip && !tripAll && tripPins.isNotEmpty()) fitTick++ }
    val pins = if (picking) remember(onboarding.pickerShown) { onboarding.pickerShown.mapNotNull { it.toPin() } }
        else if (onTrip && !tripAll && !searching) tripPins else pinsNearby
    LaunchedEffect(picking, sheetDown, onboarding.pickerShown) {
        if (picking && sheetDown) fitTick++
    }
    // Phones only: on a tablet the search bar is in the sheet, which stays
    LaunchedEffect(dropdownShown) { if (dropdownShown && wide == null) runCatching { sheet.bottomSheetState.partialExpand() } }
    // The help bubble (#192): once after this update, when the list is there and the onboarding is done; then on ?
    var helpOpen by rememberSaveable { mutableStateOf(false) }
    var switchPx by remember { mutableIntStateOf(0) }
    // Once the switch has stopped moving with the sheet, no other tip or pop-up is up, and the window has its focus
    // (no dialog or menu over it); one at a time with the first-time tips (#315)
    val helpSettled = rememberSettled(TipId.NEARBY_HELP)
    val helpBlocked = TipGate.blocked(TipId.NEARBY_HELP)
    val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val tipShowing = Tips.log(ctx).showing
    LaunchedEffect(inOnboarding, loadedRows != null, helpSettled, helpBlocked, windowFocused, tipShowing, stowedNow) {
        if (!helpOpen && !inOnboarding && !stowedNow && loadedRows != null && !NearbyPrefs.helpSeen(ctx) && helpSettled && !helpBlocked && windowFocused && tipShowing == null) {
            helpOpen = Tips.claim(ctx, TipId.NEARBY_HELP)
        }
    }
    // Not over a sheet stowed to its handle (#287): what it points at is out of sight
    val helpShown = helpOpen && !dropdownShown && !inOnboarding && !helpBlocked && !stowedNow
    val closeHelp = { helpOpen = false; NearbyPrefs.setHelpSeen(ctx); Tips.release(ctx, TipId.NEARBY_HELP) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Tips.release(ctx, TipId.NEARBY_HELP) } }
    // The list, the same in the phone's bottom sheet and in the tablet's sheet beside the islands (#151)
    val sheetBody: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().heightIn(min = if (inOnboarding) 0.dp else 300.dp)) {
            if (onboarding.step == OnboardingStep.HAVE) {
                val ctxPick = androidx.compose.ui.platform.LocalContext.current
                OnboardingPicker(
                    onboarding, rows, { vm.distanceTo(it) },
                    // Where you are, to about 1 km: Nearest sorts again when it moves that far (a first rough fix
                    // sorted Tokamachi first and never updated, owner's S23 run 2026-11-10)
                    origin = here.fix?.let { Math.round(it.lat * 100) to Math.round(it.lng * 100) },
                    onDone = { ids ->
                        if (ids.isEmpty()) { onboarding.step = OnboardingStep.START; onboarding.already = false }
                        // Collected today, the day they were added (#194)
                        else vm.markOn(ids.toSet(), System.currentTimeMillis()) { made ->
                            tick(); toastAdded(ctxPick, made.size)
                            onboarding.step = OnboardingStep.FINISHED
                        }
                    },
                    modifier = Modifier.height(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.9f).padding(horizontal = 16.dp),
                )
                return@Column
            }
            if (onboarding.step == OnboardingStep.FINISHED) {
                val leave = { onboarding.step = OnboardingStep.START; onboarding.already = false }
                Box(Modifier.onSizeChanged { onbContentPx = it.height }) {
                    OnboardingFinished(onboarding.added.size, onProfile = { leave(); nav.openProfile() }, onDone = leave)
                }
                return@Column
            }
            if (noCatalogue || loadingRegions) {
                // #81: the onboarding replaces the welcome card (#58), in this sheet, over the map of Japan
                val partialText = stringResource(R.string.onb_load_partial)
                OnboardingSheet(
                    onboarding, prefectures, here.fix?.let { it.lat to it.lng },
                    // Region packs (0.5), with the catalogue inside the app as the fallback without a connection
                    loadCounts = { more.regionCounts() },
                    onLoad = { regions, withMap -> more.loadRegions(regions, withMap) },
                    mapBytes = { regions -> more.mapBytes(regions) },
                    // Already have some: on to Bulk add, the same screen as + › Add › Bulk add (0.8.5, owner
                    // 2026-12-30; it was the picker of places, #81 O3). A load that did not finish says so and points
                    // to Regions, which shows what is missing (#134)
                    onFinished = { already, loaded ->
                        if (!loaded) more.work.say(partialText)
                        onboarding.step = OnboardingStep.START
                        if (already) { onboarding.already = false; nav.navigate(WideRoutes.BULK_ADD) }
                    },
                    onRestore = restoreBackup,
                    restoring = restoringText,
                    // The onboarding has asked: the app does not ask again as the catalogue loads, nor at later
                    // starts after a no (finding 42)
                    onPermissionsAnswered = {
                        LocationAccess.askedThisRun = true
                        LocationAccess.setDeclined(ctxOnb, !LocationAccess.has(ctxOnb))
                        vm.refreshPosition()
                    },
                    // Measured for the sheet's height; capped, so the region list scrolls and Load stays in view
                    modifier = Modifier.heightIn(max = onbMax - 40.dp).onSizeChanged { onbContentPx = it.height },
                )
                return@Column
            }
            if (onTrip && !searching) Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_route), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                androidx.compose.material3.FilterChip(selected = !tripAll, onClick = { tripAll = false; fitTick++ }, label = { Text(stringResource(R.string.nearby_trip_only)) })
                androidx.compose.material3.FilterChip(selected = tripAll, onClick = { tripAll = true }, label = { Text(stringResource(R.string.nearby_trip_all)) })
            }
            // The switch with names and counts takes the full width above the sort row (Settings › Appearance)
            if (!searching && names) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).onSizeChanged { switchPx = it.height }.tourTarget(TourStep.NEARBY).tipAnchor(TipId.NEARBY_HELP)) {
                    ViewSwitch(
                        view, names = true,
                        places = if (loadedRows == null) null else places.size,
                        collectibles = if (loadedRows == null) null else rows.size,
                        onPick = pickView, modifier = Modifier.fillMaxWidth(),
                    )
                    HelpBubble(helpShown, onDismiss = closeHelp)
                }
            }
            // The category pill on the left, as on Alerts (owner, 2026-11-09: it replaced a scrolling row of chips);
            // sort (with Tile size in its menu) and ? are icons pinned on the right (owner: icons over words). The switch and the view's
            // name sit on the left now (#192), the pill under Stamps / Cards
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).padding(start = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (searching) Text(
                        androidx.compose.ui.res.pluralStringResource(R.plurals.nearby_found, shown.size, shown.size, query.trim()),
                        Modifier.padding(start = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                    ) else if (!names) {
                        Box(Modifier.padding(start = 4.dp).onSizeChanged { switchPx = it.height }.tourTarget(TourStep.NEARBY).tipAnchor(TipId.NEARBY_HELP)) {
                            ViewSwitch(view, names = false, places = null, collectibles = null, onPick = pickView)
                            HelpBubble(helpShown, onDismiss = closeHelp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(if (view == NearbyView.PLACES) R.string.nearby_view_places else R.string.nearby_view_collectibles),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { sortOpen = true }, modifier = Modifier.size(48.dp)) {
                        // The standard Sort icon (#225: the navigation arrow did not say sort); the menu shows the order in use
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.nearby_sort))
                    }
                    DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                        listOf(false to R.string.nearby_sort_near, true to R.string.nearby_sort_az).forEach { (az, label) ->
                            DropdownMenuItem(
                                text = { Text(stringResource(label)) },
                                onClick = { byName = az; sortOpen = false },
                                leadingIcon = { Icon(painterResource(if (az) R.drawable.ic_sort_by_alpha else R.drawable.ic_near_me), contentDescription = null) },
                                trailingIcon = { if (byName == az) Icon(Icons.Filled.Check, contentDescription = null) },
                            )
                        }
                        // Group by kind (#192): on, a heading per kind; off (the default), one grid. Places only
                        if (placesShown) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.nearby_group_type)) },
                                onClick = { NearbyPrefs.setGroupByKind(ctx, !grouped); sortOpen = false },
                                leadingIcon = { Icon(Icons.Outlined.Category, contentDescription = null) },
                                trailingIcon = { androidx.compose.material3.Switch(checked = grouped, onCheckedChange = null) },
                                // Read as a switch, on or off
                                modifier = Modifier.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(grouped); role = androidx.compose.ui.semantics.Role.Switch },
                            )
                        }
                        // Tile size lives in this menu (owner, 2026-11-26: a separate icon on the row confused):
                        // − and + change the tiles per row at once, 3 to 6, and the menu stays open (#225). Both views
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp).heightIn(min = 48.dp)
                                .semantics(mergeDescendants = false) { contentDescription = sizeLabel },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.PhotoSizeSelectLarge, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Text(sizeLabel, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 8.dp))
                            // + makes the tiles bigger (fewer per row), − smaller (more per row), and the number is the size, not
                            // how many per row (owner, 2026-12-01: "if you press plus, it should increase the size of the tiles")
                            IconButton(onClick = { NearbyPrefs.setColumns(ctx, SheetLayout.step(columns, 1)) }, enabled = columns < SheetLayout.MAX_COLUMNS) {
                                Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.nearby_tiles_more))
                            }
                            val level = SheetLayout.sizeLevel(columns)
                            Text(
                                level.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.semantics { contentDescription = ctx.getString(R.string.nearby_tile_level, level, SheetLayout.SIZES) },
                            )
                            IconButton(onClick = { NearbyPrefs.setColumns(ctx, SheetLayout.step(columns, -1)) }, enabled = columns > SheetLayout.MIN_COLUMNS) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.nearby_tiles_fewer))
                            }
                        }
                    }
                }
                // ? shows the help bubble again (#192)
                if (!searching) IconButton(onClick = { Tips.claim(ctx, TipId.NEARBY_HELP, force = true); helpOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = stringResource(R.string.nearby_help))
                }
            }
            val folded = NearbyPrefs.folded(ctx)
            // A section opened with its more tile stays open while Nearby is up
            var openSections by rememberSaveable { mutableStateOf(listOf<String>()) }
            val searchTags = remember(shown, rows) { val m = ekitagByStamp(rows); shown.mapNotNull { m[it.item.id]?.item?.id }.toSet() }
            val searchTiles = remember(shown, searchTags) { shown.filter { it.item.id !in searchTags } }
            // While searching, the tabs give way to the number found, on the row with sort and ? (above).
            // Stamps and Cards are tabs with centred titles over pages you can swipe between (#225); they slide in
            // and out with Collectibles, and the sheet's height eases with them
            // Your own types sit under Stamps or Cards; a third tab, Other, only for types that are neither
            val tabs = remember(rows, custom) { listOfNotNull(MapSection.STAMPS, MapSection.CARDS, MapSection.MINE.takeIf { rows.any { r -> MapSection.MINE.has(r.item, custom) } }) }
            val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = tabs.indexOf(tab).coerceAtLeast(0)) { tabs.size }
            val pagerScope = androidx.compose.runtime.rememberCoroutineScope()
            // A swipe picks the tab; the type filter belongs to the tab it was set on
            LaunchedEffect(pager, tabs) {
                androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { p ->
                    tabs.getOrNull(p)?.let { if (it != tab) { tab = it; kind = null } }
                }
            }
            val collectiblesShown = !searching && view == NearbyView.COLLECTIBLES
            AnimatedVisibility(visible = collectiblesShown, enter = Motion.expandIn, exit = Motion.shrinkOut) {
                androidx.compose.material3.PrimaryTabRow(
                    selectedTabIndex = pager.currentPage.coerceIn(0, tabs.lastIndex),
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    tabs.forEachIndexed { i, t ->
                        val all = remember(rows, t, custom) { rows.filter { t.has(it.item, custom) } }
                        val title = stringResource(when (t) { MapSection.STAMPS -> R.string.nearby_tab_stamps; MapSection.CARDS -> R.string.nearby_tab_cards; else -> R.string.nearby_tab_mine })
                        val got = all.count { it.findCount > 0 }
                        val spoken = if (loadedRows == null) title else stringResource(R.string.nearby_tab_count, title, got, all.size)
                        androidx.compose.material3.Tab(
                            selected = pager.currentPage == i,
                            onClick = { pagerScope.launch { pager.animateScrollToPage(i) } },
                            modifier = Modifier.heightIn(min = 56.dp).semantics(mergeDescendants = true) { contentDescription = spoken },
                        ) {
                            // Name and count on two lines, centred, so neither is cut at large text
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, textAlign = TextAlign.Center)
                                Text(
                                    // Blank until the list has loaded, never a false 0 / 0 (owner, 2026-11-08)
                                    if (loadedRows == null) " " else stringResource(R.string.count, got, all.size),
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
            // The category filter only applies to a tab, not to a search across everything
            AnimatedVisibility(visible = collectiblesShown && kinds.size > 1, enter = Motion.expandIn, exit = Motion.shrinkOut) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryPill(
                        selected = kind, types = kinds,
                        label = { stringResource(it.pluralLabel()) },
                        onSelect = { kind = it },
                    )
                }
            }
            // Tiles per row from − and + (#225): the tile fills its cell, less the gaps and the name's side room
            // On a tablet, the sheet's own width (#151)
            val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val sheetWidth = (wide?.let { if (it.oneHanded) OneHanded.sheetWidthDp(screenW) else WideLayout.sheetWidthDp(screenW, it.portrait) } ?: minOf(screenW, 640)).dp
            val cell = SheetLayout.cellWidth(sheetWidth.value, columns, gap = SHEET_GAP.value, padding = SHEET_SIDE.value * 2).dp
            val tile = (cell - 20.dp).coerceIn(36.dp, 120.dp)
            // Each Group by type section shows the nearest few, about half the screen, so the next title stays in view
            val budgetPx = with(density) { (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.5f).roundToPx() }
            // A station's stamp and its Ekitag are one tile (owner, 2026-11-09); an Ekitag shows on its own
            // only when its station isn't in the list (the Ekitag filter, or no stamp for it)
            val ekitags = remember(rows) { ekitagByStamp(rows) }
            // A quick Collect from a held tile (#227): the usual find and "Collected · Undo"
            val quickCollect = rememberQuickCollect(vm)
            val firstRow = Modifier.onSizeChanged { rowPx = it.height + with(density) { 4.dp.roundToPx() } }
            // Measured against the sheet, not a page, so the resting height counts the tabs above the pages
            Box(Modifier.fillMaxWidth().onGloballyPositioned { gridTopPx = it.positionInParent().y.toInt() }) {
                if (collectiblesShown) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pager, modifier = Modifier.fillMaxWidth().heightIn(max = 2000.dp),
                        verticalAlignment = Alignment.Top, key = { tabs.getOrNull(it)?.name ?: it },
                    ) { page ->
                        val t = tabs.getOrNull(page) ?: return@HorizontalPager
                        val k = if (t == tab) kind else null
                        // The page's own list, nearest first (or A to Z), places where you found nothing last
                        val list = remember(rows, t, k, byName, here, ja, custom, lookingAt) {
                            val l = rows.filter { t.has(it.item, custom) && (k == null || it.item.type == k) }
                            if (byName) l.sortedWith(compareBy<ItemRow> { it.noneHere }.thenBy { it.item.displayName(ja).lowercase() })
                            else l.sortedWith(compareBy<ItemRow> { it.noneHere }.thenBy { sortDist(it) ?: Double.MAX_VALUE }.thenBy { it.item.displayName(ja) })
                        }
                        val pairedTags = remember(list, ekitags) { list.mapNotNull { ekitags[it.item.id]?.item?.id }.toSet() }
                        val tiles = remember(list, pairedTags) { list.filter { it.item.id !in pairedTags } }
                        if (tiles.isEmpty() && loadedRows != null) EmptyNote()
                        // A new search starts at the top, as on Places (trial 0.8.2, S23: "Urawa" opened part-way down,
                        // Urawa Station out of sight, when the list had been scrolled before)
                        else SheetGrid(columns, listOf(byName, k, columns, query), topKey = tiles.firstOrNull()?.item?.id) {
                            itemsIndexed(tiles, key = { _, r -> r.item.id }) { i, r ->
                                // The first row's tallest tile sets the resting height; top padding 4 dp
                                Box(if (i == 0 && page == pager.currentPage) firstRow else Modifier) {
                                    RoundTile(
                                        r, tile, r.item.tileLabel(ja),
                                        if (r.noneHere) stringResource(noneHereLabel(r.item.type)) else if (lookKey != null) null else distanceText(distTo(r)),
                                        onOpen = { tick(); if (wide != null) openHere(r.item.id, r.item.id) else nav.openItem(r.item.id) },
                                        ekitag = if (r.item.type == ItemType.EKI_STAMP) ekitags[r.item.id] else null,
                                        onCollect = quickCollect,
                                    )
                                }
                            }
                        }
                    }
                } else if ((if (placesShown) placeList.isEmpty() else shown.isEmpty()) && loadedRows != null) {
                    EmptyNote()
                } else SheetGrid(columns, listOf(byName, query, view, grouped, columns),
                    topKey = if (placesShown) placeList.firstOrNull()?.id else shown.firstOrNull()?.item?.id) {
                    // Places (#192): one tile per place; Group by type puts them under a heading per type, each
                    // folding on a tap and showing its nearest few, then a more tile (#225)
                    if (placesShown) {
                        val sections = if (grouped) Places.byKind(placeList) else listOf(null to placeList)
                        val firstPlace = sections.firstOrNull { it.first == null || it.first!!.name !in folded }?.second?.firstOrNull()
                        sections.forEachIndexed { si, (k, list) ->
                            val shut = k != null && k.name in folded
                            if (k != null) item(key = "h-" + k.name, span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
                                KindHeading(
                                    k, list.size, folded = shut, onToggle = { NearbyPrefs.toggleFolded(ctx, k.name) },
                                    modifier = if (si == 0) Modifier.onSizeChanged { headPx = it.height } else Modifier,
                                )
                            }
                            if (shut) return@forEachIndexed
                            val cap = if (k == null || k.name in openSections) list.size else SheetLayout.sectionCap(list.size, columns, rowPx, budgetPx)
                            items(list.take(cap), key = { "p-" + it.id }, contentType = { "place" }) { p ->
                                Box(if (p === firstPlace) firstRow else Modifier) {
                                    PlaceTile(
                                        p, tile, Places.name(p, ja),
                                        // Around a place picked in search, no distances from you (mockup 08)
                                        if (p.noneHere) stringResource(noneHereLabel(p.anchor.item.type)) else if (lookKey != null) null else distanceText(placeDist(p)),
                                        // The place's own page, opening on Info (item pages, 0.8.5; was the first thing still to get open)
                                        onOpen = { tick(); if (wide != null) openHere(p.id, null) else nav.openPlace(p.id) },
                                        onCollect = quickCollect,
                                    )
                                }
                            }
                            if (k != null && cap < list.size) item(key = "m-" + k.name, contentType = "more") {
                                MoreTile(tile, list.size - cap) { tick(); openSections = openSections + k.name }
                            }
                        }
                    } else itemsIndexed(searchTiles, key = { _, r -> r.item.id }) { i, r ->
                        // Search results: the first row's tallest tile sets the resting height; top padding 4 dp
                        Box(if (i == 0) firstRow else Modifier) {
                            RoundTile(
                                r, tile, r.item.tileLabel(ja),
                                if (r.noneHere) stringResource(noneHereLabel(r.item.type)) else if (lookKey != null) null else distanceText(distTo(r)),
                                onOpen = {
                                    tick(); Places.FindFocus.ask(r.item.id, anchorToo = true)
                                    if (wide != null) openHere(r.item.id, r.item.id) else nav.openItem(r.item.id)
                                },
                                ekitag = if (r.item.type == ItemType.EKI_STAMP) ekitags[r.item.id] else null,
                                onCollect = quickCollect,
                            )
                        }
                    }
                }
            }
        }
    }
    // My location on the one-handed island (#306): to you, once per tap; with no position yet, the same as the list's
    // "Allow location" or "Try again", so the button never does nothing
    var locateDone by rememberSaveable { mutableIntStateOf(locate) }
    LaunchedEffect(locate) {
        if (locate > locateDone) {
            locateDone = locate
            if (here.fix != null) recenter++ else onAllowLocation()
        }
    }
    // One-handed (#306): what the sheet and the island cover of the map, from the bottom and from the hand's side
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val oneHandCover = wide?.takeIf { it.oneHanded }?.let { OneHanded.mapCoverDp(it.portrait, wideStop, cfg.screenWidthDp, cfg.screenHeightDp) }
    val wideSide = when {
        wide == null -> 0.dp
        oneHandCover != null -> oneHandCover.second.dp
        else -> wideMapSideInset(wide, wideStop)
    }
    var pinAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    // Where the place open in a tablet's sheet is, for the map to move to (null on phones)
    val placeAt = if (wide == null) null else (placeOpenArg ?: placeId)?.let { pid ->
        rows.firstOrNull { it.item.id == pid }?.item?.let { i -> i.lat?.let { lat -> i.lng?.let { lat to it } } }
    }
    // [inset]: how much of the map's lower part the sheet covers, so fits keep pins above it
    val mapView: @Composable (Dp) -> Unit = { inset ->
        MeguriMap(
            pins, here.fix?.let { it.lat to it.lng }, Modifier.fillMaxSize(),
            onPinTap = { tick(); picked = it }, onMapTap = {
                picked = null; focus.clearFocus(); listOpen = false
                // A tap on the map closes "N added to My book" (it stayed up while the owner used the map, 2026-11-10)
                if (onboarding.step == OnboardingStep.FINISHED) { onboarding.step = OnboardingStep.START; onboarding.already = false }
            },
            anchor = pickedRow?.item?.lat?.let { lat -> pickedRow.item.lng?.let { lat to it } }, onAnchorScreen = { pinAt = it },
            recenter = recenter,
            fitTick = fitTick,
            memoryKey = "nearby",
            startOnJapan = true,
            holdOnJapan = noCatalogue,
            highlight = if (noCatalogue) prefectures.filter { it.ja in onboarding.chosen } else emptyList(),
            // The sheet always covers the map's lower part, so every fit keeps pins above it (Poco, 2026-11-08)
            bottomInset = inset,
            // Tablets (#151): beside the sheet in landscape, and on the place open in it
            sideInset = wideSide,
            sideLeft = wide != null && WideLayout.sheetOnLeft(hand),
            focusOn = placeAt,
            goTo = goTo,
            onLog = { vm.log.i("Map", it) },
            padMoves = wide?.oneHanded == true,
            route = route,
        )
    }
    // One-handed upright (#306): the bar only once the island's Search opens it (with a cross that closes it); the
    // line about your position stays whenever it is needed
    val oneHandBar = wide != null && wide.oneHanded && wide.portrait
    val withBar = wide == null || OneHanded.sheetSearchShown(oneHandBar, searchOpen, query)
    val needsLine = (here.fix == null || !here.live) && !noCatalogue
    // [atBottom] (owner, 2026-12-01, tablet upright): the box sits at the bottom of the sheet, in thumb reach, with the
    // results above it, the best match nearest the bar, so the rest of the sheet is free for them
    val searchBox: @Composable (Modifier, Boolean) -> Unit = { m, atBottom ->
        // Search (owner, 2026-11-06: in place of the map button, since dragging the sheet down shows the whole map),
        // and a line about your position only when something needs doing. Not during the onboarding: a tap on it
        // opened the keyboard and the sheet tucked away, hiding the onboarding (emulator, 2026-11-08)
        if (!inOnboarding && (withBar || needsLine)) Surface(
            m,
            shape = RoundedCornerShape(28.dp), shadowElevation = 3.dp,
        ) {
            Column {
                val fieldRow: @Composable ColumnScope.() -> Unit = {
                if (withBar) Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    // A picked place shows in the bar with a pin, until the cross or Back clears it (2026-12-22)
                    val at = lookingAt?.takeIf { query.isEmpty() }
                    if (at != null) Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    else Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.material3.TextField(
                        value = query,
                        onValueChange = { query = it; picked = null; listOpen = it.isNotBlank(); if (it.isNotBlank()) lookKey = null },
                        modifier = Modifier.weight(1f).focusRequester(focusRequester)
                            .onFocusChanged { searchFocused = it.isFocused },
                        placeholder = {
                            if (at != null) Text(placeTitle(at, ja), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            else Text(stringResource(R.string.nearby_search), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        ),
                    )
                    // One-handed upright the cross also closes the bar it opened, typed or not
                    if (query.isNotEmpty() || oneHandBar || at != null) {
                        IconButton(onClick = { clearSearch() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nearby_search_clear))
                        }
                    }
                    // Only search here (owner, 2026-11-08); the menu lives on My book
                }
                }
                // While typing, the keyboard hides the sheet, so results drop down under the search bar,
                // with chips for All and each type found (owner, 2026-11-07)
                // The list stays open after the keyboard closes (#67, B); a tap on the map, a result, the cross or
                // Show on map closes it
                val resultsPart: @Composable ColumnScope.() -> Unit = {
                if (searching && (searchFocused || listOpen)) {
                    if (!atBottom) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (matchKinds.size > 1) CategoryPill(
                        selected = searchKind, types = matchKinds,
                        label = { stringResource(it.pluralLabel()) },
                        onSelect = { searchKind = it },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    if (shown.isEmpty() && placeHits.isEmpty() && loadedRows != null && found.query == query.trim()) {
                        Text(stringResource(R.string.nearby_empty_kind), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Tapping a place closes the list and moves the map there, opening nothing; the tiles follow it
                    val pickPlace = { p: PlaceHit ->
                        focus.clearFocus(); listOpen = false; picked = null
                        query = ""; lookKey = p.key
                        val ring = if (p.kind == PlaceLevel.PREFECTURE) prefectures.firstOrNull { it.ja == p.nameJa }?.mainRing().orEmpty() else emptyList()
                        goTo = MapGoTo.next(PlaceSearch.target(p, ring))
                        vm.log.i("Search", "Place picked: ${p.kind} ${p.key}, move ${goTo?.tick}")
                    }
                    val sections = placeHits.isNotEmpty()
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (atBottom) 480.dp else 320.dp), reverseLayout = atBottom) {
                        // Places first (owner, 2026-12-22, mockup 08), each with a pin; then the collectibles. With the bar
                        // at the bottom the list runs upwards, so each title comes after its rows to sit above them
                        if (sections && !atBottom) item(key = "h-places") { SearchSectionTitle(stringResource(R.string.search_places)) }
                        items(placeHits, key = { "pl-" + it.key }) { p -> PlaceSearchRow(p, ja, query) { pickPlace(p) } }
                        if (sections && atBottom) item(key = "h-places") { SearchSectionTitle(stringResource(R.string.search_places), divider = shown.isNotEmpty()) }
                        if (sections && shown.isNotEmpty() && !atBottom) item(key = "h-items") { SearchSectionTitle(stringResource(R.string.nearby_view_collectibles), divider = true) }
                        // Each row: type icon, the name with the typed part in bold, the Japanese name and prefecture,
                        // the state; distance with an arrow on the right (map-app study, 2026-11-07)
                        items(shown, key = { "s-" + it.item.id }) { r ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 60.dp)
                                    .tapShape {
                                        focus.clearFocus(); listOpen = false
                                        // The thing tapped opens over its place page, not only the page (round 8 on the phone)
                                        Places.FindFocus.ask(r.item.id, anchorToo = true)
                                        if (wide != null) openHere(r.item.id, r.item.id) else nav.openItem(r.item.id)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ItemTypeIcon(r.item, 20.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(boldMatch(r.item.displayName(ja), query), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    // The card code first and the status pinned at the end, so a long line cuts the
                                    // Japanese name and the prefecture, never these (#146)
                                    // Owner, 2026-12-07 (trial board, option C): the names first, then the kind and
                                    // "Collected" as chips, pinned so a long line cuts the names, never the chips
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            listOfNotNull(
                                                r.item.code?.takeIf { r.item.type == ItemType.MANHOLE_CARD },
                                                // A station's stamps and Ekitags told apart by their line (owner, 2026-12-22)
                                                searchLines[r.item.id],
                                                r.item.nameJa.takeIf { !ja && it != r.item.displayName(ja) },
                                                r.item.prefecture?.let { prefectureName(it, ja) },
                                            ).joinToString(sep()),
                                            Modifier.weight(1f, fill = false),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        RowChip(kindName(r.item), strong = false)
                                        // Only "Collected": not collected is what a search row is unless it says so (#324)
                                        if (r.findCount > 0) {
                                            Spacer(Modifier.width(4.dp))
                                            RowChip(stringResource(R.string.map_collected), strong = true)
                                        }
                                    }
                                }
                                distanceText(distTo(r))?.let { d ->
                                    Spacer(Modifier.width(8.dp))
                                    DistanceArrow(d, here.fix?.let { it.lat to it.lng }, r.item.lat?.let { lat -> r.item.lng?.let { lat to it } }, MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        if (sections && shown.isNotEmpty() && atBottom) item(key = "h-items") { SearchSectionTitle(stringResource(R.string.nearby_view_collectibles)) }
                    }
                    // Show on map: close the list and fit the map to every result (#67, A)
                    if (shown.any { it.item.lat != null }) {
                        TextButton(
                            onClick = { focus.clearFocus(); listOpen = false; fitTick++ },
                            modifier = Modifier.align(Alignment.End).padding(end = 8.dp).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.search_show_on_map))
                        }
                    }
                    if (atBottom) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                }
                val locationPart: @Composable ColumnScope.() -> Unit = {
                val fix = here.fix
                // Not during the onboarding: it asks for location itself, after saying why (#81)
                if ((fix == null || !here.live) && !noCatalogue) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val allowed = LocationAccess.has(ctx)
                        val where = when {
                            fix == null && here.searching -> stringResource(R.string.nearby_finding)
                            fix == null && !allowed -> stringResource(R.string.nearby_location_not_allowed)
                            fix == null && !LocationAccess.systemOn(ctx) -> stringResource(R.string.nearby_location_off)
                            fix == null -> stringResource(R.string.nearby_no_position)
                            else -> stringResource(R.string.nearby_from_fix, formatTime(fix.timeMs))
                        }
                        Text(where, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (fix == null && !here.searching) {
                            val label = when {
                                !LocationAccess.has(ctx) && locationBlocked -> R.string.nearby_allow_in_settings
                                !LocationAccess.has(ctx) -> R.string.nearby_allow_location
                                !LocationAccess.systemOn(ctx) -> R.string.nearby_turn_on_location
                                else -> R.string.nearby_try_again
                            }
                            TextButton(onClick = onAllowLocation, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(label)) }
                        }
                    }
                }
                }
                if (atBottom) { locationPart(); resultsPart(); fieldRow() } else { fieldRow(); resultsPart(); locationPart() }
            }
        }
    }
    val pinCard: @Composable () -> Unit = {
        // A tapped pin: what it is, with Details and Directions (#52)
        // Grows out of the tapped pin and stays on it (#76); below the search bar
        pickedRow?.let { r ->
            if (wide != null) PinPopup(
                r, pinAt, vm, nav, here.fix?.let { it.lat to it.lng }, topLimit = 120.dp, onCollected = { picked = null },
                onOpen = { openHere(r.item.id, r.item.id) },
            ) else PinPopup(r, pinAt, vm, nav, here.fix?.let { it.lat to it.lng }, topLimit = 120.dp, onCollected = { picked = null })
        }
    }
    if (wide == null) BottomSheetScaffold(
        scaffoldState = sheet,
        sheetPeekHeight = peek,
        sheetDragHandle = {
            // Stowed (#287): the handle's whole width brings the sheet back, by a tap or a drag up, and reads "Show
            // list". Its drags are its own meanwhile, so a short one up returns to the resting height, never to full
            val showLabel = stringResource(R.string.wide_sheet_show)
            Box(
                Modifier.fillMaxWidth().onSizeChanged { handlePx = it.height }
                    .then(
                        if (stowedNow) Modifier
                            .pointerInput(Unit) {
                                var up = 0f
                                detectVerticalDragGestures(onDragStart = { up = 0f }) { change, dy ->
                                    change.consume()
                                    up -= dy
                                    if (PhoneSheet.showsOnDrag(up.toDp().value)) phoneStowed = false
                                }
                            }
                            .clickable(onClickLabel = showLabel) { phoneStowed = false }
                            .clearAndSetSemantics { contentDescription = showLabel; onClick(showLabel) { phoneStowed = false; true } }
                        else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) { BottomSheetDefaults.DragHandle() }
        },
        sheetContainerColor = MaterialTheme.colorScheme.surface,
        // Stowed to its handle (#287), the list fades out: the top of its chips peeked out under the handle (phone pass)
        sheetContent = {
            val listAlpha by androidx.compose.animation.core.animateFloatAsState(if (stowedNow) 0f else 1f, label = "stowedList")
            Box(Modifier.graphicsLayer { alpha = listAlpha }) { sheetBody() }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding() - peek.coerceAtMost(inner.calculateBottomPadding()))) {
            mapView(peek)
            // Back to where you are (owner, 2026-11-06), just above the sheet on the right
            if (here.fix != null) {
                androidx.compose.material3.SmallFloatingActionButton(
                    onClick = { recenter++ },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = peek + 12.dp).size(48.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) { Icon(painterResource(R.drawable.ic_my_location), contentDescription = stringResource(R.string.nearby_recenter)) }
            }
            searchBox(Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(), false)
            pinCard()
        }
    } else {
        // Tablets (#151): the map fills the window; the list is a sheet beside the corner islands (landscape, on the
        // hand's side) or between them (upright), with search at its top as in the mockup
        Box(Modifier.fillMaxSize()) {
            // On the app's one map behind every page (#309), so going to My book or Settings and back keeps it as it was;
            // the same view as the phone's map above
            val inset = oneHandCover?.first?.dp ?: wideMapInset(wide, wideStop, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp)
            if (onWideMap()) ShowOnWideMap(
                MapSpec(
                    "nearby", pins, here.fix?.let { it.lat to it.lng },
                    onPinTap = { tick(); picked = it }, onMapTap = {
                        picked = null; focus.clearFocus(); listOpen = false
                        if (onboarding.step == OnboardingStep.FINISHED) { onboarding.step = OnboardingStep.START; onboarding.already = false }
                    },
                    anchor = pickedRow?.item?.lat?.let { lat -> pickedRow.item.lng?.let { lat to it } }, onAnchorScreen = { pinAt = it },
                    recenter = recenter, fitTick = fitTick,
                    startOnJapan = true, holdOnJapan = noCatalogue,
                    highlight = if (noCatalogue) prefectures.filter { it.ja in onboarding.chosen } else emptyList(),
                    bottomInset = inset,
                    sideInset = wideSide, sideLeft = WideLayout.sheetOnLeft(hand),
                    focusOn = placeAt,
                    goTo = goTo,
                    onLog = { vm.log.i("Map", it) },
                    padMoves = wide.oneHanded,
                    route = route,
                ),
            ) else mapView(inset)
            // Not pulled down to its handle while a place shows: that would drop the place's open card
            WideNearbySheet(wide, hand, wideStop, onStop = { wideStop = it }, canStow = !inOnboarding && placeId == null) {
                val shownPlace = placeId
                // The list stays composed under an open place, so Back finds it as it was (scroll, tabs, search);
                // hidden and silent meanwhile. A place fills the sheet, upright too
                Box(if (shownPlace != null) Modifier.fillMaxSize() else Modifier) {
                    Column(if (shownPlace != null) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier) {
                        if (wide.portrait) {
                            // Upright: search at the bottom, in thumb reach (owner, 2026-12-01)
                            // While results show, the sheet is only as tall as they need (at most the 8 the list shows,
                            // and full height): the tiles step aside (owner, 2026-12-01)
                            // and step back in when the search closes, sliding down into the bar and back out (owner, 2026-12-02)
                            AnimatedVisibility(
                                visible = !(searching && (searchFocused || listOpen)), modifier = Modifier.weight(1f, fill = false),
                                enter = androidx.compose.animation.expandVertically(expandFrom = Alignment.Bottom) + androidx.compose.animation.fadeIn(),
                                exit = androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Bottom) + androidx.compose.animation.fadeOut(),
                            ) { sheetBody() }
                            searchBox(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp).fillMaxWidth(), true)
                        } else {
                            searchBox(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).fillMaxWidth(), false)
                            sheetBody()
                        }
                    }
                    // The place page itself, its back arrow and the place's name in place of its top bar; an opaque
                    // surface, so taps never reach the list under it
                    androidx.compose.animation.AnimatedContent(
                        targetState = shownPlace?.let { it to placeOpenArg },
                        transitionSpec = { androidx.compose.animation.fadeIn() togetherWith androidx.compose.animation.fadeOut() },
                        modifier = Modifier.matchParentSize(),
                        label = "place",
                    ) { shown ->
                        if (shown != null) Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                            // A new place starts afresh: its open card and known things belong to the one before
                            androidx.compose.runtime.key(shown) {
                                // A collectible tile or search result opens that collectible's own page; a Places tile the place's
                                ItemPageScreen(
                                    vm, shown.first, itemPage = shown.second != null, openArg = null, onBack = { leavePlace() }, inSheet = true,
                                    // A pin card over the map closes before the tab goes back to Info (WideLayout.backStep)
                                    backToInfo = picked == null,
                                    onOpenItem = { id -> nav.openItem(id) }, onShowOnMap = { r -> nav.showOnMap(r.item.id) }, onOpenLine = { l -> nav.openLine(l) },
                                )
                            }
                        }
                    }
                }
            }
            // One-handed (#306): My location is on the island instead
            if (here.fix != null && !wide.oneHanded) WideLocationButton(wide, hand, onClick = { recenter++ })
            pinCard()
        }
    }
    // First open only: "Meguri" fades into the map of Japan (owner's onboarding spec, #81). A saved flag says at once
    // whether this is a first open, so the splash also covers the moment before the database answers (otherwise the
    // ordinary Nearby showed for a second, empty)
    val onbPrefs = remember { ctxOnb.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE) }
    val firstOpen = remember { !onbPrefs.getBoolean("has_catalogue", false) }
    LaunchedEffect(loadedRows != null, noCatalogue) {
        if (loadedRows != null && !noCatalogue) onbPrefs.edit().putBoolean("has_catalogue", true).apply()
    }
    var splashDone by rememberSaveable { mutableStateOf(false) }
    if (firstOpen && !splashDone) {
        val fade = remember { androidx.compose.animation.core.Animatable(1f) }
        LaunchedEffect(loadedRows != null) {
            if (loadedRows == null) return@LaunchedEffect
            kotlinx.coroutines.delay(400)
            fade.animateTo(0f, androidx.compose.animation.core.tween(900))
            splashDone = true
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Meguri", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                Text("巡り", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The gap between the sheet grid's columns, so two one-line names never read as one. */
private val SHEET_GAP = 10.dp
/** The sheet grid's padding at each side. */
private val SHEET_SIDE = 8.dp

/** The sheet's tile grid, [columns] equal columns per row; a change in [resetKeys] (sort, filter, tile size) starts from the top. */
@Composable
private fun SheetGrid(
    columns: Int, resetKeys: List<Any?>, topKey: Any? = null,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // Whether you have scrolled this list yourself since it was last put back to the top
    var scrolled by remember { mutableStateOf(false) }
    LaunchedEffect(grid) {
        grid.interactionSource.interactions.collect { if (it is androidx.compose.foundation.interaction.DragInteraction.Start) scrolled = true }
    }
    LaunchedEffect(resetKeys) { scrolled = false; grid.scrollToItem(0) }
    // A new position sorts a new tile first; the grid keeps its tiles by key, so it stayed on the ones that used to be
    // nearest, 24 km away, with the nearest above out of sight (trial 0.8.2, Poco F4.1). Back to the top, unless you
    // scrolled
    LaunchedEffect(topKey) { if (topKey != null && !scrolled) grid.scrollToItem(0) }
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(columns),
        horizontalArrangement = Arrangement.spacedBy(SHEET_GAP),
        contentPadding = PaddingValues(start = SHEET_SIDE, end = SHEET_SIDE, top = 4.dp, bottom = 96.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 2000.dp),
        content = content,
    )
}

@Composable
private fun EmptyNote() = Text(
    stringResource(R.string.nearby_empty_kind),
    Modifier.padding(16.dp),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** One item in the Nearby grid: your mark (photo, seal or an empty dashed ring), name and distance. */
@Composable
internal fun RoundTile(
    row: ItemRow, size: Dp, name: String, distance: String?, onOpen: () -> Unit, ekitag: ItemRow? = null,
    onCollect: ((QuickItem) -> Unit)? = null,
) {
    val ja = isJapanese()
    // Press and hold (#227): a station's Stamp and Ekitag, else Collect
    val quick = if (onCollect == null) emptyList() else quickItems(listOfNotNull(row, ekitag)) { it.item.displayName(ja) }
    TileFrame(size, name, distance, faded = row.noneHere, onOpen = onOpen, quick = quick, onCollect = onCollect) {
        // A station's stamp and its Ekitag: the sector ring in two halves (#192, owner approved round 3, 2026-11-26)
        if (ekitag != null) SectorRing(listOf(row, ekitag), size, asPlace = true)
        // An Ekitag on its own sits on its station's spot with the same name: a small badge says which tile is the Ekitag
        else androidx.compose.foundation.layout.Box {
            Mark(row, size)
            if (row.item.type == ItemType.EKITAG) {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    modifier = Modifier.align(Alignment.TopEnd).size(size * 0.34f),
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(
                            androidx.compose.ui.res.painterResource(R.drawable.ic_type_ekitag), contentDescription = stringResource(R.string.type_ekitag),
                            tint = LocalTypeColors.current.ekitag, modifier = Modifier.size(size * 0.22f),
                        )
                    }
                }
            }
        }
    }
}

/** A round tile's frame, shared by items and places: the mark, then the name on two lines and the distance. */
@Composable
internal fun TileFrame(
    size: Dp, name: String, distance: String?, faded: Boolean, onOpen: () -> Unit,
    quick: List<QuickItem> = emptyList(), onCollect: ((QuickItem) -> Unit)? = null,
    mark: @Composable () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // The same Collect buttons as TalkBack custom actions on the tile (#227)
    val actions = if (onCollect == null) emptyList() else quick.filter { !it.row.collected }.map { q ->
        androidx.compose.ui.semantics.CustomAccessibilityAction(ctx.getString(R.string.quick_collect_action, ctx.getString(q.label).let { if (quick.size == 1) q.name else it })) { onCollect(q); true }
    }
    // The ring's bounds: the hold's fan centres on it, not on the tile with its name (#227)
    val ring = remember { RingBounds() }
    // The tour's hold step fans out over a tile on screen, without collecting (#236)
    if (onCollect != null && quick.isNotEmpty()) {
        val demo = remember(quick) { DemoTile(ring.get, quick, mark) }
        androidx.compose.runtime.DisposableEffect(demo) { Tour.demoTiles += demo; onDispose { Tour.demoTiles -= demo } }
    }
    Column(
        // The whole cell wide, so the ring is centred in its column and lines up row to row, and the name centres
        // and wraps under it, whatever its length (#298). A tap opens; a hold opens the fan of Collect buttons round
        // the ring, chosen by dragging (#227)
        Modifier
            .fillMaxWidth()
            .tileGestures(onTap = onOpen, items = quick, onCollect = onCollect, ring = ring.get, mark = mark)
            .semantics(mergeDescendants = true) {
                role = androidx.compose.ui.semantics.Role.Button
                onClick { onOpen(); true }
                if (actions.isNotEmpty()) customActions = actions
            }
            // Faded when you found nothing there
            .padding(vertical = 6.dp, horizontal = 2.dp).alpha(if (faded) 0.45f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(ring.modifier) { mark() }
        Spacer(Modifier.height(4.dp))
        Text(
            // Always two lines tall, so every tile in a row is the same height and distances line up
            // Break after a hyphen or between words, never inside one ("Tsubame-Sanjo" broke as "Tsubam / e-Sanjo"),
            // and never start a line with the " · " separator
            tileName(name),
            // A single long word ("Minamiuonuma") was split mid-word: such names get the smaller size, so the word fits
            style = (if (name.split(' ', '-').any { it.length > 10 }) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium)
                .copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Simple), textAlign = TextAlign.Center,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        distance?.let {
            Text(it, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Whether the phone's own location switch is on. */
private fun locationSwitchOn(c: android.content.Context): Boolean =
    (c.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager)
        ?.let { androidx.core.location.LocationManagerCompat.isLocationEnabled(it) } ?: false

private fun lineName(lines: List<io.github.thisisartman.collectibles.data.Line>, lineId: String?, ja: Boolean): String? =
    lines.firstOrNull { it.id == lineId }?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa }

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun TypeDot(type: ItemType) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(LocalTypeColors.current.of(type)))
}

/** A small label chip at the end of a list line: the kind, or a state such as "Collected" ([strong]). */
@Composable
fun RowChip(text: String, strong: Boolean) {
    Surface(shape = RoundedCornerShape(50), color = if (strong) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
        Text(text, Modifier.padding(horizontal = 7.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall,
            color = if (strong) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun TypeChip(type: ItemType, extra: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TypeDot(type)
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(type.label()) + (extra?.let { sep() + it } ?: ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun distanceText(meters: Double?): String? = meters?.let { val (res, v) = formatDistance(it); stringResource(res, v) }

@Composable
fun summaryTitle(s: CollectionSummary, lineName: String?): String = when {
    s.type == ItemType.MANHOLE_CARD -> stringResource(R.string.type_manhole_plural) + sep() + s.title.ifEmpty { stringResource(R.string.book_no_prefecture) }.let { prefectureName(it, isJapanese()) }
    s.type == ItemType.EKI_STAMP && s.lineId != null -> stringResource(R.string.type_eki_plural) + sep() + (lineName ?: s.lineId)
    s.type == ItemType.EKI_STAMP -> stringResource(R.string.type_eki_plural) + sep() + stringResource(R.string.book_other_stations)
    else -> stringResource(s.type.pluralLabel())
}

@Composable
fun SummaryCard(s: CollectionSummary, title: String, next: Ranked? = null, onClick: () -> Unit) {
    val ja = isJapanese()
    val color = LocalTypeColors.current.of(s.type)
    // Card's own onClick: the press shows inside the card's corners, not as a rectangle past them (#316)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeDot(s.type)
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                CountText(
                    if (s.total != null) stringResource(R.string.count, s.collected, s.total) else s.collected.toString(),
                    complete = s.total != null && s.total > 0 && s.collected == s.total,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            // Around here: what to get next in this collection, and how far
            next?.let { n ->
                Text(
                    stringResource(R.string.nearby_next, n.row.item.displayName(ja), distanceText(n.meters).orEmpty()),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Two lines, so the distance at the end survives long design names and large text
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 14.dp, top = 2.dp),
                )
            }
            if (s.total != null && s.total > 0) {
                LinearProgressIndicator(
                    progress = { s.collected.toFloat() / s.total },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(6.dp),
                    color = color,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    gapSize = 2.dp,
                    drawStopIndicator = {},
                )
            } else {
                Spacer(Modifier.height(6.dp))
            }
            s.last?.takeIf { next == null }?.let { last ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Mark(last, 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.last, listOfNotNull(last.item.displayName(ja), last.lastAt?.let { dateText(it) }).joinToString(sep())),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Where a station item stands; a station's stamp and its Ekitag share it. */
internal fun stationKey(r: ItemRow): String? = r.item.lat?.let { la -> r.item.lng?.let { lo -> "%.4f,%.4f".format(java.util.Locale.US, la, lo) } }

/**
 * Each station stamp's Ekitag, by the stamp's id: at a station of several companies, each company's stamp with its own
 * company's tag ([io.github.thisisartman.collectibles.data.KindRoute.tagOf]); a tag that is no stamp's shows on its own.
 */
internal fun ekitagByStamp(rows: List<ItemRow>): Map<String, ItemRow> {
    val out = HashMap<String, ItemRow>()
    rows.filter { (it.item.type == ItemType.EKI_STAMP || it.item.type == ItemType.EKITAG) && stationKey(it) != null }
        .groupBy { stationKey(it) }.values.forEach { here ->
            val stamps = here.filter { it.item.type == ItemType.EKI_STAMP }
            val tags = here.filter { it.item.type == ItemType.EKITAG }
            if (stamps.isEmpty() || tags.isEmpty()) return@forEach
            for (s in stamps) {
                val tag = io.github.thisisartman.collectibles.data.KindRoute.tagOf(s.item, stamps.map { it.item }, tags.map { it.item }) ?: continue
                tags.firstOrNull { it.item.id == tag.id }?.let { out[s.item.id] = it }
            }
        }
    return out
}

/**
 * The station page an item belongs on: a station stamp with its Ekitag, or an Ekitag with its station stamp, by the
 * same spot as the Nearby tile (owner, 2026-11-10: the stamp and its Ekitag opened two separate pages). Null for
 * anything else, and for an Ekitag with no station stamp at its spot.
 */
internal fun stationPair(rows: List<ItemRow>, id: String): Pair<ItemRow, ItemRow?>? {
    val r = rows.firstOrNull { it.item.id == id } ?: return null
    if (stationKey(r) == null) return null
    return when (r.item.type) {
        ItemType.EKI_STAMP -> r to ekitagByStamp(rows)[r.item.id]
        // Its own company's stamp at a station of several (KindRoute.tagOf); a tag that is no stamp's keeps its own page
        ItemType.EKITAG -> ekitagByStamp(rows).entries.firstOrNull { it.value.item.id == r.item.id }?.key
            ?.let { id -> rows.firstOrNull { it.item.id == id } }?.let { it to r }
        else -> null
    }
}

/** Nearby search results, worked out in the background ([SearchIndex]): the rows, the kinds found, their line labels and the places. */
private data class NearbyFound(val query: String, val rows: List<ItemRow>, val kinds: List<ItemType>, val lines: Map<String, String>, val places: List<PlaceHit>) {
    companion object { val NONE = NearbyFound("", emptyList(), emptyList(), emptyMap(), emptyList()) }
}

/** How long after the last letter a search runs, so typing never waits on it. */
private const val NEARBY_SEARCH_WAIT_MS = 150L
