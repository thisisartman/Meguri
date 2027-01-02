package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CustomSpots

/**
 * A custom spot whose place a region download or update brought (owner, 2027-01-02): the question, what Merge does,
 * and Merge or Skip. On the region's row ([onItemPage] false: both names) and on the custom spot's page (the
 * catalogue's name only).
 */
@Composable
fun CustomSpotMergeCard(offer: CustomSpots.Offer, ja: Boolean, onItemPage: Boolean, onAnswer: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val target = offer.target.displayName(ja)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.SwapHoriz, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (onItemPage) stringResource(R.string.custom_merge_q_item, target)
                    else stringResource(R.string.custom_merge_q_region, target, offer.spot.displayName(ja)),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(stringResource(R.string.custom_merge_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                MergeButtons(onAnswer)
            }
        }
    }
}

/**
 * A page's merge (owner, 2027-01-02): the question waiting for one of its custom spots ([live]), else the one its menu
 * offers after Skip ([later]), shown as the same card once picked there ([asked]).
 */
class PageMerge(val live: CustomSpots.Offer?, val later: CustomSpots.Offer?, val asked: androidx.compose.runtime.MutableState<CustomSpots.Offer?>) {
    val shown: CustomSpots.Offer? get() = live ?: asked.value
    val inMenu: CustomSpots.Offer? get() = later.takeIf { live == null && asked.value == null }
}

@Composable
fun rememberPageMerge(vm: MainViewModel, things: List<io.github.thisisartman.collectibles.data.Item>): PageMerge {
    val offers by vm.customOffers.collectAsStateWithLifecycle()
    val spots = things.filter { it.type == io.github.thisisartman.collectibles.data.ItemType.PLACE && it.origin == io.github.thisisartman.collectibles.data.Origin.USER }.map { it.id }
    val live = offers.firstOrNull { it.match.spotId in spots }
    var later by remember(spots) { mutableStateOf<CustomSpots.Offer?>(null) }
    LaunchedEffect(spots, offers) { later = spots.firstNotNullOfOrNull { vm.customMergeFor(it) } }
    val asked = remember(spots) { mutableStateOf<CustomSpots.Offer?>(null) }
    return PageMerge(live, later, asked)
}

/** The page's merge card; merged, [onMerged] gets the catalogue's item so the page can follow it. */
@Composable
fun PageMergeCard(pm: PageMerge, vm: MainViewModel, ja: Boolean, modifier: Modifier = Modifier, onMerged: (String) -> Unit) {
    val o = pm.shown ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val mergedText = stringResource(R.string.custom_merge_done, o.target.displayName(ja))
    CustomSpotMergeCard(o, ja, onItemPage = true, modifier = modifier, onAnswer = { merge ->
        pm.asked.value = null
        if (merge) onMerged(o.target.id)
        vm.answerCustom(o.match, merge) {
            if (merge) android.widget.Toast.makeText(context, mergedText, android.widget.Toast.LENGTH_SHORT).show()
        }
    })
}

/** "Merge with …" in the page's ⋮ menu after Skip. */
@Composable
fun PageMergeMenuItem(pm: PageMerge, ja: Boolean, onPicked: () -> Unit) {
    val o = pm.inMenu ?: return
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(stringResource(R.string.custom_merge_menu, o.target.displayName(ja))) },
        onClick = { onPicked(); pm.asked.value = o },
    )
}

/** Skip, then Merge, at the end of the row. */
@Composable
fun MergeButtons(onAnswer: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.custom_merge_no)) }
        Button(onClick = { onAnswer(true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.custom_merge_yes)) }
    }
}
