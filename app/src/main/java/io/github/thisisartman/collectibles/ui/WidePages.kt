package io.github.thisisartman.collectibles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt

/** The gap above My book's and Settings' sheet when it goes nearly to the top (landscape, from the mockup). */
private val PAGE_TOP = WideLayout.PAGE_TOP_DP.dp

/** Room at the left and right inside a tablet sheet, before each pane's own padding. */
private val SHEET_SIDE = 16.dp

/**
 * The space at the top of a sheet that stays where it is (a scan's result, which can't be put away). No grip: it can't
 * be dragged, and a grip that does nothing reads as broken (layout pass, 2026-12-01).
 */
@Composable
private fun SheetGrip() {
    Spacer(Modifier.fillMaxWidth().height(12.dp))
}

/**
 * A page's sheet stop on a tablet (#309): opens at [WideLayout.PAGE_OPEN_STOP] (full), kept when the tablet turns. Back on
 * a stowed sheet brings it back to full first ([WideLayout.pageBackStep]); its handler is composed only while stowed, so
 * it is the newest and comes before the page's own (Back inside My book or Settings, "Discard changes?"). A tap on the
 * page's island while it is stowed brings it back to full too, and coming back to the page from another one finds it
 * full ([WideLayout.pageReturnStop]; owner, 2026-12-01).
 */
@Composable
private fun rememberPageStop(): androidx.compose.runtime.MutableState<SheetStop> {
    val w = rememberWideLayout()
    val open = WideLayout.pageOpenStop(w?.oneHanded == true, w?.portrait ?: true)
    val stop = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(open) }
    // Where the page opened is saved with it: a page restored from the back stack after One-handed mode was switched (or
    // the tablet turned) opens where it now should, not at the height it was left at (Tab S9, 2026-12-02: My book stayed
    // half after One-handed mode was switched off). A key on rememberSaveable does not do this: a restored value wins.
    val openedAt = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(open) }
    if (openedAt.value != open) { openedAt.value = open; stop.value = open }
    val openNow = androidx.compose.runtime.rememberUpdatedState(open)
    WideLayout.pageBackStep(stop.value, open)?.let { back -> BackHandler { stop.value = back } }
    val board = LocalWideSheet.current
    if (board != null) {
        val raise = board.raise.intValue
        val seen = remember { intArrayOf(raise) }
        LaunchedEffect(raise) {
            if (raise > seen[0]) {
                seen[0] = raise
                if (stop.value == SheetStop.STOWED) stop.value = openNow.value
            }
        }
    }
    // Back from a page opened on top of this one: the stowed sheet is full again (a page you return to is one you came for)
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        var left = false
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) left = true
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START && left) { left = false; stop.value = WideLayout.pageReturnStop(stop.value, openNow.value) }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return stop
}

/** Tells the one map behind the pages what this page's sheet covers (#309), for framing pins clear of it. */
@Composable
private fun rememberCoverPublisher(): (SheetCover) -> Unit {
    val board = LocalWideSheet.current
    val id = (androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current as? androidx.navigation.NavBackStackEntry)?.id
    if (board == null || id == null) return {}
    androidx.compose.runtime.DisposableEffect(board, id) { onDispose { board.covers.remove(id) } }
    return remember(board, id) { { c: SheetCover -> board.covers[id] = c } }
}

/**
 * My book and Settings on a tablet (#151, owner 2026-11-30): a sheet between the corner islands, over [backdrop].
 * Sideways it goes nearly to the top, the list on the left and the chosen page on the right, whichever hand holds the
 * tablet (only Nearby follows the hand). Upright it is only as tall as what is in it (up to 90 %), and a chosen page
 * ([pageOpen]) shows in place of the list, with its own back arrow. In the sheet a page's scrolling part takes
 * `weight(1f, fill = false)`, so an upright sheet stays as short as its content. Dragged by its handle like Nearby's
 * (#309): stowed to the handle, half or full, sideways too.
 */
@Composable
fun WidePanes(
    wide: Wide, pageOpen: Boolean,
    backdrop: @Composable () -> Unit = {},
    list: @Composable ColumnScope.() -> Unit,
    page: @Composable ColumnScope.() -> Unit,
    /** The sheet's height as drawn once settled, in px (Trip frames its route above an upright sheet). */
    onSheetHeight: (Int) -> Unit = {},
) {
    val hand = Handedness.hand(LocalContext.current)
    var stop by rememberPageStop()
    val publish = rememberCoverPublisher()
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        backdrop()
        WideDragSheet(
            wide, hand, side = false, stop, onStop = { stop = it }, canStow = true,
            showLabel = stringResource(R.string.wide_sheet_show_page), keepContent = true,
            onSettled = { px ->
                onSheetHeight(px)
                publish(WideLayout.pageCover(wide.portrait, side = false, stop, with(density) { px.toDp() }, WideLayout.sheetOnLeft(hand)))
            },
        ) {
            // A little room at the sides inside the sheet (owner, 2026-12-01), on both panes
            if (wide.singlePane) {
                Column(Modifier.padding(horizontal = SHEET_SIDE)) { if (pageOpen) page() else list() }
            } else Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(PANEL_W).fillMaxHeight().padding(start = SHEET_SIDE, end = SHEET_SIDE / 2)) { list() }
                VerticalDivider()
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = SHEET_SIDE / 2, end = SHEET_SIDE)) { page() }
            }
        }
    }
}

/**
 * The view behind My book's, Settings' and every other page's sheet on a tablet's one map (#151, #309): where you
 * collected (My book upright = layout A). A tap on a pin opens its place when [interactive] (My book).
 */
@Composable
fun collectedView(vm: MainViewModel, nav: NavHostController, interactive: Boolean, cover: SheetCover? = null): MapSpec {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val pins = remember(rows) { rows.filter { it.collected }.mapNotNull { it.toPin() } }
    // [cover]: what the page's sheet covers once settled (#309), so the camera keeps pins clear of it as Nearby's does
    return MapSpec(
        "collected", pins, interactive = interactive, onPinTap = { if (interactive) nav.openItem(it) }, fitAllPins = true,
        bottomInset = cover?.bottom ?: 0.dp, sideInset = cover?.side ?: 0.dp, sideLeft = cover?.sideLeft ?: false,
    )
}

/**
 * A page in a tablet sheet (#302), over [backdrop]. Upright: between the islands, only as tall as the page (up to 90 %),
 * as WidePanes. Sideways, [side]: where Nearby's sheet sits, on the hand's side at full height (a page laid out like a
 * phone's, so the map stays beside it); otherwise between the islands nearly to the top (a photo, long lines). Dragged
 * by its handle like Nearby's (#309); [stowable] false (a scan's result, over a dim) keeps it where it is.
 */
@Composable
fun WidePageSheet(
    wide: Wide, side: Boolean, backdrop: @Composable () -> Unit = {}, stowable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hand = Handedness.hand(LocalContext.current)
    if (stowable) {
        var stop by rememberPageStop()
        val publish = rememberCoverPublisher()
        val density = androidx.compose.ui.platform.LocalDensity.current
        Box(Modifier.fillMaxSize()) {
            backdrop()
            WideDragSheet(
                wide, hand, side, stop, onStop = { stop = it }, canStow = true,
                showLabel = stringResource(R.string.wide_sheet_show_page), keepContent = true,
                onSettled = { px -> publish(WideLayout.pageCover(wide.portrait, side, stop, with(density) { px.toDp() }, WideLayout.sheetOnLeft(hand), wide.panel, wide.docked)) },
                content = content,
            )
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        backdrop()
        val place = when {
            // One-handed (#306): every page beside the island, a panel wide, a photo or long lines too
            wide.oneHanded -> oneHandPlace(wide)
            wide.portrait -> Modifier.align(Alignment.BottomCenter).padding(horizontal = CORNER_W).fillMaxWidth()
                .heightIn(max = maxHeight * 0.9f).wrapContentHeight(Alignment.Bottom)
            // Nearby's sheet at full height: 72 dp below the top (docked, just under the status bar)
            side -> sidePlace(wide, hand).padding(top = sideSheetTop(wide, side)).fillMaxHeight()
            else -> Modifier.align(Alignment.BottomCenter).padding(start = CORNER_W, end = CORNER_W, top = PAGE_TOP).fillMaxSize()
        }
        SheetSurface(place) {
            Column(dockRail(wide, hand, side)) {
                SheetGrip()
                content()
            }
        }
    }
}

/**
 * A scan's result on a tablet (#302): in the sheet where Nearby's sits, over a light dim of the page, instead of a
 * dialog in the middle of the screen. The same title, text and buttons as the phone's dialog; Back or a tap on the dim
 * calls [onDismiss], which asks before the scan is thrown away.
 */
@Composable
fun ScanReviewSheet(
    wide: Wide, onDismiss: () -> Unit,
    title: @Composable () -> Unit, text: @Composable () -> Unit, confirm: @Composable () -> Unit, dismiss: @Composable () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    WidePageSheet(
        wide, side = true, stowable = false,
        backdrop = {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            )
        },
    ) {
        Box(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) { ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() } }
        // Sideways the sheet is full height, so the buttons sit at its foot; upright it is only as tall as the result
        Column(Modifier.weight(1f, fill = !wide.portrait).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            dismiss()
            confirm()
        }
    }
}

/** A title row in a tablet sheet: an optional back arrow, then the title (as the place page's row in Nearby's sheet). */
@Composable
fun WideSheetTitle(title: String, onBack: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = if (onBack != null) 4.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * What's new on a tablet (#151, option B): in a sheet where Nearby's sheet sits, like a place, with a back arrow and the
 * map still in view; sideways on the hand's side at full height, upright between the islands and only as tall as the
 * notes. Back and the arrow close it, and so does going to another page. Version chips at the bottom show earlier releases.
 */
@Composable
fun WideWhatsNewSheet(wide: Wide, onClose: () -> Unit, onMore: () -> Unit) {
    val hand = Handedness.hand(LocalContext.current)
    BackHandler(onBack = onClose)
    // Dragged by its handle like every sheet (#309); Back on it stowed brings it back first
    var stop by rememberPageStop()
    // Version chips at the top: the recent three, each showing only its own notes, then More for the changelog
    // page (owner, 2026-12-01)
    var picked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    WideDragSheet(
        wide, hand, side = true, stop, onStop = { stop = it }, canStow = true,
        showLabel = stringResource(R.string.wide_sheet_show_page), keepContent = true,
    ) {
        WideSheetTitle(whatsNewTitle(), onBack = onClose)
        WhatsNewChips(picked, { picked = it }, onMore, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        WhatsNewReleases(picked, Modifier.weight(1f, fill = false))
    }
}


/**
 * One-handed mode (#306): a page's sheet beside the island on the hand's side, a panel wide. Upright only as tall as
 * the page (up to 90 %), as without it; sideways full height, below the gap Nearby's sheet keeps at the top.
 */
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.oneHandPlace(wide: Wide): Modifier =
    if (wide.portrait) oneHandSheet(wide).heightIn(max = maxHeight * 0.9f).wrapContentHeight(Alignment.Bottom)
    else oneHandSheet(wide).padding(top = 72.dp).fillMaxHeight()

/** A tablet sheet's rounded top. */
private val SHEET_SHAPE = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * The tablet's one sheet (#309): where each page's sheet is, by back stack entry, so a single surface drawn behind the
 * pages ([WideSheetHost]) stays put while they change and only moves or resizes to the next page's sheet.
 */
class WideSheetBoard {
    /** The host's own place, which the pages' sheets are measured against. */
    internal var host: androidx.compose.ui.layout.LayoutCoordinates? = null
    internal val frames = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>()
    /** The surface's place while it glides to another page's sheet, else null; read while drawing. */
    internal var glide: () -> androidx.compose.ui.geometry.Rect? = { null }
    /** What each page's sheet covers of the map once settled, by back stack entry, for the one map's framing. */
    val covers = androidx.compose.runtime.mutableStateMapOf<String, SheetCover>()
    /** Counts taps on the island of the page already shown; a page stowed to its handle comes back up on one. */
    val raise = androidx.compose.runtime.mutableIntStateOf(0)
}

/** Set by App on a tablet only; null on phones (no sheets) and outside the pages (a scan's result, What's new). */
val LocalWideSheet = androidx.compose.runtime.staticCompositionLocalOf<WideSheetBoard?> { null }

/**
 * A tablet sheet's surface. On a page in the app's NavHost it is the one sheet behind the pages ([WideSheetHost]): this
 * draws only the content, clipped to the sheet's shape, and tells the host where the sheet is. Elsewhere (over the
 * pages) a sheet of its own as before.
 */
@Composable
fun SheetSurface(modifier: Modifier, content: @Composable () -> Unit) {
    val board = LocalWideSheet.current
    val id = (androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current as? androidx.navigation.NavBackStackEntry)?.id
    if (board == null || id == null) {
        Surface(modifier, shape = SHEET_SHAPE, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) { content() }
        return
    }
    androidx.compose.runtime.DisposableEffect(board, id) { onDispose { board.frames.remove(id) } }
    // This sheet's place in the host, for clipping to the one sheet while it glides here
    val own = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(
        modifier
            .onGloballyPositioned { c ->
                board.host?.takeIf { it.isAttached }?.let { h -> h.localBoundingBoxOf(c, clipBounds = false).also { own[0] = it; board.frames[id] = it } }
            }
            .drawWithContent {
                val g = board.glide()
                if (g == null) drawContent()
                else clipRect(g.left - own[0].left, g.top - own[0].top, g.right - own[0].left, g.bottom - own[0].top) { this@drawWithContent.drawContent() }
            }
            .clip(SHEET_SHAPE)
            .semantics(mergeDescendants = false) { isTraversalGroup = true },
        propagateMinConstraints = true,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) { content() }
    }
}

/**
 * The one sheet behind a tablet's pages (#309): drawn where the page on top ([entryId]) has its sheet. Within a page it
 * follows the sheet at once (Nearby's drag); to another page's sheet it moves and resizes in a short glide, so the
 * surface is never rebuilt. Hidden on a page with no sheet ([show], a full map).
 */
@Composable
fun WideSheetHost(board: WideSheetBoard, entryId: String?, show: Boolean) {
    val target = entryId?.let { board.frames[it] }
    val rect = remember { androidx.compose.animation.core.Animatable(androidx.compose.ui.geometry.Rect.Zero, androidx.compose.ui.geometry.Rect.VectorConverter) }
    var shownFor by remember { mutableStateOf<String?>(null) }
    var movedAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var drawn by remember { mutableStateOf(false) }
    LaunchedEffect(target, entryId) {
        val t = target ?: return@LaunchedEffect
        val now = android.os.SystemClock.uptimeMillis()
        val first = !drawn
        val newPage = entryId != shownFor
        shownFor = entryId
        drawn = true
        if (newPage && !first) movedAt = now
        when {
            first -> rect.snapTo(t)
            newPage -> rect.animateTo(t, androidx.compose.animation.core.tween(SHEET_MOVE_MS))
            // The new page's sheet still settling (its content measured late): keep gliding to where it ends up
            now - movedAt < SHEET_MOVE_MS -> rect.animateTo(t, androidx.compose.animation.core.tween((SHEET_MOVE_MS - (now - movedAt)).toInt().coerceAtLeast(60)))
            else -> rect.snapTo(t)
        }
    }
    // While it glides to a new page's sheet, that page's content shows only inside it, never over the bare map
    board.glide = if (show && drawn) { { if (rect.isRunning) rect.value else null } } else { { null } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize().onGloballyPositioned { board.host = it }) {
        val r = rect.value
        if (show && drawn && r.width > 0f && r.height > 0f) Surface(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() }),
            shape = SHEET_SHAPE, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface,
        ) {}
    }
}

private const val SHEET_MOVE_MS = 250
