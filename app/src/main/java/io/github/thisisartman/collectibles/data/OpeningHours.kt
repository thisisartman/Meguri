package io.github.thisisartman.collectibles.data

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * Reads the catalogue's free hours text ("9:00～16:30（月曜（祝日なら翌日）、年末年始を除く）") into rules, so an item can
 * say "Open now, until 16:30" or "Closed today" and Trip can warn (0.5, owner: the Monday-holiday rule).
 *
 * Careful by design: [parse] returns null unless every part of the text was understood. A text with words it does
 * not know (Golden Week, "by appointment", several counters with their own hours) shows as written, with no status,
 * because a wrong "open" sends someone to a closed door.
 */
object OpeningHours {
    enum class DayClass { WEEKDAY, SAT, SUN, HOLIDAY }

    data class Span(val open: LocalTime, val close: LocalTime)

    /** Opening times for some kinds of day; all four kinds when the text gives no day words. */
    data class Times(val days: Set<DayClass>, val spans: List<Span>)

    /** A month-day range that may run over the new year (12/29 to 1/3). */
    data class Period(val fromMonth: Int, val fromDay: Int, val toMonth: Int, val toDay: Int) {
        fun contains(date: LocalDate): Boolean {
            val v = date.monthValue * 100 + date.dayOfMonth
            val a = fromMonth * 100 + fromDay
            val b = toMonth * 100 + toDay
            return if (a <= b) v in a..b else v >= a || v <= b
        }
    }

    sealed interface Closure {
        fun closes(date: LocalDate): Boolean

        data class Weekly(val day: DayOfWeek) : Closure {
            override fun closes(date: LocalDate) = date.dayOfWeek == day
        }

        /** "月曜（祝日なら翌日）": closed that weekday, but when it is a holiday, closed the day after instead. */
        data class WeeklyHolidayNext(val day: DayOfWeek) : Closure {
            override fun closes(date: LocalDate) =
                (date.dayOfWeek == day && !JapanHolidays.isHoliday(date)) ||
                    (date.minusDays(1).dayOfWeek == day && JapanHolidays.isHoliday(date.minusDays(1)) && !JapanHolidays.isHoliday(date))
        }

        /** "月曜（祝日は開館）": closed that weekday unless it is a holiday. */
        data class WeeklyUnlessHoliday(val day: DayOfWeek) : Closure {
            override fun closes(date: LocalDate) = date.dayOfWeek == day && !JapanHolidays.isHoliday(date)
        }

        /** "毎月最終水曜": the last such weekday of the month. */
        data class LastWeekday(val day: DayOfWeek) : Closure {
            override fun closes(date: LocalDate) = date.dayOfWeek == day && date.plusDays(7).month != date.month
        }

        object Holidays : Closure {
            override fun closes(date: LocalDate) = JapanHolidays.isHoliday(date)
        }

        data class Dates(val period: Period) : Closure {
            override fun closes(date: LocalDate) = period.contains(date)
        }

        /**
         * "第2・第4月曜日", optionally "unless that day is a holiday", and "第2・第4月曜(祝日なら翌日)": then closed the day
         * after instead, as [WeeklyHolidayNext].
         */
        data class NthWeekday(val weeks: Set<Int>, val day: DayOfWeek, val unlessHoliday: Boolean, val holidayNext: Boolean = false) : Closure {
            private fun nth(date: LocalDate) = date.dayOfWeek == day && (date.dayOfMonth - 1) / 7 + 1 in weeks
            override fun closes(date: LocalDate) =
                (nth(date) && !((unlessHoliday || holidayNext) && JapanHolidays.isHoliday(date))) ||
                    (holidayNext && nth(date.minusDays(1)) && JapanHolidays.isHoliday(date.minusDays(1)) && !JapanHolidays.isHoliday(date))
        }

        /** "月末": the last day of the month, optionally not when it falls on a weekend or holiday. */
        data class MonthEnd(val unlessDayOff: Boolean) : Closure {
            override fun closes(date: LocalDate) =
                date == date.with(TemporalAdjusters.lastDayOfMonth()) &&
                    !(unlessDayOff && (date.dayOfWeek.value >= 6 || JapanHolidays.isHoliday(date)))
        }

        /** "祝日の翌日": the day after a holiday, optionally not when that day is a weekend ("土日は開館") or a holiday too. */
        data class DayAfterHoliday(val openOnWeekend: Boolean, val openOnHoliday: Boolean) : Closure {
            override fun closes(date: LocalDate) =
                JapanHolidays.isHoliday(date.minusDays(1)) &&
                    !(openOnWeekend && date.dayOfWeek.value >= 6) && !(openOnHoliday && JapanHolidays.isHoliday(date))
        }
    }

    data class Schedule(
        val times: List<Times>,
        val seasons: List<Pair<Period, List<Span>>>,
        val closures: List<Closure>,
        /** Part of the text is a rough period ("例年11月下旬～6月上旬") or says the days can change. */
        val approximate: Boolean,
    )

    sealed interface Status {
        data class OpenUntil(val close: LocalTime) : Status
        data class OpensAt(val open: LocalTime) : Status
        /** Open on this day, but past the last closing time. */
        data class ClosedForToday(val opened: Span) : Status
        object ClosedToday : Status
        /** Not a closed day, and the text gives no times. */
        object OpenToday : Status
    }

    fun classOf(date: LocalDate): DayClass = when {
        JapanHolidays.isHoliday(date) -> DayClass.HOLIDAY
        date.dayOfWeek == DayOfWeek.SATURDAY -> DayClass.SAT
        date.dayOfWeek == DayOfWeek.SUNDAY -> DayClass.SUN
        else -> DayClass.WEEKDAY
    }

    fun status(schedule: Schedule, at: LocalDateTime): Status {
        val date = at.toLocalDate()
        if (schedule.closures.any { it.closes(date) }) return Status.ClosedToday
        val spans = schedule.seasons.firstOrNull { it.first.contains(date) }?.second
            ?: if (schedule.times.isEmpty()) return Status.OpenToday
            else schedule.times.filter { classOf(date) in it.days }.flatMap { it.spans }.sortedBy { it.open }
        if (spans.isEmpty()) return Status.ClosedToday
        if (spans.any { it == ALL_DAY }) return Status.OpenToday
        val now = at.toLocalTime()
        for (s in spans) {
            if (now < s.open) return Status.OpensAt(s.open)
            if (now < s.close) return Status.OpenUntil(s.close)
        }
        return Status.ClosedForToday(Span(spans.first().open, spans.last().close))
    }

    /**
     * Monday to Sunday of the week [weekOf] falls in, each with whether the place is open that day (item pages, the
     * week row): a closed day, a day kind with no times (Saturday under "平日 9:00~17:00") and a moved holiday closing
     * all come from [status], so the row never says something the status line wouldn't.
     */
    fun weekDays(schedule: Schedule, weekOf: LocalDate): List<Pair<LocalDate, Boolean>> {
        val monday = weekOf.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0L..6L).map { monday.plusDays(it) }.map { it to (status(schedule, it.atStartOfDay()) != Status.ClosedToday) }
    }

    /** The status of an item's hours and closed-days text at [at], or null when the text can't be read with confidence. */
    fun statusOf(hoursText: String?, closedDays: String?, at: LocalDateTime): Status? =
        parse(hoursText, closedDays)?.let { status(it, at) }

    private val ALL = DayClass.entries.toSet()
    /** "24時間": open the whole day, shown as "Open today". */
    private val ALL_DAY = Span(LocalTime.MIDNIGHT, LocalTime.MAX)
    private const val WD = "月火水木金土日"
    private val dayOf = mapOf(
        '月' to DayOfWeek.MONDAY, '火' to DayOfWeek.TUESDAY, '水' to DayOfWeek.WEDNESDAY, '木' to DayOfWeek.THURSDAY,
        '金' to DayOfWeek.FRIDAY, '土' to DayOfWeek.SATURDAY, '日' to DayOfWeek.SUNDAY,
    )
    private const val T = """(\d{1,2}):(\d{2})\s*~\s*(\d{1,2}):(\d{2})"""
    private const val HOL = """祝(?:祭)?日?"""
    /** Any word for a holiday in "if it is a holiday" phrases. */
    private const val HOLX = """(?:祝日・振替休日|祝日・休日|祝休日|振替休日|休日|祝(?:祭)?日?)"""
    /** "if it is a holiday": "祝日なら", "祝日の場合は", "祝日のときは", "祝日にあたる場合は", "その日が祝日に当たる時は". */
    private const val IF_HOL = """(?:その日が|国民の)?$HOLX(?:の場合|のとき|にあたる場合|に当たる時)?に?(?:は|なら)、?"""
    /** "the day after instead": every wording of it in the packs. */
    private const val NEXT = """(?:その)?(?:後の平日|翌平日|翌日|次の日|次の平日|翌営業日)"""
    /** "open that day": "祝日は開館", "祝日の場合は営業", "祝日を除く", "この日が国民の祝日の場合を除く". */
    private const val HOL_OPEN = """(?:この日が|その日が|国民の)?$HOLX(?:(?:は|の場合は|なら)(?:開館|配布|営業)|を?除く|の場合を除く)"""

    private fun time(h: String, m: String) = LocalTime.of(h.toInt().coerceAtMost(23), if (h.toInt() >= 24) 59 else m.toInt())
    private fun span(g: List<String>, i: Int) = Span(time(g[i], g[i + 1]), time(g[i + 2], g[i + 3]))
    private fun part(word: String) = when (word) { "上" -> 1 to 10; "中" -> 11 to 20; else -> 21 to 31 }

    /** The kinds of day in words such as "平日・土", "日祝", "土日祝日" or "休日" (Saturday, Sunday and holidays). */
    private fun daysOf(text: String): Set<DayClass> {
        val words = text.replace("曜", "").replace(Regex(HOL), "祝")
        return buildSet {
            if ("平日" in words) add(DayClass.WEEKDAY)
            if (Regex("(?<!祝)休日").containsMatchIn(words)) addAll(listOf(DayClass.SAT, DayClass.SUN, DayClass.HOLIDAY))
            if ('土' in words) add(DayClass.SAT)
            if ('日' in words.replace("平日", "").replace("休日", "")) add(DayClass.SUN)
            if ('祝' in words) add(DayClass.HOLIDAY)
        }
    }

    /** Full-width digits and brackets to plain ones, "9時" to "9:00", and every kind of wave dash to "~". */
    internal fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC)
            .replace(Regex("[〜～−–—―]"), "~")
            .replace(Regex("""(\d{1,2})時(\d{1,2})分"""), "$1:$2")
            .replace(Regex("""(\d{1,2})時(?!間)"""), "$1:00")
            .replace(Regex("""(\d{1,2}):(\d)(?!\d)"""), "$1:0$2")
            // "9:00-17:00", "12/29-1/3", "12/29から1/3まで", "12月29日~翌1月3日"
            .replace(Regex("""(\d)\s*-\s*(\d)"""), "$1~$2")
            .replace(Regex("""(\d{1,2}/\d{1,2})から(\d{1,2}/\d{1,2})まで"""), "$1~$2")
            .replace(Regex("""~翌(\d)"""), "~$1")

    /** Labels such as 【平日】 or 【土日祝日】 that name only kinds of day. */
    private val DAY_LABEL = Regex("""(?:平日|休日|[土日]|祝日?|曜日?|[・、])+""")

    fun parse(hoursText: String?, closedDays: String?): Schedule? {
        val raw = listOfNotNull(hoursText, closedDays).filter { it.isNotBlank() }.joinToString(";")
        if (raw.isBlank()) return null
        // Several counters with their own hours (①…②…): not read, too easy to show the wrong one
        if (Regex("[①-⑨]").findAll(raw).map { it.value }.toSet().size > 1) return null
        var s = normalize(raw.replace(Regex("[①-⑨]"), ""))
        // A range of weekdays ("【火曜日~土曜日】") isn't read: its parts would read as a closed Tuesday
        if (Regex("""[$WD]曜日?\s*~\s*[$WD]""").containsMatchIn(s)) return null
        // Labelled day kinds ("【平日】8:30~17:15 【休日】9:00~17:00"): read only when every label names kinds of day
        for (m in Regex("""【([^】]*)】""").findAll(s)) if (!DAY_LABEL.matches(m.groupValues[1])) return null
        s = s.replace(Regex("""【([^】]*)】"""), " $1 ")
        // The exception after ただし (Aichi, Kyoto, Osaka: "9:00~17:00 ただし、年末年始はお休みです") is the closed days, read
        // as "(…を除く)". Only one: two (each block with its own) or one that isn't closed days leaves the text unread.
        if (Regex("ただし").findAll(s).count() > 1) return null
        var timeInException = false
        val except = { m: MatchResult ->
            val x = m.groupValues[1]
            if (Regex("""\d{1,2}:\d{2}""").containsMatchIn(x)) timeInException = true
            " (" + x.replace(Regex("""(曜日?|年末年始|\))と"""), "$1、") + "を除く) "
        }
        s = Regex("""ただし[、,]?\s*休館日は[、,]?\s*([^。]*?)です[。.]?""").replace(s, except)
        s = Regex("""ただし[、,]?\s*([^。]*?)は(?:お休みです|お休み|休みです|休館です|配布を行っていません)[。.]?""").replace(s, except)
        if (timeInException || "ただし" in s) return null
        // The same without ただし: "10:00~17:00 毎週月曜日(…)と、年末年始(12/28~1/4)はお休みです"
        if (Regex("お休みです|休館です").findAll(s).count() > 1) return null
        s = Regex("""([^\s。]+)は(?:お休みです|休館です)[。.]?""").replace(s, except)
        if (timeInException) return null
        val breaks = mutableListOf<Span>()
        val times = mutableListOf<Times>()
        val seasons = mutableListOf<Pair<Period, List<Span>>>()
        val closures = mutableListOf<Closure>()
        var approximate = false
        var lastEntry: LocalTime? = null
        val earlierClose = mutableListOf<Pair<Period, LocalTime>>()
        var unsure = false

        fun take(pattern: String, action: (List<String>) -> Unit) {
            s = Regex(pattern).replace(s) { m -> action(m.groupValues); " " }
        }

        // Notes after ※: a rough closed season is kept, anything else (bring a photo of the dam, etc.) is only a note.
        // A winter note with no season this reader can take ("冬期間(12月~4月第一週まで)は…管理支所にて配布") leaves the
        // text unread: in winter the place may be closed or the card elsewhere (2026-12-31).
        var winterUnread = false
        s = s.split("※").mapIndexed { i, piece ->
            if (i == 0) piece else {
                val note = Regex("[;；]").split(piece, 2)[0]
                val rough = Regex("""(\d{1,2})月([上中下])旬~(\d{1,2})月([上中下])旬""").find(note)
                val months = Regex("""例年(\d{1,2})月~(\d{1,2})月\)""").find(note)
                if (rough != null) {
                    val g = rough.groupValues
                    closures += Closure.Dates(Period(g[1].toInt(), part(g[2]).first, g[3].toInt(), part(g[4]).second)); approximate = true
                } else if (months != null) {
                    // "冬期期間(例年12月~4月)は…配付はしていません": the whole months, may vary
                    val g = months.groupValues
                    closures += Closure.Dates(Period(g[1].toInt(), 1, g[2].toInt(), 31)); approximate = true
                } else if (Regex("冬期|冬季|通行止").containsMatchIn(note)) winterUnread = true
                Regex("[;；]").split(piece, 2).getOrElse(1) { "" }
            }
        }.joinToString(" ")
        if (winterUnread) return null

        // Notes that say nothing about when: ring the intercom, no parking, a vending machine
        take("""[^\s()。;]*インターホンを押してください。?|なお、駐車場はありません|\(自動配布機\)""") {}
        take("""年中無休""") {}
        take("""は配布なし""") {}
        // Closed days of another building, or check days on dates not given: read, with "may vary"
        take("""施設点検日\(\d{1,2}月・\d{1,2}月の指定日\)|[^\s()、・]+?(?:プラザ|モール)の休館日|館内清掃日など|[^\s()、]+の営業時間で変わることあり""") {
            approximate = true
        }
        take(
            """悪天候で臨時休館あり|臨時休館日?(?:あり)?|施設点検日|施設の休館日|店舗の休業日|不定休(?:あり)?|メンテナンス休館日(?:\(年\d+日\))?|""" +
                """臨時休業(?:日|あり)?|営業日・?時間は変わることあり|変わることがあります|変わることあり|""" +
                // Closed days the text doesn't name (2026-12-31): the hours are read, with "may vary"
                """建物の閉館日|閉館日|棚卸などの臨時休業日|都庁点検日|特別整理期間|メンテナンスや行事で休館あり|""" +
                """また、臨時休業の場合があります|その他臨時休館があります|(?:年末年始の)?お休みは変更になる可能性がありますので事前にお問い合わせください|""" +
                """詳細は上記施設のHPをご確認ください""",
        ) { approximate = true }
        // "Check the open days with the place" (15-100-A001) or on the shop's page (11-442-B001): the days written are
        // read, with "may vary" (item pages, 2026-12-30)
        take("""営業日は施設に確認|営業日は店舗のページで確認|営業日は要確認|施設に確認""") { approximate = true }
        take("""土[・、]?日[・、]?$HOL\s*を?含む(?:毎日)?""") {}
        // The last entry is the closing time for a stamp inside: "入館は17:30まで", "最終入園16:30"
        take("""(?:入館|最終入園|最終入場)は?(\d{1,2}):(\d{2})(?:まで)?""") { g -> lastEntry = time(g[1], g[2]) }
        take("""24時間""") { times += Times(ALL, listOf(ALL_DAY)) }
        // A break inside the hours, closed for every kind of day: "(12:00~13:00、18:00~19:00は除く)", "(休憩時間11:30~12:30)"
        take("""\(休憩時間\s*$T\)|$T(?:\s*[、,]\s*$T)?\s*(?:は|を)?除く""") { g ->
            if (g[1].isNotEmpty()) breaks += span(g, 1) else {
                breaks += span(g, 5); if (g[9].isNotEmpty()) breaks += span(g, 9)
            }
        }
        // Any other word about a break isn't read
        if ("休憩" in s) return null
        // The year end with its own dates: only those dates ("年末年始（12/31～1/1）" is open on 12/30)
        take("""年末(?:年始)?\s*\((\d{1,2})(?:/|月)(\d{1,2})日?~(\d{1,2})(?:/|月)(\d{1,2})日?\)""") { g ->
            closures += Closure.Dates(Period(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt()))
        }
        // A season with its own hours: "但し冬季(11/1~3/31)は9:00~17:00"
        take("""(?:但し)?(?:冬季|冬期|夏季|夏期)?\(?(\d{1,2})/(\d{1,2})~(\d{1,2})/(\d{1,2})\)?は$T""") { g ->
            seasons += Period(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt()) to listOf(span(g, 5))
        }
        take("""(?:冬期|冬季)休館期間:?\(?(\d{1,2})月(\d{1,2})日~(\d{1,2})月(\d{1,2})日\)?""") { g ->
            closures += Closure.Dates(Period(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt()))
        }
        take("""(?:例年|冬期休館期間:?)?(\d{1,2})月([上中下])旬~(\d{1,2})月([上中下])旬""") { g ->
            closures += Closure.Dates(Period(g[1].toInt(), part(g[2]).first, g[3].toInt(), part(g[4]).second)); approximate = true
        }
        // A season that only closes earlier: "9:00~17:30(12~2月は17:00まで)"
        take("""(\d{1,2})月?~(\d{1,2})月は(\d{1,2}):(\d{2})まで""") { g ->
            earlierClose += Period(g[1].toInt(), 1, g[2].toInt(), 31) to time(g[3], g[4])
        }
        // Seasons by month with their own hours: "4~11月 9:00~18:00/12~3月 9:00~17:00", "4月~10月 9:00~17:00"
        take("""(\d{1,2})月?~(\d{1,2})月\s*$T""") { g ->
            seasons += Period(g[1].toInt(), 1, g[2].toInt(), 31) to listOf(span(g, 3))
        }
        // Other hours for some kinds of day: "8:30~17:15(土・日・祝日は9:00~16:00)" (read before 2026-12-31 as closed
        // on weekends)
        take("""$T\s*\(((?:平日|休日|[土日]|$HOL|[・、])+)は\s*$T\)""") { g ->
            val days = daysOf(g[5])
            times += Times(ALL - days, listOf(span(g, 1)))
            times += Times(days, listOf(span(g, 6)))
        }
        // Other hours for some days ("(水曜日は8:45~20:00)", "(土日祝及び11月全日は9:00~17:00)") aren't read
        if (Regex("""は\s*:?\s*$T""").containsMatchIn(s)) return null
        // Times, each with the kinds of day written before it ("平日・土 9:00~21:00/日祝 9:00~18:00", "平日:8:30~17:00",
        // "休日 9:00~17:00" for Saturday, Sunday and holidays)
        take("""(?:\(?((?:平日|休日|[土日]|$HOL|曜|[・、/\s])+)\)?\s*:?\s*)?$T(?:\s*[、,]\s*$T)?""") { g ->
            times += Times(daysOf(g[1]).ifEmpty { ALL }, listOfNotNull(span(g, 2), if (g[6].isNotEmpty()) span(g, 6) else null))
        }
        // "第2・第4月曜(祝日なら翌日)": open on the holiday, closed the day after instead.
        // "第1・第3月曜(休日は開館)": open on the holiday.
        take("""(?:毎月)?第(\d)((?:[・、]第\d)*)([$WD])曜日?(?:\s*\((?:($HOL_OPEN)|($IF_HOL$NEXT))\))?""") { g ->
            val weeks = (listOf(g[1]) + Regex("""\d""").findAll(g[2]).map { it.value }).map { it.toInt() }.toSet()
            closures += Closure.NthWeekday(weeks, dayOf.getValue(g[3][0]), unlessHoliday = g[4].isNotEmpty(), holidayNext = g[5].isNotEmpty())
        }
        // "水曜日(水曜日が祝休日の場合は開館、翌平日が休館となります)"
        take("""(?:毎週)?([$WD])曜日?\s*\(\1曜日?が${HOLX}の場合は開館、翌平日が休館となります\)""") { g ->
            closures += Closure.WeeklyHolidayNext(dayOf.getValue(g[1][0]))
        }
        // "月曜(祝日なら翌日)", "月曜日(月曜日が祝日の場合は翌平日)", "火曜日休館(祝日の場合は翌平日)", "月曜(祝日なら火曜)"
        take("""(?:毎週)?([$WD])曜日?(?:休館)?\s*\((?:\1曜日?が?)?$IF_HOL(?:$NEXT|翌?([$WD])曜日?)(?:休館)?\)""") { g ->
            val day = dayOf.getValue(g[1][0])
            // A named day must be the next one ("木曜(祝日なら金曜)"); "月曜(祝日の場合は水曜日)" isn't read
            if (g[2].isNotEmpty() && dayOf.getValue(g[2][0]) != day.plus(1)) unsure = true
            closures += Closure.WeeklyHolidayNext(day)
        }
        // "月曜(祝日は開館)", "木曜日(祝日を除く)", "水曜日(祝日の場合は営業)", "月曜(月曜祝日の場合は営業)"
        take("""(?:毎週)?([$WD])曜日?(?:休館)?\s*\((?:\1曜日?が?)?$HOL_OPEN\)""") { g ->
            closures += Closure.WeeklyUnlessHoliday(dayOf.getValue(g[1][0]))
        }
        take("""毎月最終([$WD])曜日?""") { g -> closures += Closure.LastWeekday(dayOf.getValue(g[1][0])) }
        // "祝日の翌日", "祝日の翌日(土日は開館)", "祝日の翌日(土日祝なら開館)"
        take("""(?:国民の)?祝(?:休)?日の翌日(?:\((土・?日(・?祝休?日?)?)(?:は開館|は開園|なら開館|なら開園|の場合を除く)\))?""") { g ->
            closures += Closure.DayAfterHoliday(g[1].isNotEmpty(), g[2].isNotEmpty())
        }
        take("""毎?月末日?(\(この日が、?土曜日・日曜日・国民の祝日の場合を除く\))?""") { g -> closures += Closure.MonthEnd(g[1].isNotEmpty()) }
        take("""(\d{1,2})(?:/|月)(\d{1,2})日?~(\d{1,2})(?:/|月)(\d{1,2})日?""") { g ->
            closures += Closure.Dates(Period(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt()))
        }
        take("""(\d{1,2})(?:/|月)(\d{1,2})日?""") { g ->
            closures += Closure.Dates(Period(g[1].toInt(), g[2].toInt(), g[1].toInt(), g[2].toInt()))
        }
        take("""元日""") { closures += Closure.Dates(Period(1, 1, 1, 1)) }
        take("""年末年始""") { closures += Closure.Dates(Period(12, 29, 1, 3)) }
        // "(平日のみ)": not on weekends or holidays
        take("""\(平日のみ\)""") { closures += listOf(Closure.Weekly(DayOfWeek.SATURDAY), Closure.Weekly(DayOfWeek.SUNDAY), Closure.Holidays) }
        // Single-letter days with dots: "日・月・祝日"
        take("""(?<![\d$WD])([$WD](?:・[$WD])+)・$HOL""") { g ->
            g[1].filter { it in WD }.forEach { closures += Closure.Weekly(dayOf.getValue(it)) }
            closures += Closure.Holidays
        }
        take("""土[・、]?日[・、]?$HOL""") { closures += listOf(Closure.Weekly(DayOfWeek.SATURDAY), Closure.Weekly(DayOfWeek.SUNDAY), Closure.Holidays) }
        take("""日[・、]?$HOL""") { closures += listOf(Closure.Weekly(DayOfWeek.SUNDAY), Closure.Holidays) }
        take("""(?:毎週)?([$WD])曜日?""") { g -> closures += Closure.Weekly(dayOf.getValue(g[1][0])) }
        take("""祝日・休日|振替休日""") { closures += Closure.Holidays }
        take(HOL) { closures += Closure.Holidays }

        // Whatever is left must be only connecting words ("を除く", "休館日:", "配布していません"); anything else and the
        // text says something this reader doesn't know, so no status is shown
        val rest = s.replace(
            Regex("""を除く|除く|休止|休み|を除き|休館日|休館|定休日|閉庁日|のみ休園|休業日|毎週|配布|配付|しておりません|していません|しません|は|の|に|日|毎日|および|及び|並びに|[\s、・,()/:;~。．.]"""),
            "",
        )
        if (rest.isNotEmpty() || unsure) return null
        if (times.isEmpty() && seasons.isEmpty() && closures.isEmpty()) return null
        // A season that only closes earlier needs one opening time for every day to change
        if (earlierClose.isNotEmpty()) {
            val only = times.singleOrNull()?.takeIf { it.days == ALL && seasons.isEmpty() }?.spans?.singleOrNull() ?: return null
            earlierClose.forEach { (period, close) -> seasons += period to listOf(Span(only.open, close)) }
        }
        val entry = lastEntry
        val cut = { l: List<Span> ->
            val entered = if (entry == null) l else l.map { if (it != ALL_DAY && entry > it.open && entry < it.close) it.copy(close = entry) else it }
            // Each break splits the spans it falls in: 9:00~17:00 less 12:00~13:00 is 9:00~12:00 and 13:00~17:00
            breaks.fold(entered) { spans, b ->
                spans.flatMap { sp ->
                    if (b.close <= sp.open || b.open >= sp.close) listOf(sp)
                    else listOfNotNull(Span(sp.open, b.open).takeIf { b.open > sp.open }, Span(b.close, sp.close).takeIf { b.close < sp.close })
                }
            }
        }
        return Schedule(times.map { it.copy(spans = cut(it.spans)) }, seasons.map { it.first to cut(it.second) }, closures.distinct(), approximate)
    }
}
