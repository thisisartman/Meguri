package io.github.thisisartman.collectibles.data

/**
 * A manhole cover photographed for a card you have not collected (owner, 2026-12-31): the photo is a find of its own,
 * "Manhole cover photographed", shown on the card's page with the cover in its Manhole cover square, but the card stays
 * to get until the card itself is added or Collect is tapped. Such a find has a quantity of 0 (no card got this time),
 * so no schema change is needed and an older app still reads it; everything that says "collected" counts only finds
 * with a quantity ([counts]). The card's own photo landing on it makes it a find like any other ([collects]). Pure,
 * for tests.
 */
object CoverFind {
    /** The quantity a cover find has: nothing collected this time. */
    const val QUANTITY = 0

    /** Whether a find collects its thing: every find but a cover find. */
    fun counts(f: Acquisition): Boolean = f.quantity > QUANTITY

    /** Whether a photo of [kind] for a thing of [type] starts a cover find: a cover photo of a manhole card not collected. */
    fun starts(type: ItemType?, kind: String, collected: Boolean): Boolean =
        type == ItemType.MANHOLE_CARD && kind == PhotoKind.MANHOLE && !collected

    /**
     * Whether a photo filed as [role] on a cover find of a thing of [type] collects it: the card itself (its Card square,
     * or 0.3's card photo). Another cover, a location or any other photo leaves it a cover find.
     */
    fun collects(type: ItemType?, role: String): Boolean =
        type != ItemType.MANHOLE_CARD || role == PhotoKind.STAMP || role == PhotoKind.PROOF || role == PhotoBundle.CARD

    /** A cover find at [at], as [FindChoice.newFind] makes any find, with no card counted. */
    fun newFind(id: String, itemId: String, at: Long?, timed: Boolean, now: Long): Acquisition =
        FindChoice.newFind(id, itemId, at, timed, now).copy(quantity = QUANTITY)
}
