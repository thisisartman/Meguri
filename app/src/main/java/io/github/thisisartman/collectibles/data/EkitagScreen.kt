package io.github.thisisartman.collectibles.data

import java.text.Normalizer
import java.util.Calendar

/**
 * The Ekitag app's "stamp acquired" screen, from the text read off a screenshot of it (owner, 2026-12-31: Higashi-Hanno's
 * and Kawagoe's screens were not recognised). The screen reads, top to bottom: the dimmed app header (エリアで探す), the
 * round stamp with the station's name in it (東飯能駅, Higashi-Hannō Sta., JR東日本 on some), a "10P 獲得！" bubble, then the
 * station's name on a line of its own ("東飯能駅"), "スタンプ獲得！" and the day it was collected ("2026.12.31").
 *
 * The name is the line ending in 駅 just above スタンプ獲得. The reader gives text only, not how large it was printed, so
 * when that line was not read the name is the 駅 name read most often (the stamp and the line under it both print it),
 * else the first. Pure, for tests.
 */
object EkitagScreen {
    private val ACQUIRED = Regex("スタンプを?獲得")
    private val NAME = Regex("([\\u4E00-\\u9FFF\\u3040-\\u30FF\\u3005ヶヵー]{1,12}駅)")
    private val NAME_AT_END = Regex("([\\u4E00-\\u9FFF\\u3040-\\u30FF\\u3005ヶヵー]{1,12}駅)[^\\u4E00-\\u9FFF\\u3040-\\u30FF]*$")
    private val DATE = Regex("(20\\d{2})\\s*[./年-]\\s*(\\d{1,2})\\s*[./月-]\\s*(\\d{1,2})")

    /** The text's lines, NFKC, with every space inside a line dropped ("ス タンプ獲得 ！" as the reader may space it). */
    private fun lines(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lines().map { it.replace(Regex("[\\s\\u3000]+"), "") }.filter { it.isNotEmpty() }

    /**
     * The line the screen hangs on: the first with スタンプ獲得 (or スタンプを獲得); else, as the reader may misread スタンプ
     * (ス夕ンプ, a kanji 夕 for タ), the last line with 獲得 that has a 駅 name up to three lines above it or a day below
     * it (the 10P bubble also says 獲得, but above the name); -1 when none.
     */
    private fun anchor(ls: List<String>): Int {
        ls.indexOfFirst { ACQUIRED.containsMatchIn(it) }.takeIf { it >= 0 }?.let { return it }
        val last = ls.indexOfLast { "獲得" in it }
        if (last < 0) return -1
        val nameAbove = (last - 1 downTo maxOf(0, last - 3)).any { NAME_AT_END.containsMatchIn(bare(ls[it])) }
        val dayBelow = ls.drop(last + 1).any { DATE.containsMatchIn(it) }
        return if (nameAbove || dayBelow) last else -1
    }

    /** Whether [text] is the Ekitag app's "stamp acquired" screen: スタンプ獲得 (or スタンプを獲得) on it ([anchor]). */
    fun isScreen(text: String): Boolean = lines(text).let { ls -> anchor(ls) >= 0 || ACQUIRED.containsMatchIn(ls.joinToString("")) }

    private fun bare(line: String) = line.replace("JR東日本", " ")

    /** The station's name on the screen ("東飯能駅"); null when it is not the screen or no 駅 name was read. */
    fun station(text: String): String? {
        val ls = lines(text)
        val at = anchor(ls)
        if (at < 0 && !isScreen(text)) return null
        if (at >= 0) {
            // The name and スタンプ獲得 read as one line ("東飯能駅スタンプ獲得！")
            ACQUIRED.find(ls[at])?.let { m -> NAME_AT_END.find(ls[at].substring(0, m.range.first))?.let { return it.groupValues[1] } }
            // The line just above, ending in 駅 (the 10P bubble or a button's text may sit between them)
            // JR東日本 printed beside the name in the stamp is not part of it
            for (i in at - 1 downTo maxOf(0, at - 3)) NAME_AT_END.find(bare(ls[i]))?.let { return it.groupValues[1] }
        }
        // Else the name read most often (the stamp and the line under it both print it), the first of those
        val all = ls.map(::bare).flatMap { l -> NAME.findAll(l).map { it.groupValues[1] }.toList() }
        if (all.isEmpty()) return null
        val most = all.groupingBy { it }.eachCount().maxOf { it.value }
        return all.first { n -> all.count { it == n } == most }
    }

    /**
     * The day printed under スタンプ獲得 ("2026.12.31"), at noon that day; else the first such day on the screen; null when
     * none or not a real day.
     */
    fun date(text: String): Long? {
        val ls = lines(text)
        val at = anchor(ls)
        val after =if (at >= 0) ls.drop(at).firstNotNullOfOrNull { DATE.find(it) } else null
        val m = after ?: ls.firstNotNullOfOrNull { DATE.find(it) } ?: return null
        val (y, mo, d) = m.destructured
        val month = mo.toInt(); val day = d.toInt()
        if (month !in 1..12 || day !in 1..31) return null
        return runCatching {
            Calendar.getInstance().apply { clear(); isLenient = false; set(y.toInt(), month - 1, day, 12, 0) }.timeInMillis
        }.getOrNull()
    }

    /** A railway company: how a stamp names it ([words]), and its name in Japanese and English. */
    data class Operator(val code: String, val ja: String, val en: String, val words: List<String>)

    /** The companies with Ekitags, by the code the catalogue keys them by ([StationOperators.operatorOf]). */
    val OPERATORS: List<Operator> = listOf(
        // Not "JR" alone: a JR line's name on the dimmed page behind the card is not the stamp naming its company
        Operator(StationOperators.JR, "JR東日本", "JR East", listOf("JR東日本")),
        Operator("TOBU", "東武", "Tobu", listOf("東武")),
        Operator("SEIBU", "西武", "Seibu", listOf("西武")),
        Operator("CHICHIBU", "秩父鉄道", "Chichibu Railway", listOf("秩父鉄道")),
        Operator("ODAKYU", "小田急", "Odakyu", listOf("小田急")),
        Operator("KEIO", "京王", "Keio", listOf("京王")),
        Operator("TOKYU", "東急", "Tokyu", listOf("東急")),
        Operator("METRO", "東京メトロ", "Tokyo Metro", listOf("東京メトロ")),
        Operator("YURIKAMOME", "ゆりかもめ", "Yurikamome", listOf("ゆりかもめ")),
        Operator("NEW", "ニューシャトル", "New Shuttle", listOf("ニューシャトル", "埼玉新都市交通")),
        Operator("TOKYO", "東京モノレール", "Tokyo Monorail", listOf("東京モノレール")),
        Operator("TAMA", "多摩モノレール", "Tama Monorail", listOf("多摩モノレール")),
        Operator("TWR", "りんかい線", "Rinkai Line", listOf("りんかい線", "東京臨海高速鉄道")),
        Operator("SAITAMA", "埼玉高速鉄道", "Saitama Railway", listOf("埼玉高速鉄道")),
        Operator("HOKUETSU", "北越急行", "Hokuetsu Express", listOf("北越急行", "ほくほく線")),
        Operator("ETR", "えちごトキめき鉄道", "Echigo Tokimeki Railway", listOf("えちごトキめき", "トキめき鉄道")),
    )
    private val byCode = OPERATORS.associateBy { it.code }

    fun operator(code: String?): Operator? = code?.let { byCode[it] }

    /**
     * An item's company: the operator part of its catalogue key (`EKITAG:川越駅:TOBU`), else the company its line is
     * named after (西武池袋線), else JR East for an Ekitag (an Ekitag row without a line is JR East's,
     * [StationOperators]); null when none is known.
     */
    fun operatorOf(type: ItemType, catalogKey: String?, lineName: String?): String? {
        catalogKey?.split(':')?.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { return it }
        val line = lineName?.let { Normalizer.normalize(it, Normalizer.Form.NFKC) }?.takeIf { it.isNotBlank() }
        if (line != null) OPERATORS.firstOrNull { o -> o.words.any { it != "JR" && line.startsWith(it) } || line.startsWith(o.ja) }?.let { return it.code }
        if (line != null && line.startsWith("JR")) return StationOperators.JR
        return if (type == ItemType.EKITAG && line == null) StationOperators.JR else null
    }

    /**
     * The line an Ekitag's [lineName] names: null for none, a blank one, or JR East's name. Region Pack v2.4 gives JR
     * East's line-less Ekitag rows line_name JR東日本 / JR East with an empty line_id (27 stations, second Poco pass
     * 2027-01-02); such a tag is the line-less one, asked "Which line?" once collected. Only JR East has line-less rows:
     * another company's name is a real line's (ゆりかもめ, ニューシャトル).
     */
    fun ownLine(lineName: String?): String? {
        val n = lineName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val flat = Normalizer.normalize(n, Normalizer.Form.NFKC)
        val jr = OPERATORS.first { it.code == StationOperators.JR }
        return n.takeUnless { flat == jr.ja || flat.equals(jr.en, ignoreCase = true) }
    }

    /** Whether the screen's [text] names the company [code] ("JR東日本" in the stamp). */
    fun names(text: String, code: String?): Boolean {
        val o = operator(code) ?: return false
        val flat = lines(text).joinToString("")
        return o.words.any { it in flat }
    }

    /** What an Ekitag screen comes to. */
    sealed interface Answer {
        /** One item of the name, or the one of several whose company the stamp names: taken. */
        data class One(val k: PhotoSuggest.Known) : Answer
        /** Several of the name (one per company) and the stamp names none of them: the person picks. */
        data class Choose(val ks: List<PhotoSuggest.Known>) : Answer
        /** No Ekitag of the name, but the station's stamps: offered, with "No Ekitag in the catalogue yet". */
        data class NoTag(val stations: List<PhotoSuggest.Known>) : Answer
        /** Nothing of the name on the phone: nothing is guessed. */
        data object Missing : Answer
    }

    /**
     * The screen's station [name] matched to [known] by name only, exactly (no close names, no letter-slips, no near
     * station: owner, 2026-12-31, Higashi-Hanno's screen was offered Minami-Senju). Ekitags first, then station stamps.
     */
    fun answer(name: String, text: String, known: List<PhotoSuggest.Known>): Answer {
        val key = StationMatch.foldJa(ReadName.core(name))
        fun same(k: PhotoSuggest.Known) = k.nameJa.isNotBlank() && StationMatch.foldJa(ReadName.core(k.nameJa)) == key
        val tags = known.filter { it.type == ItemType.EKITAG && same(it) }
        if (tags.size == 1) return Answer.One(tags[0])
        if (tags.size > 1) {
            val named = tags.filter { names(text, it.operator) }
            named.singleOrNull()?.let { return Answer.One(it) }
            // JR East's tag at a station of several companies keeps the station's key, and its line may name no company
            // (飯山線 at Tokamachi), so its company is not known: a screen naming JR East is that tag when it is the only
            // one of the name whose company is not known (adding matrix, 2026-12-31: Tokamachi's JR screen was asked about)
            if (named.isEmpty() && names(text, StationOperators.JR)) {
                tags.filter { it.operator == null }.singleOrNull()?.let { return Answer.One(it) }
            }
            return Answer.Choose(tags)
        }
        val stations = known.filter { it.type == ItemType.EKI_STAMP && same(it) }
        return if (stations.isEmpty()) Answer.Missing else Answer.NoTag(stations)
    }
}
