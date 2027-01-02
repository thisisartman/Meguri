package io.github.thisisartman.collectibles.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One quick button: the thing it collects, its label and icon. */
data class QuickItem(val row: ItemRow, val label: Int, val icon: Int?, val name: String)

/**
 * What a held tile offers (#227): a station's Stamp and Ekitag, each on its own; one Collect for anything else.
 * [things] are the tile's things in order (a station's stamp first, then its Ekitag, then the rest), which is also
 * the buttons' clockwise order on the fan; [name] is how the snackbar names them.
 */
fun quickItems(things: List<ItemRow>, name: (ItemRow) -> String): List<QuickItem> {
    val station = things.any { it.item.type == ItemType.EKI_STAMP || it.item.type == ItemType.EKITAG }
    return things.map { r ->
        when {
            station && r.item.type == ItemType.EKI_STAMP -> QuickItem(r, R.string.quick_stamp, R.drawable.ic_type_stamp, name(r))
            station && r.item.type == ItemType.EKITAG -> QuickItem(r, R.string.type_ekitag, R.drawable.ic_type_ekitag, name(r))
            things.size == 1 -> QuickItem(r, R.string.quick_collect, null, name(r))
            // A place with several things (a station's manhole card, a shrine's stamp and goshuin): one per thing
            else -> QuickItem(r, r.item.type.label(), quickIcon(r.item.type), name(r))
        }
    }
}

private fun quickIcon(t: ItemType): Int? = when (t) {
    ItemType.MANHOLE_CARD -> R.drawable.ic_type_manhole
    ItemType.GOSHUIN -> R.drawable.ic_type_goshuin
    ItemType.DAM_CARD -> R.drawable.ic_type_dam
    ItemType.MUSEUM_STAMP -> R.drawable.ic_type_museum
    ItemType.ROADSIDE_STATION -> R.drawable.ic_type_roadside
    ItemType.PLACE_CARD -> R.drawable.ic_type_place_card
    ItemType.FERRY_STAMP -> R.drawable.ic_type_ferry
    else -> null
}

/** A held tile's Collect: the usual find, tick and "Collected · Undo"; an Ekitag is named as on the place page. */
@Composable
fun rememberQuickCollect(vm: MainViewModel): (QuickItem) -> Unit {
    val tick = rememberTick()
    val ekitag = sep() + stringResource(R.string.type_ekitag)
    return remember(vm, ekitag, tick) {
        { q: QuickItem -> tick(); vm.gotIt(q.row, if (q.row.item.type == ItemType.EKITAG) q.name + ekitag else q.name) }
    }
}

/** The open fan: the held tile's ring (root coordinates), its buttons, what a choice does and the ring to redraw. */
class FanOpen(val ring: Rect, val items: List<QuickItem>, val onCollect: (QuickItem) -> Unit, val mark: @Composable () -> Unit)

/**
 * The hold-and-drag fan (#227; the owner picked variant B of the prototype, 2026-11-28): one per app, drawn over
 * everything by [QuickFanHost], so it shares the tiles' coordinates.
 */
class QuickFanState {
    var open by mutableStateOf<FanOpen?>(null)
        internal set
    var hovered by mutableIntStateOf(-1)
        internal set
    /** The overlay's top-left in root coordinates, taken off everything it draws (edge to edge: the status bar inset). */
    internal var origin by mutableStateOf(Offset.Zero)
    internal var size by mutableStateOf(IntSize.Zero)
    internal val progress = List(MAX_BUTTONS) { Animatable(0f) }
    internal var radius = 0f
    internal var buttonPx = 0f
    internal var band = 0f
    /** Off while the tour's preview fan is open: the tour dims the screen itself, so its tip stays readable. */
    internal var dim by mutableStateOf(true)

    /** Back while the fan is open (#288): it closes, and nothing is collected; lifting the finger then does nothing. */
    fun cancel() { open = null; hovered = -1 }

    internal fun centre(o: FanOpen): Offset = Radial.centreOf(o.ring, origin)

    internal fun angles(o: FanOpen): List<Double> {
        val c = centre(o)
        return Radial.angles(Radial.fan(c.x, c.y, size.width.toFloat(), radius, buttonPx), o.items.size.coerceAtMost(MAX_BUTTONS))
    }

    /** The button under a finger at [root] (root coordinates), by angle and distance from the ring's centre; -1 for none. */
    internal fun hit(root: Offset): Int {
        val o = open ?: return -1
        val c = centre(o)
        val p = root - origin
        return Radial.hit(p.x, p.y, c.x, c.y, angles(o), radius, band)
    }

    companion object { const val MAX_BUTTONS = 6 }
}

val LocalQuickFan = staticCompositionLocalOf<QuickFanState?> { null }

/** Puts [content] under the app's one fan overlay, which dims the screen, redraws the held ring bright and fans the buttons. */
@Composable
fun QuickFanHost(content: @Composable () -> Unit) {
    val fan = remember { QuickFanState() }
    val density = LocalDensity.current
    // Bigger on a tablet (owner, 2026-12-01: the hold pop-ups can be larger on larger screens)
    val big = rememberWideLayout() != null
    val button = if (big) 64.dp else 48.dp
    // Back closes an open fan before anything else (#288); the tour's preview fan has the tour's own Back
    OverlayBackHandler(enabled = fan.open != null && fan.dim) { fan.cancel() }
    Box(Modifier.fillMaxSize().onGloballyPositioned { fan.origin = it.positionInRoot(); fan.size = it.size }) {
        CompositionLocalProvider(LocalQuickFan provides fan) { content() }
        val o = fan.open ?: return@Box
        with(density) {
            // One radius for every button, a true circle round the ring: the ring's own radius, 20 dp clear, the button
            fan.buttonPx = button.toPx()
            fan.radius = o.ring.width / 2 + (if (big) 28.dp else 20.dp).toPx() + fan.buttonPx / 2
            fan.band = (if (big) 60.dp else 44.dp).toPx()
        }
        val c = fan.centre(o)
        val angles = fan.angles(o)
        val dim = fan.progress.first().value.coerceIn(0f, 1f)
        // The rest of the screen dims to 40 % while the fan is open; the finger is still down, so nothing here takes touches
        if (fan.dim) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f * dim)))
        // The held ring stays bright, redrawn exactly over the real one
        Box(Modifier.placedAt(c.x, c.y, Offset.Zero)) { o.mark() }
        val w = fan.size.width.toFloat()
        val h = fan.size.height.toFloat()
        // Everything here is collected (owner, 2026-11-29, held Yunotani: a lone greyed button over the next tile read
        // as "Collect, collected" for that tile): no fan, just "Collected" on the held tile
        if (o.items.all { it.row.collected }) {
            val above = with(density) { o.ring.height / 2 + 22.dp.toPx() }
            Box(Modifier.placedAt(c.x, c.y - above, Offset.Zero).graphicsLayer { alpha = dim }) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                    Text(stringResource(R.string.state_collected), Modifier.padding(horizontal = if (big) 14.dp else 10.dp, vertical = if (big) 6.dp else 4.dp), style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
            return@Box
        }
        val spots = angles.map { Radial.position(c.x, c.y, fan.radius, it, fan.buttonPx / 2, w, h) }
        o.items.take(angles.size).forEachIndexed { i, q ->
            val (tx, ty) = spots[i]
            val p = fan.progress[i].value
            val others = spots.filterIndexed { j, _ -> j != i }.map { (x, y) -> Offset(x, y) }
            FanButton(q, c.x + (tx - c.x) * p, c.y + (ty - c.y) * p, angles[i], others, Size(w, h), p, hovered = fan.hovered == i, button = button)
        }
    }
}

/** A round icon button centred on ([x], [y]); under the finger it grows and shows its name in a pill outside the arc. */
@Composable
private fun FanButton(q: QuickItem, x: Float, y: Float, deg: Double, others: List<Offset>, screen: Size, progress: Float, hovered: Boolean, button: androidx.compose.ui.unit.Dp = 48.dp) {
    val big = button > 48.dp
    val done = q.row.collected
    val scale by animateFloatAsState(if (hovered) 1.25f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "hover")
    val bg = when {
        done -> MaterialTheme.colorScheme.surfaceVariant
        hovered -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val ink = when {
        done -> MaterialTheme.colorScheme.onSurfaceVariant
        hovered -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val label = stringResource(q.label)
    Box(Modifier.placedAt(x, y, Offset.Zero)) {
        Surface(
            shape = CircleShape, color = bg, contentColor = ink, shadowElevation = 4.dp,
            modifier = Modifier.size(button).graphicsLayer {
                val s = scale * (0.4f + 0.6f * progress.coerceIn(0f, 1.2f)); scaleX = s; scaleY = s; alpha = progress.coerceIn(0f, 1f)
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                // Already collected: a tick, and it cannot be chosen
                if (done || q.icon == null) Icon(Icons.Filled.Check, contentDescription = label, modifier = Modifier.size(button / 2))
                else Icon(painterResource(q.icon), contentDescription = label, modifier = Modifier.size(button / 2))
            }
        }
    }
    val buttonR = with(LocalDensity.current) { (button / 2 * scale).toPx() }
    val gap = with(LocalDensity.current) { 6.dp.toPx() }
    // Outward along the button's radius, else across it away from the neighbours; on screen, never over a button
    Box(Modifier.labelAt(Offset(x, y), buttonR, deg, gap, others, screen)) {
        AnimatedVisibility(hovered && progress > 0.5f, enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut() + scaleOut(targetScale = 0.6f)) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                Text(
                    if (done) stringResource(R.string.state_collected) else label,
                    Modifier.padding(horizontal = if (big) 14.dp else 10.dp, vertical = if (big) 6.dp else 4.dp),
                    style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, maxLines = 1,
                )
            }
        }
    }
}

/**
 * A tile's tap and hold (#227): a tap opens it; a hold opens the fan round its ring, the finger stays down and drags
 * round it, the button under the finger grows with its name and a haptic tick, and lifting on one collects it (not
 * one already collected); lifting anywhere else cancels. A drag before the hold scrolls the list, as before. [ring]
 * gives the ring's bounds in root coordinates.
 */
@Composable
fun Modifier.tileGestures(onTap: () -> Unit, items: List<QuickItem>, onCollect: ((QuickItem) -> Unit)?, ring: () -> Rect?, mark: @Composable () -> Unit): Modifier {
    val fan = LocalQuickFan.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val source = remember { MutableInteractionSource() }
    val tileOrigin = remember { arrayOf(Offset.Zero) }
    val tap by rememberUpdatedState(onTap)
    val collect by rememberUpdatedState(onCollect)
    val things by rememberUpdatedState(items)
    val markNow by rememberUpdatedState(mark)
    val ringNow by rememberUpdatedState(ring)
    val canHold = fan != null && onCollect != null && items.isNotEmpty()

    fun openFan(): Boolean {
        val f = fan ?: return false
        val r = ringNow() ?: return false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        f.hovered = -1
        f.open = FanOpen(r, things, { q -> collect?.invoke(q) }, markNow)
        scope.launch {
            f.progress.forEachIndexed { i, p ->
                launch { p.snapTo(0f); delay(i * 30L); p.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
            }
        }
        return true
    }
    fun closeFan(choose: Boolean) {
        val f = fan ?: return
        val o = f.open ?: return
        val q = o.items.getOrNull(f.hovered)?.takeIf { choose && !it.row.collected }
        if (q != null) o.onCollect(q)
        scope.launch {
            // Back in, the last out first in
            f.progress.indices.reversed().forEach { i -> launch { delay((f.progress.lastIndex - i) * 30L); f.progress[i].animateTo(0f, tween(160)) } }
            delay(160L + f.progress.size * 30L)
            if (f.open === o) { f.open = null; f.hovered = -1 }
        }
    }

    return this
        .onGloballyPositioned { tileOrigin[0] = it.positionInRoot() }
        // The press shows as a rounded square, as everywhere (#316)
        .tapShape()
        .indication(source, ripple())
        .pointerInput(canHold) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val press = PressInteraction.Press(down.position)
                source.tryEmit(press)
                val outcome = withTimeoutOrNull(if (canHold) viewConfiguration.longPressTimeoutMillis else Long.MAX_VALUE) {
                    var result = 0
                    while (result == 0) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        result = when {
                            c == null -> MOVED
                            c.changedToUp() -> if (c.isConsumed) MOVED else UP
                            c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop -> MOVED
                            else -> 0
                        }
                    }
                    result
                }
                when (outcome) {
                    UP -> { source.tryEmit(PressInteraction.Release(press)); tap() }
                    MOVED -> source.tryEmit(PressInteraction.Cancel(press))
                    else -> {
                        // Held: the fan opens, and this finger now drives it until it lifts
                        source.tryEmit(PressInteraction.Cancel(press))
                        // A hold cut off part-way (the tile left the list as it re-sorted on a new position) still
                        // closes the fan, choosing nothing (#269 C12: the dim layer and buttons stayed on screen)
                        if (openFan()) {
                            var closed = false
                            try {
                                while (true) {
                                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    if (c == null) { closeFan(choose = false); closed = true; break }
                                    c.consume()
                                    if (!c.pressed) { closeFan(choose = true); closed = true; break }
                                    val f = fan ?: break
                                    val now = f.hit(tileOrigin[0] + c.position)
                                    if (now != f.hovered) {
                                        f.hovered = now
                                        if (now >= 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            } finally {
                                if (!closed) closeFan(choose = false)
                            }
                        }
                    }
                }
            }
        }
}

private const val UP = 1
private const val MOVED = 2

/** Takes the whole parent and places the content so its edge facing back along [dir] touches ([x], [y]); [dir] zero centres it there. */
private fun Modifier.placedAt(x: Float, y: Float, dir: Offset) = this.layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
    layout(c.maxWidth, c.maxHeight) {
        p.place((x - p.width / 2f + dir.x * p.width / 2f).toInt(), (y - p.height / 2f + dir.y * p.height / 2f).toInt())
    }
}

/** Takes the whole parent and places the label where [Radial.labelTopLeft] says, by its measured size. */
private fun Modifier.labelAt(button: Offset, buttonR: Float, deg: Double, gap: Float, others: List<Offset>, screen: Size) = this.layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
    layout(c.maxWidth, c.maxHeight) {
        val tl = Radial.labelTopLeft(button, buttonR, deg, Size(p.width.toFloat(), p.height.toFloat()), gap, others, screen)
        p.place(tl.x.toInt(), tl.y.toInt())
    }
}

/** Keeps a ring's bounds in root coordinates as it is laid out, for [tileGestures]: put [modifier] on the ring. */
class RingBounds {
    private var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
    /** Null once the ring has left the screen (scrolled away, another page): never a stale place. */
    val get: () -> Rect? = { coords?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 0f && it.height > 0f } }
    val modifier: Modifier = Modifier.onGloballyPositioned { coords = it }
}
