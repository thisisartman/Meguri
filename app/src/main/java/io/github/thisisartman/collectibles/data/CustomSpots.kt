package io.github.thisisartman.collectibles.data

import java.text.Normalizer

/**
 * Custom spots (owner, 2027-01-02): a Spot of your own made in Add photos (type PLACE, yours) whose place a region
 * download or update later brings. Meguri never moves it by itself: a place of the same Type whose name is like the
 * spot's, near it where both are placed, is offered for merging (Merge or Skip). Pure, so it can be tested;
 * the repository applies the plan and remembers Skip ([DECLINED], the pair's [Match.key]).
 */
object CustomSpots {
    /** In the photo passes' preferences: the pairs answered Skip. */
    const val DECLINED = "custom_merge_declined"

    /** Within this of each other, two placed names one letter apart are the same place; farther, never the same. */
    const val NEAR_M = 3000.0

    data class Match(val spotId: String, val catalogItemId: String) {
        val key: String get() = "$spotId>$catalogItemId"
    }

    /**
     * What Merge does: each find moves to the catalogue's item (its day, photos and notes with it); the spot's own
     * notes go on its first find ([notes]: find id and the find's notes after), so a catalogue update never writes over
     * them; the spot's cover goes on the item when it has none; then the spot goes ([drop]).
     */
    data class Plan(val moves: List<StationRepair.Change.FindItem>, val notes: Pair<String, String>?, val cover: String?, val drop: String?)

    // ---- names alike ----

    /**
     * A name as it is compared: kana read as romaji ("はんのう" is "hannou"), long vowels and marks dropped
     * ("Hannō", "Hannou", "Hanno" are one), and Station, eki and 駅 left out ([MapsLink.stationKey]). Kanji stay as
     * they are: "飯能" is compared with the catalogue's Japanese name, "Hanno" with its romaji one.
     */
    fun nameKey(name: String): String {
        val n = Normalizer.normalize(name, Normalizer.Form.NFKC).trim()
        val romaji = kanaToRomaji(n)
        return MapsLink.stationKey(romaji).replace(DOUBLE_VOWEL, "$1")
    }

    // Made once: a Regex made per call froze Trip's station picker for minutes (MapsLink, round 6 on the phone)
    private val DOUBLE_VOWEL = Regex("([aeiou])\\1+")

    private fun keys(ja: String, en: String?): Set<String> = listOfNotNull(ja, en).map(::nameKey).filter { it.length >= 2 }.toSet()

    /**
     * Whether a custom spot's name ([aJa], [aEn]) is like a catalogue item's ([bJa], [bEn]): the same [nameKey], or,
     * only when both are placed within [NEAR_M] ([metres]), one letter apart in names of five letters or more. Placed
     * farther apart, never.
     */
    fun alike(aJa: String, aEn: String?, bJa: String, bEn: String?, metres: Double?): Boolean {
        return alikeKeys(keys(aJa, aEn), keys(bJa, bEn), metres)
    }

    private fun alikeKeys(a: Set<String>, b: Set<String>, metres: Double?): Boolean {
        if (metres != null && metres > NEAR_M) return false
        if (a.any { it in b }) return true
        if (metres == null) return false
        return a.any { x -> b.any { y -> minOf(x.length, y.length) >= 5 && oneApart(x, y) } }
    }

    /** One letter changed, added or left out. */
    private fun oneApart(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; var j = 0; var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++edits > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }

    // ---- the Type ----

    /** The photo kinds that say what a custom spot is; a place photo or Other says nothing. */
    private val SAYS = setOf(PhotoKind.STAMP, PhotoKind.EKITAG, PhotoKind.GOSHUIN, PhotoKind.MANHOLE, PhotoBundle.CARD)

    /**
     * Whether a catalogue item of [type] can be a custom spot whose photos are of [roles] (the Type picked in Add
     * photos) at a place of [placeKind] (STATION, ROADSIDE, DAM...). With no telling photo (Other), any kind of place.
     */
    fun fits(type: ItemType, roles: Set<String>, placeKind: String?): Boolean {
        if (type == ItemType.PLACE || type == ItemType.CUSTOM) return false
        val told = roles.filter { it in SAYS }
        if (told.isEmpty()) return true
        return told.any { r ->
            when (r) {
                PhotoKind.STAMP -> when (placeKind) {
                    "STATION" -> type == ItemType.EKI_STAMP
                    "ROADSIDE" -> type == ItemType.ROADSIDE_STATION
                    else -> type == ItemType.EKI_STAMP || type == ItemType.ROADSIDE_STATION || type == ItemType.MUSEUM_STAMP
                }
                PhotoKind.EKITAG -> type == ItemType.EKITAG
                PhotoKind.GOSHUIN -> type == ItemType.GOSHUIN
                else -> if (placeKind == "DAM") type == ItemType.DAM_CARD else type == ItemType.MANHOLE_CARD || type == ItemType.DAM_CARD
            }
        }
    }

    // ---- which pairs are asked ----

    /** A custom spot: a Spot you made (type PLACE, yours) with at least one find. */
    fun isSpot(i: Item, hasFinds: Set<String>): Boolean = i.type == ItemType.PLACE && i.origin == Origin.USER && i.id in hasFinds

    /**
     * The merges to offer, one per custom spot: the catalogue item of a Type its photos fit, with a name like its
     * name, near it where both are placed. Where the spot's photos were taken counts before the spot's own position
     * (looked up by its name, it can be a town of that name elsewhere). Of several, the nearest, then a station's first
     * stamp (not one of its other operators'). [declined]: the pairs answered Skip.
     */
    fun matches(d: StationRepair.Data, declined: Set<String> = emptySet(), only: String? = null): List<Match> {
        val hasFinds = d.finds.map { it.itemId }.toSet()
        val spots = d.items.filter { isSpot(it, hasFinds) && (only == null || it.id == only) }
        if (spots.isEmpty()) return emptyList()
        // Each catalogue name's key once (thousands of items with three regions on the phone)
        val catalogue = d.items.filter { it.origin != Origin.USER && it.type != ItemType.PLACE && it.type != ItemType.CUSTOM }
            .map { it to keys(it.nameJa, it.nameRomaji) }
        if (catalogue.isEmpty()) return emptyList()
        val findsOf = d.finds.groupBy { it.itemId }
        val photosOf = d.photos.groupBy { it.acquisitionId }
        return spots.mapNotNull { s ->
            val finds = findsOf[s.id].orEmpty()
            val photos = finds.flatMap { photosOf[it.id].orEmpty() }.filter { !it.missing }
            val roles = photos.map { it.role }.toSet()
            val at = photos.firstOrNull { it.exifLat != null && it.exifLng != null }?.let { it.exifLat!! to it.exifLng!! }
                ?: finds.firstOrNull { it.lat != null && it.lng != null }?.let { it.lat!! to it.lng!! }
                ?: if (s.lat != null && s.lng != null) s.lat to s.lng else null
            val mine = keys(s.nameJa, s.nameRomaji)
            if (mine.isEmpty()) return@mapNotNull null
            catalogue.asSequence()
                .filter { (c, _) -> fits(c.type, roles, s.placeKind) && Match(s.id, c.id).key !in declined }
                .map { (c, k) -> Triple(c, k, metres(at, c)) }
                .filter { (_, k, m) -> alikeKeys(mine, k, m) }
                .map { (c, _, m) -> c to m }
                .sortedWith(compareBy({ it.second ?: Double.MAX_VALUE }, { it.first.parentItemId != null }, { it.first.createdAt }, { it.first.id }))
                .firstOrNull()?.let { Match(s.id, it.first.id) }
        }
    }

    /** A merge to offer with both items, for the screens that ask: the custom spot and the catalogue's item. */
    data class Offer(val match: Match, val spot: Item, val target: Item)

    fun offers(d: StationRepair.Data, declined: Set<String> = emptySet(), only: String? = null): List<Offer> {
        val byId = d.items.associateBy { it.id }
        return matches(d, declined, only).mapNotNull { m -> byId[m.spotId]?.let { s -> byId[m.catalogItemId]?.let { c -> Offer(m, s, c) } } }
    }

    private fun metres(at: Pair<Double, Double>?, c: Item): Double? {
        if (at == null || c.lat == null || c.lng == null) return null
        val r = 6_371_000.0
        val dLat = Math.toRadians(c.lat - at.first)
        val dLng = Math.toRadians(c.lng - at.second)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(at.first)) * Math.cos(Math.toRadians(c.lat)) * Math.sin(dLng / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h.coerceIn(0.0, 1.0)))
    }

    // ---- merging ----

    fun merge(d: StationRepair.Data, m: Match): Plan {
        val spot = d.items.firstOrNull { it.id == m.spotId }
        val cat = d.items.firstOrNull { it.id == m.catalogItemId }
        if (spot == null || cat == null) return Plan(emptyList(), null, null, null)
        val finds = d.finds.filter { it.itemId == spot.id }.sortedWith(compareBy({ it.acquiredAt ?: Long.MAX_VALUE }, { it.createdAt }))
        val notes = spot.notes?.trim()?.takeIf { it.isNotEmpty() }?.let { n ->
            finds.firstOrNull()?.let { f -> f.id to listOfNotNull(f.notes?.trim()?.takeIf { it.isNotEmpty() }, n).joinToString("\n") }
        }
        val cover = spot.coverPhotoId?.takeIf { cat.coverPhotoId == null }
        return Plan(finds.map { StationRepair.Change.FindItem(it.id, cat.id) }, notes, cover, spot.id)
    }

    // ---- kana as romaji ----

    private val KANA: Map<String, String> = run {
        val rows = listOf(
            "あa いi うu えe おo かka きki くku けke こko さsa しshi すsu せse そso たta ちchi つtsu てte とto",
            "なna にni ぬnu ねne のno はha ひhi ふfu へhe ほho まma みmi むmu めme もmo やya ゆyu よyo",
            "らra りri るru れre ろro わwa ゐi ゑe をo んn がga ぎgi ぐgu げge ごgo ざza じji ずzu ぜze ぞzo",
            "だda ぢji づzu でde どdo ばba びbi ぶbu べbe ぼbo ぱpa ぴpi ぷpu ぺpe ぽpo ゔvu",
            "ぁa ぃi ぅu ぇe ぉo",
            "きゃkya きゅkyu きょkyo しゃsha しゅshu しょsho ちゃcha ちゅchu ちょcho にゃnya にゅnyu にょnyo",
            "ひゃhya ひゅhyu ひょhyo みゃmya みゅmyu みょmyo りゃrya りゅryu りょryo ぎゃgya ぎゅgyu ぎょgyo",
            "じゃja じゅju じょjo びゃbya びゅbyu びょbyo ぴゃpya ぴゅpyu ぴょpyo",
        )
        rows.flatMap { it.split(" ") }.associate { e -> val k = e.takeWhile { it.code > 0x3000 }; k to e.substring(k.length) }
    }

    /** Hiragana and katakana as Hepburn romaji; anything else as it is. ー repeats the vowel before it, っ the consonant after. */
    fun kanaToRomaji(s: String): String {
        // Katakana as hiragana first
        val h = buildString { s.forEach { c -> append(if (c in 'ァ'..'ヶ') (c - 0x60) else c) } }
        if (h.none { it in 'ぁ'..'ゖ' }) return s
        val out = StringBuilder()
        var i = 0
        var double = false
        while (i < h.length) {
            val c = h[i]
            if (c == 'っ') { double = true; i++; continue }
            if (c == 'ー') { out.lastOrNull()?.takeIf { it in "aeiou" }?.let { out.append(it) }; i++; continue }
            val two = if (i + 1 < h.length) KANA[h.substring(i, i + 2)] else null
            val r = two ?: KANA[c.toString()]
            if (r == null) { out.append(c); double = false; i++; continue }
            if (double) { out.append(r[0]); double = false }
            out.append(r)
            i += if (two != null) 2 else 1
        }
        return out.toString()
    }
}
