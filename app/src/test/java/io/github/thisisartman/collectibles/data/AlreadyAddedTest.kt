package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/**
 * Already added in Add photos (owner, 2026-12-26): a photo in Meguri already shows as Already added and is left out of
 * Add, found by its source (the file's name and size) or by its look ([PictureLook]); Add anyway adds it like any other.
 * The pictures are drawn here and saved as real JPEGs, so a re-encoded copy is a real one.
 */
class AlreadyAddedTest {
    /** A stamp on paper: a ring with text inside, at [cx], [cy] of radius [r], turned [turn] degrees, on a lit page. */
    private fun stamp(cx: Double = 0.5, cy: Double = 0.5, r: Double = 0.3, turn: Double = 0.0, w: Int = 800, h: Int = 600, light: Int = 0): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.paint = GradientPaint(0f, 0f, Color(235, 228 - light, 210), w.toFloat(), h.toFloat(), Color(190 + light / 2, 180, 160 - light))
        g.fillRect(0, 0, w, h)
        g.transform = AffineTransform.getRotateInstance(Math.toRadians(turn), w * cx, h * cy)
        val rr = (r * h).toInt()
        val x = (w * cx).toInt() - rr
        val y = (h * cy).toInt() - rr
        g.color = Color(170, 30, 40)
        g.stroke = BasicStroke(rr / 8f)
        g.drawOval(x, y, rr * 2, rr * 2)
        g.fillRect(x + rr / 2, y + rr / 3, rr, rr / 5)
        g.font = Font(Font.SANS_SERIF, Font.BOLD, rr / 3)
        g.drawString("STAMP", x + rr / 3, y + rr + rr / 6)
        g.fillOval(x + rr - rr / 6, y + rr * 3 / 2 - rr / 6, rr / 3, rr / 3)
        g.dispose()
        return img
    }

    private fun jpeg(img: BufferedImage, quality: Float, scale: Double = 1.0): BufferedImage {
        val w = (img.width * scale).toInt()
        val h = (img.height * scale).toInt()
        val small = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        small.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(img, 0, 0, w, h, null)
            dispose()
        }
        val out = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        writer.output = ImageIO.createImageOutputStream(out)
        writer.write(null, IIOImage(small, null, null), writer.defaultWriteParam.apply {
            compressionMode = ImageWriteParam.MODE_EXPLICIT
            compressionQuality = quality
        })
        writer.dispose()
        return ImageIO.read(ByteArrayInputStream(out.toByteArray()))
    }

    private fun look(img: BufferedImage): Long? {
        val px = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)
        return PictureLook.of(img.width, img.height, IntArray(px.size) { PictureLook.grey(px[it]) })
    }

    private fun shot(uri: String, already: AddPhotos.Already? = null, addAnyway: Boolean = false) = AddPhotos.P(
        uri, SharedPhoto(uri, takenAt = 1_000L), screenshot = false, read = null, tagDate = null,
        cands = listOf(AddPhotos.Cand("a001", "十日町市 A001", "Tokamachi-shi A001", AddPhotos.Why.CODE)), pick = 0,
        kind = PhotoKind.STAMP, date = 1_000L, problem = null, already = already, addAnyway = addAnyway,
    )

    private val before = mapOf("a001" to AddPhotos.Before(ItemType.MANHOLE_CARD, null))

    @Test fun `the same file, by its name and size, is already added`() {
        val stored = listOf(AddPhotos.Stored("c001", "IMG_1.jpg", 2_000L), AddPhotos.Stored("a001", "IMG_2.jpg", 3_456L))
        assertEquals(AddPhotos.Already("a001", byLook = false), AddPhotos.alreadyIn("IMG_2.jpg", 3_456L, null, stored))
        // Same name, another size: another picture; unknown on either side is never the same
        assertNull(AddPhotos.alreadyIn("IMG_2.jpg", 3_457L, null, stored))
        assertNull(AddPhotos.alreadyIn(null, 3_456L, null, stored))
        assertNull(AddPhotos.alreadyIn("IMG_3.jpg", null, null, listOf(AddPhotos.Stored("a001", "IMG_3.jpg", null))))
    }

    @Test fun `a copy saved again smaller is known by its look`() {
        val original = stamp()
        val copy = jpeg(original, quality = 0.3f, scale = 0.45)
        val a = look(original)!!
        val b = look(copy)!!
        assertTrue("apart ${PictureLook.apart(a, b)}", PictureLook.apart(a, b) <= PictureLook.SAME)
        // A file of another name and size: found by look only
        val stored = listOf(AddPhotos.Stored("c001", null, null, look(stamp(0.3, 0.4, 0.2, 30.0))), AddPhotos.Stored("a001", null, null, a))
        assertEquals(AddPhotos.Already("a001", byLook = true), AddPhotos.alreadyIn("IMG_9.jpg", 99L, b, stored))
    }

    @Test fun `another photo of the same stamp is not already added`() {
        val first = look(stamp())!!
        // The same stamp taken again: from a little to the side, nearer, a little turned, in other light
        for (other in listOf(stamp(0.62, 0.55, 0.34, 8.0, light = 20), stamp(0.4, 0.45, 0.25, -12.0), stamp(0.5, 0.5, 0.3, 0.0, w = 600, h = 800))) {
            val l = look(jpeg(other, 0.8f))!!
            assertTrue("apart ${PictureLook.apart(first, l)}", PictureLook.apart(first, l) > PictureLook.SAME)
            assertNull(AddPhotos.alreadyIn(null, null, l, listOf(AddPhotos.Stored("a001", "IMG_1.jpg", 10L, first))))
        }
    }

    @Test fun `a flat picture has no look, so two blank pages never match`() {
        val blank = BufferedImage(100, 80, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply { color = Color(240, 240, 240); fillRect(0, 0, 100, 80); dispose() }
        }
        assertNull(look(blank))
        assertNull(PictureLook.of(5, 5, IntArray(25) { it * 10 }))
    }

    @Test fun `a photo already added shows at the foot as Already added and Add leaves it out`() {
        val ps = listOf(shot("x", AddPhotos.Already("a001", byLook = false)), shot("y"), shot("z", AddPhotos.Already("a001", byLook = true)))
        val rows = AddPhotos.plan(ps, before)
        assertEquals(listOf(AddPhotos.Outcome.NEW, AddPhotos.Outcome.ALREADY, AddPhotos.Outcome.ALREADY), rows.map { it.outcome })
        // Each its own row, never with the item's other photo
        assertEquals(listOf(1, 1, 1), rows.map { it.photos })
        assertTrue(rows.drop(1).all { it.line == AddPhotos.Line.Already })
        assertEquals(1, AddPhotos.addCount(rows))
        assertFalse(rows.filter { it.outcome == AddPhotos.Outcome.ALREADY }.any(AddPhotos::adds))
        // Nothing else to add: the count is 0, not the photos already added
        assertEquals(0, AddPhotos.addCount(AddPhotos.plan(listOf(ps[0]), before)))
    }

    @Test fun `Add anyway adds it like any other photo`() {
        val p = shot("x", AddPhotos.Already("a001", byLook = false))
        assertEquals(AddPhotos.Section.ALREADY, p.section)
        val anyway = p.copy(addAnyway = true)
        assertFalse(anyway.leftOut)
        assertEquals(AddPhotos.Section.READY, anyway.section)
        val rows = AddPhotos.plan(listOf(anyway, shot("y")), before)
        // With the item's other photo, in New, and counted
        assertEquals(AddPhotos.Outcome.NEW, rows.single().outcome)
        assertEquals(2, AddPhotos.addCount(rows))
        assertTrue(AddPhotos.adds(rows.single()))
        // Skip still wins, and Put back brings it back as Already added
        assertEquals(AddPhotos.Section.SKIPPED, p.copy(skipped = true).section)
        assertEquals(AddPhotos.Section.ALREADY, p.copy(skipped = true).copy(skipped = false).section)
    }

    @Test fun `the log says a photo is already added and why`() {
        val line = AddPhotos.logLines(1, 2, shot("x", AddPhotos.Already("a001", byLook = true)), AddPhotos.Outcome.ALREADY, ItemType.MANHOLE_CARD)[0]
        assertTrue(line, line.startsWith("Photo 1/2: already added, Tokamachi-shi A001, same look,"))
        assertTrue(line, line.endsWith(", card"))
        val bySource = AddPhotos.logLines(1, 1, shot("y", AddPhotos.Already("a001", false)))[0]
        assertTrue(bySource, bySource.startsWith("Photo 1/1: already added, Tokamachi-shi A001, same file,"))
    }
}
