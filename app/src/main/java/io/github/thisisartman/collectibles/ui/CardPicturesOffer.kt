package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R

/**
 * Card pictures are not on a fresh phone, so cards show as icons (S23 run, 2026-11-09). A banner at the top of
 * Catalogue (0.8.5, owner 2026-12-30; it was on the Rapid check page) until all are down, asking first with how many
 * and about how big; the download carries on after leaving. [codes]: every card in the regions on the phone.
 */
@Composable
internal fun CardPicturesOffer(codes: Set<String>, more: MoreViewModel) {
    val have by io.github.thisisartman.collectibles.photo.CardPictures.have.collectAsStateWithLifecycle()
    val progress by more.cardProgress.collectAsStateWithLifecycle()
    val none by io.github.thisisartman.collectibles.photo.CardPictures.none.collectAsStateWithLifecycle()
    // Cards the site has no picture of yet aren't offered again for a week (#160)
    val missing = remember(codes, have, none) { io.github.thisisartman.collectibles.photo.CardPictures.toFetch(codes).size }
    if (codes.isEmpty() || missing == 0) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val haveHere = remember(codes, have) { codes.count { it in have } }
    var ask by remember { mutableStateOf(false) }
    // Asks first, with how many and about how much, as Settings does (#300); it used to start at once (review R2, #324)
    if (ask) {
        val estimate = remember(haveHere, missing) {
            SettingsWork.cardsEstimateBytes(haveHere, io.github.thisisartman.collectibles.photo.CardPictures.sizeBytes(context), missing)
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text(stringResource(R.string.cards_ask_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        androidx.compose.ui.res.pluralStringResource(R.plurals.cards_ask_count, missing, missing) +
                            (estimate?.let { ", " + stringResource(R.string.cards_ask_size, android.text.format.Formatter.formatShortFileSize(context, it)) } ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(stringResource(R.string.cards_ask_body))
                }
            },
            confirmButton = { TextButton(onClick = { ask = false; more.downloadCards(context) }) { Text(stringResource(R.string.cards_ask_download)) } },
            dismissButton = { TextButton(onClick = { ask = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Surface(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                // "0 of 0" until the list of codes is in: say nothing new until there is a total (S23 run, 2026-11-10)
                // With some already here, how many are missing, not "aren't on this phone yet" (review R2, #324)
                progress?.takeIf { it.second > 0 }?.let { (d, t) -> stringResource(R.string.cards_progress, d, t) }
                    ?: if (haveHere > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.check_cards_some, missing, missing) else stringResource(R.string.check_cards_missing),
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (progress == null) TextButton(onClick = { ask = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.check_cards_download, missing))
            }
        }
    }
}
