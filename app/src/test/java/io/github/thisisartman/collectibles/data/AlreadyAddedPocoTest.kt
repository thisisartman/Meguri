package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/**
 * The Poco check of the merged 0.8.4 build (2026-12-27): Already added never showed. Meguri's own cut copies of the C001
 * cover and the Kurosu stamp, byte for byte, were shown as new photos, because only each stored photo's picture before
 * the cut was looked at; and two copies of the C001 cover in one batch, with the same second, were both offered A001.
 *
 * Real image bytes: a gallery photo is drawn and saved as a JPEG; it is stored as Meguri stores a photo it cuts (the
 * picture before the cut and the cut copy, each saved again at quality 85: JPEG here for Meguri's WebP, which the JVM
 * cannot write); then the copy's very bytes, and copies saved again, go through Already added.
 */
class AlreadyAddedPocoTest {
    /** A stamp on lit paper, as photographed: mostly near-even paper, the stamp at [cx], [cy]. */
    private fun photo(cx: Double = 0.5, cy: Double = 0.5, w: Int = 1600, h: Int = 1200, text: String = "STAMP"): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.paint = GradientPaint(0f, 0f, Color(236, 230, 214), w.toFloat(), h.toFloat(), Color(214, 206, 188))
        g.fillRect(0, 0, w, h)
        val r = (0.28 * h).toInt()
        val x = (w * cx).toInt() - r
        val y = (h * cy).toInt() - r
        g.color = Color(160, 30, 45)
        g.stroke = BasicStroke(r / 9f)
        g.drawOval(x, y, r * 2, r * 2)
        g.font = Font(Font.SANS_SERIF, Font.BOLD, r / 3)
        g.drawString(text, x + r / 3, y + r + r / 8)
        g.fillRect(x + r / 2, y + r / 3, r, r / 6)
        g.fillOval(x + r * 4 / 5, y + r * 3 / 2 - r / 8, r * 2 / 5, r / 4)
        g.dispose()
        return img
    }

    private fun jpegBytes(img: BufferedImage, quality: Float): ByteArray {
        val out = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        writer.output = ImageIO.createImageOutputStream(out)
        writer.write(null, IIOImage(img, null, null), writer.defaultWriteParam.apply {
            compressionMode = ImageWriteParam.MODE_EXPLICIT
            compressionQuality = quality
        })
        writer.dispose()
        return out.toByteArray()
    }

    private fun read(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))

    /**
     * The look as the phone works it out: the picture read at [PictureLook.sampleSize] (the decoder averaging each
     * step-by-step block, as JPEG and WebP decoders do when asked for a power-of-two step), then [PictureLook.of].
     */
    private fun look(bytes: ByteArray): Long? {
        val img = read(bytes)
        val s = PictureLook.sampleSize(img.width, img.height)
        val w = img.width / s
        val h = img.height / s
        val px = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)
        val grey = IntArray(w * h) { i ->
            val x0 = (i % w) * s
            val y0 = (i / w) * s
            var sum = 0
            for (y in y0 until y0 + s) for (x in x0 until x0 + s) sum += PictureLook.grey(px[y * img.width + x])
            sum / (s * s)
        }
        return PictureLook.of(w, h, grey)
    }

    /** Meguri's cut copy of a stamp photo: the stamp cut out square around its ring and made a little bolder. */
    private fun cut(whole: BufferedImage): BufferedImage {
        val side = (0.66 * whole.height).toInt()
        val x0 = whole.width / 2 - side / 2
        val y0 = whole.height / 2 - side / 2
        val out = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until side) for (x in 0 until side) {
            val c = Color(whole.getRGB(x0 + x, y0 + y))
            fun boost(v: Int) = ((v - 128) * 1.3 + 128).toInt().coerceIn(0, 255)
            out.setRGB(x, y, Color(boost(c.red), boost(c.green), boost(c.blue)).rgb)
        }
        return out
    }

    // The C001 cover as stored: photo pc on find fc of card c001, cut (its picture before the cut kept)
    private val gallery = jpegBytes(photo(), 0.95f)
    private val storedOriginal = jpegBytes(read(gallery), 0.85f)
    private val storedCopy = jpegBytes(cut(read(gallery)), 0.85f)
    private val otherStored = jpegBytes(photo(0.35, 0.4, text = "OTHER"), 0.85f)
    private val photos = listOf(
        Photo("pc", "fc", "app:photos/pc-a1.webp", PhotoKind.MANHOLE, createdAt = 1L, originalUri = "app:photos/pc.orig.webp"),
        Photo("po", "fo", "app:photos/po.webp", PhotoKind.STAMP, createdAt = 2L),
        // A photo whose file is gone is never looked at
        Photo("pm", "fo", "app:photos/pm.webp", PhotoKind.STAMP, createdAt = 3L, missing = true),
    )
    private val itemOf = mapOf("fc" to "c001", "fo" to "a001")
    private val looks: Map<String, Long?> = mapOf(
        "app:photos/pc-a1.webp" to look(storedCopy),
        "app:photos/pc.orig.webp" to look(storedOriginal),
        "app:photos/po.webp" to look(otherStored),
        "app:photos/pm.webp" to look(storedCopy),
    )
    private val stored = AddPhotos.storedLooks(photos, itemOf, looks)

    @Test fun `the cut copy and the picture before the cut are each looked at`() {
        assertEquals(listOf("app:photos/pc.orig.webp", "app:photos/pc-a1.webp"), AddPhotos.lookAddresses(photos[0]))
        assertEquals(listOf("app:photos/po.webp"), AddPhotos.lookAddresses(photos[1]))
        assertEquals(emptyList<String>(), AddPhotos.lookAddresses(photos[2]))
        // The cut copy does not look like the picture before the cut: only its own look can find it
        assertTrue(PictureLook.apart(look(storedCopy)!!, look(storedOriginal)!!) > PictureLook.SAME)
    }

    @Test fun `Meguri's own cut copy, byte for byte, is already added`() {
        val incoming = storedCopy.copyOf()
        assertEquals(AddPhotos.Already("c001", byLook = true), AddPhotos.alreadyIn("meguri_t_8_c001_cut.jpg", incoming.size.toLong(), look(incoming), stored))
    }

    @Test fun `copies saved again at 92 and 85 are already added`() {
        // From the picture before the cut, as the gallery photo saved again at 92, then that copy saved again at 85
        val q92 = jpegBytes(read(storedOriginal), 0.92f)
        val q85 = jpegBytes(read(q92), 0.85f)
        for (b in listOf(q92, q85, jpegBytes(read(storedCopy), 0.92f), gallery)) {
            assertEquals(AddPhotos.Already("c001", byLook = true), AddPhotos.alreadyIn(null, null, look(b), stored))
        }
    }

    @Test fun `another photo is not already added`() {
        val other = jpegBytes(photo(0.62, 0.55, text = "KUROSU"), 0.92f)
        assertNull(AddPhotos.alreadyIn(null, null, look(other), stored))
    }

    @Test fun `a picture is read by power-of-two steps, never under 256 px on its long side`() {
        assertEquals(8, PictureLook.sampleSize(4000, 3000))
        assertEquals(8, PictureLook.sampleSize(3000, 4000))
        assertEquals(4, PictureLook.sampleSize(1600, 1200))
        assertEquals(2, PictureLook.sampleSize(512, 300))
        assertEquals(1, PictureLook.sampleSize(511, 300))
        assertEquals(1, PictureLook.sampleSize(72, 54))
    }

    @Test fun `the looks cache keeps only looks worked out, under a new name`() {
        assertTrue(LookCache.FILE !in LookCache.OLD)
        // A line from the first build ("-" for a look it could not work out) is no look: it is worked out again
        val kept = LookCache.parse(sequenceOf("pc\t-", "app:photos/pc.webp\tfffffffffffffffe", "bad line", "app:photos/x.webp\tzz"))
        assertEquals(mapOf("app:photos/pc.webp" to -2L), kept)
        val text = LookCache.format(linkedMapOf("app:photos/a.webp" to 255L, "app:photos/b.webp" to null))
        assertEquals("app:photos/a.webp\tff\n", text)
        assertEquals(mapOf("app:photos/a.webp" to 255L), LookCache.parse(text.lineSequence()))
    }

    // ---- Two copies of the C001 cover in one batch go to C001 by time, as one does ----

    private fun at(day: Int, h: Int, m: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, h, m) }.timeInMillis

    private val known = listOf(
        PhotoSuggest.Known("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", code = "15-210-A001"),
        PhotoSuggest.Known("b001", ItemType.MANHOLE_CARD, "十日町市 B001", "Tokamachi-shi B001", code = "15-210-B001"),
        PhotoSuggest.Known("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", code = "15-210-C001"),
    )
    private val spots = listOf(
        AddPhotos.Spot("a001", ItemType.MANHOLE_CARD, "十日町市 A001", "Tokamachi-shi A001", 37.132612, 138.613829),
        AddPhotos.Spot("b001", ItemType.MANHOLE_CARD, "十日町市 B001", "Tokamachi-shi B001", 37.2, 138.7),
        AddPhotos.Spot("c001", ItemType.MANHOLE_CARD, "十日町市 C001", "Tokamachi-shi C001", 37.141477, 138.755929),
    )
    private val c001Find = Acquisition("fc", "c001", at(22, 11, 17), via = Via.MANUAL, createdAt = at(22, 11, 17))
    private val c001Photo = Photo("pc", "fc", "content://pc", PhotoKind.MANHOLE, at(22, 11, 43), createdAt = at(22, 11, 43))
    private val coverAt = at(22, 11, 43) + 20_000L
    private fun times() = AddPhotos.findTimes(listOf(c001Find), listOf(c001Photo), listOf(coverAt))

    private fun cover(uri: String, text: String, look: Long?) = AddPhotos.withLook(
        AddPhotos.build(SharedPhoto(uri, takenAt = coverAt), text, false, null, known, cover = true), cover = true, preview = null)
        .copy(look = look)

    @Test fun `one C001 cover goes to C001 by time`() {
        val p = AddPhotos.placeByPosition(listOf(cover("c1", "国宝.\n十日町", look(storedCopy))), spots, times()).single()
        assertEquals("c001", p.chosen?.itemId)
    }

    @Test fun `two copies of the C001 cover with the same second both go to C001, not A001`() {
        val a = look(storedCopy)
        val b = look(jpegBytes(read(storedCopy), 0.85f))
        val ps = AddPhotos.placeByPosition(listOf(cover("c1", "国宝.\n十日町", a), cover("c2", "十日町!\n国宝.", b)), spots, times())
        for (p in ps) {
            assertEquals(p.uri, "c001", p.chosen?.itemId)
            assertEquals(AddPhotos.Why.VISIT, p.chosen?.why)
            assertNull(p.problem)
        }
    }

    @Test fun `two different pictures with the same second still tell nothing by their time`() {
        val ps = AddPhotos.placeByPosition(
            listOf(cover("c1", "十日町", look(storedCopy)), cover("c2", "十日町", look(otherStored))), spots, times())
        for (p in ps) {
            assertNull(p.pick)
            assertEquals(AddPhotos.Section.CHECK, p.section)
        }
        // Without looks, as before: the same second is copied or saved together
        val unknown = AddPhotos.placeByPosition(listOf(cover("c1", "十日町", null), cover("c2", "十日町", null)), spots, times())
        assertTrue(unknown.all { it.pick == null })
    }
}
