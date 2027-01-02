package io.github.thisisartman.collectibles.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.ContextCompat
import io.github.thisisartman.collectibles.photo.CardPictures
import io.github.thisisartman.collectibles.photo.PhotoStore

/**
 * Map markers in look C, "Tile" (owner, 2026-12-31; replaces the round markers of 2026-11-09): rounded squares like
 * the book's tiles, sizes and colour rules in [MapTileLook]. Collected: the tile filled in the kind's colour, its icon
 * in dark or light ink; not collected: a tile in the card colour with a dashed edge and icon in the kind's colour.
 * From zoom 14 the tile shows your photo or the card picture, with a solid edge and a check tag when collected and a
 * dashed edge over a greyed picture when not.
 * Each marker is drawn once into a small bitmap and handed to MapLibre, which draws them all in one layer.
 */
object MapMarkers {
    /**
     * What a marker shows, without drawing it: also its image name in the map style. [ring] is the kind's colour,
     * [tile] the card colour under a not-collected tile, [shade] its shadow (both follow the theme).
     */
    data class Look(
        val picture: String?, val cardCode: String?, val icon: Int, val ring: Int, val collected: Boolean, val sizePx: Int,
        val tile: Int = 0xFF221F2B.toInt(), val shade: Int = 0x73000000,
    ) {
        val key: String get() = listOf(
            picture?.let { "p:$it" } ?: cardCode?.let { "c:$it" } ?: "i:$icon",
            Integer.toHexString(ring), if (collected) "1" else "0", sizePx, Integer.toHexString(tile), Integer.toHexString(shade),
        ).joinToString("|")
        /** The same marker with the category icon instead of a picture (shown while the picture loads). */
        val plain: Look get() = copy(picture = null, cardCode = null)
    }

    /** Draws [look]; a picture that can't be read falls back to the icon. */
    fun draw(context: Context, look: Look): Bitmap {
        val dp = context.resources.displayMetrics.density
        val t = MapTileLook.tile(look.sizePx, dp, look.collected)
        val out = Bitmap.createBitmap(t.bitmapPx, t.bitmapPx, Bitmap.Config.ARGB_8888)
        out.density = context.resources.displayMetrics.densityDpi
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val box = RectF(t.padPx, t.padPx, t.padPx + t.tilePx, t.padPx + t.tilePx)
        // One mockup dp at this tile's size
        val u = t.tilePx / MapTileLook.TILE_DP
        // A soft shadow a little lower and wider than the tile, so it stands off light and dark maps alike
        paint.color = look.shade
        c.drawRoundRect(RectF(box.left - u, box.top + u, box.right + u, box.bottom + 3 * u), t.radiusPx + u, t.radiusPx + u, paint)
        val photo = look.picture?.let { PhotoStore.thumbnail(context, it, look.sizePx * 2) }
            ?: look.cardCode?.let { decodeCard(context, it, look.sizePx * 2) }
        val ink = MapTileLook.inkOn(look.ring)
        if (photo != null) {
            // Centre-cropped into the rounded square; greyed when not collected, as in the book
            val sc = maxOf(t.tilePx / photo.width, t.tilePx / photo.height)
            val m = Matrix().apply {
                setScale(sc, sc)
                postTranslate(box.centerX() - photo.width * sc / 2f, box.centerY() - photo.height * sc / 2f)
            }
            paint.color = look.tile
            c.drawRoundRect(box, t.radiusPx, t.radiusPx, paint)
            paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
            paint.colorFilter = if (look.collected) null else ColorMatrixColorFilter(ColorMatrix().apply {
                setSaturation(0f)
                postConcat(ColorMatrix().apply { setScale(0.7f, 0.7f, 0.7f, 1f) })
            })
            c.drawRoundRect(box, t.radiusPx, t.radiusPx, paint)
            paint.shader = null; paint.colorFilter = null
            photo.recycle()
            edge(c, paint, box, t, look.ring)
            if (look.collected) {
                // The check tag, 4 dp past the top right corner
                val r = t.tagPx / 2f
                val cx = box.right - 14 * u + r
                val cy = box.top - 4 * u + r
                paint.color = look.ring; c.drawCircle(cx, cy, r, paint)
                paint.color = ink; paint.style = Paint.Style.STROKE; paint.strokeWidth = maxOf(1.2f * dp, r * 0.24f)
                paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
                c.drawPath(Path().apply {
                    moveTo(cx - r * 0.42f, cy + r * 0.02f); lineTo(cx - r * 0.1f, cy + r * 0.34f); lineTo(cx + r * 0.45f, cy - r * 0.3f)
                }, paint)
                paint.style = Paint.Style.FILL
            }
        } else {
            paint.color = if (look.collected) look.ring else look.tile
            c.drawRoundRect(box, t.radiusPx, t.radiusPx, paint)
            if (!look.collected) edge(c, paint, box, t, look.ring)
            ContextCompat.getDrawable(context, look.icon)?.mutate()?.let { dr ->
                dr.setTint(if (look.collected) ink else look.ring)
                val half = t.iconPx / 2f
                dr.setBounds((box.centerX() - half).toInt(), (box.centerY() - half).toInt(), (box.centerX() + half).toInt(), (box.centerY() + half).toInt())
                dr.draw(c)
            }
        }
        return out
    }

    /** The kind-colour edge inside the tile: solid when collected, dashed when not ([MapTileLook.Tile.dash]). */
    private fun edge(c: Canvas, paint: Paint, box: RectF, t: MapTileLook.Tile, colour: Int) {
        val h = t.edgePx / 2f
        paint.style = Paint.Style.STROKE; paint.strokeWidth = t.edgePx; paint.color = colour
        paint.pathEffect = t.dash?.let { DashPathEffect(it, 0f) }
        c.drawRoundRect(RectF(box.left + h, box.top + h, box.right - h, box.bottom - h), t.radiusPx - h, t.radiusPx - h, paint)
        paint.pathEffect = null; paint.style = Paint.Style.FILL
    }

    /**
     * A group's pill (look C): the card colour, a thin gold edge, and up to three kind colours as dots in its lower
     * half ([kinds], already cut to three by [MapTileLook.groupColours]). The count is drawn by the map itself, in
     * gold, above the dots.
     */
    fun drawGroup(context: Context, sizePx: Int, kinds: List<Int>, fill: Int, edge: Int, shade: Int): Bitmap {
        val g = MapTileLook.group(sizePx, context.resources.displayMetrics.density)
        val out = Bitmap.createBitmap(g.bitmapW, g.bitmapH, Bitmap.Config.ARGB_8888)
        out.density = context.resources.displayMetrics.densityDpi
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val u = sizePx / MapTileLook.TILE_DP
        val box = RectF(g.padPx, g.padPx, g.padPx + g.wPx, g.padPx + g.hPx)
        p.color = shade
        c.drawRoundRect(RectF(box.left - u, box.top + u, box.right + u, box.bottom + 3 * u), g.radiusPx + u, g.radiusPx + u, p)
        p.color = fill; c.drawRoundRect(box, g.radiusPx, g.radiusPx, p)
        val h = g.edgePx / 2f + u
        p.style = Paint.Style.STROKE; p.strokeWidth = g.edgePx; p.color = edge
        c.drawRoundRect(RectF(box.left + h, box.top + h, box.right - h, box.bottom - h), g.radiusPx - h, g.radiusPx - h, p)
        p.style = Paint.Style.FILL
        val shown = kinds.take(MapTileLook.MAX_KINDS)
        val x0 = box.centerX() - ((shown.size - 1) * g.stepPx) / 2f
        shown.forEachIndexed { i, col -> p.color = col; c.drawCircle(x0 + i * g.stepPx, box.centerY() + g.dotYPx, g.dotPx / 2f, p) }
        return out
    }

    private fun decodeCard(context: Context, code: String, px: Int): Bitmap? = runCatching {
        val f = CardPictures.file(context, code)
        if (!f.isFile) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= px && o.outHeight / (s * 2) >= px) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()
}
