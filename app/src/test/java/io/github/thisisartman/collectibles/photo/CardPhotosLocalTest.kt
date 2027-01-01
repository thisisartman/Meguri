package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.data.AddPhotos
import io.github.thisisartman.collectibles.data.CatalogRow
import io.github.thisisartman.collectibles.data.Csv
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PhotoSuggest
import io.github.thisisartman.collectibles.data.SharedPhoto
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Card photos as Add photos reads them, for a check on the laptop (Poco check of 0.8.5, 2027-01-01: of 10 card photos
 * only one was read). Only runs when CARD_PHOTOS names a folder of upright card photos (PNG or JPEG); nothing of them
 * is kept in the repo. The text the phone's reader read off each photo can't be read here (the reader runs on the
 * phone only): a file NN.txt in CARD_TEXTS, for the photo whose name holds _NN_, stands in for it. Writes one line per
 * photo to CARD_PHOTOS_OUT (default: build/card-photos.txt): what the picture looks like, and what the review makes
 * of it with the app's own catalogue (Niigata and Tokyo cards).
 */
class CardPhotosLocalTest {
    private fun scaled(src: BufferedImage, w: Int, h: Int): BufferedImage {
        val o = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        o.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(src, 0, 0, w, h, null); dispose()
        }
        return o
    }

    /** As [CardTrim]'s shrink: halving steps, then one last scale, to 320 px on the long side. */
    private fun small(page: BufferedImage, side: Int, halving: Boolean): BufferedImage {
        val s = min(1f, side.toFloat() / max(page.width, page.height))
        val w = max(1, (page.width * s).roundToInt()); val h = max(1, (page.height * s).roundToInt())
        var cur = page
        if (halving) while (cur.width / 2 >= w && cur.height / 2 >= h) cur = scaled(cur, cur.width / 2, cur.height / 2)
        return if (cur.width == w && cur.height == h) cur else scaled(cur, w, h)
    }

    private fun argb(b: BufferedImage) = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)

    private fun known(): List<PhotoSuggest.Known> =
        Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).mapNotNull { CatalogRow.from(it).getOrNull() }
            .filter { it.type == ItemType.MANHOLE_CARD }
            .map { PhotoSuggest.Known(it.code!!, it.type, it.nameJa, it.nameRomaji, it.code, it.prefecture) }

    @Test fun readsTheCardPhotos() {
        val dir = System.getenv("CARD_PHOTOS")?.let(::File)
        assumeTrue("CARD_PHOTOS not set", dir != null && dir.isDirectory)
        val texts = System.getenv("CARD_TEXTS")?.let(::File)
        val out = System.getenv("CARD_PHOTOS_OUT")?.let(::File) ?: File("build/card-photos.txt")
        val known = known()
        val lines = mutableListOf<String>()
        for (f in dir!!.listFiles()!!.filter { it.extension.lowercase() in setOf("jpg", "jpeg", "png") }.sortedBy { it.name }) {
            val img = ImageIO.read(f) ?: continue
            val n = Regex("_(\\d\\d)_").find(f.name)?.groupValues?.get(1) ?: f.nameWithoutExtension
            // The picture as PhotoText.read looks at it
            val trim = small(img, 320, halving = true)
            val (corners, why) = CardTrim.find(argb(trim), trim.width, trim.height)
            val cut = corners != null && why == CardTrim.Result.OK
            val cov = small(img, 240, halving = false)
            val grey = argb(cov).map { c -> ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }.toIntArray()
            val circle = CoverCrop.detect(grey, cov.width, cov.height) != null
            // The corners found, as shares of the picture, to draw on it by eye
            val at = corners?.mapIndexed { i, v -> "%.3f".format(v / (if (i % 2 == 0) trim.width else trim.height)) }?.joinToString(",") ?: "-"
            // The text read (NN.txt), and any other reading to try with the same picture (NNb.txt to NNe.txt)
            for (v in listOf("", "b", "c", "d", "e")) {
                val file = texts?.let { File(it, "$n$v.txt") }?.takeIf { it.isFile }
                if (file == null && v.isNotEmpty()) continue
                lines += line("$n$v", file?.readText().orEmpty(), cut, why, circle, at, known, f.name)
            }
        }
        out.parentFile?.mkdirs()
        out.writeText(lines.joinToString("\n") + "\n")
    }

    /** One photo's line: what the review makes of [text] with the picture as found. */
    private fun line(
        n: String, text: String, cut: Boolean, why: CardTrim.Result, circle: Boolean, at: String, known: List<PhotoSuggest.Known>, name: String,
    ): String {
        // As PhotoText.read decides: a cover only with no card frame of any colour, no card cut, and no card printed
        val cover = PhotoSuggest.isCover(circle && why == CardTrim.Result.NO_FRAME, cut, text)
        val card = PhotoSuggest.isCard(cut, text)
        // The review, with the app's catalogue
        val suggestion = PhotoSuggest.suggest(text, false, known)
        val p = AddPhotos.withLook(
            AddPhotos.build(SharedPhoto(name), text, false, suggestion, known, cover = cover, card = card),
            cover, if (cut) "preview" else null, card = card,
        )
        val best = p.cands.firstOrNull()
        val title = when {
            p.chosen != null -> "picked " + (p.chosen!!.nameRomaji ?: p.chosen!!.nameJa)
            best?.inList == true -> "Is it " + (best.nameRomaji ?: best.nameJa) + "? (" + p.cands.size + " offered)"
            else -> p.read ?: p.stampRead ?: "No name read"
        }
        val offered = p.cands.mapNotNull { it.itemId }.joinToString(",")
        return "$n\tlooks=${p.looks ?: "-"}\tkind=${p.kind}\tcut=$cut frame=$why circle=$circle\t$title\tline=${AddPhotos.needsLine(p)}\tcorners=$at\toffered=$offered"
    }
}
