package io.github.thisisartman.collectibles.ui

import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The screen a tour step stands on (#236). */
enum class TourScreen { NEARBY, PLACE, BOOK, TRIP, BACKUP, LOOK }

/** The first-run tour's steps (#236), in order, each on a real screen and pointing at a real control. */
enum class TourStep(val screen: TourScreen, val title: Int, val text: Int) {
    NEARBY(TourScreen.NEARBY, R.string.tour_nearby_title, R.string.tour_nearby),
    PLACE(TourScreen.PLACE, R.string.tour_place_title, R.string.tour_place),
    HOLD(TourScreen.NEARBY, R.string.tour_hold_title, R.string.tour_hold),
    PLUS(TourScreen.NEARBY, R.string.tour_plus_title, R.string.tour_plus),
    PHOTO(TourScreen.PLACE, R.string.tour_photo_title, R.string.tour_photo),
    BOOK(TourScreen.BOOK, R.string.tour_book_title, R.string.tour_book),
    TRIP(TourScreen.TRIP, R.string.tour_trip_title, R.string.tour_trip),
    BACKUP(TourScreen.BACKUP, R.string.tour_backup_title, R.string.tour_backup),
    /** Tablets only (#306): the One-handed mode switch in Settings › Appearance. */
    ONE_HANDED(TourScreen.LOOK, R.string.tour_one_handed_title, R.string.tour_one_handed),
}

private fun TourStep.icon(): ImageVector = when (this) {
    TourStep.NEARBY -> Icons.Outlined.LocationOn
    TourStep.PLACE -> Icons.Outlined.Place
    TourStep.HOLD -> Icons.Filled.TouchApp
    TourStep.PLUS -> Icons.Filled.Add
    TourStep.PHOTO -> Icons.Outlined.AddAPhoto
    TourStep.BOOK -> Icons.Outlined.CollectionsBookmark
    TourStep.TRIP -> Icons.Outlined.Route
    TourStep.BACKUP -> Icons.Outlined.Backup
    TourStep.ONE_HANDED -> Icons.Outlined.PanTool
}

/** The tour's moves (#236). Pure, so it is unit tested. -1 is "not running". */
object TourFlow {
    /** Set by the app: a tablet's tour has one more step, One-handed mode (#306). */
    var tablet = false

    /** The steps on a phone, or on a tablet with the One-handed mode step last (after Backups, also in Settings). */
    fun stepsFor(tablet: Boolean): List<TourStep> = if (tablet) TourStep.entries else TourStep.entries - TourStep.ONE_HANDED

    val steps: List<TourStep> get() = stepsFor(tablet)

    /** Next from the last step ends the tour. */
    fun next(index: Int): Int = if (index + 1 >= steps.size) -1 else index + 1

    /** Back from the first step stays on it. */
    fun back(index: Int): Int = (index - 1).coerceAtLeast(0)

    /** System Back (#288): the tour's own Back, and from the first step it ends the tour (-1), as Skip tour does. */
    fun onBack(index: Int): Int = if (index <= 0) -1 else index - 1

    /** Offered once, after the setup, and only while it has never been taken or skipped. */
    fun shouldOffer(done: Boolean, offered: Boolean): Boolean = !done && !offered
}

/** The tour's state: whether it has been seen (taken or skipped), and the step showing now. */
object Tour {
    private const val PREFS = "tour"
    private val doneState = mutableStateOf<Boolean?>(null)
    /** The step showing, -1 when the tour is not running. */
    var index by mutableIntStateOf(-1)
        private set
    /** "Take a quick tour?" is waiting to be asked, after the setup. */
    var offerPending by mutableStateOf(false)
        private set
    /** Each step's control, registered by [tourTarget] while it is on screen. */
    internal val targets = mutableStateMapOf<TourStep, Rect>()
    /** The tiles on screen, for the hold step's preview fan. */
    internal val demoTiles = mutableListOf<DemoTile>()

    /** A step's control in root coordinates, or null when it is not on screen. */
    internal fun target(step: TourStep): Rect? = targets[step]?.takeIf { it.width > 0f && it.height > 0f }
    /** Settings opens on this section for the backup step; read once. */
    var section by mutableStateOf<String?>(null)

    val running: Boolean get() = index >= 0
    val step: TourStep? get() = TourFlow.steps.getOrNull(index)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun done(c: Context): Boolean = doneState.value ?: prefs(c).getBoolean("done", false).also { doneState.value = it }

    private fun markDone(c: Context) { prefs(c).edit().putBoolean("done", true).apply(); doneState.value = true }

    /** The setup has just finished: offer the tour, once. */
    fun offerAfterSetup(c: Context) {
        if (TourFlow.shouldOffer(done(c), prefs(c).getBoolean("offered", false))) {
            prefs(c).edit().putBoolean("offered", true).apply()
            offerPending = true
        }
    }

    fun start() { offerPending = false; index = 0; log("start") }
    fun next(c: Context) { val from = index; index = TourFlow.next(index); log("next $from -> $index"); if (index < 0) markDone(c) }
    fun back() { val from = index; index = TourFlow.back(index); log("back $from -> $index") }

    /** The app's own log (Settings, Help and about, Logs), set by the app; logcat too. */
    var logger: ((String) -> Unit)? = null

    internal fun log(what: String) { android.util.Log.i("Tour", what); logger?.invoke(what) }
    /** Skip tour, from the offer or any step: done, and not offered again. */
    fun skip(c: Context) { log("skip at $index"); offerPending = false; index = -1; markDone(c) }
}

/** A tile the hold step fans out over, without collecting anything. */
internal class DemoTile(val ring: () -> Rect?, val items: List<QuickItem>, val mark: @Composable () -> Unit)

/** Marks the control a tour step points at, while it is on screen. */
fun Modifier.tourTarget(step: TourStep): Modifier = this.composed {
    androidx.compose.runtime.DisposableEffect(step) { onDispose { Tour.targets.remove(step) } }
    // Kept as a rectangle and written on every move, so the spotlight follows the control (the sheet eases up)
    Modifier.onGloballyPositioned { c -> if (c.isAttached) Tour.targets[step] = c.boundsInRoot() }
}

/**
 * The tile the hold step fans out over (#236): one fully on screen below [top], with two or more things if there is
 * one (a station's stamp and Ekitag), else any; the highest, then the leftmost. Pure but for the rings' bounds.
 */
internal fun pickDemo(tiles: List<Pair<Rect, Int>>, screenW: Float, screenH: Float, top: Float): Int {
    val on = tiles.withIndex().filter { (_, t) -> t.first.top >= top && t.first.left >= 0f && t.first.right <= screenW && t.first.bottom <= screenH }
    val best = on.filter { it.value.second >= 2 }.ifEmpty { on }
    return best.minWithOrNull(compareBy<IndexedValue<Pair<Rect, Int>>> { it.value.first.top }.thenBy { it.value.first.left })?.index ?: -1
}

/** Where the tour's bubble goes, and which way its caret points. Pure, so it is unit tested. */
object TourLayout {
    /**
     * Under the [target] when the bubble fits between it and [bottom] (the top of the tour's bar), else over it;
     * centred on the target and kept [margin] inside the sides. With no target, centred on the screen. The caret's
     * x is the target's centre, from the bubble's left.
     */
    fun place(target: Rect?, bubble: Size, screenW: Float, bottom: Float, margin: Float, gap: Float): Triple<Offset, TipCaret, Float> {
        // The tips' own placement (#315), over the whole screen
        val p = TipLayout.place(target, bubble, Rect(0f, 0f, screenW, bottom), margin, gap)
        return Triple(p.at, p.caret, p.caretX)
    }
}

/** "Take a quick tour?" after the setup (#236): Start tour or Skip tour. */
@Composable
fun TourOffer() {
    val c = LocalContext.current
    if (!Tour.offerPending) return
    AlertDialog(
        onDismissRequest = { Tour.skip(c) },
        icon = { Icon(Icons.Filled.TouchApp, contentDescription = null) },
        title = { Text(stringResource(R.string.tour_offer_title)) },
        text = { Text(stringResource(R.string.tour_offer_text, TourFlow.steps.size)) },
        confirmButton = { Button(onClick = { Tour.start() }) { Text(stringResource(R.string.tour_start)) } },
        dismissButton = { TextButton(onClick = { Tour.skip(c) }) { Text(stringResource(R.string.tour_skip)) } },
    )
}

/**
 * The tour over the real screens (#236): dims everything but the step's control, the shared tip bubble pointing at it,
 * and the bar pinned at the bottom with the step dots, Back, Next and Skip tour. It takes every touch, so nothing on
 * the screens below changes; the hold step shows the fan of Collect buttons without collecting. [onScreen] opens a
 * step's screen.
 */
@Composable
fun TourOverlay(onScreen: (TourScreen) -> Unit) {
    val step = Tour.step ?: return
    val c = LocalContext.current
    val density = LocalDensity.current
    val fan = LocalQuickFan.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // The hold step's tile, while its preview fan is open
    var demoRing by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(Tour.index) { onScreen(step.screen) }
    // System Back steps back through the tour, and from the first step ends it (#288). Over the page's own Back, which
    // otherwise popped the page under the tour, or left Meguri on a Nearby step, while the tour kept running
    OverlayBackHandler(enabled = true) {
        Tour.log("system Back at ${Tour.index}")
        if (TourFlow.onBack(Tour.index) < 0) { Tour.skip(c); onScreen(TourScreen.NEARBY) } else Tour.back()
    }
    var ready by remember(Tour.index) { mutableStateOf(false) }
    LaunchedEffect(Tour.index) {
        kotlinx.coroutines.withTimeoutOrNull(2500) {
            androidx.compose.runtime.snapshotFlow { if (step == TourStep.HOLD) true else Tour.target(step) != null }.first { it }
            if (step == TourStep.HOLD) delay(900)
            else {
                // Its control has stayed put for a moment: the page or sheet under it has stopped moving (#315)
                var last: Rect? = null
                var still = 0L
                while (still < TipLayout.SETTLE_MS) {
                    val r = Tour.target(step)
                    if (r == last) still += 50L else { last = r; still = 0L }
                    delay(50L)
                }
            }
        }
        ready = true
    }
    // The hold step: the first tile's fan opens and the buttons light up in turn; nothing is collected
    LaunchedEffect(step) {
        if (step != TourStep.HOLD || fan == null) return@LaunchedEffect
        delay(700)
        val tiles = Tour.demoTiles.toList()
        val rings = tiles.map { it.ring() }
        val i = pickDemo(rings.mapIndexedNotNull { j, r -> r?.let { it to tiles[j].items.size } }.let { list -> list }, size.width.toFloat() + origin.x, size.height.toFloat() + origin.y, origin.y + with(density) { 96.dp.toPx() })
        val withRings = tiles.filterIndexed { j, _ -> rings[j] != null }
        val d = withRings.getOrNull(i) ?: return@LaunchedEffect
        val ring = d.ring() ?: return@LaunchedEffect
        demoRing = ring
        val open = FanOpen(ring, d.items, onCollect = {}, mark = d.mark)
        fan.hovered = -1
        fan.dim = false
        fan.open = open
        try {
            coroutineScopeLaunchAll(fan)
            var i = 0
            while (true) { delay(1100); fan.hovered = i % d.items.size.coerceAtLeast(1); i++ }
        } finally {
            demoRing = null
            fan.dim = true
            if (fan.open === open) { fan.open = null; fan.hovered = -1 }
        }
    }
    val target = (if (step == TourStep.HOLD) demoRing else Tour.target(step))?.translate(-origin)
    // The bubble keeps clear of the whole fan on the hold step, of the control on the others
    val fanReach = with(density) { 20.dp.toPx() + 48.dp.toPx() + 40.dp.toPx() }
    val avoid = if (step == TourStep.HOLD) target?.let { Rect(it.left - fanReach, it.top - fanReach, it.right + fanReach, it.bottom + fanReach) } else target
    val stepText = stringResource(R.string.tour_step, Tour.index + 1, TourFlow.steps.size)
    val title = stringResource(step.title)
    val text = stringResource(step.text)
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot(); size = it.size }
            // Takes every touch: the tour never changes what is on the screens below
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .semantics { paneTitle = stepText },
    ) {
        // Dim around the step's control; on the hold step, around the tile, with its fan drawn over the dim
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.5f))
            target?.let { r ->
                val pad = 8.dp.toPx()
                drawRoundRect(Color.Black, Offset(r.left - pad, r.top - pad), Size(r.width + 2 * pad, r.height + 2 * pad), CornerRadius(16.dp.toPx()), blendMode = BlendMode.Clear)
            }
        }
        // The bubble, the same as every first-time tip, with its caret at the control. Back, Next and Skip tour sit
        // in it, so nothing covers the app's bottom bar or a page's pinned buttons
        val margin = with(density) { 8.dp.toPx() }
        val gap = with(density) { 12.dp.toPx() }
        var bubble by remember(step) { mutableStateOf(Size.Zero) }
        val (at, caret0, caretX) = TourLayout.place(avoid, bubble, size.width.toFloat(), size.height.toFloat(), margin, gap)
        // On the hold step the bubble stands off the fan, so it has no caret
        val caret = if (step == TourStep.HOLD) TipCaret.NONE else caret0
        // It grows out of the control, from its caret's tip, once measured (#315)
        val grow = remember(step) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(step, ready, bubble != Size.Zero) {
            if (ready && bubble != Size.Zero) grow.animateTo(1f, androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
        val pivotX = if (caret == TipCaret.NONE || bubble.width <= 0f) 0.5f else (caretX / bubble.width).coerceIn(0f, 1f)
        val pivotY = when (caret) { TipCaret.ABOVE -> 0f; TipCaret.BELOW -> 1f; TipCaret.NONE -> 0.5f }
        // In a window of its own over the app (not focusable, so Back still goes to the page): its buttons take taps
        // on every screen. On the place page they got none when the bubble was drawn inside the app's own layout
        // (Poco, 2026-11-29: Next and Back dead on step 2, while step 1's worked)
        if (ready) {
            val positioner = remember(at) {
                object : androidx.compose.ui.window.PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: IntSize,
                        layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: IntSize,
                    ) = androidx.compose.ui.unit.IntOffset(anchorBounds.left + at.x.toInt(), anchorBounds.top + at.y.toInt())
                }
            }
            androidx.compose.ui.window.Popup(
                popupPositionProvider = positioner,
                properties = androidx.compose.ui.window.PopupProperties(focusable = false, clippingEnabled = false),
            ) {
                TipBody(
                    listOf(TipLine(step.icon(), title, text)), caret,
                    caretStart = with(density) { (caretX - 8.dp.toPx() - 4.dp.toPx()).coerceAtLeast(12.dp.toPx()).toDp() },
                    // A pane of its own that TalkBack announces when it opens or changes (owner, 2026-12-07, trial
                    // board 12: "talkback needs to be able to read")
                    modifier = Modifier.semantics { paneTitle = "$stepText, $title"; liveRegion = LiveRegionMode.Polite }
                        .onSizeChanged { bubble = Size(it.width.toFloat(), it.height.toFloat()) }
                        .graphicsLayer {
                            val g = grow.value
                            alpha = g
                            scaleX = 0.4f + 0.6f * g
                            scaleY = 0.4f + 0.6f * g
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(pivotX, pivotY)
                        },
                    footer = { TourControls(stepText, onScreen) },
                )
            }
        }
    }
}

/** Under the step's lines: the step dots, then Skip tour, Back and Next (Done on the last step). */
@Composable
private fun TourControls(stepText: String, onScreen: (TourScreen) -> Unit) {
    val c = LocalContext.current
    val ink = MaterialTheme.colorScheme.inversePrimary
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).semantics(mergeDescendants = true) { contentDescription = stepText; liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        TourFlow.steps.forEachIndexed { i, _ ->
            Box(
                Modifier.padding(horizontal = 3.dp).size(if (i == Tour.index) 8.dp else 6.dp)
                    .background(if (i == Tour.index) ink else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.4f), CircleShape),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { Tour.log("Skip tapped"); Tour.skip(c); onScreen(TourScreen.NEARBY) }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.tour_skip), color = MaterialTheme.colorScheme.inverseOnSurface)
        }
        Spacer(Modifier.weight(1f))
        if (Tour.index > 0) TextButton(onClick = { Tour.log("Back tapped"); Tour.back() }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.tour_back), color = ink)
        }
        val last = Tour.index == TourFlow.steps.lastIndex
        TextButton(onClick = { Tour.log("Next tapped"); Tour.next(c); if (last) onScreen(TourScreen.NEARBY) }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (last) R.string.tour_done else R.string.tour_next), color = ink, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Icon(if (last) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
        }
    }
}

/** Springs every fan button out, one after another, as a hold does. */
private suspend fun coroutineScopeLaunchAll(fan: QuickFanState) = kotlinx.coroutines.coroutineScope {
    fan.progress.forEachIndexed { i, p ->
        launch { p.snapTo(0f); delay(i * 30L); p.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
    }
}
