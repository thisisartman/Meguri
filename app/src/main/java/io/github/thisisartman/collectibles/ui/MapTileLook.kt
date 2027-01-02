package io.github.thisisartman.collectibles.ui

import kotlin.math.max
import kotlin.math.pow

/**
 * The map's markers in look C, "Tile" (owner's pick, 2026-12-31): rounded squares like the book's tiles. Collected is
 * a tile filled in the kind's colour; not collected is a tile in the card colour with a dashed edge in the kind's
 * colour, as the book's empty squares, so the two differ by pattern and not by colour alone. Pictures (from zoom 14)
 * are the same rounded square, with a check tag when collected. A group is a pill with its count in gold and up to
 * three kind colours under it.
 *
 * Sizes in dp at the full 40 dp tile; a smaller tile (the 26 dp markers on a map inside a card) scales them, except
 * the edge, which stays [EDGE_DP] at every size so the dashes still read. No Android here, so the sizes and
 * colour rules can be checked in plain unit tests; [MapMarkers] draws from them.
 */
object MapTileLook {
    const val TILE_DP = 40f
    const val CARD_TILE_DP = 26f
    /** Corner radius at the full tile (the mockup's 12 on 40). */
    const val RADIUS_DP = 12f
    /** The kind-colour edge: about 3 dp, or the dashes of a not-collected tile do not read on a phone. */
    const val EDGE_DP = 3f
    const val DASH_DP = 5f
    const val GAP_DP = 3.5f
    /** Room around the tile for its shadow and a picture's check tag, which sits 4 dp past the corner. */
    const val PAD_DP = 4f
    const val TAG_DP = 18f
    /** The icon's share of the tile: filled, then outlined. */
    const val ICON_FILLED = 0.55f
    const val ICON_OUTLINED = 0.52f

    const val GROUP_W_DP = 56f
    const val GROUP_H_DP = 44f
    const val GROUP_RADIUS_DP = 14f
    const val GROUP_EDGE_DP = 2f
    const val KIND_DOT_DP = 5f
    const val KIND_STEP_DP = 8f
    /** The kind dots' centre, below the pill's middle; the count sits above it. */
    const val KIND_DOT_Y_DP = 11f
    const val MAX_KINDS = 3

    /** Ink on a filled tile and on the check tag: whichever of these two reads better on the kind's colour. */
    const val INK_DARK = 0xFF17151F.toInt()
    const val INK_LIGHT = 0xFFF4F0E8.toInt()

    /** One marker's sizes in pixels. [bitmapPx] is the whole image: the tile plus [padPx] on every side. */
    data class Tile(
        val tilePx: Float, val padPx: Float, val bitmapPx: Int, val radiusPx: Float, val edgePx: Float,
        /** Dash and gap lengths for the edge, or null for a solid edge (collected). */
        val dash: FloatArray?,
        val tagPx: Float, val iconPx: Float,
    )

    /** A tile of [sizePx] (40 dp on a full map) on a screen of [density] px per dp. */
    fun tile(sizePx: Int, density: Float, collected: Boolean): Tile {
        val s = sizePx / (TILE_DP * density)
        val edge = EDGE_DP * density
        val pad = PAD_DP * s * density
        return Tile(
            tilePx = sizePx.toFloat(),
            padPx = pad,
            bitmapPx = Math.round(sizePx + 2 * pad),
            radiusPx = RADIUS_DP * s * density,
            edgePx = edge,
            dash = if (collected) null else floatArrayOf(DASH_DP * s * density, GAP_DP * s * density),
            tagPx = TAG_DP * s * density,
            iconPx = sizePx * if (collected) ICON_FILLED else ICON_OUTLINED,
        )
    }

    /** A group's pill in pixels, for a tile of [sizePx]: width, height, corner radius, edge, and the image's padding. */
    data class Group(val wPx: Float, val hPx: Float, val radiusPx: Float, val edgePx: Float, val padPx: Float, val dotPx: Float, val stepPx: Float, val dotYPx: Float) {
        val bitmapW: Int get() = Math.round(wPx + 2 * padPx)
        val bitmapH: Int get() = Math.round(hPx + 2 * padPx)
    }

    fun group(sizePx: Int, density: Float): Group {
        val k = sizePx / TILE_DP
        return Group(GROUP_W_DP * k, GROUP_H_DP * k, GROUP_RADIUS_DP * k, max(GROUP_EDGE_DP * k, 1.5f * density), PAD_DP * k,
            KIND_DOT_DP * k, KIND_STEP_DP * k, KIND_DOT_Y_DP * k)
    }

    /** The kind colours a group shows: each colour once, in the order given, no more than [MAX_KINDS]. */
    fun groupKinds(colours: List<Int>): List<Int> = colours.distinct().take(MAX_KINDS)

    /** Dark or light ink on [colour], whichever has the higher contrast. */
    fun inkOn(colour: Int): Int = if (contrast(colour, INK_DARK) >= contrast(colour, INK_LIGHT)) INK_DARK else INK_LIGHT

    /** WCAG contrast ratio of two opaque colours. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (max(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun luminance(c: Int): Double {
        fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch((c shr 16) and 0xFF) + 0.7152 * ch((c shr 8) and 0xFF) + 0.0722 * ch(c and 0xFF)
    }

    /**
     * Groups and their kinds. A map group knows only what its items add up to, set when the map's source is made, so
     * each item carries a slot number: the built-in kinds by their place in ItemType, your own categories after them
     * up to [SLOTS] (any beyond share the CUSTOM slot). Each group sums a 1 per slot, and its image name is
     * [GROUP_IMAGE] and one 0 or 1 per slot, for "has items of this kind".
     */
    const val SLOTS = 24
    const val GROUP_IMAGE = "grp|"

    /** Slots for your own categories, by id, after the [builtIns] built-in kinds; any past [SLOTS] get none. */
    fun customSlots(ids: Collection<String>, builtIns: Int): Map<String, Int> =
        ids.sorted().take(maxOf(0, SLOTS - builtIns)).withIndex().associate { (i, id) -> id to builtIns + i }

    /** The image name of a group holding items in [slots]. */
    fun groupImage(slots: Set<Int>): String = GROUP_IMAGE + (0 until SLOTS).joinToString("") { if (it in slots) "1" else "0" }

    /**
     * The colours a group named [image] shows: its kinds in slot order, each colour once, at most [MAX_KINDS]. Null
     * for an image name that is not a group's.
     */
    fun groupColours(image: String, colourOf: (Int) -> Int?): List<Int>? {
        if (!image.startsWith(GROUP_IMAGE)) return null
        val flags = image.removePrefix(GROUP_IMAGE)
        return groupKinds(flags.indices.filter { flags[it] == '1' }.mapNotNull(colourOf))
    }
}
