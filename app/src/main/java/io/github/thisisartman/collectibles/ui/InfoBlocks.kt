package io.github.thisisartman.collectibles.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.CollectibleGroups
import io.github.thisisartman.collectibles.data.Item
import java.time.LocalDateTime

/**
 * The Info tab's blocks (item pages, Phase 5), each a heading and a card, after the Round 5 drawing: Lines, Open, Way
 * there (Hand-out place on a card), Ask at. Each block draws nothing when it has nothing to show.
 */

/**
 * The page's Open block (Task 5.1): the main thing's hours and number, or null. A digital collectible (an Ekitag, or a
 * category of your own in the Digital group, [group]) is collected on the phone, so it has none (spec, "Families").
 */
fun OpenBlock.Companion.forPage(p: PageOf, at: LocalDateTime, group: CollectibleGroup? = CollectibleGroups.of(mainRow(p).item.type)): OpenBlock? {
    if (group == CollectibleGroup.DIGITAL) return null
    return OpenBlock.of(mainRow(p).item, at)
}

/** A block: its heading, then its rows on one rounded card. */
@Composable
internal fun InfoSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(title, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/**
 * Open (Task 5.1): "Open now, until 17:00" or closed, the week Monday to Sunday with today marked, the hours as written
 * under it, and a full-width Call button with the number.
 */
@Composable
fun OpenSection(block: OpenBlock?, shownPhone: String?) {
    val b = block ?: return
    val context = LocalContext.current
    InfoSection(stringResource(R.string.info_open)) {
        openLine(b)?.let { Text(it.text, style = MaterialTheme.typography.titleSmall, color = if (it.closed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        b.week?.let { WeekRow(it) }
        b.rawText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        b.phone?.let { number ->
            FilledTonalButton(
                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.item_call) + " " + (shownPhone?.takeIf { it.isNotBlank() } ?: number), maxLines = 1)
            }
        }
    }
}

/**
 * A goshuin's listed price (Task 5.4): the price, or "Unknown" with "Add price" beside it, collected or not; Add price
 * opens Edit Details, so the price is the item's, kept over a catalogue reload.
 */
@Composable
fun PriceSection(price: PriceRow, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.price_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when (price) {
                    is PriceRow.Known -> stringResource(R.string.page_price, "%,d".format(price.yen))
                    PriceRow.Unknown -> stringResource(R.string.price_unknown)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (price == PriceRow.Unknown) TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.price_add)) }
    }
}

/** The item's note, and a line when the map for its spot is not on the phone (kept from the facts card). */
@Composable
fun NotesSection(item: Item, collected: Boolean) {
    val context = LocalContext.current
    val note = item.notes?.takeUnless { it.isBlank() || (collected && isStationTip(it)) }?.let { localNote(it, isJapanese()) }
    val offline = item.lat != null && item.lng != null && !OfflineMap.covers(context, item.lat, item.lng)
    listOfNotNull(note, if (offline) stringResource(R.string.item_map_not_saved) else null).forEach { text ->
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
