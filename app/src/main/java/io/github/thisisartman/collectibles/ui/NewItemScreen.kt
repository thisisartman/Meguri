package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PlaceHit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A kind offered in the form: one of Meguri's own, or one you made. */
private data class KindOption(val label: String, val category: Category, val type: ItemType, val customId: String? = null)

/** The kinds you can add by hand (Ekitags come from the station, so they are not offered). */
private val BUILT_IN = listOf(ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD, ItemType.GOSHUIN, ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP,
    ItemType.ROADSIDE_STATION, ItemType.FERRY_STAMP,
    // A place with several things to collect, e.g. a mountain hut's stamp and its shrine's goshuin (owner, 2026-11-15)
    ItemType.PLACE)

/**
 * Add (owner, 2026-11-09): an empty form, like a new contact. A name, card or stamp, and its kind: pick one, or type
 * a new one and it becomes a kind of its own (a museum stamp, a kind of card Meguri doesn't know), with its own tile
 * in My book. Where and what you paid are optional.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NewItemScreen(
    vm: MainViewModel, onBack: () -> Unit, onSaved: (itemId: String, findId: String, withPhoto: Boolean) -> Unit,
    // "Already in Meguri": open that item instead (on a notebook page, use it for the stamp) (#281)
    onExisting: (itemId: String) -> Unit,
    // From a notebook page (finding 33): only the item is made here; saving the page gives it its find, on the
    // page's date or today, so no photo, cost or position from the phone (the page is photographed at home)
    forNotebook: Boolean = false,
    // Add photos (owner, 2026-12-06): the photos picked go to the review
    onPhotos: ((List<android.net.Uri>) -> Unit)? = null,
    // Bulk add (0.8.5, owner 2026-12-30): the card beside From your photos
    onBulk: (() -> Unit)? = null,
) {
    val customTypes by vm.collectionTypes.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val here by vm.here.collectAsStateWithLifecycle()
    val ja = isJapanese()
    var name by rememberSaveable { mutableStateOf("") }
    var otherName by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var kindText by rememberSaveable { mutableStateOf("") }
    var cost by rememberSaveable { mutableStateOf("") }
    // A Spot's place kind (owner, 2026-12-05), by name; null = a plain Spot
    var spotKind by rememberSaveable { mutableStateOf<String?>(null) }
    var place by remember { mutableStateOf<PlaceHit?>(null) }
    var hits by remember { mutableStateOf<List<PlaceHit>?>(null) }
    var offline by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    // Where you are, asked for afresh: a new item is placed there only with a recent fix, so ask now and say whether
    // one was found (#281). The clock moves on so a fix that grows old stops reading "found"
    if (!forNotebook) LaunchedEffect(Unit) { vm.refreshPosition() }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(10_000); value = System.currentTimeMillis() } }
    val positionFound = here.fix?.freshAt(now) == true
    var placeQuery by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // Picking a place result keeps the form where it was, with the chosen place in view (trial 0.8.2, S23: the form
    // jumped to its top when the focused search field left it)
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val placeAt = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var placePicked by remember { mutableStateOf(false) }

    val options = BUILT_IN.map { KindOption(stringResource(it.label()), it.category(), it) } +
        customTypes.map { KindOption(it.name, it.category(), ItemType.CUSTOM, it.id) }
    val typed = kindText.trim()
    // A built-in type typed in the plural ("Manhole cards") is that type, not a new one (trial 0.8.2, F20.6)
    val plurals = BUILT_IN.associateBy { stringResource(it.pluralLabel()) }
    val exact = options.firstOrNull { it.label.equals(typed, ignoreCase = true) }
        ?: plurals.entries.firstOrNull { it.key.equals(typed, ignoreCase = true) }?.value?.let { t -> options.firstOrNull { it.type == t && it.customId == null } }
    // The shared forgiving search, best match first ("manhol" or "マンホール" finds Manhole card)
    val shown = options.filter { o -> category == null || o.category == category }.let { opts ->
        if (typed.isEmpty()) opts else rankSearch(opts, typed, { fuzzyScore(typed, listOf(it.label)) }, { null })
    }
    val newKind = typed.isNotEmpty() && exact == null
    // A kind typed here gets "Note what I paid", on by default as in New category (finding 37)
    var newKindCost by rememberSaveable { mutableStateOf(true) }
    val hasCost = when {
        exact == null -> newKind && newKindCost
        exact.type == ItemType.GOSHUIN -> true
        exact.customId != null -> customTypes.firstOrNull { it.id == exact.customId }?.hasCost == true
        else -> false
    }
    val ok = name.isNotBlank() && (exact != null || (newKind && category != null)) && !saving
    // The same name in the same type is most likely the same thing: offer it before a second tile is made (#281)
    val existing = remember(rows, exact, name, otherName) {
        exact?.let { e -> sameNameItem(rows.map { it.item }, e.type, e.customId, listOf(name, otherName)) }
    }

    // [gallery]: the photo chosen on Photo's "Choose from the gallery" (S24 run, finding 6); the camera opens after a save only without one
    fun save(withPhoto: Boolean, gallery: android.net.Uri? = null) {
        saving = true
        val latin = name.all { it.code < 0x3000 }
        val nameJa = if (latin) otherName.trim().ifBlank { name.trim() } else name.trim()
        val romaji = if (latin) name.trim() else otherName.trim().ifBlank { null }
        val yen = cost.toIntOrNull()?.takeIf { hasCost }
        val done = { itemId: String, findId: String -> onSaved(itemId, findId, withPhoto && gallery == null) }
        fun add(type: ItemType, customId: String?) {
            val kind = spotKind.takeIf { type == ItemType.PLACE }
            if (forNotebook) vm.addItemOnly(type, nameJa, romaji, customId, place, placeKind = kind) { itemId -> onSaved(itemId, "", false) }
            else vm.addNew(type, nameJa, romaji, customId, place, yen, placeKind = kind, gallery = gallery?.let { appContext to it }, onDone = done)
        }
        if (exact != null) {
            add(exact.type, exact.customId)
        } else {
            // A kind you typed: made once, then used like any other (a colour not yet taken, the card or stamp icon)
            val cat = category ?: Category.OTHER
            val color = CUSTOM_COLORS.firstOrNull { c -> customTypes.none { it.color == c } } ?: CUSTOM_COLORS[customTypes.size % CUSTOM_COLORS.size]
            vm.addCollectionType(typed, color, cat.icon(), hasCost = newKindCost) { id -> add(ItemType.CUSTOM, id) }
        }
    }

    // Photo asks camera or gallery first (S24 run, finding 6: it opened the camera only)
    var askSource by remember { mutableStateOf(false) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && ok) save(withPhoto = true, gallery = uri)
    }
    if (askSource) PhotoSourceDialog(
        title = stringResource(R.string.add_save_photo),
        onCamera = { askSource = false; save(true) },
        onGallery = {
            askSource = false
            pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onDismiss = { askSource = false },
    )

    // Back with something filled in asks first (ergonomics review, finding 5)
    val changed = !saving && (name.isNotBlank() || otherName.isNotBlank() || kindText.isNotBlank() || cost.isNotBlank() ||
        placeQuery.isNotBlank() || category != null || place != null)
    var askDiscard by remember { mutableStateOf(false) }
    val back: () -> Unit = { if (changed) { askDiscard = true } else onBack() }
    androidx.activity.compose.BackHandler(enabled = changed) { askDiscard = true }
    // A tablet's island asks the same, then goes on from here on Discard (#302)
    var leaveTo by remember { mutableStateOf<(() -> Unit)?>(null) }
    GuardLeaving(changed) { go -> leaveTo = go; askDiscard = true }
    if (askDiscard) DiscardChangesDialog(
        onDiscard = { askDiscard = false; val go = leaveTo; leaveTo = null; onBack(); go?.invoke() },
        onKeep = { askDiscard = false; leaveTo = null },
    )

    // imePadding: Collect and Photo stay above the keyboard (finding 6)
    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            title = { Text(stringResource(R.string.new_title)) },
            navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        // Place results arrive below the field, out of sight under the pinned buttons: scroll to them (trial 0.8.2, F25.5)
        val formScroll = rememberScrollState()
        LaunchedEffect(hits) {
            if (hits != null) { delay(150); formScroll.animateScrollTo(formScroll.maxValue) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(formScroll).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onPhotos != null) {
                val pickPhotos = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(),
                ) { picked -> if (picked.isNotEmpty()) onPhotos(picked) }
                // Two cards side by side, the same height (mockup 4)
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AddWayCard(
                        Icons.Filled.PhotoLibrary, stringResource(R.string.addp_from_photos), stringResource(R.string.addp_from_photos_sub), stringResource(R.string.addp_choose),
                        onPick = { pickPhotos.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    if (onBulk != null) AddWayCard(
                        Icons.Outlined.CheckBox, stringResource(R.string.bulk_title), stringResource(R.string.bulk_card_text), stringResource(R.string.bulk_choose),
                        onPick = onBulk, modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                Text(stringResource(R.string.addp_or_type), style = MaterialTheme.typography.titleSmall)
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(NAME_MAX) }, singleLine = true,
                label = { Text(stringResource(R.string.add_name)) }, modifier = Modifier.fillMaxWidth(),
                // How much of the limit is used, once near it (Poco, 2027-01-01: typing stopped at 80 without a word)
                supportingText = if (name.length >= NAME_MAX - 20) ({ Text("${name.length} / $NAME_MAX") }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = otherName, onValueChange = { otherName = it.take(NAME_MAX) }, singleLine = true,
                label = { Text(stringResource(R.string.add_other_name)) }, modifier = Modifier.fillMaxWidth(),
                supportingText = if (otherName.length >= NAME_MAX - 20) ({ Text("${otherName.length} / $NAME_MAX") }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )

            Text(stringResource(R.string.add_category), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Category.CARD to R.string.add_cat_card, Category.STAMP to R.string.add_cat_stamp, Category.OTHER to R.string.add_cat_other).forEach { (c, label) ->
                    InkFilterChip(
                        selected = category == c,
                        onClick = { category = if (category == c) null else c },
                        label = { Text(stringResource(label)) },
                        leadingIcon = { Icon(painterResource(customIconRes(c.icon())), contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            }

            Text(stringResource(R.string.add_kind), style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = kindText, onValueChange = { kindText = it.take(40) }, singleLine = true,
                label = { Text(stringResource(R.string.add_kind_hint)) }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                shown.forEach { o ->
                    InkFilterChip(
                        selected = exact == o,
                        onClick = { kindText = o.label; if (category == null) category = o.category },
                        label = { Text(o.label, maxLines = 1) },
                        leadingIcon = {
                            if (o.customId == null) TypeDot(o.type)
                            else customTypes.firstOrNull { it.id == o.customId }?.let { CustomDot(it) }
                        },
                    )
                }
                if (newKind) {
                    // A label, not a chip: it only shows what will be made, so it must not look tappable
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Row(Modifier.heightIn(min = 32.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(customIconRes((category ?: Category.OTHER).icon())), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.add_new_kind, typed), maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            if (newKind) {
                Text(
                    stringResource(if (category == null) R.string.add_new_kind_pick else R.string.add_new_kind_note),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // One switch for the whole row, read with its words (as in New category)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .tapShape().toggleable(value = newKindCost, role = androidx.compose.ui.semantics.Role.Switch) { newKindCost = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.collection_has_cost), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(checked = newKindCost, onCheckedChange = null)
                }
            }

            // Your own place: what it is, so it shows as a station, shrine... (owner, 2026-12-05)
            if (exact?.type == ItemType.PLACE) SpotKindChips(
                selected = spotKind?.let { k -> PlaceKind.entries.firstOrNull { it.name == k } },
                onPick = { spotKind = it?.name },
            )

            existing?.let { item ->
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.new_already, item.displayName(ja)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onExisting(item.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(if (forNotebook) R.string.new_already_use else R.string.new_already_open))
                        }
                    }
                }
            }

            // Where: your position by default, or a place found on OpenStreetMap (online)
            Text(stringResource(R.string.new_where), style = MaterialTheme.typography.labelLarge)
            // Whether your position was found, so an item saved with no place is no surprise (#281)
            if (place == null && !forNotebook) Text(
                stringResource(
                    when {
                        positionFound -> R.string.new_position_found
                        here.searching -> R.string.new_position_finding
                        else -> R.string.new_position_none
                    },
                ),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val p = place
            if (p != null) {
                if (placePicked) LaunchedEffect(p) { placeAt.bringIntoView(); placePicked = false }
                Row(Modifier.bringIntoViewRequester(placeAt), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyMedium)
                        p.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2) }
                    }
                    TextButton(onClick = { place = null }) { Text(stringResource(R.string.new_use_position)) }
                }
            } else {
                if (forNotebook) Text(stringResource(R.string.nb_new_where), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val runSearch = {
                    val q = placeQuery.ifBlank { name }
                    if (q.isNotBlank() && !searching) {
                        searching = true
                        scope.launch { val r = vm.findPlace(q, ja); hits = r.hits; offline = r.offline; searching = false }
                    }
                }
                OutlinedTextField(
                    value = placeQuery, onValueChange = { placeQuery = it }, singleLine = true,
                    label = { Text(stringResource(R.string.new_find_place)) },
                    placeholder = { if (name.isNotBlank()) Text(name, maxLines = 1) },
                    trailingIcon = {
                        IconButton(onClick = { runSearch() }, enabled = !searching && (placeQuery.isNotBlank() || name.isNotBlank())) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.new_find_place))
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (searching) Text(stringResource(R.string.new_finding_place), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                hits?.let { list ->
                    // Offline is not "no place found": searching again in Japanese would not help (#281)
                    if (list.isEmpty()) Text(stringResource(if (offline) R.string.new_offline else R.string.new_no_place), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    list.forEach { h ->
                        Column(
                            Modifier.fillMaxWidth().tapShape {
                                focus.clearFocus()
                                placePicked = true
                                place = h; hits = null
                                // Fill only an empty name, so nothing you typed is overwritten
                                if (name.isBlank()) name = (if (ja) h.nameJa else h.nameEn) ?: h.name
                            }.heightIn(min = 48.dp).padding(vertical = 6.dp),
                        ) {
                            Text(h.name, style = MaterialTheme.typography.bodyMedium)
                            h.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                        }
                    }
                    if (list.isNotEmpty()) Text(stringResource(R.string.osm_credit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (hasCost && !forNotebook) {
                OutlinedTextField(
                    value = cost, onValueChange = { v -> cost = v.filter { it.isDigit() }.take(7) },
                    label = { Text(stringResource(R.string.new_cost)) }, singleLine = true, prefix = { Text("¥") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Spacer(Modifier.heightIn(min = 8.dp))
        }
        // Collect saves it as collected today, here; Photo asks camera or gallery: the camera saves the same and opens
        // straight after, a gallery photo saves it with the photo's date and place
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!forNotebook) InkOutlinedButton(onClick = { askSource = true }, enabled = ok, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_add_photo), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_save_photo), maxLines = 1)
            }
            Button(onClick = { save(false) }, enabled = ok, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(if (forNotebook) R.string.nb_new_save else R.string.new_save), maxLines = 1)
            }
        }
    }
}

/**
 * An item already in Meguri of [type] (for your own types, the same one: [customId]) whose Japanese or other name is
 * exactly one of [names], ignoring case and spaces at the ends (#281). Exact only: a near name may be another place.
 */
internal fun sameNameItem(items: List<Item>, type: ItemType, customId: String?, names: List<String>): Item? {
    val want = names.map { it.trim() }.filter { it.isNotEmpty() }
    if (want.isEmpty()) return null
    return items.firstOrNull { i ->
        i.type == type && (type != ItemType.CUSTOM || i.customTypeId == customId) &&
            listOfNotNull(i.nameJa, i.nameRomaji).any { n -> want.any { it.equals(n.trim(), ignoreCase = true) } }
    }
}

/** The longest name a new collectible takes, in either language. */
private const val NAME_MAX = 80
