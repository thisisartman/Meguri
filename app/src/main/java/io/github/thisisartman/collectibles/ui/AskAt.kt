package io.github.thisisartman.collectibles.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.PersonPinCircle
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CollectibleGroup
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType

/** One sentence in Japanese to show the staff, and what it means in the app's language (item pages, Task 5.3). */
data class StaffLine(val ja: String, val meaning: Int)

/**
 * "Ask at the counter" for dam cards, place cards and ferry stamps (owner, 2026-12-30). The owner gave the English
 * line; this Japanese is a proposal still to confirm with the owner.
 */
const val COUNTER_LINE_JA = "窓口でお尋ねください"

/** One place for the owner's answers on Ask at. */
object AskAtChoices {
    /** Owner, 2026-12-30: an empty "Where in the building" shows "(to add)" with the pencil, not nothing. */
    const val EMPTY_SPOT_ASKS = true
}

/**
 * The sentence for a thing of [type] in [group] (Round 5 notes): a manhole card マンホールカードをください; stamps
 * スタンプはどこですか？; a goshuin 御朱印をお願いします; dam cards, place cards and ferry stamps "Ask at the counter".
 * A category of your own follows its group (stamps as stamps, cards at the counter). An Ekitag and a Spot have none,
 * nor one of your own collected on the phone ([onPhone], [io.github.thisisartman.collectibles.data.CollectibleGroups.onPhone]).
 */
fun staffLine(type: ItemType, group: CollectibleGroup?, onPhone: Boolean = false): StaffLine? = if (onPhone) null else when (type) {
    ItemType.MANHOLE_CARD -> StaffLine("マンホールカードをください", R.string.staff_card_meaning)
    ItemType.GOSHUIN -> StaffLine("御朱印をお願いします", R.string.staff_goshuin_meaning)
    ItemType.DAM_CARD, ItemType.PLACE_CARD, ItemType.FERRY_STAMP -> StaffLine(COUNTER_LINE_JA, R.string.staff_counter_meaning)
    ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION -> StaffLine("スタンプはどこですか？", R.string.staff_stamp_meaning)
    ItemType.EKITAG, ItemType.PLACE -> null
    ItemType.CUSTOM -> when (group) {
        CollectibleGroup.STAMPS -> StaffLine("スタンプはどこですか？", R.string.staff_stamp_meaning)
        CollectibleGroup.CARDS -> StaffLine(COUNTER_LINE_JA, R.string.staff_counter_meaning)
        else -> null
    }
}

/** Where in the building: the item's spot, or "(to add)" when nothing is known (owner, 2026-12-30). */
sealed interface AskSpot {
    data class Known(val text: String) : AskSpot
    data object ToAdd : AskSpot
}

fun askSpot(item: Item): AskSpot = item.buildingSpot?.trim()?.takeIf { it.isNotEmpty() }?.let { AskSpot.Known(it) } ?: AskSpot.ToAdd

/** Whether the page has an Ask at block: a thing collected in person, with a sentence to show (not an Ekitag or a Spot). */
fun hasAskAt(item: Item, group: CollectibleGroup?, onPhone: Boolean = false): Boolean = staffLine(item.type, group, onPhone) != null

/**
 * Ask at (Task 5.3; Round 5): where in the building, with the pencil opening Edit Details; then "Show staff" with the
 * sentence, its meaning, Copy and Show (the sentence full screen in large type, to turn the phone to the staff).
 */
@Composable
fun AskAtSection(item: Item, line: StaffLine, onEdit: () -> Unit) {
    val context = LocalContext.current
    var showing by remember { mutableStateOf(false) }
    InfoSection(stringResource(R.string.info_ask_at)) {
        val spot = askSpot(item)
        if (spot is AskSpot.Known || AskAtChoices.EMPTY_SPOT_ASKS) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PersonPinCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                when (spot) { is AskSpot.Known -> spot.text; AskSpot.ToAdd -> stringResource(R.string.ask_to_add) },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = if (spot is AskSpot.Known) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedIconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.ask_edit)) }
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.staff_show_staff), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(line.ja, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(line.meaning), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = {
                runCatching { context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(line.ja, line.ja)) }
            }) { Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.staff_copy)) }
            FilledTonalButton(onClick = { showing = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.staff_show))
            }
        }
    }
    if (showing) Dialog(onDismissRequest = { showing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Text(line.ja, style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, lineHeight = 56.sp), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                TextButton(onClick = { showing = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.staff_close)) }
            }
        }
    }
}
