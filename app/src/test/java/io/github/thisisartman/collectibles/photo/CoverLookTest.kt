package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Bug B of the second Poco pass (2027-01-02): a photo of green leaf blobs, given Goshuin in Add photos, got "Looks like
 * a manhole cover": the circle finder made a rim out of many small blobs. A cover is told by a rim that runs round its
 * circle ([CoverCrop.isCover]); cutting a cover ([CoverCrop.detect]) is unchanged.
 */
class CoverLookTest {
    private fun grey(b: BufferedImage): Triple<IntArray, Int, Int> {
        val px = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)
        val g = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
        return Triple(g, b.width, b.height)
    }

    @Test fun theLeafPictureIsNoCover() {
        // The test picture as the phone shrinks it for the finder (240 on the long side, a plain filtered scale)
        val img = ImageIO.read(javaClass.classLoader!!.getResource("cover/leaf_blobs_240.png"))
        val (g, w, h) = grey(img)
        // The finder still sees a circle there (as on the phone): the rim check is what says no
        assertNotNull(CoverCrop.detect(g, w, h))
        assertFalse(CoverCrop.isCover(g, w, h))
    }

    /** A dark disc on noisy ground, as in [CoverCropTest]. */
    private fun disc(w: Int, h: Int, cx: Int, cy: Int, r: Int, noise: Int = 20, seed: Int = 1): IntArray {
        val rnd = Random(seed)
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val base = if (hypot((x - cx).toDouble(), (y - cy).toDouble()) <= r) 70 else 170
            (base + rnd.nextInt(-noise, noise + 1)).coerceIn(0, 255)
        }
    }

    /**
     * A lid with a grid design and a bright frame on noisy ground (as [CoverCropTest]), seen at a slant ([slant] short /
     * long axis).
     */
    private fun lid(slant: Float, seed: Int): Triple<IntArray, Int, Int> {
        val w = 240; val h = 180
        val b = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val rnd = Random(seed)
        for (y in 0 until h) for (x in 0 until w) { val v = 110 + rnd.nextInt(-20, 21); b.setRGB(x, y, Color(v, v, v).rgb) }
        val rx = 55; val ry = (55 * slant).toInt(); val cx = 120; val cy = 90
        g.clip = java.awt.geom.Ellipse2D.Float((cx - rx).toFloat(), (cy - ry).toFloat(), 2f * rx, 2f * ry)
        g.color = Color(60, 60, 64); g.fillRect(0, 0, w, h)
        g.color = Color(100, 100, 100); g.stroke = BasicStroke(2f)
        for (k in -rx until rx step 8) { g.drawLine(cx + k, 0, cx + k, h); g.drawLine(0, cy + k, w, cy + k) }
        g.clip = null
        g.color = Color(150, 150, 150); g.stroke = BasicStroke(3f)
        g.drawOval(cx - rx, cy - ry, 2 * rx, 2 * ry)
        g.dispose()
        return grey(b)
    }

    @Test fun coversStillLookLikeCovers() {
        assertTrue(CoverCrop.isCover(disc(200, 160, 100, 80, 60), 200, 160))
        assertTrue(CoverCrop.isCover(disc(240, 180, 140, 95, 50, seed = 3), 240, 180))
        for (seed in 1..3) for (slant in listOf(1f, 0.9f)) {
            val (g, w, h) = lid(slant, seed)
            assertTrue("lid $slant $seed", CoverCrop.isCover(g, w, h))
        }
    }

    @Test fun noCoverInNoiseOrARectangle() {
        val rnd = Random(7)
        assertFalse(CoverCrop.isCover(IntArray(200 * 160) { 128 + rnd.nextInt(-20, 21) }, 200, 160))
        val rect = IntArray(200 * 160) { i -> val x = i % 200; val y = i / 200; if (x in 40..160 && y in 20..140) 60 else 180 }
        assertFalse(CoverCrop.isCover(rect, 200, 160))
    }
}
