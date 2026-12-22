package io.github.thisisartman.collectibles.data

import java.util.Calendar

/**
 * Add photos (owner, 2026-12-06, from the add-photos mockup): many gallery photos at once, each read on the phone
 * ([PhotoSuggest]), then a review in sections before anything is added. Pure, for tests.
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
    /** NAME: the item's name is in the photo's text. CLOSE: the suggester matched it loosely (a few letters off). */
    enum class Why { NAME, CLOSE, ALSO_HAS, READ, PICKED, CUSTOM }

    /** One answer to "What is it?": an item on the phone ([itemId]), or a custom spot to make (itemId null). */
    data class Cand(val itemId: String?, val nameJa: String, val nameRomaji: String?, val why: Why, val part: String? = null) {
        val inList: Boolean get() = itemId != null
    }

    enum class Problem { NOT_EKITAG, NO_MATCH, NO_TEXT, UNSURE }

    enum class Section { CHECK, READY, OWN, SKIPPED }

    /** One photo with what Meguri read and what the person chose. [date] is the day it counts as collected. */
    data class P(
        val uri: String, val photo: SharedPhoto, val screenshot: Boolean, val read: String?, val tagDate: Long?,
        val cands: List<Cand>, val pick: Int?, val kind: String, val date: Long?, val problem: Problem?,
        val skipped: Boolean = false, val placeKind: String? = null,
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

    /** One photo as first shown, from its text and the suggestion ([PhotoSuggest.suggestAll]) for it. */
    fun build(photo: SharedPhoto, text: String, screenshot: Boolean, suggestion: PhotoSuggest.Suggestion?, known: List<PhotoSuggest.Known>): P {
        val existing = (suggestion?.target as? PhotoSuggest.Target.Existing)?.id
        val match = known.firstOrNull { it.id == existing }
        // The matched item's name printed on the photo: an exact match, and the name to show as read. Otherwise the
        // first 駅 name read, which can be a sign in the picture (trial 0.8.2: みどりの窓口前駅 on an Omiya tag)
        val folded = PhotoSuggest.fold(text).replace(Regex("[ \\t\\u3000]+"), "")
        val exact = match != null && match.nameJa.isNotBlank() && folded.contains(PhotoSuggest.fold(match.nameJa))
        val read = if (exact && screenshot && match!!.nameJa.endsWith("駅")) match.nameJa else readName(text, screenshot)
        val core = read?.removeSuffix("駅")
        val cands = mutableListOf<Cand>()
        match?.let { cands += Cand(it.id, it.nameJa, it.nameRomaji, if (exact) Why.NAME else Why.CLOSE) }
        val also = if (core == null || core.length < 2) emptyList()
        // Not the matched item again under another type (trial 0.8.2: Yahiko's Ekitag and station stamp both listed as
        // "Yahiko Station"); the Type chips decide which square the photo fills
        else known.filter { it.id != existing && it.type in STATION_TYPES && PhotoSuggest.fold(it.nameJa).contains(core) &&
            (match == null || PhotoSuggest.fold(it.nameJa) != PhotoSuggest.fold(match.nameJa)) }
            .distinctBy { it.nameJa }.take(3)
        also.forEach { cands += Cand(it.id, it.nameJa, it.nameRomaji, Why.ALSO_HAS, core) }
        // A read name nothing on the phone has: a custom spot, picked only when nothing in the list is close
        if (read != null && existing == null && also.none { PhotoSuggest.fold(it.nameJa) == read }) cands += Cand(null, read, null, Why.READ)
        val pick = when {
            existing != null -> 0
            // A one-letter name ("宮駅", 大宮駅 misread) is too likely a misread to tick as a new spot (trial 0.8.2)
            read != null && also.isEmpty() && (core?.length ?: 0) >= 2 -> cands.indexOfFirst { it.itemId == null }.takeIf { it >= 0 }
            else -> null
        }
        val problem = when {
            pick != null -> null
            also.isNotEmpty() -> Problem.UNSURE
            !screenshot -> Problem.NOT_EKITAG
            text.isBlank() -> Problem.NO_TEXT
            else -> Problem.NO_MATCH
        }
        val tag = if (screenshot) tagDate(text) else null
        // A screenshot is an Ekitag even when the suggester fell back to its station-stamp rule (trial 0.8.2)
        val kind = if (screenshot) PhotoKind.EKITAG else suggestion?.kind ?: PhotoKind.OTHER
        return P(photo.uri, photo, screenshot, read, tag, cands, pick, kind, tag ?: photo.takenAt, problem,
            placeKind = if (read != null) "STATION" else null)
    }

    /** Whether a photo's date is the time it was taken (not a tag's printed day or a day picked by hand): a timed find. */
    fun timed(p: P): Boolean = p.tagDate == null && p.date != null && p.date == p.photo.takenAt

    /** The photos not skipped, in cards: one per item or custom spot, one per photo still to check; order as picked. */
    fun groups(ps: List<P>): List<Group> =
        ps.filter { !it.skipped }.groupBy { it.section to it.key }.map { (k, v) -> Group(k.second, k.first, v) }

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
