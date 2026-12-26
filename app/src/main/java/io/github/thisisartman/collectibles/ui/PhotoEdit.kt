package io.github.thisisartman.collectibles.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind
import io.github.thisisartman.collectibles.photo.CardTrim
import io.github.thisisartman.collectibles.photo.CoverCrop
import io.github.thisisartman.collectibles.photo.EditFilter
import io.github.thisisartman.collectibles.photo.EditFrame
import io.github.thisisartman.collectibles.photo.EditGeometry
import io.github.thisisartman.collectibles.photo.EditMemory
import io.github.thisisartman.collectibles.photo.EditOriginal
import io.github.thisisartman.collectibles.photo.EditReopen
import io.github.thisisartman.collectibles.photo.EditQuad
import io.github.thisisartman.collectibles.photo.EditRect
import io.github.thisisartman.collectibles.photo.Handle
import io.github.thisisartman.collectibles.photo.PhotoEdit
import io.github.thisisartman.collectibles.photo.PhotoStore
import io.github.thisisartman.collectibles.photo.StampCrop
import io.github.thisisartman.collectibles.photo.StampFind
import io.github.thisisartman.collectibles.photo.StampShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The preview's long side: enough to place a crop by finger, small enough for memory. Save cuts from the full picture. */
private const val PREVIEW_PX = 1600

/**
 * The edit frame ([EditFrame]; owner, 2026-12-22, for 0.8.4): Circle or Square, fixed in the middle with the photo
 * moving under it, and Free, which puts four corners with sides between them on the shape chosen (#294). Square with
 * Free ([EditFrame.FREE]) is the four corners alone. Circle with Free ([EditFrame.OVAL]) has the oval that touches
 * their sides drawn inside: an oval stamp is cut to it, and a cover seen at a slant is straightened by it, its
 * corners warped to a square so the oval comes out a circle.
 */
private typealias Frame = EditFrame

/** Frames worked with four corners: Free on, with either shape. */
private val Frame.cornered get() = free

/**
 * A stamp plan as the editor opens it: an oval in Circle with Free, on the photo even when its page was flattened first (round 6 on
 * the phone: the Matsudai oval stamp on its card opened in Free on the card); a flattened page in Free on the page's
 * corners; else its circle or square.
 */
private fun stampCut(p: StampShape.Plan, w: Float, h: Float, whole: EditRect): AutoCut {
    val page = p.page?.let { pg -> FloatArray(EditQuad.SIZE) { i -> pg[i] * if (i % 2 == 0) w else h } }
    val e = p.ellipse
    val ovalOnPage = if (e != null && page != null) EditQuad.aroundEllipseOnPage(e.of(p.pageAspect, 1f), p.pageAspect, 1f, page) else null
    return when {
        ovalOnPage != null -> AutoCut(Frame.forStamp(p.shape, oval = true, page = true), quad = EditQuad.clamp(ovalOnPage, w, h))
        e != null && page == null -> AutoCut(Frame.forStamp(p.shape, oval = true, page = false), quad = EditQuad.clamp(EditQuad.aroundEllipse(e.of(w, h)), w, h))
        page != null -> AutoCut(Frame.forStamp(p.shape, oval = false, page = true), quad = EditQuad.clamp(page, w, h))
        else -> {
            val q = p.square
            AutoCut(
                Frame.forStamp(p.shape, oval = false, page = false),
                EditGeometry.toShape(EditRect(q.left * w, q.top * h, q.right * w, q.bottom * h), whole, 32f),
            )
        }
    }
}

/**
 * A cover as the editor opens it: one seen at a slant in Circle with Free on the corners around its rim, else its circle. A cover
 * too unclear to cut by that still looks oval opens in Circle with Free on its traced rim, for the corners to be set by hand.
 */
private fun coverCut(full: Bitmap): AutoCut? {
    val w = full.width.toFloat(); val h = full.height.toFloat()
    val e = runCatching { CoverCrop.findRim(full) }.getOrNull()
        ?: runCatching { CoverCrop.traceRim(full) }.getOrNull()?.takeIf { it.ratio < CoverCrop.SLANT }
        ?: return null
    if (e.ratio < CoverCrop.SLANT) return AutoCut(Frame.forCover(slanted = true), quad = EditQuad.clamp(EditQuad.aroundEllipse(e.scaled(1.03f)), w, h))
    val r = e.a * 1.03f
    return AutoCut(Frame.forCover(slanted = false), EditGeometry.square(EditGeometry.clamp(EditRect(e.cx - r, e.cy - r, e.cx + r, e.cy + r), EditRect.of(w, h), 32f)))
}

/**
 * Auto-crop in the editor (owner, 2026-12-04): the find the app runs when a photo comes in, run again on the photo
 * being edited ([full], unturned, the kept original when there is one). A cover is found as a circle; a stamp the app
 * cleans ([cleanable]) or a goshuin page as its circle or square, else as a card; anything else as a card's four
 * corners in Free. Null when nothing is found.
 */
private class AutoCut(val frame: Frame, val crop: EditRect? = null, val quad: FloatArray? = null) {
    companion object {
        fun find(full: Bitmap, role: String, cleanable: Boolean, card: Boolean = false): AutoCut? {
            val w = full.width.toFloat(); val h = full.height.toFloat()
            val whole = EditRect.of(w, h)
            fun cover(): AutoCut? = coverCut(full)
            fun stamp(): AutoCut? = runCatching { StampCrop.plan(full) ?: StampCrop.plan(full, page = true) }.getOrNull()?.let { p -> stampCut(p, w, h, whole) }
            fun card(): AutoCut? = runCatching { CardTrim.corners(full).first }.getOrNull()
                ?.let { EditQuad.clamp(it, w, h) }?.takeIf { EditQuad.isConvex(it) }?.let { q ->
                    // On its corners in Square with Free; in Square only when they make an upright square
                    val f = Frame.forCorners(q)
                    AutoCut(f, crop = if (f == Frame.SQUARE) EditQuad.asRect(q)?.let { EditGeometry.square(it) } else null, quad = q)
                }
            return when {
                // By what the photo is (owner, 2026-12-16): a card's photo is found as a card first
                card && role != PhotoKind.MANHOLE && role != PhotoKind.PLACE -> card() ?: cover()
                role == PhotoKind.MANHOLE -> cover() ?: card()
                cleanable || role == PhotoKind.GOSHUIN -> stamp() ?: card()
                else -> card()
            }
        }
    }
}

/** A frame in saved state by name, so a name no longer known (the old CORNERS) comes back as Square with Free. */
private val FRAME_SAVER = androidx.compose.runtime.saveable.Saver<Frame, String>(
    save = { it.name },
    restore = { name -> Frame.named(name) },
)

/**
 * Circle and Square: the frame fixed in the middle, the turned and straightened picture under it placed so [crop]
 * fills the frame. Drag moves the picture, pinch zooms it ([onPanZoom] gets the box's move in frame pixels and the
 * zoom); a screen reader gets move and zoom actions ([onNudge]).
 */
@Composable
private fun FixedFrameCanvas(
    bmp: Bitmap, turns: Int, degrees: Float, crop: EditRect, circle: Boolean,
    onPanZoom: (Float, Float, Float) -> Unit, onNudge: (EditGeometry.Nudge) -> Unit,
) {
    val paint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val latest = androidx.compose.runtime.rememberUpdatedState(crop)
    val move = androidx.compose.runtime.rememberUpdatedState(onPanZoom)
    val label = stringResource(R.string.photo_edit_frame)
    val actions = listOf(
        R.string.photo_edit_move_left to EditGeometry.Nudge.LEFT,
        R.string.photo_edit_move_right to EditGeometry.Nudge.RIGHT,
        R.string.photo_edit_move_up to EditGeometry.Nudge.UP,
        R.string.photo_edit_move_down to EditGeometry.Nudge.DOWN,
        R.string.photo_edit_zoom_in to EditGeometry.Nudge.ZOOM_IN,
        R.string.photo_edit_zoom_out to EditGeometry.Nudge.ZOOM_OUT,
    ).map { (res, n) -> androidx.compose.ui.semantics.CustomAccessibilityAction(stringResource(res)) { onNudge(n); true } }
    Canvas(
        Modifier.fillMaxSize()
            .semantics { contentDescription = label; customActions = actions }
            .pointerInput(bmp, turns, degrees) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val side = frameSide(size.width.toFloat(), size.height.toFloat())
                    val s = side / max(1e-3f, latest.value.width)
                    // The picture follows the finger, so the box moves the other way
                    move.value(-pan.x / s, -pan.y / s, zoom)
                }
            },
    ) {
        val side = frameSide(size.width, size.height)
        val (s, ox, oy) = EditGeometry.under(crop, size.width, size.height, side)
        val m = EditGeometry.affine(bmp.width.toFloat(), bmp.height.toFloat(), turns, degrees)
        val matrix = android.graphics.Matrix().apply {
            setValues(floatArrayOf(m[0], m[1], m[2], m[3], m[4], m[5], 0f, 0f, 1f))
            postScale(s, s)
            postTranslate(ox, oy)
        }
        drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, matrix, paint) }
        val r = Rect(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
        val dim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            if (circle) addOval(r) else addRect(r)
        }
        drawPath(dim, Color.Black.copy(alpha = 0.6f))
        val line = 1.5.dp.toPx()
        if (circle) drawOval(Color.White, r.topLeft, r.size, style = Stroke(line)) else drawRect(Color.White, r.topLeft, r.size, style = Stroke(line))
        for (i in 1..2) {
            val x = r.left + r.width * i / 3; val y = r.top + r.height * i / 3
            drawLine(Color.White.copy(alpha = 0.35f), Offset(x, r.top), Offset(x, r.bottom), 1f)
            drawLine(Color.White.copy(alpha = 0.35f), Offset(r.left, y), Offset(r.right, y), 1f)
        }
    }
}

/** The fixed frame's side: most of the view's shorter side. */
private fun frameSide(w: Float, h: Float) = min(w, h) * 0.86f

/**
 * Edit a photo (#208; owner, 2026-11-28: "some cards are not properly cropped"): a crop box with corners and edges
 * to drag, rotate a quarter turn, straighten up to 15 degrees, Reset. Three buttons (owner, 2026-11-28, 11-30, 12-01
 * and 12-22): Circle and Square, where the frame stays fixed in the middle and the photo moves under it: drag to move,
 * pinch to zoom, never past the photo's edge; a screen reader gets move and zoom actions; and Free (#294, Corners
 * merged in), on either shape, four corners each dragged on its own, a side dragged moving its two corners together,
 * the inside moving the whole frame; on Circle the oval touching their sides is the cut. While the corners make an upright rectangle Free saves a plain crop and can be
 * straightened; once a corner is moved off it, Straighten is off and Save warps the shape to a rectangle
 * ([EditQuad.asRect]). Free starts on the card the app found in a kept original ([CardTrim.corners]), else the whole
 * photo. A photo the app cut as a circle or a square (a cover, a stamp, a goshuin page) opens in that frame, placed
 * where the cut was. It starts from the kept original when there is one; Reset goes back to that original in Free,
 * on the corners it opens on. Without one it edits the photo
 * as it is, and saving keeps that as the original ([EditOriginal]), so the next edit can widen or reset. Only a photo
 * the app cut before originals were kept says its full photo is gone. A stamp the app cleans ([cleanable]) has a
 * Filter switch (#295), shown live. On a phone the straighten slider, Cancel and Save stay at the bottom; on a
 * tablet (#151, option C) the frames sit on the bottom-left island, Filter, Rotate, Reset and Save on the
 * bottom-right one, Straighten between them, and Close with the title at the top left. [onSave] reports whether the
 * edit was written.
 */
@Composable
fun PhotoEditScreen(
    photo: Photo, cleanable: Boolean = false, onCancel: () -> Unit, onSave: (PhotoEdit, (Boolean) -> Unit) -> Unit,
    opening: EditStart = EditStart.NONE,
    /** The photo is of a manhole or dam card: Auto finds the card first, a warp makes it clear, and its print is read. */
    card: Boolean = false,
) {
    // The edit is kept when the phone turns, and Back or Cancel with a change asks first (ergonomics review, finding 5)
    var turns by rememberSaveable(photo.id) { mutableStateOf(0) }
    var degrees by rememberSaveable(photo.id) { mutableStateOf(0f) }
    var crop by rememberSaveable(photo.id, stateSaver = RECT_SAVER) { mutableStateOf(EditRect(0f, 0f, 1f, 1f)) }
    var frame by rememberSaveable(photo.id, stateSaver = FRAME_SAVER) { mutableStateOf(Frame.FREE) }
    // Free (#294): the four corners in the turned picture's frame; empty until the photo is read
    var quad by rememberSaveable(photo.id, stateSaver = QUAD_SAVER) { mutableStateOf(FloatArray(0)) }
    // Free's handles shown on a shape with corners (round 9 on the phone): Free turns only these on or off
    var handles by rememberSaveable(photo.id) { mutableStateOf(true) }
    // Filter (#295): the stamp cleaned, as on the way in
    var filter by rememberSaveable(photo.id) { mutableStateOf(false) }
    // How it opened, to tell whether anything changed; set once, not again after the phone turns
    var startCrop by rememberSaveable(photo.id, stateSaver = RECT_SAVER) { mutableStateOf(EditRect(0f, 0f, 1f, 1f)) }
    var startFrame by rememberSaveable(photo.id, stateSaver = FRAME_SAVER) { mutableStateOf(Frame.FREE) }
    var startQuad by rememberSaveable(photo.id, stateSaver = QUAD_SAVER) { mutableStateOf(FloatArray(0)) }
    var startFilter by rememberSaveable(photo.id) { mutableStateOf(false) }
    var startTurns by rememberSaveable(photo.id) { mutableStateOf(0) }
    var startDegrees by rememberSaveable(photo.id) { mutableStateOf(0f) }
    var started by rememberSaveable(photo.id) { mutableStateOf(false) }
    var loaded by remember(photo.id) { mutableStateOf(false) }
    val changed = loaded && started && (turns != startTurns || degrees != startDegrees || crop != startCrop || frame != startFrame ||
        (frame.cornered && !quad.contentEquals(startQuad)) || filter != startFilter)
    var askDiscard by remember { mutableStateOf(false) }
    // While Save runs, Back and Cancel wait: offering Discard then saved anyway and closed the view behind (#282 PE1)
    var saving by remember(photo.id) { mutableStateOf(false) }
    val leave: () -> Unit = { if (saving) Unit else if (changed) { askDiscard = true } else onCancel() }
    Dialog(onDismissRequest = leave, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        if (askDiscard) DiscardChangesDialog(onDiscard = { askDiscard = false; onCancel() }, onKeep = { askDiscard = false })
        val context = LocalContext.current
        val wide = rememberWideLayout()
        var bmp by remember(photo.id) { mutableStateOf<Bitmap?>(null) }
        // The corners the app found (or the whole photo), unturned: where Free starts and resets to
        var autoQuad by remember(photo.id) { mutableStateOf<FloatArray?>(null) }
        // The preview cleaned, for Filter; made when first needed
        var cleanBmp by remember(photo.id) { mutableStateOf<Bitmap?>(null) }
        var fromOriginal by remember(photo.id) { mutableStateOf(false) }
        var failed by remember(photo.id) { mutableStateOf(false) }
        val cover = photo.role == PhotoKind.MANHOLE
        // What the card's print says (owner, 2026-12-16: "extracting data from them"): its town and code
        var cardSays by remember(photo.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(photo.id, card) {
            if (!card || cover) return@LaunchedEffect
            cardSays = withContext(Dispatchers.IO) {
                runCatching {
                    io.github.thisisartman.collectibles.photo.PhotoText.open(context).use { r ->
                        io.github.thisisartman.collectibles.photo.CardLook.reading(r.read(context, photo.contentUri.let { u -> if (PhotoStore.isApp(u)) android.net.Uri.fromFile(PhotoStore.file(context, u)) else android.net.Uri.parse(u) }).text)
                    }
                }.getOrNull()
            }
        }

        LaunchedEffect(photo.id) {
            withContext(Dispatchers.IO) {
                val orig = photo.originalUri?.takeIf { PhotoStore.exists(context, it) }
                val b = (orig ?: photo.contentUri).let { PhotoStore.load(context, it, PREVIEW_PX) }
                // How the app cut it: a circle leaves the corners clear; a square stamp or page is square
                val shown = PhotoStore.load(context, photo.contentUri, 64)
                val shape = shown?.let { s ->
                    io.github.thisisartman.collectibles.photo.CutShape.of(s.width, s.height) { x, y -> if (s.hasAlpha()) android.graphics.Color.alpha(s.getPixel(x, y)) else 255 }
                }
                // An oval cut is clear outside its outline as a circle is (round 6 on the phone)
                val wasCircle = shape == io.github.thisisartman.collectibles.photo.CutShape.Shape.CIRCLE || shape == io.github.thisisartman.collectibles.photo.CutShape.Shape.OVAL
                val wasSquare = shape == io.github.thisisartman.collectibles.photo.CutShape.Shape.SQUARE
                shown?.recycle()
                var start = b?.let { EditRect.of(it.width.toFloat(), it.height.toFloat()) }
                var openFrame = Frame.FREE
                var openQuad: FloatArray? = null
                if (b != null && orig != null) {
                    val whole = EditRect.of(b.width.toFloat(), b.height.toFloat())
                    val stampy = photo.role == PhotoKind.STAMP || photo.role == PhotoKind.GOSHUIN
                    if (cover && wasCircle) {
                        // A cover opens as a circle, placed on the cover found in the original; one seen at a slant
                        // opens in Circle with Free on the corners around its rim (2026-12-22)
                        val c = coverCut(b)
                        start = c?.crop ?: EditGeometry.square(whole)
                        openFrame = c?.frame ?: Frame.CIRCLE
                        openQuad = c?.quad
                    } else if (stampy && (wasCircle || wasSquare)) {
                        // A stamp or goshuin page opens in the shape it was cut to, where the cut put it (#221)
                        // A stamp is found as the photo was cut (StampCrop.cut); a goshuin as its page
                        val plan = StampCrop.plan(b) ?: if (photo.role == PhotoKind.GOSHUIN || wasSquare) StampCrop.plan(b, page = true) else null
                        val c = plan?.let { stampCut(it, b.width.toFloat(), b.height.toFloat(), whole) }
                        // Cut round or oval, it never opens on a page's corners in Free: its circle at least
                        if (c != null && !(wasCircle && c.frame == Frame.FREE)) {
                            c.crop?.let { start = it }
                            openFrame = c.frame
                            openQuad = c.quad
                        } else if (wasCircle) {
                            start = EditGeometry.toShape(whole, whole, 32f); openFrame = Frame.CIRCLE
                        }
                        // Cut as an oval but found only as a circle: Circle with Free, its corners on the circle's box
                        val cut = shape ?: io.github.thisisartman.collectibles.photo.CutShape.Shape.NONE
                        if (Frame.forCut(cut) == Frame.OVAL && openFrame == Frame.CIRCLE) {
                            openFrame = Frame.OVAL
                            openQuad = start?.let { EditQuad.fromRect(it) }
                        }
                    }
                }
                // Free starts from the card the app finds in a kept original (where it cut the card from), else the
                // whole photo (#294): a photo never cut opens as itself, so Save without a touch never warps it
                val found = b?.let { bm ->
                    val w = bm.width.toFloat(); val h = bm.height.toFloat()
                    (if (orig != null) runCatching { CardTrim.corners(bm).first }.getOrNull() else null)
                        ?.let { EditQuad.clamp(it, w, h) }?.takeIf { EditQuad.isConvex(it) }
                        ?: EditQuad.whole(w, h)
                }
                val opensOn = openQuad ?: found
                // Filter: as last saved, else on where the app cut (and so cleaned) the stamp (#295)
                val filterOn = EditFilter.startsOn(cleanable, photo.cleaned, orig != null && (wasCircle || wasSquare))
                // The last saved edit, made on this original: open there, so a second Save keeps the first (2026-12-02)
                val memory = if (b != null && orig != null) EditMemory.decode(photo.lastEdit) else null
                // A round or oval stamp saved in Free by an earlier version opens as Circle with Free on its saved
                // corners (round 7); a saved Oval opens so too (0.8.4)
                val memoryFrame = memory?.let { m ->
                    EditReopen.frame(m, photo.role == PhotoKind.STAMP && !card, shape ?: io.github.thisisartman.collectibles.photo.CutShape.Shape.NONE) {
                        b?.let { bm -> runCatching { StampCrop.plan(bm) }.getOrNull()?.let { EditReopen.isRound(it.shape, it.ellipse != null) } } == true
                    }
                }
                withContext(Dispatchers.Main) {
                    bmp = b
                    autoQuad = found
                    fromOriginal = orig != null
                    if (!started) {
                        frame = openFrame
                        start?.let { crop = it }
                        opensOn?.let { quad = it }
                        if (memory != null && b != null) {
                            val (tw, th) = EditGeometry.turnedSize(b.width.toFloat(), b.height.toFloat(), memory.turns)
                            turns = memory.turns; degrees = memory.degrees
                            frame = Frame.named(memoryFrame ?: memory.frame)
                            crop = EditGeometry.fromShares(memory.crop, tw, th)
                            quad = memory.quad?.let { EditQuad.fromShares(it, tw, th) } ?: EditQuad.fromRect(crop)
                        }
                        filter = filterOn
                        startCrop = crop; startFrame = frame; startQuad = quad; startFilter = filter
                        startTurns = turns; startDegrees = degrees; started = true
                    }
                    loaded = true
                }
            }
        }

        val b = bmp
        // The live Filter preview: the whole preview cleaned once, off the main thread
        LaunchedEffect(b, filter, cleanable) {
            if (b == null || !filter || cleanBmp != null) return@LaunchedEffect
            cleanBmp = withContext(Dispatchers.Default) {
                runCatching {
                    val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
                    Bitmap.createBitmap(StampFind.clean(px, b.width, b.height), b.width, b.height, Bitmap.Config.ARGB_8888)
                }.getOrNull()
            }
        }
        val shownBmp = if (filter) cleanBmp ?: b else b
        val (fw, fh) = if (b != null) EditGeometry.turnedSize(b.width.toFloat(), b.height.toFloat(), turns) else (1f to 1f)
        val minSide = max(32f, min(fw, fh) * 0.05f)
        val bounds = EditGeometry.allowed(fw, fh, degrees)
        // A fixed frame (Circle or Square); Free has its own corners and sides
        val shaped = frame == Frame.CIRCLE || frame == Frame.SQUARE
        val circle = frame == Frame.CIRCLE
        val free = frame.cornered && quad.size == EditQuad.SIZE
        val oval = frame == Frame.OVAL && free
        // Free with its corners moved off an upright rectangle: Save warps it, and the shape straightens the photo itself.
        // An oval on upright corners keeps its straightening (round 9 on the phone: it was reset to 0.0°)
        val warped = free && EditQuad.asRect(quad) == null
        // Auto-crop (owner, 2026-12-04): the app's own find, run again on the full photo
        var autoBusy by remember(photo.id) { mutableStateOf(false) }
        var autoNone by remember(photo.id) { mutableStateOf(false) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val enabled = b != null && !saving && !autoBusy

        // Circle and Square stay on the turned photo and in the frame (owner, 2026-12-04: they stopped short of the
        // photo's side), not in allowed()'s one centred box
        fun fitShape(r: EditRect, w: Float, h: Float, round: Boolean) =
            EditGeometry.panZoomTurned(EditGeometry.square(r), 0f, 0f, 1f, w, h, degrees, round, minSide)

        fun auto() {
            val s = b ?: return
            autoBusy = true; autoNone = false
            scope.launch {
                val cut = withContext(Dispatchers.Default) { AutoCut.find(s, photo.role, cleanable, card) }
                autoBusy = false
                if (cut == null) { autoNone = true; return@launch }
                // The find ran on the photo as it is, so the turn and the straightening start again
                turns = 0; degrees = 0f
                frame = cut.frame
                handles = true
                cut.crop?.let { crop = it }
                cut.quad?.let { quad = it }
            }
        }

        // Opened from the place picture's "Tidy this photo?" (0.8.3): Crop runs Auto-crop, Boost turns the filter on,
        // once the photo is read; the person still sees it and saves
        var openingDone by rememberSaveable(photo.id) { mutableStateOf(false) }
        LaunchedEffect(b, loaded) {
            if (b == null || !loaded || openingDone) return@LaunchedEffect
            openingDone = true
            when (opening) {
                EditStart.AUTO_CROP -> auto()
                EditStart.BOOST -> if (cleanable) filter = true
                EditStart.NONE -> {}
            }
        }

        fun reset() {
            val s = b ?: return
            turns = 0; degrees = 0f
            crop = EditRect.of(s.width.toFloat(), s.height.toFloat())
            // Back to Free on the corners it opens on: the card the app found, or the whole photo
            quad = autoQuad ?: EditQuad.whole(s.width.toFloat(), s.height.toFloat())
            frame = Frame.FREE
            handles = true
            // A "couldn't find" note from an earlier Auto-crop no longer applies (trial 0.8.2, Poco: it stayed)
            autoNone = false
        }

        fun rotate() {
            val s = b ?: return
            val turned = EditGeometry.turnRect(crop, fw, fh)
            if (quad.size == EditQuad.SIZE) quad = EditQuad.turn(quad, fw, fh)
            turns = (turns + 1) % 4
            val (nw, nh) = EditGeometry.turnedSize(s.width.toFloat(), s.height.toFloat(), turns)
            crop = if (shaped) fitShape(turned, nw, nh, circle) else EditGeometry.fitAfterStraighten(turned, nw, nh, degrees, minSide)
            // A straightened rectangle stays inside the straightened picture (a warped shape has no straightening)
            if (frame.cornered && degrees != 0f) EditQuad.asRect(quad)?.let {
                quad = EditQuad.fromRect(EditGeometry.fitAfterStraighten(it, nw, nh, degrees, minSide))
            }
        }

        fun pick(f: Frame) {
            if (f == frame) return
            if (f.cornered) {
                // Free and Oval take over the circle's or square's box, as a rectangle; between them the corners stay.
                // The straightening stays too (round 9 on the phone): Save turns the picture by it before the warp
                if (!frame.cornered || quad.size != EditQuad.SIZE) quad = EditQuad.fromRect(crop)
            } else {
                // A circle or square takes the box around Free's corners
                if (frame.cornered && quad.size == EditQuad.SIZE) crop = EditGeometry.clamp(EditQuad.bounds(quad), bounds, minSide)
                crop = fitShape(crop, fw, fh, f == Frame.CIRCLE)
            }
            frame = f
        }

        // The three buttons (0.8.4; round 9 on the phone): Free only shows or hides the handles, the shape stays; only
        // switching between Circle and Square changes the shape ([EditFrame.tapFree], [EditFrame.tapShape])
        fun pickShape(round: Boolean) = Frame.tapShape(frame, handles, round).let { (f, h) -> pick(f); handles = h }
        fun toggleFree() = Frame.tapFree(frame, handles).let { (f, h) -> pick(f); handles = h }

        fun straighten(v: Float) {
            // Steps of a tenth of a degree; the box shrinks only as much as the turned picture needs
            degrees = (v * 10).roundToInt() / 10f
            crop = if (shaped) fitShape(crop, fw, fh, circle) else EditGeometry.fitAfterStraighten(crop, fw, fh, degrees, minSide)
            if (frame.cornered) EditQuad.asRect(quad)?.let {
                quad = EditQuad.fromRect(EditGeometry.fitAfterStraighten(it, fw, fh, degrees, minSide))
            }
        }

        fun dragFree(handle: Handle, dx: Float, dy: Float) {
            val next = EditQuad.drag(quad, handle, dx, dy, fw, fh, EditGeometry.allowed(fw, fh, degrees), minSide)
            // A corner moved off the rectangle makes a shape, which straightens the photo itself on Save (#294)
            if (degrees != 0f && EditQuad.asRect(next) == null) degrees = 0f
            quad = next
        }

        fun save() {
            saving = true; failed = false
            // Free: still an upright rectangle, a plain crop as before; any other shape, warped to a rectangle. Oval is
            // always warped: a cover's to a square, so its oval comes out a circle; a stamp's oval kept as it is
            val rect = if (free && !oval) EditQuad.asRect(quad) else null
            val q = if (free && rect == null) EditQuad.toShares(quad, fw, fh) else null
            val c = when {
                shaped -> EditGeometry.square(crop)
                rect != null -> rect
                free -> EditQuad.bounds(quad)
                else -> crop
            }
            // The straightening goes with the corners too: they sit on the straightened picture as shown (round 9)
            val edit = PhotoEdit(
                turns, degrees, EditGeometry.toShares(c, fw, fh), circle || (oval && cover), fromOriginal,
                quad = q, clean = if (cleanable || filter || photo.cleaned != null) filter else null,
                enhance = card && q != null && !oval && photo.role != PhotoKind.MANHOLE,
                oval = oval,
                memory = EditMemory(
                    turns, degrees, frame.name, EditGeometry.toShares(crop, fw, fh),
                    if (quad.size == EditQuad.SIZE) EditQuad.toShares(quad, fw, fh) else null,
                ).encode(),
            )
            onSave(edit) { ok ->
                saving = false
                if (ok) onCancel() else failed = true
            }
        }

        val picture: @Composable () -> Unit = {
            when {
                shownBmp != null && shaped -> FixedFrameCanvas(
                    shownBmp, turns, degrees, crop, circle,
                    onPanZoom = { dx, dy, zoom -> crop = EditGeometry.panZoomTurned(crop, dx, dy, zoom, fw, fh, degrees, circle, minSide) },
                    onNudge = { n -> crop = EditGeometry.nudgeTurned(crop, n, fw, fh, degrees, circle, minSide) },
                )
                shownBmp != null && free -> FreeCanvas(shownBmp, turns, degrees, quad, oval, handles) { handle, dx, dy -> dragFree(handle, dx, dy) }
                loaded && b != null -> CircularProgressIndicator(color = Color.White)
                loaded -> Text(stringResource(R.string.photo_edit_failed), color = Color.White)
                else -> CircularProgressIndicator(color = Color.White)
            }
        }
        // Circle, Square and Free (owner, 2026-12-22): which is on, and what a tap does
        data class FrameButton(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: Int, val on: Boolean, val tap: () -> Unit)
        val frames = listOf(
            FrameButton(Icons.Outlined.Circle, R.string.photo_edit_circle, frame.round) { pickShape(true) },
            FrameButton(Icons.Outlined.CropSquare, R.string.photo_edit_square, !frame.round) { pickShape(false) },
            FrameButton(Icons.Outlined.CropFree, R.string.photo_edit_free, Frame.freeOn(frame, handles)) { toggleFree() },
        )
        val lost = loaded && b != null && EditOriginal.fullPhotoLost(fromOriginal, photo.role, photo.createdAt)

        if (wide != null) {
            // Tablets (#151, option C): the controller layout, landscape and upright
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                        .padding(start = CORNER_W + 16.dp, end = CORNER_W + 16.dp, top = 72.dp, bottom = 88.dp).clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) { picture() }
                Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 8.dp, top = 8.dp, end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = leave, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                        }
                        Text(stringResource(R.string.photo_edit_title), color = Color.White, style = MaterialTheme.typography.titleLarge)
                    }
                    if (lost) Text(
                        stringResource(R.string.photo_edit_no_original), color = Color.LightGray, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 12.dp).widthIn(max = 420.dp),
                    )
                    if (failed) Text(
                        stringResource(R.string.photo_edit_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                EditIsland(Modifier.align(Alignment.BottomStart)) {
                    for (fb in frames) IslandToggle(fb.icon, stringResource(fb.label), fb.on, enabled) { fb.tap() }
                }
                EditIsland(Modifier.align(Alignment.BottomEnd)) {
                    run {
                        val name = stringResource(R.string.photo_edit_filter)
                        Switch(checked = filter, onCheckedChange = { filter = it }, enabled = enabled, modifier = Modifier.semantics { contentDescription = name })
                        Text(name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.clearAndSetSemantics {})
                    }
                    IslandButton(Icons.Outlined.Rotate90DegreesCw, stringResource(R.string.photo_edit_rotate), enabled) { rotate() }
                    IslandButton(Icons.Outlined.AutoFixHigh, stringResource(R.string.photo_edit_auto), enabled) { auto() }
                    IslandButton(Icons.Outlined.RestartAlt, stringResource(R.string.photo_edit_reset), enabled) { reset() }
                    Button(
                        onClick = { save() }, enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text(stringResource(R.string.photo_edit_save), maxLines = 1)
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        .padding(start = CORNER_W + 16.dp, end = CORNER_W + 16.dp, bottom = 20.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Straighten, contentDescription = stringResource(R.string.photo_edit_straighten), tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Slider(
                        value = degrees, onValueChange = { straighten(it) },
                        valueRange = -EditGeometry.MAX_DEGREES..EditGeometry.MAX_DEGREES,
                        enabled = enabled && !warped,
                        colors = SliderDefaults.colors(inactiveTrackColor = Color.DarkGray),
                        modifier = Modifier.weight(1f),
                    )
                    Text("%+.1f°".format(degrees), color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp).padding(start = 8.dp))
                }
            }
        } else Column(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding().padding(16.dp).clipToBounds(), contentAlignment = Alignment.Center) {
                picture()
            }
            // Tools under the picture: icons, each named for a screen reader and a long press
            val toolColors = IconButtonDefaults.iconButtonColors(contentColor = Color.White, disabledContentColor = Color.Gray)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { rotate() }, enabled = enabled, colors = toolColors) {
                    Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = stringResource(R.string.photo_edit_rotate))
                }
                // The frame: Circle or Square, one always on, and Free on either
                val frameColors = IconButtonDefaults.iconToggleButtonColors(contentColor = Color.Gray, checkedContentColor = MaterialTheme.colorScheme.primary)
                for (fb in frames) IconToggleButton(
                    checked = fb.on,
                    onCheckedChange = { fb.tap() },
                    enabled = enabled,
                    colors = frameColors,
                ) { Icon(fb.icon, contentDescription = stringResource(fb.label)) }
                IconButton(onClick = { auto() }, enabled = enabled, colors = toolColors) {
                    if (autoBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    else Icon(Icons.Outlined.AutoFixHigh, contentDescription = stringResource(R.string.photo_edit_auto))
                }
                IconButton(onClick = { reset() }, enabled = enabled, colors = toolColors) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = stringResource(R.string.photo_edit_reset))
                }
            }
            if (autoNone) Text(
                stringResource(R.string.photo_edit_auto_none), color = Color.LightGray, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            cardSays?.let {
                Text(
                    stringResource(R.string.photo_edit_card_says, it), color = Color.White, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            // Straighten, for every photo (owner, 2026-11-28: it was missing for photos with no original); off while Free's corners are off a rectangle, since that shape straightens itself
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Straighten, contentDescription = stringResource(R.string.photo_edit_straighten), tint = Color.White)
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = degrees,
                    onValueChange = { straighten(it) },
                    valueRange = -EditGeometry.MAX_DEGREES..EditGeometry.MAX_DEGREES,
                    enabled = enabled && !warped,
                    colors = SliderDefaults.colors(inactiveTrackColor = Color.DarkGray),
                    modifier = Modifier.weight(1f),
                )
                Text("%+.1f°".format(degrees), color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp).padding(start = 8.dp))
            }
            // Filter (#295): on every photo (owner, 2026-12-01: "option available for all"). It starts on only for a stamp
            // the app cleaned on the way in ([cleanable]) or a photo saved with it on
            Row(
                Modifier.fillMaxWidth().toggleable(value = filter, enabled = enabled, role = Role.Switch) { filter = it }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.photo_edit_filter), color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = filter, onCheckedChange = null, enabled = enabled)
            }
            if (lost) Text(
                stringResource(R.string.photo_edit_no_original), color = Color.LightGray, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (failed) Text(
                stringResource(R.string.photo_edit_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            // Cancel and Save, always on screen above the gesture bar
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = leave, enabled = !saving, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel), color = Color.White) }
                Button(
                    onClick = { save() },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.photo_edit_save))
                }
            }
        }
    }
}

/** A tablet editor's corner island (#151, option C): its controls in a column on a dark rounded backing. */
@Composable
private fun EditIsland(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier.navigationBarsPadding().padding(8.dp).width(CORNER_W - 16.dp), shape = RoundedCornerShape(28.dp),
        color = Color(0xFF242424), contentColor = Color.White, shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

/** A frame on the tablet's left island: a toggle with its name under it. */
@Composable
private fun IslandToggle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconToggleButton(checked = on, onCheckedChange = { onClick() }, enabled = enabled, modifier = Modifier.size(48.dp)) { Icon(icon, contentDescription = label) }
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** A tool on the tablet's right island: an icon button with its name under it. */
@Composable
private fun IslandButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, enabled = enabled, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White, disabledContentColor = Color.Gray)) {
            Icon(icon, contentDescription = label)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
    }
}

/**
 * Free (#294, Corners merged in 2026-12-01): the picture turned and straightened, fitted to the space, the four
 * corners' shape over it, outside it dimmed, thirds across it, a round handle at each corner and a mark at each
 * side's middle. A drag near a corner moves that corner alone, on a side moves that side, inside moves the whole
 * shape ([onDrag] gets the part held and the move in the frame's pixels); while a corner is held, a magnifier above
 * the finger shows it at 2.5 times. With [handles] off (Free turned off on the shape) the shape shows as it is, with
 * no handles and nothing to drag.
 */
@Composable
private fun FreeCanvas(bmp: Bitmap, turns: Int, degrees: Float, quad: FloatArray, oval: Boolean = false, handles: Boolean = true, onDrag: (Handle, Float, Float) -> Unit) {
    val (fw, fh) = EditGeometry.turnedSize(bmp.width.toFloat(), bmp.height.toFloat(), turns)
    var held by remember { mutableStateOf<Handle?>(null) }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG) }
    // A corner's handle reaches 24 dp each way (a 48 dp target); a side, 24 dp either side of its line
    val slopPx = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    // Read inside the gesture, so a drag always sees the shape as it is now
    val latest = androidx.compose.runtime.rememberUpdatedState(quad)
    val move = androidx.compose.runtime.rememberUpdatedState(onDrag)
    val label = stringResource(R.string.photo_edit_corner_handle)
    val accent = MaterialTheme.colorScheme.primary
    // The corners sit at the screen's sides when the photo fills the width, inside Android's back-swipe strip: a
    // corner dragged inward also went Back and asked to discard (trial 0.8.2, Poco). Each corner's 48 dp target is
    // kept out of the system gestures (Android allows 200 dp of each side; two corners use 96)
    fun cornerBox(k: Int): (androidx.compose.ui.layout.LayoutCoordinates) -> Rect = { c ->
        val q = latest.value
        if (q.size < 8 || !handles) Rect.Zero else {
            val (s, ox, oy) = EditGeometry.fit(fw, fh, c.size.width.toFloat(), c.size.height.toFloat())
            Rect(Offset(ox + q[2 * k] * s, oy + q[2 * k + 1] * s), slopPx)
        }
    }
    Canvas(
        Modifier.fillMaxSize()
            .systemGestureExclusion(cornerBox(0)).systemGestureExclusion(cornerBox(1))
            .systemGestureExclusion(cornerBox(2)).systemGestureExclusion(cornerBox(3))
            .semantics { contentDescription = label }.pointerInput(bmp, turns, handles) {
            if (!handles) return@pointerInput
            detectDragGestures(
                onDragStart = { at ->
                    val (s, ox, oy) = EditGeometry.fit(fw, fh, size.width.toFloat(), size.height.toFloat())
                    held = EditQuad.handleAt(latest.value, (at.x - ox) / s, (at.y - oy) / s, slopPx / s, slopPx / s)
                },
                onDragEnd = { held = null },
                onDragCancel = { held = null },
                onDrag = { change, amount ->
                    val h = held ?: return@detectDragGestures
                    change.consume()
                    val s = EditGeometry.fit(fw, fh, size.width.toFloat(), size.height.toFloat()).first
                    move.value(h, amount.x / s, amount.y / s)
                },
            )
        },
    ) {
        val (s, ox, oy) = EditGeometry.fit(fw, fh, size.width, size.height)
        val m = EditGeometry.affine(bmp.width.toFloat(), bmp.height.toFloat(), turns, degrees)
        val matrix = android.graphics.Matrix().apply {
            setValues(floatArrayOf(m[0], m[1], m[2], m[3], m[4], m[5], 0f, 0f, 1f))
            postScale(s, s)
            postTranslate(ox, oy)
        }
        drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, matrix, paint) }
        val pts = List(4) { Offset(ox + quad[2 * it] * s, oy + quad[2 * it + 1] * s) }
        val shape = Path().apply { moveTo(pts[0].x, pts[0].y); for (k in 1..3) lineTo(pts[k].x, pts[k].y); close() }
        // Oval: the oval touching the four sides, which Save cuts (a cover's comes out a circle)
        val ring = if (oval) EditQuad.ovalOutline(quad)?.let { o ->
            Path().apply {
                moveTo(ox + o[0] * s, oy + o[1] * s)
                for (k in 1 until o.size / 2) lineTo(ox + o[2 * k] * s, oy + o[2 * k + 1] * s)
                close()
            }
        } else null
        val dim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addPath(ring ?: shape)
        }
        drawPath(dim, Color.Black.copy(alpha = 0.6f))
        val line = 1.5.dp.toPx()
        // Handles hidden: the cut's outline alone (an oval's ring, or the four sides)
        if (handles || ring == null) drawPath(shape, Color.White.copy(alpha = if (ring != null) 0.5f else 1f), style = Stroke(line))
        ring?.let { drawPath(it, Color.White, style = Stroke(line)) }
        if (!handles) return@Canvas
        // Thirds, as a guide for straightening: lines between points a third and two thirds along opposite sides
        fun along(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        for (i in 1..2) {
            val t = i / 3f
            drawLine(Color.White.copy(alpha = 0.35f), along(pts[0], pts[1], t), along(pts[3], pts[2], t), 1f)
            drawLine(Color.White.copy(alpha = 0.35f), along(pts[0], pts[3], t), along(pts[1], pts[2], t), 1f)
        }
        // Side marks: a thick short line along each side's middle
        val w = 4.dp.toPx()
        for (e in 0 until 4) {
            val a = pts[e]; val b = pts[(e + 1) % 4]
            val len = kotlin.math.hypot(b.x - a.x, b.y - a.y)
            if (len < 1f) continue
            val half = min(16.dp.toPx(), len / 4)
            val c = along(a, b, 0.5f)
            val ux = (b.x - a.x) / len * half; val uy = (b.y - a.y) / len * half
            drawLine(if (held == SIDES[e]) accent else Color.White, Offset(c.x - ux, c.y - uy), Offset(c.x + ux, c.y + uy), w)
        }
        if (held == Handle.MOVE) drawPath(shape, Color.White.copy(alpha = 0.08f))
        val r = 10.dp.toPx()
        val heldCorner = held?.let { EditQuad.cornerOf(it) }
        pts.forEachIndexed { k, p ->
            drawCircle(if (k == heldCorner) accent else Color.White, r, p)
            drawCircle(Color.Black.copy(alpha = 0.5f), r, p, style = Stroke(1.dp.toPx()))
        }
        // The magnifier: above the finger, or below it near the top, kept on screen
        heldCorner?.let { k ->
            val p = pts[k]
            val mr = 56.dp.toPx(); val zoom = 2.5f; val gap = 40.dp.toPx()
            val cy = if (p.y - gap - 2 * mr >= 0f) p.y - gap - mr else p.y + gap + mr
            val c = Offset(p.x.coerceIn(mr, max(mr, size.width - mr)), cy)
            val lens = Path().apply { addOval(Rect(c, mr)) }
            clipPath(lens) {
                drawRect(Color.Black, Offset(c.x - mr, c.y - mr), Size(2 * mr, 2 * mr))
                val zoomed = android.graphics.Matrix(matrix).apply { postScale(zoom, zoom, p.x, p.y); postTranslate(c.x - p.x, c.y - p.y) }
                drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, zoomed, paint) }
                // The two sides that meet at this corner, and a cross on it
                fun at(o: Offset) = Offset(c.x + (o.x - p.x) * zoom, c.y + (o.y - p.y) * zoom)
                drawLine(Color.White, c, at(pts[(k + 1) % 4]), line)
                drawLine(Color.White, c, at(pts[(k + 3) % 4]), line)
                val t = 8.dp.toPx()
                drawLine(accent, Offset(c.x - t, c.y), Offset(c.x + t, c.y), line)
                drawLine(accent, Offset(c.x, c.y - t), Offset(c.x, c.y + t), line)
            }
            drawCircle(Color.White, mr, c, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Free's sides in corner order: the side from corner k to the next is SIDES[k]. */
private val SIDES = listOf(Handle.TOP, Handle.RIGHT, Handle.BOTTOM, Handle.LEFT)

/** An edit's corners in saved state (#294). */
private val QUAD_SAVER = androidx.compose.runtime.saveable.listSaver<FloatArray, Float>(
    save = { it.toList() },
    restore = { it.toFloatArray() },
)

/** An edit's crop in saved state. */
private val RECT_SAVER = androidx.compose.runtime.saveable.listSaver<EditRect, Float>(
    save = { listOf(it.left, it.top, it.right, it.bottom) },
    restore = { EditRect(it[0], it[1], it[2], it[3]) },
)

/** What the edit screen does once the photo is read: nothing, Auto-crop, or the Boost filter on (0.8.3). */
enum class EditStart { NONE, AUTO_CROP, BOOST }
