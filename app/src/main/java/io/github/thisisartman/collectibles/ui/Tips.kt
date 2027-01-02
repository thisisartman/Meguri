package io.github.thisisartman.collectibles.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.thisisartman.collectibles.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** The first-time tips (#224), by the flow they explain. */
object TipId {
    const val PLUS = "plus"
    const val PLACE = "place"
    const val PHOTO = "photo"
    const val BOOK = "book"
    /** Holding My book opens Settings (#315: its own tip, pointing at My book, after the rings one). */
    const val BOOK_HOLD = "book_hold"
    const val TRIP = "trip"
    const val BACKUP = "backup"
    /** Nearby's Places / Collectibles help (#192): kept in [NearbyPrefs], but shown one at a time with the rest. */
    const val NEARBY_HELP = "nearby_help"
}

/**
 * Which tips have been seen (#224): each shows once, the first time its flow opens, and only one at a time. Pure, so
 * it is unit tested; [Tips] keeps it in the app's settings.
 */
data class TipLog(val seen: Set<String> = emptySet(), val showing: String? = null) {
    /** Whether [id] may show now: not seen before, and no other tip is up. */
    fun canShow(id: String): Boolean = id !in seen && (showing == null || showing == id)

    fun open(id: String): TipLog = if (canShow(id)) copy(showing = id) else this

    /** Got it, a tap outside or leaving the flow: seen for good. */
    fun close(id: String): TipLog = copy(seen = seen + id, showing = if (showing == id) null else showing)

    /** A bubble kept elsewhere (Nearby's help) takes the one place, without being marked seen here. */
    fun claim(id: String, force: Boolean = false): TipLog = if (force || showing == null || showing == id) copy(showing = id) else this

    /** And gives it back. */
    fun release(id: String): TipLog = if (showing == id) copy(showing = null) else this

    /** Show tips again, in Help and about. */
    fun reset(): TipLog = TipLog()
}

/** The tips' seen list, in the app's settings, held in state so a change shows at once. */
object Tips {
    private const val PREFS = "tips"
    private val state = mutableStateOf<TipLog?>(null)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun log(context: Context): TipLog = state.value
        ?: TipLog(prefs(context).getStringSet("seen", emptySet())?.toSet() ?: emptySet()).also { state.value = it }

    fun open(context: Context, id: String): Boolean {
        val before = log(context)
        val after = before.open(id)
        state.value = after
        return after.showing == id
    }

    fun close(context: Context, id: String) {
        val after = log(context).close(id)
        prefs(context).edit().putStringSet("seen", after.seen).apply()
        state.value = after
    }

    /** Scan's walk-through before Type code, shown once; kept in this file, so Show tips again brings it back. */
    const val CODE_TUTORIAL = "code_tutorial_seen"

    /** See [TipLog.claim]. */
    fun claim(context: Context, id: String, force: Boolean = false): Boolean {
        val after = log(context).claim(id, force)
        state.value = after
        return after.showing == id
    }

    fun release(context: Context, id: String) { state.value = log(context).release(id) }
    /** Every tip already seen shows again (#300), the Nearby bubble and the code walk-through too. */
    fun reset(context: Context) {
        prefs(context).edit().remove("seen").remove(CODE_TUTORIAL).apply()
        state.value = TipLog()
        NearbyPrefs.resetHelp(context)
    }
}

/**
 * What else is on screen that a tip must not show over (#315): What's new (the phone's dialog or the tablet's sheet),
 * the + card (except its own tip) and the tour. Set by the app.
 */
object TipGate {
    var whatsNew by mutableStateOf(false)
    var plusCard by mutableStateOf(false)

    fun blocked(id: String): Boolean = whatsNew || (plusCard && id != TipId.PLUS) || Tour.running || Tour.offerPending
}

/** The controls tips point at (#315), in window coordinates, set by [tipAnchor] while each is on screen. */
object TipAnchors {
    internal val bounds = mutableStateMapOf<String, Pair<Any, Rect>>()

    fun of(id: String): Rect? = bounds[id]?.second?.takeIf { it.width > 0f && it.height > 0f }
}

/** Marks the control tip [id] points at. A tip and its control can sit in different composables (My book's rings). */
fun Modifier.tipAnchor(id: String): Modifier = this.composed {
    val token = remember { Any() }
    DisposableEffect(id) { onDispose { if (TipAnchors.bounds[id]?.first === token) TipAnchors.bounds.remove(id) } }
    // Its visible part, written on every move, so a tip can wait for the sheet under it to stop
    Modifier.onGloballyPositioned { c -> if (c.isAttached) TipAnchors.bounds[id] = token to c.boundsInWindow() }
}

/** Where a tip's bubble goes and which way its caret points. */
data class TipPlace(val at: Offset, val caret: TipCaret, val caretX: Float, val pivotX: Float, val pivotY: Float)

/** Placing a bubble at its control (#315), shared by tips and the tour. Pure, so it is unit tested. */
object TipLayout {
    /** How long a control must stay still before its tip shows: a sheet or page still moving keeps it waiting. */
    const val SETTLE_MS = 350L

    /**
     * Under the [target] when the bubble fits between it and the [area]'s bottom, else over it ([above] tries over
     * first); centred on the target and kept [margin] inside the area's sides. The caret's x, from the bubble's left,
     * is the target's centre, kept [caretInset] in from either end so it never sits on a rounded corner. The pivot is
     * the caret's tip as a fraction of the bubble, for growing out of the control. With no target, centred.
     */
    fun place(target: Rect?, bubble: Size, area: Rect, margin: Float, gap: Float, caretInset: Float = 0f, above: Boolean = false): TipPlace {
        if (target == null) {
            return TipPlace(Offset(area.left + (area.width - bubble.width) / 2, area.top + (area.height - bubble.height) / 2), TipCaret.NONE, 0f, 0.5f, 0.5f)
        }
        val x = (target.center.x - bubble.width / 2).coerceIn(area.left + margin, (area.right - bubble.width - margin).coerceAtLeast(area.left + margin))
        val fitsBelow = target.bottom + gap + bubble.height <= area.bottom
        val fitsAbove = target.top - gap - bubble.height >= area.top
        val over = if (above) fitsAbove || !fitsBelow else !fitsBelow
        val y = if (over) (target.top - gap - bubble.height).coerceAtLeast(area.top) else target.bottom + gap
        val caretX = if (bubble.width > 2 * caretInset) (target.center.x - x).coerceIn(caretInset, bubble.width - caretInset) else bubble.width / 2
        val pivotX = if (bubble.width > 0f) caretX / bubble.width else 0.5f
        return TipPlace(Offset(x, y), if (over) TipCaret.BELOW else TipCaret.ABOVE, caretX, pivotX, if (over) 1f else 0f)
    }

    /** Whether a control is on screen enough to point at: fully inside the area, top and bottom. */
    fun onScreen(target: Rect, area: Rect): Boolean =
        target.top >= area.top && target.bottom <= area.bottom && target.right > area.left && target.left < area.right
}

/** One line of a tip: an icon, an optional bold name and the text. */
class TipLine(val icon: ImageVector, val title: String?, val text: String)

/**
 * Each sentence on its own line in tips and tour steps (#242, owner 2026-11-29: two sentences on one line are harder
 * to follow). Breaks after ". ", "! ", "? " and after Japanese 。！？ when more text follows.
 */
internal fun String.oneSentencePerLine(): String =
    replace(Regex("(?<=[.!?])[ \\t]+(?=\\S)"), "\n").replace(Regex("(?<=[。！？])(?=[^\\s」』）])"), "\n")

/** Where a tip's caret points from: above the bubble (target over it), below, or none. */
enum class TipCaret { ABOVE, BELOW, NONE }

/**
 * The tip bubble itself (#224), shared by every first-time tip and the tour (#236): the inverse surface, rounded 16 dp,
 * a caret [caretStart] in from the left, the lines, and Got it on its own row under them when [onGotIt] is given.
 */
@Composable
fun TipBody(
    lines: List<TipLine>, caret: TipCaret, caretStart: androidx.compose.ui.unit.Dp, onGotIt: (() -> Unit)? = null, modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val bg = MaterialTheme.colorScheme.inverseSurface
    Column(modifier.padding(horizontal = 4.dp).widthIn(max = 320.dp)) {
        val tip = @Composable {
            Canvas(Modifier.padding(start = caretStart).size(16.dp, 8.dp)) {
                val p = if (caret == TipCaret.BELOW) Path().apply { moveTo(0f, 0f); lineTo(size.width / 2, size.height); lineTo(size.width, 0f); close() }
                else Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height); close() }
                drawPath(p, bg)
            }
        }
        if (caret == TipCaret.ABOVE) tip()
        Surface(color = bg, contentColor = ink, shape = RoundedCornerShape(16.dp), shadowElevation = 6.dp) {
            // Got it sits on a row of its own under the text, on the right (#300, owner 2026-12-01: beside the last
            // line it looked cramped, worse with long Japanese or large text). Without it the padding is as before:
            // the tour measures its bubble to place it
            Column(Modifier.padding(top = 12.dp, bottom = if (onGotIt != null) 4.dp else 12.dp)) {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    lines.forEach { l -> HelpLine(l.icon, l.title, l.text.oneSentencePerLine()) }
                    footer?.invoke()
                }
                if (onGotIt != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onGotIt, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(
                            stringResource(R.string.nearby_help_got_it), color = MaterialTheme.colorScheme.inversePrimary,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                    }
                }
            }
        }
        if (caret == TipCaret.BELOW) tip()
    }
}

/** The screen area a bubble keeps inside, in window coordinates: the window less the status and navigation bars. */
@Composable
private fun tipArea(): Rect {
    val view = LocalView.current.rootView
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    return Rect(0f, bars.getTop(density).toFloat(), view.width.toFloat(), (view.height - bars.getBottom(density)).toFloat())
}

/**
 * Whether tip [anchor]'s control has stayed put for [TipLayout.SETTLE_MS] and is on screen (#315): false while a sheet
 * under it glides, a page crossfades in, a list scrolls it, or it is not there at all.
 */
@Composable
fun rememberSettled(anchor: String): Boolean {
    var settled by remember(anchor) { mutableStateOf(false) }
    val area by rememberUpdatedState(tipArea())
    LaunchedEffect(anchor) {
        snapshotFlow { TipAnchors.of(anchor) }.collectLatest { r ->
            settled = false
            if (r != null && TipLayout.onScreen(r, area)) { delay(TipLayout.SETTLE_MS); settled = true }
        }
    }
    return settled
}

/**
 * A bubble pointing at [anchor]'s control (#315): placed from the control's own bounds, with the caret at its centre,
 * it grows out of the control (scale and fade from the caret's tip) once [show] is on and the control has settled,
 * and shrinks back into it when either goes. Got it, a tap outside or Back call [onDismiss].
 */
@Composable
fun AnchoredTip(anchor: String, lines: List<TipLine>, show: Boolean, onDismiss: () -> Unit, above: Boolean = false) {
    val density = LocalDensity.current
    val settled = rememberSettled(anchor)
    val target = TipAnchors.of(anchor)
    val visible = show && settled && target != null
    var bubble by remember { mutableStateOf(IntSize.Zero) }
    var up by remember { mutableStateOf(false) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(visible, bubble != IntSize.Zero) {
        if (visible) {
            up = true
            // Measured first, invisible, so it never flashes at a guessed place
            if (bubble != IntSize.Zero) grow.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        } else if (up) {
            grow.animateTo(0f, tween(140))
            up = false
        }
    }
    if (!up) return
    val tipPane = stringResource(R.string.tip_pane)
    val area = tipArea()
    val margin = with(density) { 8.dp.toPx() }
    val gap = with(density) { 4.dp.toPx() }
    // 4 dp the bubble's side padding, 16 dp its corner, 8 dp half the caret
    val caretInset = with(density) { 28.dp.toPx() }
    val place = TipLayout.place(target, Size(bubble.width.toFloat(), bubble.height.toFloat()), area, margin, gap, caretInset, above)
    var host by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.onGloballyPositioned { host = it.positionInWindow() }) {
        val positioner = remember(place.at, host) {
            object : PopupPositionProvider {
                // The popup's parent is this box: its place as the popup sees it, moved by where the bubble goes
                // relative to it, so both are measured the same way
                override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                    IntOffset(anchorBounds.left + (place.at.x - host.x).toInt(), anchorBounds.top + (place.at.y - host.y).toInt())
            }
        }
        Popup(popupPositionProvider = positioner, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true, clippingEnabled = false)) {
            TipBody(
                lines, place.caret,
                caretStart = with(density) { (place.caretX - 8.dp.toPx() - 4.dp.toPx()).coerceAtLeast(0f).toDp() },
                onGotIt = onDismiss,
                // TalkBack announces the bubble as a pane and reads its lines (owner, 2026-12-07, trial board 12)
                modifier = Modifier
                    .semantics { paneTitle = tipPane; liveRegion = LiveRegionMode.Polite }
                    .onSizeChanged { bubble = it }
                    .graphicsLayer {
                        val g = grow.value
                        alpha = g
                        scaleX = 0.4f + 0.6f * g
                        scaleY = 0.4f + 0.6f * g
                        transformOrigin = TransformOrigin(place.pivotX, place.pivotY)
                    },
            )
        }
    }
}

/**
 * A first-time tip (#224) pointing at the control marked with `tipAnchor([anchor])` (#315). It shows once, when the
 * page has settled, nothing else is up (another tip, What's new, a dialog, the + card, the tour) and [enabled]; once
 * closed it never shows again (until Show tips again). Leaving the page with it up counts as seen.
 */
@Composable
fun TipHost(id: String, lines: List<TipLine>, enabled: Boolean = true, above: Boolean = false, anchor: String = id) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val log = Tips.log(context)
    val settled = rememberSettled(anchor)
    val blocked = TipGate.blocked(id)
    // A dialog or menu over the page takes the window's focus: wait until it is gone
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(id, enabled, settled, blocked, focused, log) {
        if (!open && enabled && settled && !blocked && focused && log.canShow(id)) open = Tips.open(context, id)
    }
    val isOpen by rememberUpdatedState(open)
    DisposableEffect(id) { onDispose { if (isOpen) Tips.close(context, id) } }
    AnchoredTip(anchor, lines, show = open && enabled && !blocked, onDismiss = { open = false; Tips.close(context, id) }, above = above)
}

/** Puts [content] on screen as the control its first-time tip points at (see [TipHost]). */
@Composable
fun FirstTip(id: String, lines: List<TipLine>, modifier: Modifier = Modifier, above: Boolean = false, enabled: Boolean = true, content: @Composable () -> Unit) {
    Box(modifier.tipAnchor(id)) {
        content()
        TipHost(id, lines, enabled, above)
    }
}
