package io.github.thisisartman.collectibles.ui

import java.text.Normalizer

/**
 * Fuzzy search (owner, 2026-11-07). Names are compared after folding case, accents and long-vowel marks
 * (Ōkōchi = okochi), and dropping spaces, hyphens and "station"/駅, so "minamiyoshida", "Minami Yoshida" and
 * "南吉田" all find 南吉田駅. A score above 0 is a match; higher is better:
 * 100 starts with the query, 80 contains it, 50 has its letters in order, 30 is within one or two typos.
 */
fun fuzzyScore(query: String, candidates: List<String?>): Int {
    val q = fold(query)
    return candidates.filterNotNull().maxOfOrNull { scoreOne(q, fold(it)) } ?: 0
}

/** [fuzzyScore] for a query and names already folded ([fold]), for lists searched on every key (Nearby's place rows). */
internal fun foldedScore(foldedQuery: String, folded: List<String>): Int = folded.maxOfOrNull { scoreOne(foldedQuery, it) } ?: 0

/**
 * One search for every search box (owner, 2026-11-09: "fuzzy search in all aspects of the application"): names in
 * either script, any part of a card code ("A001", "202-a"), the town and the place you get it.
 */
fun io.github.thisisartman.collectibles.data.Item.searchScore(query: String): Int =
    fuzzyScore(query, listOf(nameJa, nameRomaji, code, municipality, placeName))

/** Search results: best match first, then nearest. [distance] is null when unknown. */
fun <T> rankSearch(items: List<T>, query: String, score: (T) -> Int, distance: (T) -> Double?): List<T> =
    items.mapNotNull { t -> score(t).takeIf { it > 0 }?.let { Triple(t, it, distance(t) ?: Double.MAX_VALUE) } }
        .sortedWith(compareByDescending<Triple<T, Int, Double>> { it.second }.thenBy { it.third })
        .map { it.first }

/**
 * Nearby's search list: every match of [kind] (null for all), best first, then nearest. No cap (owner, 2026-12-20): the
 * 8 nearest of 29 equal "Tokyo 23" matches hid Tokyo 23-ku A001 from a phone in Niigata; the list scrolls.
 */
fun searchList(
    rows: List<io.github.thisisartman.collectibles.data.ItemRow>,
    query: String,
    kind: io.github.thisisartman.collectibles.data.ItemType?,
    distance: (io.github.thisisartman.collectibles.data.ItemRow) -> Double?,
): List<io.github.thisisartman.collectibles.data.ItemRow> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    return rankSearch(rows.filter { kind == null || it.item.type == kind }, q, { it.item.searchScore(q) }, distance)
}

/** The name with the typed text in bold where it appears as written (ignoring case); otherwise plain. */
fun boldMatch(name: String, query: String): androidx.compose.ui.text.AnnotatedString {
    val q = query.trim()
    val at = if (q.isEmpty()) -1 else name.indexOf(q, ignoreCase = true)
    return androidx.compose.ui.text.buildAnnotatedString {
        append(name)
        if (at >= 0) addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), at, at + q.length)
    }
}

/** A name ready for a narrow tile: a break chance after each hyphen, and " · " kept with the word before it. */
fun tileName(name: String): String = name.replace("-", "-​").replace(" · ", " · ")

/**
 * Nearby's search, made for typing (round 7 on the phone: frames of 2.4 s and a letter lost while typing): every
 * row's names are folded once ([of], in the background whenever the rows change), so each search folds only the query.
 * [find] gives what [searchList] gives, in the same order, and the kinds found among all matches. Pure, for tests.
 */
class SearchIndex private constructor(private val entries: List<Pair<io.github.thisisartman.collectibles.data.ItemRow, List<String>>>) {
    data class Found(val rows: List<io.github.thisisartman.collectibles.data.ItemRow>, val kinds: List<io.github.thisisartman.collectibles.data.ItemType>)

    fun find(
        query: String, kind: io.github.thisisartman.collectibles.data.ItemType?,
        distance: (io.github.thisisartman.collectibles.data.ItemRow) -> Double?,
    ): Found {
        val q = fold(query.trim())
        if (q.isEmpty()) return Found(emptyList(), emptyList())
        val hits = entries.mapNotNull { (r, names) -> foldedScore(q, names).takeIf { it > 0 }?.let { r to it } }
        val kinds = hits.map { it.first.item.type }.distinct().sortedBy { it.ordinal }
        val rows = hits.filter { kind == null || it.first.item.type == kind }
            .map { Triple(it.first, it.second, distance(it.first) ?: Double.MAX_VALUE) }
            .sortedWith(compareByDescending<Triple<io.github.thisisartman.collectibles.data.ItemRow, Int, Double>> { it.second }.thenBy { it.third })
            .map { it.first }
        return Found(rows, kinds)
    }

    companion object {
        fun of(rows: List<io.github.thisisartman.collectibles.data.ItemRow>): SearchIndex = SearchIndex(
            rows.map { r -> r to listOfNotNull(r.item.nameJa, r.item.nameRomaji, r.item.code, r.item.municipality, r.item.placeName).map(::fold) },
        )
    }
}

private val MARKS = Regex("\\p{Mn}+")
private val STATION_WORD = Regex("\\bstation\\b")

internal fun fold(s: String): String {
    // NFKC first: a Japanese keyboard's full-width "Ａ００１" becomes "a001"; then accents and long-vowel marks go
    val wide = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
    val noMarks = Normalizer.normalize(wide, Normalizer.Form.NFD).replace(MARKS, "")
    // Katakana as hiragana, so ウラサ finds うらさ and the other way round
    val kana = noMarks.map { if (it in 'ァ'..'ヶ') it - 0x60 else it }.joinToString("")
    return kana
        .replace(STATION_WORD, "").replace("駅", "").replace("ou", "o").replace("uu", "u")
        .filter { it.isLetterOrDigit() }
}

/** Typing in kanji or kana: one wrong character in a short name is another place, so no typo allowance. */
private fun isLatin(s: String) = s.all { it.code < 0x3000 }

private fun scoreOne(q: String, c: String): Int {
    if (q.isEmpty() || c.isEmpty()) return 0
    if (c.startsWith(q)) return 100
    if (c.contains(q)) return 80
    // Letters in order, as an abbreviation of the name: from its first letter, within twice the typed length
    // ("urasa" matched "yukinofurusatoyasuzuka" across the whole name; review 2026-11-09)
    if (q.length >= 3 && isLatin(q) && q[0] == c[0] && isSubsequence(q, c.take(q.length * 2))) return 50
    // Typos: compare with the start of the name of the same length, and allow 1 (short) or 2 (long) edits
    if (q.length >= 4 && isLatin(q)) {
        val allowed = if (q.length >= 7) 2 else 1
        val head = c.take(q.length)
        if (editDistance(q, head) <= allowed) return 30
    }
    return 0
}

private fun isSubsequence(q: String, c: String): Boolean {
    var i = 0
    for (ch in c) if (i < q.length && q[i] == ch) i++
    return i == q.length
}

internal fun editDistance(a: String, b: String): Int {
    val d = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = d[0]
        d[0] = i
        for (j in 1..b.length) {
            val tmp = d[j]
            d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = tmp
        }
    }
    return d[b.length]
}
