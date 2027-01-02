package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PhotoBundle
import io.github.thisisartman.collectibles.data.PhotoKind

/**
 * Which slot an added photo goes to and how it is cut, from what the photo is and not only from what it was filed
 * as (owner, 2026-11-27: a photo file filed 24 manhole card photos as covers, so they were cut to circles and
 * became the cards' display pictures; "as soon as you detect that it's a card, automatically assign it to the
 * card", and "screenshots should be sorted as Ekitags"). Used by every way a photo comes in: a photo file, photos
 * shared into Meguri, the item page's Add photo and the camera. Pure, for tests.
 *
 * The rules:
 *  - A card item (manhole or dam card): a photo filed as the card (`card`, `stamp`, or 0.3's `proof`) goes to the
 *    Card slot ([PhotoKind.STAMP]). A photo filed as the cover in which a whole card is found goes to the Card slot
 *    too; one with only part of a card's frame stays the cover, kept whole, never cut to a circle (owner, 2026-12-31:
 *    a cover photo never collects the card). A photo with no kind given goes to the Card slot when a whole card is
 *    found. A photo filed as the place stays the place.
 *  - Cut to a circle only a real cover photo: filed as the cover and no card frame in it.
 *  - Cut to the card ([CardTrim]) only when a whole card is found ([CardTrim.Result.OK]); a card that can't be
 *    trimmed is kept whole in the Card slot.
 *  - A station or Ekitag item: a screenshot is the Ekitag (an Ekitag only comes as a screenshot, and a station
 *    stamp is never one), unless it was filed as the place. Elsewhere a screenshot keeps its kind.
 *  - Cut to the stamp by its shape ([StampCrop], #221) every stamp photo of a stamp type (station, Ekitag photo,
 *    roadside station, museum, place, your own types), on every way in (owner, 2026-11-28). A photo given no kind
 *    on such an item that shows a clear stamp on paper ([Facts.stamp]) is the stamp too, except on your own Place
 *    (#296: its stamp is a thing of its own at the place, [io.github.thisisartman.collectibles.data.StampRoute]). A goshuin is cut to its
 *    page ([Crop.PAGE]). Place and other photos (scenery) stay whole. Only a caller that has cut already (a
 *    notebook stamp) says not to ([decide]'s cutStamps).
 */
object PhotoSort {
    /** How the saved copy is cut. */
    enum class Crop { NONE, CIRCLE, CARD, STAMP, EKITAG, PAGE }

    /**
     * What was seen in the picture: [card] is what [CardTrim] made of it (null when it wasn't looked at),
     * [screenshot] is [isScreenshot], and [stamp] says a stamp of a clear shape is on paper in it ([StampCrop.plan];
     * only looked for on a stamp type's photo given no kind, [checksStamp]).
     */
    data class Facts(val card: CardTrim.Result? = null, val screenshot: Boolean = false, val stamp: Boolean = false)

    /**
     * The slot and the cut. [cardCorners]: for [Crop.CARD], the card's corners [CardTrim] found when it looked at the
     * picture, so the cut uses them and the card is not looked for a second time (2026-12-18: up to 400 ms a look).
     */
    data class Decision(val kind: String, val crop: Crop, val cardCorners: List<Float>? = null)

    /**
     * Whether a cut is kept as it is, without asking (owner, 2026-12-16, "instant when sure"): the picture was cut
     * ([cut]), and a card only when its code was read ([cardCode]) and is this card's ([itemCode]; none known counts).
     * New photos open in the edit screen when not sure; photos already in the book are then left as they are ([PhotoRecut]).
     */
    fun sure(crop: Crop, cut: Boolean, cardCode: String?, itemCode: String?): Boolean =
        cut && (crop != Crop.CARD || (cardCode != null && (itemCode == null || cardCode == itemCode)))

    fun isCardType(type: ItemType?) = type == ItemType.MANHOLE_CARD || type == ItemType.DAM_CARD || type == ItemType.PLACE_CARD

    fun isStationType(type: ItemType?) = type == ItemType.EKI_STAMP || type == ItemType.EKITAG

    /** Whether the picture needs looking at for a card frame: a card item's photo not filed as the place. */
    fun checksCard(type: ItemType?, requested: String?): Boolean = isCardType(type) && norm(requested) != PhotoKind.PLACE

    private fun norm(kind: String?): String? = kind?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != PhotoKind.OTHER }

    /**
     * The slot and the cut for a photo of an item of [type], filed as [requested] (null, empty or `other`: no kind
     * given, as in a share or a photo file row without one).
     */
    /** Whether a photo of [type] given no kind ([requested]) is looked at for a stamp ([Facts.stamp]). */
    fun checksStamp(type: ItemType?, requested: String?): Boolean =
        type != null && norm(requested) == null && sortsToStamp(type)

    /**
     * A stamp type whose photo given no kind becomes its stamp when one is seen. Not your own Place (#296, owner
     * 2026-12-01): it has no Stamp square any more, since the stamp is a thing of its own at the place.
     */
    private fun sortsToStamp(type: ItemType) = type != ItemType.PLACE && type != ItemType.EKITAG && PhotoBundle.cropsStamp(type, PhotoKind.STAMP)
    // Nor an Ekitag (owner, 2026-12-31): its own picture is a screenshot, and a stamp on paper is the station's stamp

    fun decide(type: ItemType?, requested: String?, facts: Facts, cutStamps: Boolean = true, asked: Boolean = false): Decision {
        val req = norm(requested)
        val anyFrame = facts.card != null && facts.card != CardTrim.Result.NO_FRAME
        val wholeCard = facts.card == CardTrim.Result.OK
        val kind = when {
            // A Type picked by hand in Add photos is kept, whatever the picture looks like (owner, 2027-01-01); a card
            // is still its Card square on a card, and has no square on anything else
            asked && req != null -> when {
                isCardType(type) && (req == PhotoBundle.CARD || req == PhotoKind.PROOF) -> PhotoKind.STAMP
                !isCardType(type) && req == PhotoBundle.CARD -> PhotoKind.OTHER
                else -> req
            }
            isCardType(type) -> when (req) {
                PhotoKind.PLACE -> PhotoKind.PLACE
                PhotoBundle.CARD, PhotoKind.STAMP, PhotoKind.PROOF -> PhotoKind.STAMP
                // Only a whole card found makes a cover photo the card: part of a frame in a cover photo leaves it the
                // cover, which never collects the card (owner, 2026-12-31: only a card photo collects the card)
                PhotoKind.MANHOLE -> if (wholeCard) PhotoKind.STAMP else PhotoKind.MANHOLE
                null -> if (wholeCard) PhotoKind.STAMP else PhotoKind.OTHER
                else -> req
            }
            isStationType(type) && facts.screenshot && req != PhotoKind.PLACE -> PhotoKind.EKITAG
            req == null && facts.stamp && type != null && sortsToStamp(type) -> PhotoKind.STAMP
            // A card only has its own slot on a card item
            req == PhotoBundle.CARD -> PhotoKind.OTHER
            else -> req ?: PhotoKind.OTHER
        }
        val crop = when {
            kind == PhotoKind.MANHOLE && !anyFrame -> Crop.CIRCLE
            kind == PhotoKind.STAMP && isCardType(type) && wholeCard -> Crop.CARD
            kind == PhotoKind.EKITAG -> Crop.EKITAG
            cutStamps && type != null && PhotoBundle.cutsPage(type, kind) -> Crop.PAGE
            cutStamps && type != null && PhotoBundle.cropsStamp(type, kind) -> Crop.STAMP
            else -> Crop.NONE
        }
        return Decision(kind, crop)
    }

    private val SCREENSHOT_WORDS = listOf("screenshot", "スクリーンショット", "screen_shot", "screen shot")

    /**
     * Whether a picture is a phone screenshot: its file name or folder says so, or it has no camera details
     * (EXIF make and model) and is a phone screen's shape, upright and at least twice as tall as wide.
     */
    fun isScreenshot(name: String?, path: String?, width: Int, height: Int, hasCameraExif: Boolean): Boolean {
        val words = listOfNotNull(name, path).joinToString("/").lowercase()
        if (SCREENSHOT_WORDS.any { words.contains(it) }) return true
        return !hasCameraExif && width > 0 && height >= 2 * width
    }
}
