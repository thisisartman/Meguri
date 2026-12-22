package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType

/** What a place row in Nearby's search is: a prefecture, a city or town, or a station. */
enum class PlaceLevel { PREFECTURE, CITY, STATION }

/**
 * A place the phone knows from its own catalogue. [nameEn]: the English name where there is one (cities only when a
 * manhole card gives their romaji); [prefecture]: the prefecture it is in, by its Japanese name. The box is where
 * the items there are; [lat]/[lng] its middle.
 */
data class PlaceHit(
    val kind: PlaceLevel, val key: String, val nameJa: String, val nameEn: String?, val prefecture: String?,
    val south: Double, val west: Double, val north: Double, val east: Double, val items: Int,
    /** Names it is searched by, besides the two above (a city's romaji, "Niigata-shi"). */
    val also: List<String> = emptyList(),
    /** Every name above, plus the name without its suffix, folded once for the search ([fold]). */
    val folded: List<String> = emptyList(),
    /** A station's town, where the catalogue gives one, in Japanese and (from the cards) English. */
    val town: String? = null,
    val townEn: String? = null,
) {
    val lat: Double get() = (south + north) / 2
    val lng: Double get() = (west + east) / 2
}

/** Where to move the map: to [lat]/[lng] at [zoom], or, when [zoom] is null, to fit the box. */
data class MapGo(val lat: Double, val lng: Double, val south: Double, val west: Double, val north: Double, val east: Double, val zoom: Double?)

/** A [MapGo] asked for once: a new [tick] moves the map again, also to the same place. */
data class MapGoTo(val tick: Int, val go: MapGo) {
    companion object {
        private val ticks = java.util.concurrent.atomic.AtomicInteger()

        /**
         * A move with a tick never used before in this run of the app. Counting from the page's last move started at 1
         * again whenever Nearby was made afresh, and a map that outlived it (a tablet's one map) had done tick 1, so the
         * move was skipped.
         */
        fun next(go: MapGo) = MapGoTo(ticks.incrementAndGet(), go)
    }
}

/**
 * Fitting the map to a place (round 5, 2026-12-22: tapping "Tokamachi" in search did nothing). The fit's padding is
 * what the search bar, the sheet and the keyboard cover; while the keyboard was still closing it was taller than the
 * map, and MapLibre drops a fit with no room left. Pure, for tests.
 */
object MapFit {
    /**
     * [left], [top], [right], [bottom] shrunk in proportion so at least [keep] of the map's [width] and [height] stays
     * free to fit into. Unchanged when they leave that much, or the map has no size yet.
     */
    fun clamp(width: Int, height: Int, left: Int, top: Int, right: Int, bottom: Int, keep: Float = 0.3f): IntArray {
        var l = left; var t = top; var r = right; var b = bottom
        if (height > 0) {
            val room = (height * (1 - keep)).toInt()
            if (t + b > room) { val k = room.toFloat() / (t + b); t = (t * k).toInt(); b = (b * k).toInt() }
        }
        if (width > 0) {
            val room = (width * (1 - keep)).toInt()
            if (l + r > room) { val k = room.toFloat() / (l + r); l = (l * k).toInt(); r = (r * k).toInt() }
        }
        return intArrayOf(l, t, r, b)
    }
}

/**
 * Place rows in Nearby's search (owner, 2026-12-22: "when I search for a place in the search, I want a location item too
 * so that I tap and it zooms to that location on the map"; "place search is simpler offline"). Built from what is on
 * the phone, no network: prefectures and cities from the catalogue's prefecture and municipality, stations from the
 * station stamps and Ekitag. Searched in both scripts with the shared fuzzy search.
 */
object PlaceSearch {
    /** A few places at most, so the collectibles stay in view under them ("eki" matches over a thousand stations). */
    const val LIMIT = 5
    const val STATION_ZOOM = 15.0
    /** A city or prefecture whose items all sit at one spot: close enough to see the streets around it. */
    const val SPOT_ZOOM = 13.0

    private val STATION_TYPES = setOf(ItemType.EKI_STAMP, ItemType.EKITAG)

    /**
     * [municipalities]: every city, town, village and Tokyo ward in Japan ([Municipalities], owner 2026-12-22: "our list
     * of available and searchable locations needs to be widened"), so a place with nothing collectible is found too;
     * [prefectureShapes]: every prefecture, with its outline. Either merges with the catalogue's place of the same name.
     */
    fun index(
        rows: List<ItemRow>,
        municipalities: List<io.github.thisisartman.collectibles.data.Municipalities.Town> = emptyList(),
        prefectureShapes: List<io.github.thisisartman.collectibles.data.Prefecture> = emptyList(),
    ): List<PlaceHit> {
        val placed = rows.filter { it.item.lat != null && it.item.lng != null }
        val towns = townNames(rows)
        val fromItems = placed.filter { !it.item.prefecture.isNullOrBlank() }.groupBy { it.item.prefecture!! }.map { (pref, list) ->
            hit(PlaceLevel.PREFECTURE, "pref:$pref", pref, prefectureTitle(pref), null, list, also = listOfNotNull(prefectureName(pref, false)))
        }
        val have = fromItems.map { it.key }.toSet()
        val prefectures = fromItems + prefectureShapes.mapNotNull { s ->
            val ring = s.mainRing().takeIf { it.size >= 3 } ?: return@mapNotNull null
            if ("pref:${s.ja}" in have) return@mapNotNull null
            PlaceHit(
                PlaceLevel.PREFECTURE, "pref:${s.ja}", s.ja, prefectureTitle(s.ja), null,
                ring.minOf { it.second }, ring.minOf { it.first }, ring.maxOf { it.second }, ring.maxOf { it.first }, 0,
                also = listOfNotNull(prefectureName(s.ja, false), s.en.takeIf { it.isNotBlank() }),
            )
        }
        val catalogueCities = placed.filter { !it.item.municipality.isNullOrBlank() }
            .groupBy { it.item.prefecture.orEmpty() to it.item.municipality!!.trim() }
            .map { (k, list) ->
                val (pref, town) = k
                val romaji = towns[town]
                hit(PlaceLevel.CITY, "city:$pref:$town", town, romaji?.let { cityEnglish(town, it) }, pref.ifEmpty { null }, list, also = listOfNotNull(romaji))
            }
        // The country's list (a point per town, or a box where the list has one); a town the catalogue has keeps its own
        // box (where its items are), count and names, so it is fitted as before
        val byKey = catalogueCities.associateBy { it.key }
        val fromList = municipalities.map { t ->
            val key = "city:${t.prefecture}:${t.nameJa}"
            val en = t.nameEn?.let { n -> if (n.contains(' ') || n.contains('-')) englishTown(n) ?: n else cityEnglish(t.nameJa, n) ?: n }
            val listed = PlaceHit(
                PlaceLevel.CITY, key, t.nameJa, en, t.prefecture, t.south, t.west, t.north, t.east, 0,
                also = listOfNotNull(t.nameEn),
            )
            byKey[key]?.let { c -> c.copy(nameEn = c.nameEn ?: en, also = (c.also + listed.also).distinct()) } ?: listed
        }
        val listedKeys = fromList.map { it.key }.toSet()
        val cities = fromList + catalogueCities.filter { it.key !in listedKeys }
        // A station's stamps (one per operator) and its Ekitag are one place, by name in its prefecture
        val stations = placed.filter { it.item.type in STATION_TYPES }
            .groupBy { it.item.prefecture.orEmpty() to it.item.nameJa.trim() }
            .map { (k, list) ->
                val (pref, name) = k
                val town = list.firstNotNullOfOrNull { it.item.municipality?.trim()?.takeIf { t -> t.isNotEmpty() } }
                hit(PlaceLevel.STATION, "station:$pref:$name", name, list.firstNotNullOfOrNull { it.item.nameRomaji }, pref.ifEmpty { null }, list)
                    .copy(town = town, townEn = town?.let { t -> towns[t]?.let { cityEnglish(t, it) } })
            }
        return (prefectures + cities + stations).map { p ->
            p.copy(folded = (listOfNotNull(p.nameJa, p.nameEn) + p.also + baseNames(p)).map(::fold).filter { it.isNotEmpty() }.distinct())
        }
    }

    private fun hit(kind: PlaceLevel, key: String, ja: String, en: String?, pref: String?, list: List<ItemRow>, also: List<String> = emptyList()): PlaceHit {
        val lats = list.map { it.item.lat!! }
        val lngs = list.map { it.item.lng!! }
        return PlaceHit(kind, key, ja, en, pref, lats.min(), lngs.min(), lats.max(), lngs.max(), list.size, also)
    }

    /**
     * The places that match [query], best first: an exact name ("Niigata" is Niigata Prefecture, Niigata City and Niigata
     * Station alike), then the search score, then prefecture before city before station, then the one with more in it.
     */
    fun search(index: List<PlaceHit>, query: String, limit: Int = LIMIT): List<PlaceHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val fq = fold(q)
        if (fq.isEmpty()) return emptyList()
        return index.mapNotNull { p ->
            val score = foldedScore(fq, p.folded)
            if (score <= 0) null else Triple(p, score, p.folded.any { it == fq })
        }
            .sortedWith(
                compareByDescending<Triple<PlaceHit, Int, Boolean>> { it.third }.thenByDescending { it.second }
                    .thenBy { it.first.kind.ordinal }.thenByDescending { it.first.items }.thenBy { it.first.nameJa },
            )
            .take(limit).map { it.first }
    }

    /** A place's name without its 県/市/駅 or -shi, " City": what someone types for it ("新潟", "Niigata"). */
    private fun baseNames(p: PlaceHit): List<String> = when (p.kind) {
        PlaceLevel.PREFECTURE -> listOfNotNull(p.nameJa.takeIf { it != "北海道" }?.removeSuffix("県")?.removeSuffix("府")?.removeSuffix("都"))
        PlaceLevel.CITY -> listOfNotNull(
            p.nameJa.takeIf { it.length > 2 }?.dropLast(1)?.takeIf { p.nameJa.last() in "市町村区" },
            p.nameEn?.substringBeforeLast(' ')?.takeIf { p.nameEn.contains(' ') },
        ) + p.also.mapNotNull { r -> TOWN_SUFFIX.find(r)?.let { r.substring(0, it.range.first) } }
        PlaceLevel.STATION -> emptyList()
    }

    private val TOWN_SUFFIX = Regex("-(shi|ku|machi|cho|chou|mura|son)$")
    private val TOWN_ROMAJI = Regex("^[A-Za-z][A-Za-z']*(-[A-Za-z']+)*-(shi|ku|machi|cho|chou|mura|son)$")

    /** "Niigata-shi" as "Niigata City", "Yuzawa-machi" as "Yuzawa Town"; null for anything else ("Niigata-ken"). */
    fun englishTown(romaji: String): String? {
        val r = romaji.trim()
        if (!TOWN_ROMAJI.matches(r)) return null
        val m = TOWN_SUFFIX.find(r) ?: return null
        val word = when (m.groupValues[1]) {
            "shi" -> "City"; "ku" -> "Ward"; "machi", "cho", "chou" -> "Town"; else -> "Village"
        }
        return r.substring(0, m.range.first) + " " + word
    }

    /**
     * Towns' romaji from the manhole cards, whose names start with the town: "新潟市 A001" is "Niigata-shi A001", so
     * 新潟市 is "Niigata-shi". The catalogue keeps a town's name in Japanese only.
     */
    fun townNames(rows: List<ItemRow>): Map<String, String> {
        val out = HashMap<String, String>()
        for (r in rows) {
            val i = r.item
            if (i.type != ItemType.MANHOLE_CARD) continue
            val town = i.municipality?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (town in out || !i.nameJa.startsWith("$town ")) continue
            val first = i.nameRomaji?.substringBefore(" · ")?.substringBefore(" (")?.trim() ?: continue
            // Drop the card's own code at the end ("A001")
            val words = first.split(' ')
            val name = if (words.size > 1 && words.last().matches(Regex("[A-Z]\\d+"))) words.dropLast(1).joinToString(" ") else first
            if (TOWN_ROMAJI.matches(name) || PLAIN_ROMAJI.matches(name)) out[town] = name
        }
        return out
    }

    private val PLAIN_ROMAJI = Regex("^[A-Za-z][A-Za-z'-]*( [A-Za-z][A-Za-z'-]*)?$")

    /**
     * A town's English name from its card romaji: "Niigata-shi" is "Niigata City"; a plain "Nagaoka" ("Nagaoka · Kaen
     * doki") takes the word from the Japanese name's last character, 長岡市 as "Nagaoka City".
     */
    fun cityEnglish(ja: String, romaji: String): String? = englishTown(romaji) ?: run {
        if (!PLAIN_ROMAJI.matches(romaji)) return null
        val word = when (ja.lastOrNull()) { '市' -> "City"; '区' -> "Ward"; '町' -> "Town"; '村' -> "Village"; else -> return null }
        "$romaji $word"
    }

    /** A prefecture's English title: "Niigata Prefecture", but Hokkaido and Tokyo as they are known. */
    fun prefectureTitle(ja: String): String? {
        val en = prefectureName(ja, false).takeIf { it != ja } ?: return null
        return when (ja) {
            "北海道", "東京都" -> en
            else -> "$en Prefecture"
        }
    }

    /** Where the map goes: a station close up; a city or prefecture fitted to where its items are. */
    fun target(hit: PlaceHit): MapGo {
        val oneSpot = hit.north - hit.south < 0.002 && hit.east - hit.west < 0.002
        val zoom = when {
            hit.kind == PlaceLevel.STATION -> STATION_ZOOM
            oneSpot -> SPOT_ZOOM
            else -> null
        }
        return MapGo(hit.lat, hit.lng, hit.south, hit.west, hit.north, hit.east, zoom)
    }

    /** The same, fitted to a prefecture's outline when it is known ([ring]: (lng, lat) points of its main outline). */
    fun target(hit: PlaceHit, ring: List<Pair<Double, Double>>): MapGo {
        if (hit.kind != PlaceLevel.PREFECTURE || ring.size < 3) return target(hit)
        val s = ring.minOf { it.second }; val n = ring.maxOf { it.second }
        val w = ring.minOf { it.first }; val e = ring.maxOf { it.first }
        return MapGo((s + n) / 2, (w + e) / 2, s, w, n, e, null)
    }
}
