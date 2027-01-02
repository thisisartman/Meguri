package io.github.thisisartman.collectibles.data

import java.net.URLEncoder
import java.time.LocalDate

/** The three reports an item's page offers. [mailLabel] starts the email's subject; it stays English for the receiver. */
enum class ReportKind(val mailLabel: String) {
    AVAILABILITY("Availability"),
    CORRECTION("Correction"),
    ADD("Add"),
}

/**
 * What is wrong, one short list per kind. The availability list follows Manhole GO's set in Meguri's words (spec,
 * "Report reasons matched"). [mailText] ends the subject and fills "Issue:" in the email.
 */
enum class ReportIssue(val kind: ReportKind, val mailText: String) {
    OUT_OF_STOCK(ReportKind.AVAILABILITY, "out of stock"),
    HOURS_WRONG(ReportKind.AVAILABILITY, "hours wrong"),
    NOT_HERE(ReportKind.AVAILABILITY, "not handed out here"),
    MAP_WRONG(ReportKind.AVAILABILITY, "map position wrong"),
    OTHER(ReportKind.AVAILABILITY, "something else"),
    NAME(ReportKind.CORRECTION, "name"),
    PLACE(ReportKind.CORRECTION, "place"),
    HOURS(ReportKind.CORRECTION, "hours"),
    CODE_OR_SERIES(ReportKind.CORRECTION, "code or series"),
    OTHER_CORRECTION(ReportKind.CORRECTION, "something else"),
    NEW_ITEM(ReportKind.ADD, "new collectible"),
    NEW_PLACE(ReportKind.ADD, "new place");

    companion object {
        fun of(kind: ReportKind): List<ReportIssue> = entries.filter { it.kind == kind }
    }
}

/** When an availability report applies: now, until a day, or between two days. */
sealed interface ReportWhen {
    data object Now : ReportWhen
    data class Until(val date: LocalDate) : ReportWhen
    data class Between(val from: LocalDate, val to: LocalDate) : ReportWhen
}

/** One filled-in report. [appVersion] is "0.8.5 (85)"; both it and [today] are passed in so this stays pure. */
data class Report(
    val issue: ReportIssue,
    val whenAt: ReportWhen,
    val note: String,
    val item: Item,
    val appVersion: String,
    val today: LocalDate,
) {
    val kind: ReportKind get() = issue.kind
}

/**
 * Reports from an item's page as a ready email (0.8.5, item pages phase 3; replaces the GitHub forms of 0.6, #1). The
 * phone's own mail app opens with the subject and body filled in; nothing is sent until the person presses Send there.
 * Only the item's own catalogue details go in, never the person's position. Fixed English labels in a fixed order, one
 * field per line, so the mailbox can be read by eye or by a script.
 */
object CatalogueReport {
    /** How the item is named: "名前 (Romaji), code". */
    fun label(item: Item): String = buildString {
        append(item.nameJa)
        item.nameRomaji?.takeIf { it.isNotBlank() && it != item.nameJa }?.let { append(" (").append(it).append(')') }
        item.code?.takeIf { it.isNotBlank() }?.let { append(", ").append(it) }
    }

    /** The subject tag every feedback mail carries (`Feedback.TAG` is this), so the owner's feedback collector finds reports too. */
    const val MAIL_TAG = "[Meguri feedback]"

    /** "[Meguri feedback] Availability: 15-100-A001 新潟古町まちみなと情報館, out of stock"; always one line. */
    fun subject(r: Report): String {
        val name = r.item.code.clean() ?: r.item.nameJa.clean() ?: "-"
        // A place named like the item is left out, so a station reads "浦佐駅", not "浦佐駅 浦佐駅" (Poco check, 2027-01-02)
        val place = listOfNotNull(r.item.placeName.clean(), r.item.municipality.clean()).firstOrNull { it != name }
        return MAIL_TAG + " " + r.kind.mailLabel + ": " + listOfNotNull(name, place).joinToString(" ") + ", " + r.issue.mailText
    }

    fun body(r: Report): String = buildString {
        fun line(label: String, value: String?) = append(label).append(": ").append(value.clean() ?: "-").append('\n')
        line("Issue", r.issue.mailText)
        line("When", if (r.kind == ReportKind.AVAILABILITY) whenText(r.whenAt) else null)
        line("Note", r.note)
        line("Item", label(r.item))
        line("Code", r.item.code)
        line("Place", r.item.placeName.clean() ?: r.item.municipality)
        line("Address", r.item.address)
        // Something new near this item: where the item is on the map, as the GitHub form carried
        if (r.kind == ReportKind.ADD) {
            line("Position", if (r.item.lat != null && r.item.lng != null) "${r.item.lat}, ${r.item.lng}" else null)
        }
        line("App", "Meguri " + r.appVersion)
        line("Date", r.today.toString())
    }

    fun whenText(w: ReportWhen): String = when (w) {
        ReportWhen.Now -> "now"
        is ReportWhen.Until -> "until " + w.date
        is ReportWhen.Between -> "${w.from} to ${w.to}"
    }

    /** A "mailto:" link with the subject and body in it, for mail apps that read the link rather than the extras. */
    fun mailto(to: String, subject: String, body: String): String =
        "mailto:" + to + "?subject=" + encode(subject) + "&body=" + encode(body)

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Line breaks and runs of spaces as one space; blank as null. */
    private fun String?.clean(): String? = this?.replace(Regex("""\s+"""), " ")?.trim()?.takeIf { it.isNotEmpty() }
}
