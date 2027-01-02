package io.github.thisisartman.collectibles.data

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * What you set for one line at one station (owner, 2027-01-02, for 0.8.5): a stamp here or not, an Ekitag here or not,
 * over the catalogue when it is wrong or silent. Null follows the catalogue. Schema v12.
 *
 * [stationKey] is the station's main stamp item's catalogue key (`EKI_STAMP:上野駅`), the same on every phone and kept by
 * catalogue updates and the split into a stamp per operator; a station with no key uses its item id
 * ([LineAvailability.stationKey]). No foreign key: a mark outlives a catalogue reload that drops and re-adds the line.
 */
@Entity(tableName = "line_mark", primaryKeys = ["station_key", "line_id"])
data class LineMark(
    @ColumnInfo(name = "station_key") val stationKey: String,
    @ColumnInfo(name = "line_id") val lineId: String,
    val stamp: Boolean? = null,
    val ekitag: Boolean? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** What there is to collect for a line at a station, and whether each part is your mark or the catalogue's. */
data class LineHere(val stamp: Boolean, val ekitag: Boolean, val stampMarked: Boolean = false, val ekitagMarked: Boolean = false) {
    /** Something to collect: the line shows on the station page; else it waits in Hidden lines. */
    val any: Boolean get() = stamp || ekitag
}

/**
 * Per-line availability on a station's page (owner, 2027-01-02): each line shows whether a station stamp and an Ekitag
 * are there for it, and a line with neither goes to the page menu's Hidden lines.
 *
 * From the catalogue: a stamp item at the station on that line ([LineStation]), unless it is marked None here and not
 * collected. An Ekitag on that line: its line names the line (another operator's tag, from the row's line_id), or it
 * is JR East's or has no line (a company's name as its line is none), and the line is that operator's (JR East's tag stands for the station's JR lines; the
 * line you pick for a collected tag does not narrow it). Your [LineMark] wins over both.
 *
 * Every catalogue station line comes from a stamp row, so by the catalogue alone no line is hidden; lines leave the
 * list by a mark, or by None here on their stamp.
 */
object LineAvailability {
    /** The key marks are saved under for the station made of [things]: its main stamp item's catalogue key, else its id. */
    fun stationKey(things: List<Item>): String? {
        val stamps = things.filter { it.type == ItemType.EKI_STAMP }
        val main = stamps.firstOrNull { it.parentItemId == null } ?: stamps.firstOrNull() ?: return null
        return main.catalogKey ?: main.id
    }

    /**
     * The company names a catalogue Ekitag row with no line carries as its line name: Region Pack v2.4 gives JR East's
     * line-less rows line_name JR東日本 / JR East with an empty line_id (27 stations; Ueno on the second Poco pass).
     */
    private val COMPANY_NAMES = mapOf("JR東日本" to StationOperators.JR, "JR EAST" to StationOperators.JR)

    private fun companyNamed(name: String): String? =
        COMPANY_NAMES[java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC).trim().uppercase()]

    /** The line a tag is on by its line name: null for none, a blank name, or a company's name (no line of its own). */
    fun tagLine(tag: Item): String? = tag.lineName?.trim()?.takeIf { it.isNotEmpty() && companyNamed(it) == null }

    private fun names(tag: Item, line: Line): Boolean {
        val n = tagLine(tag) ?: return false
        return n == line.nameJa || n == line.nameRomaji
    }

    /**
     * A tag's operator: the one in its key (`EKITAG:上野駅:METRO`), else that of the station line its line names, else
     * the company its line name is (JR東日本), else JR East's for a tag with no line (a catalogue Ekitag row with no line
     * is JR East's, [StationOperators]).
     */
    private fun operatorOfTag(tag: Item, lines: List<Line>): String? =
        tag.catalogKey?.split(':')?.getOrNull(2)?.takeIf { it.isNotBlank() }
            ?: lines.firstOrNull { names(tag, it) }?.let { StationOperators.operatorOf(it.id) }
            ?: tag.lineName?.let(::companyNamed)
            ?: StationOperators.JR.takeIf { tag.lineName.isNullOrBlank() }

    /** Whether [tag] counts for [line], among the station's [lines]. */
    fun tagCovers(tag: Item, line: Line, lines: List<Line>): Boolean {
        if (names(tag, line)) return true
        val op = operatorOfTag(tag, lines) ?: return false
        val wide = op == StationOperators.JR || tagLine(tag) == null
        return wide && op == StationOperators.operatorOf(line.id)
    }

    /** The catalogue's say for [line] at the station of [things]: (stamp, ekitag). */
    fun fromCatalogue(line: Line, things: List<ItemRow>, stations: List<LineStation>, lines: List<Line> = listOf(line)): Pair<Boolean, Boolean> {
        val onLine = stations.filter { it.lineId == line.id }.map { it.itemId }.toSet()
        val stamp = things.any { it.item.type == ItemType.EKI_STAMP && it.item.id in onLine && !it.noneHere }
        val tag = things.any { it.item.type == ItemType.EKITAG && !it.noneHere && tagCovers(it.item, line, lines) }
        return stamp to tag
    }

    /** Each of [lines] at the station of [things], by line id, with the station's [marks] over the catalogue. */
    fun of(lines: List<Line>, things: List<ItemRow>, stations: List<LineStation>, marks: List<LineMark>): Map<String, LineHere> {
        val key = stationKey(things.map { it.item })
        val mine = marks.filter { it.stationKey == key }.associateBy { it.lineId }
        return lines.associate { l ->
            val (stamp, tag) = fromCatalogue(l, things, stations, lines)
            val m = mine[l.id]
            l.id to LineHere(m?.stamp ?: stamp, m?.ekitag ?: tag, m?.stamp != null, m?.ekitag != null)
        }
    }

    /** The lines the page lists: something to collect, or not worked out (a line missing from [here] shows). */
    fun visible(lines: List<Line>, here: Map<String, LineHere>): List<Line> = lines.filter { here[it.id]?.any != false }

    /** The lines in Hidden lines: nothing to collect here. */
    fun hidden(lines: List<Line>, here: Map<String, LineHere>): List<Line> = lines.filter { here[it.id]?.any == false }

    /**
     * The mark after setting [stamp] and [ekitag] (null: the catalogue's) on [old]; null when neither is set, so the row
     * goes and the line follows the catalogue again.
     */
    fun marked(old: LineMark?, stationKey: String, lineId: String, stamp: Boolean?, ekitag: Boolean?, now: Long): LineMark? =
        if (stamp == null && ekitag == null) null
        else (old ?: LineMark(stationKey, lineId, updatedAt = now)).copy(stamp = stamp, ekitag = ekitag, updatedAt = now)
}
