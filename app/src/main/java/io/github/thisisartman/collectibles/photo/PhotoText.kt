package io.github.thisisartman.collectibles.photo

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import io.github.thisisartman.collectibles.data.PhotoSuggest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Reads the text on photos on the phone (#206), with the same Japanese reader as Scan a card and the notebook. The
 * reader comes from Play services and downloads once; it is asked for first, as Scan a card does, so a fresh phone
 * doesn't leave every photo unsorted. Each photo is read as it is and once cleaned ([StampFind.clean]), as a faint
 * stamp may only read cleaned.
 */
class PhotoText private constructor(private val reader: TextRecognizer) : AutoCloseable {
    /**
     * What a photo says, and its size as read; empty text when it can't be opened or read. From a [read] with
     * `deep`: [cover] when it looks like a manhole cover (a clear circle, no card, no stamp on paper), and [preview]
     * a picture of the card in it, cut and turned upright, when one was found (a file in the app's cache).
     */
    data class Read(
        val text: String, val width: Int, val height: Int, val cover: Boolean = false, val preview: String? = null,
        /** From a [read] with `deep`: a stamp found on paper by its shape ([StampCrop.plan]), with no card or cover. */
        val stamp: Boolean = false,
        /**
         * From a [read] with `deep`: a manhole card, cut from the photo or told by what it prints, its code or the cover's
         * position ([io.github.thisisartman.collectibles.data.PhotoSuggest.isCard]), whatever its frame colour.
         */
        val card: Boolean = false,
    )

    /**
     * [deep] (Add photos, round 6 on the phone): also a card in the photo cut and turned upright, then read (a card
     * lying on its side in its box was never read); whether it is a manhole cover; and a stamp with no name read yet
     * cut by its shape and read turned in steps and unrolled round its edge ([stampText]).
     */
    suspend fun read(
        context: Context, uri: Uri, deep: Boolean = false,
        // When the turning and unrolling may stop: by default once a name of any kind is read; Add photos stops only at a
        // name it can place, so a misread name does not stop the passes that would read the real one (round 10)
        named: (String) -> Boolean = ::namesSomething,
    ): Read = withContext(Dispatchers.Default) {
        val bmp = decode(context, uri, LONG_SIDE) ?: return@withContext Read("", 0, 0)
        val plain = text(bmp)
        // The card cut flat and upright, as Add photos saves it: its code reads there when it doesn't on the photo
        val card = if (deep) runCatching { uprightCard(bmp) }.getOrNull() else null
        val cardText = card?.let { text(it) }.orEmpty()
        val preview = card?.let { c -> runCatching { writePreview(context, uri, c) }.getOrNull().also { c.recycle() } }
        // A stamp on paper, found by its shape: the photo starts on Stamp in Add photos (round 9 on the phone: stamp
        // photos with no name read started on Other)
        // A stamp is one ink: a photo of many colours is a cover, card or poster, whatever its shape (Poco check of
        // addphotos3: the coloured C001 cover was taken for a stamp)
        val stampFound = deep && card == null && !manyInks(bmp) && runCatching { StampCrop.plan(bmp) != null }.getOrDefault(false)
        // A cover only with no card in it, by its frame or by what the card prints (Poco check of 0.8.5: red and yellow
        // framed cards, their code or position read, were filed as covers)
        // and only by a rim that runs round its circle (second Poco pass: green leaves under a Goshuin were a cover)
        val cover = deep && card == null && !stampFound && !PhotoSuggest.isCard(false, plain) && runCatching {
            !CardTrim.looksLikeCard(bmp) && CoverCrop.looksLikeCover(bmp)
        }.getOrDefault(false)
        val s = min(1f, CLEAN_SIDE.toFloat() / max(bmp.width, bmp.height))
        val small = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true) else bmp
        val px = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
        val cleaned = runCatching { Bitmap.createBitmap(StampFind.cleanForReading(px, small.width, small.height), small.width, small.height, Bitmap.Config.ARGB_8888) }.getOrNull()
        val more = cleaned?.let { text(it) }.orEmpty()
        // A stamp's name runs round its edge (owner, 2026-12-22: 十日町駅 on a round stamp, 道の駅まつだいふるさと会館 on an
        // oval read as nothing): with no name read, the cleaned photo is read turned a quarter, a half and three
        // quarters, so each part of the ring is read the right way up once
        val turned = if (named(plain + "\n" + more + "\n" + cardText)) emptyList() else (cleaned ?: small).let { src ->
            listOf(90f, 180f, 270f).mapNotNull { deg ->
                runCatching {
                    val m = android.graphics.Matrix().apply { postRotate(deg) }
                    val r = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
                    text(r).also { r.recycle() }
                }.getOrNull()
            }
        }
        val sofar = (listOf(plain, more, cardText) + turned).filter { it.isNotBlank() }
        // A stamp whose name is still not read: cut by its shape and read on its own (round 6 on the phone)
        val stamp = if (deep && card == null && !cover && !named(sofar.joinToString("\n"))) runCatching { stampText(bmp, named) }.getOrDefault(emptyList()) else emptyList()
        val all = (sofar + stamp).filter { it.isNotBlank() }.joinToString("\n")
        // A code or position read in a later pass (the photo turned) makes it a card too, never a cover
        val isCard = deep && PhotoSuggest.isCard(card != null, all)
        Read(all, bmp.width, bmp.height, cover && !isCard, preview, stamp = stampFound && !cover && !isCard, card = isCard).also {
            if (small !== bmp) small.recycle()
            cleaned?.recycle()
            bmp.recycle()
        }
    }

    /**
     * Whether the text already holds a name to go on: a station, a roadside station or a card code; 道の駅 alone is not
     * one ([io.github.thisisartman.collectibles.data.ReadName.namesSomething]).
     */
    private fun namesSomething(t: String): Boolean = io.github.thisisartman.collectibles.data.ReadName.namesSomething(t)

    /** Whether [bmp] has more than one ink in its middle ([StampInk]): a cover, card or poster, not a stamp on paper. */
    private fun manyInks(bmp: Bitmap): Boolean = runCatching {
        val s = StampInk.SIDE.toFloat() / max(bmp.width, bmp.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true) else bmp
        val w = small.width; val h = small.height
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== bmp) small.recycle()
        StampInk.manyInks(px, w, h)
    }.getOrDefault(false)

    /** The card in [bmp] cut flat ([CardTrim]) and turned upright ([CardUpright]), or null when no whole card is found. */
    private fun uprightCard(bmp: Bitmap): Bitmap? {
        val (corners, why) = CardTrim.corners(bmp)
        if (corners == null || why != CardTrim.Result.OK) return null
        val cut = CardTrim.trim(bmp, corners) ?: return null
        return CardUpright.turned(cut, CardUpright().turn(cut))
    }

    /** [card] written small to the app's cache for the review's thumbnail; its file address. */
    private fun writePreview(context: Context, uri: Uri, card: Bitmap): String? {
        val dir = java.io.File(context.cacheDir, "addphotos").apply { mkdirs() }
        val f = java.io.File(dir, "card-" + Integer.toHexString(uri.toString().hashCode()) + ".jpg")
        val s = min(1f, 512f / max(card.width, card.height))
        val small = if (s < 1f) Bitmap.createScaledBitmap(card, max(1, (card.width * s).toInt()), max(1, (card.height * s).toInt()), true) else card
        f.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (small !== card) small.recycle()
        return Uri.fromFile(f).toString()
    }

    /**
     * A stamp's name read off the stamp itself (round 6 on the phone: Kurosu Ten's and Matsudai's names, round their
     * edge, were not read): the stamp cut by its shape ([StampCrop.cut]) on white, read turned every 30 degrees until a
     * name is read, then for a round or oval stamp its edge unrolled both ways ([RingUnwrap.strips]). The texts read.
     */
    private fun stampText(bmp: Bitmap, named: (String) -> Boolean): List<String> {
        StampCrop.plan(bmp) ?: return emptyList()
        val cut = StampCrop.cut(bmp) ?: return emptyList()
        val w = cut.width; val h = cut.height
        val raw = IntArray(w * h).also { cut.getPixels(it, 0, w, 0, 0, w, h) }
        cut.recycle()
        val shape = CutShape.of(w, h) { x, y -> (raw[y * w + x] ushr 24) and 0xFF }
        // On white: the reader sees a clear pixel as black
        val px = IntArray(raw.size) { i ->
            val c = raw[i]; val a = (c ushr 24) and 0xFF
            fun mix(ch: Int) = (((c shr ch) and 0xFF) * a + 255 * (255 - a)) / 255
            (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
        }
        val flat = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        val out = mutableListOf<String>()
        try {
            for (deg in 0 until 360 step 30) {
                val t = if (deg == 0) text(flat) else runCatching {
                    val m = android.graphics.Matrix().apply { postRotate(deg.toFloat()) }
                    val r = Bitmap.createBitmap(flat, 0, 0, w, h, m, true)
                    val c = Bitmap.createBitmap(r.width, r.height, Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(c).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(r, 0f, 0f, null) }
                    r.recycle()
                    text(c).also { c.recycle() }
                }.getOrDefault("")
                if (t.isNotBlank()) out += t
                if (named(out.joinToString("\n"))) return out
            }
            if (shape == CutShape.Shape.CIRCLE || shape == CutShape.Shape.OVAL) {
                val o = RingUnwrap.outline(w, h) { x, y -> (raw[y * w + x] ushr 24) and 0xFF } ?: return out
                for (s in RingUnwrap.strips(px, w, h, o[0], o[1], o[2], o[3])) {
                    val b = Bitmap.createBitmap(s.px, s.w, s.h, Bitmap.Config.ARGB_8888)
                    val t = text(b)
                    b.recycle()
                    if (t.isNotBlank()) out += t
                }
            }
        } finally {
            flat.recycle()
        }
        return out
    }

    private fun text(bmp: Bitmap): String = runCatching { Tasks.await(reader.process(InputImage.fromBitmap(bmp, 0))).text }.getOrDefault("")

    override fun close() = reader.close()

    companion object {
        private const val LONG_SIDE = 2000
        private const val CLEAN_SIDE = 1200

        /** The reader, once Play services has it (asked for and waited on, at most a while); off the main thread. */
        suspend fun open(context: Context): PhotoText = withContext(Dispatchers.Default) {
            val r = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            runCatching {
                Tasks.await(ModuleInstall.getClient(context).installModules(ModuleInstallRequest.newBuilder().addApi(r).build()), 60, java.util.concurrent.TimeUnit.SECONDS)
            }
            PhotoText(r)
        }

        private fun decode(context: Context, uri: Uri, longSide: Int): Bitmap? = runCatching {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val s = longSide.toFloat() / max(info.size.width, info.size.height)
                if (s < 1f) d.setTargetSize(max(1, (info.size.width * s).toInt()), max(1, (info.size.height * s).toInt()))
            }
        }.getOrNull()
    }
}
