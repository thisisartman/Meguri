package io.github.thisisartman.collectibles.data

import java.text.Normalizer

/**
 * A station name read off an Ekitag screenshot ("十日町駅"), checked against the names on the phone (owner, 2026-12-22).
 * A screenshot is printed text, so a clean read names that station and no other: 十日町 is never 六日町 (Muikamachi),
 * though only one character differs, since that character is a whole different place. Only kana slips are forgiven
 * (a lost dakuten, a small kana, one or two kana misread: まつたい for まつだい), and a name found that way is only offered,
 * never ticked. A weak read (one character, kana of both kinds mixed, letters or digits) is never a new spot on its
 * own. Pure, for tests.
 */
object ReadName {
    /** Exact: the read is this name. Near: a kana slip away from it. */
    data class Result(val exact: List<PhotoSuggest.Known>, val near: List<PhotoSuggest.Known>)

    private val STATION_TYPES = setOf(ItemType.EKITAG, ItemType.EKI_STAMP, ItemType.PLACE)
    private val NOTE = Regex("[(（].*?[)）]")

    /** The name without 駅 and a note in brackets, as written (NFKC, no spaces). */
    fun core(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFKC).replace(NOTE, "")
        .replace(Regex("[\\s\\u3000]+"), "").removeSuffix("駅")

    private fun isHiragana(c: Char) = c in '\u3041'..'\u309F'
    private fun isKatakana(c: Char) = c in '\u30A1'..'\u30FF' && c !in "ヶヵケノー"
    private fun isKana(c: Char) = c in '\u3041'..'\u30FF'
    private fun isKanji(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN || c == '々' || c == 'ヶ' || c == 'ヵ'

    /**
     * Too odd to trust on its own: under two characters before 駅, a short name of hiragana and katakana mixed ("ミい"), or anything
     * that is not kana or kanji. Such a read goes to Check these, unticked.
     */
    fun weak(read: String): Boolean {
        val c = core(read)
        if (c.length < 2) return true
        if (c.any { !isKana(it) && !isKanji(it) }) return true
        // A short name in both kinds of kana is a misread; a long one can be real (京王よみうりランド)
        return c.length <= 3 && c.any(::isHiragana) && c.any(::isKatakana)
    }

    /** For comparing kana: katakana as hiragana, small kana as large, dakuten and handakuten dropped, look-alikes folded. */
    internal fun fold(s: String): String {
        val base = Normalizer.normalize(core(s), Normalizer.Form.NFD).filter { it != '\u3099' && it != '\u309A' }
        return base.map { c ->
            val h = if (c in '\u30A1'..'\u30F6') (c - 0x60) else c
            SMALL[h] ?: h
        }.joinToString("").let { StationMatch.foldJa(it) }
    }

    private val SMALL = mapOf('ぁ' to 'あ', 'ぃ' to 'い', 'ぅ' to 'う', 'ぇ' to 'え', 'ぉ' to 'お', 'っ' to 'つ', 'ゃ' to 'や', 'ゅ' to 'ゆ', 'ょ' to 'よ', 'ゎ' to 'わ')

    /**
     * Edits between [a] and [b] where only kana may be changed, added or dropped; a kanji that differs makes it
     * another place ([Int.MAX_VALUE]).
     */
    internal fun kanaDistance(a: String, b: String): Int {
        val inf = Int.MAX_VALUE / 4
        val d = Array(a.length + 1) { IntArray(b.length + 1) { inf } }
        d[0][0] = 0
        for (i in 0..a.length) for (j in 0..b.length) {
            if (i == 0 && j == 0) continue
            var best = inf
            if (i > 0 && j > 0) {
                val x = a[i - 1]; val y = b[j - 1]
                val cost = when {
                    x == y -> 0
                    isKana(x) && isKana(y) -> 1
                    else -> inf
                }
                best = minOf(best, d[i - 1][j - 1] + cost)
            }
            if (i > 0 && isKana(a[i - 1])) best = minOf(best, d[i - 1][j] + 1)
            if (j > 0 && isKana(b[j - 1])) best = minOf(best, d[i][j - 1] + 1)
            d[i][j] = best
        }
        return if (d[a.length][b.length] >= inf) Int.MAX_VALUE else d[a.length][b.length]
    }

    /** Kana slips allowed: one for a short name, two from five characters. */
    private fun allowed(len: Int) = if (len >= 5) 2 else 1

    /** A roadside station's names start so; what tells them apart is what follows. */
    private const val ROADSIDE = "道の駅"

    /**
     * The names on the phone of [types] found inside [text] (round 6 on the phone: a stamp's name read in pieces round
     * its edge, among other words, matched nothing as a whole): each name without 駅, 道の駅 and notes, three characters
     * or more, folded as [fold] does, inside the text folded the same way with its spaces and line breaks dropped.
     * Longest names first.
     */
    fun within(text: String, known: List<PhotoSuggest.Known>, types: Set<ItemType>): List<PhotoSuggest.Known> {
        val flat = fold(text.replace(Regex("[\\s\\u3000]+"), ""))
        if (flat.length < 3) return emptyList()
        return known.asSequence().filter { it.type in types && it.nameJa.isNotBlank() }.mapNotNull { k ->
            val key = fold(core(k.nameJa).removePrefix(ROADSIDE))
            if (key.length >= 3 && flat.contains(key)) k to key.length else null
        }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.id }.toList()
    }

    /** The station names on the phone that [read] is, exactly or a kana slip away. */
    fun match(read: String, known: List<PhotoSuggest.Known>, types: Set<ItemType> = STATION_TYPES): Result {
        val raw = core(read)
        if (raw.isEmpty()) return Result(emptyList(), emptyList())
        val folded = fold(read)
        val stations = known.filter { it.type in types && it.nameJa.isNotBlank() }
        val exact = stations.filter { StationMatch.foldJa(core(it.nameJa)) == StationMatch.foldJa(raw) }
        if (exact.isNotEmpty()) return Result(exact, emptyList())
        val near = stations.mapNotNull { k ->
            val f = fold(k.nameJa)
            if (f == folded) return@mapNotNull k to 0
            val n = kanaDistance(folded, f)
            if (n <= allowed(maxOf(folded.length, f.length))) k to n else null
        }.sortedBy { it.second }.map { it.first }
        return Result(emptyList(), near)
    }
}
