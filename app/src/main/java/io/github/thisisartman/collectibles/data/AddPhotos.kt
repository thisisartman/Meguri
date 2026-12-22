package io.github.thisisartman.collectibles.data

import java.util.Calendar

/**
 * Add photos (owner, 2026-12-06, from the add-photos mockup): many gallery photos at once, each read on the phone
 * ([PhotoSuggest]), then a review in sections before anything is added. Pure, for tests.
 *
 * Since the 0.8.4 rework the review shows rows grouped by what will happen ([plan]: Needs you, New, Adds photos),
 * built on these sections: Check these is Needs you; Ready and Ready, uncategorised are split into New or Adds photos
 * by the find each photo joins.
 *
 * Sections, first that applies wins:
 *  - Skipped: the person skipped it.
 *  - Ready: an item on the phone, matched by the text or picked by the person. Photos of one item are one card.
 *  - Ready, uncategorised: a station name read off an Ekitag screenshot (ends in 駅) that no item on the phone has.
 *    It becomes a Spot of your own. Only a screenshot's 駅 name qualifies: on the Poco 7 of 8 wrong answers were
 *    names misread off stamp photos ([PhotoSuggest]), so any other unmatched read goes to Check these.
 *  - Check these: nothing sure to go on; not ticked.
 */
object AddPhotos {
    /**
     * NAME: the item's name is in the photo's text. CLOSE: the suggester matched it loosely (a few letters off). CODE: a
     * card found by the number printed on it.
     */
    enum class Why { NAME, CLOSE, ALSO_HAS, READ, PICKED, CUSTOM, NEAR, CODE }

    /** One answer to "What is it?": an item on the phone ([itemId]), or a custom spot to make (itemId null). */
    data class Cand(val itemId: String?, val nameJa: String, val nameRomaji: String?, val why: Why, val part: String? = null) {
        val inList: Boolean get() = itemId != null
    }

    /**
     * NOT_ON_PHONE: a clear station name nothing on the phone has (a region to download or update, [P.region], when
     * known). WEAK: a read too odd to trust (one letter, mixed kana), shown as read.
     */
    enum class Problem { NOT_EKITAG, NO_MATCH, NO_TEXT, UNSURE, NOT_ON_PHONE, WEAK }

    /**
     * Why a photo without a name is offered a place: taken [metres] from it, or [minutes] from another photo of the
     * batch that went there ([other], that photo's place name; [otherId], its item).
     */
    data class Near(val itemId: String, val metres: Int?, val minutes: Int? = null, val other: String? = null, val otherId: String? = null)

    enum class Section { CHECK, READY, OWN, SKIPPED }

    /** One photo with what Meguri read and what the person chose. [date] is the day it counts as collected. */
    data class P(
        val uri: String, val photo: SharedPhoto, val screenshot: Boolean, val read: String?, val tagDate: Long?,
        val cands: List<Cand>, val pick: Int?, val kind: String, val date: Long?, val problem: Problem?,
        val skipped: Boolean = false, val placeKind: String? = null,
        /** For a photo without a name: the place it was taken by ([placeByPosition]). */
        val near: Near? = null,
        /** For [Problem.NOT_ON_PHONE]: the prefecture whose catalogue has the name read, when known. */
        val region: String? = null,
        /** A name read off a photo that is not a screenshot (a stamp's station or roadside station), shown as read. */
        val stampRead: String? = null,
        /** The card in the photo cut and turned upright, for the review's thumbnail (round 6 on the phone). */
        val preview: String? = null,
        /**
         * What was read off the photo, kept on the phone to rank the places offered by where it was taken
         * ([placeByPosition]): the photo's own text first (round 9 on the phone).
         */
        val text: String = "",
    ) {
        val chosen: Cand? get() = pick?.let { cands.getOrNull(it) }
        val section: Section get() = when {
            skipped -> Section.SKIPPED
            chosen?.itemId != null -> Section.READY
            chosen != null -> Section.OWN
            else -> Section.CHECK
        }
        val key: String get() = chosen?.let { it.itemId ?: "own:${it.nameJa}" } ?: "photo:$uri"
    }

    data class Group(val key: String, val section: Section, val shots: List<P>)

    private val STATION = Regex("[\\u4E00-\\u9FFF\\u3040-\\u30FF\\u3005ヶヵ]{1,12}駅")
    private val DATE = Regex("(20\\d{2})\\s*[./年-]\\s*(\\d{1,2})\\s*[./月-]\\s*(\\d{1,2})")
    private val STATION_TYPES = setOf(ItemType.EKITAG, ItemType.EKI_STAMP, ItemType.PLACE)

    /** A screenshot's station name ("新潟駅"), the first one read; spaces inside a line dropped, lines kept apart. */
    fun readName(text: String, screenshot: Boolean): String? =
        if (!screenshot) null else STATION.find(PhotoSuggest.fold(text).replace(Regex("[ \\t\\u3000]+"), ""))?.value

    /** The date printed on a screenshot ("2026.05.24"), at noon that day; null when none or not a real day. */
    fun tagDate(text: String): Long? {
        val m = DATE.find(PhotoSuggest.fold(text)) ?: return null
        val (y, mo, d) = m.destructured
        val month = mo.toInt(); val day = d.toInt()
        if (month !in 1..12 || day !in 1..31) return null
        return runCatching {
            Calendar.getInstance().apply { clear(); isLenient = false; set(y.toInt(), month - 1, day, 12, 0) }.timeInMillis
        }.getOrNull()
    }

    private val STATION_RULES = setOf(PhotoSuggest.Rule.EKITAG, PhotoSuggest.Rule.STATION)
    private val STAMP_TYPES = setOf(ItemType.EKI_STAMP, ItemType.ROADSIDE_STATION, ItemType.MUSEUM_STAMP)
    private val ROADSIDE = Regex("道の駅[\u4E00-\u9FFF\u3040-\u30FFー々ヶ0-9０-９]{2,16}")

    /** The name on a stamp photo: a roadside station's ("道の駅まつだいふるさと会館"), else the first station's ("十日町駅"). */
    fun stampName(text: String): String? {
        // 適の駅 is 道の駅 misread (round 7 on the phone)
        val flat = ReadName.mendRoadside(PhotoSuggest.fold(text).replace(Regex("[ \t\u3000]+"), ""))
        ROADSIDE.find(flat.replace("\n", ""))?.let { return it.value }
        // Line by line: run together, the line above (JR東日本) reads as part of the name; 道の駅 alone is no name
        return flat.lines().flatMap { StationMatch.tokens(it) }
            .firstOrNull { tok -> tok.any { it.code >= 0x3000 } && tok.length >= 2 && !tok.endsWith("道の") }?.let { it + "駅" }
    }

    /**
     * Whether [text] is enough for the reader to stop turning a photo in Add photos: a card's number, or a name it can
     * place on the phone (round 10 on the phone: a misread name read first could stop the turns that read the real one,
     * Tokamachi Station's stamp said No name found). A stamp whose name is only partly read is read further.
     */
    fun namesKnown(text: String, known: List<PhotoSuggest.Known>): Boolean {
        if (CardCode.findAll(text).isNotEmpty()) return true
        if (!ReadName.namesSomething(text)) return false
        return PhotoSuggest.suggest(text, false, known, region = emptySet()) != null || ReadName.within(text, known, STAMP_TYPES).isNotEmpty()
    }

    /** One photo as first shown, from its text and the suggestion ([PhotoSuggest.suggestAll]) for it. */
    fun build(
        photo: SharedPhoto, text: String, screenshot: Boolean, suggestion: PhotoSuggest.Suggestion?, known: List<PhotoSuggest.Known>,
        /** The photo has a stamp's shape on paper ([PhotoSuggest.Read.stamp]). */
        stamp: Boolean = false,
    ): P {
        val suggested = (suggestion?.target as? PhotoSuggest.Target.Existing)?.id
        val firstMatch = known.firstOrNull { it.id == suggested }
        // The matched item's name printed on the photo: an exact match, and the name to show as read. Otherwise the
        // first 駅 name read, which can be a sign in the picture (trial 0.8.2: みどりの窓口前駅 on an Omiya tag)
        val folded = PhotoSuggest.fold(text).replace(Regex("[ \\t\\u3000]+"), "")
        val exact = firstMatch != null && firstMatch.nameJa.isNotBlank() && folded.contains(PhotoSuggest.fold(firstMatch.nameJa))
        // A worn stamp's look-alike letters (格埼 for 柏崎) still count as the name printed on it
        val exactish = exact || (firstMatch != null && ReadName.core(firstMatch.nameJa).length >= 2 &&
            StationMatch.foldJa(folded).contains(StationMatch.foldJa(ReadName.core(firstMatch.nameJa))))
        val readOff = readName(text, screenshot)
        val read = if (exact && screenshot && firstMatch!!.nameJa.endsWith("駅")) firstMatch.nameJa else readOff
        val weak = read != null && ReadName.weak(read)
        // A station name read clearly off a screenshot is that station and no other (owner, 2026-12-22: 十日町駅 was
        // offered as Muikamachi Station, a close match): a loose match to another name is dropped
        val dropped = screenshot && read != null && !weak && firstMatch != null && !exactish && (suggestion == null || suggestion.rule in STATION_RULES)
        // A roadside station's stamp (道の駅 on it, or a national road's number) is never a railway station's (round 7
        // on the phone: the Matsudai roadside stamp was offered Matsudai Station)
        val roadside = !screenshot && ReadName.roadside(text)
        // unless the station's name with 駅 is printed on it (a station stamp saying 雪国の駅 beside 越後湯沢駅)
        val wrongKind = roadside && !exact && firstMatch != null && (firstMatch.type == ItemType.EKI_STAMP || firstMatch.type == ItemType.EKITAG)
        val match = if (dropped || wrongKind) null else firstMatch
        val existing = match?.id
        val core = read?.removeSuffix("駅")
        // The read against every name on the phone: exactly, or a kana slip away (まつたい for まつだい)
        val byRead = if (read != null && match == null) ReadName.match(read, known) else ReadName.Result(emptyList(), emptyList())
        val named = byRead.exact.firstOrNull()
        val cands = mutableListOf<Cand>()
        // Ticked and its reason from one place (round 10 on the phone: A001 was ticked under Sure matches while its sheet
        // said Close match): a card by its number, a name printed on it, a loose station match only offered
        val sure = match != null && (exactish || suggestion?.rule !in STATION_RULES)
        val matchWhy = when {
            suggestion?.rule == PhotoSuggest.Rule.CARD -> Why.CODE
            sure -> Why.NAME
            else -> Why.CLOSE
        }
        match?.let { cands += Cand(it.id, it.nameJa, it.nameRomaji, matchWhy) }
        named?.let { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
        byRead.near.take(3).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.CLOSE) }
        val top = match ?: named
        val also = if (core == null || core.length < 2) emptyList()
        // Not the matched item again under another type (trial 0.8.2: Yahiko's Ekitag and station stamp both listed as
        // "Yahiko Station"); the Type chips decide which square the photo fills
        else known.filter { k -> k.id != top?.id && k.type in STATION_TYPES && PhotoSuggest.fold(k.nameJa).contains(core) &&
            (top == null || PhotoSuggest.fold(k.nameJa) != PhotoSuggest.fold(top.nameJa)) && cands.none { it.itemId == k.id } }
            .distinctBy { it.nameJa }.take(3)
        also.forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.ALSO_HAS, core) }
        // A read name nothing on the phone has: a spot of your own, only ever on the person's tap (owner, 2026-12-22:
        // ミい駅, a misread of まつだい駅, was ticked as a new spot)
        if (read != null && top == null && also.none { PhotoSuggest.fold(it.nameJa) == read }) cands += Cand(null, read, null, Why.READ)
        val pick = when {
            // A loose station match is offered, not ticked: only the name printed on it is sure
            match != null -> if (sure) 0 else null
            named != null && !weak && also.isEmpty() -> 0
            else -> null
        }
        val problem = when {
            pick != null -> null
            match != null || byRead.near.isNotEmpty() || named != null || also.isNotEmpty() -> Problem.UNSURE
            read != null && weak -> Problem.WEAK
            read != null -> Problem.NOT_ON_PHONE
            !screenshot -> Problem.NOT_EKITAG
            text.isBlank() -> Problem.NO_TEXT
            else -> Problem.NO_MATCH
        }
        // A stamp photo the suggester could not place: the name read off it (owner, 2026-12-22: clear paper stamps said
        // "No name found"), offered against the names on the phone, exactly or a kana slip away; never ticked
        // Matched against the kind of stamp it looks like: a roadside station's text only against roadside stations
        val stampTypes = if (roadside) setOf(ItemType.ROADSIDE_STATION) else STAMP_TYPES
        val readOffStamp = if (!screenshot && match == null && cands.isEmpty()) stampName(text) else null
        val before = cands.size
        if (readOffStamp != null && ReadName.core(readOffStamp).length >= 2) {
            val r = ReadName.match(readOffStamp, known, stampTypes)
            r.exact.take(3).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
            // A kana slip only on names of three characters or more, not one kana and 駅 (round 7 on the phone)
            if (ReadName.fold(readOffStamp).length >= 3) {
                r.near.filter { ReadName.fold(it.nameJa).length >= 3 }.take(3).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.CLOSE) }
            }
        }
        // A name read in pieces round a stamp's edge (round 6 on the phone: Kurosu Ten, Matsudai): a stamp's name on the
        // phone found inside what was read, the longest first; for a roadside stamp also a roadside station sharing a
        // good part of its name (only 十日町 of クロス10十日町 read); offered, never ticked
        // Text that does not look like a roadside stamp still finds a roadside station sharing four characters or more of
        // its name (round 9 on the phone: クロステン十日町 without 道の駅 found nothing)
        // A whole name inside the text is its name; a roadside station sharing only part of it a close match (round 10)
        val whole = if (!screenshot && match == null && cands.isEmpty()) ReadName.within(text, known, stampTypes).take(3) else emptyList()
        val partly = if (!screenshot && match == null && cands.isEmpty()) {
            ReadName.roadsideNear(text, known, threeWithKanji = roadside).filter { k -> whole.none { it.id == k.id } }.take(3 - whole.size)
        } else emptyList()
        whole.forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
        partly.forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.CLOSE) }
        // A station stamp with its station's name but no 駅 (round 10 on the phone: 十日町 on Tokamachi Station's stamp
        // found nothing): that station, offered; only for a stamp's shape, never on a roadside stamp's text
        val bare = if (stamp && !screenshot && !roadside && match == null && cands.isEmpty()) ReadName.stationOnStamp(text, known) else emptyList()
        bare.take(3).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
        val fromStamp = cands.size > before
        // The name read is shown only when it led somewhere; otherwise "No name found" (round 7: 適の駅 was shown). A name
        // found inside the text is shown as printed, so the header and the reason agree (round 10)
        val found = match ?: (whole + partly + bare).firstOrNull()?.let { k -> known.firstOrNull { it.id == k.id } }
        val stampRead = when {
            screenshot -> null
            match != null && suggestion?.rule == PhotoSuggest.Rule.CARD -> CardCode.findAll(text).firstOrNull()
            readOffStamp != null && fromStamp -> readOffStamp
            found != null -> ReadName.part(text, found.nameJa)
            else -> null
        }
        // Never the same thing twice (round 7: Tokamachi Station's two operators' stamps both offered, alike)
        val typeOf = known.filter { k -> cands.any { it.itemId == k.id } }.associate { it.id to it.type }
        val unique = cands.distinctBy { c -> c.itemId?.let { id -> "${typeOf[id]}:${PhotoSuggest.fold(c.nameJa)}" } ?: "own:${c.nameJa}" }
        cands.clear(); cands += unique
        val problemNow = if (fromStamp && cands.isNotEmpty()) Problem.UNSURE else problem
        val tag = if (screenshot) tagDate(text) else null
        // A screenshot is an Ekitag even when the suggester fell back to its station-stamp rule (trial 0.8.2)
        // A card read by its code starts on its card's Card square (round 7 on the phone: no Type was chosen, since
        // "card" is not one of the item's squares; a card's Card square is its stamp kind)
        val suggested0 = if (screenshot) PhotoKind.EKITAG
        else suggestion?.kind?.let { if (it == PhotoBundle.CARD && match != null) PhotoKind.STAMP else it } ?: PhotoKind.OTHER
        // A stamp's text (a roadside station's, or a stamp name that led to an offer) starts on Stamp, not Other (round 9
        // on the phone)
        val kind = if (!screenshot && suggested0 == PhotoKind.OTHER && (roadside || fromStamp)) PhotoKind.STAMP else suggested0
        return P(photo.uri, photo, screenshot, read, tag, cands, pick, kind, tag ?: photo.takenAt, problemNow,
            placeKind = if (read != null) "STATION" else null, stampRead = stampRead, text = text)
    }

    /**
     * What the photo looks like, from its read (round 6 on the phone): one that looks like a manhole cover is a cover
     * from the start, so picking a card for it keeps it the card's cover ([kindFor]) instead of making it the card; a
     * card found in it shows cut and upright ([preview]); a stamp found on paper by its shape ([stamp]) starts on Stamp.
     */
    fun withLook(p: P, cover: Boolean, preview: String?, stamp: Boolean = false): P = p.copy(
        kind = when {
            p.screenshot || p.kind != PhotoKind.OTHER -> p.kind
            cover -> PhotoKind.MANHOLE
            // A card found and cut in it starts on Card (round 7 on the phone: card photos opened with no Type)
            preview != null -> PhotoBundle.CARD
            // A round or oval stamp on paper (round 9 on the phone: three stamp photos started on Other)
            stamp -> PhotoKind.STAMP
            else -> p.kind
        },
        preview = preview ?: p.preview,
    )

    /**
     * The photo's type once an item of [type] is picked for it (owner, 2026-12-22: a stamp photo put on Michi-no-Eki
     * Kurosu Ten Tokamachi stayed "Other" and landed uncut in the page's Other square): the item's own square, its
     * stamp, card or goshuin; an Ekitag screenshot on a station stays an Ekitag; your own Spot, the place. [current]
     * stays when the person chose it ([chosen]).
     */
    fun kindFor(type: ItemType, current: String, chosen: Boolean, screenshot: Boolean): String = when {
        // A card on a card is its Card square (its stamp kind); a card has no square on anything else
        current == PhotoBundle.CARD -> if (isCard(type)) PhotoKind.STAMP else if (chosen) current else PhotoKind.OTHER
        chosen -> current
        // A kind the item has a square for stays (a cover photo on its card, an Ekitag screenshot on a station)
        current != PhotoKind.OTHER && current in squares(type) -> current
        screenshot && (type == ItemType.EKI_STAMP || type == ItemType.EKITAG) -> PhotoKind.EKITAG
        type == ItemType.EKITAG -> PhotoKind.EKITAG
        type == ItemType.PLACE -> PhotoKind.PLACE
        else -> PhotoKind.STAMP
    }

    private fun isCard(type: ItemType?) = type == ItemType.MANHOLE_CARD || type == ItemType.DAM_CARD

    /** What a review row counts its photos as. */
    enum class Count { EKITAG, STATION_STAMP, STAMP, CARD, COVER, GOSHUIN, PHOTO }

    /**
     * The word a row counts its photos in, from their type and the item picked (round 7 on the phone: a manhole card's
     * Card photo was counted as "1 station stamp", since a card's Card square is its stamp kind).
     */
    fun count(kind: String, type: ItemType?): Count = when (kind) {
        PhotoKind.EKITAG -> Count.EKITAG
        PhotoBundle.CARD -> Count.CARD
        PhotoKind.MANHOLE -> Count.COVER
        PhotoKind.GOSHUIN -> Count.GOSHUIN
        PhotoKind.STAMP -> when (type) {
            ItemType.MANHOLE_CARD, ItemType.DAM_CARD -> Count.CARD
            ItemType.GOSHUIN -> Count.GOSHUIN
            ItemType.EKI_STAMP, ItemType.EKITAG -> Count.STATION_STAMP
            // Not known yet, a roadside station or a museum: a stamp, never a station stamp (round 11 on the phone:
            // roadside stamp rows said "1 station stamp")
            else -> Count.STAMP
        }
        else -> Count.PHOTO
    }

    /** The kinds an item of [type] has squares for, as its page shows them. */
    private fun squares(type: ItemType): List<String> = when (type) {
        ItemType.EKI_STAMP, ItemType.EKITAG -> listOf(PhotoKind.STAMP, PhotoKind.EKITAG, PhotoKind.PLACE)
        ItemType.MANHOLE_CARD -> listOf(PhotoKind.STAMP, PhotoKind.MANHOLE, PhotoKind.PLACE)
        ItemType.PLACE -> listOf(PhotoKind.PLACE)
        else -> listOf(PhotoKind.STAMP, PhotoKind.PLACE)
    }

    /**
     * The problem a photo's row says (round 6 on the phone: "Not an Ekitag screenshot" showed on ordinary photos): not
     * being a screenshot only matters for a photo the person marked an Ekitag; everything else as found.
     */
    fun shownProblem(p: P): Problem? = p.problem?.takeIf { it != Problem.NOT_EKITAG || p.kind == PhotoKind.EKITAG }

    /** Whether a photo's date is the time it was taken (not a tag's printed day or a day picked by hand): a timed find. */
    fun timed(p: P): Boolean = p.tagDate == null && p.date != null && p.date == p.photo.takenAt

    /** A place on the phone and where it is, for photos without a name; [coverLat]/[coverLng] a manhole card's cover. */
    data class Spot(
        val id: String, val type: ItemType, val nameJa: String, val nameRomaji: String?,
        val lat: Double?, val lng: Double?, val coverLat: Double? = null, val coverLng: Double? = null,
    )

    /** How far from a place a photo may be taken to be offered it. */
    const val NEAR_M = 300.0
    /** Places this close together are one spot (a station's stamps and the card handed out there). */
    const val SAME_SPOT_M = 50.0
    /** A photo taken this close in time to another of the batch counts as taken where that one was. */
    const val SAME_TIME_MIN = 15

    // In the order offered: stamps first, then cards (a photo without a name is a stamp or a cover, owner 2026-12-22)
    private val NEAR_TYPES = listOf(ItemType.EKI_STAMP, ItemType.ROADSIDE_STATION, ItemType.MUSEUM_STAMP, ItemType.MANHOLE_CARD, ItemType.DAM_CARD)

    fun spots(items: List<Item>): List<Spot> = items.filter { it.type in NEAR_TYPES }
        .map { Spot(it.id, it.type, it.nameJa, it.nameRomaji, it.lat, it.lng, it.coverLat, it.coverLng) }

    private fun dist(aLat: Double, aLng: Double, bLat: Double, bLng: Double) = io.github.thisisartman.collectibles.location.distanceM(aLat, aLng, bLat, bLng)

    /**
     * The places by [lat]/[lng] when one spot is clearly nearest: within [NEAR_M], and anything else at least twice as
     * far (and 50 m farther). A card counts from its cover or where it is handed out, whichever is nearer. Its places
     * (a station's stamps, a card there), best first, and how far the nearest is; null when no spot is clear.
     */
    fun nearest(lat: Double, lng: Double, spots: List<Spot>): Pair<List<Spot>, Int>? {
        val hits = spots.filter { it.type in NEAR_TYPES }.mapNotNull { s ->
            val points = listOfNotNull(
                if (s.lat != null && s.lng != null) s.lat to s.lng else null,
                if (s.coverLat != null && s.coverLng != null) s.coverLat to s.coverLng else null,
            )
            points.map { p -> Triple(s, dist(lat, lng, p.first, p.second), p) }.minByOrNull { it.second }
        }.filter { it.second <= NEAR_M }.sortedBy { it.second }
        val first = hits.firstOrNull() ?: return null
        val (here, others) = hits.partition { dist(it.third.first, it.third.second, first.third.first, first.third.second) <= SAME_SPOT_M }
        val runner = others.firstOrNull()?.second
        if (runner != null && runner < maxOf(2 * first.second, first.second + SAME_SPOT_M)) return null
        val ordered = here.distinctBy { it.first.id }.sortedBy { NEAR_TYPES.indexOf(it.first.type) }
        // How far the place offered first is, not the nearest point of the spot
        return ordered.map { it.first } to Math.round(ordered.first().second).toInt()
    }

    /**
     * Photos without a name (stamp photos, manhole covers) offered the place they were taken at, from their own
     * position, or else from another photo of the batch taken within [SAME_TIME_MIN] minutes whose place is known
     * (owner, 2026-12-22). Offered under Check these, never ticked. Positions stay on the phone.
     */
    fun placeByPosition(ps: List<P>, spots: List<Spot>): List<P> {
        val byId = spots.associateBy { it.id }
        // Several photos of the batch with the very same time were not timed by the camera (copied or saved together):
        // their time tells nothing about where they were taken (round 9 on the phone)
        val sameTime = ps.mapNotNull { it.photo.takenAt?.let { t -> t / 1000 } }.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        // Where each placed photo of the batch was: its own position, else its place's. Not a card's place: a card is
        // handed out and photographed anywhere later (round 9 on the phone: three stamp photos borrowed the place of a
        // card photo and were all offered the same three things)
        val anchors = ps.filter { !it.skipped && it.chosen?.itemId != null && it.photo.takenAt != null }.mapNotNull { a ->
            val placeOfItem = byId[a.chosen!!.itemId]?.takeIf { !isCard(it.type) && a.kind != PhotoBundle.CARD }
            val pos = a.photo.lat?.let { la -> a.photo.lng?.let { la to it } }
                ?: placeOfItem?.let { s -> s.lat?.let { la -> s.lng?.let { la to it } } }
                ?: return@mapNotNull null
            Triple(a, pos, a.chosen!!)
        }
        return ps.map { p ->
            if (p.skipped || p.chosen != null || p.read != null || p.cands.isNotEmpty()) return@map p
            val own = p.photo.lat?.let { la -> p.photo.lng?.let { la to it } }
            if (own != null) {
                val (found, m) = nearest(own.first, own.second, spots) ?: return@map p
                // Taken right by a card's cover: a cover photo, filed as the card's cover once picked
                val cover = coverNearest(own.first, own.second, spots)
                val shot = if (cover && p.kind == PhotoKind.OTHER) p.copy(kind = PhotoKind.MANHOLE) else p
                val ranked = rankNear(shot, found).ifEmpty { return@map p }
                val metres = if (ranked.first().id == found.first().id) m else nearestPoint(own.first, own.second, ranked.first())
                return@map offer(shot, ranked, Near(ranked.first().id, metres))
            }
            val t = p.photo.takenAt ?: return@map p
            if (t / 1000 in sameTime) return@map p
            val a = anchors.filter { it.first.uri != p.uri }.minByOrNull { kotlin.math.abs(it.first.photo.takenAt!! - t) } ?: return@map p
            val min = (kotlin.math.abs(a.first.photo.takenAt!! - t) / 60_000L).toInt()
            if (min > SAME_TIME_MIN) return@map p
            val (found, _) = nearest(a.second.first, a.second.second, spots) ?: return@map p
            // The other photo's own place first, so "Same visit as …?" and its Yes name the same thing (0.8.4 rework)
            val ranked = rankNear(p, found).sortedBy { if (it.id == a.third.itemId) 0 else 1 }.ifEmpty { return@map p }
            offer(p, ranked, Near(ranked.first().id, null, min, a.third.nameJa, a.third.itemId))
        }
    }

    /**
     * The places at a spot as offered to one photo, by its own evidence (round 9 on the phone: every stamp photo of a
     * batch got the same three, a railway station first and a card among them). A card only for a photo of a card or a
     * cover; first what the photo's text shares most of ([ReadName.shared]), then for a roadside stamp's text
     * ([ReadName.roadside]) roadside stations, then stamps before cards as before.
     */
    fun rankNear(p: P, found: List<Spot>): List<Spot> {
        val cards = p.kind == PhotoBundle.CARD || p.kind == PhotoKind.MANHOLE
        val roadside = ReadName.roadside(p.text)
        return found.filter { cards || !isCard(it.type) }
            .map { s -> s to ReadName.shared(p.text, s.nameJa) }
            .sortedWith(
                compareByDescending<Pair<Spot, Int>> { it.second }
                    .thenBy { if (roadside && it.first.type != ItemType.ROADSIDE_STATION) 1 else 0 }
                    .thenBy { NEAR_TYPES.indexOf(it.first.type) },
            ).map { it.first }
    }

    private fun nearestPoint(lat: Double, lng: Double, s: Spot): Int? = listOfNotNull(
        if (s.lat != null && s.lng != null) dist(lat, lng, s.lat, s.lng) else null,
        if (s.coverLat != null && s.coverLng != null) dist(lat, lng, s.coverLat, s.coverLng) else null,
    ).minOrNull()?.let { Math.round(it).toInt() }

    /** Whether the nearest point of any place to [lat]/[lng] is a manhole card's cover. */
    fun coverNearest(lat: Double, lng: Double, spots: List<Spot>): Boolean {
        val points = spots.flatMap { s ->
            listOfNotNull(
                if (s.lat != null && s.lng != null) dist(lat, lng, s.lat, s.lng) to false else null,
                if (s.coverLat != null && s.coverLng != null) dist(lat, lng, s.coverLat, s.coverLng) to true else null,
            )
        }
        return points.minByOrNull { it.first }?.second == true
    }

    private fun offer(p: P, found: List<Spot>, near: Near): P {
        val cands = found.take(3).map { Cand(it.id, it.nameJa, it.nameRomaji, Why.NEAR) }
        return p.copy(cands = cands, pick = null, near = near, problem = Problem.UNSURE)
    }

    /**
     * The prefecture whose catalogue has [read], for "Not on this phone yet": from station names known on the phone
     * without their region ([stations]: name to prefecture), else a city, town or village of that name ([towns]:
     * name and prefecture; 十日町駅 from 十日町市) when only one prefecture has it.
     */
    fun regionFor(read: String, stations: Map<String, String>, towns: List<Pair<String, String>>): String? {
        val core = ReadName.core(read)
        if (core.length < 2) return null
        stations[StationMatch.foldJa(core)]?.let { return it }
        val prefs = towns.filter { (name, _) -> name.length > 1 && name.dropLast(1) == core && name.last() in "市町村区" }.map { it.second }.distinct()
        return prefs.singleOrNull()
    }

    /** The photos not skipped, in cards: one per item or custom spot, one per photo still to check; order as picked. */
    fun groups(ps: List<P>): List<Group> =
        ps.filter { !it.skipped }.groupBy { it.section to it.key }.map { (k, v) -> Group(k.second, k.first, v) }

    // ---- The review grouped by what will happen (0.8.4 rework, owner 2026-12-23, round 2 option B) ----

    /**
     * What happens to a row: it needs you (an answer, or Skip, before it counts), it is New (something not collected
     * yet, or a new custom spot), or it adds photos to something already collected (to a find it has, or as a new visit).
     */
    enum class Outcome { NEEDS_YOU, NEW, ADDS }

    /**
     * An item as it is before the batch is added: its kind, its latest find and that find's photos (for the 30-minute
     * rule, [FindChoice.joins]), and the picture it shows, which an added photo never replaces ([AutoCover.sets]).
     */
    data class Before(val type: ItemType, val latest: Acquisition?, val photos: List<Photo> = emptyList(), val cover: String? = null)

    /** The one plain line under a row's name. */
    sealed interface Line {
        /** "Stamp, 22 Dec 2026", "Stamp and 1 more photo, 22 Dec 2026": a new find; [day] null when none is known. */
        data class Kind(val count: Count, val more: Int, val day: Long?) : Line
        /** "To the 22 Dec 2026 find". */
        data class ToFind(val day: Long?) : Line
        /** "New visit, 23 Dec 2026": something already collected, a find of its own on [day] (past the 30-minute rule). */
        data class NewVisit(val day: Long?) : Line
        /** "New custom spot". */
        data object Custom : Line
        /** "Read as クロステン十日町": the best guess is not sure. */
        data class ReadAs(val read: String) : Line
        /** "Same visit as Kurosu Ten Tokamachi?": taken minutes from a photo of the batch that went to [cand]. */
        data class SameVisit(val cand: Cand) : Line
        /** "Taken 30 m away": taken by the place guessed. */
        data class Away(val metres: Int) : Line
        /** A close name, nothing more to say. */
        data object Close : Line
        /** A clear name, in a region not on the phone. */
        data object NotInRegions : Line
        /** A name read, but too unclear to trust. */
        data object Unclear : Line
        /** Nothing to go on. */
        data object Unknown : Line
    }

    /** A row of the review: its photos, what happens to them, its line, and the picture that stays when there is one. */
    data class Row(val group: Group, val outcome: Outcome, val line: Line, val cover: String? = null) {
        val photos: Int get() = group.shots.size
        val first: P get() = group.shots.first()
        val itemId: String? get() = first.chosen?.itemId
    }

    /**
     * The rows in the order shown (Needs you, New, Adds photos), each with what will happen. The one place that says
     * which group a photo is in and why ([P.section] for sure or not; collected before or not for New or Adds photos;
     * [FindChoice.joins] for which find the photos join). Photos
     * are run in the order Add puts them on, so a second photo of an item joins the find the first one makes.
     */
    fun plan(
        ps: List<P>, before: Map<String, Before>, now: Long = System.currentTimeMillis(),
        /** An item's kind while its [Before] is still loading, so a roadside stamp never reads "Station stamp". */
        typeOf: (String) -> ItemType? = { null },
    ): List<Row> {
        val running = mutableMapOf<String, Pair<Acquisition?, List<Photo>>>()
        val rows = groups(ps).map { g ->
            val first = g.shots.first()
            when (g.section) {
                Section.CHECK -> Row(g, Outcome.NEEDS_YOU, needsLine(first))
                Section.OWN -> Row(g, Outcome.NEW, Line.Custom)
                else -> {
                    val id = first.chosen!!.itemId!!
                    val b = before[id]
                    var (latest, photos) = running[id] ?: (b?.latest to b?.photos.orEmpty())
                    val old = latest?.id
                    var joinsOld = true
                    // The day of the first find this row makes
                    var newDay: Long? = null
                    var madeFind = false
                    for (s in g.shots) {
                        val timed = timed(s)
                        val joins = latest != null && FindChoice.joins(latest, photos, s.date, timed, b?.type, s.kind)
                        if (!joins) {
                            latest = FindChoice.newFind("plan:${s.uri}", id, s.date, timed, s.date ?: now)
                            photos = emptyList()
                            if (!madeFind) { madeFind = true; newDay = s.date }
                        }
                        if (latest.id != old) joinsOld = false
                        photos = photos + Photo(id = "plan:${s.uri}", acquisitionId = latest.id, contentUri = s.uri, role = s.kind, takenAt = s.photo.takenAt, createdAt = now)
                    }
                    running[id] = latest to photos
                    // Something already collected always gains photos, never a New row (Poco check of the rework: C001,
                    // Kurosu Ten, Matsudai and A001 photos a day later were under New): to its find within the 30-minute
                    // rule, else a new visit, a find of its own on the photo's day. Only its picture stays, never on New.
                    val day = g.shots.mapNotNull { it.date }.minOrNull()
                    when {
                        old != null && joinsOld -> Row(g, Outcome.ADDS, Line.ToFind(b?.latest?.acquiredAt), b?.cover)
                        b?.latest != null -> Row(g, Outcome.ADDS, Line.NewVisit(newDay ?: day), b.cover)
                        else -> Row(g, Outcome.NEW, Line.Kind(count(first.kind, b?.type ?: typeOf(id)), g.shots.size - 1, day))
                    }
                }
            }
        }
        return rows.sortedBy { it.outcome.ordinal }
    }

    /** What a row that needs you says: why the guess is offered, or why there is none. */
    fun needsLine(p: P): Line {
        val best = p.cands.firstOrNull()
        val n = p.near
        return when {
            n?.minutes != null && best?.itemId != null && n.otherId == best.itemId -> Line.SameVisit(best)
            n?.metres != null && best?.itemId != null -> Line.Away(n.metres)
            p.problem == Problem.NOT_ON_PHONE -> Line.NotInRegions
            p.problem == Problem.WEAK -> Line.Unclear
            best != null && (p.read ?: p.stampRead) != null -> Line.ReadAs((p.read ?: p.stampRead)!!)
            best != null -> Line.Close
            else -> Line.Unknown
        }
    }

    /**
     * One photo as Add photos read it, for the detailed log (the dev app always): what was read and what was made of
     * it, so a phone check sees why a photo landed where it did (Poco check of the rework: the log had only two lines
     * for the whole batch). [n] counts from 1.
     */
    fun logLine(n: Int, total: Int, p: P): String {
        val day = p.date?.let { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(it)) } ?: "none"
        val offered = p.cands.take(4).joinToString { "${it.nameRomaji ?: it.nameJa} (${it.why})" }.ifEmpty { "nothing" }
        return "Photo $n of $total: ${p.section}, picked ${p.chosen?.let { it.nameRomaji ?: it.nameJa } ?: "none"}; offered $offered; " +
            "problem ${p.problem ?: "none"}; type ${p.kind}; day $day; screenshot ${p.screenshot}; name read ${p.read ?: p.stampRead ?: "none"}; " +
            "text \"" + p.text.replace(Regex("[\\r\\n\\u2028\\u2029]+"), " / ").take(400) + "\""
    }

    /** Whether a row that needs you can be answered with Yes in place: its best guess is something on the phone. */
    fun canSayYes(p: P): Boolean = p.section == Section.CHECK && p.cands.firstOrNull()?.inList == true

    /** Yes in the row: the best guess is taken, and the photo's type follows the item ([kindFor]). */
    fun answerYes(p: P, type: ItemType?): P {
        if (p.cands.isEmpty()) return p
        val kind = type?.let { kindFor(it, p.kind, false, p.screenshot) } ?: p.kind
        return p.copy(pick = 0, problem = null, kind = kind)
    }

    /** The photos Add puts in: every photo in New and Adds photos; none that still need you, none skipped. */
    fun addCount(rows: List<Row>): Int = rows.filter { it.outcome != Outcome.NEEDS_YOU }.sumOf { it.photos }

    /** A row after Add: the item its photos went to (a custom spot's new id too), to open its page. */
    data class Added(val row: Row, val itemId: String)

    /** How a card's dates read: one day, the same day for all, two days, or how many. */
    sealed interface Dates {
        data object None : Dates
        data class One(val day: Long) : Dates
        data class Same(val day: Long, val all: Boolean) : Dates
        data class Two(val first: Long, val second: Long) : Dates
        data class OneUndated(val day: Long) : Dates
        data class Many(val days: Int) : Dates
    }

    private fun dayOf(ms: Long): Int = Calendar.getInstance().run { timeInMillis = ms; get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR) }

    fun dates(g: Group): Dates {
        val n = g.shots.size
        val byDay = g.shots.map { s -> s.date?.let { dayOf(it) to it } }
        val known = byDay.filterNotNull().distinctBy { it.first }.sortedBy { it.second }.map { it.second }
        val undated = byDay.any { it == null }
        return when {
            known.isEmpty() -> Dates.None
            n == 1 -> Dates.One(known[0])
            known.size == 1 && !undated -> Dates.Same(known[0], n > 2)
            known.size == 1 && n == 2 -> Dates.OneUndated(known[0])
            known.size == 2 && !undated -> Dates.Two(known[0], known[1])
            else -> Dates.Many(known.size + if (undated) 1 else 0)
        }
    }
}
