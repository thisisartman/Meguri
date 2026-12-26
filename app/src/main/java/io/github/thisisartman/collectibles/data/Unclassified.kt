package io.github.thisisartman.collectibles.data

/**
 * Unclassified finds (owner, 2026-12-22): what the station repair needs the person for, as a quiet list on My Book
 * instead of questions over the app at start. A spot of your own that matches a catalogue station (link it, or keep it
 * apart), then one row per station whose old finds need a line for each photo. Pure, for tests.
 */
object Unclassified {
    /**
     * The catalogue station a link offer names (round 6 on the phone: "Link 'X' to Y?" said the English name twice):
     * its Japanese name, then its English one in brackets, each once; only the Japanese when there is no other.
     */
    fun stationNames(ja: String, en: String?): String {
        val other = en?.trim()?.takeIf { it.isNotEmpty() && !it.equals(ja.trim(), ignoreCase = true) }
        return if (other == null) ja.trim() else "${ja.trim()} ($other)"
    }

    sealed interface Entry {
        val key: String
        data class Link(val link: StationRepair.Link) : Entry {
            override val key get() = "link:${link.userItemId}"
        }
        /** A station's finds that need a line, all asked together as the Which line? sheet does. */
        data class Lines(val stationItemId: String, val regroups: List<StationRepair.Regroup>) : Entry {
            override val key get() = "lines:$stationItemId"
            val photos: Int get() = regroups.sumOf { it.entries.size }
        }
    }

    /** The list: links first, then stations in the order the repair found them; only regroups that ask. */
    fun entries(links: List<StationRepair.Link>, regroups: List<StationRepair.Regroup>): List<Entry> =
        links.distinctBy { it.userItemId }.map { Entry.Link(it) } +
            regroups.filter { it.ask }.groupBy { it.stationItemId }.map { (station, rs) -> Entry.Lines(station, rs) }

    /** The station's entry still waiting, for its sheet; null once it is answered. */
    fun lines(entries: List<Entry>, stationItemId: String): Entry.Lines? =
        entries.filterIsInstance<Entry.Lines>().firstOrNull { it.stationItemId == stationItemId }
}
