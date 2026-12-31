package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Tablets (#151, owner decisions 2026-11-30, mockup tablet-nearby-2): the bottom bar becomes two islands in the bottom
 * corners, like a game controller, and Nearby's list becomes a sheet beside them over a full-window map.
 */
object WideLayout {
    /** Smallest width of a tablet: below it is a phone, which keeps the phone layout in any orientation. */
    const val TABLET_SW_DP = 600
    /** Narrowest window that takes the wide layout (a tablet held upright is 600 dp and more). */
    const val MIN_WIDTH_DP = 600

    /**
     * The one gate. Wide is an expanded window (840 dp and more) or a tablet held upright (600 dp and more), but only
     * on a tablet: a large phone held sideways is over 840 dp wide too, and phones must keep the phone layout.
     */
    fun isWide(widthDp: Int, smallestWidthDp: Int): Boolean = smallestWidthDp >= TABLET_SW_DP && widthDp >= MIN_WIDTH_DP

    /** Nearby's sheet sits on the side of the hand: right-handed on the right (the default). */
    fun sheetOnLeft(hand: Hand): Boolean = hand == Hand.LEFT

    /**
     * My location stays on the Settings island's side, the right, whichever side is picked and either way up (owner,
     * 2026-12-01: the side setting barely showed in the regular layout; it now only moves the panel). One-handed mode
     * puts My location in its one island instead.
     */
    @Suppress("UNUSED_PARAMETER")
    fun locationOnLeft(hand: Hand, portrait: Boolean): Boolean = false

    /** The sheet's width for tile sizes: a fixed panel in landscape, the room between the islands upright. */
    fun sheetWidthDp(screenWidthDp: Int, portrait: Boolean): Int =
        if (portrait) (screenWidthDp - 2 * CORNER_W_DP).coerceAtLeast(0) else PANEL_W_DP

    /** Where a let-go sheet settles: the nearest of its stops ([canStow] false leaves out the handle-only stop). */
    fun nearestStop(heightPx: Float, peekPx: Float, halfPx: Float, fullPx: Float, canStow: Boolean = true): SheetStop =
        listOfNotNull(SheetStop.STOWED.takeIf { canStow }?.let { it to peekPx }, SheetStop.HALF to halfPx, SheetStop.FULL to fullPx)
            .minBy { abs(it.second - heightPx) }.first

    /**
     * What Back does on a tablet's Nearby, one step at a time (#151, #288): close a pin's card, leave the place back
     * to the list, clear the search, lower a full sheet to half; null leaves it to the app (the onboarding has its own).
     */
    fun backStep(pinOpen: Boolean, placeOpen: Boolean, searching: Boolean, full: Boolean, inOnboarding: Boolean): WideBack? = when {
        inOnboarding -> null
        pinOpen -> WideBack.PIN
        placeOpen -> WideBack.PLACE
        searching -> WideBack.SEARCH
        full -> WideBack.LOWER
        else -> null
    }

    /** The sheet's height while a place shows in it (#151, option A): at least half; a full sheet stays full. */
    // Sideways the map is beside the sheet, so a place takes the full height (owner, #151). Upright the sheet comes
    // halfway and the map keeps the rest (owner, 2026-12-01: "otherwise what's the point of having a map?"); a
    // sheet already full stays full
    fun placeStop(current: SheetStop, portrait: Boolean): SheetStop =
        if (!portrait || current == SheetStop.FULL) SheetStop.FULL else SheetStop.HALF

    /**
     * My book and Settings on a tablet (#151, owner 2026-11-30): which page shows beside the list. Sideways the list and
     * a page are both on screen, so it is the one chosen (while it still exists), else the first; upright a page shows
     * only once one is chosen, in place of the list.
     */
    fun <T> paneDetail(chosen: T?, pages: List<T>, portrait: Boolean): T? =
        chosen?.takeIf { it in pages } ?: if (portrait) null else pages.firstOrNull()

    /**
     * Whether Back steps back inside My book or Settings, one level at a time (#288): upright, out of any open page;
     * sideways only out of an inner page, since the list is already on screen beside the page. Otherwise Back leaves.
     */
    fun paneBackInside(portrait: Boolean, pageOpen: Boolean, innerPage: Boolean): Boolean = if (portrait) pageOpen else innerPage

    /**
     * What Back does in Collection check on a tablet (#151, #288), one level at a time. Upright as on a phone: the deck
     * back to its prefectures, the prefectures back to the categories, then leave. Sideways the deck is already beside
     * the prefectures, so Back goes from the prefectures to the categories, then leaves.
     */
    fun checkBack(portrait: Boolean, categoryOpen: Boolean, prefectureOpen: Boolean): CheckBack = when {
        portrait && prefectureOpen -> CheckBack.PREFECTURES
        categoryOpen -> CheckBack.CATEGORIES
        else -> CheckBack.LEAVE
    }

    /**
     * Where every page's sheet opens on a tablet (#309, owner 2026-12-01): full, which upright is still only as tall as
     * the page (up to 90 %). So a page opens at the height it had before it could be dragged: a short page as tall as
     * its content, a long one at full; sideways at full height, as before.
     */
    val PAGE_OPEN_STOP = SheetStop.FULL

    /**
     * What Back does to a page's sheet before the page gets it (#309): a sheet stowed to its handle comes back first, to
     * full, where a page lives (owner, 2026-12-01: My book and Settings snap back to full). A half or full sheet leaves
     * Back to the page (it opens at full, so lowering it would cost a second Back everywhere).
     */
    fun pageBackStep(stop: SheetStop, open: SheetStop = PAGE_OPEN_STOP): SheetStop? = if (stop == SheetStop.STOWED) open else null

    /** A page's stop when you come back to it from another page (owner, 2026-12-01): a stowed sheet is full again. */
    fun pageReturnStop(stop: SheetStop, open: SheetStop = PAGE_OPEN_STOP): SheetStop = if (stop == SheetStop.STOWED) open else stop

    /**
     * Where a page opens: full, except in one-handed mode sideways, where full height works against reaching it, so half,
     * as Nearby's panel does there (owner, 2026-12-02, #306 option B).
     */
    fun pageOpenStop(oneHanded: Boolean, portrait: Boolean): SheetStop = if (oneHanded && !portrait) SheetStop.HALF else PAGE_OPEN_STOP

    /**
     * What a page's sheet covers of the map behind it, once settled (#309), for framing pins clear of it. Upright: its
     * height as drawn, from the bottom. Sideways, a sheet on the hand's side ([side]) covers that side as Nearby's does,
     * nothing once stowed; a sheet between the islands covers nearly all of the map, so it asks for nothing (a fit into
     * the strip above it would not fit at all).
     */
    fun pageCover(portrait: Boolean, side: Boolean, stop: SheetStop, shown: Dp, sideLeft: Boolean): SheetCover = when {
        portrait -> SheetCover(bottom = shown, side = 0.dp, sideLeft = sideLeft)
        side && stop != SheetStop.STOWED -> SheetCover(bottom = 0.dp, side = CORNER_W + PANEL_W, sideLeft = sideLeft)
        else -> SheetCover(bottom = 0.dp, side = 0.dp, sideLeft = sideLeft)
    }

    /**
     * The large-screen layout (corner islands, sheets, one-handed mode). Off in 0.8.0, which finishes the phone app:
     * tablets and foldables get the phone layout. On again in 0.8.1, the large-screen release (owner, 2026-12-01).
     */
    const val LARGE_SCREENS = true

    const val CORNER_W_DP = 104
    const val PANEL_W_DP = 420
    /** A sheet pulled down to its handle; its half and full heights upright, as parts of the window's height. */
    const val PEEK_DP = 36
    const val HALF = 0.45f
    const val FULL_UPRIGHT = 0.9f
    /** Sideways, the gap above a full sheet on the hand's side (Nearby's) and above one between the islands. */
    const val SIDE_TOP_DP = 72
    const val PAGE_TOP_DP = 64

    /** Where the + card sits above the left island (#302): its height, or a height that clears it until measured. */
    fun plusCardBottomDp(islandDp: Float): Float = if (islandDp > 0f) islandDp else 200f
}

/** A button on the one-handed island (#306). */
enum class IslandButton { PLUS, SEARCH, BOOK, LOCATION, NEARBY, SETTINGS }

/**
 * One-handed mode on a tablet (#306, owner picks 2026-12-01, mockup one-handed-2): the two corner islands become one
 * tall island in the bottom corner on the hand's side, and the sheet sits beside it at panel width, so the map stays in
 * view on the open side (and above the sheet upright).
 */
object OneHanded {
    /** The least map left beside the sheet on a narrow window. */
    const val MIN_MAP_DP = 64

    /**
     * The island's buttons, top to bottom: + at the top, Settings at the bottom. The same order for either hand: a
     * left-handed island is the right-handed one moved to the other corner, not turned over.
     */
    @Suppress("UNUSED_PARAMETER")
    fun islandOrder(hand: Hand): List<IslandButton> = listOf(
        IslandButton.PLUS, IslandButton.SEARCH, IslandButton.BOOK, IslandButton.LOCATION, IslandButton.NEARBY, IslandButton.SETTINGS,
    )

    /** The sheet's width: the usual panel, narrower only where the window would leave less than [MIN_MAP_DP] of map. */
    fun sheetWidthDp(screenWidthDp: Int): Int =
        minOf(WideLayout.PANEL_W_DP, screenWidthDp - WideLayout.CORNER_W_DP - MIN_MAP_DP).coerceAtLeast(0)

    /** The sheet's left and right edges, in dp from the window's left: right beside the island on the hand's side. */
    fun sheetSpanDp(hand: Hand, screenWidthDp: Int): Pair<Int, Int> {
        val w = sheetWidthDp(screenWidthDp)
        return if (hand == Hand.LEFT) WideLayout.CORNER_W_DP to WideLayout.CORNER_W_DP + w
        else (screenWidthDp - WideLayout.CORNER_W_DP - w) to (screenWidthDp - WideLayout.CORNER_W_DP)
    }

    /** Search on the island raises the sheet to at least half (owner, option C): a sheet down to its handle comes up. */
    fun raiseForSearch(stop: SheetStop): SheetStop = if (stop == SheetStop.STOWED) SheetStop.HALF else stop

    /**
     * Whether the sheet shows its search bar. Upright the island's Search opens it ([opened]) and it stays while
     * something is typed; sideways it stays at the top of the sheet, as without one-handed mode.
     */
    fun sheetSearchShown(portrait: Boolean, opened: Boolean, query: String): Boolean = !portrait || opened || query.isNotEmpty()

    /**
     * What the sheet and island cover of the map, for the camera: (from the bottom, from the hand's side), in dp.
     * Sideways the sheet is full height, so the open side is the map. Upright the free map is an L: the strip above the
     * sheet or the strip beside it, whichever is bigger, so pins centre in the larger part (above a half sheet, beside a
     * full one). A sheet down to its handle covers only that.
     */
    fun mapCoverDp(portrait: Boolean, stop: SheetStop, screenWidthDp: Int, screenHeightDp: Int): Pair<Float, Float> {
        val side = (WideLayout.CORNER_W_DP + sheetWidthDp(screenWidthDp)).toFloat()
        if (!portrait) return 0f to side
        val sheetH = when (stop) {
            SheetStop.STOWED -> return WideLayout.PEEK_DP.toFloat() to 0f
            SheetStop.HALF -> screenHeightDp * WideLayout.HALF
            SheetStop.FULL -> screenHeightDp * WideLayout.FULL_UPRIGHT
        }
        val above = screenWidthDp * (screenHeightDp - sheetH)
        val beside = (screenWidthDp - side) * screenHeightDp
        return if (above >= beside) sheetH to 0f else 0f to side
    }
}

/**
 * How a page shows on a tablet (#302): every page sits between the corner islands, none full screen or in a narrow
 * column. [OWN]: the page draws its own sheet (Settings, Trip, Trip report, Collection check). [SIDE]: a sheet where
 * Nearby's sits, on the hand's side, for pages laid out like a phone's. [WIDE]: a sheet between the islands, for a
 * photo or long lines. [MAP]: a map that fills the window under the islands.
 */
enum class RouteSheet { OWN, SIDE, WIDE, MAP }

/** The app's routes as the back stack names them (patterns, not filled in), and how each shows on a tablet. */
object WideRoutes {
    const val NEARBY = "nearby"
    const val BOOK = "book"
    const val MORE = "more"
    const val TRIP = "trip"
    const val CHECK = "check"
    const val TRIP_REPORT = "trip-report?day={day}"
    const val PLACE = "place/{id}?open={open}"
    /** One collectible's own page (item pages, 0.8.5): a stamp, an Ekitag, a card, opened by itself. */
    const val ITEM = "item/{id}"
    const val LINE = "line/{id}"
    const val MAP = "map/{section}?category={category}"
    const val CATEGORY = "category/{key}"
    /** A group of categories on My book (Stamps, Cards, Digital, Your own; 2026-12-22). */
    const val SHELF = "shelf/{key}"
    const val GROUP = "group/{category}/{group}"
    const val SHARE = "share"
    const val LOGS = "logs"
    const val STAMPS = "stamps"
    const val STAMPS_MATCH = "stamps-match"
    const val NEW = "new"
    const val NEW_FOR_NOTEBOOK = "new-for-notebook"
    const val ADD_PHOTOS = "add-photos"
    const val TIMELINE = "timeline"
    const val TRIP_CHECK = "trip-check"
    /** Unclassified finds, from My book (2026-12-22). */
    const val UNCLASSIFIED = "unclassified"

    /** The sheet a route takes on a tablet; null for the two tabs (Nearby and My book, under the islands anyway). */
    fun sheetOf(route: String?): RouteSheet? = when (route) {
        MORE, TRIP, CHECK, TRIP_REPORT -> RouteSheet.OWN
        PLACE, ITEM, NEW, NEW_FOR_NOTEBOOK, ADD_PHOTOS, SHARE, STAMPS_MATCH, TIMELINE, TRIP_CHECK, UNCLASSIFIED, LINE, SHELF, CATEGORY, GROUP -> RouteSheet.SIDE
        STAMPS, LOGS -> RouteSheet.WIDE
        MAP -> RouteSheet.MAP
        else -> null
    }
}

/** One step of Back on a tablet's Nearby ([WideLayout.backStep]). */
enum class WideBack { PIN, PLACE, SEARCH, LOWER }

/** One step of Back in Collection check on a tablet ([WideLayout.checkBack]): to the prefectures, to the categories, or out. */
enum class CheckBack { PREFECTURES, CATEGORIES, LEAVE }

/** Width of each bottom-corner island column, and the side sheet's width (from the approved mockup). */
val CORNER_W = WideLayout.CORNER_W_DP.dp
val PANEL_W = WideLayout.PANEL_W_DP.dp
/** What is left of a sheet pulled down: its handle. */
val PEEK = WideLayout.PEEK_DP.dp

/** The sheet's resting heights: pulled down to its handle, half, or full. */
enum class SheetStop { STOWED, HALF, FULL }

/** What a page's sheet covers of the map: from the bottom (upright) or on one side (sideways), in [WideLayout.pageCover]. */
@Immutable
data class SheetCover(val bottom: Dp, val side: Dp, val sideLeft: Boolean)

/** Which hand holds the tablet's controls (Settings › Appearance). */
enum class Hand { LEFT, RIGHT }

/**
 * A wide window: whether it is upright, and whether one-handed mode is on (#306) and for which hand.
 * [singlePane]: My book, Settings, Trip, Trip report and Collection check show one pane at a time, as upright; in
 * one-handed mode they do sideways too, since the sheet is a panel wide.
 */
@Immutable
data class Wide(val portrait: Boolean, val oneHanded: Boolean = false, val hand: Hand = Hand.RIGHT) {
    val singlePane: Boolean get() = portrait || oneHanded
}

/** The wide layout for this window, or null on phones (and narrow windows): the one check every wide path uses. */
@Composable
fun rememberWideLayout(): Wide? {
    val c = LocalConfiguration.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Read here, outside remember, so a change in Settings shows at once
    val oneHanded = OneHandedMode.on(ctx)
    val hand = Handedness.hand(ctx)
    return remember(c.screenWidthDp, c.screenHeightDp, c.smallestScreenWidthDp, oneHanded, hand) {
        if (WideLayout.LARGE_SCREENS && WideLayout.isWide(c.screenWidthDp, c.smallestScreenWidthDp)) Wide(portrait = c.screenHeightDp > c.screenWidthDp, oneHanded = oneHanded, hand = hand) else null
    }
}

/** Left- or right-handed, kept between opens; held in state so a change shows at once. */
object Handedness {
    private const val PREFS = "look"
    private const val KEY = "hand"
    private val state = mutableStateOf<Hand?>(null)

    fun hand(context: Context): Hand = state.value
        ?: runCatching { Hand.valueOf(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, Hand.RIGHT.name)!!) }
            .getOrDefault(Hand.RIGHT).also { state.value = it }

    fun set(context: Context, hand: Hand) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, hand.name).apply()
        state.value = hand
    }
}

/** One-handed mode on a tablet (#306), off by default; kept between opens and held in state like [Handedness]. */
object OneHandedMode {
    private const val PREFS = "look"
    private const val KEY = "one_handed"
    private val state = mutableStateOf<Boolean?>(null)

    fun on(context: Context): Boolean = state.value
        ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false).also { state.value = it }

    fun set(context: Context, on: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
        state.value = on
    }
}

/** The islands' measured heights, so My location can sit just above one upright. */
object Islands {
    val leftPx = mutableIntStateOf(0)
    val rightPx = mutableIntStateOf(0)
}

/**
 * The two corner islands in place of the bottom bar: bottom left + above Nearby, bottom right Settings above My book.
 * The same actions as the bar's buttons, holds and TalkBack actions included.
 */
@Composable
fun BoxScope.CornerIslands(
    nearbySelected: Boolean, bookSelected: Boolean,
    onNearby: () -> Unit, onNearbyHold: () -> Unit, nearbyActions: List<HoldAction>,
    onPlus: () -> Unit, onPlusHold: () -> Unit,
    onSettings: () -> Unit,
    onBook: () -> Unit, onBookHold: () -> Unit, bookActions: List<HoldAction>,
    settingsSelected: Boolean = false,
    /** One-handed mode (#306): one tall island on [Wide.hand]'s side, with Search and My location in it too. */
    wide: Wide? = null, onSearch: () -> Unit = {}, onLocate: () -> Unit = {},
) {
    if (wide?.oneHanded == true) {
        val left = wide.hand == Hand.LEFT
        CornerPad(
            Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)
                .onSizeChanged { (if (left) Islands.leftPx else Islands.rightPx).intValue = it.height },
        ) {
            OneHanded.islandOrder(wide.hand).forEach { b ->
                when (b) {
                    // + keeps its tap and hold; a little room under it, as in the mockup
                    IslandButton.PLUS -> Box(Modifier.padding(bottom = 4.dp)) {
                        IslandPlus(
                            label = stringResource(R.string.a11y_plus_card), onClick = onPlus,
                            onHold = onPlusHold, holdLabel = stringResource(R.string.bar_action_scan),
                        )
                    }
                    IslandButton.SEARCH -> IslandItem(false, ImageVector.vectorResource(R.drawable.ic_search), stringResource(R.string.bar_action_search), onSearch, square = true)
                    IslandButton.BOOK -> IslandItem(bookSelected, Icons.AutoMirrored.Filled.List, stringResource(R.string.nav_book), onBook, onBookHold, bookActions, tour = TourStep.BOOK, tip = TipId.BOOK_HOLD, square = true)
                    IslandButton.LOCATION -> IslandItem(false, ImageVector.vectorResource(R.drawable.ic_my_location), stringResource(R.string.nearby_recenter), onLocate, square = true)
                    IslandButton.NEARBY -> IslandItem(nearbySelected, Icons.Filled.Place, stringResource(R.string.nav_nearby), onNearby, onNearbyHold, nearbyActions, square = true)
                    IslandButton.SETTINGS -> IslandItem(settingsSelected, Icons.Filled.Settings, stringResource(R.string.bar_action_settings), onSettings, square = true)
                }
            }
        }
        return
    }
    CornerPad(Modifier.align(Alignment.BottomStart).onSizeChanged { Islands.leftPx.intValue = it.height }) {
        IslandPlus(
            label = stringResource(R.string.a11y_plus_card), onClick = onPlus,
            onHold = onPlusHold, holdLabel = stringResource(R.string.bar_action_scan),
        )
        IslandItem(nearbySelected, Icons.Filled.Place, stringResource(R.string.nav_nearby), onNearby, onNearbyHold, nearbyActions)
    }
    CornerPad(Modifier.align(Alignment.BottomEnd).onSizeChanged { Islands.rightPx.intValue = it.height }) {
        IslandItem(settingsSelected, Icons.Filled.Settings, stringResource(R.string.bar_action_settings), onSettings)
        IslandItem(bookSelected, Icons.AutoMirrored.Filled.List, stringResource(R.string.nav_book), onBook, onBookHold, bookActions, tour = TourStep.BOOK, tip = TipId.BOOK_HOLD)
    }
}

/** A corner's controls on a rounded backing, so they read over the map. */
@Composable
private fun CornerPad(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier.padding(8.dp).width(CORNER_W - 16.dp), shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

/** An island button: the bar button's pill and label, in a column (see BarItem). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IslandItem(
    selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit,
    onHold: (() -> Unit)? = null, actions: List<HoldAction> = emptyList(), tour: TourStep? = null, tip: String? = null,
    /** One-handed island (#306): the tap's ripple fills the whole button as a rounded square, not only the pill. */
    square: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val tick = rememberTick()
    val pill by animateColorAsState(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0f), label = "pill")
    val ink = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val source = remember { MutableInteractionSource() }
    Column(
        (if (square) Modifier.padding(horizontal = 6.dp) else Modifier).fillMaxWidth().heightIn(min = 64.dp)
            .then(if (tour != null) Modifier.tourTarget(tour) else Modifier)
            .then(if (square) Modifier.clip(RoundedCornerShape(16.dp)).indication(source, ripple()) else Modifier)
            .combinedClickable(
                interactionSource = source, indication = null, role = Role.Tab,
                onClick = { tick(); onClick() },
                onLongClick = onHold?.let { h -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); h() } },
            )
            .semantics {
                this.selected = selected
                if (actions.isNotEmpty()) customActions = actions.map { a -> CustomAccessibilityAction(a.label) { a.run(); true } }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            // The tip about holding My book points at this pill (#315)
            Modifier.size(64.dp, 32.dp).then(if (tip != null) Modifier.tipAnchor(tip) else Modifier)
                .clip(RoundedCornerShape(16.dp)).background(pill).then(if (square) Modifier else Modifier.indication(source, ripple())),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = ink) }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
    }
}

/** The round + on the left island: a tap opens the card, a hold opens Scan (see PlusItem). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IslandPlus(label: String, onClick: () -> Unit, onHold: () -> Unit, holdLabel: String) {
    val haptic = LocalHapticFeedback.current
    val tick = rememberTick()
    Box(
        Modifier.tourTarget(TourStep.PLUS).size(56.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            .combinedClickable(
                role = Role.Button, onClickLabel = label,
                onClick = { tick(); onClick() },
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onHold() },
                onLongClickLabel = holdLabel,
            )
            .semantics { customActions = listOf(CustomAccessibilityAction(holdLabel) { onHold(); true }) },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.Add, contentDescription = label, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp)) }
}

/**
 * Nearby's sheet on a wide window. Landscape: a panel beside the island on the hand's side. Upright: between the two
 * islands, only as tall as its content. Dragged by its handle between the handle alone, half and full; [stop] is kept
 * by the caller (saved, so it survives a turn of the tablet).
 */
@Composable
fun WideNearbySheet(
    wide: Wide, hand: Hand, stop: SheetStop, onStop: (SheetStop) -> Unit, canStow: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) = WideDragSheet(wide, hand, side = true, stop, onStop, canStow, showLabel = stringResource(R.string.wide_sheet_show), content = content)

/**
 * A tablet sheet you drag by its handle (#151, #309): Nearby's, and every page's since the owner asked for them all to
 * stow (2026-12-01). Upright: between the islands, only as tall as its content up to the stop's height. Sideways: on the
 * hand's side ([side], Nearby's panel) or between the islands, at the stop's height. Stops: the handle alone, half,
 * full; let go and it settles at the nearest; a tap on a stowed handle brings it back to half. [keepContent]: the
 * content stays composed while stowed (pages: a draft and its "Discard changes?" guard must outlive a stow), only
 * squeezed out of sight under the handle. [onSettled]: the sheet's drawn height once it stops moving, in px.
 */
@Composable
fun WideDragSheet(
    wide: Wide, hand: Hand, side: Boolean, stop: SheetStop, onStop: (SheetStop) -> Unit, canStow: Boolean,
    showLabel: String, keepContent: Boolean = false, onSettled: (Int) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // imePadding: with the keyboard up, the sheet's stops are measured over the room above it, so the search field and
    // its results sit on the keyboard instead of behind it (owner, 2026-12-01, portrait search)
    // Less the navigation bar the sheet already keeps clear of, so it sits on the keyboard with no gap
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.ime.exclude(androidx.compose.foundation.layout.WindowInsets.navigationBars))) {
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val peekPx = with(density) { PEEK.toPx() }
        val halfPx = with(density) { (maxHeight * WideLayout.HALF).toPx() }
        val top = (if (side) WideLayout.SIDE_TOP_DP else WideLayout.PAGE_TOP_DP).dp
        val fullPx = with(density) { (if (wide.portrait) maxHeight * WideLayout.FULL_UPRIGHT else maxHeight - top).toPx() }
        fun px(s: SheetStop) = when (s) { SheetStop.STOWED -> peekPx; SheetStop.HALF -> halfPx; SheetStop.FULL -> fullPx }
        val sheetH = remember { Animatable(px(stop)) }
        // A new stop, or a new window size (turned, resized): settle at that stop's height
        LaunchedEffect(stop, peekPx, halfPx, fullPx) { sheetH.animateTo(px(stop), spring(stiffness = 500f)) }
        var shownPx by remember { mutableIntStateOf(0) }
        var dragging by remember { mutableStateOf(false) }
        // Once it has stopped moving (not on every frame of a drag), so a map framed above it is not re-framed each frame
        val settled by androidx.compose.runtime.rememberUpdatedState(onSettled)
        LaunchedEffect(shownPx, dragging, sheetH.isRunning) { if (!dragging && !sheetH.isRunning && shownPx > 0) settled(shownPx) }
        val stowed = stop == SheetStop.STOWED && sheetH.value <= peekPx + 1f
        val heightDp = with(density) { sheetH.value.toDp() }
        val place = when {
            // One-handed (#306): beside the one island on the hand's side, a panel wide; upright as tall as its stop
            wide.oneHanded -> if (wide.portrait) oneHandSheet(wide).heightIn(max = heightDp).wrapContentHeight(Alignment.Bottom)
                else oneHandSheet(wide).height(heightDp)
            wide.portrait -> Modifier.align(Alignment.BottomCenter).padding(horizontal = CORNER_W).fillMaxWidth()
                .heightIn(max = heightDp).wrapContentHeight(Alignment.Bottom)
            side -> {
                val left = WideLayout.sheetOnLeft(hand)
                Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(start = if (left) CORNER_W else 0.dp, end = if (left) 0.dp else CORNER_W)
                    .width(PANEL_W).height(heightDp)
            }
            else -> Modifier.align(Alignment.BottomCenter).padding(horizontal = CORNER_W).fillMaxWidth().height(heightDp)
        }
        val handleLabel = stringResource(R.string.wide_sheet_handle)
        fun settle() {
            dragging = false
            val s = WideLayout.nearestStop(sheetH.value, peekPx, halfPx, fullPx, canStow)
            onStop(s)
            scope.launch { sheetH.animateTo(px(s), spring(stiffness = 500f)) }
        }
        // The app's one sheet (#309): the same surface as My book's and Settings', so a change of tab keeps it
        SheetSurface(place.onSizeChanged { shownPx = it.height }) {
            Column {
                // The handle: drag up or down; let go and it settles at the nearest stop. Upright, a sheet shorter than
                // its stop drags from where it shows
                Box(
                    Modifier.fillMaxWidth().height(PEEK)
                        .pointerInput(canStow, peekPx, halfPx, fullPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragging = true
                                    if (shownPx > 0) scope.launch { sheetH.snapTo(minOf(sheetH.value, shownPx.toFloat()).coerceAtLeast(peekPx)) }
                                },
                                onDragEnd = { settle() },
                                onDragCancel = { settle() },
                            ) { _, dy -> scope.launch { sheetH.snapTo((sheetH.value - dy).coerceIn(if (canStow) peekPx else halfPx, fullPx)) } }
                        }
                        .then(if (stowed) Modifier.clickable(onClickLabel = showLabel) { onStop(SheetStop.HALF) } else Modifier)
                        .semantics { contentDescription = handleLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(32.dp, 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
                }
                // Stowed, kept content has no room left under the handle, so it is neither drawn nor read out
                if (!stowed || keepContent) content()
            }
        }
    }
}

/**
 * My location on a wide window: landscape, beside the island on the other side from the sheet; upright, above the
 * island on the hand's side.
 */
@Composable
fun BoxScope.WideLocationButton(wide: Wide, hand: Hand, onClick: () -> Unit) {
    val left = WideLayout.locationOnLeft(hand, wide.portrait)
    val density = LocalDensity.current
    val islandPx = if (left) Islands.leftPx.intValue else Islands.rightPx.intValue
    val pad = if (wide.portrait) {
        val side = (CORNER_W - 48.dp) / 2
        // Until the island has been measured, a height that clears it
        val above = if (islandPx > 0) with(density) { islandPx.toDp() } + 8.dp else 200.dp
        Modifier.padding(start = if (left) side else 0.dp, end = if (left) 0.dp else side, bottom = above)
    } else {
        Modifier.padding(start = if (left) CORNER_W else 0.dp, end = if (left) 0.dp else CORNER_W, bottom = 16.dp)
    }
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd).then(pad).size(48.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
    ) { Icon(painterResource(R.drawable.ic_my_location), contentDescription = stringResource(R.string.nearby_recenter)) }
}

/**
 * One-handed mode (#306): a sheet's place beside the island on the hand's side, a panel wide
 * ([OneHanded.sheetWidthDp]); the caller adds its height.
 */
fun BoxWithConstraintsScope.oneHandSheet(wide: Wide): Modifier {
    val left = wide.hand == Hand.LEFT
    return Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)
        .padding(start = if (left) CORNER_W else 0.dp, end = if (left) 0.dp else CORNER_W)
        .width(OneHanded.sheetWidthDp(maxWidth.value.toInt()).dp)
}

/**
 * The map's side covered by the sheet in landscape (the sheet and the island beside it), for framing and centring
 * beside it; none upright, or with the sheet pulled down to its handle.
 */
fun wideMapSideInset(wide: Wide, stop: SheetStop): Dp =
    if (wide.portrait || stop == SheetStop.STOWED) 0.dp else CORNER_W + PANEL_W

/** The map's lower part covered by the sheet upright (none beside it in landscape), for framing pins above it. */
fun wideMapInset(wide: Wide, stop: SheetStop, screenHeightDp: Int): Dp = when {
    !wide.portrait -> 0.dp
    stop == SheetStop.STOWED -> PEEK
    stop == SheetStop.FULL -> (screenHeightDp * 0.9f).dp   // the portrait sheet's cap at full height
    else -> (screenHeightDp * 0.45f).dp
}
