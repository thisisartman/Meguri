package io.github.thisisartman.collectibles.ui

import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import kotlinx.coroutines.launch

@Composable
fun BookScreen(vm: MainViewModel, nav: NavHostController, snackbar: SnackbarHostState, onMarkingChange: (Boolean) -> Unit = {}) {
    val wide = rememberWideLayout()
    if (wide == null) BookHome(vm, nav, snackbar, onMarkingChange)
    else WideBook(wide, vm, nav, snackbar, onMarkingChange)
}

/**
 * My book on a tablet (#151, owner 2026-11-30): sideways, My book on the left and the chosen category beside it (the
 * first one until you pick); upright, My book in a sheet over the map of where you collected, a category opening in
 * the same sheet with a back arrow. The choice is kept when the tablet turns.
 */
@Composable
private fun WideBook(wide: Wide, vm: MainViewModel, nav: NavHostController, snackbar: SnackbarHostState, onMarkingChange: (Boolean) -> Unit) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val customTypes = LocalCustomTypes.current
    val keys = remember(rows, lineStations, customTypes) {
        val m = lineStations.groupBy({ it.itemId }, { it.lineId })
        BookKinds.kinds(rows, { m[it].orEmpty().toSet() }, { customTypes[it]?.createdAt ?: Long.MAX_VALUE }).map { it.key }
    }
    // Everything opened inside My book stays in its sheet (#301): the pages open, kept when the tablet turns. One pane at a
    // time upright and in one-handed mode (#306), as the category was before
    var saved by rememberSaveable { mutableStateOf("") }
    // My book lists its groups (2026-12-22): sideways the first group shows beside it until one is chosen
    val shelfKeys = remember(rows.isEmpty()) { if (rows.isEmpty()) emptyList() else io.github.thisisartman.collectibles.data.CollectibleGroup.ORDER.map { BookShelves.keyOf(it) } }
    val stack = BookPages.shown(BookPages.decode(saved), keys, wide.singlePane, shelfKeys)
    fun set(pages: List<BookPage>) { saved = BookPages.encode(pages) }
    val back = BookPages.back(stack, wide.singlePane)
    // Back: one level at a time; sideways the list is beside the first page, so from there Back leaves My book
    androidx.activity.compose.BackHandler(enabled = back != null) { back?.let { set(it) } }
    val open: (BookPage) -> Unit = { set(BookPages.push(stack, it)) }
    WidePanes(
        // Over the app's one map (#309), which App shows where you collected, its pins open here
        wide, pageOpen = stack.isNotEmpty(),
        list = {
            BookHome(
                vm, nav, snackbar, onMarkingChange, inSheet = true,
                chosen = if (wide.singlePane) null else stack.firstOrNull(), onOpen = { set(BookPages.choose(it)) },
            )
        },
        page = {
            stack.lastOrNull()?.let { page ->
                val onBack = back?.let { b -> { set(b) } }
                androidx.compose.runtime.key(BookPages.encode(stack)) {
                    when (page) {
                        is BookPage.Shelf -> ShelfScreen(vm, page.key, nav, onBack = onBack, inSheet = true, open = open)
                        is BookPage.Kind -> KindScreen(vm, page.key, nav, onBack = onBack, inSheet = true, open = open)
                        is BookPage.Group -> GroupScreen(vm, page.kind, page.group, nav, onBack = onBack, inSheet = true, open = open)
                        is BookPage.Line -> LineScreen(vm, page.id, nav, onBack = onBack, inSheet = true, open = open)
                        is BookPage.Timeline -> TimelineScreen(vm, nav, onBack = onBack, inSheet = true, open = open)
                        is BookPage.Unclassified -> UnclassifiedScreen(vm, onBack = onBack, inSheet = true)
                        is BookPage.Item -> ItemPageScreen(
                            vm, page.id, itemPage = true, openArg = null, onBack = onBack ?: {}, inSheet = true,
                            onOpenItem = { open(BookPage.Item(it)) }, onShowOnMap = { r -> nav.showOnMap(r.item.id) },
                            // A line label opens the line's page in the same sheet, so Back returns here
                            onOpenLine = { l -> open(BookPage.Line(l)) },
                        )
                    }
                }
            }
        },
    )
}

/**
 * My book's own page: totals, categories, Rapid check, Timeline. [inSheet]: in a tablet's sheet, as tall as its content
 * (upright); [onOpen] there opens a category or the Timeline beside it or in the sheet, and [chosen] is highlighted.
 */
/** Something to point out at the top of My book, above the summary; nothing when null (place names, owner 2026-12-02). */
val LocalBookNotice = androidx.compose.runtime.staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
private fun BookHome(
    vm: MainViewModel, nav: NavHostController, snackbar: SnackbarHostState, onMarkingChange: (Boolean) -> Unit,
    inSheet: Boolean = false, chosen: BookPage? = null, onOpen: ((BookPage) -> Unit)? = null,
) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val summaries by vm.summaries.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    var marking by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(marking) { onMarkingChange(marking) }
    DisposableEffect(Unit) { onDispose { onMarkingChange(false) } }

    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        // The first open of My book (#224): the rings, pointing at the first one; then, once that is closed, that a
        // hold on My book opens Settings, pointing at My book in the bar or on the island (#315: both pointed at the title)
        TipHost(TipId.BOOK, listOf(TipLine(androidx.compose.material.icons.Icons.Outlined.DonutLarge, null, stringResource(R.string.tip_book_rings))), enabled = !marking)
        TipHost(
            TipId.BOOK_HOLD, listOf(TipLine(androidx.compose.material.icons.Icons.Filled.TouchApp, null, stringResource(R.string.tip_book_hold))),
            enabled = !marking && TipId.BOOK in Tips.log(context).seen,
        )
        // The title never wraps; the action takes what is left and wraps instead (large text)
        Row(
            // In a tablet sheet: the same title size and row height as the page beside it and as Settings, so the two
            // titles line up (layout pass, 2026-12-01)
            Modifier.fillMaxWidth().then(if (inSheet) Modifier.heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp) else Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.book_title), style = if (inSheet) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium, maxLines = 1, softWrap = false)
            Spacer(Modifier.width(8.dp))
            // The actions sit together at the end, like a top app bar's, not floating mid-row (#298)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                // Rapid check moved into "Your collections" (#301); the header keeps only Cancel while marking
                // 48 dp tall like every other control (it measured 32 dp in the 2026-11-06 Poco review)
                if (marking) TextButton(onClick = { marking = false; selected = emptySet() }, modifier = Modifier.weight(1f, fill = false).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancel), textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // The same top-right menu as Nearby: Settings and Logs
                if (!marking) MenuButton(nav)
            }
        }
        // Sections fold on a tap, so a long book stays easy to get around (overnight review round 8)
        var folded by remember { mutableStateOf(setOf<String>()) }
        fun isOpen(key: String) = marking || key !in folded
        fun toggle(key: String) { folded = if (key in folded) folded - key else folded + key }
        val customTypes = LocalCustomTypes.current
        val customLabel = stringResource(R.string.type_custom)
        val notice = LocalBookNotice.current
        // Grouped and sorted once per change of the list, not again on every tap while marking (#269 P5)
        val manholeGroups = remember(rows) { rows.filter { it.item.type == ItemType.MANHOLE_CARD }.groupBy { it.item.prefecture.orEmpty() }.toSortedMap() }
        val openEnded = remember(rows, ja) {
            listOf(ItemType.GOSHUIN, ItemType.DAM_CARD, ItemType.PLACE_CARD, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.FERRY_STAMP).associateWith { kind ->
                rows.filter { it.item.type == kind }
                    .sortedWith(compareByDescending<io.github.thisisartman.collectibles.data.ItemRow> { it.lastAt ?: 0L }.thenBy { it.item.displayName(ja) })
            }
        }
        val customGroups = remember(rows, customTypes) {
            rows.filter { it.item.type == ItemType.CUSTOM }.groupBy { it.item.customTypeId.orEmpty() }
                .toSortedMap(compareBy { customTypes[it]?.createdAt ?: Long.MAX_VALUE })
                .mapValues { (_, l) -> l.sortedByDescending { it.lastAt ?: 0L } }
        }
        // No floating button any more (Log is in the bottom bar), so the list only needs a little room at the end
        LazyColumn(Modifier.weight(1f, fill = !inSheet), contentPadding = PaddingValues(bottom = 16.dp)) {
            // What used to be the profile page (owner, 2026-11-08: one page, called My book)
            if (!marking) {
                notice?.let { n -> item(key = "notice") { n() } }
                item(key = "summary") { BookSummary(vm, nav) }
                // Regions loaded, nothing collected yet: Nearby is the next step (ergonomics review, finding 10)
                if (rows.isNotEmpty() && rows.none { it.collected }) item(key = "nothing-yet") {
                    BookEmpty(stringResource(R.string.book_nothing_yet), stringResource(R.string.book_open_nearby)) { nav.openTab("nearby") }
                }
                // B1 (owner, 2026-11-08): one tile per kind; each kind's collections and finds are a tap away
                item(key = "kinds") {
                    // Folded into their groups (owner, 2026-12-22, mockup 07): Stamps, Cards, Digital and Your own, one tile
                    // each, opening the group's own page; Spots are the first row of Your own
                    val shelves = rememberShelves(vm)
                    if (rows.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.book_your_collections))
                        ShelfTiles(
                            shelves, selected = chosen,
                            onOpen = { page -> if (onOpen != null) onOpen(page) else nav.openBookPage(page) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    // Rapid check (#301, was "Collection check" in the header): part of Your collections. Only catalogue
                    // items still to get can be ticked; things added by hand already have their find
                    if (rows.any { !it.collected && it.item.origin != io.github.thisisartman.collectibles.data.Origin.USER }) BookRow(
                        stringResource(R.string.book_mark_owned), { Icon(Icons.Filled.DoneAll, contentDescription = null) }, selected = false,
                    ) { nav.navigate("check") }
                    // Timeline (M6): every find by day; on a tablet it opens beside My book (#301)
                    BookRow(
                        stringResource(R.string.timeline_title), { Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_history), contentDescription = null) },
                        selected = chosen == BookPage.Timeline,
                    ) { if (onOpen != null) onOpen(BookPage.Timeline) else nav.openBookPage(BookPage.Timeline) }
                    // Unclassified finds (owner, 2026-12-22): finds waiting for a line or a link, a quiet row with its
                    // count in place of questions at start; gone when there are none
                    val unclassified by vm.unclassifiedCount.collectAsStateWithLifecycle()
                    if (unclassified > 0) androidx.compose.material3.ListItem(
                        headlineContent = { Text(stringResource(R.string.book_unclassified)) },
                        leadingContent = { Icon(androidx.compose.material.icons.Icons.Outlined.Inbox, contentDescription = null) },
                        trailingContent = { Text(unclassified.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) },
                        colors = if (chosen == BookPage.Unclassified) androidx.compose.material3.ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        else androidx.compose.material3.ListItemDefaults.colors(),
                        modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(16.dp))
                            .clickable { if (onOpen != null) onOpen(BookPage.Unclassified) else nav.openBookPage(BookPage.Unclassified) },
                    )
                }
            }
            // The long list is only for marking what you already have
            if (marking) {
            // Manhole cards by prefecture
            manholeGroups.forEach { (pref, list) ->
                val key = "h:m:$pref"
                val got = list.count { it.collected }
                stickyHeader(key = key) {
                    GroupHeader(
                        ItemType.MANHOLE_CARD, stringResource(R.string.type_manhole_plural) + sep() + pref.ifEmpty { stringResource(R.string.book_no_prefecture) }.let { prefectureName(it, ja) },
                        "$got / ${list.size}", complete = got == list.size, open = isOpen(key), onToggle = if (marking) null else ({ toggle(key) }),
                    )
                }
                if (isOpen(key)) items(list, key = { it.item.id }) { r ->
                    ItemListRow(r, ja, vm.distanceTo(r), marking, r.item.id in selected,
                        onToggle = { selected = if (r.item.id in selected) selected - r.item.id else selected + r.item.id },
                        onOpen = { nav.openItem(r.item.id) })
                }
            }
            // Eki stamps: one row per line (opens the stamp book), then other stations
            val ekiSummaries = summaries.filter { it.type == ItemType.EKI_STAMP }
            if (ekiSummaries.isNotEmpty()) {
                stickyHeader(key = "h:e") { GroupHeader(ItemType.EKI_STAMP, stringResource(R.string.type_eki_plural), null) }
                items(ekiSummaries, key = { "e:" + it.key }) { s ->
                    val name = lines.firstOrNull { it.id == s.lineId }?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa }
                    // The group header already says "Eki stamps"; the card names only the line
                    SummaryCard(s, name ?: s.lineId ?: stringResource(R.string.book_other_stations), onClick = { nav.openLine(s.lineId.orEmpty()) })
                }
            }
            // Goshuin, dam cards, museum stamps (#55): one section each, open-ended (no fixed total)
            listOf(Triple(ItemType.GOSHUIN, R.string.type_goshuin, "h:g"), Triple(ItemType.DAM_CARD, R.string.type_dam_plural, "h:dam"),
                Triple(ItemType.PLACE_CARD, R.string.type_place_card_plural, "h:pcard"),
                Triple(ItemType.MUSEUM_STAMP, R.string.type_museum_plural, "h:mus"), Triple(ItemType.ROADSIDE_STATION, R.string.type_roadside_plural, "h:road"),
                Triple(ItemType.FERRY_STAMP, R.string.type_ferry_plural, "h:ferry")).forEach { (kind, label, hk) ->
            val goshuin = openEnded[kind].orEmpty()
            if (goshuin.isNotEmpty()) {
                stickyHeader(key = hk) {
                    // Dam cards are a known list (MLIT), so they count against it; goshuin and museum stamps are open-ended
                    val got = goshuin.count { it.collected }
                    GroupHeader(kind, stringResource(label), if (kind == ItemType.DAM_CARD) "$got / ${goshuin.size}" else got.toString(),
                        open = isOpen(hk), onToggle = if (marking) null else ({ toggle(hk) }))
                }
                if (isOpen(hk)) items(goshuin, key = { it.item.id }) { r ->
                    ItemListRow(r, ja, vm.distanceTo(r), marking, r.item.id in selected,
                        onToggle = { selected = if (r.item.id in selected) selected - r.item.id else selected + r.item.id },
                        onOpen = { nav.openItem(r.item.id) })
                }
            }
            }
            // Your own collections (#64), one section each, newest collections last
            customGroups.forEach { (typeId, list) ->
                    val key = "h:c:$typeId"
                    val got = list.count { it.collected }
                    stickyHeader(key = key) {
                        GroupHeader(ItemType.CUSTOM, customTypes[typeId]?.name ?: customLabel, "$got / ${list.size}",
                            complete = got == list.size, open = isOpen(key), onToggle = if (marking) null else ({ toggle(key) }))
                    }
                    if (isOpen(key)) items(list, key = { it.item.id }) { r ->
                        ItemListRow(r, ja, vm.distanceTo(r), marking, r.item.id in selected,
                            onToggle = { selected = if (r.item.id in selected) selected - r.item.id else selected + r.item.id },
                            onOpen = { nav.openItem(r.item.id) })
                    }
                }
            }
            // No region yet: that is the next step (ergonomics review, finding 10)
            if (rows.isEmpty()) {
                item { BookEmpty(stringResource(R.string.book_no_regions), stringResource(R.string.book_get_region)) { MoreStart.regions(); nav.openMore() } }
            }
        }
        if (marking) {
            Button(
                onClick = {
                    val ids = selected
                    // Collected today, with no place (#194: every find has a date)
                    vm.markOn(ids, System.currentTimeMillis()) { made -> scope.launch { snackbar.showSnackbar(context.getString(R.string.book_marked, made.size)) } }
                    marking = false
                    selected = emptySet()
                },
                enabled = selected.isNotEmpty(),
                // The + button is hidden while marking, so this can take the full width
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            ) {
                Text(if (selected.isEmpty()) stringResource(R.string.book_mark_choose) else stringResource(R.string.book_mark_done, selected.size))
            }
        }
    }
}

/** A row in My book's "Your collections": Rapid check and Timeline. [selected]: the page shown beside My book on a tablet. */
@Composable
private fun BookRow(title: String, icon: @Composable () -> Unit, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.ListItem(
        headlineContent = { Text(title) },
        leadingContent = icon,
        colors = if (selected) androidx.compose.material3.ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        else androidx.compose.material3.ListItemDefaults.colors(),
        modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier),
    )
}

@Composable
fun GroupHeader(
    type: ItemType, title: String, count: String?,
    complete: Boolean = false, open: Boolean = true, onToggle: (() -> Unit)? = null,
) {
    // Pinned while its rows scroll, so it needs the page colour behind it
    val tap = if (onToggle != null) Modifier.tapShape(onClick = onToggle).heightIn(min = 48.dp) else Modifier
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).then(tap).padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeDot(type)
        Spacer(Modifier.width(6.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (count != null) CountText(count, complete, MaterialTheme.typography.titleSmall)
        if (onToggle != null) {
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(if (open) R.string.book_fold else R.string.book_unfold),
                modifier = Modifier.padding(start = 4.dp),
            )
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** A count such as "2 / 2", with a check in front when the collection is complete. */
@Composable
fun CountText(text: String, complete: Boolean, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (complete) {
            Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.complete), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = style.copy(fontFeatureSettings = "tnum"), color = color)
    }
}

@Composable
fun ItemListRow(
    r: ItemRow, ja: Boolean, meters: Double?, marking: Boolean, checked: Boolean,
    onToggle: () -> Unit, onOpen: () -> Unit,
) {
    val canMark = marking && !r.collected
    val rowAction = if (canMark) {
        Modifier.tapShape().toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
    } else {
        Modifier.tapShape(onClick = onOpen)
    }
    val state = stringResource(if (r.collected) R.string.state_collected else R.string.state_to_get)
    Row(
        Modifier.fillMaxWidth().then(rowAction).collectedState(state).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The row handles the tap; the box only shows the state
        if (marking) Checkbox(checked = checked || r.collected, onCheckedChange = null, enabled = canMark, modifier = Modifier.padding(end = 12.dp))
        Mark(r, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.item.displayName(ja), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                r.item.code,
                distanceText(meters),
                if (r.collected) r.lastAt?.let { dateText(it) } else null,
            ).joinToString(sep())
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Round 5, B2: the book is for looking; logging happens on Nearby, the item page and +
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineScreen(
    vm: MainViewModel, lineId: String, nav: NavHostController, onBack: (() -> Unit)?,
    inSheet: Boolean = false, open: (BookPage) -> Unit = { nav.openBookPage(it) },
) {
    val ja = isJapanese()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val ls by vm.lineStations.collectAsStateWithLifecycle()
    val line = lines.firstOrNull { it.id == lineId }
    val byId = rows.associateBy { it.item.id }
    val stations: List<ItemRow> = if (lineId.isEmpty()) {
        val onLine = ls.map { it.itemId }.toSet()
        rows.filter { it.item.type == ItemType.EKI_STAMP && it.item.id !in onLine }.sortedBy { it.item.nameJa }
    } else {
        ls.filter { it.lineId == lineId }.sortedBy { it.seq }.mapNotNull { byId[it.itemId] }
    }
    val title = line?.let { if (ja) it.nameJa else it.nameRomaji ?: it.nameJa } ?: stringResource(R.string.book_other_stations)
    // Round 5, E2: how far each station still to get is, and which one is nearest
    val dist = stations.associate { it.item.id to vm.distanceTo(it) }
    val nearest = stations.filter { !it.collected && dist[it.item.id] != null }.minByOrNull { dist[it.item.id]!! }

    // The count and the nearest station, under the title in both the top bar and a tablet sheet's title row
    val sub: @Composable () -> Unit = {
                    Text(
                        stringResource(R.string.type_eki_plural) + sep() +
                            stations.filter { !it.noneHere }.let { s -> stringResource(R.string.count, s.count { it.collected }, s.size) } +
                            stations.count { it.noneHere }.takeIf { it > 0 }?.let { n -> sep() + pluralStringResource(R.plurals.no_stamp_count, n, n) }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    nearest?.let { n ->
                        Text(
                            stringResource(R.string.line_nearest, n.item.displayName(ja).removeSuffix("駅").removeSuffix(" Station"), distanceText(dist[n.item.id]).orEmpty()),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
    }
    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        // In My book's tablet sheet (#301): the sheet's compact title row, the count and nearest station under it
        if (inSheet) {
            WideSheetTitle(title, onBack)
            Column(Modifier.padding(start = if (onBack != null) 56.dp else 16.dp, end = 16.dp)) { sub() }
        } else TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = {
                Column {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    sub()
                }
            },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
        )
        LazyVerticalGrid(
            // Two columns with large text, so station names wrap between words, not inside them
            columns = GridCells.Fixed(if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 2 else 3),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = if (inSheet) Modifier.weight(1f, fill = false) else Modifier.fillMaxSize(),
        ) {
            items(stations, key = { it.item.id }) { r ->
                val state = stringResource(if (r.collected) R.string.state_collected else R.string.state_to_get)
                // The whole cell wide, so the marks line up in columns whatever the names' lengths (#298)
                Column(Modifier.fillMaxWidth().tapShape { open(BookPage.Item(r.item.id)) }.collectedState(state), horizontalAlignment = Alignment.CenterHorizontally) {
                    val isNearest = r.item.id == nearest?.item?.id
                    Box(contentAlignment = Alignment.Center) {
                        Mark(r, 72.dp)
                        if (isNearest) Box(
                            Modifier.size(80.dp).border(2.5.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        r.item.displayName(ja).removeSuffix("駅").removeSuffix(" Station"),
                        style = MaterialTheme.typography.bodySmall.copy(hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
                        fontWeight = if (isNearest) FontWeight.Bold else null,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (r.collected) {
                        Text(r.lastAt?.let { dateText(it) }.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    } else {
                        distanceText(dist[r.item.id])?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** What My book says when there is nothing in it yet, with the button for the next step. */
@Composable
private fun BookEmpty(text: String, action: String, onAction: () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.OutlinedButton(
            onClick = onAction, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
        ) { Text(action) }
    }
}
