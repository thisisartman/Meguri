package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Covers seen at a slant and oval stamps on the owner's own photos (2026-12-22). Only runs when ELLIPSE_PHOTOS names a
 * folder of upright JPEG or PNG pictures named `cover_<photo id>` (a manhole cover photo, uncut) or `stamp_<photo id>`
 * (a stamp or goshuin photo, uncut); writes a report and each find drawn on the photo to ELLIPSE_OUT (default: an "out"
 * folder beside it).
 *
 * The reference (test resource ellipse/owner_photos_2026-12-22.csv, checked by eye on the drawn finds) holds, for each
 * photo it names, what the app makes of it: a cover's rim (centre and long half axis as shares of the picture's long
 * side, axis ratio, or `circle` when it is cut as before, or `none` when the editor opens) and a stamp's shape. Each
 * cover at a slant and oval stamp must come out within 0.03 of its ratio and 3% of its centre; every photo it names
 * must keep its result (on 2026-12-22 the only change among the 91 stamp-slot photos, 56 stamps and 35 card photos, was
 * the Matsudai oval, kept whole before). A slanted cover cut as the app cuts it must be round within 3% when looked at again.
 */
class EllipsePhotosTest {
    private fun argb(b: BufferedImage) = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)

    private fun scaled(src: BufferedImage, w: Int, h: Int): BufferedImage {
        val o = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        o.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(src, 0, 0, w, h, null); dispose()
        }
        return o
    }

    /** As the phone shrinks a photo: halving steps, then one last scale, to [long] on the long side. */
    private fun shrink(page: BufferedImage, long: Int): BufferedImage {
        val s = long.toFloat() / max(page.width, page.height)
        val w = max(1, (page.width * s).toInt()); val h = max(1, (page.height * s).toInt())
        var cur = page
        while (cur.width / 2 >= w && cur.height / 2 >= h) cur = scaled(cur, cur.width / 2, cur.height / 2)
        return if (cur.width == w && cur.height == h) cur else scaled(cur, w, h)
    }

    private data class Ref(val kind: String, val result: String, val cx: Float, val cy: Float, val a: Float, val ratio: Float)

    private fun references(): Map<String, Ref> {
        val text = javaClass.classLoader!!.getResource("ellipse/owner_photos_2026-12-22.csv")!!.readText()
        return text.lines().filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("photo,") }.associate { line ->
            val c = line.split(",")
            fun f(i: Int) = c.getOrNull(i)?.toFloatOrNull() ?: 0f
            c[0] to Ref(c[1], c[2], f(3), f(4), f(5), f(6))
        }
    }

    @Test fun ellipsesOnRealPhotos() {
        val dir = System.getenv("ELLIPSE_PHOTOS")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val out = System.getenv("ELLIPSE_OUT")?.let(::File) ?: File(dir.parentFile, "out")
        out.mkdirs()
        val refs = references()
        val report = StringBuilder("photo,kind,result,cx,cy,a,ratio,angle,ratio after cut,rim traced,ms,check\n")
        val failed = ArrayList<String>()
        val files = dir.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png") }!!.sortedBy { it.name }
        for (f in files) {
            val name = f.nameWithoutExtension
            val kind = name.substringBefore("_")
            val img = ImageIO.read(f)
            val started = System.nanoTime()
            var result: String; var e: Ellipse? = null; var long = 1; var afterRatio: Float? = null; var trace = ""; var traced: Ellipse? = null
            var drawn: BufferedImage
            if (kind == "cover") {
                val small = shrink(img, 240); long = max(small.width, small.height)
                val px = argb(small)
                val gray = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
                e = CoverCrop.plan(gray, small.width, small.height)
                result = when { e == null -> "none"; e.ratio < CoverCrop.SLANT -> "slant"; else -> "circle" }
                drawn = small
                CoverCrop.raw(gray, small.width, small.height)?.first?.let { c ->
                    CoverCrop.tilted(gray, small.width, small.height, c)?.let { t -> trace = "%.3f %s".format(t.e.ratio, if (t.sure) "sure" else "unsure"); traced = t.e }
                }
                // A slanted cover cut as the app cuts it: its rim looked at again must be round within 3%
                if (result == "slant") {
                    val side = (2 * e!!.a * 1.25f).roundToInt()
                    val after = CoverCrop.plan(CoverCrop.roundOut(gray, small.width, small.height, e, side), side, side)
                    afterRatio = after?.ratio
                    if (after == null || after.ratio < 0.97f) failed += "$name: after the cut the rim is ${after?.ratio ?: "not found"}"
                }
            } else {
                val small = shrink(img, 480); long = max(small.width, small.height)
                val plan = StampShape.stampPlan(argb(small), small.width, small.height)
                result = when {
                    plan == null -> "whole"
                    plan.page != null -> "page-" + plan.shape.name.lowercase()
                    plan.straighten -> "straightened"
                    else -> plan.shape.name.lowercase()
                }
                e = if (plan?.page == null) plan?.ellipse?.of(small.width.toFloat(), small.height.toFloat()) else null
                drawn = small
            }
            val ms = (System.nanoTime() - started) / 1_000_000
            val ref = refs[name]
            val check = when {
                ref == null -> "no reference"
                ref.result != result -> "FAIL: ${ref.result} expected, $result found"
                (result == "slant" || result == "oval") && e != null -> {
                    val off = max(abs(e.cx / long - ref.cx), abs(e.cy / long - ref.cy))
                    if (abs(e.ratio - ref.ratio) > 0.03f || off > 0.03f) "FAIL: ratio %.3f (ref %.3f), centre off %.3f".format(e.ratio, ref.ratio, off) else "ok"
                }
                else -> "ok"
            }
            if (check.startsWith("FAIL")) failed += "$name: $check"
            report.append("$name,$kind,$result,${e?.let { "%.4f,%.4f,%.4f,%.3f,%.1f".format(it.cx / long, it.cy / long, it.a / long, it.ratio, Math.toDegrees(it.angle.toDouble())) } ?: ",,,,"},${afterRatio?.let { "%.3f".format(it) } ?: ""},$trace,$ms,$check\n")
            // The find drawn on the photo, to look at by eye
            if (e != null) {
                val copy = BufferedImage(drawn.width, drawn.height, BufferedImage.TYPE_INT_RGB)
                copy.createGraphics().apply {
                    drawImage(drawn, 0, 0, null)
                    color = Color.MAGENTA; stroke = BasicStroke(2f)
                    val xs = IntArray(72); val ys = IntArray(72)
                    for (k in 0 until 72) { val (x, y) = e.point(2 * Math.PI * k / 72); xs[k] = x.roundToInt(); ys[k] = y.roundToInt() }
                    drawPolygon(xs, ys, 72)
                    // The rim as traced, sure or not
                    traced?.let { t ->
                        color = Color.CYAN; stroke = BasicStroke(1f)
                        for (k in 0 until 72) { val (x, y) = t.point(2 * Math.PI * k / 72); xs[k] = x.roundToInt(); ys[k] = y.roundToInt() }
                        drawPolygon(xs, ys, 72)
                    }
                    dispose()
                }
                ImageIO.write(copy, "jpg", File(out, "$name.jpg"))
            }
        }
        File(out, "report.csv").writeText(report.toString())
        assertTrue("Owner's photos not found as before:\n" + failed.joinToString("\n"), failed.isEmpty())
    }
}
