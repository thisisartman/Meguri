package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind

/**
 * Photos already in the book cut as a photo coming in is now (owner, 2026-12-18: "auto boost and autocrop etc for
 * existing photos"): a card found, cut flat, turned upright and made clear; a stamp cut to its shape and boosted; a
 * goshuin cut to its page; a cover cut to its circle; an Ekitag screenshot cut to its stamp. The cut is the import's
 * own ([PhotoStore.cut]), from the photo's kept original, or from the photo as it is, which is then kept as its
 * original, so the edit screen's Reset brings it back. The sums are here, pure, for tests; the pass is
 * [io.github.thisisartman.collectibles.data.CollectionRepository.recutPhotos].
 *
 * It runs once after each update and again after a restore, after [PhotoTidy], off the main thread. A photo edited by
 * hand ([byHand]) is never touched. A photo is cut only when the app is sure, as on the way in ([PhotoSort.sure]);
 * else it stays as it is. A photo it cut gets a name of its own ([PhotoNames.auto]) and is never cut twice; a photo it
 * left is listed ([LOOKED]), so a pass stopped halfway goes on where it was.
 */
object PhotoRecut {
    /** The version the pass last finished on; a restore clears it ([forget]). */
    const val RAN = "photo_recut_ran"

    /** The photos looked at and left as they are by the pass for [LOOKED_FOR]. */
    const val LOOKED = "photo_recut_looked"
    const val LOOKED_FOR = "photo_recut_looked_for"

    /** What a restore clears, so the restored book is looked at again on the next start. */
    val forget = listOf(RAN, LOOKED, LOOKED_FOR)

    /** The kinds the app cuts on the way in. Place and Other photos stay whole ([PhotoTidy] files Other photos first). */
    private val KINDS = setOf(PhotoKind.STAMP, PhotoKind.GOSHUIN, PhotoKind.MANHOLE, PhotoKind.EKITAG)

    /**
     * The finders' own version ([CardTrim], [CoverCrop], [StampShape]): raise it with every change to how cards, covers or stamps are found, so the pass looks
     * again at the photos it left (owner, 2026-12-20: dev builds all carry one version name, and the Sado-shi cards a
     * new finder cuts were never looked at again). A photo the pass cut has a name of its own and is not cut twice.
     * 3 (2026-12-22): covers seen at a slant made round, oval stamps cut as ovals, slanted pages flattened.
     */
    const val FINDER = 3

    /** What the pass is run for: the app's version ([version]) and the card finder's ([FINDER]). */
    fun key(version: String, finder: Int = FINDER): String = "$version f$finder"

    /** Whether the pass is due: not yet finished for this [key]. */
    fun due(ran: String?, key: String): Boolean = ran != key

    /**
     * Whether the photo was edited by hand: saved in the edit screen (its last edit is kept, Boost image was set, or
     * the picture has an edit's name, as one saved before edits were kept has).
     */
    fun byHand(p: Photo): Boolean = p.lastEdit != null || p.cleaned != null || PhotoNames.isEdited(p.contentUri, p.id)

    /** What the pass cuts from ([uri]), and the original to keep first ([keepFirst]; null when one is kept already). */
    data class Source(val uri: String, val keepFirst: String?)

    /**
     * Where the pass cuts [p], a photo of a thing of [type], from, or null to leave it: only the app's own copy as it
     * came in (not a gallery address, not a cut the pass made, never a photo edited by hand), of a kind the app cuts.
     * With a kept original ([originalExists]), the original; an Ekitag with one was made again already (0.8.3). With
     * none, the photo itself, which is kept as its original first; but not one the app may have cut already
     * ([mayBeCut]), as cutting it again would cut a cut.
     */
    fun source(p: Photo, type: ItemType, originalExists: Boolean, contentExists: Boolean): Source? {
        if (p.missing || !contentExists || p.role !in KINDS || byHand(p)) return null
        if (p.contentUri != PhotoNames.copy(p.id)) return null
        val o = p.originalUri
        return when {
            o != null -> if (originalExists && p.role != PhotoKind.EKITAG) Source(o, null) else null
            mayBeCut(p, type) -> null
            else -> Source(p.contentUri, p.contentUri)
        }
    }

    /** Covers were first cut to their circle on the way in on 2026-11-08 (21:00 JST, 0.3.0-beta.9). */
    const val COVERS_CUT_SINCE = 1_794_139_200_000L

    /** Cards were first trimmed, and Ekitag screenshots cut, on 2026-11-09 (01:00 JST). */
    const val CARDS_CUT_SINCE = 1_794_153_600_000L

    /** Stamps were first cut to their shape, and goshuin to their page, on 2026-11-26 (01:00 JST, #188). */
    const val STAMPS_CUT_SINCE = 1_795_622_400_000L

    /**
     * Whether a photo with no original may be a cut already: one the app made itself, with no picture name (a notebook
     * page's stamp, cut on the page), or one added between the day the app began cutting its kind and the day it began
     * keeping originals ([EditOriginal.ORIGINALS_SINCE]). Since then every cut keeps its original, so a photo of a
     * kind the app cuts with none was kept whole: the app wasn't sure, or the photo came in uncut (Add photos).
     */
    fun mayBeCut(p: Photo, type: ItemType): Boolean {
        if (p.displayName == null) return true
        if (p.createdAt >= EditOriginal.ORIGINALS_SINCE) return false
        val since = when {
            p.role == PhotoKind.MANHOLE -> COVERS_CUT_SINCE
            PhotoSort.isCardType(type) || p.role == PhotoKind.EKITAG -> CARDS_CUT_SINCE
            else -> STAMPS_CUT_SINCE
        }
        return p.createdAt >= since
    }

    /** Whether the sort of the picture agrees with the photo's kind and cuts it: the pass never moves a photo. */
    fun fits(role: String, d: PhotoSort.Decision): Boolean = d.kind == role && d.crop != PhotoSort.Crop.NONE

    /** [p] as the pass leaves it after cutting it to [uri] from [s]. */
    fun applied(p: Photo, s: Source, uri: String): Photo = p.copy(contentUri = uri, originalUri = s.keepFirst ?: p.originalUri)
}

/**
 * The small Boost image mark on a photo (owner, 2026-12-18: "when boost applied, need indicator"). On as the edit
 * screen's switch starts ([EditFilter.startsOn]): as saved there, else on a stamp the app cleans
 * ([io.github.thisisartman.collectibles.data.PhotoBundle.cropsStamp]) that it cut, which is a stamp with its original kept.
 * Pure, for tests.
 */
object BoostMark {
    fun on(type: ItemType, role: String, cleaned: Boolean?, hasOriginal: Boolean): Boolean =
        EditFilter.startsOn(io.github.thisisartman.collectibles.data.PhotoBundle.cropsStamp(type, role), cleaned, hasOriginal)

    fun on(type: ItemType, p: Photo): Boolean = on(type, p.role, p.cleaned, p.originalUri != null)
}
