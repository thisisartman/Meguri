package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.CollectibleGroups
import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.isCardKind

/**
 * "Last confirmed" on top of Way there (item pages, Task 5.2; Round 5): what was seen and when. Today only your own
 * visits ([Source.YOUR_VISIT]); other sources are research (Task 9.1), and when one is used the second line names it.
 */
data class LastConfirmed(val what: Int, val day: Long, val source: Source) {
    enum class Source { YOUR_VISIT }
}

/**
 * The latest day you collected [row] ([finds], newest or not), as "Card still handed out" for a card, "Stamp still
 * there" for a stamp, else "Still there". Null before it is collected.
 */
fun lastConfirmed(
    row: ItemRow, finds: List<FindWithPhotos>, group: CollectibleGroup? = CollectibleGroups.of(row.item.type),
    onPhone: Boolean = CollectibleGroups.onPhone(row.item.type, null),
): LastConfirmed? {
    val day = finds.filter { it.find.itemId == row.item.id }.mapNotNull { it.find.acquiredAt ?: it.find.createdAt }.maxOrNull() ?: return null
    val what = when {
        isCardKind(row.item.type, group) -> R.string.way_confirmed_card
        // An Ekitag is in Stamps (2027-01-02) but is no stamp to find: Still there
        row.item.type != ItemType.GOSHUIN && group == CollectibleGroup.STAMPS && !onPhone -> R.string.way_confirmed_stamp
        else -> R.string.way_confirmed_other
    }
    return LastConfirmed(what, day, LastConfirmed.Source.YOUR_VISIT)
}

/**
 * Way there (Task 5.2; Round 5): Last confirmed; the place's name and address, which with the round Maps button open
 * Google Maps at the address; Directions by the place's name ([directionsByName]); on a manhole or dam card the cover's
 * own Directions (kept here until the cover strip, Task 8.1). The mapcode row comes with Task 8.2. On a card the block
 * is "Hand-out place". [meters] is the distance from you; within [HERE_M] Directions is left out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WayThereSection(
    item: Item, confirmed: LastConfirmed?, card: Boolean, meters: Double?, coverMeters: Double?,
) {
    val context = LocalContext.current
    val place = placeLines(item)
    val toPlace = item.lat != null && item.lng != null && (meters == null || meters >= HERE_M)
    val cLat = item.coverLat
    val cLng = item.coverLng
    val toCover = (item.type == ItemType.MANHOLE_CARD || item.type == ItemType.DAM_CARD) && cLat != null && cLng != null &&
        (coverMeters == null || coverMeters >= HERE_M)
    if (confirmed == null && place.isEmpty() && !toPlace && !toCover) return
    InfoSection(stringResource(if (card) R.string.info_handout_place else R.string.info_way_there)) {
        confirmed?.let { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(stringResource(R.string.way_last_confirmed), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(c.what, monthText(c.day)), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.way_your_visit, dateText(c.day)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (place.isNotEmpty() && addressUrl(item) != null) {
            val openLabel = stringResource(R.string.way_open_address)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    place, Modifier.weight(1f).tapShape(RoundedCornerShape(8.dp), onClickLabel = openLabel) { openAddress(context, item) }.padding(vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FilledTonalIconButton(onClick = { openAddress(context, item) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = openLabel) }
                    Text(stringResource(R.string.way_maps), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (toPlace || toCover) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (toPlace) FilledTonalButton(onClick = { openDirections(context, item, meters) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_directions), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(distanceText(meters)?.let { stringResource(R.string.item_directions, it) } ?: stringResource(R.string.item_directions_plain), maxLines = 1)
            }
            if (toCover) OutlinedButton(onClick = { openCoverDirections(context, cLat, cLng, coverMeters) }, modifier = Modifier.heightIn(min = 48.dp)) {
                val dam = item.type == ItemType.DAM_CARD
                Icon(painterResource(if (dam) R.drawable.ic_type_dam else R.drawable.ic_type_manhole), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    distanceText(coverMeters)?.let { stringResource(if (dam) R.string.item_dam_directions else R.string.item_cover_directions, it) }
                        ?: stringResource(if (dam) R.string.item_dam_directions_plain else R.string.item_cover_directions_plain),
                    maxLines = 1,
                )
            }
        }
    }
}
