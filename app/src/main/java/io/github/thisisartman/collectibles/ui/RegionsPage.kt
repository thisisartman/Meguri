package io.github.thisisartman.collectibles.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Pack
import io.github.thisisartman.collectibles.photo.CardPictures

/**
 * The map behind Catalogue on a tablet (#300, owner 2026-12-01): all of Japan, not a zoomed-out world, with the
 * prefectures on this phone shaded. A prefecture downloading fills in as it goes, beside the progress on its card.
 */
@Composable
fun CatalogueMap(vm: MoreViewModel) {
    val context = LocalContext.current
    val prefectures = remember { PrefectureAsset.all(context) }
    val catalogue by vm.catalogue.collectAsState()
    val progress by vm.packProgress.collectAsState()
    // "" is Update all, which is not one prefecture
    val downloading = progress?.first?.takeIf { it.isNotEmpty() }
    // When a download ends, read what is on the phone again so its prefecture stays shaded
    LaunchedEffect(downloading) { if (downloading == null) vm.refresh() }
    val shown = remember(prefectures, catalogue, downloading) { prefectures.filter { it.ja in catalogue || it.ja == downloading } }
    // Only a prefecture that is new to the phone fills in; one already here (adding its map) stays as it is
    val level = prefectures.firstOrNull { it.ja == downloading && it.ja !in catalogue }?.let { mapOf(it.code to (progress?.second ?: 0f)) }.orEmpty()
    // On a tablet the one map behind every page shows it (#309); a second map here drew over it in a box (0.8.1)
    if (onWideMap()) {
        ShowOnWideMap(
            MapSpec(
                "catalogue", emptyList(), interactive = false, startOnJapan = true, holdOnJapan = true,
                highlight = shown, highlightLevel = level, frameHighlight = false,
            ),
        )
        return
    }
    MeguriMap(
        emptyList(), null, Modifier.fillMaxSize(), interactive = false,
        startOnJapan = true, holdOnJapan = true, highlight = shown, highlightLevel = level, frameHighlight = false,
    )
}

/**
 * Settings › Catalogue (#321, owner 2026-12-01: regions, catalogues and card pictures "are all essentially the same
 * thing; combine them if possible"). One list of regions, those on this phone first, each a compact row with its
 * counts, size and state. Tap a row to see its parts, each with its own size and action: cards and stamps, the
 * offline map, and the card pictures. Download all and Update all join one queue that downloads a region at a time;
 * a waiting or downloading region can be cancelled from its row. Load catalogue (CSV) is in the page's menu.
 */
@Composable
fun CataloguePage(vm: MoreViewModel, onLoadCsv: () -> Unit) {
    val context = LocalContext.current
    // On mobile data (or any metered network) the offline map starts unticked (RG2)
    val metered = remember { context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false }
    val ja = isJapanese()
    val index by vm.packIndex.collectAsState()
    val loading by vm.packIndexLoading.collectAsState()
    val progress by vm.packProgress.collectAsState()
    val error by vm.packError.collectAsState()
    val queue by vm.downloads.queue.collectAsState()
    val installed by vm.packs.installed.collectAsState()
    // Each region's version on this phone, for "2.1 → 2.2" (#394)
    val versions by vm.packs.versions.collectAsState()
    // Prefectures with items on this phone: downloaded, from before region downloads, or loaded from a file
    val local by vm.catalogue.collectAsState()
    val cardCodes by vm.cardCodesByPrefecture.collectAsState()
    val pictures by CardPictures.have.collectAsState()
    val noPicture by CardPictures.none.collectAsState()
    val cardProgress by vm.cardProgress.collectAsState()
    val cardRegion by vm.cardRegion.collectAsState()
    val offers by vm.customOffers.collectAsState()
    LaunchedEffect(Unit) { vm.refreshPackIndex(); vm.refresh() }
    // Each region that finishes shows its counts and card pictures straight away, not when the whole queue is done
    val running = queue.running?.prefecture
    LaunchedEffect(running) { vm.refresh() }
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var confirmMap by remember { mutableStateOf<String?>(null) }
    var askCards by remember { mutableStateOf<String?>(null) }
    var confirmCards by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmAllCards by remember { mutableStateOf(false) }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val pictureBytes = remember(pictures, cardCodes) { cardCodes.mapValues { (_, codes) -> CardPictures.sizeBytes(context, codes) } }
    val onPhoneBytes = remember(installed, pictures, index) {
        CatalogueRegions.onPhoneBytes(index, installed, vm.packs.bytesOnPhone(), CardPictures.sizeBytes(context))
    }

    val idx = index
    val all = (idx?.prefectures.orEmpty() + local.keys.filter { idx?.prefectures?.contains(it) != true })
    fun packsOf(pref: String) = idx?.of(pref).orEmpty()
    fun base(pref: String) = CatalogueRegions.baseState(packsOf(pref), installed, pref in local)
    val rows = CatalogueRegions.sorted(all) { base(it) }
    // Regions waiting for Wi-Fi (0.8.5): on their rows, with Cancel like the queue
    val wifi = io.github.thisisartman.collectibles.data.BackgroundDownloads.wifiJobs(context).map { it.first }.toSet()
    val queued = (listOfNotNull(queue.running) + queue.waiting).map { it.prefecture }.toSet() + wifi
    // The mobile data question (0.8.5): every region Download asks on a metered network, each time
    var askJobs by remember { mutableStateOf<List<RegionJob>?>(null) }
    fun request(jobs: List<RegionJob>) {
        if (jobs.isEmpty()) return
        val meteredNow = context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
        if (io.github.thisisartman.collectibles.data.BackgroundDownloads.askMobileData(meteredNow)) askJobs = jobs else vm.downloads.add(jobs)
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.regions_intro, size(onPhoneBytes)), Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.more_import)) }, onClick = { menu = false; onLoadCsv() })
                    // Every picture on the phone, also those of cards no longer in any region's list
                    if (pictures.isNotEmpty()) DropdownMenuItem(
                        text = { Text(stringResource(R.string.catalogue_remove_all_cards)) },
                        onClick = { menu = false; confirmAllCards = true }, enabled = cardProgress == null,
                    )
                }
            }
        }
        // Card pictures missing: offered here, at the top (0.8.5, owner 2026-12-30)
        val allCodes = remember(cardCodes) { cardCodes.values.flatten().toSet() }
        CardPicturesOffer(allCodes, vm)
        if (idx != null) {
            val getAll = CatalogueRegions.downloadAll(idx, installed, local.keys, metered).filter { it.prefecture !in queued }
            val updateAll = CatalogueRegions.updateAll(idx, installed, local.keys).filter { it.prefecture !in queued }
            if (getAll.isNotEmpty() || updateAll.isNotEmpty()) Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (getAll.isNotEmpty()) Button(
                    onClick = { request(getAll) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.catalogue_download_all, size(CatalogueRegions.bytes(getAll, idx, installed))), textAlign = TextAlign.Center) }
                val updateLabel: @Composable () -> Unit = {
                    Text(stringResource(R.string.regions_update_all, size(CatalogueRegions.bytes(updateAll, idx, installed))), textAlign = TextAlign.Center)
                }
                // Only updates left: Update all is the main button (owner, 2026-12-22)
                if (updateAll.isNotEmpty() && getAll.isEmpty()) Button(
                    onClick = { request(updateAll) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { updateLabel() }
                else if (updateAll.isNotEmpty()) OutlinedButton(
                    onClick = { request(updateAll) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { updateLabel() }
            }
        }
        error?.let { pref ->
            Text(
                stringResource(R.string.catalogue_failed, prefectureName(pref, ja)),
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (idx == null) {
            if (loading) CircularProgressIndicator(Modifier.padding(16.dp))
            else Text(stringResource(R.string.regions_offline), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

        rows.forEach { pref -> key(pref) {
            val packs = packsOf(pref)
            val catalogue = packs.filter { !it.isMap }
            val map = packs.firstOrNull { it.isMap }
            val baseState = base(pref)
            val state = CatalogueRegions.state(pref, baseState, queue, wifi, error)
            val busy = pref in queued
            val open = pref in expanded
            val name = prefectureName(pref, ja)
            val fraction = progress?.takeIf { it.first == pref }?.second
            val codes = cardCodes[pref].orEmpty()
            // Ticked by default only off mobile data (RG2, owner 2026-11-30): a map is tens of MB; it can still be ticked
            var withMap by rememberSaveable(pref) { mutableStateOf(map != null && !metered) }

            // The row: name, counts, state; its size and, while queued, Cancel
            Row(
                Modifier.fillMaxWidth()
                    .tapShape(onClickLabel = stringResource(if (open) R.string.catalogue_hide_parts else R.string.catalogue_show_parts)) {
                        expanded = if (open) expanded - pref else expanded + pref
                    }
                    .heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    val counts = if (catalogue.isNotEmpty()) {
                        // A type this version doesn't know (added to the online list later) is left out, not a crash (audit RG1)
                        (catalogue.filter { it.core }.sortedBy { it.type?.ordinal } + catalogue.filter { !it.core }).mapNotNull { p ->
                            p.type?.let { t -> context.getString(t.pluralLabel()).replace(" ", " ") + " " + p.items }
                        }
                    } else local[pref].orEmpty().toList().sortedBy { it.first.ordinal }.map { (t, n) ->
                        context.getString(t.pluralLabel()).replace(" ", " ") + " " + n
                    }
                    if (counts.isNotEmpty()) Text(
                        counts.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // An update with both versions known says them: "2.1 → 2.2" (#394)
                    val change = if (state == RegionState.UPDATE_AVAILABLE) CatalogueRegions.versionChange(packs.firstOrNull()?.code, idx, versions, installed) else null
                    val changeSaid = change?.let { stringResource(R.string.catalogue_state_version_said, it.first, it.second) }
                    Text(
                        change?.let { stringResource(R.string.catalogue_state_version, it.first, it.second) } ?: stateText(state, packs, installed, fraction),
                        modifier = if (changeSaid != null) Modifier.semantics { contentDescription = changeSaid } else Modifier,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (state) {
                            RegionState.UPDATE_AVAILABLE, RegionState.DOWNLOADING -> MaterialTheme.colorScheme.primary
                            RegionState.PARTIAL, RegionState.FAILED -> MaterialTheme.colorScheme.error
                            RegionState.NOT_DOWNLOADED, RegionState.WAITING, RegionState.WAITING_WIFI -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    // The map is a line of its own, not the row's state (round 6 on the phone: "Downloaded, no map")
                    if (state == RegionState.DOWNLOADED_NO_MAP) Text(
                        stringResource(R.string.catalogue_no_map),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // A region with an update says so on its row, with what the update downloads (owner, 2026-12-22)
                    if (state == RegionState.UPDATE_AVAILABLE && idx != null) {
                        val upBytes = CatalogueRegions.updateBytes(pref, idx, installed, local.keys)
                        if (upBytes > 0) Button(
                            onClick = { request(listOf(RegionJob(pref, withMap = false))) },
                            modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.catalogue_update, size(upBytes))) }
                    }
                }
                // What it takes on this phone; for one not here yet, what it downloads (cards and stamps, and the map)
                val bytes = if (CatalogueRegions.onPhone(baseState)) packs.filter { it.id in installed }.sumOf { it.bytes } + (pictureBytes[pref] ?: 0L)
                else packs.filter { it.isMap || it.core }.sumOf { it.bytes }
                if (bytes > 0) Text(
                    size(bytes), Modifier.padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Retry on the row of the region whose download failed (0.8.5)
                if (state == RegionState.FAILED) TextButton(
                    onClick = { request(listOf(vm.downloads.failedJob?.takeIf { it.prefecture == pref } ?: RegionJob(pref, withMap = false))) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.dl_retry)) }
                if (busy) IconButton(onClick = { vm.downloads.cancel(pref) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.catalogue_cancel, name))
                }
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null,
                    Modifier.padding(end = 8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state == RegionState.DOWNLOADING) {
                LinearProgressIndicator(progress = { fraction ?: 0f }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp))
            }
            // A custom spot whose place this region brought: asked under its row, Merge or Skip (owner, 2027-01-02)
            offers.filter { it.target.prefecture == pref }.forEach { o ->
                key("merge:" + o.match.key) {
                    CustomSpotMergeCard(o, ja, onItemPage = false, onAnswer = { merge -> vm.answerCustom(o.match, merge) },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
                }
            }

            AnimatedVisibility(open) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 4.dp),
                ) {
                    if (packs.isEmpty()) {
                        // Loaded from a file, or from before region downloads, with nothing to download for it
                        Text(
                            stringResource(R.string.catalogue_local_note), Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        // Cards and stamps: the catalogue packs
                        val haveCatalogue = catalogue.any { it.id in installed }
                        val core = catalogue.filter { it.core }
                        val missing = core.filter { it.id !in installed }
                        val catUpdates = catalogue.filter { p -> installed[p.id]?.let { it != p.sha256 } == true }
                        val updateJob = RegionJob(pref, withMap = false)
                        RegionPart(
                            stringResource(R.string.catalogue_part_cards),
                            when {
                                !haveCatalogue -> stringResource(if (pref in local && core.isNotEmpty()) R.string.catalogue_state_update else R.string.catalogue_state_not) + ", " + size(core.sumOf { it.bytes })
                                missing.isNotEmpty() -> pluralStringResource(R.plurals.regions_partial, missing.size, missing.size)
                                catUpdates.isNotEmpty() -> stringResource(R.string.catalogue_state_update) + ", " + size(catUpdates.sumOf { it.bytes })
                                else -> stringResource(R.string.regions_on_phone_plain) + ", " + size(catalogue.filter { it.id in installed }.sumOf { it.bytes })
                            },
                            note = builtInNote(haveCatalogue, pref in local, hasMap = map != null)?.let { stringResource(it) },
                        ) {
                            when {
                                !haveCatalogue -> Button(
                                    onClick = { request(listOf(RegionJob(pref, withMap))) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    val total = size(core.sumOf { it.bytes } + if (withMap && map != null) map.bytes else 0)
                                    Text(stringResource(if (pref in local) R.string.catalogue_update else R.string.regions_download, total))
                                }
                                missing.isNotEmpty() -> Button(
                                    onClick = { request(listOf(RegionJob(pref, withMap = false))) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(stringResource(R.string.regions_download_rest, size(missing.sumOf { it.bytes }))) }
                                catUpdates.isNotEmpty() && idx != null -> Button(
                                    onClick = { request(listOf(updateJob)) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(stringResource(R.string.catalogue_update, size(CatalogueRegions.bytes(listOf(updateJob), idx, installed)))) }
                            }
                            // Remove sits here, inside the region, and still asks first
                            if (haveCatalogue) TextButton(onClick = { confirmRemove = pref }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.regions_remove))
                            }
                        }
                        // The offline map: ticked to come with the first download, or its own Download and Remove
                        if (map != null) {
                            val mapHere = map.id in installed
                            val mapChanged = mapHere && installed[map.id] != map.sha256
                            RegionPart(
                                stringResource(R.string.catalogue_part_map),
                                stringResource(
                                    when {
                                        mapChanged -> R.string.catalogue_state_update
                                        mapHere -> R.string.regions_on_phone_plain
                                        else -> R.string.catalogue_state_not
                                    },
                                ) + ", " + size(map.bytes) +
                                    // On mobile data the map starts unticked and says what ticking it costs (RG2, owner 2026-12-15)
                                    (if (metered && !mapHere) ", " + stringResource(R.string.regions_mobile_data) else ""),
                                toggle = if (!haveCatalogue) withMap else null, onToggle = { withMap = it }, enabled = !busy,
                            ) {
                                if (haveCatalogue && !mapHere) Button(
                                    onClick = { request(listOf(RegionJob(pref, withMap = true))) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(stringResource(R.string.regions_download, size(map.bytes))) }
                                if (mapChanged) Button(
                                    onClick = { request(listOf(RegionJob(pref, withMap = true))) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(stringResource(R.string.catalogue_update, size(map.bytes))) }
                                if (mapHere) TextButton(onClick = { confirmMap = pref }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.regions_remove))
                                }
                            }
                        }
                    }
                    // Card pictures of this prefecture's manhole cards (#53): onto this phone only, asked first (#300)
                    if (codes.isNotEmpty()) {
                        val have = codes.count { it in pictures }
                        val left = remember(codes, pictures, noPicture) { CardPictures.toFetch(codes).size }
                        val mine = cardRegion == pref && cardProgress != null
                        val sub = when {
                            mine -> cardProgress?.takeIf { it.second > 0 }?.let { (d, t) -> stringResource(R.string.cards_progress, d, t) }
                                ?: stringResource(R.string.cards_progress, 0, left)
                            left == 0 -> stringResource(R.string.cards_row_all, have)
                            // Its Download is greyed while another region's pictures come down: say why (#282 RG3)
                            cardProgress != null -> stringResource(R.string.cards_wait_other)
                            else -> stringResource(R.string.cards_download_sub, have, codes.size)
                        } + (pictureBytes[pref]?.takeIf { it > 0 }?.let { ", " + size(it) } ?: "")
                        RegionPart(stringResource(R.string.cards_download), sub) {
                            // One picture download at a time, whichever region it is for
                            if (left > 0) Button(
                                onClick = { askCards = pref }, enabled = cardProgress == null, modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.cards_ask_download)) }
                            if (have > 0) TextButton(onClick = { confirmCards = pref }, enabled = !mine, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.regions_remove))
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        } }
        Text(
            stringResource(R.string.regions_note), Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Your own place lists (#326), under the regions
        PlaceListsSection(vm)
    }

    confirmRemove?.let { pref ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.regions_remove_title, prefectureName(pref, ja))) },
            text = {
                // Says how many places go before anything does (Poco run 2026-12-08)
                val impact by androidx.compose.runtime.produceState<Pair<Int, Boolean>?>(null, pref) { value = vm.removeImpact(pref) }
                Column {
                    impact?.let { (n, builtIn) ->
                        if (n > 0) Text(androidx.compose.ui.res.pluralStringResource(R.plurals.regions_remove_count, n, n), fontWeight = FontWeight.SemiBold)
                        if (builtIn) Text(stringResource(R.string.regions_remove_builtin), Modifier.padding(top = 6.dp))
                    }
                    Text(stringResource(R.string.regions_remove_text), Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton(onClick = { confirmRemove = null; vm.removePrefecture(pref, context) }) { Text(stringResource(R.string.regions_remove)) } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    askJobs?.let { jobs ->
        val bytes = index?.let { CatalogueRegions.bytes(jobs, it, installed) } ?: 0L
        MobileDataDialog(
            size = size(bytes),
            onDownload = { askJobs = null; vm.downloads.add(jobs) },
            onWait = { askJobs = null; vm.downloads.waitForWifi(jobs) },
            onDismiss = { askJobs = null },
        )
    }
    confirmMap?.let { pref ->
        AlertDialog(
            onDismissRequest = { confirmMap = null },
            title = { Text(stringResource(R.string.catalogue_map_remove_title, prefectureName(pref, ja))) },
            text = { Text(stringResource(R.string.catalogue_map_remove_text)) },
            confirmButton = { TextButton(onClick = { confirmMap = null; vm.removeMap(pref) }) { Text(stringResource(R.string.regions_remove)) } },
            dismissButton = { TextButton(onClick = { confirmMap = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    // Asks first, with how many and about how much (#300)
    askCards?.let { pref ->
        val codes = cardCodes[pref].orEmpty()
        val toFetch = remember(codes, pictures, noPicture) { CardPictures.toFetch(codes).size }
        // The pictures here give the average size; none here yet, only the count
        val estimate = remember(pictures.size, toFetch) {
            SettingsWork.cardsEstimateBytes(pictures.size, CardPictures.sizeBytes(context), toFetch)
        }
        AlertDialog(
            onDismissRequest = { askCards = null },
            title = { Text(stringResource(R.string.cards_ask_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        prefectureName(pref, ja) + ", " + pluralStringResource(R.plurals.cards_ask_count, toFetch, toFetch) +
                            (estimate?.let { ", " + stringResource(R.string.cards_ask_size, size(it)) } ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(stringResource(R.string.cards_ask_body))
                }
            },
            confirmButton = {
                TextButton(onClick = { askCards = null; vm.downloadCards(context, pref) }, enabled = toFetch > 0) {
                    Text(stringResource(R.string.cards_ask_download))
                }
            },
            dismissButton = { TextButton(onClick = { askCards = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    // Asks first (finding 39)
    if (confirmAllCards) AlertDialog(
        onDismissRequest = { confirmAllCards = false },
        title = { Text(stringResource(R.string.cards_remove_title)) },
        text = { Text(stringResource(R.string.cards_remove_text)) },
        confirmButton = {
            TextButton(onClick = { confirmAllCards = false; CardPictures.removeAll(context) }) { Text(stringResource(R.string.cards_remove_confirm)) }
        },
        dismissButton = { TextButton(onClick = { confirmAllCards = false }) { Text(stringResource(android.R.string.cancel)) } },
    )
    confirmCards?.let { pref ->
        AlertDialog(
            onDismissRequest = { confirmCards = null },
            title = { Text(stringResource(R.string.catalogue_cards_remove_title, prefectureName(pref, ja))) },
            text = { Text(stringResource(R.string.cards_remove_text)) },
            confirmButton = {
                TextButton(onClick = { confirmCards = null; CardPictures.remove(context, cardCodes[pref].orEmpty()) }) {
                    Text(stringResource(R.string.cards_remove_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { confirmCards = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

/** The state line under a region's name. */
@Composable
private fun stateText(state: RegionState, packs: List<Pack>, installed: Map<String, String>, fraction: Float?): String = when (state) {
    // The same words as a region on the phone from before downloads (owner's screenshot, round 6: "On this phone")
    RegionState.DOWNLOADED, RegionState.DOWNLOADED_NO_MAP -> stringResource(R.string.catalogue_state_on_phone)
    RegionState.UPDATE_AVAILABLE -> stringResource(R.string.catalogue_state_update)
    RegionState.PARTIAL -> packs.count { !it.isMap && it.core && it.id !in installed }.let { pluralStringResource(R.plurals.regions_partial, it, it) }
    RegionState.NOT_DOWNLOADED -> stringResource(R.string.catalogue_state_not)
    RegionState.ON_PHONE -> stringResource(R.string.catalogue_state_on_phone)
    RegionState.WAITING -> stringResource(R.string.catalogue_state_waiting)
    RegionState.DOWNLOADING -> stringResource(R.string.catalogue_state_downloading, ((fraction ?: 0f) * 100).toInt())
    RegionState.WAITING_WIFI -> stringResource(R.string.dl_waiting_wifi)
    RegionState.FAILED -> stringResource(R.string.catalogue_state_failed)
}

/**
 * The note on a region whose cards and stamps come with the app, until its catalogue is downloaded. It mentions the
 * map only when the region has one to download (review Rg1, #324: Gunma promised a map it had none of).
 */
internal fun builtInNote(haveCatalogue: Boolean, builtIn: Boolean, hasMap: Boolean): Int? = when {
    haveCatalogue || !builtIn -> null
    hasMap -> R.string.regions_builtin
    else -> R.string.regions_builtin_no_map
}

/**
 * The note on a region whose cards and stamps come with the app, until its catalogue is downloaded. It mentions the
 * map only when the region has one to download (review Rg1, #324: Gunma promised a map it had none of).
 */
internal fun builtInNote(haveCatalogue: Boolean, builtIn: Boolean, hasMap: Boolean): Int? = when {
    haveCatalogue || !builtIn -> null
    hasMap -> R.string.regions_builtin
    else -> R.string.regions_builtin_no_map
}

/**
 * One part of an expanded region: its name, its state and size, an optional note, and its actions under them. With
 * [toggle] the part is a choice for the region's first download instead (the offline map's tick).
 */
@Composable
private fun RegionPart(
    title: String, sub: String, note: String? = null,
    toggle: Boolean? = null, onToggle: (Boolean) -> Unit = {}, enabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (toggle != null) Modifier.tapShape().toggleable(toggle, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (toggle != null) Checkbox(toggle, onCheckedChange = null, enabled = enabled)
        }
        if (note != null) Text(note, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}
