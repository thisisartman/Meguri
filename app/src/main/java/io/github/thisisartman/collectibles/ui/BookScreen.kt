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
fun BookScreen(vm: MainViewModel, nav: NavHostController, snackbar: SnackbarHostState) {
    val wide = rememberWideLayout()
    if (wide == null) BookHome(vm, nav)
    else WideBook(wide, vm, nav)
}

/**
 * My book on a tablet (#151, owner 2026-11-30): sideways, My book on the left and the chosen category beside it (the
 * first one until you pick); upright, My book in a sheet over the map of where you collected, a category opening in
 * the same sheet with a back arrow. The choice is kept when the tablet turns.
 */
@Composable
private fun WideBook(wide: Wide, vm: MainViewModel, nav: NavHostController) {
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
                vm, nav, inSheet = true,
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
 * My book's own page: totals, My Map and Timeline, categories. [inSheet]: in a tablet's sheet, as tall as its content
 * (upright); [onOpen] there opens a group or the Timeline beside it or in the sheet, and [chosen] is highlighted.
 */
/** Something to point out at the top of My book, above the summary; nothing when null (place names, owner 2026-12-02). */
val LocalBookNotice = androidx.compose.runtime.staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
private fun BookHome(
    vm: MainViewModel, nav: NavHostController,
    inSheet: Boolean = false, chosen: BookPage? = null, onOpen: ((BookPage) -> Unit)? = null,
) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val open: (BookPage) -> Unit = { page -> if (onOpen != null) onOpen(page) else nav.openBookPage(page) }

    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        // The first open of My book (#224): the rings, pointing at the first one; then, once that is closed, that a
        // hold on My book opens Settings, pointing at My book in the bar or on the island (#315: both pointed at the title)
        TipHost(TipId.BOOK, listOf(TipLine(androidx.compose.material.icons.Icons.Outlined.DonutLarge, null, stringResource(R.string.tip_book_rings))))
        TipHost(
            TipId.BOOK_HOLD, listOf(TipLine(androidx.compose.material.icons.Icons.Filled.TouchApp, null, stringResource(R.string.tip_book_hold))),
            enabled = TipId.BOOK in Tips.log(context).seen,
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
                // The same top-right menu as Nearby: Settings and Logs
                MenuButton(nav)
            }
        }
        val notice = LocalBookNotice.current
        // No floating button any more (Log is in the bottom bar), so the list only needs a little room at the end
        LazyColumn(Modifier.weight(1f, fill = !inSheet), contentPadding = PaddingValues(bottom = 16.dp)) {
            // What used to be the profile page (owner, 2026-11-08: one page, called My book)
            notice?.let { n -> item(key = "notice") { n() } }
            // The totals, then My Map and Timeline side by side (0.8.5, owner 2026-12-30); on a tablet the Timeline
            // opens beside My book, as its row did (#301)
            item(key = "summary") {
                BookSummary(vm, nav, timelineSelected = chosen == BookPage.Timeline, onTimeline = { open(BookPage.Timeline) })
            }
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
                    ShelfTiles(shelves, selected = chosen, onOpen = open)
                }
                Spacer(Modifier.height(8.dp))
                // Unclassified finds (owner, 2026-12-22): finds waiting for a line or a link, a quiet row with its
                // count in place of questions at start; gone when there are none
                val unclassified by vm.unclassifiedCount.collectAsStateWithLifecycle()
                if (unclassified > 0) androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.book_unclassified)) },
                    leadingContent = { Icon(androidx.compose.material.icons.Icons.Outlined.Inbox, contentDescription = null) },
                    trailingContent = { Text(unclassified.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) },
                    colors = if (chosen == BookPage.Unclassified) androidx.compose.material3.ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    else androidx.compose.material3.ListItemDefaults.colors(),
                    modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(16.dp)).clickable { open(BookPage.Unclassified) },
                )
            }
            // No region yet: that is the next step (ergonomics review, finding 10)
            if (rows.isEmpty()) {
                item { BookEmpty(stringResource(R.string.book_no_regions), stringResource(R.string.book_get_region)) { MoreStart.regions(); nav.openMore() } }
            }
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
