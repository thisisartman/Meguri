package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry

/**
 * What a page shows on a tablet's one map (#309): its pins, camera and the room its sheet takes. [view] names the page,
 * so the map keeps each page's camera apart. The rest are [MeguriMap]'s parameters of the same names.
 */
class MapSpec(
    val view: String,
    val pins: List<MapPin>,
    val here: Pair<Double, Double>? = null,
    val interactive: Boolean = true,
    val onPinTap: (String) -> Unit = {},
    val onMapTap: () -> Unit = {},
    val recenter: Int = 0,
    val fitTick: Int = 0,
    val fitAllPins: Boolean = false,
    val route: List<Pair<Double, Double>> = emptyList(),
    val anchor: Pair<Double, Double>? = null,
    val onAnchorScreen: (Offset?) -> Unit = {},
    val startOnJapan: Boolean = false,
    val holdOnJapan: Boolean = false,
    val highlight: List<io.github.thisisartman.collectibles.data.Prefecture> = emptyList(),
    val highlightLevel: Map<String, Float> = emptyMap(),
    val frameHighlight: Boolean = true,
    val bottomInset: Dp = 0.dp,
    val sideInset: Dp = 0.dp,
    val sideLeft: Boolean = false,
    val focusOn: Pair<Double, Double>? = null,
    val padMoves: Boolean = false,
    val goTo: MapGoTo? = null,
    val onLog: ((String) -> Unit)? = null,
)

/** The pages' map views on a tablet, by back stack entry; the one map shows the current page's (#309). */
class WideMapBoard {
    internal val specs = mutableStateMapOf<String, MapSpec>()
}

/** Set by App on a tablet only; null on phones, where every page keeps a map of its own. */
val LocalWideMap = staticCompositionLocalOf<WideMapBoard?> { null }

/** Whether this page draws on a tablet's one map instead of a map of its own. */
@Composable
fun onWideMap(): Boolean = LocalWideMap.current != null && LocalViewModelStoreOwner.current is NavBackStackEntry

/**
 * Puts this page's view on a tablet's one map while the page is on screen. Only a page in the app's NavHost on a
 * tablet does this; elsewhere it does nothing.
 */
@Composable
fun ShowOnWideMap(spec: MapSpec) {
    val board = LocalWideMap.current ?: return
    val id = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.id ?: return
    SideEffect { board.specs[id] = spec }
    DisposableEffect(board, id) { onDispose { board.specs.remove(id) } }
}

/**
 * The tablet's one map (#309), behind every page and never rebuilt as the pages change. It shows the view of the page
 * on top ([entryId]): its own when it has one; [fallback] (where you collected) for a page that has none; until a
 * page that sets its own has done so, the view shown before, so the map does not jump to another view for a moment.
 */
@Composable
fun WideSharedMap(board: WideMapBoard, entryId: String?, ownView: Boolean, fallback: MapSpec) {
    val last = remember { arrayOfNulls<MapSpec>(1) }
    val spec = entryId?.let { board.specs[it] } ?: (if (ownView) last[0] else fallback) ?: return
    last[0] = spec
    MeguriMap(
        spec.pins, spec.here, Modifier.fillMaxSize(),
        interactive = spec.interactive,
        onPinTap = spec.onPinTap, onMapTap = spec.onMapTap,
        recenter = spec.recenter, fitTick = spec.fitTick,
        memoryKey = null, fitAllPins = spec.fitAllPins, route = spec.route,
        anchor = spec.anchor, onAnchorScreen = spec.onAnchorScreen,
        startOnJapan = spec.startOnJapan, holdOnJapan = spec.holdOnJapan, highlight = spec.highlight,
        highlightLevel = spec.highlightLevel, frameHighlight = spec.frameHighlight,
        bottomInset = spec.bottomInset, sideInset = spec.sideInset, sideLeft = spec.sideLeft,
        focusOn = spec.focusOn,
        goTo = spec.goTo,
        onLog = spec.onLog,
        viewKey = spec.view,
        padMoves = spec.padMoves,
    )
}
