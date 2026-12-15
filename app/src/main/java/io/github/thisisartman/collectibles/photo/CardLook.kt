package io.github.thisisartman.collectibles.photo

import android.graphics.Bitmap
import io.github.thisisartman.collectibles.data.CardCode

/**
 * A card made clear after it is cut flat (owner, 2026-12-16: "manhole cards ... automatically crop and enhance"),
 * and what its print says, read for the edit screen. The sums are pure, for tests.
 */
object CardLook {
    /** Share of the darkest and lightest pixels left out when each colour is stretched, so a glint or a speck doesn't set the range. */
    private const val TAIL = 0.005

    /**
     * Each colour stretched so the card's own darkest and lightest parts reach black and white: a dim, warm or grey
     * photo of the card comes out like the printed card. A colour already close to full range is left alone.
     */
    fun stretch(px: IntArray): IntArray {
        if (px.isEmpty()) return px
        val lo = IntArray(3); val hi = IntArray(3)
        for (c in 0 until 3) {
            val hist = IntArray(256)
            val shift = 16 - 8 * c
            // Every pixel when small, else a sample: the range is the same
            val step = maxOf(1, px.size / 200_000)
            var n = 0
            var i = 0
            while (i < px.size) { hist[(px[i] ushr shift) and 0xFF]++; n++; i += step }
            val cut = (n * TAIL).toInt()
            var acc = 0; var l = 0
            while (l < 255 && acc + hist[l] <= cut) { acc += hist[l]; l++ }
            acc = 0; var h = 255
            while (h > 0 && acc + hist[h] <= cut) { acc += hist[h]; h-- }
            lo[c] = l; hi[c] = h
        }
        val maps = Array(3) { c ->
            val span = hi[c] - lo[c]
            IntArray(256) { v -> if (span < 40 || (lo[c] < 8 && hi[c] > 247)) v else ((v - lo[c]) * 255 / span).coerceIn(0, 255) }
        }
        return IntArray(px.size) { i ->
            val p = px[i]
            (p and 0xFF000000.toInt()) or (maps[0][(p ushr 16) and 0xFF] shl 16) or (maps[1][(p ushr 8) and 0xFF] shl 8) or maps[2][p and 0xFF]
        }
    }

    /** [src] made clear ([stretch]), as a new bitmap; [src] is left as it is. */
    fun enhance(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
        return Bitmap.createBitmap(stretch(px), w, h, Bitmap.Config.ARGB_8888)
    }

    private val CITY = Regex("[\\p{IsHan}\\p{IsKatakana}ヶヵケ]{1,6}[市町村区]")

    /** What a card's print says that tells it apart: its code ("A001") and its town ("新潟市"); null when neither is read. */
    fun reading(text: String): String? {
        val code = CardCode.findAll(text).firstOrNull()
        val city = CITY.find(text)?.value
        return listOfNotNull(city, code).joinToString(" · ").ifEmpty { null }
    }
}
