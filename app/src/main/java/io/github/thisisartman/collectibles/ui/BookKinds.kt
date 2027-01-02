package io.github.thisisartman.collectibles.ui

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType

/**
 * My book as kinds (owner's pick B1, 2026-11-08: "a lot more categorized and siloed", no lists that keep going): My
 * book shows one tile per kind; a tile opens that kind's page with its collections as rings and its recent finds; a
 * ring opens the full book (a line's stamp book, or the list for one prefecture).
 */
object BookKinds {
    /** One tile on My book. [key] is the type's name, or "custom:<id>" for one of your own collections. */
    /** [noStamp]: places marked "No stamp here", left out of [total] and said under it (#156). */
    data class Kind(val key: String, val type: ItemType, val customTypeId: String?, val collected: Int, val total: Int?, val groups: Int, val noStamp: Int = 0)

    /**
     * My book's kinds by group (owner, 2026-12-15, board 17): Stamps (Ekitag in it since 2027-01-02), Cards, Your own, each with what you
     * have in it; Places (null group) last, since they hold the others. Empty groups are left out.
     */
    data class GroupOfKinds(val group: io.github.thisisartman.collectibles.data.CollectibleGroup?, val kinds: List<Kind>) {
        val collected get() = kinds.sumOf { it.collected }
    }

    fun byGroup(kinds: List<Kind>, groupOfCustom: (String) -> io.github.thisisartman.collectibles.data.CollectibleGroup): List<GroupOfKinds> {
        fun groupOf(k: Kind) = if (k.type == ItemType.CUSTOM) groupOfCustom(k.customTypeId.orEmpty()) else io.github.thisisartman.collectibles.data.CollectibleGroups.of(k.type)
        val by = kinds.groupBy(::groupOf)
        return (io.github.thisisartman.collectibles.data.CollectibleGroup.ORDER + listOf(null))
            .mapNotNull { g -> by[g]?.takeIf { it.isNotEmpty() }?.let { GroupOfKinds(g, it) } }
    }

    /** One collection inside a kind: a line's stamps, a prefecture's cards, or all of an open-ended kind. */
    data class Group(val key: String, val lineId: String?, val prefecture: String?, val rows: List<ItemRow>, val collected: Int, val total: Int?)

    val ORDER = listOf(
        ItemType.MANHOLE_CARD, ItemType.EKI_STAMP, ItemType.EKITAG, ItemType.GOSHUIN, ItemType.DAM_CARD, ItemType.PLACE_CARD,
        ItemType.ROADSIDE_STATION, ItemType.MUSEUM_STAMP, ItemType.FERRY_STAMP, ItemType.PLACE,
    )

    /** Goshuin, museum stamps, place cards and ferry stamps have no fixed list, so they count up with no total. */
    fun openEnded(type: ItemType) = type == ItemType.GOSHUIN || type == ItemType.MUSEUM_STAMP || type == ItemType.PLACE ||
        type == ItemType.PLACE_CARD || type == ItemType.FERRY_STAMP

    fun rowsOf(key: String, rows: List<ItemRow>): List<ItemRow> =
        if (key.startsWith("custom:")) rows.filter { it.item.type == ItemType.CUSTOM && it.item.customTypeId.orEmpty() == key.removePrefix("custom:") }
        else rows.filter { it.item.type.name == key }

    /** The kinds you have anything of, in a fixed order, then your own collections oldest first. */
    fun kinds(rows: List<ItemRow>, lineOf: (String) -> Set<String>, customOrder: (String) -> Long = { 0L }): List<Kind> {
        val builtIn = ORDER.mapNotNull { t ->
            val of = rows.filter { it.item.type == t && !it.noneHere }
            if (of.isEmpty()) null else Kind(
                t.name, t, null, of.count { it.collected }, if (openEnded(t)) null else of.size, groups(t.name, of, lineOf).size,
                noStamp = rows.count { it.item.type == t && it.noneHere },
            )
        }
        val custom = rows.filter { it.item.type == ItemType.CUSTOM }.groupBy { it.item.customTypeId.orEmpty() }
            // Ties broken by id: a sorted map takes keys that compare equal as one (adding matrix, 2026-12-31: categories
            // made at the same moment, or any two with the default order, were one tile)
            .toSortedMap(compareBy(customOrder).thenBy { it })
            .map { (id, of) -> Kind("custom:$id", ItemType.CUSTOM, id, of.count { it.collected }, of.size, 1) }
        return builtIn + custom
    }

    /**
     * A kind's collections: station stamps by line (a station on two lines counts in both; stations on no line go
     * last), everything else by prefecture; your own collections are one group. Lines you have started come first
     * (most collected first), then the others by their nearest station when [distance] knows it (S23 run,
     * 2026-11-09: the started line sat in the fourth row, under lines 150 km away).
     */
    fun groups(key: String, rows: List<ItemRow>, lineOf: (String) -> Set<String>, distance: (ItemRow) -> Double? = { null }): List<Group> {
        val of = rowsOf(key, rows).filter { !it.noneHere }
        if (key.startsWith("custom:")) return listOf(Group(key, null, null, of, of.count { it.collected }, of.size))
        val type = ItemType.valueOf(key)
        if (type == ItemType.EKI_STAMP) {
            val byLine = linkedMapOf<String, MutableList<ItemRow>>()
            for (r in of) lineOf(r.item.id).ifEmpty { setOf("") }.forEach { byLine.getOrPut(it) { mutableListOf() } += r }
            val nearest = byLine.mapValues { (_, list) -> list.mapNotNull(distance).minOrNull() ?: Double.MAX_VALUE }
            return byLine.entries.sortedWith(
                compareBy<Map.Entry<String, MutableList<ItemRow>>> { it.key.isEmpty() }
                    .thenByDescending { e -> e.value.count { it.collected } }
                    .thenBy { nearest[it.key] },
            ).map { (line, list) ->
                Group("l:$line", line.ifEmpty { null }, null, list, list.count { it.collected }, list.size)
            }
        }
        return of.groupBy { it.item.prefecture.orEmpty() }.toSortedMap(io.github.thisisartman.collectibles.data.Prefectures.ORDER)
            .map { (pref, list) -> Group("p:$pref", null, pref.ifEmpty { null }, list, list.count { it.collected }, if (openEnded(type)) null else list.size) }
            // Started ones first, like stamp lines (Saitama's 0/73 sat ahead of Niigata's 15/48, 2026-11-13)
            .sortedBy { it.collected == 0 }
    }
}

fun NavHostController.openKind(key: String) = navigate("category/${Uri.encode(key)}")
fun NavHostController.openShelf(key: String) = navigate("shelf/${Uri.encode(key)}")
fun NavHostController.openGroup(kind: String, group: String) = navigate("group/${Uri.encode(kind)}/${Uri.encode(group)}")

@Composable
fun kindTitle(kind: BookKinds.Kind): String = when (kind.type) {
    ItemType.CUSTOM -> LocalCustomTypes.current[kind.customTypeId.orEmpty()]?.name ?: stringResource(R.string.type_custom)
    else -> stringResource(kindPlural(kind.type))
}

private fun kindPlural(type: ItemType): Int = when (type) {
    ItemType.MANHOLE_CARD -> R.string.type_manhole_plural
    ItemType.EKI_STAMP -> R.string.type_eki_plural
    ItemType.EKITAG -> R.string.type_ekitag_plural
    ItemType.DAM_CARD -> R.string.type_dam_plural
    ItemType.MUSEUM_STAMP -> R.string.type_museum_plural
    ItemType.ROADSIDE_STATION -> R.string.type_roadside_plural
    ItemType.PLACE -> R.string.type_place_plural
    ItemType.PLACE_CARD -> R.string.type_place_card_plural
    ItemType.FERRY_STAMP -> R.string.type_ferry_plural
    else -> type.label()
}

/** How far you are: an arc in the kind's colour over a faint track, the count inside. Open-ended kinds show a full ring. */
@Composable
fun ProgressRing(collected: Int, total: Int?, color: Color, size: Dp, modifier: Modifier = Modifier, label: String? = null) {
    val track = LocalTypeColors.current.dash.copy(alpha = 0.35f)
    // A kind with no total (Goshuin, Museum stamps, Spots): the circle filled in its colour with just the count once
    // you have one (owner, 2026-12-07, trial board 8), no arc that reads as part of a whole
    val sweep = if (total == null) 0f else if (total == 0) 0f else 360f * collected.coerceAtMost(total) / total
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 6.dp.toPx()
            val arc = Size(this.size.width - w, this.size.height - w)
            val at = Offset(w / 2, w / 2)
            if (total == null && collected > 0) {
                drawCircle(color.copy(alpha = 0.30f), radius = this.size.minDimension / 2 - w / 2)
                drawArc(color, 0f, 360f, false, at, arc, style = Stroke(w))
            } else drawArc(track, 0f, 360f, false, at, arc, style = Stroke(w))
            if (sweep > 0f) drawArc(color, -90f, sweep, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(
            label ?: if (total == null) "$collected" else "$collected/$total",
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/**
 * My book's tiles, three to a row; each opens its kind. On a tablet (#151) [onOpen] shows it beside My book or in the
 * sheet instead of as a page, and the [selected] one is highlighted.
 */
@Composable
fun KindTiles(kinds: List<BookKinds.Kind>, nav: NavHostController, selected: String? = null, onOpen: ((String) -> Unit)? = null) {
    val ja = isJapanese()
    // 16 dp at the sides, the same as "Your collections" above, so the tiles' edges line up with the text (#298)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val perRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 2 else 3
        kinds.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val isSelected = k.key == selected
                    // My book's rings tip points at the first ring (#315)
                    val first = k === kinds.first()
                    Surface(
                        Modifier.weight(1f).tapShape { if (onOpen != null) onOpen(k.key) else nav.openKind(k.key) }
                            .then(if (isSelected) Modifier.semantics { this.selected = true } else Modifier),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp,
                    ) {
                        Column(Modifier.padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ProgressRing(k.collected, k.total, kindColor(k), 56.dp, if (first) Modifier.tipAnchor(TipId.BOOK) else Modifier)
                            Spacer(Modifier.height(6.dp))
                            Text(kindTitle(k), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(kindSub(k), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            // Why the total is lower than the list: places marked "No stamp here" (#156)
                            if (k.noStamp > 0) Text(
                                androidx.compose.ui.res.pluralStringResource(io.github.thisisartman.collectibles.R.plurals.no_stamp_count, k.noStamp, k.noStamp),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun kindColor(k: BookKinds.Kind): Color =
    if (k.type == ItemType.CUSTOM) LocalCustomTypes.current[k.customTypeId.orEmpty()]?.let { Color(it.color) } ?: LocalTypeColors.current.of(k.type)
    else LocalTypeColors.current.of(k.type)

@Composable
private fun kindSub(k: BookKinds.Kind): String = when {
    k.type == ItemType.CUSTOM -> stringResource(R.string.kind_your_own)
    k.type == ItemType.EKI_STAMP -> pluralStringResource(R.plurals.kind_lines, k.groups, k.groups)
    else -> pluralStringResource(R.plurals.kind_prefectures, k.groups, k.groups)
}

/** One kind: its map, its collections as rings, its recent finds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KindScreen(
    vm: MainViewModel, key: String, nav: NavHostController, onBack: (() -> Unit)?, inSheet: Boolean = false,
    open: (BookPage) -> Unit = { nav.openBookPage(it) },
) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val customTypes = LocalCustomTypes.current
    val lineOf = remember(lineStations) { val m = lineStations.groupBy({ it.itemId }, { it.lineId }); { id: String -> m[id].orEmpty().toSet() } }
    val kind = remember(rows, lineStations) { BookKinds.kinds(rows, lineOf).firstOrNull { it.key == key } }
    val groups = remember(rows, lineStations) { BookKinds.groups(key, rows, lineOf, vm::distanceTo) }
    val mine = remember(rows) { BookKinds.rowsOf(key, rows).filter { it.collected } }
    val pins = remember(mine) { mine.mapNotNull { it.toPin() } }
    // A Place shows its place's picture, as on Nearby and its page (#293)
    val pictures = remember(rows) { Places.pictures(rows) }
    val recent = remember(mine, pictures) { mine.sortedByDescending { it.lastAt ?: 0L }.take(20).map { Places.asPlace(it, pictures) } }
    val color = kind?.let { kindColor(it) } ?: LocalTypeColors.current.of(ItemType.CUSTOM)
    // A group's page lists categories with nothing in them yet (2026-12-22): the name still shows, and a line says so
    val builtIn = runCatching { ItemType.valueOf(key) }.getOrNull()
    val title = kind?.let { kindTitle(it) }
        ?: if (key.startsWith("custom:")) customTypes[key.removePrefix("custom:")]?.name ?: stringResource(R.string.type_custom)
        else builtIn?.let { stringResource(kindPlural(it)) }.orEmpty()

    // In a tablet's sheet (#151): a compact title row, with a back arrow only upright (sideways My book is beside it)
    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        if (inSheet) WideSheetTitle(title, onBack)
        else TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(title) },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (groups.all { it.rows.isEmpty() }) Text(
            stringResource(R.string.filter_empty_have),
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else LazyColumn(Modifier.weight(1f, fill = !inSheet), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (pins.isNotEmpty()) item(key = "map") {
                Surface(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(170.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    MeguriMap(
                        pins, null, Modifier.fillMaxSize(), interactive = false,
                        onPinTap = { open(BookPage.Item(it)) }, onMapTap = { nav.openMap(MapSection.COLLECTED, kind = key) }, memoryKey = null, inCard = true,
                    )
                }
            }
            item(key = "groups") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { g ->
                                Surface(
                                    Modifier.weight(1f).tapShape {
                                        open(if (g.key.startsWith("l:")) BookPage.Line(g.lineId.orEmpty()) else BookPage.Group(key, g.key))
                                    },
                                    shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp,
                                ) {
                                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        ProgressRing(g.collected, g.total, color, 64.dp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(groupTitle(g, kind, lines, ja, customTypes), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        nextIn(g, vm)?.let { next ->
                                            Text(stringResource(R.string.kind_next, next.item.tileLabel(ja)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) item(key = "recent") {
                SectionTitle(stringResource(R.string.profile_recent))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    items(recent, key = { it.item.id }) { r ->
                        Column(Modifier.width(80.dp).tapShape { open(BookPage.Item(r.item.id)) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Mark(r, 52.dp)
                            Text(tileName(r.item.tileLabel(ja)), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The nearest one still to get in a group, when we know where you are. */
private fun nextIn(g: BookKinds.Group, vm: MainViewModel): ItemRow? =
    g.rows.filter { !it.collected }.mapNotNull { r -> vm.distanceTo(r)?.let { r to it } }.minByOrNull { it.second }?.first

@Composable
private fun groupTitle(
    g: BookKinds.Group, kind: BookKinds.Kind?, lines: List<io.github.thisisartman.collectibles.data.Line>, ja: Boolean,
    customTypes: Map<String, io.github.thisisartman.collectibles.data.CollectionType>,
): String = when {
    g.key.startsWith("l:") -> g.lineId?.let { id -> lines.firstOrNull { it.id == id }?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } }
        ?: stringResource(R.string.book_other_stations)
    kind?.type == ItemType.CUSTOM -> kindTitle(kind)
    else -> g.prefecture?.let { prefectureName(it, ja) } ?: stringResource(R.string.book_no_prefecture)
}

/** The full list for one prefecture of a kind (or one of your own collections). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupScreen(
    vm: MainViewModel, kindKey: String, groupKey: String, nav: NavHostController, onBack: (() -> Unit)?,
    inSheet: Boolean = false, open: (BookPage) -> Unit = { nav.openBookPage(it) },
) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val customTypes = LocalCustomTypes.current
    val lineOf = remember(lineStations) { val m = lineStations.groupBy({ it.itemId }, { it.lineId }); { id: String -> m[id].orEmpty().toSet() } }
    val kind = remember(rows, lineStations) { BookKinds.kinds(rows, lineOf).firstOrNull { it.key == kindKey } }
    val group = remember(rows, lineStations) { BookKinds.groups(kindKey, rows, lineOf).firstOrNull { it.key == groupKey } }
    // Category first, then the group, as Rapid check's deck says it ("Manhole cards · Niigata"; review Co1, #324)
    val title = group?.let { (kind?.takeIf { it.type != ItemType.CUSTOM }?.let { kindTitle(it) + sep() } ?: "") + groupTitle(it, kind, lines, ja, customTypes) } ?: ""
    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        // In My book's tablet sheet (#301): the sheet's compact title row
        if (inSheet) WideSheetTitle(title, onBack)
        else TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        // One choice of two, Collected or All, Collected first (owner, #301): this is My book, so what you have shows
        // first and All adds what is still to get. Two filters that could both be on (2026-11-08) defeated the point
        var collectedOnly by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
        CollectedFilter(collectedOnly, { collectedOnly = it }, Modifier.padding(horizontal = 16.dp))
        val quickCollect = rememberQuickCollect(vm)
        val pictures = remember(rows) { Places.pictures(rows) }
        val list = group?.rows.orEmpty()
            .filter { r -> r.collected || !collectedOnly }
            .sortedWith(compareBy<ItemRow> { it.item.code ?: it.item.displayName(ja) })
        if (list.isEmpty() && group?.rows.orEmpty().isNotEmpty()) Text(
            stringResource(R.string.filter_empty_have),
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(88.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp),
            modifier = Modifier.weight(1f, fill = !inSheet),
        ) {
            items(list.size, key = { list[it].item.id }) { i ->
                // A Place shows its place's picture, as on Nearby and its page (#293)
                val r = Places.asPlace(list[i], pictures)
                // Press and hold for Collect, as on Nearby (#227)
                RoundTile(r, 64.dp, r.item.shortName(ja), if (r.noneHere) null else distanceText(vm.distanceTo(r)), onOpen = { open(BookPage.Item(r.item.id)) }, onCollect = quickCollect)
            }
        }
    }
}

/** Collected | All on a category's collection page (#301): one choice, Collected first and chosen at the start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectedFilter(collectedOnly: Boolean, onPick: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val labels = listOf(R.string.filter_have, R.string.filter_all)
    SingleChoiceSegmentedButtonRow(modifier) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(
                selected = collectedOnly == (i == 0),
                onClick = { onPick(i == 0) },
                shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}
