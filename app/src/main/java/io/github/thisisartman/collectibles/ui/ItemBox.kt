package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line

/** What a tag line's icon shows: a line, or a note. */
enum class TagIcon { LINE, NOTE }

/**
 * One line of the box beside the top picture (owner, round 3, 2026-12-22): when collected, one tag or note line, the
 * location (city and prefecture only), and for a goshuin its price. A line with nothing to show is left out.
 */
sealed interface BoxLine {
    data class Collected(val day: Long) : BoxLine
    /** [more]: lines left out after the first 4 of a station's or stamp's lines, shown as "+N more" (owner, 2027-01-02). */
    data class Tag(val text: String, val icon: TagIcon, val more: Int = 0) : BoxLine {
        /**
         * The names, and the count as [moreText] words it (null for none), shown apart: only the names are cut in a
         * narrow box, the count stays whole (Poco, Ueno, 2027-01-02: "+6 more" was cut off behind an ellipsis).
         */
        fun parts(moreText: (Int) -> String): Pair<String, String?> = text to more.takeIf { it > 0 }?.let(moreText)
    }
    data class Location(val city: String?, val prefecture: String?) : BoxLine
    data class Price(val yen: Int) : BoxLine
    /** A manhole card's series as a badge, with its code, on the tag line (owner, 2026-12-30). */
    data class Series(val badge: String, val code: String?) : BoxLine
}

/** A district town or village, a city, or a ward, town or village at the start of an address with its prefecture taken off. */
private val CITY_IN_ADDRESS = Regex("""^\s*(\S+?郡\S+?[町村]|\S+?市|\S+?[区町村])""")

/** The city from the item's municipality, else read from its address after the prefecture ("新潟県十日町市旭町" reads 十日町市). */
internal fun cityOf(municipality: String?, address: String?, prefecture: String?): String? =
    municipality?.trim()?.takeIf { it.isNotEmpty() }
        ?: address?.trim()?.let { a -> prefecture?.let { a.removePrefix(it) } ?: a }?.let { CITY_IN_ADDRESS.find(it)?.groupValues?.get(1) }

/**
 * The box's lines for [p], top to bottom under the name. [hereLines] are the lines through the place (a station's),
 * [linesOf] each stamp's own lines by item id. The day collected is the first find's ([finds], else the rows' own
 * first-find day). The tag line: a station's lines, a stamp's line, an Ekitag's line, a manhole card's series, else the
 * first line of the notes. The location is the city and prefecture; the catalogue has no English city names, so in
 * English the prefecture alone. The price is a goshuin's listed price ([io.github.thisisartman.collectibles.data.Item.priceYen],
 * owner 2026-12-30), never what a find cost.
 */
fun boxLines(p: PageOf, finds: List<FindWithPhotos>, hereLines: List<Line>, linesOf: Map<String, List<Line>>, ja: Boolean): List<BoxLine> {
    val things = pageThings(p)
    val main = mainRow(p).item
    fun lineName(l: Line) = if (ja) l.nameJa else l.nameRomaji ?: l.nameJa
    val joiner = if (ja) "・" else ", "
    val ids = things.map { it.item.id }.toSet()
    val collected = if (things.any { it.collected }) {
        finds.filter { it.find.itemId in ids }.mapNotNull { it.find.acquiredAt }.minOrNull()
            ?: things.filter { it.collected }.mapNotNull { it.firstAt ?: it.lastAt }.minOrNull()
    } else null
    // At most 4 lines by name, as the Info tab folds them (Ueno has 10), the rest counted
    fun linesTag(ls: List<Line>): BoxLine.Tag? = ls.takeIf { it.isNotEmpty() }?.let {
        val f = foldLines(it.map { l -> LineLabel(l, l.colour) }, open = false)
        BoxLine.Tag(f.shown.joinToString(joiner) { l -> lineName(l.line) }, TagIcon.LINE, f.more)
    }
    val tag: BoxLine? = when {
        p is PageOf.APlace && p.place.kind == PlaceKind.STATION -> linesTag(hereLines)
        main.type == ItemType.EKI_STAMP -> linesTag(linesOf[main.id].orEmpty())
        main.type == ItemType.EKITAG ->
            main.lineName?.let { n -> BoxLine.Tag(hereLines.firstOrNull { it.nameJa == n || it.nameRomaji == n }?.let(::lineName) ?: n, TagIcon.LINE) }
        main.type == ItemType.MANHOLE_CARD && !main.series.isNullOrBlank() -> BoxLine.Series(main.series.trim(), main.code)
        else -> main.notes?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
            ?.takeUnless { isStationTip(it) }?.let { BoxLine.Tag(it, TagIcon.NOTE) }
    }
    val pref = main.prefecture?.trim()?.takeIf { it.isNotEmpty() }
    val city = if (ja) cityOf(main.municipality, main.address, pref) else null
    val location = if (pref != null || city != null) BoxLine.Location(city, pref) else null
    val price = things.singleOrNull { it.item.type == ItemType.GOSHUIN }?.item?.priceYen?.let { BoxLine.Price(it) }
    return listOfNotNull(collected?.let { BoxLine.Collected(it) }, tag, location, price)
}

/**
 * A type mark in the box: the place kind first, drawn as a rounded square ([placeKind]), then a circle per kind of
 * collectible there (owner, round 3). [key] is the place kind's name in lower case, an [ItemType] name, or
 * "custom:<category id>" for a category of your own. [type] and [place] say which icon and colour to draw.
 */
data class TypeMark(
    val key: String,
    val placeKind: Boolean,
    val collected: Int,
    val toCollect: Int,
    val type: ItemType? = null,
    val place: PlaceKind? = null,
    val sample: ItemRow? = null,
) {
    /** Counts show only where there is more than one of that kind at the place. */
    val showCounts: Boolean get() = !placeKind && collected + toCollect > 1
}

/**
 * The type marks for [p]. A place page: its kind, then each kind of collectible there, counted as the Collectibles grid
 * counts them ([pageThings]; the roadside station or Spot that is the place itself is the place mark). One collectible:
 * the kind of its place, when it has one, then its own kind. A lone manhole card has only its circle.
 */
fun typeMarks(p: PageOf): List<TypeMark> {
    val place = when (p) { is PageOf.APlace -> p.place; is PageOf.One -> p.at }
    val things = pageThings(p).filter { !isPlaceItself(it.item.type) }
    val placeMark = place?.let { TypeMark(it.kind.name.lowercase(), placeKind = true, collected = 0, toCollect = 0, place = it.kind) }
    val kinds = things.groupBy(::kindKey).map { (k, l) ->
        TypeMark(k, placeKind = false, collected = l.count { it.collected }, toCollect = l.count { !it.collected && !it.noneHere }, type = l.first().item.type, sample = l.first())
    }
    return listOfNotNull(placeMark) + kinds
}

/** A collectible's kind as the type marks and the Collectibles tab's filters key it: its type, or its category of your own. */
fun kindKey(r: ItemRow): String =
    if (r.item.type == ItemType.CUSTOM && r.item.customTypeId != null) "custom:" + r.item.customTypeId else r.item.type.name

/** Info's Price row (Task 5.4): the listed price, or Unknown with Add price beside it. */
sealed interface PriceRow {
    data class Known(val yen: Int) : PriceRow
    data object Unknown : PriceRow
}

/**
 * The Price row of [row]: its listed price (owner, 2026-12-30: one price field, the listed price), collected or not, so
 * Add price is offered before a visit too. A find's own cost is what was paid that time, never the listed price.
 */
@Suppress("UNUSED_PARAMETER")
fun priceRow(row: ItemRow, finds: List<FindWithPhotos>): PriceRow = row.item.priceYen?.let { PriceRow.Known(it) } ?: PriceRow.Unknown

/** Which kinds show a Price row on Info: a goshuin, as on the box (Round 5). */
fun hasPriceRow(type: ItemType): Boolean = type == ItemType.GOSHUIN
