package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.CollectibleGroups
import io.github.thisisartman.collectibles.data.ItemType

/** The groups as My Book counts them now: from the rows, the line data and your own categories. */
@Composable
fun rememberShelves(vm: MainViewModel): List<BookShelves.Shelf> {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val lineStations by vm.lineStations.collectAsStateWithLifecycle()
    val customTypes = LocalCustomTypes.current
    return remember(rows, lineStations, customTypes) {
        val m = lineStations.groupBy({ it.itemId }, { it.lineId })
        val kinds = BookKinds.kinds(rows, { m[it].orEmpty().toSet() }, { customTypes[it]?.createdAt ?: Long.MAX_VALUE })
        val own = customTypes.values.filter { it.parentType == null }.sortedBy { it.createdAt }.map { it.id to CollectibleGroups.of(it) }
        BookShelves.shelves(kinds, own)
    }
}

@androidx.annotation.DrawableRes
fun groupIcon(g: CollectibleGroup): Int = when (g) {
    CollectibleGroup.STAMPS -> R.drawable.ic_type_stamp
    CollectibleGroup.CARDS -> R.drawable.ic_type_card
    CollectibleGroup.OWN -> R.drawable.ic_collect
}

/** "8 of 311", "6 collected" or "None yet" ([BookShelves.count]). */
@Composable
fun shelfCount(collected: Int, total: Int?): String = when (BookShelves.count(collected, total)) {
    BookShelves.Count.OF -> stringResource(R.string.book_n_of, collected, total ?: 0)
    BookShelves.Count.COLLECTED -> stringResource(R.string.book_n_collected, collected)
    BookShelves.Count.NONE -> stringResource(R.string.book_none_yet)
}

/**
 * My Book's groups (owner, 2026-12-22, mockup 07): one tile each, two to a row, with a ring, the group's name, what you
 * have of what the lists hold, and how many categories. A tile opens the group's page; Spots are a row inside Your own
 * (owner, 2026-12-22). On a tablet [onOpen] opens a page beside My Book and [selected] is lit.
 */
@Composable
fun ShelfTiles(
    shelves: List<BookShelves.Shelf>, selected: BookPage?, onOpen: (BookPage) -> Unit,
) {
    val perRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 1 else 2
    val tiles: List<@Composable (Modifier) -> Unit> = shelves.mapIndexed { i, s ->
        @Composable { m: Modifier ->
            val page = BookPage.Shelf(s.key)
            ShelfTile(
                m, painterResource(groupIcon(s.group)), stringResource(groupLabel(s.group)), s.collected, s.total,
                pluralStringResource(R.plurals.book_categories, s.categories, s.categories),
                selected = selected == page, first = i == 0,
            ) { onOpen(page) }
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ShelfTile(
    modifier: Modifier, icon: androidx.compose.ui.graphics.painter.Painter, title: String, collected: Int, total: Int?,
    categories: String?, selected: Boolean, first: Boolean, onClick: () -> Unit,
) {
    val gold = MaterialTheme.colorScheme.primary
    Surface(
        modifier.tapShape(onClick = onClick).then(if (selected) Modifier.semantics { this.selected = true } else Modifier),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 1.dp,
    ) {
        Box {
            Icon(icon, contentDescription = null, tint = gold, modifier = Modifier.padding(12.dp).size(20.dp).align(Alignment.TopStart))
            Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp, start = 8.dp, end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // My Book's rings tip points at the first ring (#315)
                ProgressRing(collected, total, gold, 60.dp, if (first) Modifier.tipAnchor(TipId.BOOK) else Modifier, label = "$collected")
                Spacer(Modifier.height(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(shelfCount(collected, total), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                if (categories != null) Text(categories, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/**
 * One group's own page (owner, 2026-12-22: "own page I guess"): its categories, each with a ring around its icon and
 * its count, opening the category as My Book's tiles did; then "Add category", in this group. Back returns to My Book.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfScreen(
    vm: MainViewModel, key: String, nav: NavHostController, onBack: (() -> Unit)?, inSheet: Boolean = false,
    open: (BookPage) -> Unit = { nav.openBookPage(it) },
) {
    val group = BookShelves.groupOf(key)
    val shelf = rememberShelves(vm).firstOrNull { it.group == group }
    val customTypes = LocalCustomTypes.current
    val more: MoreViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    var adding by rememberSaveable { mutableStateOf(false) }
    val title = group?.let { stringResource(groupLabel(it)) }.orEmpty()
    val sub: @Composable () -> Unit = {
        shelf?.let { s ->
            Text(
                if (s.total != null) stringResource(R.string.book_group_summary, s.collected, s.total!!) else shelfCount(s.collected, null),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Column(if (inSheet) Modifier else Modifier.fillMaxSize()) {
        if (inSheet) {
            WideSheetTitle(title, onBack)
            Column(Modifier.padding(start = if (onBack != null) 56.dp else 16.dp, end = 16.dp)) { sub() }
        } else TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    group?.let { Icon(painterResource(groupIcon(it)), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 10.dp).size(24.dp)) }
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (!inSheet) Column(Modifier.padding(horizontal = 16.dp)) { sub() }
        LazyColumn(Modifier.weight(1f, fill = !inSheet), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            items(shelf?.rows.orEmpty(), key = { it.key }) { r ->
                val custom = r.customTypeId?.let { customTypes[it] }
                val name = if (r.type == ItemType.CUSTOM) custom?.name ?: stringResource(R.string.type_custom) else stringResource(r.type.pluralLabel())
                val color = if (r.type == ItemType.CUSTOM) custom?.let { Color(it.color) } ?: LocalTypeColors.current.of(ItemType.CUSTOM) else LocalTypeColors.current.of(r.type)
                val icon = if (r.type == ItemType.CUSTOM) customIconRes(custom?.icon.orEmpty()) else typeIcon(r.type)
                Row(
                    Modifier.fillMaxWidth().tapShape { open(BookPage.Kind(r.key)) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RingIcon(r.collected, r.total, color, painterResource(icon), 48.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        // Ekitag and your own collected on the phone carry a small phone mark (owner, 2027-01-02)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (CollectibleGroups.onPhone(r.type, custom)) OnPhoneMark(Modifier.padding(start = 6.dp))
                        }
                        Text(shelfCount(r.collected, r.total), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(start = 80.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            // Every group takes categories of your own, as in Settings › Your Categories (board 15 A)
            if (group != null) item(key = "add") {
                TextButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp).heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.cat_add))
                }
            }
        }
    }
    if (adding && group != null) {
        val names = customTypes.values.filter { it.parentType == null }.map { it.name }.toSet()
        NewCollectionDialog(onDismiss = { adding = false }, existingNames = names) { name, color, icon, hasCost ->
            // Your own is saved as "own", not left empty: an empty group follows the icon (CollectibleGroups.of), and a
            // category added here with a card icon would land in Cards
            more.addCategory(name, color, icon, hasCost, BookShelves.keyOf(group)); adding = false
        }
    }
}

/** The small phone mark beside a category collected on the phone (Ekitag), read out as "Collected on your phone". */
@Composable
fun OnPhoneMark(modifier: Modifier = Modifier) = Icon(
    Icons.Outlined.PhoneIphone, contentDescription = stringResource(R.string.cat_on_phone),
    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.size(18.dp),
)

/** A category's icon inside its progress ring: an arc in its colour over a faint track, filled when open-ended. */
@Composable
private fun RingIcon(collected: Int, total: Int?, color: Color, icon: androidx.compose.ui.graphics.painter.Painter, size: Dp) {
    val track = LocalTypeColors.current.dash.copy(alpha = 0.35f)
    val sweep = if (total == null || total == 0) 0f else 360f * collected.coerceAtMost(total) / total
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 4.dp.toPx()
            val arc = Size(this.size.width - w, this.size.height - w)
            val at = Offset(w / 2, w / 2)
            if (total == null && collected > 0) {
                drawCircle(color.copy(alpha = 0.30f), radius = this.size.minDimension / 2 - w / 2)
                drawArc(color, 0f, 360f, false, at, arc, style = Stroke(w))
            } else drawArc(track, 0f, 360f, false, at, arc, style = Stroke(w))
            if (sweep > 0f) drawArc(color, -90f, sweep, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.5f))
    }
}
