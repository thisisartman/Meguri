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
     * The names on the phone of [types] printed in full in a stamp photo's [text]: a clear read (owner, 2026-12-23,
     * after rounds 8 to 11 on the phone, where partial and close matches offered unrelated places, Michi-no-Eki
     * Chichibu for a garbled read of Kurosu Ten). Text and names are compared only after evening out full and half
     * width, katakana and hiragana, spaces and line breaks, and 10 read as テン; never a letter more or less, a lost
     * dakuten or a look-alike character. Each name is compared without its note in brackets, 道の駅 or 駅; a station's
     * name needs 駅 after it (round 7: the town name 十日町 round a roadside stamp is not the station), and any other name
     * three characters, or two kanji. A name inside a longer one found too is left out (三条 inside 東三条). Longest first.
     */
    fun clear(text: String, known: List<PhotoSuggest.Known>, types: Set<ItemType>): List<PhotoSuggest.Known> {
        val flat = even(text)
        if (flat.length < 2) return emptyList()
        val hits = known.asSequence().filter { it.type in types && it.nameJa.isNotBlank() }.mapNotNull { k ->
            val key = key(k.nameJa)
            val station = k.type == ItemType.EKI_STAMP || k.type == ItemType.EKITAG
            val long = if (station) key.length >= 2 else key.length >= 3 || (key.length == 2 && key.all(::isKanji))
            val whole = if (station) "${key}駅" else key
            if (long && flat.contains(whole)) k to whole else null
        }.toList()
        return hits.filter { (_, key) -> hits.none { (_, other) -> other.length > key.length && other.contains(key) } }
            .sortedByDescending { it.second.length }.map { it.first }.distinctBy { it.id }
    }

    /** Text as [clear] compares it: NFKC, spaces and line breaks dropped, 10 as テン, katakana as hiragana, ヶ as ケ. */
    private fun even(s: String): String = spell(Normalizer.normalize(s, Normalizer.Form.NFKC).replace(Regex("[\\s\\u3000]+"), ""))
        .replace('ヶ', 'ケ').replace('ヵ', 'ケ')
        .map { c -> if (c in '\u30A1'..'\u30F6') c - 0x60 else c }.joinToString("")

    private val CITY_END = "市町村区"

    /**
     * A manhole cover's city printed on it (Poco check of addphotos3: 十日町 on the C001 cover): the manhole cards on the
     * phone whose city (the name before the code, "十日町市 C001") is in [text] in full, with or without 市, 町, 村 or 区;
     * a city of two characters or more. The city as printed and its cards, in the order given; null when none.
     */
    fun cityOnCover(text: String, known: List<PhotoSuggest.Known>): Pair<String, List<PhotoSuggest.Known>>? {
        val flat = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[\\s\\u3000]+"), "")
        val hits = known.filter { it.type == ItemType.MANHOLE_CARD }.mapNotNull { k ->
            val city = Normalizer.normalize(k.nameJa, Normalizer.Form.NFKC).trim().split(Regex("[\\s\\u3000]+")).firstOrNull().orEmpty()
            if (city.length < 2 || city.last() !in CITY_END) return@mapNotNull null
            val bare = city.dropLast(1)
            when {
                flat.contains(city) -> k to city
                bare.length >= 2 && flat.contains(bare) -> k to bare
                else -> null
            }
        }
        if (hits.isEmpty()) return null
        // The longest city printed wins (東京23区 over 23区)
        val best = hits.maxOf { it.second.length }
        val name = hits.first { it.second.length == best }.second
        return name to hits.filter { it.second == name }.map { it.first }
    }

    /**
     * A number in a name said as it is read (round 9 on the phone: クロス10十日町 is printed クロステン十日町 round its
     * stamp), so both spellings read alike.
     */
    private fun spell(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).replace("10", "テン")

    /** A name as [clear] compares it: without its note, 道の駅 and 駅, evened out as the text is. */
    private fun key(name: String): String = even(core(name).removePrefix(ROADSIDE))

    /**
     * Whether [t] already holds a name to go on, so the reader may stop turning the photo: a station's name with 駅, a
     * roadside station's name (道の駅 or a misread of it, then two characters or more), or a card code. 道の駅 alone is
     * no name (round 9 on the phone: a read of just 道の駅 stopped the reader before the stamp's own name was read, and
     * three stamp photos said No name found).
     */
    fun namesSomething(t: String): Boolean {
        val tokens = StationMatch.tokens(t).filter { !(it.length <= 2 && it.endsWith("の")) }
        if (tokens.isNotEmpty()) return true
        val flat = mendRoadside(Normalizer.normalize(t, Normalizer.Form.NFKC).replace(Regex("[\\s\\u3000]+"), ""))
        return NAMED_ROADSIDE.containsMatchIn(flat) || CardCode.findAll(t).isNotEmpty()
    }

    private val NAMED_ROADSIDE = Regex("道の駅[\\u4E00-\\u9FFF\\u3040-\\u30FFー々ヶ]{2,}")

    private val MISREAD_ROADSIDE = Regex("[\\u4E00-\\u9FFF]の駅")

    /**
     * Whether [text] is off a roadside station's stamp: 道の駅, or one kanji misread before の駅 (round 7 on the phone:
     * Kurosu Ten's 道の駅 read as 適の駅), or a national road's number (国道253号 round the Matsudai stamp).
     */
    fun roadside(text: String): Boolean {
        val t = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[\\s\\u3000]+"), "")
        return ROADSIDE in t || MISREAD_ROADSIDE.containsMatchIn(t) || "国道" in t
    }

    /** [text] with a misread 道の駅 (適の駅) written as 道の駅, so the name after it reads as a roadside station's. */
    fun mendRoadside(text: String): String = MISREAD_ROADSIDE.replace(text) { ROADSIDE }

    /**
     * The part of [name] printed in [text], as printed (NFKC, no spaces), without 駅 or 道の駅: the longest run both have,
     * two characters or more; null when none. What the review shows as read when a name was found inside the text
     * (round 10 on the phone: "No name found" beside "Name matches").
     */
    fun part(text: String, name: String): String? {
        val t = spell(text).replace(Regex("[\\s\\u3000]+"), "")
        val n = spell(core(name)).removePrefix(ROADSIDE)
        return longestRun(t, n).takeIf { it.length >= 2 }
    }

    /**
     * A station's name printed on a station stamp without its 駅 (round 10 on the phone: 十日町 read round Tokamachi
     * Station's stamp, no 駅): station stamps on the phone whose name is two kanji or more and in [text], not followed by
     * 線 or 県 (飯山線 is a line, 新潟県 a prefecture); the longest name only. For a photo with a stamp's shape, offered.
     */
    fun stationOnStamp(text: String, known: List<PhotoSuggest.Known>): List<PhotoSuggest.Known> {
        val t = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[\\s\\u3000]+"), "")
        if (t.length < 2) return emptyList()
        val hits = known.filter { it.type == ItemType.EKI_STAMP }.mapNotNull { k ->
            val n = core(k.nameJa)
            if (n.length < 2 || !n.all(::isKanji)) return@mapNotNull null
            var at = t.indexOf(n)
            while (at >= 0) {
                val next = t.getOrNull(at + n.length)
                if (next != '線' && next != '県') return@mapNotNull k to n.length
                at = t.indexOf(n, at + 1)
            }
            null
        }
        val best = hits.maxOfOrNull { it.second } ?: return emptyList()
        return hits.filter { it.second == best }.map { it.first }
    }

    /** The longest run of characters [a] and [b] both have. */
    internal fun longestRun(a: String, b: String): String {
        if (a.isEmpty() || b.isEmpty()) return ""
        var best = 0; var end = 0
        val dp = IntArray(b.length + 1)
        for (i in 1..a.length) {
            var prev = 0
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) prev + 1 else 0
                if (dp[j] > best) { best = dp[j]; end = j }
                prev = tmp
            }
        }
        return b.substring(end - best, end)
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
