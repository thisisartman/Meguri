package io.github.thisisartman.collectibles.data

import java.text.Normalizer

/**
 * Finds a manhole card's code (`15-202-A001`: prefecture, municipality, card letter and number) in text read from a
 * photo of the card (M8). OCR mixes full-width and half-width characters, several kinds of dash, spaces around the
 * dashes, and the letters O and I with the digits 0 and 1; the code's shape says which belongs where.
 */
object CardCode {
    /**
     * Degrees to turn a [w] by [h] picture clockwise so the point ([x], [y]) (where the code was read) ends up in the
     * top right quarter, where every manhole card prints its code. 0, 90, 180 or 270.
     */
    fun turnToTopRight(x: Float, y: Float, w: Float, h: Float): Int {
        for (t in listOf(0, 90, 180, 270)) {
            // Where the point lands after turning the picture t degrees clockwise, and that picture's size
            val (nx, ny, nw, nh) = when (t) {
                90 -> listOf(h - y, x, h, w)
                180 -> listOf(w - x, h - y, w, h)
                270 -> listOf(y, w - x, h, w)
                else -> listOf(x, y, w, h)
            }
            if (nx > nw / 2 && ny < nh / 2) return t
        }
        return 0
    }

    private val DASHES = Regex("[\\u2010-\\u2015\\u2212\\u30FC\\uFF0D\\u2500\\u02D7-]")
    private val SHAPE = Regex("(?<![0-9A-Z])([0-9OIlo]{2})\\s*-\\s*([0-9OIlo]{3})\\s*-\\s*([A-Z0-9])\\s*([0-9OIlo]{3})(?![0-9])")

    private fun digits(s: String) = s.map { when (it) { 'O', 'o' -> '0'; 'I', 'l' -> '1'; else -> it } }.joinToString("")
    private fun letter(c: Char) = when (c) { '0' -> 'O'; '1' -> 'I'; '8' -> 'B'; '5' -> 'S'; else -> c }

    /** Every card code in [text], in reading order, normalised to `NN-NNN-ANNN`. */
    fun findAll(text: String): List<String> {
        val t = DASHES.replace(Normalizer.normalize(text, Normalizer.Form.NFKC), "-").uppercase()
        return SHAPE.findAll(t).map { m ->
            "${digits(m.groupValues[1])}-${digits(m.groupValues[2])}-${letter(m.groupValues[3][0])}${digits(m.groupValues[4])}"
        }.distinct().toList()
    }

    /** Card letters the reader mixes up: L read as I (13-100-L101 came back as I101, owner's batch 2026-11-09), O, Q and D. */
    private val LOOKALIKE = listOf(setOf('I', 'L'), setOf('O', 'Q', 'D'))

    /** Other known codes that differ from [code] only by a look-alike card letter, to offer as "Or is it...?". */
    fun lookalikes(code: String, known: Set<String>): List<String> {
        if (code.length < 8) return emptyList()
        val i = code.length - 4
        val group = LOOKALIKE.firstOrNull { code[i] in it } ?: return emptyList()
        return group.filter { it != code[i] }.map { code.substring(0, i) + it + code.substring(i + 1) }.filter { it in known }
    }

    /**
     * Known codes close to a [code] that is not in the catalogue, for "Did you mean ...?": at most three, closest first.
     * The reader misreads a digit now and then (S23 run, 2026-11-10: 15-202-C001 came back as 15-207-C001). Each
     * differing character costs 1 (the card letter 2, it is printed large and rarely misread), up to 2 in all; ties
     * keep the same prefecture, then the same town.
     */
    fun nearest(code: String, known: Set<String>, max: Int = 3): List<String> {
        if (code.length != 11) return emptyList()
        fun cost(k: String): Int = if (k.length != code.length) 99 else
            k.indices.sumOf { i -> if (k[i] == code[i]) 0 else if (i == 7) 2 else 1 }
        return known.asSequence().filter { it != code }.map { it to cost(it) }.filter { it.second <= 2 }
            .sortedWith(compareBy<Pair<String, Int>> { it.second }.thenBy { if (it.first.take(2) == code.take(2)) 0 else 1 }
                .thenBy { if (it.first.take(6) == code.take(6)) 0 else 1 }.thenBy { it.first })
            .map { it.first }.take(max).toList()
    }

    /**
     * A code typed by hand, however it was typed ("15-202-a001", "15202A001", "15 202 A001"), as `NN-NNN-ANNN`;
     * null if it can't be one.
     */
    fun fromTyped(input: String): String? {
        val t = Normalizer.normalize(input, Normalizer.Form.NFKC).uppercase().filter { it.isLetterOrDigit() }
        val m = Regex("^([0-9]{2})([0-9]{3})([A-Z0-9])([0-9]{3})$").find(t) ?: return null
        return "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}${m.groupValues[4]}"
    }

    /**
     * The prefecture a code belongs to, by its first two digits (JIS X 0401: 01 Hokkaido to 47 Okinawa), as its Japanese
     * name ("青森県" for 02-398-B002); null for 00 (a card of no one prefecture) or a number past 47.
     */
    fun prefectureOf(code: String): String? = code.take(2).toIntOrNull()?.let { Prefectures.JIS.getOrNull(it - 1) }

    // The cover's position as every card prints it, 40°12'34.5"N or 140°23'45.6"E (minutes and seconds marks of any kind)
    // A blurred card's marks come back as other signs (Poco retest of 0.8.5: a blurry card with its position printed was
    // filed as a cover): a ring or small circle for the degree, any tick or quote for the minutes and seconds, O for 0
    private val POSITION = Regex("(?<![0-9])[0-9]{2,3}\\s*[°O]\\s*[0-9O]{1,2}\\s*'\\s*[0-9O]{1,2}(?:[.,][0-9O])?\\s*(?:\"|'')?\\s*[NE]")
    private val DEGREE_MARKS = Regex("[\\u00B0\\u00BA\\u02DA\\u309C\\uFF9F]")
    private val MINUTE_MARKS = Regex("[\\u0060\\u00B4\\u02BB\\u02BC\\u2018\\u2019\\u201B\\u2032]")
    private val SECOND_MARKS = Regex("[\\u201C\\u201D\\u201F\\u2033\\u3003]")

    /** [text] with its degree, minute and second marks of any kind written °, ' and ", before NFKC splits some apart. */
    private fun evenMarks(text: String): String =
        SECOND_MARKS.replace(MINUTE_MARKS.replace(DEGREE_MARKS.replace(text, "\u00B0"), "'"), "\"")
    // A blurred card's position with its minutes mark lost as well, or every mark (Poco recheck of 0.8.5: a blurry card
    // read as 135°1234.5"E was still filed as a cover): degrees in Japan (longitude 122 to 154, latitude 20 to 46), any
    // mark or none for the degree, then minutes and seconds up to 59, a tenth, and the seconds mark if read
    private const val MARK = "(?:[°'\"*^~.,:;O·•]\\s*)?"
    private const val MIN_SEC = "[0-5][0-9]\\s*'?\\s*[0-5][0-9](?:[.,]?[0-9])?"
    private const val LON = "(?<![0-9°.,-])(?:12[2-9]|1[34][0-9]|15[0-4])\\s*$MARK$MIN_SEC"
    private const val LAT = "(?<![0-9°.,-])(?:2[0-9]|3[0-9]|4[0-6])\\s*$MARK$MIN_SEC"
    // With its E or N after it, one half is enough: a cover's numbers never end so
    private val LON_E = Regex("$LON\\s*(?:\"|'')?\\s*E(?![A-Z])")
    private val LAT_N = Regex("$LAT\\s*(?:\"|'')?\\s*N(?![A-Z])")
    // With neither read, both halves in the one photo
    private val LON_BARE = Regex("$LON(?![0-9])")
    private val LAT_BARE = Regex("$LAT(?![0-9])")

    /** Whether [marks] holds a card's position read without some or all of its marks: a half with its E or N, or both. */
    private fun positionWithoutMarks(marks: String): Boolean {
        if (LON_E.containsMatchIn(marks) || LAT_N.containsMatchIn(marks)) return true
        val lon = LON_BARE.findAll(marks).map { it.range }.toList()
        return lon.isNotEmpty() && LAT_BARE.findAll(marks).any { lat -> lon.none { it.first <= lat.range.last && lat.range.first <= it.last } }
    }
    // The town and card part of a code, 298-A001, when the prefecture's digits were not read
    private val PART = Regex("(?<![0-9])[0-9]{3}\\s*-\\s*[A-Z][0-9]{3}(?![0-9])")

    /**
     * Whether [text] read off a photo is a manhole card's, whatever its frame colour (Poco check of 0.8.5: red and
     * yellow framed cards were taken for covers): a code, or its town and card part, the cover's position printed as
     * degrees, minutes and seconds, or マンホールカード. A cover prints its town and words, never these.
     */
    fun looksLikeCard(text: String): Boolean {
        if (text.isBlank()) return false
        val n = Normalizer.normalize(text, Normalizer.Form.NFKC)
        // ー in マンホールカード is one of the dashes a code is read with: looked for before the dashes are evened out
        if ("マンホールカード" in n.replace(Regex("[\\s\\u3000]+"), "")) return true
        val t = DASHES.replace(n, "-").uppercase()
        val marks = Normalizer.normalize(evenMarks(text), Normalizer.Form.NFKC).uppercase()
        return findAll(text).isNotEmpty() || POSITION.containsMatchIn(marks) || positionWithoutMarks(marks) || PART.containsMatchIn(t)
    }

    // A town as a card prints it under its prefecture: 見本市, 架空区, 仮町
    private val TOWN = Regex("[\\p{IsHan}\\p{IsKatakana}\\p{IsHiragana}ヶヵケ]{1,6}?[市町村区]")

    /**
     * The place printed at the top of a card, its prefecture (the first of the 47 named in [text]) and the town after it
     * when read ("青森県" and "試験市"); null when no prefecture is named.
     */
    fun placeOnCard(text: String): Pair<String, String?>? {
        val flat = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[ \\t\\u3000]+"), "")
        val (at, pref) = Prefectures.JIS.mapNotNull { p -> flat.indexOf(p).takeIf { it >= 0 }?.let { it to p } }.minByOrNull { it.first } ?: return null
        val town = flat.substring(at + pref.length).lineSequence().map { it.trim() }.firstNotNullOfOrNull { line ->
            TOWN.matchEntire(line)?.value ?: TOWN.find(line)?.value?.takeIf { line.startsWith(it) }
        } ?: flat.substring(0, at).lines().lastOrNull { TOWN.matchEntire(it.trim()) != null }?.trim()
        return pref to town
    }

    /** A town printed on a card on a line of its own ("試作村"), when its prefecture was not read; null when none. */
    fun townOnCard(text: String): String? = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[ \\t\\u3000]+"), "")
        .lines().firstOrNull { it.length >= 2 && TOWN.matchEntire(it) != null }

    /**
     * Part of a code (Poco check of 0.8.5: a whole code came back as its last two parts): the card part and, when read, the town's
     * and prefecture's digits, a digit not read as '?'. Each is matched by [fits].
     */
    data class Part(val prefecture: String?, val town: String?, val card: String)

    private val PARTS = Regex("(?:(?:([0-9?]{2})\\s*-\\s*)?([0-9?]{3})\\s*)?-\\s*([A-Z0-9])\\s*([0-9OIl]{3})(?![0-9])")

    /** Every part of a code in [text] ([Part]), whole codes included. */
    fun parts(text: String): List<Part> {
        val t = DASHES.replace(Normalizer.normalize(text, Normalizer.Form.NFKC), "-").uppercase().replace('？', '?')
        return PARTS.findAll(t).map { m ->
            Part(m.groupValues[1].ifEmpty { null }, m.groupValues[2].ifEmpty { null }, "${letter(m.groupValues[3][0])}${digits(m.groupValues[4])}")
        }.distinct().toList()
    }

    /**
     * What was read of a card's code and town, as the review shows it (Poco retest of 0.8.5: a card picked by part of
     * its code said No name found): a whole code alone; else the town printed and the most of a code read ("見本市
     * 298-A001", "39-?98-B001"); null when neither was read.
     */
    fun readOnCard(text: String): String? {
        findAll(text).firstOrNull()?.let { return it }
        val part = parts(text).maxByOrNull { listOfNotNull(it.prefecture, it.town).size }
            ?.let { listOfNotNull(it.prefecture, it.town, it.card).joinToString("-") }
        val town = placeOnCard(text)?.second ?: townOnCard(text)
        return listOfNotNull(town, part).joinToString(" ").ifEmpty { null }
    }

    /** Whether a whole [code] fits [part]:the same card part, and the same town and prefecture digits where read. */
    fun fits(code: String, part: Part): Boolean {
        if (code.length != 11 || code.substring(7) != part.card) return false
        fun same(read: String?, at: String) = read == null || (read.length == at.length && read.indices.all { read[it] == '?' || read[it] == at[it] })
        return same(part.prefecture, code.substring(0, 2)) && same(part.town, code.substring(3, 6))
    }

    /** The first code in [text] that is in [known] (catalogue codes), or else the first code found at all. */
    fun best(text: String, known: Set<String>): String? {
        val all = findAll(text)
        return all.firstOrNull { it in known } ?: all.firstOrNull()
    }
}
