package io.github.thisisartman.collectibles.photo

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import io.github.thisisartman.collectibles.data.CardCode

/**
 * A card cut flat, turned the right way up and its code read, as Scan does (owner, 2026-12-16: a card shot upside
 * down stayed upside down). A manhole card prints its code top right: the card is read as it is and turned 180
 * degrees, and turned so the code sits there. Runs the text reader on the calling thread: call it off the main one.
 */
class CardUpright {
    /** The code read off the card, `NN-NNN-ANNN`; null when none was read. */
    var code: String? = null
        private set

    /** Degrees to turn [card] clockwise so it stands upright: 0 when no code was read. */
    fun turn(card: Bitmap): Int {
        val reader = runCatching { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) }.getOrNull() ?: return 0
        try {
            for (deg in listOf(0, 180)) {
                val found = runCatching { Tasks.await(reader.process(InputImage.fromBitmap(card, deg))) }.getOrNull() ?: return 0
                val c = CardCode.findAll(found.text).firstOrNull() ?: continue
                code = c
                val box = found.textBlocks.flatMap { it.lines }.firstOrNull { CardCode.findAll(it.text).isNotEmpty() }?.boundingBox
                    ?: return deg
                return (deg + CardCode.turnToTopRight(box.exactCenterX(), box.exactCenterY(), card.width.toFloat(), card.height.toFloat())) % 360
            }
            return 0
        } finally {
            reader.close()
        }
    }

    companion object {
        /** [bmp] turned [degrees] clockwise, as a new bitmap ([bmp] recycled); [bmp] itself when [degrees] is 0. */
        fun turned(bmp: Bitmap, degrees: Int): Bitmap {
            if (degrees % 360 == 0) return bmp
            val m = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
            return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also { if (it !== bmp) bmp.recycle() }
        }
    }
}
