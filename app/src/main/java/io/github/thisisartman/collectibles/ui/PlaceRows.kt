package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R

/** A place's name in the app's language: its English name where the phone has one, else the Japanese. */
fun placeTitle(p: PlaceHit, ja: Boolean): String = if (ja) p.nameJa else p.nameEn ?: p.nameJa

/** The prefecture a place is in, as the app names it ("Niigata Prefecture" in English, 新潟県 in Japanese). */
private fun prefectureOf(p: PlaceHit, ja: Boolean): String? =
    p.prefecture?.let { if (ja) it else PlaceSearch.prefectureTitle(it) ?: prefectureName(it, false) }

/**
 * The line under a place's name (mockup 08): what it is and where. In English the Japanese name comes first when the
 * title is in English ("新潟市, Niigata Prefecture"); in Japanese one short part ("新潟県の駅").
 */
@Composable
fun placeSub(p: PlaceHit, ja: Boolean): String {
    val title = placeTitle(p, ja)
    val pref = prefectureOf(p, ja)
    val what = when (p.kind) {
        PlaceLevel.PREFECTURE -> stringResource(R.string.search_prefecture)
        PlaceLevel.CITY -> pref
        // In its town where the catalogue says ("station in Niigata City"), else in its prefecture
        PlaceLevel.STATION -> (if (ja) p.town else p.townEn)?.let { stringResource(R.string.search_station_in, it) }
            ?: pref?.let { stringResource(R.string.search_station_in, it) }
    }
    return if (ja) what.orEmpty() else listOfNotNull(p.nameJa.takeIf { it != title }, what).joinToString(", ")
}

/** A title over a part of the search list: Places, Collectibles. [divider]: a line above it, between two parts. */
@Composable
fun SearchSectionTitle(text: String, divider: Boolean = false) {
    Column {
        if (divider) HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One place in the search list: a pin, the name with the typed part in bold, and what and where it is. */
@Composable
fun PlaceSearchRow(p: PlaceHit, ja: Boolean, query: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).tapShape(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(boldMatch(placeTitle(p, ja), query), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = placeSub(p, ja)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
