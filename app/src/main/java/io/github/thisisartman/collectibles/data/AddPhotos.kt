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
     * card found by the number printed on it. VISIT: taken within the 30-minute rule of a find of it, or of a photo of
     * the batch that went to it. CITY: a manhole card of the city printed on a cover photo.
     */
    enum class Why { NAME, CLOSE, ALSO_HAS, READ, PICKED, CUSTOM, NEAR, CODE, VISIT, CITY }

    /** One answer to "What is it?": an item on the phone ([itemId]), or a custom spot to make (itemId null). */
    data class Cand(val itemId: String?, val nameJa: String, val nameRomaji: String?, val why: Why, val part: String? = null) {
        val inList: Boolean get() = itemId != null
    }

    /**
     * NOT_ON_PHONE: a clear station name nothing on the phone has (a region to download or update, [P.region], when
     * known). WEAK: a read too odd to trust (one letter, mixed kana), shown as read. For an Ekitag screen
     * ([EkitagScreen]): WHICH_COMPANY, the station has an Ekitag per company and the stamp names none; NO_EKITAG, the
     * station is on the phone but has no Ekitag in the catalogue yet.
     */
    enum class Problem { NOT_EKITAG, NO_MATCH, NO_TEXT, UNSURE, NOT_ON_PHONE, WEAK, WHICH_COMPANY, NO_EKITAG }

    /**
     * Why a photo without a name is offered a place: taken [metres] from it, or [minutes] from a find already on the
     * phone or another photo of the batch ([other], that find's or photo's item name; [otherId], its item).
     */
    data class Near(val itemId: String, val metres: Int?, val minutes: Int? = null, val other: String? = null, val otherId: String? = null)

    /** ALREADY: the picture is in Meguri already ([Already]) and Add photos leaves it out. */
    enum class Section { CHECK, READY, OWN, SKIPPED, ALREADY }

    /**
     * A picked photo that is in Meguri already (owner, 2026-12-26), on item [itemId]: the same file (its name and size,
     * as Meguri keeps them for every photo it adds, [SamePhoto]), or, [byLook], a copy that looks the same
     * ([PictureLook]: saved again, sent through a chat app, shrunk).
     */
    data class Already(
        val itemId: String, val byLook: Boolean,
        /** The day of the find the matched photo is on, when known: an Ekitag screen of another day is another visit ([lookCounts]). */
        val day: Long? = null,
    )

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
        /** In Meguri already: shown as Already added and left out of Add, unless [addAnyway]. */
        val already: Already? = null,
        /** Add anyway, from the photo's sheet: the photo is then like any other. */
        val addAnyway: Boolean = false,
        /** The picture's look ([PictureLook]), when read: two copies of one picture in a batch are one picture. */
        val look: Long? = null,
        /** The item whose photo this one looked like but that names another station or day ([lookCounts]), for the log. */
        val lookOff: String? = null,
        /**
         * The kind the picture itself looks like ([withLook]): an Ekitag screen, a stamp on paper, a card or a manhole
         * cover; null when it shows none of them. Kept when the person picks another Type, for [looksOther].
         */
        val looks: String? = null,
        /** The person picked the Type in the photo's sheet: it is kept as picked, never sorted by the picture ([looksOther]). */
        val kindChosen: Boolean = false,
        /**
         * What was read off a manhole card that no card on the phone has ([Problem.NOT_ON_PHONE]): its whole code, or with
         * none read the town printed on it (its prefecture in [region]).
         */
        val cardRead: String? = null,
        /** Whether Meguri has a download for [region]: null when not known (no word from the server yet). */
        val regionPublished: Boolean? = null,
    ) {
        val chosen: Cand? get() = pick?.let { cands.getOrNull(it) }
        /** Whether the photo shows as Already added and is left out of Add. */
        val leftOut: Boolean get() = already != null && !addAnyway
        val section: Section get() = when {
            skipped -> Section.SKIPPED
            leftOut -> Section.ALREADY
            chosen?.itemId != null -> Section.READY
            chosen != null -> Section.OWN
            else -> Section.CHECK
        }
        // Each photo already added is a row of its own, never one with the item's other photos
        val key: String get() = if (leftOut) "already:$uri" else chosen?.let { it.itemId ?: "own:${it.nameJa}" } ?: "photo:$uri"
    }

    /** A photo already on an item, as [alreadyIn] compares it: its file's name and size, and its look when known. */
    data class Stored(val itemId: String, val name: String?, val size: Long?, val look: Long? = null, val day: Long? = null)

    /**
     * Whether a picked photo is in Meguri already (owner, 2026-12-26): first by its source, the file's [name] and [size]
     * as the gallery gives them, which Meguri keeps for every photo it adds ([SamePhoto]); then by its [look]
     * ([PictureLook]), so a copy saved again or shrunk is still known. The first match wins; null when none.
     */
    fun alreadyIn(name: String?, size: Long?, look: Long?, stored: List<Stored>): Already? {
        stored.firstOrNull { name != null && size != null && it.name == name && it.size == size }?.let { return Already(it.itemId, byLook = false) }
        if (look == null) return null
        return stored.filter { it.look != null && PictureLook.same(look, it.look) }
            .minByOrNull { PictureLook.apart(look, it.look!!) }?.let { Already(it.itemId, byLook = true, day = it.day) }
    }

    /**
     * The pictures of a stored photo whose looks count for [alreadyIn]: its picture before any cut, when kept, and the
     * picture it shows now (its cut copy), so a copy of either is known (Poco, 2026-12-27: Meguri's own cut copies of
     * the C001 cover and the Kurosu stamp, byte for byte, were not known: only the picture before the cut was looked
     * at). None for a photo whose file is gone.
     */
    fun lookAddresses(p: Photo): List<String> = if (p.missing) emptyList() else listOfNotNull(p.originalUri, p.contentUri).distinct()

    /** What Add photos learns of the picked photos before the review, by address: those in Meguri already, and each one's look. */
    data class InMeguri(val already: Map<String, Already> = emptyMap(), val looks: Map<String, Long> = emptyMap())

    /** For the log: the stored look nearest [look], as the item it is on and how many bits apart; null when none. */
    fun nearestLook(look: Long, stored: List<Stored>): Pair<String, Int>? =
        stored.filter { it.look != null }.minByOrNull { PictureLook.apart(look, it.look!!) }?.let { it.itemId to PictureLook.apart(look, it.look!!) }

    /**
     * The stored photos as [alreadyIn] compares them by look: one entry for each of a photo's pictures with a look, with
     * the day of its find ([dayOf], by find id) when known.
     */
    fun storedLooks(photos: List<Photo>, itemOf: Map<String, String>, looks: Map<String, Long?>, dayOf: Map<String, Long?> = emptyMap()): List<Stored> =
        photos.flatMap { p ->
            val item = itemOf[p.acquisitionId] ?: return@flatMap emptyList()
            lookAddresses(p).mapNotNull { a -> looks[a]?.let { Stored(item, null, null, it, dayOf[p.acquisitionId]) } }
        }

    data class Group(val key: String, val section: Section, val shots: List<P>)

    private val STATION = Regex("[\\u4E00-\\u9FFF\\u3040-\\u30FF\\u3005ヶヵ]{1,12}駅")
    private val DATE = Regex("(20\\d{2})\\s*[./年-]\\s*(\\d{1,2})\\s*[./月-]\\s*(\\d{1,2})")
    private val STATION_TYPES = setOf(ItemType.EKITAG, ItemType.EKI_STAMP, ItemType.PLACE)
    /** What a screenshot's station name is matched to ([build]): an Ekitag, or a spot of your own. */
    private val READ_TYPES = setOf(ItemType.EKITAG, ItemType.PLACE)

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

    // The status bar's clock: the first line of a screenshot's text starting with a time ("09:44")
    private val CLOCK = Regex("^\\s*([01]?\\d|2[0-3])\\s*[:：]\\s*([0-5]\\d)(?!\\d)")

    /** [day] (any time on it) at the clock read off the top of a screenshot ([text]'s first line); null when none. */
    fun clockOn(day: Long, text: String): Long? {
        val m = CLOCK.find(PhotoSuggest.fold(text).lineSequence().firstOrNull().orEmpty()) ?: return null
        return Calendar.getInstance().apply {
            timeInMillis = day
            set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); set(Calendar.MINUTE, m.groupValues[2].toInt())
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sameDay(a: Long, b: Long): Boolean = dayOf(a) == dayOf(b)

    private val STATION_RULES = setOf(PhotoSuggest.Rule.EKITAG, PhotoSuggest.Rule.STATION)
    private val STAMP_TYPES = setOf(ItemType.EKI_STAMP, ItemType.ROADSIDE_STATION, ItemType.MUSEUM_STAMP, ItemType.FERRY_STAMP)

    /**
     * Whether [text] is enough for the reader to stop turning a photo in Add photos: a card's number, or a name it can
     * place on the phone (round 10 on the phone: a misread name read first could stop the turns that read the real one,
     * Tokamachi Station's stamp said No name found). A stamp whose name is only partly read is read further.
     */
    fun namesKnown(text: String, known: List<PhotoSuggest.Known>): Boolean {
        if (CardCode.findAll(text).isNotEmpty()) return true
        // A stamp's name the review offers ([build]: stamps of the kind the text looks like) printed in full, even with no
        // 道の駅 or 駅 read beside it (Poco check of addphotos3: クロステン十日町 alone)
        val roadside = ReadName.roadside(text)
        if (ReadName.clear(text, known, if (roadside) setOf(ItemType.ROADSIDE_STATION) else STAMP_TYPES).isNotEmpty()) return true
        // A roadside stamp's text is named only by a roadside station: any other name stopped here would be dropped there
        if (roadside) return false
        if (!ReadName.namesSomething(text)) return false
        // The same clear read [build] names a stamp by (owner, 2026-12-23): a partial match stopped here would be dropped
        // there, and the photo would say No name read with the real name never read
        return ReadName.clear(text, known, known.mapTo(HashSet()) { it.type }.filterNotTo(HashSet()) { isCard(it) }).isNotEmpty()
    }

    /** One photo as first shown, from its text and the suggestion ([PhotoSuggest.suggestAll]) for it. */
    fun build(
        photo: SharedPhoto, text: String, screenshot: Boolean, suggestion: PhotoSuggest.Suggestion?, known: List<PhotoSuggest.Known>,
        /** The photo has a stamp's shape on paper ([PhotoSuggest.Read.stamp]). */
        stamp: Boolean = false,
        /** It looks like a manhole cover ([PhotoSuggest.Read.cover]). */
        cover: Boolean = false,
        /** A card was found and cut in it ([PhotoSuggest.Read.preview]), or its text is a card's ([PhotoSuggest.Read.card]). */
        card: Boolean = false,
    ): P {
        if (EkitagScreen.isScreen(text)) return screen(photo, text, known)
        // A card by what it prints, whatever its frame colour, is never a cover (Poco check of 0.8.5: red and yellow
        // cards were filed as covers); a cover prints none of it, so a cover photo still never collects the card
        val card = !screenshot && PhotoSuggest.isCard(card, text)
        val cover = cover && !card
        // A card is only ever a card: never the station or stamp of a name printed on it (見本市 is no 見本駅)
        val suggestion = if (card && suggestion?.rule != PhotoSuggest.Rule.CARD) null else suggestion
        val suggested =(suggestion?.target as? PhotoSuggest.Target.Existing)?.id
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
        // A photo that is not a screenshot is named from its text only on a clear read, its name printed in full
        // ([ReadName.clear]); a card by its number as before (owner, 2026-12-23: rounds 8 to 11 offered unrelated places
        // from partial reads of curved stamp text)
        val unclear = !screenshot && firstMatch != null && suggestion?.rule != PhotoSuggest.Rule.CARD &&
            ReadName.clear(text, listOf(firstMatch), setOf(firstMatch.type)).isEmpty()
        val match = if (dropped || wrongKind || unclear) null else firstMatch
        val existing = match?.id
        val core = read?.removeSuffix("駅")
        // The read against every name on the phone: exactly, or a kana slip away (まつたい for まつだい)
        // A name read is a screenshot's: matched against Ekitags and your own spots only, never a station's stamp of the
        // name listed first (owner, 2026-12-31: Ekitags recorded as the station's stamp); the stamp is still offered below
        val byTag = if (read != null && match == null) ReadName.match(read, known, READ_TYPES) else ReadName.Result(emptyList(), emptyList())
        // With no Ekitag or spot of the name, the station's stamps are offered, never ticked, as for the Ekitag app's
        // screen ("No Ekitag here in the catalogue yet"): what is picked becomes the station's Ekitag ([KindRoute])
        val stampsOnly = read != null && match == null && byTag.exact.isEmpty() && byTag.near.isEmpty()
        val byRead = if (stampsOnly) ReadName.match(read!!, known) else byTag
        val named = byRead.exact.firstOrNull()
        // One company's Ekitag of several of the name is never taken in passing: each is offered with its company
        val companies = byRead.exact.distinctBy { it.id }.size > 1
        val cands = mutableListOf<Cand>()
        // Ticked and its reason from one place (round 10 on the phone: A001 was ticked under Sure matches while its sheet
        // said Close match): a card by its number, a name printed on it, a loose station match only offered
        val sure = match != null && (exactish || !screenshot || suggestion?.rule !in STATION_RULES)
        val matchWhy = when {
            suggestion?.rule == PhotoSuggest.Rule.CARD -> Why.CODE
            sure -> Why.NAME
            else -> Why.CLOSE
        }
        match?.let { cands += Cand(it.id, it.nameJa, it.nameRomaji, matchWhy) }
        if (companies) byRead.exact.distinctBy { it.id }.take(4).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME, part = it.operator) }
        else named?.let { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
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
            named != null && !weak && also.isEmpty() && !companies && !stampsOnly -> 0
            else -> null
        }
        val problem = when {
            pick != null -> null
            companies && !stampsOnly -> Problem.WHICH_COMPANY
            stampsOnly && named != null -> Problem.NO_EKITAG
            match != null || byRead.near.isNotEmpty() || named != null || also.isNotEmpty() -> Problem.UNSURE
            read != null && weak -> Problem.WEAK
            read != null -> Problem.NOT_ON_PHONE
            !screenshot -> Problem.NOT_EKITAG
            text.isBlank() -> Problem.NO_TEXT
            else -> Problem.NO_MATCH
        }
        // A stamp photo the suggester could not place: a stamp's name on the phone printed in full in what was read, even
        // in pieces round its edge (round 6 on the phone), the longest first; offered, never ticked. Only a clear read
        // names a stamp (owner, 2026-12-23): no close match, no part of a name, no letter-slip; a photo with nothing clear
        // goes by where and when it was taken ([placeByPosition]), else it says No name read.
        // Matched against the kind of stamp it looks like: a roadside station's text only against roadside stations
        val stampTypes = if (roadside) setOf(ItemType.ROADSIDE_STATION) else STAMP_TYPES
        // Stamp names are only for stamps: never on a cover or a card (Poco check of addphotos3: the C001 cover read 十日町
        // and was offered Tokamachi Station)
        val stampLike = !screenshot && !cover && !card
        val before = cands.size
        val whole = if (stampLike && match == null && cands.isEmpty()) ReadName.clear(text, known, stampTypes).take(3) else emptyList()
        whole.forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
        // A station stamp with its station's name but no 駅 (round 10 on the phone: 十日町 on Tokamachi Station's stamp
        // found nothing): that station, offered; only for a stamp's shape, never on a roadside stamp's text
        val bare = if (stamp && stampLike && !roadside && match == null && cands.isEmpty()) ReadName.stationOnStamp(text, known) else emptyList()
        bare.take(3).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.NAME) }
        val fromStamp = cands.size > before
        // A whole code of a card the phone doesn't have: said as read, with the prefecture its digits name, to download
        // when Meguri has it (Poco check of 0.8.5: a code like this said No name read)
        val have = if (card) known.mapNotNullTo(HashSet()) { it.code } else emptySet()
        val codeRead = if (card && match == null && cands.isEmpty()) CardCode.findAll(text).firstOrNull { it !in have } else null
        // A card with part of its code read and several cards fitting it (and its town): each offered, the person picks
        // (Poco check of 0.8.5); one that fits alone was taken by the suggester
        val byParts = if (card && codeRead == null && match == null && cands.isEmpty()) PhotoSuggest.cardsByParts(text, known) else emptyList()
        byParts.take(4).forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.CODE) }
        // A cover with its city printed on it: that city's manhole cards, offered after any find it was taken beside in
        // time ([placeByPosition]); a card with its town printed and no part of its code read the same
        val city = if ((cover || card) && codeRead == null && !screenshot && match == null && cands.isEmpty()) ReadName.cityOnCover(text, known) else null
        city?.second?.take(3)?.forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.CITY) }
        // No code read, and a prefecture printed on the card that no card on the phone is in (青森県 試験市): the town
        // as read, and whose card it is
        val printed = if (card && codeRead == null && match == null && cands.isEmpty()) CardCode.placeOnCard(text)
            ?.takeIf { (pref, _) -> known.none { it.type == ItemType.MANHOLE_CARD && it.prefecture == pref } } else null
        // A town alone, its prefecture not read ("試作村"): shown as read, its prefecture looked up by the town's name
        // where the phone knows it ([MainViewModel])
        val townOnly = if (card && codeRead == null && printed == null && match == null && cands.isEmpty() && CardCode.placeOnCard(text) == null)
            CardCode.townOnCard(text) else null
        val cardRead = codeRead ?: printed?.let { (pref, town) -> town ?: pref } ?: townOnly
        val cardRegion = codeRead?.let(CardCode::prefectureOf) ?: printed?.first
        // The name read is shown only when it led somewhere; otherwise "No name read" (round 7: 適の駅 was shown). A name
        // found inside the text is shown as printed, so the header and the reason agree (round 10)
        val found = match ?: (whole + bare).firstOrNull()?.let { k -> known.firstOrNull { it.id == k.id } }
        val stampRead = when {
            screenshot -> null
            // A card by its code, or by part of it with its town: what was read of them, as its row goes by (Poco retest
            // of 0.8.5: a card picked by part of its code said No name found)
            match != null && suggestion?.rule == PhotoSuggest.Rule.CARD -> CardCode.readOnCard(text)
            byParts.isNotEmpty() -> CardCode.readOnCard(text)
            // A station's name with the 駅 printed after it, as read ("十日町駅")
            found != null -> ReadName.part(text, found.nameJa)?.let { part ->
                val station = found.type == ItemType.EKI_STAMP || found.type == ItemType.EKITAG
                if (station && folded.replace("\n", "").contains(part + "駅")) part + "駅" else part
            }
            city != null -> city.first
            cardRead != null -> cardRead
            else -> null
        }
        // Never the same thing twice (round 7: Tokamachi Station's two operators' stamps both offered, alike)
        val typeOf = known.filter { k -> cands.any { it.itemId == k.id } }.associate { it.id to it.type }
        // but one company's Ekitag and another's of the same name are two things
        val unique = cands.distinctBy { c -> c.itemId?.let { id -> "${typeOf[id]}:${PhotoSuggest.fold(c.nameJa)}:${c.part.takeIf { companies }}" } ?: "own:${c.nameJa}" }
        cands.clear(); cands += unique
        val problemNow = when {
            (fromStamp || city != null || byParts.isNotEmpty()) && cands.isNotEmpty() -> Problem.UNSURE
            cardRead != null -> Problem.NOT_ON_PHONE
            else -> problem
        }
        val tag = if (screenshot) tagDate(text) else null
        // A screenshot with no time of its own (no EXIF, no date taken, no time in its name): the clock at the top of its
        // screen on the tag's day (Poco check of addphotos4: the 09:44 Tokamachi screenshot was logged at 12:00)
        val shot = if (photo.takenAt == null && tag != null) photo.copy(takenAt = clockOn(tag, text)) else photo
        // When it was taken, if that is the tag's day; else the tag's day
        val date = when {
            tag == null -> shot.takenAt
            shot.takenAt != null && sameDay(shot.takenAt, tag) -> shot.takenAt
            else -> tag
        }
        // A screenshot is an Ekitag even when the suggester fell back to its station-stamp rule (trial 0.8.2)
        // A card read by its code starts on its card's Card square (round 7 on the phone: no Type was chosen, since
        // "card" is not one of the item's squares; a card's Card square is its stamp kind)
        val suggested0 = if (screenshot) PhotoKind.EKITAG
        else suggestion?.kind?.let { if (it == PhotoBundle.CARD && match != null) PhotoKind.STAMP else it } ?: PhotoKind.OTHER
        // A stamp's text (a roadside station's, or a stamp name that led to an offer) starts on Stamp, not Other (round 9
        // on the phone)
        val kind = if (!screenshot && suggested0 == PhotoKind.OTHER && (roadside || fromStamp)) PhotoKind.STAMP else suggested0
        return P(photo.uri, shot, screenshot, read, tag, cands, pick, kind, date, problemNow,
            placeKind = if (read != null) "STATION" else null, stampRead = stampRead, text = text,
            region = cardRegion, cardRead = cardRead)
    }

    /**
     * The Ekitag app's "stamp acquired" screen ([EkitagScreen], owner 2026-12-31: Higashi-Hanno's screen went to
     * Minami-Senju): an Ekitag photo of the station named on it, by name only, exactly. One Ekitag of the name is taken;
     * one per company is asked unless the stamp names the company (JR東日本); with no Ekitag of the name, the station's
     * stamps are offered with "No Ekitag in the catalogue yet"; with nothing of the name, nothing is guessed. Never a
     * close name, a near station or a time-based guess. The day printed under スタンプ獲得 is the day collected.
     */
    private fun screen(photo: SharedPhoto, text: String, known: List<PhotoSuggest.Known>): P {
        val name = EkitagScreen.station(text)
        val tag = EkitagScreen.date(text)
        // The clock at the top of the screen on the tag's day when the file has no time; the time kept on the tag's day
        val shot = if (photo.takenAt == null && tag != null) photo.copy(takenAt = clockOn(tag, text)) else photo
        val date = when {
            tag == null -> shot.takenAt
            shot.takenAt != null && sameDay(shot.takenAt, tag) -> shot.takenAt
            else -> tag
        }
        fun cand(k: PhotoSuggest.Known, company: Boolean) = Cand(k.id, k.nameJa, k.nameRomaji, Why.NAME, part = if (company) k.operator else null)
        val answer = name?.let { EkitagScreen.answer(it, text, known) }
        val cands: List<Cand>
        val pick: Int?
        val problem: Problem?
        when (answer) {
            null -> { cands = emptyList(); pick = null; problem = if (text.isBlank()) Problem.NO_TEXT else Problem.NO_MATCH }
            is EkitagScreen.Answer.One -> { cands = listOf(cand(answer.k, false)); pick = 0; problem = null }
            is EkitagScreen.Answer.Choose -> { cands = answer.ks.map { cand(it, true) }; pick = null; problem = Problem.WHICH_COMPANY }
            is EkitagScreen.Answer.NoTag -> { cands = answer.stations.map { cand(it, answer.stations.size > 1) }; pick = null; problem = Problem.NO_EKITAG }
            // A spot of your own only on the person's tap, as for any name nothing on the phone has
            EkitagScreen.Answer.Missing -> { cands = listOf(Cand(null, name.orEmpty(), null, Why.READ));pick = null; problem = Problem.NOT_ON_PHONE }
        }
        return P(photo.uri, shot, true, name, tag, cands, pick, PhotoKind.EKITAG, date, problem,
            placeKind = if (name != null) "STATION" else null, text = text)
    }

    /**
     * Whether a photo found in Meguri already by its look ([alreadyIn]) is taken as already added: for an Ekitag screen
     * only when the item it was found on has the name on the screen (owner, 2026-12-31: every "stamp acquired" screen is
     * the same white card on a dimmed page, so a new station's screen looked like a Minami-Senju screen already added).
     * The same file (name and size) always counts. The second value is the item's name when a look was set aside, for
     * the log.
     */
    fun lookCounts(p: P, already: Already?, known: List<PhotoSuggest.Known>): Pair<Already?, String?> {
        if (already == null || !already.byLook) return already to null
        val item = known.firstOrNull { it.id == already.itemId }
        val off = null to (item?.let { it.nameRomaji ?: it.nameJa } ?: already.itemId)
        // A screen of another day is another visit (Poco, 2027-01-01: Tokamachi's 29 Dec screen was Already added to the
        // find of 30 Dec): its look only counts on a find of the day it shows
        if (!sameDayOrUnknown(p.tagDate, already.day)) return off
        if (EkitagScreen.isScreen(p.text)) {
            val name = EkitagScreen.station(p.text)
            val same = item != null && name != null && sameName(item.nameJa, name)
            return if (same) already to null else off
        }
        // Any other photo with a name read off it counts only on the thing of that name (Poco, 2027-01-01: a stamp read as
        // 八色駅 was Already added to Kawagoe Station by its look); with no name read, by its look as before
        val named = p.cands.filter { it.why == Why.NAME || it.why == Why.CODE }
        if (named.isEmpty()) return already to null
        val same = named.any { it.itemId == already.itemId || (item != null && sameName(item.nameJa, it.nameJa)) }
        return if (same) already to null else off
    }

    private fun sameName(a: String, b: String): Boolean = StationMatch.foldJa(ReadName.core(a)) == StationMatch.foldJa(ReadName.core(b))

    /** Whether two days are one, or either is unknown. */
    private fun sameDayOrUnknown(a: Long?, b: Long?): Boolean = a == null || b == null || sameDay(a, b)

    /** Whether two photos of a batch with the same look are one picture: on a screen, only when they show one day. */
    private fun samePicture(a: P, b: P): Boolean =
        a.look != null && b.look != null && PictureLook.same(a.look, b.look) && sameDayOrUnknown(a.tagDate, b.tagDate)

    /**
     * The kind the photo looks like ([P.looks]) when the person picked another Type for it: shown on its row with a tap
     * to switch ([useLook]); null otherwise (owner, 2027-01-01: the Type picked is kept, nothing changes unless tapped).
     * A card on a card's Card square is the card.
     */
    fun looksOther(p: P): String? {
        val looks = p.looks ?: return null
        if (!p.kindChosen) return null
        val same = p.kind == looks || (looks == PhotoBundle.CARD && p.kind == PhotoKind.STAMP && p.preview != null)
        return if (same) null else looks
    }

    /** The photo switched to the kind it looks like ([looksOther]); where it goes then follows that kind ([KindRoute]). */
    fun useLook(p: P): P = p.looks?.let { p.copy(kind = it, kindChosen = false) } ?: p

    /** Whether "No date on the tag" is the line under Collected: only for a tag, an Ekitag screen or a photo filed as one. */
    fun saysNoTagDate(p: P, kind: String): Boolean = p.screenshot || kind == PhotoKind.EKITAG

    /**
     * What the photo looks like, from its read (round 6 on the phone): one that looks like a manhole cover is a cover
     * from the start, so picking a card for it keeps it the card's cover ([kindFor]) instead of making it the card; a
     * card found in it shows cut and upright ([preview]); a stamp found on paper by its shape ([stamp]) starts on Stamp.
     */
    fun withLook(p: P, cover: Boolean, preview: String?, stamp: Boolean = false, card: Boolean = false): P {
        // A card by its cut or by what it prints ([PhotoSuggest.isCard]) is never a cover (Poco check of 0.8.5)
        val isCard = !p.screenshot && PhotoSuggest.isCard(card || preview != null, p.text)
        val isCover = cover && !isCard
        return p.copy(
            kind = when {
                p.screenshot || p.kind != PhotoKind.OTHER -> p.kind
                isCover -> PhotoKind.MANHOLE
                // A card found in it starts on Card (round 7 on the phone: card photos opened with no Type)
                isCard -> PhotoBundle.CARD
                // A round or oval stamp on paper (round 9 on the phone: three stamp photos started on Other)
                stamp -> PhotoKind.STAMP
                else -> p.kind
            },
            preview = preview ?: p.preview,
            looks = when {
                p.screenshot -> PhotoKind.EKITAG
                isCover -> PhotoKind.MANHOLE
                isCard -> PhotoBundle.CARD
                stamp -> PhotoKind.STAMP
                else -> null
            },
        )
    }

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
        // A cover photo on anything but a manhole card is no stamp of it (owner, 2026-12-31: a cover was recorded as a
        // station's stamp): it stays a photo
        current == PhotoKind.MANHOLE && type != ItemType.MANHOLE_CARD -> PhotoKind.OTHER
        // A kind the item has a square for stays (a cover photo on its card, an Ekitag screenshot on a station)
        current != PhotoKind.OTHER && current in squares(type) -> current
        screenshot && (type == ItemType.EKI_STAMP || type == ItemType.EKITAG) -> PhotoKind.EKITAG
        type == ItemType.EKITAG -> PhotoKind.EKITAG
        type == ItemType.PLACE -> PhotoKind.PLACE
        else -> PhotoKind.STAMP
    }

    private fun isCard(type: ItemType?) = type == ItemType.MANHOLE_CARD || type == ItemType.DAM_CARD || type == ItemType.PLACE_CARD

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
            ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD -> Count.CARD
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
        // Every card has a Back square (item pages, owner 2026-12-21)
        ItemType.MANHOLE_CARD -> listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.MANHOLE, PhotoKind.PLACE)
        ItemType.DAM_CARD, ItemType.PLACE_CARD -> listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.PLACE)
        ItemType.PLACE -> listOf(PhotoKind.PLACE)
        else -> listOf(PhotoKind.STAMP, PhotoKind.PLACE)
    }

    /**
     * The problem a photo's row says (round 6 on the phone: "Not an Ekitag screenshot" showed on ordinary photos): not
     * being a screenshot only matters for a photo the person marked an Ekitag; everything else as found.
     */
    fun shownProblem(p: P): Problem? = p.problem?.takeIf { it != Problem.NOT_EKITAG || p.kind == PhotoKind.EKITAG }

    /**
     * Whether a photo's date is the time it was taken (not a tag's printed day or a day picked by hand): a timed find. A
     * screenshot taken on its tag's day keeps its time ([build]).
     */
    fun timed(p: P): Boolean = p.date != null && p.date == p.photo.takenAt

    /** A place on the phone and where it is, for photos without a name; [coverLat]/[coverLng] a manhole card's cover. */
    data class Spot(
        val id: String, val type: ItemType, val nameJa: String, val nameRomaji: String?,
        val lat: Double?, val lng: Double?, val coverLat: Double? = null, val coverLng: Double? = null,
    )

    /** How far from a place a photo may be taken to be offered it. */
    const val NEAR_M = 300.0
    /** Places this close together are one spot (a station's stamps and the card handed out there). */
    const val SAME_SPOT_M = 50.0
    /**
     * A photo taken this close in time to a find on the phone, or to another photo of the batch, counts as the same visit:
     * the 30-minute rule ([FindChoice.APART_MS]).
     */
    const val SAME_TIME_MIN = 30

    /**
     * A find already on the phone at [at]: its own time ([own]), or the time a photo on it was taken. A photo's time
     * counts for the 30-minute rule, but the minutes a photo is from a find are told from the find's own time (Poco check
     * of addphotos4: the very picture added was already on the find, so the log said "0 min").
     */
    data class FindTime(
        val itemId: String, val at: Long, val own: Boolean = false,
        /** The find collects its thing ([CoverFind.counts]): only such a find makes a cover sure ([placeByPosition]). */
        val counts: Boolean = true,
    )

    /**
     * The times of the finds on the phone within [SAME_TIME_MIN] of any of [times] (the batch's photos): each find's own
     * time when it has one (not a catch-up), and the time each photo on it was taken.
     */
    fun findTimes(finds: List<Acquisition>, photos: List<Photo>, times: List<Long>): List<FindTime> {
        if (times.isEmpty()) return emptyList()
        val window = SAME_TIME_MIN * 60_000L
        fun near(t: Long) = times.any { kotlin.math.abs(it - t) <= window }
        val byId = finds.associateBy { it.id }
        val own = finds.filter { it.acquiredAt != null && TripReport.hasTime(it) && near(it.acquiredAt) }.map { FindTime(it.itemId, it.acquiredAt!!, own = true, counts = CoverFind.counts(it)) }
        val shots = photos.mapNotNull { ph ->
            val t = ph.takenAt ?: return@mapNotNull null
            val f = byId[ph.acquisitionId] ?: return@mapNotNull null
            if (near(t)) FindTime(f.itemId, t, counts = CoverFind.counts(f)) else null
        }
        return (own + shots).distinct()
    }

    // In the order offered: stamps first, then cards (a photo without a name is a stamp or a cover, owner 2026-12-22)
    private val NEAR_TYPES = listOf(ItemType.EKI_STAMP, ItemType.ROADSIDE_STATION, ItemType.MUSEUM_STAMP, ItemType.FERRY_STAMP, ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD)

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
     * position (owner, 2026-12-22), or else by time: a find on the phone ([finds]) or a named photo of the batch taken
     * within [SAME_TIME_MIN] minutes, closest in time first ("Same visit as …?", Poco check of addphotos3: Kurosu Ten and
     * Matsudai stamps with times and no position got nothing though both were found that day), then the other places
     * where the batch's photo was. A stamp or other photo only by stamps and places, a cover or card only by cards.
     * Offered under Needs you, never ticked. Positions stay on the phone.
     */
    fun placeByPosition(ps: List<P>, spots: List<Spot>, finds: List<FindTime> = emptyList()): List<P> {
        val byId = spots.associateBy { it.id }
        // Several photos of the batch with the very same time were not timed by the camera (copied or saved together):
        // their time tells nothing about where they were taken (round 9 on the phone)
        // Copies of one picture (the same look) are one picture, not several saved together (Poco, 2026-12-27: two
        // copies of the C001 cover were both offered A001 by the city, while one alone went to C001 by its time)
        val sameTime = ps.filter { it.photo.takenAt != null }.groupBy { it.photo.takenAt!! / 1000 }
            .filter { (_, g) -> pictures(g) > 1 }.keys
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
        // Every named photo of the batch with a time, position or not: a time to go by ([FindTime])
        val named = ps.filter { !it.skipped && it.chosen?.itemId != null && it.photo.takenAt != null }
        val window = SAME_TIME_MIN * 60_000L
        return ps.map { p ->
            // Nothing to go on but a city on a cover ([Why.CITY]): a place or a visit is offered before it
            if (p.skipped || p.chosen != null || p.read != null || p.cands.any { it.why != Why.CITY }) return@map p
            val own = p.photo.lat?.let { la -> p.photo.lng?.let { la to it } }
            if (own != null) {
                val (found, m) = nearest(own.first, own.second, spots) ?: return@map p
                // Taken right by a card's cover: a cover photo, filed as the card's cover once picked
                val cover = coverNearest(own.first, own.second, spots)
                val shot = if (cover && p.kind == PhotoKind.OTHER) p.copy(kind = PhotoKind.MANHOLE) else p
                // Ranked by what the photo looks like: one only taken by a cover may still be a stamp (owner case, 2026-12-22)
                val ranked = rankNear(p, found, own, alsoCards = shot !== p).ifEmpty { return@map p }
                val metres = if (ranked.first().id == found.first().id) m else nearestPoint(own.first, own.second, ranked.first())
                return@map offer(shot, ranked.map { Cand(it.id, it.nameJa, it.nameRomaji, Why.NEAR) }, Near(ranked.first().id, metres))
            }
            val t = p.photo.takenAt ?: return@map p
            if (t / 1000 in sameTime) return@map p
            // By time: finds on the phone and named photos of the batch within the 30-minute rule, of a kind the photo
            // can be (a cover or card photo a card's, anything else never a card's), closest first
            val cards = p.kind == PhotoKind.MANHOLE || p.kind == PhotoBundle.CARD
            fun fits(id: String) = byId[id]?.let { it.type in NEAR_TYPES && (if (cards) isCard(it.type) else !isCard(it.type)) } == true
            val hits = (finds.map { Hit(it.itemId, kotlin.math.abs(it.at - t), find = true, own = it.own, counts = it.counts) } +
                named.filter { it.uri != p.uri }.map { Hit(it.chosen!!.itemId!!, kotlin.math.abs(it.photo.takenAt!! - t), find = false, own = false) })
                .filter { it.dt <= window && fits(it.id) }
            val visits = hits.sortedBy { it.dt }.distinctBy { it.id }.map { it.id to minutesFrom(hits.filter { h -> h.id == it.id }) }
            val visitCands = visits.mapNotNull { (id, _) -> byId[id]?.let { Cand(it.id, it.nameJa, it.nameRomaji, Why.VISIT) } }
            // The places where the batch's photo nearest in time was (its position, else its place's)
            val a = anchors.filter { it.first.uri != p.uri }.minByOrNull { kotlin.math.abs(it.first.photo.takenAt!! - t) }
                ?.takeIf { kotlin.math.abs(it.first.photo.takenAt!! - t) <= window }
            val there = a?.let { anc -> nearest(anc.second.first, anc.second.second, spots)?.first?.let { rankNear(p, it, anc.second) } }.orEmpty()
                .map { Cand(it.id, it.nameJa, it.nameRomaji, Why.NEAR) }
            val all = (visitCands + there).distinctBy { it.itemId }.ifEmpty { return@map p }
            val first = visits.firstOrNull()
            val near = if (first != null && visitCands.isNotEmpty()) {
                Near(visitCands.first().itemId!!, null, first.second, visitCands.first().nameJa, visitCands.first().itemId)
            } else {
                // The batch's photo went to something not offered for this photo (an Ekitag): its places, by its time
                val anc = a!!
                Near(all.first().itemId!!, null, (kotlin.math.abs(anc.first.photo.takenAt!! - t) / 60_000L).toInt(), anc.third.nameJa, anc.third.itemId)
            }
            val offered = offer(p, all, near)
            // A cover taken within the 30-minute rule of a find of one card, and of nothing else of its kind, is that
            // card's, as sure as its number would be (Poco check of addphotos4: the C001 cover 26 minutes after the C001
            // find was asked about)
            // Only a find of the card itself: a cover photographed for a card not collected ([CoverFind]) is no such find
            // (owner, 2026-12-31: when a town has several cover designs and Meguri can't tell, it asks)
            val sure = p.kind == PhotoKind.MANHOLE && visits.size == 1 && hits.any { it.find && it.counts && it.id == visits[0].first } &&
                offered.cands.firstOrNull()?.itemId == visits[0].first
            if (sure) offered.copy(pick = 0, problem = null) else offered
        }
    }

    /** How many different pictures [ps] are: photos with the same look are one; a photo without a look counts alone. */
    private fun pictures(ps: List<P>): Int {
        val seen = mutableListOf<P>()
        var n = 0
        for (p in ps) {
            if (p.look != null && seen.any { samePicture(it, p) }) continue
            if (p.look != null) seen += p
            n++
        }
        return n
    }

    /** One time a photo was taken near: of item [id], [dt] ms apart, a find's ([find]) own time ([own]) or a photo's. */
    private data class Hit(val id: String, val dt: Long, val find: Boolean, val own: Boolean, val counts: Boolean = true)

    /**
     * The minutes a photo is from an item's times ([hits]): from the find's own time when it has one, else from a photo
     * taken at another moment; a photo of the very same second is this picture already on the find.
     */
    private fun minutesFrom(hits: List<Hit>): Int {
        val ms = hits.filter { it.own }.minOfOrNull { it.dt }
            ?: hits.filter { it.dt >= 1000 }.minOfOrNull { it.dt }
            ?: hits.minOf { it.dt }
        return (ms / 60_000L).toInt()
    }

    /**
     * The places at a spot as offered to one photo, of the photo's own kind (round 9 on the phone: every stamp photo of a
     * batch got the same three, a railway station first and a card among them). A card only for a photo of a card or a
     * cover; for a roadside stamp's look ([ReadName.roadside]: 道の駅 or a national road read) roadside stations first;
     * then stamps before cards as before; then the nearest to [at], where the photo (or the batch's photo it went with)
     * was taken. Never by how much of a name the text shares (owner, 2026-12-23: by position and time only).
     */
    fun rankNear(p: P, found: List<Spot>, at: Pair<Double, Double>, alsoCards: Boolean = false): List<Spot> {
        val cards = p.kind == PhotoBundle.CARD || p.kind == PhotoKind.MANHOLE
        val roadside = ReadName.roadside(p.text)
        // A card or cover photo only a card's, as by time ([placeByPosition]): never the station's stamp beside the cover
        // (owner, 2026-12-31: a cover was recorded as the station's stamp)
        // ([alsoCards]: a photo only taken by a card's cover, stamps first and the card after them)
        return found.filter { if (cards) isCard(it.type) else alsoCards || !isCard(it.type) }
            .sortedWith(
                compareBy<Spot> { if (roadside && it.type != ItemType.ROADSIDE_STATION) 1 else 0 }
                    .thenBy { NEAR_TYPES.indexOf(it.type) }
                    .thenBy { nearestPoint(at.first, at.second, it) ?: Int.MAX_VALUE },
            )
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

    /** [found] offered first, three at most, then a cover's city cards ([Why.CITY]) it had. */
    private fun offer(p: P, found: List<Cand>, near: Near): P {
        val cands = (found.take(3) + p.cands.filter { it.why == Why.CITY }).distinctBy { it.itemId }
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
     * ALREADY: the picture is in Meguri already and is not added (owner, 2026-12-26); last, so its group is at the foot.
     */
    enum class Outcome { NEEDS_YOU, NEW, ADDS, ALREADY }

    /** Whether Add puts a row's photos in: New and Adds photos only, never one that needs you or is already added. */
    fun adds(row: Row): Boolean = row.outcome == Outcome.NEW || row.outcome == Outcome.ADDS

    /**
     * An item as it is before the batch is added: its kind, its latest find and that find's photos (for the 30-minute
     * rule, [FindChoice.joins]), and the picture it shows, which an added photo never replaces ([AutoCover.sets]).
     */
    data class Before(
        val type: ItemType, val latest: Acquisition?, val photos: List<Photo> = emptyList(), val cover: String? = null,
        /** Whether it is collected: a find that counts ([CoverFind.counts]); null to go by [latest]. */
        val collected: Boolean? = null,
    )

    /** The one plain line under a row's name. */
    sealed interface Line {
        /** "Stamp, 22 Dec 2026", "Stamp and 1 more photo, 22 Dec 2026": a new find; [day] null when none is known. */
        data class Kind(val count: Count, val more: Int, val day: Long?) : Line
        /** "To the 22 Dec 2026 find". */
        data class ToFind(val day: Long?) : Line
        /**
         * "New visit, 23 Dec 2026": something already collected, a find of its own on [day] (past the 30-minute rule).
         * [days]: each new find's day when the row makes more than one ("New visits, 20 and 21 Dec 2026"), else empty.
         */
        data class NewVisit(val day: Long?, val days: List<Long> = emptyList()) : Line
        /** "New custom spot". */
        data object Custom : Line
        /** "Read as クロステン十日町": the best guess is not sure. */
        data class ReadAs(val read: String) : Line
        /** "Same visit as Kurosu Ten Tokamachi?": taken within 30 minutes of a find of [cand], or of a batch photo of it. */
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
        /** "Which company's Ekitag?": an Ekitag screen of a station with one per company, the stamp naming none. */
        data object WhichCompany : Line
        /** "No Ekitag here in the catalogue yet": an Ekitag screen of a station with only its stamps on the phone. */
        data object NoEkitag : Line
        /** "Not in the catalogue yet": an Ekitag screen of a station no region of the catalogue has. */
        data object NotInCatalogue : Line
        /** "Already added": the picture is in Meguri already, on the item [P.already] names. */
        data object Already : Line
        /** "Manhole cover photographed, 22 Dec 2026": covers of a card not collected, which stays to get ([CoverFind]). */
        data class CoverOnly(val day: Long?) : Line
        /** "Aomori card": a card read ([P.cardRead]) of a [prefecture] not on the phone, its download offered. */
        data class CardOfRegion(val prefecture: String) : Line
        /** "Aomori card. Aomori isn't in Meguri yet": a card code read of a [prefecture] Meguri has no download for. */
        data class CardNotInMeguri(val prefecture: String) : Line
        /** "No card with this number on your phone": a card code read that no card has, its region on the phone. */
        data object CardNotInCatalogue : Line
    }

    /**
     * Whether a row that needs you offers its region's download ([P.region]): a name or card code read in a region not
     * on the phone or out of date. For a card only when Meguri is known to have a download for it ([P.regionPublished]):
     * the region its code names may not exist yet.
     */
    fun offersRegion(p: P): Boolean = p.problem == Problem.NOT_ON_PHONE && p.region != null &&
        (if (p.cardRead != null) p.regionPublished == true else p.regionPublished != false)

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
        val rows = groups(copiesInBatch(ps)).map { g ->
            val first = g.shots.first()
            when (g.section) {
                Section.CHECK -> Row(g, Outcome.NEEDS_YOU, needsLine(first))
                Section.ALREADY -> Row(g, Outcome.ALREADY, Line.Already)
                Section.OWN -> Row(g, Outcome.NEW, Line.Custom)
                else -> {
                    val id = first.chosen!!.itemId!!
                    val b = before[id]
                    val type = b?.type ?: typeOf(id)
                    val rowDay = g.shots.mapNotNull { it.date }.minOrNull()
                    // Ekitags picked for a station's stamp go on the station's Ekitag, or a new one of your own there
                    // ([KindRoute]): never photos added to the stamp (owner, 2026-12-31)
                    if (type == ItemType.EKI_STAMP && g.shots.all { it.kind == PhotoKind.EKITAG }) {
                        return@map Row(g, Outcome.NEW, Line.Kind(Count.EKITAG, g.shots.size - 1, rowDay))
                    }
                    // Covers of a card not collected: a cover find, the card still to get ([CoverFind])
                    val collected = b?.collected ?: (b?.latest?.let(CoverFind::counts) == true)
                    if (type == ItemType.MANHOLE_CARD && !collected && g.shots.all { it.kind == PhotoKind.MANHOLE }) {
                        return@map Row(g, Outcome.ADDS, Line.CoverOnly(rowDay))
                    }
                    var (latest, photos) = running[id] ?: (b?.latest to b?.photos.orEmpty())
                    val old = latest?.id
                    var joinsOld = true
                    // The day of the first find this row makes
                    var newDay: Long? = null
                    var madeFind = false
                    // Every find's day this row makes: two screens of 20 and 21 Dec are two visits, and the line names both
                    val newDays = mutableListOf<Long>()
                    for (s in g.shots) {
                        val timed = timed(s)
                        val joins = latest != null && FindChoice.joins(latest, photos, s.date, timed, b?.type, s.kind)
                        if (!joins) {
                            latest = FindChoice.newFind("plan:${s.uri}", id, s.date, timed, s.date ?: now)
                            photos = emptyList()
                            if (!madeFind) { madeFind = true; newDay = s.date }
                            s.date?.let { newDays += it }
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
                        b?.latest != null -> Row(g, Outcome.ADDS, Line.NewVisit(newDay ?: day, newDays.sorted().takeIf { it.size > 1 }.orEmpty()), b.cover)
                        else -> Row(g, Outcome.NEW, Line.Kind(count(first.kind, b?.type ?: typeOf(id)), g.shots.size - 1, day))
                    }
                }
            }
        }
        return rows.sortedBy { it.outcome.ordinal }
    }

    /**
     * Copies of one picture in one batch, picked onto the same thing, are one photo (adding matrix, 2026-12-31: a copy
     * saved in another folder was added twice): each later copy, by its look ([PictureLook]), shows as Already added on
     * that thing and is left out of Add, unless added anyway from its sheet.
     */
    fun copiesInBatch(ps: List<P>): List<P> {
        val kept = mutableListOf<P>()
        return ps.map { p ->
            val id = p.chosen?.itemId
            val look = p.look
            if (p.skipped || p.already != null || id == null || look == null) return@map p
            // A screen of another day is another visit, however alike the screens look (Poco, 2027-01-01)
            val first = kept.firstOrNull { k -> k.chosen?.itemId == id && samePicture(k, p) }
            if (first != null && !p.addAnyway) p.copy(already = Already(id, byLook = true)) else p.also { kept += it }
        }
    }

    /** What a row that needs you says: why the guess is offered, or why there is none. */
    fun needsLine(p: P): Line {
        val best = p.cands.firstOrNull()
        val n = p.near
        return when {
            p.problem == Problem.WHICH_COMPANY -> Line.WhichCompany
            p.problem == Problem.NO_EKITAG -> Line.NoEkitag
            // A card's code read that no card on the phone has: whose card it is (Poco check of 0.8.5)
            p.problem == Problem.NOT_ON_PHONE && p.cardRead != null -> p.region?.let { r ->
                if (p.regionPublished == false) Line.CardNotInMeguri(r) else Line.CardOfRegion(r)
            } ?: if (CardCode.findAll(p.cardRead).isNotEmpty()) Line.CardNotInCatalogue else Line.Unknown
            // An Ekitag screen's station that no region of the catalogue has ([P.region] none)
            p.problem == Problem.NOT_ON_PHONE && p.region == null && EkitagScreen.isScreen(p.text) -> Line.NotInCatalogue
            n?.minutes != null && best?.itemId != null && n.otherId == best.itemId -> Line.SameVisit(best)
            best?.why == Why.VISIT && best.itemId != null -> Line.SameVisit(best)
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
     * for the whole batch). [n] counts from 1. Two short lines (Poco check of addphotos3: the long single line never showed
     * on the Logs page): what was made of it, then the text read, line breaks and control characters as " / ".
     * Each under [LOG_LINE] characters (Poco check of addphotos4: lines of 88 to 298 characters): the group it shows in
     * ([outcome], else its section), what it goes to or the best guess with "?", why, when it was taken and its type;
     * then the first [LOG_TEXT] characters read. The type is the one the photo's sheet shows ([typeWord]), with [type]
     * the kind of the item picked (round 11 on the phone: A001's card photo, Card in its sheet, was logged as "stamp").
     */
    fun logLines(n: Int, total: Int, p: P, outcome: Outcome? = null, type: ItemType? = null): List<String> {
        val group = when (outcome) {
            Outcome.NEEDS_YOU -> "needs you"
            Outcome.NEW -> "new"
            Outcome.ADDS -> "adds photos"
            Outcome.ALREADY -> "already added"
            null -> when (p.section) {
                Section.CHECK -> "needs you"
                Section.READY -> "ready"
                Section.OWN -> "new"
                Section.SKIPPED -> "skipped"
                Section.ALREADY -> "already added"
            }
        }
        val c = p.chosen ?: p.cands.firstOrNull()
        val who = c?.let { (it.nameRomaji ?: it.nameJa).take(40) + if (p.chosen == null) "?" else "" } ?: "nothing"
        val why = p.already?.takeIf { p.leftOut }?.let { if (it.byLook) "same look" else "same file" } ?: logReason(p, c)
        val fmt = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
        val time = when {
            p.date == null -> "no time"
            p.tagDate != null && p.date == p.tagDate -> fmt.format(java.util.Date(p.date)).take(5) + " tag day"
            else -> fmt.format(java.util.Date(p.date))
        }
        val text = p.text.replace(Regex("[\\p{Cntrl}\\u2028\\u2029\\u0085]+"), " / ").replace(Regex("\\s+"), " ").trim().take(LOG_TEXT)
        return listOfNotNull(
            "Photo $n/$total: $group, $who, $why, $time, ${typeWord(p, type)}".take(LOG_LINE),
            if (text.isEmpty()) "Photo $n/$total read nothing" else "Photo $n/$total read \"$text\"",
            // A look set aside ([lookCounts]): why it is not Already added
            p.lookOff?.let { "Photo $n/$total looks like a photo on ${it.take(40)}, another station or day".take(LOG_LINE) },
        )
    }

    /** Why a photo goes where it does, in a few words, for [logLines]. */
    private fun logReason(p: P, c: Cand?): String {
        val nr = p.near
        return when {
            // An Ekitag screen ([screen]): what kept it from being taken
            p.chosen == null && p.problem == Problem.WHICH_COMPANY -> "tag screen, which company"
            p.chosen == null && p.problem == Problem.NO_EKITAG -> "tag screen, no tag in catalogue"
            p.chosen == null && p.problem == Problem.NOT_ON_PHONE && EkitagScreen.isScreen(p.text) ->
                if (p.region == null) "tag screen, not in catalogue" else "tag screen, not on phone"
            c?.why == Why.NAME && EkitagScreen.isScreen(p.text) -> "tag screen, name"
            c == null -> when (p.problem) {
                Problem.NOT_ON_PHONE -> "not on phone"
                Problem.WEAK -> "hard to read"
                else -> if (p.text.isBlank()) "no text" else "no name read"
            }
            c.why == Why.CODE -> "card no."
            c.why == Why.NAME -> "name"
            c.why == Why.CLOSE -> "close name"
            c.why == Why.ALSO_HAS -> "in its name"
            c.why == Why.READ || c.why == Why.CUSTOM -> "custom"
            c.why == Why.PICKED -> "picked"
            c.why == Why.CITY -> "city on cover"
            nr?.minutes != null -> "visit ${nr.minutes} min"
            nr?.metres != null -> "${nr.metres} m away"
            else -> c.why.name.lowercase()
        }
    }

    /** How long a log line may be, and how much of a photo's text the log keeps. */
    const val LOG_LINE = 99
    const val LOG_TEXT = 40

    /**
     * A photo's type as its sheet's Type shows it, in English for the log: with an item picked, the type the sheet starts
     * on ([kindFor]) named as the item's page names it ([io.github.thisisartman.collectibles.ui.kindLabel]: a stamp on a
     * manhole card is its "card"); with none, the type as picked. Kept in step with those labels by AddPhotosLogTest.
     */
    fun typeWord(p: P, type: ItemType?): String {
        if (type == null) return when (p.kind) {
            PhotoKind.EKITAG -> "ekitag"
            PhotoKind.STAMP -> "stamp"
            PhotoKind.MANHOLE -> "manhole cover"
            PhotoKind.GOSHUIN -> "goshuin"
            PhotoBundle.CARD -> "card"
            PhotoKind.PLACE -> "location"
            else -> "other"
        }
        return when (kindFor(type, p.kind, false, p.screenshot)) {
            PhotoKind.STAMP -> when (type) {
                ItemType.EKI_STAMP, ItemType.EKITAG -> "station stamp"
                ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD -> "card"
                ItemType.GOSHUIN -> "goshuin"
                ItemType.CUSTOM -> "the collectible"
                ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.PLACE, ItemType.FERRY_STAMP -> "stamp"
            }
            PhotoKind.GOSHUIN -> "goshuin"
            PhotoKind.EKITAG -> "ekitag"
            PhotoKind.MANHOLE -> "manhole cover"
            PhotoKind.PLACE -> when (type) {
                ItemType.EKI_STAMP, ItemType.EKITAG -> "station photo"
                ItemType.GOSHUIN -> "shrine or temple"
                else -> "location"
            }
            PhotoBundle.CARD -> "card"
            else -> "other"
        }
    }

    /**
     * The batch in the detailed log ([io.github.thisisartman.collectibles.debug.FileLog.d]: the dev app always, the
     * release with Developer mode): two lines per photo ([logLines]), in the groups the review shows ([rows]), each
     * photo's type by the item picked for it ([typeOf]).
     */
    fun logBatch(
        log: io.github.thisisartman.collectibles.debug.FileLog, ps: List<P>, rows: List<Row> = emptyList(),
        typeOf: (String) -> ItemType? = { null },
    ) {
        val outcome = rows.flatMap { r -> r.group.shots.map { it.uri to r.outcome } }.toMap()
        ps.forEachIndexed { i, p ->
            logLines(i + 1, ps.size, p, outcome[p.uri], p.chosen?.itemId?.let(typeOf)).forEach { log.d("AddPhotos", it) }
        }
    }

    /**
     * Whether a row that needs you says "No name read": only when nothing was read that the sheet shows (Poco check of
     * addphotos4: the C001 cover's row said it while its sheet said Read 十日町).
     */
    fun saysNoName(p: P): Boolean = p.read == null && p.stampRead == null

    /**
     * What the photo's sheet shows under Read from the photo: the name or code read, as its row says it; null when
     * nothing was read.
     */
    fun sheetRead(p: P): String? = p.read ?: p.stampRead

    /**
     * Whether the sheet says No name found: only when nothing was read and nothing is picked (Poco retest of 0.8.5: No
     * name found beside Card number matches).
     */
    fun saysNoNameFound(p: P): Boolean = sheetRead(p) == null && p.chosen == null

    /** Whether a row that needs you can be answered with Yes in place: its best guess is something on the phone. */
    fun canSayYes(p: P): Boolean = p.section == Section.CHECK && p.cands.firstOrNull()?.inList == true &&
        // One company's Ekitag of several is never taken in passing: the sheet shows them all
        p.problem != Problem.WHICH_COMPANY

    /**
     * Whether a photo's row offers "Add as a custom spot" (owner, 2027-01-02): any photo still to answer with no match
     * in your regions, camera photos too (0.8.4 offered it for screenshots only). Not where Yes is offered, and not for
     * an Ekitag screen whose railway is to pick.
     */
    fun offersCustom(p: P): Boolean = p.section == Section.CHECK && !canSayYes(p) && p.problem != Problem.WHICH_COMPANY

    /**
     * The photo as a new custom spot named [name] of the Type [kind]: it takes the place of a custom name given before,
     * the matches offered stay, and the place kind picked before stays (else the one its Type is, [customPlaceKind]).
     */
    fun asCustom(p: P, name: String, kind: String): P {
        val cands = p.cands.filter { it.itemId != null } + Cand(null, name.trim(), null, Why.CUSTOM)
        return p.copy(cands = cands, pick = cands.lastIndex, kind = kind, placeKind = p.placeKind ?: customPlaceKind(kind), problem = null)
    }

    /**
     * Done in a photo's sheet (owner, 2027-01-02: Done did nothing with a typed name and no match): nothing picked, a
     * name typed in the search and no result ([hits] 0), the name is a new custom spot of the Type picked. Otherwise
     * the answer as it is.
     */
    fun done(p: P, typed: String, hits: Int, kind: String): P =
        if (p.chosen == null && typed.isNotBlank() && hits == 0) asCustom(p, typed, kind) else p

    /** What a custom spot is by its Type, as [io.github.thisisartman.collectibles.ui.PlaceKind] names it. */
    fun customPlaceKind(kind: String): String = when (kind) {
        PhotoKind.EKITAG, PhotoKind.STAMP -> "STATION"
        PhotoKind.GOSHUIN -> "SHRINE"
        PhotoKind.MANHOLE, PhotoBundle.CARD -> "CITY"
        else -> "OTHER"
    }

    /** Yes in the row: the best guess is taken, and the photo's type follows the item ([kindFor]). */
    fun answerYes(p: P, type: ItemType?): P {
        if (p.cands.isEmpty()) return p
        val kind = type?.let { kindFor(it, p.kind, false, p.screenshot) } ?: p.kind
        return p.copy(pick = 0, problem = null, kind = kind)
    }

    /**
     * The "Skipped 4 photos." note at the top of the review: on from the first Skip, counting the photos skipped now, and
     * off only once none is (owner, 2026-12-23: after five skips one Put back hid it). Answering a photo leaves it.
     */
    data class SkipNote(val on: Boolean = false) {
        fun skipped(): SkipNote = SkipNote(true)
        fun putBack(skippedNow: Int): SkipNote = SkipNote(on && skippedNow > 0)
        /** The count the note shows, or null when it is not shown. */
        fun shown(ps: List<P>): Int? = ps.count { it.skipped }.takeIf { on && it > 0 }
    }

    /** The photos Add puts in: every photo in New and Adds photos; none that still need you, none skipped, none already added. */
    fun addCount(rows: List<Row>): Int = rows.filter(::adds).sumOf { it.photos }

    /** A row after Add: the item its photos went to (a custom spot's new id too), to open its page. */
    data class Added(
        val row: Row, val itemId: String,
        /** The finds its photos landed on: a row whose finds are all gone leaves the list ([AddPhotosState.withoutGone]). */
        val finds: Set<String> = emptySet(),
        /** The photos Add put in for it. */
        val photos: Int = 0,
    )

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
