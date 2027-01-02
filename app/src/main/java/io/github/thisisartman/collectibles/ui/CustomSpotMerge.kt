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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CustomSpots

/**
 * A custom spot whose place a region download or update brought (owner, 2027-01-02): the question, what Merge does,
 * and Merge or Not the same. On the region's row ([onItemPage] false: both names) and on the custom spot's page (the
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

/** Not the same, then Merge, at the end of the row, as Keep apart and Link are. */
@Composable
fun MergeButtons(onAnswer: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.custom_merge_no)) }
        Button(onClick = { onAnswer(true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.custom_merge_yes)) }
    }
}
