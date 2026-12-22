package io.github.thisisartman.collectibles.photo

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A stamp photo cut to its stamp by the stamp's shape (#188, #221; [StampShape]): the photo is looked at small, the
 * biggest stamp on it ([StampFind.blobs]) is cut from the full photo as a circle (a round stamp), an oval (an oval
 * stamp, 2026-12-22) or a square with a little white around it (a square one), and cleaned ([StampFind.clean]) as the
 * notebook saves it. A page seen at a slant with its edges in view is flattened first. A goshuin is cut to its page,
 * uncleaned. A photo that isn't mostly paper, with no stamp found, or of a shape it isn't sure of, is left whole. The
 * original is kept beside the cut (#208), so Edit can redo it.
 */
object StampCrop {
    /** The stamp's cut, no bigger than this: plenty for a stamp, as on a notebook page. A goshuin page gets more. */
    private const val STAMP_PX = 1200
    private const val PAGE_PX = 1600

    /** How [full] would be cut ([page]: a goshuin, cut to its page), or null to keep it whole. */
    fun plan(full: Bitmap, page: Boolean = false): StampShape.Plan? = runCatching {
        val s = 480f / max(full.width, full.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(full, max(1, (full.width * s).toInt()), max(1, (full.height * s).toInt()), true) else full
        val px = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
        val w = small.width; val h = small.height
        if (small !== full) small.recycle()
        if (page) StampShape.pagePlan(px, w, h) else StampShape.stampPlan(px, w, h)
    }.getOrNull()

    /** [full]'s page flattened as [plan] says ([StampShape.Plan.page]), at most 3000 px long; [full] itself when it has none. */
    fun flatten(full: Bitmap, plan: StampShape.Plan): Bitmap {
        val q = plan.page ?: return full
        val src = FloatArray(8) { i -> q[i] * if (i % 2 == 0) full.width else full.height }
        fun side(a: Int, b: Int) = kotlin.math.hypot(src[2 * b] - src[2 * a], src[2 * b + 1] - src[2 * a + 1])
        var ph = (side(1, 2) + side(3, 0)) / 2
        var pw = ph * plan.pageAspect
        val k = min(1f, PhotoStore.LONG_SIDE / max(pw, ph))
        pw *= k; ph *= k
        val w = max(8, pw.roundToInt()); val h = max(8, ph.roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val m = android.graphics.Matrix()
        check(m.setPolyToPoly(src, 0, floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat()), 0, 4))
        android.graphics.Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(full, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG))
        }
        return out
    }

    /** [full]'s stamp (or page), cut by its shape, or null when it is kept whole. */
    fun cut(full: Bitmap, page: Boolean = false): Bitmap? = runCatching {
        val plan = plan(full, page) ?: return null
        val flat = flatten(full, plan)
        try {
            if (plan.ellipse != null) oval(flat, plan) else square(flat, plan, page)
        } finally {
            if (flat !== full) flat.recycle()
        }
    }.getOrNull()

    /** A circle or square stamp, or a goshuin page: the plan's square frame, white where it reaches past the photo. */
    private fun square(full: Bitmap, plan: StampShape.Plan, page: Boolean): Bitmap? {
        val b = plan.square
        val left = b.left * full.width; val top = b.top * full.height
        val side = max(8f, (b.right - b.left) * full.width)
        // The part of the frame that is photo; the rest is white
        val rx = max(0, left.roundToInt()); val ry = max(0, top.roundToInt())
        val rx2 = min(full.width, (left + side).roundToInt()); val ry2 = min(full.height, (top + side).roundToInt())
        if (rx2 - rx < 8 || ry2 - ry < 8) return null
        val c = min(1f, (if (page) PAGE_PX else STAMP_PX) / side)
        val region = Bitmap.createBitmap(full, rx, ry, rx2 - rx, ry2 - ry)
        val scaled = if (c < 1f) Bitmap.createScaledBitmap(region, max(1, ((rx2 - rx) * c).roundToInt()), max(1, ((ry2 - ry) * c).roundToInt()), true) else region
        val rw = scaled.width; val rh = scaled.height
        val px = IntArray(rw * rh).also { scaled.getPixels(it, 0, rw, 0, 0, rw, rh) }
        if (scaled !== region) scaled.recycle()
        if (region !== full) region.recycle()
        val out = max(8, (side * c).roundToInt())
        val pixels = StampShape.render(px, rw, rh, out, ((rx - left) * c).roundToInt(), ((ry - top) * c).roundToInt(), plan)
        return Bitmap.createBitmap(pixels, out, out, Bitmap.Config.ARGB_8888)
    }

    /**
     * An oval stamp, or a round thing seen at a slant: turned so the long axis lies level (a round one stretched back
     * to a circle), in a square as wide as the oval is long, transparent outside it.
     */
    private fun oval(full: Bitmap, plan: StampShape.Plan): Bitmap {
        val e = plan.ellipse!!.of(full.width.toFloat(), full.height.toFloat())
        val sideF = 2 * e.a * (1 + 2 * StampShape.ROUND_PAD)
        val c = min(1f, STAMP_PX / sideF)
        val side = max(8, (sideF * c).roundToInt())
        val m = android.graphics.Matrix().apply {
            postTranslate(-e.cx, -e.cy)
            postRotate(-Math.toDegrees(e.angle.toDouble()).toFloat())
            if (plan.straighten && e.b > 0f) postScale(1f, e.a / e.b)
            postScale(c, c)
            postTranslate(side / 2f, side / 2f)
        }
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(full, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG))
        }
        var px = IntArray(side * side).also { out.getPixels(it, 0, side, 0, 0, side, side) }
        out.recycle()
        if (plan.clean) px = StampFind.clean(px, side, side)
        val rx = e.a * c * (1 + StampShape.ROUND_PAD)
        val ry = if (plan.straighten) rx else e.b * c * (1 + StampShape.ROUND_PAD)
        return Bitmap.createBitmap(StampShape.ovalMask(px, side, rx, ry), side, side, Bitmap.Config.ARGB_8888)
    }
}
