package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.AutoCover
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PhotoKind
import io.github.thisisartman.collectibles.location.distanceM

/** What a place is, for its icon and its heading under Group by kind (#192). In heading order. */
enum class PlaceKind { STATION, CITY, SHRINE, ROADSIDE, DAM, OTHER }

/** A Spot's own place kind (schema v10), or null: a plain Spot, any other kind of thing, or a value this app doesn't know. */
fun io.github.thisisartman.collectibles.data.Item.spotKind(): PlaceKind? =
    if (type != ItemType.PLACE) null
    else placeKind?.let { k -> PlaceKind.entries.firstOrNull { it.name == k } }?.takeIf { it != PlaceKind.OTHER }

/** The map and list icon for a Spot of [kind]; a city or town, and a plain Spot, keep the Spot pin. */
@androidx.annotation.DrawableRes
fun spotIcon(kind: PlaceKind?): Int = when (kind) {
    PlaceKind.STATION -> io.github.thisisartman.collectibles.R.drawable.ic_type_station
    PlaceKind.SHRINE -> io.github.thisisartman.collectibles.R.drawable.ic_type_shrine
    PlaceKind.ROADSIDE -> io.github.thisisartman.collectibles.R.drawable.ic_type_roadside
    PlaceKind.DAM -> io.github.thisisartman.collectibles.R.drawable.ic_type_dam
    PlaceKind.CITY, PlaceKind.OTHER, null -> io.github.thisisartman.collectibles.R.drawable.ic_type_place
}

/**
 * A place on Nearby's Places view (#192, owner approved round 3 on 2026-11-26): the things you can get there, a
 * station's stamp first, then its Ekitag, then the rest. The first thing stands for the place.
 */
data class Place(val things: List<ItemRow>) {
    val anchor: ItemRow get() = things.first()
    val id: String get() = anchor.item.id
    val kind: PlaceKind = Places.kindOfRows(things)
    val collected: Int get() = things.count { it.collected }
    val complete: Boolean get() = things.all { it.collected }
    /** Checked and nothing there for every thing: goes last, faded, as on the Collectibles grid. */
    val noneHere: Boolean get() = things.all { it.noneHere }
}

/** Places are worked out on the phone from what is there (#192): no data changes. Pure, for tests. */
object Places {
    /** A thing handed out this close to a place belongs to it (owner, 2026-11-26). */
    const val JOIN_M = 60.0

    // About 111 m of latitude and 80 to 100 m of longitude across Japan: a 60 m neighbour is always in the 3 x 3 cells
    private const val CELL = 0.001

    /**
     * One place per station spot (its stamp and Ekitag, [stationKey]); then every other thing, in a fixed order, joins
     * the nearest place within [JOIN_M] of where that place stands, or starts a place of its own. Stations never join
     * each other. A thing with no position is a place of its own. The result does not depend on the order of [rows].
     */
    fun group(rows: List<ItemRow>): List<Place> {
        val things = mutableListOf<MutableList<ItemRow>>()
        val seeds = mutableListOf<Pair<Double, Double>?>()
        val station = mutableListOf<Boolean>()
        val cells = HashMap<Pair<Long, Long>, MutableList<Int>>()
        fun cellOf(lat: Double, lng: Double) = Math.floor(lat / CELL).toLong() to Math.floor(lng / CELL).toLong()
        fun add(list: MutableList<ItemRow>, at: Pair<Double, Double>?, isStation: Boolean) {
            things += list; seeds += at; station += isStation
            if (at != null) cells.getOrPut(cellOf(at.first, at.second)) { mutableListOf() } += things.lastIndex
        }
        val (stations, rest) = rows.partition { (it.item.type == ItemType.EKI_STAMP || it.item.type == ItemType.EKITAG) && stationKey(it) != null }
        stations.sortedWith(compareBy({ stationKey(it) }, { it.item.id })).groupBy { stationKey(it)!! }.forEach { (_, l) ->
            add(l.toMutableList(), l.first().item.lat!! to l.first().item.lng!!, true)
        }
        rest.sortedWith(compareBy({ it.item.type.ordinal }, { it.item.id })).forEach { r ->
            val lat = r.item.lat
            val lng = r.item.lng
            if (lat == null || lng == null) { add(mutableListOf(r), null, false); return@forEach }
            val (cy, cx) = cellOf(lat, lng)
            var best = -1
            var bestM = Double.MAX_VALUE
            // A Spot of your own is never a tile on a station (trial 0.8.2, F25.6: an OSM spot joined Urasa station)
            val own = r.item.type == ItemType.PLACE
            for (dy in -1L..1L) for (dx in -1L..1L) cells[cy + dy to cx + dx]?.forEach { i ->
                if (own && station[i]) return@forEach
                val s = seeds[i]!!
                val m = distanceM(lat, lng, s.first, s.second)
                if (m <= JOIN_M && (m < bestM || (m == bestM && i < best))) { best = i; bestM = m }
            }
            if (best >= 0) things[best] += r else add(mutableListOf(r), lat to lng, false)
        }
        return things.map { l -> Place(l.sortedBy { rank(it.item.type) }) }
    }

    /**
     * The place a thing is at, by [group] over all [rows] (owner, 2026-11-26: one page per place, no inner pages).
     * Every thing is at some place, a lone one at a place of its own, so this is null only for an id not in [rows].
     * Tries each id in turn, so a page can still find its place after the thing it was opened for is removed.
     */
    fun placeOf(rows: List<ItemRow>, ids: List<String>): Place? {
        val places = group(rows)
        return ids.firstNotNullOfOrNull { id -> places.firstOrNull { p -> p.things.any { it.item.id == id } } }
    }

    fun placeOf(rows: List<ItemRow>, id: String): Place? = placeOf(rows, listOf(id))

    /**
     * The thing whose own card opens when [p]'s page is opened for [openArg]: that thing when it is at the place and
     * the page's title is not already it (the place's [Place.anchor]), else none. Three finds at one spot (a station,
     * the roadside station around it, a card handed out there) each open their own.
     */
    /**
     * A find row asks for its own item's card ([ask]) just before opening the place page; the page takes it once
     * ([take]). A search result asks too, for the place's own thing as well ([anchorToo]: round 8 on the phone, a
     * collectible tapped in Nearby's search opened its place page with no card, Matsudai Station's stamp included).
     * Other ways in (a Places tile, a pin) open the page as before.
     */
    object FindFocus {
        data class Ask(val itemId: String, val anchorToo: Boolean)
        @Volatile private var pending: Ask? = null
        fun ask(itemId: String, anchorToo: Boolean = false) { pending = Ask(itemId, anchorToo) }
        /** The ask for [itemId], once; null when none was made for it. */
        fun takeAsk(itemId: String?): Ask? = pending?.takeIf { itemId != null && it.itemId == itemId }?.also { pending = null }
        fun take(itemId: String?): Boolean = takeAsk(itemId) != null
    }

    /**
     * The things a station page shows a square for, in order: its stamps, its Ekitags (those you have or added
     * yourself, one per line where the catalogue has a tag for each line, and one without a line), then everything
     * else at the spot (a roadside station, a card handed out there). Its "N of M" counts these same things (round 8 on
     * the phone: Matsudai Station said "2 of 3" with no square for the roadside station). Pure, for tests.
     */
    fun stationThings(things: List<ItemRow>): List<ItemRow> {
        val stamps = things.filter { it.item.type == ItemType.EKI_STAMP }
        val tags = things.filter { it.item.type == ItemType.EKITAG }
        // A company's name as the line (JR東日本 in Region Pack v2.4) is no line ([EkitagScreen.ownLine])
        fun lined(t: ItemRow) = io.github.thisisartman.collectibles.data.EkitagScreen.ownLine(t.item.lineName) != null
        val kept = tags.filter { it.collected || it.item.origin == io.github.thisisartman.collectibles.data.Origin.USER || lined(it) }
        // The first tag without a line (JR East's) keeps its square beside the lined ones, unless one you have or added
        // already stands for it (phone check 2027-01-02: JR East's was hidden beside another railway's at Ueno and Omiya)
        val lineless = tags.firstOrNull { !lined(it) }?.takeIf { kept.none { k -> !lined(k) } }
        val keptTags = tags.filter { it in kept || it === lineless }
        val rest = things.filter { it.item.type != ItemType.EKI_STAMP && it.item.type != ItemType.EKITAG }
        return stamps + keptTags + rest
    }

    /**
     * Whether a station's Ekitag [t] asks "Which line?" (on its page and as a mark on its square): collected, with no line
     * of its own ([EkitagScreen.ownLine]), at a station with lines ([hereLines]). Pure, for tests.
     */
    fun asksLine(t: ItemRow, hereLines: List<io.github.thisisartman.collectibles.data.Line>): Boolean =
        t.item.type == ItemType.EKITAG && t.collected && hereLines.isNotEmpty() &&
            io.github.thisisartman.collectibles.data.EkitagScreen.ownLine(t.item.lineName) == null

    fun focusOnOpen(p: Place, openArg: String?, anchorToo: Boolean = false): String? {
        val id = openArg ?: return null
        if (p.things.none { it.item.id == id }) return null
        return if (p.anchor.item.id == id && !anchorToo) null else id
    }

    /** Each thing's place mates by id, itself included ([group]): where a photo already at the place is looked for (#296). */
    fun mates(rows: List<ItemRow>): Map<String, List<String>> =
        group(rows).flatMap { p -> p.things.map { it.item.id }.let { ids -> ids.map { it to ids } } }.toMap()

    /** The thing whose card a Places tile opens: the first still to get, else the place's first thing. */
    fun toOpen(p: Place): String = (p.things.firstOrNull { !it.collected && !it.noneHere } ?: p.anchor).item.id

    // A station's stamp first, its Ekitag next, then the rest in the order they joined (a stable sort keeps it)
    private fun rank(t: ItemType) = when (t) { ItemType.EKI_STAMP -> 0; ItemType.EKITAG -> 1; else -> 2 }

    /**
     * Station before roadside station before shrine or temple before dam; manhole cards only are a city or town. A
     * place you added yourself (type Place) is a place, whatever is handed out there (#296: a ropeway with a goshuin
     * read "Shrine or temple").
     */
    /**
     * A place's kind from its things: a station stays a station; otherwise a Spot you gave a place kind (owner,
     * 2026-12-05) says what the place is; otherwise [kindOf] its things' types.
     */
    fun kindOfRows(rows: List<ItemRow>): PlaceKind {
        val types = rows.map { it.item.type }
        if (types.any { it == ItemType.EKI_STAMP || it == ItemType.EKITAG }) return PlaceKind.STATION
        // A dam or roadside station from the catalogue stays one when a Spot is added there (trial 0.8.2, F25: a
        // Spot's kind relabelled the whole Dam place)
        if (types.any { it == ItemType.DAM_CARD || it == ItemType.ROADSIDE_STATION }) return kindOf(types.filter { it != ItemType.PLACE })
        // A place card or a ferry stamp alone is a place of kind OTHER (kindOf's else) until a place kind is asked for
        rows.firstNotNullOfOrNull { it.item.spotKind() }?.let { return it }
        return kindOf(types)
    }

    fun kindOf(types: List<ItemType>): PlaceKind = when {
        types.any { it == ItemType.EKI_STAMP || it == ItemType.EKITAG } -> PlaceKind.STATION
        ItemType.PLACE in types -> PlaceKind.OTHER
        ItemType.ROADSIDE_STATION in types -> PlaceKind.ROADSIDE
        ItemType.GOSHUIN in types -> PlaceKind.SHRINE
        ItemType.DAM_CARD in types -> PlaceKind.DAM
        types.isNotEmpty() && types.all { it == ItemType.MANHOLE_CARD } -> PlaceKind.CITY
        else -> PlaceKind.OTHER
    }

    /**
     * A place's name: a station's name; otherwise where it is handed out (the place name up to its first space or
     * bracket, "燕市役所 2階 下水道課" reads "燕市役所"), else the thing's own name. The place names are in Japanese
     * only, so in English a place goes by its thing's name.
     */
    fun name(p: Place, japanese: Boolean): String {
        val a = p.anchor.item
        if (p.kind == PlaceKind.STATION) return a.tileLabel(japanese)
        val where = a.placeName?.takeIf { japanese }?.let { shortPlace(it) }?.takeIf { it.isNotBlank() }
        return where ?: a.tileLabel(japanese)
    }

    /**
     * A place's picture (#293, owner 2026-11-30): what you collected there. A cover you chose yourself on any of its
     * things comes first, and is never replaced. Otherwise the thing you collected first gives the place its picture
     * (its cover, else its own first photo); if that find has no photo, or is removed, the next find in order does.
     * Null when nothing there has a photo: the ring shows the card's picture or the icon, as before.
     * A cover counts as yours when the app would not have set it itself ([AutoCover]); choosing by hand the photo it
     * would have chosen anyway looks the same as the app's choice.
     */
    fun picture(things: List<ItemRow>): String? {
        val found = things.withIndex().filter { it.value.collected }
            .sortedWith(compareBy({ it.value.firstAt ?: Long.MAX_VALUE }, { it.index })).map { it.value }
        found.firstOrNull { chosenCover(it) }?.coverUri?.let { return it }
        // A station's Ekitag, cut out plain, is its picture before the stamp photo (owner, 2026-12-08, board 5): on the
        // Ekitag itself, or an Ekitag screenshot kept as the stamp's cover (Urasa on the Poco, 2026-12-08)
        found.firstOrNull { (it.item.type == ItemType.EKITAG && (it.coverUri ?: it.firstPhotoUri) != null) || (it.coverRole == PhotoKind.EKITAG && it.coverUri != null) }
            ?.let { return it.coverUri ?: it.firstPhotoUri }
        return found.firstNotNullOfOrNull { it.coverUri ?: it.firstPhotoUri }
    }

    /** A cover set by hand: one the app would not have picked on its own ([AutoCover]). */
    fun chosenCover(r: ItemRow): Boolean {
        val role = r.coverRole ?: return false
        return r.coverUri != null && !AutoCover.makesCover(r.item.type, role)
    }

    /** Each thing's place picture by thing id, for lists that show a Place-type thing as its place (My book). */
    fun pictures(rows: List<ItemRow>): Map<String, String> {
        if (rows.none { it.item.type == ItemType.PLACE && it.collected }) return emptyMap()
        return group(rows).flatMap { p -> picture(p.things)?.let { pic -> p.things.map { it.item.id to pic } }.orEmpty() }.toMap()
    }

    /** A Place-type thing shown with its place's picture from [pictures]; any other thing as it is. */
    fun asPlace(r: ItemRow, pictures: Map<String, String>): ItemRow =
        if (r.item.type == ItemType.PLACE) pictures[r.item.id]?.let { r.copy(photoUri = it) } ?: r else r

    /**
     * A Place-type thing on its own page (tile, card, the photo marked as the cover for now): its own place picture,
     * the first stamp or goshuin added, not the latest photo, so it matches the ring above it (#293).
     */
    fun ownPicture(r: ItemRow): ItemRow =
        if (r.item.type == ItemType.PLACE) picture(listOf(r))?.let { r.copy(photoUri = it) } ?: r else r

    fun shortPlace(s: String): String = s.trim().split(' ', '　', '（', '(').first().trim().ifBlank { s.trim() }

    /** How far the nearest thing at the place is, or null without a position. */
    fun nearestM(p: Place, lat: Double, lng: Double): Double? =
        p.things.mapNotNull { t -> t.item.lat?.let { la -> t.item.lng?.let { lo -> distanceM(lat, lng, la, lo) } } }.minOrNull()

    /** Nearest first (or A to Z), places where you found nothing last; distance null goes after every distance. */
    fun sorted(places: List<Place>, byName: Boolean, japanese: Boolean, meters: (Place) -> Double?): List<Place> =
        if (byName) places.sortedWith(compareBy<Place> { it.noneHere }.thenBy { name(it, japanese).lowercase() })
        else places.sortedWith(compareBy<Place> { it.noneHere }.thenBy { meters(it) ?: Double.MAX_VALUE }.thenBy { name(it, japanese) })

    /** Group by kind: the kinds in heading order, each with its places in the order given; empty kinds left out. */
    fun byKind(places: List<Place>): List<Pair<PlaceKind, List<Place>>> =
        places.groupBy { it.kind }.let { g -> PlaceKind.entries.mapNotNull { k -> g[k]?.let { k to it } } }
}
