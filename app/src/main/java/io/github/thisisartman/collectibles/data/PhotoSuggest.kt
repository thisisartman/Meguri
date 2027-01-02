package io.github.thisisartman.collectibles.data

import java.text.Normalizer

/**
 * Where a photo most likely goes, from the text read off it on the phone (#206, owner 2026-11-27). Used when photos
 * come in at once (sharing, or a photo file's photos that its list doesn't place). Only ever a suggestion: the person
 * confirms each with one tap. Only an item already on the phone (catalogue or your own) is ever suggested; a photo
 * whose text points at nothing on the phone stays unsorted (null). On the Poco's reader (2026-11-28), 7 of 8 wrong
 * answers were new items named from misread text (越役田駅 for 吉田駅), so no new item is ever made from text.
 * Pure, for tests.
 *
 * The rules, first that applies wins:
 *  1. [Rule.CARD] A manhole card code (13-100-Y001) of a card on this phone: that card, the photo in its Card slot,
 *     with the cover position printed on it. A look-alike card letter (L read as I) only when one card fits.
 *  2. [Rule.GOSHUIN] 奉拝 with a date: a goshuin on the phone whose name is in the text.
 *  3. [Rule.EKITAG] The Ekitag app's "stamp acquired" screen ([EkitagScreen]): the Ekitag of the station named on it,
 *     by name only, exactly (one of several companies' only when the stamp names it), else its one station stamp
 *     (where it becomes an Ekitag of your own at that station, [KindRoute]),
 *     else nothing. Any other screenshot with a station name on it: that station's Ekitag.
 *  4. [Rule.OTHER_STAMP] 乗船記念, 搭乗記念 or 入館記念: a ferry or museum stamp on the phone whose name is in the text,
 *     even with a station's stamp on the same page.
 *  5. [Rule.STATION] A name ending in 駅 on a photo that is not a screenshot: that station's stamp. First a station named exactly that (with the line
 *     in the text deciding between two of one name: 浅草駅 of the 浅草線); then the notebook's station matcher
 *     ([StationMatch]), never taking a longer name that only starts with the one read (浅草 is not 浅草橋, as 駅
 *     follows straight after); then the last letters before 駅, for a line name misread in front of it; last, one
 *     letter off (称彦 for 弥彦), only when a single station in [region] is that close.
 *  6. [Rule.GOSHUIN] 神社, 寺 or 宮: a goshuin on the phone whose name is in the text.
 *  7. [Rule.OTHER_STAMP] 記念 or 館: a museum, ferry or other stamp on the phone whose name is in the text.
 */
object PhotoSuggest {
    enum class Rule { CARD, EKITAG, STATION, GOSHUIN, OTHER_STAMP }

    /** An item on this phone, as the rules need it. */
    data class Known(
        val id: String, val type: ItemType, val nameJa: String, val nameRomaji: String? = null, val code: String? = null,
        val prefecture: String? = null,
        /** A station's or Ekitag's railway company ([EkitagScreen.operatorOf]): what tells one company's Ekitag from another's. */
        val operator: String? = null,
    )

    fun known(items: List<Item>): List<Known> = items.map {
        val station = it.type == ItemType.EKITAG || it.type == ItemType.EKI_STAMP
        Known(it.id, it.type, it.nameJa, it.nameRomaji, it.code, it.prefecture,
            if (station) EkitagScreen.operatorOf(it.type, it.catalogKey, it.lineName) else null)
    }

    /** How many photos coming in at once get read: 1, so a single shared photo is read too (owner question open; 2 turns it off). */
    const val READ_FROM = 1

    sealed interface Target {
        data class Existing(val id: String) : Target
        /** A new item of your own, made when the person confirms. Text never suggests one (see above); kept for the page. */
        data class New(val type: ItemType, val name: String) : Target
    }

    /** [kind] is the photo kind it is filed as (the app still sorts it by what it shows); [cover] a card's printed position. */
    data class Suggestion(val rule: Rule, val type: ItemType, val target: Target, val kind: String, val cover: CoverCoords.LatLng? = null)

    /** One photo as read: its text, and whether it is a screenshot. */
    /** [cover]: it looks like a manhole cover; [preview]: a picture of the card in it, cut and upright (round 6 on the phone). */
    data class Read(
        val text: String, val screenshot: Boolean, val cover: Boolean = false, val preview: String? = null, val stamp: Boolean = false,
        /** A manhole card, by its cut or what it prints ([isCard]), whatever its frame colour (Poco check of 0.8.5). */
        val card: Boolean = false,
    )

    /**
     * Whether the text is the Ekitag app's own screen ("スタンプ獲得" over the station's name): an Ekitag screenshot even
     * when the file does not look like a screenshot (owner, 2026-12-22: the まつだい駅 Ekitag was filed as a second
     * station stamp, its file having lost the screenshot's name on the way).
     */
    fun looksLikeEkitag(text: String): Boolean = EkitagScreen.isScreen(text)

    private val DATE = Regex("令和|平成|[0-9０-９一二三四五六七八九十元]+\\s*[年月日]")
    private val SHRINE = Regex("神社|寺|宮")
    private val OTHER = Regex("記念|館")
    private val STRONG_OTHER = Regex("乗船記念|搭乗記念|入館記念")
    private val NOTE = Regex("[(（](.*?)[)）]")

    /**
     * Spaces next to Japanese dropped (a reader spaces out each letter: "柏 崎 駅"), spaces between English words kept,
     * and lines kept apart, so names don't run together.
     */
    internal fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC)
        .replace(Regex("(?<=[^\\x00-\\x7F])[ \\t]+|[ \\t]+(?=[^\\x00-\\x7F])"), "").trim()

    /** The name without a note in brackets: "豪徳寺" for "豪徳寺 (世田谷)". */
    private fun core(name: String) = fold(name).replace(NOTE, "").trim()

    /** The note in brackets: "都営浅草線" for "浅草駅 (都営浅草線)". */
    private fun note(name: String) = NOTE.find(fold(name))?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Photos read together (a share, or a photo file's unlisted photos): each is suggested on its own; then those left
     * may take a station one letter off, among the prefectures the others were found in (all, if none was).
     */
    fun suggestAll(reads: List<Read>, known: List<Known>): List<Suggestion?> {
        val first = reads.map { suggest(it.text, it.screenshot, known, region = emptySet()) }
        val byId = known.associateBy { it.id }
        val region = first.mapNotNull { (it?.target as? Target.Existing)?.id?.let { id -> byId[id]?.prefecture } }.toSet().ifEmpty { null }
        return reads.mapIndexed { i, r -> first[i] ?: suggest(r.text, r.screenshot, known, region) }
    }

    /**
     * [region]: the prefectures a one-letter-off station may be in; null for anywhere, empty for none (no such guess).
     */
    fun suggest(text: String, screenshot: Boolean, known: List<Known>, region: Set<String>? = null): Suggestion? {
        val t = fold(text)
        if (t.isEmpty()) return null
        card(text, known)?.let { return it }
        // Words only a goshuin, a ferry or a museum stamp says decide what it is: with nothing of that name here it stays
        // unsorted, never the station stamp also on the page
        if ("奉拝" in t && DATE.containsMatchIn(t)) return named(Rule.GOSHUIN, ItemType.GOSHUIN, t, known)
        // The Ekitag app's screen: its station by name only, exactly, never a close or near one (owner, 2026-12-31:
        // Higashi-Hanno's screen went to Minami-Senju); one company's Ekitag of several only when the stamp names it
        if (EkitagScreen.isScreen(text)) {
            val name = EkitagScreen.station(text) ?: return null
            return when (val a = EkitagScreen.answer(name, text, known)) {
                is EkitagScreen.Answer.One -> Suggestion(Rule.EKITAG, ItemType.EKITAG, Target.Existing(a.k.id), PhotoKind.EKITAG)
                is EkitagScreen.Answer.NoTag ->
                    a.stations.singleOrNull()?.let { Suggestion(Rule.EKITAG, ItemType.EKI_STAMP, Target.Existing(it.id), PhotoKind.EKITAG) }
                else -> null
            }
        }
        if (screenshot) station(t, ItemType.EKITAG, Rule.EKITAG, PhotoKind.EKITAG, known, region)?.let { return it }
        if (STRONG_OTHER.containsMatchIn(t)) return named(Rule.OTHER_STAMP, ItemType.MUSEUM_STAMP, t, known)
        // A roadside station's stamp names it, 道の駅 and all (owner, 2026-12-22: 道の駅まつだいふるさと会館 read as nothing);
        // its 駅 is not a station's
        if ("道の駅" in t) roadside(t, known)?.let { return it }
        // A screenshot is an Ekitag's, never the station's stamp (owner, 2026-12-31: a station with an Ekitag per company,
        // the screenshot naming none, fell through to here and its Ekitag was recorded as the stamp)
        if (!screenshot) station(t, ItemType.EKI_STAMP, Rule.STATION, PhotoKind.STAMP, known, region)?.let { return it }
        if (SHRINE.containsMatchIn(t)) named(Rule.GOSHUIN, ItemType.GOSHUIN, t, known)?.let { return it }
        if (OTHER.containsMatchIn(t)) named(Rule.OTHER_STAMP, ItemType.MUSEUM_STAMP, t, known)?.let { return it }
        return null
    }

    private fun card(text: String, known: List<Known>): Suggestion? {
        val cards = known.filter { it.type == ItemType.MANHOLE_CARD && it.code != null }.associateBy { it.code!! }
        if (cards.isEmpty()) return null
        val codes = CardCode.findAll(text)
        // A code read exactly, else the one card a look-alike letter points to. Not the nearest code by misread digits:
        // with many photos and no one checking each, that gave the wrong card (the owner's photos, 2026-11-28)
        val hit = codes.firstNotNullOfOrNull { cards[it] }
            ?: codes.firstNotNullOfOrNull { c -> CardCode.lookalikes(c, cards.keys).singleOrNull()?.let { cards[it] } }
            // Part of the code with the town printed on the card, when only one card fits (Poco check of 0.8.5)
            ?: (if (codes.isEmpty()) cardsByParts(text, known).singleOrNull() else null)
            ?: return null
        return Suggestion(Rule.CARD, ItemType.MANHOLE_CARD, Target.Existing(hit.id), PhotoBundle.CARD, CoverCoords.parse(text))
    }

    /**
     * The cards on the phone that part of a code read fits ([CardCode.parts]: 298-A001, 39-?98-A001), narrowed by the
     * town printed on the card (高知県 見本市) and its prefecture (Poco check of 0.8.5: a code read as its last two parts
     * found nothing). A card part alone, with no town, prefecture or town's digits read, is too little: none.
     */
    fun cardsByParts(text: String, known: List<Known>): List<Known> {
        val parts = CardCode.parts(text)
        if (parts.isEmpty()) return emptyList()
        var fit = known.filter { k -> k.type == ItemType.MANHOLE_CARD && k.code != null && parts.any { CardCode.fits(k.code, it) } }
        if (fit.isEmpty()) return emptyList()
        val digits = parts.any { p -> listOfNotNull(p.prefecture, p.town).any { d -> d.any { it.isDigit() } } }
        val flat = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[\\s\\u3000]+"), "")
        val prefs = Prefectures.JIS.withIndex().filter { (_, n) -> n in flat }.map { "%02d".format(it.index + 1) }.toSet()
        val town = ReadName.cityOnCover(text, fit)
        if (!digits && town == null && prefs.isEmpty()) return emptyList()
        if (town != null) fit = town.second
        if (prefs.isNotEmpty()) fit.filter { it.code!!.take(2) in prefs }.takeIf { it.isNotEmpty() }?.let { fit = it }
        return fit
    }

    /** Whether a photo shows a manhole card: one was cut from it, or its text is a card's ([CardCode.looksLikeCard]). */
    fun isCard(cut: Boolean, text: String): Boolean = cut || CardCode.looksLikeCard(text)

    /**
     * Whether a photo shows a manhole cover: a round cover found in it, and no card, by its frame or what it prints
     * (Poco check of 0.8.5: red and yellow cards, their round cover picture found first, were filed as covers).
     */
    fun isCover(circle: Boolean, cut: Boolean, text: String): Boolean = circle && !isCard(cut, text)

    private class Cand(val k: Known, val core: String, val note: String?)

    private fun station(t: String, type: ItemType, rule: Rule, kind: String, known: List<Known>, region: Set<String>?): Suggestion? {
        val tokens = StationMatch.tokens(t)
        if (tokens.isEmpty()) return null
        val ja = tokens.filter { tok -> tok.any { it.code >= 0x3000 } }.map { StationMatch.foldJa(it) }
        val cands = known.filter { it.type == type }.map { Cand(it, StationMatch.foldJa(core(it.nameJa)), note(it.nameJa)) }
        fun hit(c: Cand) = Suggestion(rule, type, Target.Existing(c.k.id), kind)

        // 1. The name exactly; between two of that name, the one whose line the text gives
        for (tok in ja) {
            val exact = cands.filter { it.core == tok }
            if (exact.size == 1) return hit(exact[0])
            if (exact.size > 1) {
                val flat = t.replace("\n", "")
                val byLine = exact.filter { c -> c.note != null && lineIn(c.note, flat) }
                return byLine.singleOrNull()?.let(::hit)
            }
        }
        // 2. The notebook's matcher, never a longer name that only starts with a name read in full before 駅
        val byId = cands.associateBy { it.k.id }
        fun cutShort(c: Cand) = ja.any { tok -> c.core.length > tok.length && c.core.startsWith(tok) }
        // Japanese names at the notebook's suggest level; English ones only when close (ASAKUSA read near Katakura, 0.63)
        val forMatch = cands.map { StationMatch.Candidate(it.k.id, it.core, it.k.nameRomaji) }
        val latin = tokens.filter { tok -> tok.none { it.code >= 0x3000 } }
        val matched = StationMatch.match(ja.joinToString("\n") { it + "駅" }, forMatch)
            .firstOrNull { it.score >= StationMatch.SUGGEST && !cutShort(byId.getValue(it.id)) }
            ?: StationMatch.match(latin.joinToString("\n") { "$it Station" }, forMatch).firstOrNull { it.score >= StationMatch.ASSIGN - 0.01f }
        if (matched != null) return hit(byId.getValue(matched.id))
        // 3. A line name misread in front ("信越本柏崎駅", 線 lost): the last two to four letters before 駅, read exactly
        for (tok in ja.filter { it.length > 2 }) for (n in 2..minOf(4, tok.length - 1)) {
            val exact = cands.filter { it.core == tok.takeLast(n) }
            if (exact.size == 1) return hit(exact[0])
        }
        // 4. One letter off (称彦 for 弥彦), only when it is the one station that close in the region
        if (region?.isEmpty() == true) return null
        for (tok in ja.filter { it.length >= 2 }) {
            val near = cands.filter { c ->
                (region == null || c.k.prefecture in region) && c.core.length == tok.length && c.core.indices.count { c.core[it] != tok[it] } == 1
            }
            if (near.size == 1) return hit(near[0])
        }
        return null
    }

    /** Whether the text names the line of a note ("都営浅草線"), or its last part ("浅草線"). */
    private fun lineIn(note: String, flat: String): Boolean {
        val line = note.removePrefix("都営").removePrefix("東京メトロ").removePrefix("JR")
        return note in flat || (line.length >= 2 && line in flat)
    }

    /** The roadside station whose name, with or without 道の駅, the text holds; the longest such name. */
    private fun roadside(t: String, known: List<Known>): Suggestion? {
        val flat = t.replace("\n", "")
        val hit = known.filter { it.type == ItemType.ROADSIDE_STATION }.mapNotNull { k ->
            val n = core(k.nameJa)
            val bare = n.removePrefix("道の駅").trim()
            when {
                n.length >= 2 && n in flat -> k to n.length
                bare.length >= 3 && bare in flat -> k to bare.length
                else -> null
            }
        }.maxByOrNull { it.second }?.first ?: return null
        return Suggestion(Rule.OTHER_STAMP, ItemType.ROADSIDE_STATION, Target.Existing(hit.id), PhotoKind.STAMP)
    }

    private fun named(rule: Rule, type: ItemType, t: String, known: List<Known>): Suggestion? {
        // The longest name of this type on the phone that the text holds (two letters at least, so 寺 alone never matches)
        val flat = t.replace("\n", "")
        val hit = known.filter { it.type == type }.map { it to core(it.nameJa) }.filter { (_, n) -> n.length >= 2 && n in flat }
            .maxByOrNull { it.second.length }?.first ?: return null
        return Suggestion(rule, type, Target.Existing(hit.id), PhotoKind.STAMP)
    }
}
