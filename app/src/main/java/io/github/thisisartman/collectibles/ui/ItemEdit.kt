package io.github.thisisartman.collectibles.ui

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.PlaceHit
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Edit an item's details (owner, 2026-11-08): its names, place, address, hours, notes and position. The position can
 * come from where you are, a shared Google Maps link, or a place search. Saved edits survive catalogue updates.
 */
/** Types an item you added can be changed to. */
private val RETYPE = listOf(
    io.github.thisisartman.collectibles.data.ItemType.PLACE, io.github.thisisartman.collectibles.data.ItemType.EKI_STAMP,
    io.github.thisisartman.collectibles.data.ItemType.GOSHUIN, io.github.thisisartman.collectibles.data.ItemType.MUSEUM_STAMP,
    io.github.thisisartman.collectibles.data.ItemType.MANHOLE_CARD, io.github.thisisartman.collectibles.data.ItemType.DAM_CARD,
    io.github.thisisartman.collectibles.data.ItemType.ROADSIDE_STATION,
    io.github.thisisartman.collectibles.data.ItemType.PLACE_CARD, io.github.thisisartman.collectibles.data.ItemType.FERRY_STAMP,
)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ItemEditSheet(item: Item, vm: MainViewModel, onDismiss: () -> Unit, suggest: MissingName? = null) {
    val ja = isJapanese()
    val scope = rememberCoroutineScope()
    // A name typed only in English is kept as both names (nameJa can't be empty); then the Japanese field shows empty
    // instead of the English name (trial 0.8.2, F25.8)
    val jaShown = item.nameJa.takeIf { it != item.nameRomaji }.orEmpty()
    var nameJa by rememberSaveable { mutableStateOf(jaShown) }
    var nameEn by rememberSaveable { mutableStateOf(item.nameRomaji.orEmpty()) }
    var place by rememberSaveable { mutableStateOf(item.placeName.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(item.address.orEmpty()) }
    var hours by rememberSaveable { mutableStateOf(item.hoursText.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(item.notes.orEmpty()) }
    // Where in the building the stamp or card is (item pages, schema v12): one or two short lines
    var spot by rememberSaveable { mutableStateOf(item.buildingSpot.orEmpty()) }
    // A goshuin's listed price (item pages, Task 5.4; owner, 2026-12-30: one price field, the listed price), digits only
    var price by rememberSaveable { mutableStateOf(item.priceYen?.toString().orEmpty()) }
    val hasPrice = hasPriceRow(item.type)
    var lat by rememberSaveable { mutableStateOf(item.lat) }
    var lng by rememberSaveable { mutableStateOf(item.lng) }
    // A card's cover (#203): typed or pasted as on the card, or where you stand at the cover; blank clears it
    val coverStart = if (item.coverLat != null && item.coverLng != null) String.format(Locale.US, "%.6f, %.6f", item.coverLat, item.coverLng) else ""
    var cover by rememberSaveable {
        mutableStateOf(
            if (item.coverLat != null && item.coverLng != null) String.format(Locale.US, "%.6f, %.6f", item.coverLat, item.coverLng) else "",
        )
    }
    var coverBad by remember { mutableStateOf(false) }
    var link by rememberSaveable { mutableStateOf("") }
    // Opened from "Add the Japanese name" (#297): the search starts filled with the name it has, and runs once
    var query by rememberSaveable { mutableStateOf(if (suggest != null) NameGap.query(item) else "") }
    var hits by remember { mutableStateOf<List<PlaceHit>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    val offlineText = stringResource(R.string.new_offline)
    val noName = suggest?.let { stringResource(if (it == MissingName.JAPANESE) R.string.edit_suggest_none_ja else R.string.edit_suggest_none_en) }
    val searchAt = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    // Things you added yourself can change type: a stamp added as a station stamp can become a Place, which also takes
    // a goshuin (owner, 2026-11-15, Hakkaisan). Catalogue items keep theirs.
    var type by rememberSaveable { mutableStateOf(item.type) }
    val canRetype = item.origin == io.github.thisisartman.collectibles.data.Origin.USER && item.type != io.github.thisisartman.collectibles.data.ItemType.CUSTOM
    // A Spot's place kind (owner, 2026-12-05), by name; null = a plain Spot
    val spotKindStart = item.spotKind()?.name
    var spotKind by rememberSaveable { mutableStateOf(spotKindStart) }
    val isSpot = type == io.github.thisisartman.collectibles.data.ItemType.PLACE
    val noLink = stringResource(R.string.edit_link_failed)
    val noHere = stringResource(R.string.edit_no_position)
    val nothing = stringResource(R.string.edit_search_none)
    // One request per search (Nominatim's policy); offline says so instead of "Nothing found" (#281)
    fun runSearch() {
        if (query.isBlank() || searching) return
        searching = true
        scope.launch {
            val r = runCatching { vm.findPlace(query, ja) }.getOrDefault(io.github.thisisartman.collectibles.data.PlaceLookup.Result(emptyList()))
            hits = r.hits
            message = when { r.offline -> offlineText; r.hits.isEmpty() -> nothing; else -> null }
            searching = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (suggest != null) {
            runSearch()
            // The search sits low in the sheet: bring it into view once the sheet has opened
            kotlinx.coroutines.delay(350)
            searchAt.bringIntoView()
        }
    }

    // Typed work is not dropped without asking (ergonomics review, finding 5): a swipe, a tap outside or Back asks first
    val changed = nameJa != jaShown || nameEn != item.nameRomaji.orEmpty() || place != item.placeName.orEmpty() ||
        address != item.address.orEmpty() || hours != item.hoursText.orEmpty() || notes != item.notes.orEmpty() || spot != item.buildingSpot.orEmpty() || price != item.priceYen?.toString().orEmpty() ||
        lat != item.lat || lng != item.lng || cover != coverStart || type != item.type || (isSpot && spotKind != spotKindStart)
    var askDiscard by remember { mutableStateOf(false) }
    val sheetState = rememberGuardedSheetState(changed = { changed }, onAsk = { askDiscard = true })
    if (askDiscard) DiscardChangesDialog(onDiscard = { askDiscard = false; onDismiss() }, onKeep = { askDiscard = false })

    ModalBottomSheet(onDismissRequest = { if (changed) { askDiscard = true } else onDismiss() }, sheetState = sheetState) {
        // Cancel and Save stay on screen (owner's rule, 2026-11-20: important actions never scroll away): the form
        // scrolls, the buttons sit under it, above the keyboard and the navigation bar
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
        // Place results arrive below the field: scroll to them, so they are not left under the buttons (trial 0.8.2, F25.5)
        val formScroll = rememberScrollState()
        androidx.compose.runtime.LaunchedEffect(hits) {
            if (hits.isNotEmpty()) { kotlinx.coroutines.delay(150); formScroll.animateScrollTo(formScroll.maxValue) }
        }
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(formScroll).padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.edit_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            if (canRetype) {
                Text(stringResource(R.string.edit_type), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RETYPE.forEach { t ->
                        androidx.compose.material3.FilterChip(selected = type == t, onClick = { type = t }, label = { Text(stringResource(t.label())) })
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            if (isSpot) SpotKindChips(
                selected = spotKind?.let { k -> PlaceKind.entries.firstOrNull { it.name == k } },
                onPick = { spotKind = it?.name },
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )
            Field(stringResource(R.string.edit_name_ja), nameJa) { nameJa = it }
            Field(stringResource(R.string.edit_name_en), nameEn) { nameEn = it }
            Field(stringResource(placeLabel(type)), place) { place = it }
            Field(stringResource(R.string.edit_address), address) { address = it }
            // Not for a Spot: a place holds collectibles, each with its own spot inside
            if (!isSpot) OutlinedTextField(
                spot, { spot = it.take(SPOT_MAX) }, Modifier.fillMaxWidth().padding(vertical = 4.dp), maxLines = 2,
                label = { Text(stringResource(R.string.edit_building_spot)) },
                supportingText = { Text(stringResource(R.string.edit_building_spot_hint)) },
            )
            if (hasPrice) OutlinedTextField(
                price, { v -> price = v.filter { it.isDigit() }.take(7) }, Modifier.fillMaxWidth().padding(vertical = 4.dp), singleLine = true,
                label = { Text(stringResource(R.string.edit_price)) }, prefix = { Text("¥") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            )
            Field(stringResource(R.string.edit_hours), hours, single = false) { hours = it }
            Field(stringResource(R.string.edit_notes), notes, single = false) { notes = it }

            Text(stringResource(R.string.edit_position), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
            val la = lat; val ln = lng
            if (la != null && ln != null) {
                // Where the pin is, as a small map (#154: it was "37.95116, 139.12404"); redrawn when it moves
                androidx.compose.runtime.key(la, ln) {
                    MeguriMap(
                        listOf(MapPin(item.id, la, ln, type, collected = false, spotKind = spotKind?.let { k -> PlaceKind.entries.firstOrNull { it.name == k } }.takeIf { isSpot })), null,
                        Modifier.fillMaxWidth().height(140.dp).padding(top = 6.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                        interactive = false, inCard = true,
                    )
                }
            } else Text(
                stringResource(R.string.edit_position_none),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (suggest == null) message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { vm.here.value.fix?.let { lat = it.lat; lng = it.lng; message = null } ?: run { message = noHere } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.edit_use_here)) }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedTextField(link, { link = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.edit_link)) })
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.FilledTonalButton(
                    enabled = link.isNotBlank(),
                    onClick = { scope.launch { vm.positionFromLink(link, ja)?.let { lat = it.first; lng = it.second; message = null } ?: run { message = noLink } } },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.edit_read)) }
            }
            // Adding a missing name (#297): a result fills in only that name, which can still be changed before Save
            if (suggest != null) Text(
                stringResource(if (suggest == MissingName.JAPANESE) R.string.edit_suggest_ja else R.string.edit_suggest_en),
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.bringIntoViewRequester(searchAt),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.edit_search)) })
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.FilledTonalButton(
                    enabled = query.isNotBlank() && !searching,
                    onClick = { runSearch() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.edit_find)) }
            }
            // Adding a name, the search's answer shows under the search, where you are looking
            if (suggest != null) message?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            hits.take(5).forEach { h ->
                // Adding a name: the result's name in that language, so you see what goes in
                val shown = suggest?.let { NameGap.nameFrom(h, it) } ?: h.name
                Column(
                    Modifier.fillMaxWidth().tapShape {
                        if (suggest != null) {
                            NameGap.fill(suggest, nameJa, nameEn, h)?.let { (j, e) -> nameJa = j; nameEn = e; hits = emptyList(); message = null }
                                ?: run { message = noName }
                        } else {
                            lat = h.lat; lng = h.lng; if (place.isBlank()) place = h.name; hits = emptyList()
                        }
                    }.padding(vertical = 8.dp),
                ) {
                    Text(shown, style = MaterialTheme.typography.bodyMedium)
                    h.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (type == io.github.thisisartman.collectibles.data.ItemType.MANHOLE_CARD || type == io.github.thisisartman.collectibles.data.ItemType.DAM_CARD) {
                Text(
                    stringResource(if (type == io.github.thisisartman.collectibles.data.ItemType.DAM_CARD) R.string.edit_dam else R.string.edit_cover),
                    Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall,
                )
                OutlinedTextField(
                    cover, { cover = it; coverBad = false }, Modifier.fillMaxWidth().padding(vertical = 4.dp), singleLine = true,
                    label = { Text(stringResource(R.string.edit_cover_field)) },
                    supportingText = { Text(stringResource(if (coverBad) R.string.edit_cover_bad else R.string.edit_cover_hint)) },
                    isError = coverBad,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            vm.here.value.fix?.let { cover = String.format(Locale.US, "%.6f, %.6f", it.lat, it.lng); coverBad = false; message = null }
                                ?: run { message = noHere }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.edit_use_here)) }
                    OutlinedButton(
                        enabled = cover.isNotBlank(), onClick = { cover = ""; coverBad = false },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.edit_cover_clear)) }
                }
            }
        }
            Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) }
                Button(
                    enabled = nameJa.isNotBlank() || nameEn.isNotBlank(),
                    onClick = {
                        fun opt(s: String) = s.trim().ifEmpty { null }
                        val coverAt = io.github.thisisartman.collectibles.data.CoverCoords.parseTyped(cover)
                        val cardType = type == io.github.thisisartman.collectibles.data.ItemType.MANHOLE_CARD ||
                            type == io.github.thisisartman.collectibles.data.ItemType.DAM_CARD
                        if (cardType && cover.isNotBlank() && coverAt == null) { coverBad = true; return@Button }
                        vm.editItem(
                            item.copy(
                                type = type, nameJa = nameJa.trim().ifEmpty { nameEn.trim() }, nameRomaji = opt(nameEn), placeName = opt(place), address = opt(address),
                                hoursText = opt(hours), notes = opt(notes), lat = lat, lng = lng,
                                buildingSpot = if (isSpot) item.buildingSpot else opt(spot.replace(Regex("\\n{2,}"), "\n")),
                                coverLat = if (cardType) coverAt?.lat else item.coverLat, coverLng = if (cardType) coverAt?.lng else item.coverLng,
                                placeKind = if (isSpot) spotKind else null,
                                priceYen = if (hasPrice) price.toIntOrNull() else item.priceYen,
                            ),
                        )
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.edit_save)) }
            }
        }
    }
}

/** "Where in the building" is one or two short lines. */
private const val SPOT_MAX = 80

@Composable
private fun Field(label: String, value: String, single: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth().padding(vertical = 4.dp), singleLine = single, label = { Text(label) })
}
