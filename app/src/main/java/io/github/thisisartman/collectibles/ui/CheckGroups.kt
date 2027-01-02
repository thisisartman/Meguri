package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineStation
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Prefectures
import io.github.thisisartman.collectibles.data.TripReport
import java.util.TimeZone

/** One page of Bulk add or Already went: a group of items (a prefecture's cards, a line's stamps) to tick. */
data class CheckGroup(val key: String, val title: String, val rows: List<ItemRow>)

/**
 * The tile pages of Bulk add (0.8.5, owner 2026-12-30) and the trip's Already went: the catalogue grouped as My Book
 * groups it, manhole cards first by prefecture, then each line's stations, then the open-ended kinds and your own.
 */
object CheckGroups {
    /** The groups' names, in the app's language. */
    data class Labels(
        val manhole: String, val eki: String, val goshuin: String, val dam: String, val museum: String,
        val roadside: String, val placeCard: String, val ferry: String, val otherStations: String, val custom: String,
    )

    /**
     * Every group to tick, or only the things in [only] (a trip's route). Things you added yourself already have their
     * find, so they are left out, except the things in your own categories.
     */
    fun build(
        rows: List<ItemRow>, lines: List<Line>, stations: List<LineStation>, only: Set<String>?, ja: Boolean,
        labels: Labels, customName: (String) -> String?,
    ): List<CheckGroup> {
        val candidates = rows.filter { it.item.origin != Origin.USER || it.item.type == ItemType.CUSTOM }
            .filter { only == null || it.item.id in only }
        val out = mutableListOf<CheckGroup>()
        candidates.filter { it.item.type == ItemType.MANHOLE_CARD }.groupBy { it.item.prefecture.orEmpty() }.toSortedMap(Prefectures.ORDER).forEach { (p, l) ->
            out += CheckGroup("m:$p", labels.manhole + (if (p.isNotEmpty()) ", " + prefectureName(p, ja) else ""), l.sortedBy { it.item.code ?: it.item.nameJa })
        }
        val eki = candidates.filter { it.item.type == ItemType.EKI_STAMP || it.item.type == ItemType.EKITAG }
        val byId = eki.associateBy { it.item.id }
        val placed = mutableSetOf<String>()
        lines.forEach { line ->
            val l = stations.filter { it.lineId == line.id }.sortedBy { it.seq }.mapNotNull { byId[it.itemId] }.filter { it.item.id !in placed }
            if (l.isNotEmpty()) { placed += l.map { it.item.id }; out += CheckGroup("e:${line.id}", labels.eki + ", " + (if (ja) line.nameJa else line.nameRomaji ?: line.nameJa), l) }
        }
        eki.filter { it.item.id !in placed }.takeIf { it.isNotEmpty() }?.let { out += CheckGroup("e:_", labels.eki + ", " + labels.otherStations, it) }
        listOf(ItemType.GOSHUIN to ("g" to labels.goshuin), ItemType.DAM_CARD to ("dam" to labels.dam),
            ItemType.MUSEUM_STAMP to ("mus" to labels.museum), ItemType.ROADSIDE_STATION to ("road" to labels.roadside),
            ItemType.PLACE_CARD to ("pcard" to labels.placeCard), ItemType.FERRY_STAMP to ("ferry" to labels.ferry)).forEach { (type, kl) ->
            candidates.filter { it.item.type == type }.takeIf { it.isNotEmpty() }?.let { out += CheckGroup(kl.first, kl.second, it) }
        }
        candidates.filter { it.item.type == ItemType.CUSTOM }.groupBy { it.item.customTypeId.orEmpty() }.forEach { (id, l) ->
            out += CheckGroup("c:$id", customName(id) ?: labels.custom, l)
        }
        return out.toList()
    }

    /**
     * Bulk add's search (stations, cards, places): the tiles that match, by the app's one search, and every tile of a
     * group whose name holds the words (a prefecture, a line). Groups left with nothing go.
     */
    fun filter(groups: List<CheckGroup>, query: String): List<CheckGroup> {
        val q = query.trim()
        if (q.isEmpty()) return groups
        return groups.mapNotNull { g ->
            if (fuzzyScore(q, listOf(g.title)) >= 80) g
            else g.rows.filter { it.item.searchScore(q) > 0 }.takeIf { it.isNotEmpty() }?.let { g.copy(rows = it) }
        }
    }

    /** The date button's day: [today] for today, else the day as [date] writes it. */
    fun dayLabel(dayMs: Long, nowMs: Long, today: String, tz: TimeZone = TimeZone.getDefault(), date: (Long) -> String): String =
        if (TripReport.dayStart(dayMs, tz) == TripReport.dayStart(nowMs, tz)) today else date(dayMs)
}
