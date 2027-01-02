package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.CollectibleGroups
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.isCardKind

/**
 * Item pages, Phase 4 (plan 2026-12-21; owner, 2026-12-22 to 2026-12-30): one page for every place and every
 * collectible. Pure rules only; `ItemPageScreen` arranges what they return.
 *
 * A page is either a place ([APlace]: Info, its collectibles, Photos) or one collectible ([One]: Info, Photos). Every
 * place is a place page, however many collectibles it holds (a station, a roadside station, a temple with one goshuin);
 * a collectible gets a page of its own when it is opened by itself (from a grid, a list, a find, an alert) at a place
 * holding more than it, and a card alone at its spot has no place page at all.
 */
sealed interface PageOf {
    data class APlace(val place: Place) : PageOf
    /** One collectible; [at] is the place it is at, null for a card alone at its spot. */
    data class One(val row: ItemRow, val at: Place?) : PageOf
}

/** The page's tabs. No Visit, Yours, Hand-out or Card tab (retired, owner 2026-12-22). */
enum class Tab { INFO, COLLECTIBLES, PHOTOS }

/** What a place's middle tab is called, after what it holds. */
enum class CollectiblesName { STAMPS_AND_EKITAGS, STAMPS, CARDS, COLLECTIBLES }

/** Where the top picture sits: beside the box, across the top over it, or an empty slot with "Add a photo". */
enum class TopLayout { SIDE, WIDE, EMPTY }

/** The bottom bar's buttons. */
enum class BarAction { COLLECT, CALL, SHARE, ADD_PHOTO, REPORT }

/** The picture beside the box takes at most this share of the page's width (owner, round 1, 2026-12-22). */
const val SIDE_MAX_FRACTION = 0.5f

/**
 * Square pictures always sit beside the box (round stamps, Ekitags), even where half the phone's width is a little
 * narrower than the box is tall: the drawn rounds put them there.
 */
const val SQUARE_SITS_BESIDE = 1f

/** The drawn top box is this tall on a phone, in dp. */
const val TOP_BOX_DP = 200

/** A card alone at its spot: a page for the card, with no place page (its hand-out spot is only an address). */
private fun loneCard(place: Place): Boolean =
    place.things.size == 1 && place.anchor.let { isCardKind(it.item.type, null) }

/** Things that are the place itself, not something collected there: a roadside station, a Spot. */
internal fun isPlaceItself(type: ItemType): Boolean = type == ItemType.ROADSIDE_STATION || type == ItemType.PLACE

/**
 * The page for [place], opened for [openId] (the item route) or for the place (null, the place route). A collectible
 * opened by itself gets its own page where the place holds more than it (a station's stamp is never the station);
 * at a place holding only it, its page is the place page. A roadside station or a Spot is the place itself, so it
 * opens the place page. An id not at the place opens the place.
 */
fun pageOf(place: Place, openId: String?): PageOf {
    if (loneCard(place)) return PageOf.One(place.anchor, null)
    val row = openId?.let { id -> place.things.firstOrNull { it.item.id == id } } ?: return PageOf.APlace(place)
    // A roadside station or a Spot is the place itself: opened by itself, it opens its place page
    if (isPlaceItself(row.item.type)) return PageOf.APlace(place)
    return if (place.things.size > 1 || place.kind == PlaceKind.STATION) PageOf.One(row, place) else PageOf.APlace(place)
}

fun tabs(p: PageOf): List<Tab> = when (p) {
    is PageOf.APlace -> listOf(Tab.INFO, Tab.COLLECTIBLES, Tab.PHOTOS)
    is PageOf.One -> listOf(Tab.INFO, Tab.PHOTOS)
}

/** A station's middle tab is "Stamps and Ekitags" (owner, 2026-12-26); other places name what they hold. */
fun collectiblesTabName(p: PageOf.APlace): CollectiblesName {
    if (p.place.kind == PlaceKind.STATION) return CollectiblesName.STAMPS_AND_EKITAGS
    val groups = p.place.things.map { CollectibleGroups.of(it.item.type) }.distinct()
    // A goshuin is in the Stamps group but is not called a stamp
    val goshuin = p.place.things.any { it.item.type == ItemType.GOSHUIN }
    return when (groups.singleOrNull()) {
        CollectibleGroup.STAMPS -> if (goshuin) CollectiblesName.COLLECTIBLES else CollectiblesName.STAMPS
        CollectibleGroup.CARDS -> CollectiblesName.CARDS
        else -> CollectiblesName.COLLECTIBLES
    }
}

/** Every page opens on Info, collected or not (owner, 2026-12-26). */
@Suppress("UNUSED_PARAMETER")
fun openingTab(p: PageOf, collected: Boolean): Tab = Tab.INFO

/**
 * Where Back goes on a page's tab (owner, 2026-12-31): from any tab but Info, to Info; on Info, null, and Back leaves
 * the page as before. Anything open over the page (a sheet, a dialog, the photo viewer, the tour) closes first.
 */
fun tabBack(tab: Tab): Tab? = if (tab == Tab.INFO) null else Tab.INFO

/**
 * The top picture's place (owner, round 1: "anything that goes beyond 50% of the width gets fit into the top as a
 * wide image"). A picture sits beside the box when its shape is no wider than the slot beside it, half the page wide
 * and the box tall, or square; otherwise it goes across the top with the box below. No picture: an empty slot.
 * [screenDp] is the page's width, so a tablet's wider page lets wider pictures sit beside.
 */
fun topLayout(widthPx: Int?, heightPx: Int?, screenDp: Int, boxDp: Int = TOP_BOX_DP): TopLayout {
    if (widthPx == null || heightPx == null || widthPx <= 0 || heightPx <= 0) return TopLayout.EMPTY
    val slot = maxOf(SQUARE_SITS_BESIDE, screenDp * SIDE_MAX_FRACTION / boxDp)
    return if (widthPx.toFloat() / heightPx <= slot) TopLayout.SIDE else TopLayout.WIDE
}

/** The things a place's page counts and collects, in order: what a station shows squares for, else all of them. */
fun pageThings(p: PageOf): List<ItemRow> = when (p) {
    is PageOf.APlace -> if (p.place.kind == PlaceKind.STATION) Places.stationThings(p.place.things) else p.place.things
    is PageOf.One -> listOf(p.row)
}

/** Collected: the collectible is; on a place page, any of its collectibles is. */
fun pageCollected(p: PageOf): Boolean = pageThings(p).any { it.collected }

/**
 * What the page is about: the collectible; on a place page the thing that is the place itself (a roadside station or a
 * Spot), else its first thing (a station's first stamp). Its details fill Info, and Report and Edit act on it.
 */
fun mainRow(p: PageOf): ItemRow = when (p) {
    is PageOf.One -> p.row
    is PageOf.APlace -> p.place.things.firstOrNull { isPlaceItself(it.item.type) } ?: pageThings(p).first()
}

/** What Collect in the bar collects: the collectible; on a place page the first thing still to collect. */
fun collectTarget(p: PageOf): ItemRow? = when (p) {
    is PageOf.One -> p.row
    is PageOf.APlace -> pageThings(p).firstOrNull { !it.collected && !it.noneHere } ?: pageThings(p).firstOrNull { !it.collected }
}

/** What Add photo in the bar adds to: the collectible; on a place page the main thing once collected, else the first collected. */
fun photoTarget(p: PageOf): ItemRow = when (p) {
    is PageOf.One -> p.row
    is PageOf.APlace -> mainRow(p).takeIf { it.collected } ?: pageThings(p).firstOrNull { it.collected } ?: mainRow(p)
}

/**
 * The bottom bar (spec, layout 2; Round 5): before collecting Call (when there is a number), Report and Collect; after,
 * Share, Add photo and Report.
 */
fun barActions(p: PageOf, collected: Boolean, hasPhone: Boolean): List<BarAction> =
    if (collected) listOf(BarAction.SHARE, BarAction.ADD_PHOTO, BarAction.REPORT)
    else listOfNotNull(BarAction.CALL.takeIf { hasPhone }, BarAction.REPORT, BarAction.COLLECT)

/**
 * A place page opened with a find row's ask ([Places.FindFocus]) for one of its collectibles: that collectible, whose
 * own page then opens over it, once. Null when no ask was made for [openArg] or it names nothing at the place.
 */
fun focusTarget(place: Place, openArg: String?): String? =
    Places.FindFocus.takeAsk(openArg)?.let { a -> Places.focusOnOpen(place, openArg, a.anchorToo) }

/** The text Share sends for a collected item: its name, code, place and the day collected, one per line. */
fun shareText(name: String, code: String?, place: String?, collectedLine: String?): String =
    listOfNotNull(name, code?.takeIf { it.isNotBlank() && it != name }, place?.takeIf { it.isNotBlank() && it != name }, collectedLine)
        .joinToString("\n")
