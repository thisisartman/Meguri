package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineStation

/**
 * What tells a station's stamps and Ekitags apart in a list (owner, 2026-12-22: "tokamachu" listed Tokamachi Station
 * twice as Ekitags and twice as station stamps): the lines each is on, or the operator when its lines are all one
 * operator's. For a station that has another item of the same kind and name in [rows], and for every Ekitag, which is
 * one line's tag (round 6 on the phone: Ekitag rows in Nearby's search had no line where the stamps had theirs), from
 * its line rows or else its own line name; null for anything else. Pure, for tests.
 */
object StationLineLabel {
    fun labels(rows: List<ItemRow>, lineStations: List<LineStation>, lines: List<Line>, ja: Boolean): Map<String, String> {
        val byLine = lines.associateBy { it.id }
        val linesOf = lineStations.groupBy({ it.itemId }, { it.lineId })
        val twins = rows.groupBy { it.item.type to it.item.nameJa.trim() }.filterValues { it.size > 1 }.values.flatten()
        val tags = rows.filter { it.item.type == io.github.thisisartman.collectibles.data.ItemType.EKITAG }
        return (twins + tags).distinctBy { it.item.id }.mapNotNull { r ->
            val ls = linesOf[r.item.id].orEmpty().mapNotNull { byLine[it] }
            // An Ekitag from the catalogue has no line rows (its CSV row has no place on the line), only its line's
            // name (round 7 on the phone: still "十日町駅, Niigata"): named as the app names that line, else as written
            if (ls.isEmpty()) {
                val n = r.item.lineName?.trim()?.takeIf { it.isNotEmpty() && r.item.type == io.github.thisisartman.collectibles.data.ItemType.EKITAG }
                    ?: return@mapNotNull null
                val l = lines.firstOrNull { it.nameJa == n || it.nameRomaji == n }
                return@mapNotNull r.item.id to (l?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: n)
            }
            val names = ls.map { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa }.distinct()
            r.item.id to names.take(2).joinToString(if (ja) "・" else ", ") + if (names.size > 2) "…" else ""
        }.toMap()
    }
}
