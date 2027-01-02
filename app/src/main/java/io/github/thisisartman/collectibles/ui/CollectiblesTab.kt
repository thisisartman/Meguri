package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemRow

/**
 * The place's collectibles tab (item pages, Task 5.6; Round 4 and Round 5 drawings): the kinds there as filters with
 * their counts, then one grid of everything to collect at the place. Pure rules here; the grid's squares are the
 * station squares ([stationSquares], [StationTiles]) for every place.
 */

/** Everything collectable at the place, in the order the page counts it ([pageThings]: a station's as [Places.stationThings]). */
fun collectibleGrid(place: Place): List<ItemRow> = pageThings(PageOf.APlace(place))

/** The grid with one kind picked ([kindKey]), or all of it with none. The place itself has no filter of its own, so a filter hides it. */
fun filtered(grid: List<ItemRow>, kind: String?): List<ItemRow> = if (kind == null) grid else grid.filter { kindKey(it) == kind }

/** The filters: the box's circles ([typeMarks]), with the same counts. */
fun gridFilters(p: PageOf): List<TypeMark> = typeMarks(p).filter { !it.placeKind }

/** A filter row shows when there is something to filter by. */
fun showsFilterRow(p: PageOf): Boolean = gridFilters(p).isNotEmpty()

/** What the line beside the filters says: "All 4 shown", or the one kind shown and how many, with a cross to clear it. */
sealed interface FilterText {
    data class All(val n: Int) : FilterText
    data class OneKind(val n: Int, val key: String) : FilterText
}

data class FilterLine(val text: FilterText, val clearable: Boolean)

fun filterLine(grid: List<ItemRow>, kind: String?): FilterLine =
    if (kind == null) FilterLine(FilterText.All(grid.size), clearable = false)
    else FilterLine(FilterText.OneKind(filtered(grid, kind).size, kind), clearable = true)

/**
 * The filter row: each kind's icon with its counts (the box's type mark); with none picked all in colour and "All 4
 * shown"; with one picked that icon ringed, the others faint, the line naming what is shown and a round cross to clear.
 */
@Composable
fun FilterRow(filters: List<TypeMark>, grid: List<ItemRow>, picked: String?, onPick: (String?) -> Unit) {
    val line = filterLine(grid, picked)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        filters.forEach { m ->
            val on = m.key == picked
            val name = m.sample?.let { kindName(it.item) }.orEmpty()
            val label = stringResource(R.string.filter_only, name)
            Box(
                Modifier.size(48.dp).alpha(if (picked == null || on) 1f else 0.4f)
                    .tapShape(CircleShape, onClickLabel = label) { onPick(if (on) null else m.key) },
                contentAlignment = Alignment.Center,
            ) {
                Box(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp) else Modifier.padding(5.dp)) {
                    TypeMarkIcon(m)
                }
            }
        }
        val text = when (val t = line.text) {
            is FilterText.All -> stringResource(R.string.filter_all_shown, t.n)
            is FilterText.OneKind -> stringResource(R.string.filter_one, t.n, filters.firstOrNull { it.key == t.key }?.sample?.let { kindName(it.item) }.orEmpty())
        }
        Text(text, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (line.clearable) FilledTonalIconButton(onClick = { onPick(null) }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.filter_clear)) }
    }
}
