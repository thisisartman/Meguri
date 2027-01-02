package io.github.thisisartman.collectibles.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.thisisartman.collectibles.R
import kotlinx.coroutines.launch
import io.github.thisisartman.collectibles.debug.LogsScreen
import io.github.thisisartman.collectibles.photo.CameraCapture

/**
 * Opens the system camera for a find; the photo is attached when the camera returns. [newFind]: the find was made only
 * for this photo, so backing out of the camera without one removes it (S24 run, finding 7: cancelling collects nothing).
 */
fun interface PhotoLauncher {
    fun capture(findId: String, newFind: Boolean)
}

/** The camera for a find that was already there. */
fun PhotoLauncher.capture(findId: String) = capture(findId, newFind = false)

val LocalPhoto = staticCompositionLocalOf<PhotoLauncher> { PhotoLauncher { _, _ -> } }

/** An Undo tapped sooner than this after Collect is a second tap on Collect (trial 0.8.2, F7.9). */
private const val UNDO_GUARD_MS = 700L
private const val NEARBY = WideRoutes.NEARBY
private const val BOOK = WideRoutes.BOOK
private const val MORE = WideRoutes.MORE
private const val TRIP = WideRoutes.TRIP
/** Trip report's route as the back stack names it, with its argument pattern. */
private const val TRIP_REPORT = WideRoutes.TRIP_REPORT

/**
 * A thing opens its own page (item pages, 0.8.5): a collectible at a place holding more than it gets a page of its
 * own, a place's only thing its place page ([pageOf]). The page finds the place from the thing (Places.placeOf), so
 * this needs no rows and works before they load.
 */
fun NavHostController.openItem(id: String) = navigate("item/" + android.net.Uri.encode(id))
/**
 * Add photos, replacing any Add photos list already open (and the pages opened from it). The list lives in one
 * place, so a second share used to leave the first list under the new one, showing the finished batch as an empty
 * page after Done (Poco, 2027-01-01).
 */
fun NavHostController.openAddPhotos() = navigate(WideRoutes.ADD_PHOTOS) {
    popUpTo(WideRoutes.ADD_PHOTOS) { inclusive = true }
    launchSingleTop = true
}
/** The map with this thing's pin picked and in view (the map button on an item page). */
fun NavHostController.showOnMap(id: String) { MapPick.ask(id); openMap(MapSection.ALL) }
/** A place (#192), by any thing at it; [open] is the thing whose card shows open. */
fun NavHostController.openPlace(id: String, open: String? = null) =
    navigate("place/" + android.net.Uri.encode(id) + (open?.let { "?open=" + android.net.Uri.encode(it) } ?: ""))
fun NavHostController.openMap(section: MapSection = MapSection.ALL, kind: String? = null) =
    navigate("map/${section.name}" + (kind?.let { "?category=" + android.net.Uri.encode(it) } ?: ""))
fun NavHostController.openLine(id: String) = navigate("line/${id.ifEmpty { "_other" }}")
fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(NEARBY) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
// Settings is a page of its own now (opened from the top-right menu), not a tab
fun NavHostController.openMore() = navigate(MORE) { launchSingleTop = true }
/** The profile is part of My book now (owner, 2026-11-08). */
fun NavHostController.openProfile() = openBook()
fun NavHostController.openBook() = openTab(BOOK)

/** A page on the app's background colour, so nothing behind it (the map's surface) shows through while it loads. */
@Composable
private fun Page(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) { Narrow(content) }
}

/**
 * A page on a tablet (#302): in a sheet between the corner islands, over the map of where you collected, as
 * [WideRoutes.sheetOf] says for its [route]; on a phone the page as it was ([Page]).
 */
@Composable
private fun Sheet(vm: MainViewModel, nav: NavHostController, route: String, content: @Composable () -> Unit) {
    val wide = rememberWideLayout()
    if (wide == null) Page(content)
    // Over the app's one map (#309), not a map of its own
    else WidePageSheet(wide, side = WideRoutes.sheetOf(route) != RouteSheet.WIDE) { content() }
}

/** On a tablet (#151), a page keeps the phone's readable width, centred; on a phone it is the page as it was. */
@Composable
private fun Narrow(content: @Composable () -> Unit) {
    if (rememberWideLayout() == null) content()
    else androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
        androidx.compose.foundation.layout.Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) { content() }
    }
}

@Composable
fun App(request: AppRequest? = null, onRequestHandled: () -> Unit = {}) {
    val vm: MainViewModel = hiltViewModel()
    val nav = rememberNavController()
    // Nearby's search Places, made in the background at start (round 6 on the phone: the first search had none)
    val placeContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.startPlaceIndex(placeContext) }
    // Every page change, in the detailed log: the route and its id, line, section or key
    androidx.compose.runtime.DisposableEffect(nav) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, dest, args ->
            // Every argument the page was opened with, by name (the S23 run logged "trip-report?day={day}": the
            // pattern, not the day); the route without its optional part, which the arguments now carry
            val arg = args?.keySet().orEmpty().filterNot { it.startsWith("android-support-nav") }.sorted()
                .mapNotNull { k -> @Suppress("DEPRECATION") args?.get(k)?.let { "$k=$it" } }
            vm.log.d("Nav", (dest.route?.substringBefore('?') ?: "?") + if (arg.isEmpty()) "" else " (" + arg.joinToString() + ")")
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }
    val context = LocalContext.current
    val resolver = context.contentResolver
    val snackbar = remember { SnackbarHostState() }
    // For messages that outlive the page that sent them (shared photos added)
    val appScope = androidx.compose.runtime.rememberCoroutineScope()
    var showLog by rememberSaveable { mutableStateOf(false) }
    // Scan a card (M7, M8): the scanner is hosted in the app frame (below) so its result outlives the + sheet
    var scanTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // + → Search: each tap focuses Nearby's search bar once
    var searchTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Nearby tapped again on Nearby (owner, 2026-12-02): calls the sheet back, then pulls it up ([NearbyAgain])
    var nearbyTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // A hold on Nearby: the sheet opens to full screen (#223)
    var expandTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // One-handed mode's island (#306): Search opens the sheet's search bar; My location goes to you
    var openSearchTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var locateTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // First open after an update: what changed (#77)
    val appContext = androidx.compose.ui.platform.LocalContext.current
    // Not during the onboarding (#81): a phone with no catalogue yet has nothing "new" to read
    val loadedRows by vm.rowsOrNull.collectAsStateWithLifecycle()
    val hasCatalogue = loadedRows?.any { it.item.origin != io.github.thisisartman.collectibles.data.Origin.USER }
    // Items you added get their prefecture from their position, so they sit under it in My book (0.5.0 bug: Hakkaisan
    // under "No prefecture"). Runs on every change to the list; only items still missing one are written.
    // The prefectures and the downloaded maps' index, read once in the background as Meguri opens, so the first map
    // or Nearby doesn't read them on the main thread (#269 P3)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { PrefectureAsset.all(appContext); OfflineMap.available(appContext) }
        }
    }
    LaunchedEffect(loadedRows) {
        val rows = loadedRows ?: return@LaunchedEffect
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            io.github.thisisartman.collectibles.data.Prefectures.missing(rows.map { it.item }, PrefectureAsset.all(appContext))
        }
        if (found.isNotEmpty()) vm.fillPrefectures(found)
    }
    var whatsNew by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasCatalogue) { if (hasCatalogue == true && WhatsNew.shouldShow(appContext)) whatsNew = true }
    // Tablets (#151, option B): in a sheet where Nearby's sits instead (below, over the page)
    if (whatsNew && rememberWideLayout() == null) WhatsNewDialog(onDismiss = { WhatsNew.markSeen(appContext); whatsNew = false }, onMore = { WhatsNew.markSeen(appContext); whatsNew = false; MoreStart.changelog(); nav.openMore() })
    // The station repair's questions wait on My book's Unclassified finds (owner, 2026-12-22): nothing pops up at start
    // No tip over What's new or the + card (#315)
    androidx.compose.runtime.SideEffect { TipGate.whatsNew = whatsNew; TipGate.plusCard = showLog }

    // Pending camera capture "findId|uri|new", kept across process death while the camera is open (FR-9b); "new" is 1
    // when the find was made only for this photo
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val p = pending ?: return@rememberLauncherForActivityResult
        pending = null
        val capture = PendingCapture.parse(p)
        val uri = Uri.parse(capture.uri)
        val info = if (ok) CameraCapture.describe(resolver, uri) else null
        if (info != null) vm.attachPhoto(capture.findId, info) else CameraCapture.discardIfEmpty(resolver, uri)
        if (info == null && capture.newFind) {
            // Backed out of the camera for something not yet collected: nothing is collected (S24 run, finding 7)
            vm.cancelCollect(capture.findId)
            return@rememberLauncherForActivityResult
        }
        vm.retryPosition(capture.findId)
        vm.reshowLogged(capture.findId)
    }
    // A photo just added for a card, a stamp, a goshuin or a cover opens cut in the edit screen, to set its corners
    // (owner, 2026-12-16); Back keeps the cut as the app made it
    val reviewId by vm.reviewPhoto.collectAsStateWithLifecycle()
    var reviewing by remember { mutableStateOf<Pair<io.github.thisisartman.collectibles.data.Photo, io.github.thisisartman.collectibles.data.ItemType?>?>(null) }
    LaunchedEffect(reviewId) { reviewing = reviewId?.let { vm.photoAndType(it) } }
    reviewing?.let { (p, type) ->
        PhotoEditScreen(
            p, cleanable = type != null && io.github.thisisartman.collectibles.data.PhotoBundle.cropsStamp(type, p.role),
            card = io.github.thisisartman.collectibles.photo.PhotoSort.isCardType(type),
            onCancel = { reviewing = null; vm.reviewDone() },
            onSave = { e, done -> vm.editPhoto(p.id, e, done) },
        )
    }
    val photo = remember {
        PhotoLauncher { findId, newFind ->
            val uri = CameraCapture.newPhotoUri(resolver) ?: return@PhotoLauncher
            pending = PendingCapture(findId, uri.toString(), newFind).text()
            takePicture.launch(uri)
        }
    }

    // After two refusals Android stops showing its prompt, so "Allow location" must open Settings instead (round 9)
    val activity = androidx.activity.compose.LocalActivity.current
    val locationPrefs = remember { context.getSharedPreferences("location", android.content.Context.MODE_PRIVATE) }
    var locationBlocked by remember { mutableStateOf(locationPrefs.getBoolean("blocked", false)) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result.values.any { it }
        val canAskAgain = activity?.let { androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) } ?: true
        locationBlocked = !granted && !canAskAgain && !LocationAccess.has(context)
        locationPrefs.edit().putBoolean("blocked", locationBlocked).apply()
        // A no is remembered: the app does not ask again at start until the person taps something that needs it
        LocationAccess.setDeclined(context, !granted && !LocationAccess.has(context))
        vm.refreshPosition()
    }
    val onAllowLocation: () -> Unit = {
        when {
            // Allowed and switched on, but no position yet: ask again
            LocationAccess.has(context) && LocationAccess.systemOn(context) -> vm.refreshPosition()
            // Allowed, but the phone's location is switched off
            LocationAccess.has(context) -> LocationAccess.openLocationSettings(context)
            locationBlocked -> LocationAccess.openAppSettings(context)
            else -> askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    LaunchedEffect(Unit) { CameraCapture.cleanEmptyRows(resolver) }
    // Check for updates (#131): does nothing unless its switch is on and a day has passed since the last ask
    LaunchedEffect(Unit) { io.github.thisisartman.collectibles.data.UpdateCheck.checkIfDue(appContext) }
    // Background downloads (0.8.5): an update downloaded while Meguri was closed offers Install, and the first finished
    // download asks once about installing by itself
    LaunchedEffect(Unit) { io.github.thisisartman.collectibles.data.UpdateInstall.restore(appContext) }
    AutoInstallPrompt()
    // The mobile data question before an update download (0.8.5)
    UpdateMobileDataAsk()
    // Ask for location at start only once there is a catalogue: before that the onboarding asks, after saying why (#81).
    // At most once per run, and not after a no (finding 42)
    LaunchedEffect(hasCatalogue) {
        if (hasCatalogue == true && LocationAccess.askAtStart(
                granted = LocationAccess.has(context), askedThisRun = LocationAccess.askedThisRun,
                declined = LocationAccess.declined(context), blocked = locationBlocked,
            )
        ) {
            LocationAccess.askedThisRun = true
            askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    LifecycleResumeEffect(Unit) {
        // Back from Settings with location allowed: the blocked note no longer applies
        if (LocationAccess.has(context) && locationBlocked) { locationBlocked = false; locationPrefs.edit().putBoolean("blocked", false).apply() }
        vm.refreshPosition()
        onPauseOrDispose { }
    }

    val alertsVm: AlertsViewModel = hiltViewModel()
    val japanese = isJapanese()
    val tripPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (!startTrip(context, alertsVm)) nav.openMore()
    }
    LaunchedEffect(request) {
        when (val r = request ?: return@LaunchedEffect) {
            is AppRequest.OpenItem -> { AlertNotifierCancel.cancel(context, r.itemId); nav.openItem(r.itemId) }
            is AppRequest.Collect -> {
                AlertNotifierCancel.cancel(context, r.itemId)
                vm.logFromAlert(r.itemId, japanese, r.fix) { nav.openItem(r.itemId) }
            }
            AppRequest.StartTrip -> if (!startTrip(context, alertsVm, askFirst = true)) tripPerms.launch(foregroundAlertPermissions())
            // Photos shared from the gallery open the same review as Choose photos (trial 0.8.2, F27.44)
            is AppRequest.Share -> { vm.startAddPhotos(r.uris); nav.openAddPhotos() }
            is AppRequest.TripLink -> { vm.tripLink.value = r.text; nav.navigate("trip") { popUpTo(NEARBY); launchSingleTop = true } }
            is AppRequest.Attach -> vm.attachPhoto(r.itemId, r.uri) { nav.openItem(r.itemId) }
            // Take photo on the suggestion after a collect (#228): the camera, the picture as the find's place photo
            is AppRequest.PlacePhoto -> {
                androidx.core.app.NotificationManagerCompat.from(context).cancel(io.github.thisisartman.collectibles.alerts.AlertNotifier.NUDGE_ID)
                vm.placePhoto(r.findId) { photo.capture(r.findId) }
            }
            // The update notification (owner, 2026-12-04): More with the update note, and Update starts the download there
            is AppRequest.Update -> {
                androidx.core.app.NotificationManagerCompat.from(context).cancel(io.github.thisisartman.collectibles.alerts.AlertNotifier.UPDATE_ID)
                io.github.thisisartman.collectibles.data.UpdateCheck.refreshNote(context)
                showLog = false
                nav.openMore()
                val release = io.github.thisisartman.collectibles.data.UpdateCheck.available.value
                val install = io.github.thisisartman.collectibles.data.UpdateInstall
                if (r.start && release?.apk != null && install.state.value == null) requestUpdate(context, release)
                else install.restore(context)
            }
            // A backup notification (#363): Settings, at Data & backup; on Nearby, so Back goes there. Through
            // Tour.section, which reaches a Settings page already open too
            is AppRequest.OpenPage -> {
                showLog = false
                // The stacked Nearby alerts' summary (#363): Nearby itself
                if (r.page == io.github.thisisartman.collectibles.alerts.NearbyStack.PAGE) nav.popBackStack(NEARBY, inclusive = false)
                else { Tour.section = r.page; nav.navigate(MORE) { popUpTo(NEARBY); launchSingleTop = true } }
            }
            // The region pack update notification (#394): Settings › Catalogue, where "Update all" is
            AppRequest.Catalogue -> {
                androidx.core.app.NotificationManagerCompat.from(context).cancel(io.github.thisisartman.collectibles.alerts.AlertNotifier.PACKS_ID)
                showLog = false
                MoreStart.catalogueNow()
                nav.openMore()
            }
            // App shortcuts (#205): each page sits straight on Nearby, so Back goes to Nearby
            is AppRequest.Shortcut -> when (r.target) {
                ShortcutTarget.ADD -> { nav.popBackStack(NEARBY, inclusive = false); showLog = true }
                ShortcutTarget.BOOK -> { showLog = false; nav.openBook() }
                ShortcutTarget.TRIP -> { showLog = false; nav.navigate("trip") { popUpTo(NEARBY); launchSingleTop = true } }
            }
        }
        onRequestHandled()
    }

    val logged by vm.logged.collectAsStateWithLifecycle()
    val loggedText = logged?.let { stringResource(R.string.logged, it.name, it.dayMs?.let { d -> formatDate(d, isJapanese()) } ?: formatTime(it.atMs)) }
    val undoText = stringResource(R.string.undo)
    LaunchedEffect(logged) {
        val l = logged ?: return@LaunchedEffect
        val r = snackbar.showSnackbar(loggedText ?: "", actionLabel = undoText, duration = SnackbarDuration.Long)
        // Undo sits where Collect was: a fast second tap on Collect landed on it and undid the find (trial 0.8.2,
        // F7.9). A tap this soon after the find is that second tap, not an Undo
        val tooSoon = System.currentTimeMillis() - l.atMs < UNDO_GUARD_MS
        if (r == SnackbarResult.ActionPerformed && !tooSoon) vm.undo(l.findId) else vm.clearLogged()
    }

    // Results of work that outlives its page (backup, restore, CSV, card pictures; finding 32)
    LaunchedEffect(Unit) { vm.work.messages.collect { snackbar.showSnackbar(it) } }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val topLevel = route == null || route in setOf(NEARBY, BOOK)
    // Tablets (#151): corner islands in place of the bottom bar; null on phones, which keep the bar
    val wide = rememberWideLayout()
    val showBar = topLevel
    // Tablets: the islands stay on every page, each in its sheet between them (#151, #302); phones keep the bar as it was
    val showIslands = wide != null && (showBar || WideRoutes.sheetOf(route) != null)
    // The bar's actions, shared by the bottom bar and the tablet's islands.
    // Shortcuts (#223): Nearby again searches, a hold expands the list; a hold on + scans; a hold
    // on My book opens Settings. A hold does its action from any page (owner, 2026-12-02: hold My book on Nearby opens
    // Settings, hold Nearby on My book opens Nearby at full height)
    val here = route ?: NEARBY
    val search: () -> Unit = { showLog = false; if (here != NEARBY) nav.openTab(NEARBY); searchTick++ }
    val expand: () -> Unit = { showLog = false; if (here != NEARBY) nav.openTab(NEARBY); expandTick++ }
    val openSearch: () -> Unit = { showLog = false; if (here != NEARBY) nav.openTab(NEARBY); openSearchTick++ }
    val locate: () -> Unit = { showLog = false; if (here != NEARBY) nav.openTab(NEARBY); locateTick++ }
    val scan: () -> Unit = { showLog = false; scanTrigger++ }
    // Tablets (#309): the one sheet, which each page's sheet tells where it sits (made here, so the island taps reach it)
    val wideSheet = remember { WideSheetBoard() }
    // An island tap on the page already shown brings its sheet back up if stowed, as Nearby's does (#309)
    val settings: () -> Unit = { showLog = false; if (here == MORE) wideSheet.raise.intValue++; nav.openMore() }
    val onNearby: () -> Unit = { if (here == NEARBY && !showLog) nearbyTick++ else { showLog = false; nav.openTab(NEARBY) } }
    val onNearbyHold: () -> Unit = expand
    val nearbyActions = listOf(HoldAction(stringResource(R.string.bar_action_search), search), HoldAction(stringResource(R.string.bar_action_expand), expand))
    val onBook: () -> Unit = { showLog = false; if (here == BOOK) wideSheet.raise.intValue++; nav.openTab(BOOK) }
    val onBookHold: () -> Unit = settings
    val bookActions = listOf(HoldAction(stringResource(R.string.bar_action_settings), settings))

    val customTypes by vm.collectionTypes.collectAsStateWithLifecycle()
    // Tablets (#309): one map behind every page, which each page tells what to show; none on phones
    val wideMap = remember { WideMapBoard() }
    // The hold-and-drag fan of Collect buttons draws over every page, the bottom bar too (#227)
    CompositionLocalProvider(
        LocalPhoto provides photo, LocalCustomTypes provides customTypes.associateBy { it.id },
        LocalWideMap provides (if (wide != null) wideMap else null),
        LocalWideSheet provides (if (wide != null) wideSheet else null),
    ) { QuickFanHost {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                // Phones only: tablets have the corner islands (below)
                if (wide == null && showBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        // Owner, 2026-11-06: the app is used from the bottom, so Log a find is the middle button
                        // (one + for the whole app, replacing the header + and the My book floating button)
                        BarItem(
                            selected = here == NEARBY, icon = Icons.Filled.Place, label = stringResource(R.string.nav_nearby),
                            onClick = onNearby,
                            onHold = onNearbyHold,
                            actions = nearbyActions,
                        )
                        // A 56 dp gold circle centred in the bar, with no label of its own: a raised circle was cut
                        // off at the bar's top edge and touched "Log" at large text (2026-11-06 review). A tap opens
                        // the card and closes it again
                        PlusItem(
                            label = stringResource(R.string.a11y_plus_card), icon = Icons.Filled.Add,
                            onClick = { showLog = !showLog }, onHold = scan, holdLabel = stringResource(R.string.bar_action_scan),
                        )
                        BarItem(
                            selected = here == BOOK, icon = Icons.AutoMirrored.Filled.List, label = stringResource(R.string.nav_book),
                            onClick = onBook,
                            onHold = onBookHold,
                            actions = bookActions,
                            tour = TourStep.BOOK,
                            tip = TipId.BOOK_HOLD,
                        )
                    }
                }
            },
        ) { padding ->
            // Landscape and wide screens: content keeps a readable width, centred (overnight review round 10)
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                // Tablets (#309, owner 2026-12-01: "the map rebuilds every time I move to My book, Settings or Nearby"):
                // one map for the whole app, made once, behind every page. Nearby, a full map and Trip upright set
                // their own view; every other page shows where you collected, which My book's pins open
                if (wide != null) WideSharedMap(
                    wideMap, entry?.id,
                    ownView = here == NEARBY || here == WideRoutes.MAP || (here == TRIP && wide.singlePane),
                    fallback = collectedView(vm, nav, interactive = here == BOOK, cover = entry?.id?.let { wideSheet.covers[it] }),
                )
                // The one sheet over it (#309): the pages draw only what is in it, so a change of page changes its
                // content while the surface stays, moving and resizing to the next page's sheet. None on a full map
                if (wide != null) WideSheetHost(wideSheet, entry?.id, show = here != WideRoutes.MAP)
                // No crossfade between pages: the map draws on its own surface and stayed on screen for the fade
                // before the next page's background appeared (owner, 2026-11-07). Pages slide in opaque instead, so a
                // change of page is seen, not jumped to (owner, 2026-11-10)
                NavHost(
                    // Tablets: full width, so Nearby's map fills the window; every other page keeps 640 dp (Narrow)
                    nav, startDestination = NEARBY, modifier = if (wide != null) Modifier.fillMaxSize() else Modifier.widthIn(max = 640.dp).fillMaxSize(),
                    // Tablets (#309): the map and the sheet stay, so only what is in the sheet changes, in a quick crossfade
                    enterTransition = { if (wide != null) Motion.sheetIn else Motion.pageEnter },
                    exitTransition = { if (wide != null) Motion.sheetOut else Motion.pageExit },
                    popEnterTransition = { if (wide != null) Motion.sheetIn else Motion.pagePopEnter },
                    popExitTransition = { if (wide != null) Motion.sheetOut else Motion.pagePopExit },
                ) {
                    composable(NEARBY) { NearbyScreen(vm, nav, onLog = { showLog = true }, focusSearch = searchTick, nearbyAgain = nearbyTick, expandSheet = expandTick, locationBlocked = locationBlocked && !LocationAccess.has(context), onAllowLocation = onAllowLocation, openSearch = openSearchTick, locate = locateTick) }
                    // Every page but the maps sits on a solid background: the item page had none, so for a moment
                    // after a tap the Nearby map showed through it (screen recording on the Poco, 2026-11-07)
                    // Tablets (#151): My book and Settings are sheets over a map, so no solid page under them (it hid the
                    // map's surface) and the full width
                    composable(BOOK) {
                        if (wide != null) BookScreen(vm, nav, snackbar)
                        else Page { BookScreen(vm, nav, snackbar) }
                    }
                    composable(MORE) {
                        val rows by vm.rows.collectAsStateWithLifecycle()
                        val more: @Composable () -> Unit = {
                            MoreScreen(
                                snackbar, onLogs = { nav.navigate("logs") }, onBack = { nav.popBackStack() },
                                onReview = { uris -> if (uris.isNotEmpty()) { vm.openShare(uris, readText = true); nav.navigate("share") } },
                            )
                        }
                        if (wide != null) more() else Page(more)
                    }
                    // Tablets (#302): every page below sits in a sheet between the corner islands (Sheet), over the map
                    // of where you collected; a place opened from anywhere but Nearby (My book's map, a tile, an alert)
                    // takes the sheet where Nearby's sits, as a place does in Nearby
                    composable(WideRoutes.PLACE, listOf(navArgument("id") { type = NavType.StringType }, navArgument("open") { type = NavType.StringType; nullable = true; defaultValue = null })) {
                        PageBack(nav, it)
                        Sheet(vm, nav, WideRoutes.PLACE) {
                            PlaceScreen(
                                vm, it.arguments?.getString("id").orEmpty(), it.arguments?.getString("open"), onBack = { nav.leavePage(it) }, inSheet = wide != null,
                                onOpenItem = { id -> nav.openItem(id) }, onShowOnMap = { r -> nav.showOnMap(r.item.id) }, onOpenLine = { l -> nav.openLine(l) },
                            )
                        }
                    }
                    // One collectible's own page (item pages, 0.8.5): Back returns to where it was opened from
                    composable(WideRoutes.ITEM, listOf(navArgument("id") { type = NavType.StringType })) {
                        PageBack(nav, it)
                        Sheet(vm, nav, WideRoutes.ITEM) {
                            ItemPageScreen(
                                vm, it.arguments?.getString("id").orEmpty(), itemPage = true, openArg = null, onBack = { nav.leavePage(it) }, inSheet = wide != null,
                                onOpenItem = { id -> nav.openItem(id) }, onShowOnMap = { r -> nav.showOnMap(r.item.id) }, onOpenLine = { l -> nav.openLine(l) },
                            )
                        }
                    }
                    composable(WideRoutes.LINE, listOf(navArgument("id") { type = NavType.StringType })) {
                        val id = it.arguments?.getString("id").orEmpty().let { s -> if (s == "_other") "" else s }
                        Sheet(vm, nav, WideRoutes.LINE) { LineScreen(vm, id, nav, onBack = { nav.popBackStack() }) }
                    }
                    // A map is the whole window on a tablet too (#302), under the islands; on a phone Narrow is the page
                    composable(WideRoutes.MAP, listOf(navArgument("section") { type = NavType.StringType }, navArgument("category") { type = NavType.StringType; nullable = true; defaultValue = null })) {
                        val section = runCatching { MapSection.valueOf(it.arguments?.getString("section").orEmpty()) }.getOrDefault(MapSection.ALL)
                        if (wide != null) MapScreen(vm, nav, section, kind = it.arguments?.getString("category"))
                        else Narrow { MapScreen(vm, nav, section, kind = it.arguments?.getString("category")) }
                    }
                    composable(WideRoutes.SHELF, listOf(navArgument("key") { type = NavType.StringType })) {
                        Sheet(vm, nav, WideRoutes.SHELF) { ShelfScreen(vm, it.arguments?.getString("key").orEmpty(), nav, onBack = { nav.popBackStack() }, inSheet = wide != null) }
                    }
                    composable(WideRoutes.CATEGORY, listOf(navArgument("key") { type = NavType.StringType })) {
                        Sheet(vm, nav, WideRoutes.CATEGORY) { KindScreen(vm, it.arguments?.getString("key").orEmpty(), nav, onBack = { nav.popBackStack() }, inSheet = wide != null) }
                    }
                    composable(WideRoutes.GROUP, listOf(navArgument("category") { type = NavType.StringType }, navArgument("group") { type = NavType.StringType })) {
                        Sheet(vm, nav, WideRoutes.GROUP) { GroupScreen(vm, it.arguments?.getString("category").orEmpty(), it.arguments?.getString("group").orEmpty(), nav, onBack = { nav.popBackStack() }) }
                    }
                    composable(WideRoutes.SHARE) {
                        Sheet(vm, nav, WideRoutes.SHARE) {
                            ShareScreen(vm, onClose = { nav.popBackStack() }, onAdded = { n, items ->
                                val res = context.resources
                                val text = res.getQuantityString(R.plurals.share_added, n, n, res.getQuantityString(R.plurals.share_items, items, items))
                                appScope.launch { snackbar.showSnackbar(text) }
                            })
                        }
                    }
                    composable(WideRoutes.LOGS) { Sheet(vm, nav, WideRoutes.LOGS) { LogsScreen(onBack = { nav.popBackStack() }) } }
                    // Notebook stamps (owner, 2026-11-09): review the boxes, then match each stamp to a station
                    // A page lost to a restart, or a photo that won't open, goes back to the scanner (#274)
                    val rescan: () -> Unit = { nav.popBackStack(NEARBY, inclusive = false); scanTrigger++ }
                    composable(WideRoutes.STAMPS) { Sheet(vm, nav, WideRoutes.STAMPS) { NotebookReviewScreen(onBack = { nav.popBackStack() }, onDone = { nav.navigate(WideRoutes.STAMPS_MATCH) }, onRescan = rescan) } }
                    composable(WideRoutes.STAMPS_MATCH) {
                        Sheet(vm, nav, WideRoutes.STAMPS_MATCH) {
                            NotebookMatchScreen(vm, onBack = { nav.popBackStack() }, onAddNew = { nav.navigate("new-for-notebook") }, onRescan = rescan, onSaved = { n ->
                                nav.popBackStack(NEARBY, inclusive = false)
                                NotebookSession.finish()
                                appScope.launch { snackbar.showSnackbar(context.resources.getQuantityString(R.plurals.nb_saved, n, n)) }
                            })
                        }
                    }
                    composable(WideRoutes.NEW) {
                        Sheet(vm, nav, WideRoutes.NEW) {
                            NewItemScreen(vm, onBack = { nav.popFrom(it) }, onSaved = { itemId, findId, withPhoto ->
                                // The new item's page replaces the form, so Back goes to where + was pressed
                                nav.popBackStack()
                                nav.openItem(itemId)
                                if (withPhoto) photo.capture(findId)
                            }, onExisting = { itemId -> nav.popBackStack(); nav.openItem(itemId) },
                                onPhotos = { uris -> vm.startAddPhotos(uris); nav.openAddPhotos() },
                                onBulk = { nav.navigate(WideRoutes.BULK_ADD) })
                        }
                    }
                    // Add photos (owner, 2026-12-06): the review of photos picked in New collectible
                    composable(WideRoutes.ADD_PHOTOS) {
                        Sheet(vm, nav, WideRoutes.ADD_PHOTOS) {
                            AddPhotosScreen(vm,
                                onClose = { nav.popFrom(it) },
                                // Done after Add: back to where Add photos was opened. From a share there is no New
                                // collectible behind it: then only the list closes
                                onFinished = { if (nav.currentBackStackEntry?.id == it.id && !nav.popBackStack(WideRoutes.NEW, inclusive = true)) nav.popFrom(it) },
                                // A row of the list after Add: its item's page, and Back returns to the list (round 2 Flow)
                                onOpenItem = { id -> nav.openItem(id) },
                                // A region a read name is in: Catalogue, where its download shows its size first
                                onCatalogue = { MoreStart.regions(); nav.openMore() })
                        }
                    }
                    // "Not in Meguri? Add it" on a notebook stamp (finding 33): the new item becomes that stamp's choice,
                    // and Back returns to the stamps as they were
                    composable(WideRoutes.NEW_FOR_NOTEBOOK) {
                        Sheet(vm, nav, WideRoutes.NEW_FOR_NOTEBOOK) {
                            // The item already in Meguri is used for the stamp, as if just made (#281)
                            val use: (String) -> Unit = { itemId -> NotebookSession.added(itemId); nav.popBackStack() }
                            NewItemScreen(vm, forNotebook = true, onBack = { nav.popBackStack() }, onSaved = { itemId, _, _ -> use(itemId) }, onExisting = use)
                        }
                    }
                    // Bulk add (0.8.5, owner 2026-12-30): from + › Add and the welcome screen's Add manually
                    composable(WideRoutes.BULK_ADD) { Sheet(vm, nav, WideRoutes.BULK_ADD) { CollectionCheckScreen(vm, snackbar, onBack = { nav.popBackStack() }) } }
                    // Tablets (#151): Trip and Trip report are sheets over a map, so no solid page under them
                    composable(TRIP) {
                        if (wide != null) TripScreen(vm, nav, snackbar, onBack = { nav.popBackStack() }, onAlready = { nav.navigate("trip-check") })
                        else Page { TripScreen(vm, nav, snackbar, onBack = { nav.popBackStack() }, onAlready = { nav.navigate("trip-check") }) }
                    }
                    // A Timeline day header opens its own day (finding 34); from Trip, the newest day
                    composable(TRIP_REPORT, listOf(navArgument("day") { type = NavType.LongType; defaultValue = -1L })) {
                        val day = it.arguments?.getLong("day")?.takeIf { d -> d >= 0 }
                        if (wide != null) TripReportScreen(vm, day, onBack = { nav.popBackStack() })
                        else Page { TripReportScreen(vm, day, onBack = { nav.popBackStack() }) }
                    }
                    composable(WideRoutes.TIMELINE) { Sheet(vm, nav, WideRoutes.TIMELINE) { TimelineScreen(vm, nav, onBack = { nav.popBackStack() }) } }
                    composable(WideRoutes.UNCLASSIFIED) { Sheet(vm, nav, WideRoutes.UNCLASSIFIED) { UnclassifiedScreen(vm, onBack = { nav.popBackStack() }) } }
                    composable(WideRoutes.TRIP_CHECK) {
                        // The route's things as today's plan has them (Already went, #46 and owner item 9)
                        val tripPlan by vm.tripPlan.collectAsStateWithLifecycle()
                        val only = remember(tripPlan) { tripPlan?.countedIds?.toSet() ?: emptySet() }
                        Sheet(vm, nav, WideRoutes.TRIP_CHECK) { CollectionCheckScreen(vm, snackbar, onBack = { nav.popBackStack() }, only = only, tripDay = true) }
                    }
                }
                // A scan's result (#302): on a tablet in a sheet over the page, under the islands; on a phone a dialog
                ScanCardHost(vm, nav, scanTrigger, wide)
                // The + card sits in the page area, above the bottom bar, so the bar stays usable (owner, 2026-11-09)
                // Tablets (#302): just above the + on the left island, where the thumb is
                LogSheet(
                    wide = wide,
                    open = showLog && (topLevel || showIslands),
                    onDismiss = { showLog = false },
                    onScan = { showLog = false; scanTrigger++ },
                    // No Search here any more (#223): the search bar on Nearby does it, and Nearby tapped again
                    onAdd = { showLog = false; nav.navigate("new") },
                    onTrip = { showLog = false; nav.navigate("trip") { popUpTo(NEARBY); launchSingleTop = true } },
                )
                // Tablets (#151): the bar's buttons as two corner islands over the page, + above Nearby on the left,
                // Settings above My book on the right; drawn over the + card's dim, so + closes it again
                // What's new on a tablet (#151, option B), after an update: a sheet where Nearby's sits, under the islands
                if (wide != null && whatsNew) WideWhatsNewSheet(wide, onClose = { WhatsNew.markSeen(appContext); whatsNew = false }, onMore = { WhatsNew.markSeen(appContext); whatsNew = false; MoreStart.changelog(); settings() })
                // Going to another page puts What's new away, as any page's sheet does (owner, 2026-12-01: it stayed on
                // top of My book and Settings until its own back arrow)
                var whatsNewOn by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(whatsNew) { whatsNewOn = if (whatsNew) here else null }
                LaunchedEffect(here) {
                    val on = whatsNewOn
                    if (wide != null && whatsNew && on != null && here != on) { WhatsNew.markSeen(appContext); whatsNew = false }
                }
                // From Settings, Trip, Trip report or Collection check, those pages close first, back to the tab under
                // them: openTab would otherwise save them with that tab's stack and bring them straight back
                // (restoreState), so My book or Nearby seemed to do nothing
                // A page with unsaved changes (New item, Share, notebook stamps) asks its own "Discard changes?" before
                // any island takes you elsewhere; Keep editing stays on the page (#302)
                val guarded: (() -> Unit) -> () -> Unit = { go -> { LeaveGuard.leave(go) } }
                val leaveMore: (() -> Unit) -> () -> Unit = { go ->
                    guarded {
                        if (WideRoutes.sheetOf(here) != null) {
                            while (nav.currentDestination?.route.let { it != null && it !in setOf(NEARBY, BOOK) } && nav.popBackStack()) Unit
                        }
                        go()
                    }
                }
                if (showIslands) CornerIslands(
                    nearbySelected = here == NEARBY, bookSelected = here == BOOK,
                    onNearby = leaveMore(onNearby), onNearbyHold = leaveMore(onNearbyHold), nearbyActions = nearbyActions.map { HoldAction(it.label, leaveMore(it.run)) },
                    // Closing the + card leaves nothing, so only opening it asks
                    onPlus = { if (showLog) { showLog = false } else { LeaveGuard.leave { showLog = true } }; Unit }, onPlusHold = guarded(scan),
                    onSettings = guarded(settings),
                    onBook = leaveMore(onBook), onBookHold = leaveMore(onBookHold), bookActions = bookActions.map { HoldAction(it.label, guarded(it.run)) },
                    settingsSelected = here == MORE,
                    // One-handed mode (#306): one island on the hand's side, with Search and My location
                    wide = wide, onSearch = leaveMore(openSearch), onLocate = leaveMore(locate),
                )
            }
        }
        // The first-run tour (#236): offered once after the setup, then step by step over the real screens. Its steps
        // go to the app's own log, which a release build keeps
        LaunchedEffect(Unit) { Tour.logger = { vm.log.i("Tour", it) } }
        // A tablet's tour ends on the One-handed mode switch (#306); set before the offer counts the steps
        TourFlow.tablet = wide != null
        if (!whatsNew) TourOffer()
        TourOverlay(onScreen = { s ->
            showLog = false
            when (s) {
                TourScreen.NEARBY -> nav.popBackStack(NEARBY, inclusive = false)
                TourScreen.PLACE -> {
                    nav.popBackStack(NEARBY, inclusive = false)
                    Places.group(vm.rows.value).minByOrNull { vm.distanceTo(it.anchor) ?: Double.MAX_VALUE }
                        ?.let { nav.openPlace(it.id, open = it.anchor.item.id) }
                }
                TourScreen.BOOK -> nav.openBook()
                TourScreen.TRIP -> nav.navigate("trip") { popUpTo(NEARBY); launchSingleTop = true }
                TourScreen.BACKUP -> { Tour.section = "data"; nav.navigate(MORE) { popUpTo(NEARBY); launchSingleTop = true } }
                TourScreen.LOOK -> { Tour.section = "look"; nav.navigate(MORE) { popUpTo(NEARBY); launchSingleTop = true } }
            }
        })
    } }
}
