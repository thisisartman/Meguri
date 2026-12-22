package io.github.thisisartman.collectibles.photo

/**
 * The frame a remembered edit reopens in (round 7 on the phone: the Matsudai oval stamp still opened in Free). Its
 * crop had been saved in Free in round 6, when the editor opened oval stamps in Free by mistake, and the remembered
 * edit wins over how the photo was cut. So a stamp (not a card, whose Free is its own corners) whose edit was saved by
 * an earlier version ([EditMemory.legacy]) in Free opens in Oval when it is round or oval: cut so ([cut]), or found so
 * in its kept original ([roundStamp], only asked when needed). Oval keeps the same four corners, so the oval sits
 * inside the box the person saved. An edit saved from this version on opens as saved, Free included. Pure, for tests.
 *
 * Since 0.8.4 the editor has no Oval button: "OVAL" is Circle with Free ([EditFrame.named]), its corners and so its
 * ellipse kept.
 */
object EditReopen {
    fun frame(memory: EditMemory, stamp: Boolean, cut: CutShape.Shape, roundStamp: () -> Boolean): String {
        if (!memory.legacy || memory.frame != "FREE" || !stamp || memory.quad == null) return memory.frame
        val round = cut == CutShape.Shape.CIRCLE || cut == CutShape.Shape.OVAL || roundStamp()
        return if (round) "OVAL" else memory.frame
    }

    /** Whether a stamp plan found a round or oval stamp. */
    fun isRound(shape: StampShape.Shape?, hasEllipse: Boolean): Boolean =
        hasEllipse || shape == StampShape.Shape.ROUND || shape == StampShape.Shape.OVAL
}
