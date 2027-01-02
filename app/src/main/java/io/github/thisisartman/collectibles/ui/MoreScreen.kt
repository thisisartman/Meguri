package io.github.thisisartman.collectibles.ui

import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Backup
import io.github.thisisartman.collectibles.photo.CardPictures
import io.github.thisisartman.collectibles.data.CollectiblesDb
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.CollectionType
import io.github.thisisartman.collectibles.photo.PhotoStore
import io.github.thisisartman.collectibles.data.Photo
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import android.provider.DocumentsContract
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.content.Intent
import android.widget.Toast
import io.github.thisisartman.collectibles.data.AutoBackup
import io.github.thisisartman.collectibles.data.BackupError
import io.github.thisisartman.collectibles.data.BackupInfo
import io.github.thisisartman.collectibles.data.BackupRestore
import io.github.thisisartman.collectibles.data.CurrentCounts
import io.github.thisisartman.collectibles.data.DataJob
import io.github.thisisartman.collectibles.data.DataStep
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.material3.SegmentedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.thisisartman.collectibles.BuildConfig
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.CatalogAndBackup
import io.github.thisisartman.collectibles.debug.FileLog
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import io.github.thisisartman.collectibles.data.ListImport
import io.github.thisisartman.collectibles.data.PlaceList
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class MoreViewModel @Inject constructor(
    val io: CatalogAndBackup,
    val restore: BackupRestore,
    /** A photo file's photos added to what is here (#188). */
    val photoFile: io.github.thisisartman.collectibles.data.PhotoImport,
    val auto: AutoBackup,
    val log: FileLog,
    private val db: CollectiblesDb,
    /** Runs long work for the life of the app, so leaving Settings does not cancel it (finding 32). */
    val work: SettingsWork,
    /** Back up now, Restore and Add photos from a file: how far, and how the last one went (#217). */
    val jobs: DataJobs,
    /** Region packs (0.5): the catalogue and offline map per prefecture, downloaded. */
    val packs: io.github.thisisartman.collectibles.data.RegionPacks,
    /** Region downloads, one at a time (#321): held for the life of the app, so the queue outlives this page. */
    val downloads: RegionDownloads,
    /** Custom spots whose place a region brought, asked on that region's row (owner, 2027-01-02). */
    private val collection: io.github.thisisartman.collectibles.data.CollectionRepository,
) : ViewModel() {
    fun run(block: suspend () -> Unit) { work.launch(block) }

    val customOffers get() = collection.customOffers

    fun answerCustom(m: io.github.thisisartman.collectibles.data.CustomSpots.Match, merge: Boolean) = run { collection.answerCustomMatch(m, merge) }

    /** The pack index: the last one read, then refreshed from the server when Catalogue opens. */
    val packIndex = downloads.index
    /** True while the index is being read; false with no index means no connection. */
    val packIndexLoading = downloads.indexLoading
    /** The prefecture being downloaded and how far (0 to 1), or null. */
    val packProgress = downloads.progress
    /** A failed download, said once on the Catalogue page. */
    val packError = downloads.error

    fun refreshPackIndex() = downloads.refreshIndex()

    /** Queues a prefecture's download: its main catalogue packs, and its map when [withMap] (#321). */
    fun downloadPrefecture(prefecture: String, withMap: Boolean) = downloads.add(listOf(RegionJob(prefecture, withMap)))

    fun removePrefecture(prefecture: String, context: android.content.Context) = run {
        val index = packIndex.value ?: return@run
        suspend fun codes() = db.dao().allItems().filter { it.type == ItemType.MANHOLE_CARD && it.prefecture == prefecture }.mapNotNull { it.code }.toSet()
        val before = codes()
        packs.remove(prefecture, index)
        // The pictures of cards that went with the region go too; those of cards you kept stay (#321)
        CardPictures.remove(context.applicationContext, before - codes())
        refresh()
    }

    /**
     * What Remove would take from [prefecture], said before it happens (Poco run 2026-12-08: removing a region that
     * came with the app dropped 17 stamps from My Book with no number in the dialog): the places that would go, and
     * whether the region came inside the app.
     */
    suspend fun removeImpact(prefecture: String): Pair<Int, Boolean> {
        val types = packIndex.value?.of(prefecture).orEmpty()
            .filter { it.id in packs.installed.value }.mapNotNull { it.type }.toSet()
        return io.countUntouched(prefecture, types) to (prefecture in io.bundledPrefectures())
    }

    /** Takes only the offline map of [prefecture] off the phone (#321). */
    fun removeMap(prefecture: String) = run {
        val index = packIndex.value ?: return@run
        packs.removeMap(prefecture, index)
    }

    /** For the onboarding's region list: counts from the pack index, or the catalogue inside the app without a connection. */
    suspend fun regionCounts(): Map<String, Map<ItemType, Int>> {
        val index = packs.fetchIndex()?.also { packIndex.value = it } ?: return io.bundledPrefectures()
        return index.packs.filter { !it.isMap && it.core && it.type != null }
            .groupBy { it.prefecture }.mapValues { (_, l) -> l.associate { it.type!! to it.items } }
    }

    /**
     * The onboarding's Load: the chosen prefectures' main packs and, when ticked, their offline maps (#135), or the catalogue inside
     * the app when the pack server can't be reached. Returns false when a pack did not install.
     *
     * It runs in the app-wide work scope, not the caller's: the onboarding sheet leaves the screen as soon as the first
     * pack fills the catalogue, and its own scope used to cancel every pack after that one (#134).
     */
    /** Size of the offline maps of [regions], from the list of downloads; null until it is in. */
    fun mapBytes(regions: Set<String>): Long? = packIndex.value?.packs?.filter { it.isMap && it.prefecture in regions }?.sumOf { it.bytes }

    suspend fun loadRegions(regions: Set<String>, withMap: Boolean = false): Boolean {
        val done = kotlinx.coroutines.CompletableDeferred<Boolean>()
        work.launch {
            val ok = runCatching {
                val index = packIndex.value ?: packs.fetchIndex()
                if (index == null) { io.importBundled(regions); true }
                else packs.install(index.packs.filter { (if (it.isMap) withMap else it.core) && it.prefecture in regions }).isSuccess
            }.getOrDefault(false)
            if (!ok) runCatching { log.w("Packs", "First-run load incomplete for $regions") }
            done.complete(ok)
        }
        return done.await()
    }

    /** Card codes of the manhole cards loaded on this phone (for #53's picture download). */
    /** Prefecture -> how many items of each category are loaded (Catalogue pages). */
    val catalogue = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Map<ItemType, Int>>>(emptyMap())
    /** Names of the categories the person added (Settings list summary). */
    val customNames = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
    val findCount = kotlinx.coroutines.flow.MutableStateFlow(0)
    fun refresh() {
        viewModelScope.launch {
            // One read of the items serves every count below (#269 P1: it read them three times)
            val all = db.dao().allItems()
            // A place list's entries (#326) are not a region's, even with a prefecture
            catalogue.value = all.filter { it.prefecture != null && !PlaceList.isListKey(it.catalogKey) }
                .groupBy { it.prefecture!! }.toSortedMap()
                .mapValues { (_, l) -> l.groupingBy { it.type }.eachCount() }
            listCounts.value = all.filter { PlaceList.isListKey(it.catalogKey) }
                .mapNotNull { it.customTypeId }.groupingBy { it }.eachCount()
            // Your own categories only; sub-categories (Limited edition) sit under a category, not beside it
            customNames.value = db.dao().allCollectionTypes().filter { it.parentType == null }.map { it.name }
            findCount.value = db.dao().findTotal()
            // By your own category id, by sub-category id and by built-in type name (Settings > Categories, grouped)
            customCounts.value = all.mapNotNull { it.customTypeId }.groupingBy { it }.eachCount() +
                all.mapNotNull { it.subTypeId }.groupingBy { it }.eachCount() +
                all.filter { it.type != ItemType.CUSTOM }.groupingBy { it.type.name }.eachCount()
            cardCodesByPrefecture.value = all
                .filter { it.type == ItemType.MANHOLE_CARD && it.prefecture != null && it.code != null }
                .groupBy({ it.prefecture!! }, { it.code!! })
        }
    }

    /** Your place lists (#326): category id -> how many of its entries came from a list file. */
    val listCounts = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Int>>(emptyMap())

    suspend fun importList(uri: android.net.Uri): Result<ListImport> =
        runCatching { io.importList(uri) }.also { r ->
            r.exceptionOrNull()?.let { if (it !is kotlinx.coroutines.CancellationException) log.e("Lists", "Import failed", it) }
            refresh()
        }

    fun removeList(typeId: String) = run { io.removeList(typeId); refresh() }

    suspend fun exportCategory(typeId: String, uri: android.net.Uri): Result<Int> =
        runCatching { io.exportCategory(typeId, uri) }.onFailure { log.e("Lists", "Export failed", it) }

    suspend fun saveListTemplate(uri: android.net.Uri): Result<Unit> =
        runCatching { io.saveListTemplate(uri) }.onFailure { log.e("Lists", "Saving the template failed", it) }

    /** Prefecture -> the codes of its manhole cards on this phone, for each region's card pictures (#321). */
    val cardCodesByPrefecture = kotlinx.coroutines.flow.MutableStateFlow<Map<String, List<String>>>(emptyMap())

    /** Your own categories, live, and how many items each has (Settings > Categories). */
    val customTypes = db.dao().observeCollectionTypes()
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())
    val customCounts = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Int>>(emptyMap())

    fun saveCategory(t: CollectionType) = viewModelScope.launch {
        db.dao().upsertCollectionType(t.copy(name = t.name.trim()))
        log.i("Categories", "Saved category ${t.id}")
        refresh()
    }

    /** A category of your own in [groupKey] (stamps, cards; null = Your own). */
    fun addCategory(name: String, color: Long, icon: String, hasCost: Boolean, groupKey: String? = null) = saveCategory(
        CollectionType(
            id = java.util.UUID.randomUUID().toString(), name = name, color = color, icon = icon, hasCost = hasCost,
            createdAt = System.currentTimeMillis(), groupKey = groupKey,
        ),
    )

    /** A sub-category under [parent]: a built-in type's name (EKITAG) or your own category's id. */
    fun addSub(name: String, parent: String) = saveCategory(
        CollectionType(
            id = java.util.UUID.randomUUID().toString(), name = name, color = 0xFFE0B252, icon = "collect", hasCost = false,
            createdAt = System.currentTimeMillis(), parentType = parent,
        ),
    )

    /** Removes a category or sub-category only when nothing is in it; a category goes with its sub-categories, all empty. */
    fun removeCategory(id: String) = viewModelScope.launch {
        val items = db.dao().allItems()
        val subs = db.dao().allCollectionTypes().filter { it.parentType == id }.map { it.id }
        val used = (subs + id).toSet()
        if (items.none { it.customTypeId in used || it.subTypeId in used }) {
            (subs + id).forEach { db.dao().deleteCollectionType(it) }
            log.i("Categories", "Removed category $id with ${subs.size} sub-categories")
        }
        refresh()
    }

    /** Photos kept in Meguri, by collectible then by what the photo shows. */
    data class PhotoLine(val kindLabel: Int, val count: Int, val bytes: Long)
    data class PhotoGroup(val type: ItemType, val customName: String?, val lines: List<PhotoLine>)
    data class PhotoSummary(val groups: List<PhotoGroup>, val kept: Int, val bytes: Long, val linked: Int, val missing: Int)
    val photos = kotlinx.coroutines.flow.MutableStateFlow<PhotoSummary?>(null)

    /**
     * Keeps [photos] current while the caller runs (the Your Photos row or page on screen): read again after every
     * photo added, edited or removed (S24 run, finding 9: it was read once and went stale).
     */
    suspend fun watchPhotos(context: android.content.Context) {
        val app = context.applicationContext
        db.dao().observePhotoTotal().collectLatest { photos.value = photoSummary(app) }
    }

    private suspend fun photoSummary(context: android.content.Context): PhotoSummary =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val items = db.dao().allItems().associateBy { it.id }
            val itemOfFind = db.dao().allFinds().associate { it.id to it.itemId }
            val names = db.dao().allCollectionTypes().associate { it.id to it.name }
            val all = db.dao().allPhotos()
            val kept = all.filter { PhotoStore.isApp(it.contentUri) }
            fun size(p: Photo) =
                PhotoStore.file(context, p.contentUri).length()
            val groups = kept.mapNotNull { p -> itemOfFind[p.acquisitionId]?.let { items[it] }?.let { it to p } }
                .groupBy { (item, _) -> item.type to (if (item.type == ItemType.CUSTOM) item.customTypeId else null) }
                .toList()
                .sortedWith(compareBy({ it.first.first.ordinal }, { names[it.first.second] ?: "" }))
                .map { (key, list) ->
                    val lines = list.groupBy { (item, p) -> kindLabel(item.type, p.role) }
                        .map { (label, ps) -> PhotoLine(label, ps.size, ps.sumOf { size(it.second) }) }
                        .sortedByDescending { it.count }
                    PhotoGroup(key.first, key.second?.let { names[it] }, lines)
                }
            PhotoSummary(groups, kept.size, kept.sumOf { size(it) }, all.size - kept.size, all.count { it.missing })
        }

    suspend fun cardCodes(): List<String> = db.dao().allItems()
        .filter { it.type == ItemType.MANHOLE_CARD }.mapNotNull { it.code }

    /** Card pictures being downloaded: done and total, or null when idle. Held by [work], so it survives leaving Settings. */
    val cardProgress = work.cardProgress
    /** The prefecture whose card pictures are downloading, or null (#321). */
    val cardRegion = work.cardRegion

    /** Downloads the missing card pictures: every card's, or only [prefecture]'s (#321). */
    fun downloadCards(context: android.content.Context, prefecture: String? = null) {
        val app = context.applicationContext
        val codes: suspend () -> List<String> = {
            if (prefecture == null) cardCodes()
            else db.dao().allItems().filter { it.type == ItemType.MANHOLE_CARD && it.prefecture == prefecture }.mapNotNull { it.code }
        }
        work.downloadCards({ progress -> CardPictures.download(app, codes(), progress) }, prefecture) { r ->
            log.i("Cards", "Card pictures: ${r.downloaded} downloaded, ${r.notOnSite} not on the site yet, ${r.failed} failed")
            val text = app.getString(SettingsWork.cardsDoneMessage(r), r.downloaded, r.failed)
            work.say(
                if (r.notOnSite == 0) text
                else text + " " + app.resources.getQuantityString(R.plurals.cards_not_on_site, r.notOnSite, r.notOnSite),
            )
        }
    }
}

@Composable
fun MoreScreen(
    snackbar: SnackbarHostState, onLogs: () -> Unit, onBack: () -> Unit = {},
    /** Photos to sort on the share page (#206): a photo file's photos that its list doesn't name. */
    onReview: (List<android.net.Uri>) -> Unit = {},
    vm: MoreViewModel = hiltViewModel(),
    /** On a tablet (#151): what shows behind Settings' sheet (the map). */
    backdrop: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val ja = isJapanese()
    val scope = rememberCoroutineScope()
    val failText = stringResource(R.string.more_backup_failed)

    // The work below runs in the app's scope (finding 32): it reads words from the app, not this page, and its result
    // goes to the app frame's snackbar, so both still work after Settings has closed
    val app = context.applicationContext
    // Back up now asks each time, with photos or without (finding 31); saveable, so the file picker can come back to it
    var withPhotos by rememberSaveable { mutableStateOf(true) }
    var askBackup by remember { mutableStateOf(false) }
    val busyText = stringResource(R.string.job_busy)
    // One of Back up now, Restore and Add photos runs at a time (#217): the rows wait while one runs
    val running by vm.jobs.running.collectAsState()
    val jobResults by vm.jobs.results.collectAsState()
    fun fileName(uri: android.net.Uri) = runCatching { androidx.documentfile.provider.DocumentFile.fromSingleUri(app, uri)?.name }.getOrNull()
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!vm.jobs.start(DataJob.BACKUP)) { vm.work.say(busyText); return@rememberLauncherForActivityResult }
        val photos = withPhotos
        vm.run {
            val name = fileName(uri)
            val msg = runCatching { vm.io.exportBackup(uri, photos, vm.jobs::report) }
                .map {
                    vm.jobs.finish(DataResult(DataJob.BACKUP, true, System.currentTimeMillis(), it.finds, it.photoFiles, name))
                    val counts = countsText(app.resources, it.finds, it.items)
                    if (name != null) app.getString(R.string.more_backup_done_named, name, counts) else app.getString(R.string.more_backup_done, counts)
                }
                .getOrElse {
                    vm.log.e("Backup", "Export failed", it)
                    vm.jobs.finish(DataResult(DataJob.BACKUP, false, System.currentTimeMillis(), file = name))
                    failText
                }
            vm.work.say(msg)
        }
    }
    // Two buttons and a switch (#163): the photos are a setting of the one backup, not a third button
    var includePhotos by remember { mutableStateOf(true) }
    if (askBackup) AlertDialog(
        onDismissRequest = { askBackup = false },
        title = { Text(stringResource(R.string.more_backup)) },
        text = {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .tapShape().toggleable(value = includePhotos, role = Role.Switch, onValueChange = { includePhotos = it }),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.backup_include_photos), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.backup_include_photos_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = includePhotos, onCheckedChange = null)
            }
        },
        confirmButton = {
            TextButton(onClick = { askBackup = false; withPhotos = includePhotos; saveBackup.launch(backupFileName(photos = includePhotos)) }) {
                Text(stringResource(R.string.backup_save))
            }
        },
        dismissButton = { TextButton(onClick = { askBackup = false }) { Text(stringResource(R.string.cancel)) } },
    )
    val openCatalog = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.run {
            val r = runCatching { vm.io.importCatalog(uri) }
            vm.work.say(catalogueMessage(app, r))
            // A prefecture the file brought gets its row on Catalogue straight away (#321)
            vm.refresh()
        }
    }
    // The place list template (#326), saved from Help
    val saveTemplate = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.run {
            val r = vm.saveListTemplate(uri)
            vm.work.say(if (r.isSuccess) app.getString(R.string.lists_saved, LIST_TEMPLATE_FILE) else app.getString(R.string.lists_save_failed))
        }
    }
    var pendingRestore by remember { mutableStateOf<PendingRestore?>(null) }
    var autoTick by remember { mutableIntStateOf(0) }
    var relinkPending by remember { mutableStateOf(vm.restore.relinkPending) }
    val restoreDone = stringResource(R.string.more_restore_done)
    val restoreFailed = stringResource(R.string.more_restore_failed)
    val notBackup = stringResource(R.string.more_restore_not_backup)
    val newer = stringResource(R.string.more_restore_newer)
    val damaged = stringResource(R.string.more_restore_damaged)
    val changedMeanwhile = stringResource(R.string.more_restore_changed)
    val noSpace = stringResource(R.string.more_restore_no_space)

    // The chosen backup's name, for the Restore row's last result (#217)
    var restoreName by rememberSaveable { mutableStateOf<String?>(null) }
    fun restoreFailedAt(name: String?) =
        vm.jobs.finish(DataResult(DataJob.RESTORE, false, System.currentTimeMillis(), file = name))

    fun runRestore(info: BackupInfo) {
        val name = restoreName
        if (!vm.jobs.start(DataJob.RESTORE)) { vm.work.say(busyText); return }
        vm.run {
            runCatching { vm.restore.restore(info, vm.jobs::report) }
                .onSuccess {
                    vm.jobs.finish(DataResult(DataJob.RESTORE, true, System.currentTimeMillis(), it.finds, it.photos, name))
                    Toast.makeText(app, restoreDone.format(countsText(app.resources, it.finds, it.items)), Toast.LENGTH_LONG).show()
                    // Back to a fresh start: no screen may still point at a row that is gone.
                    app.packageManager.getLaunchIntentForPackage(app.packageName)?.let { launch ->
                        app.startActivity(Intent.makeRestartActivityTask(launch.component))
                    }
                }
                .onFailure {
                    vm.log.e("Restore", "Restore failed", it)
                    restoreFailedAt(name)
                    // Something collected or changed while the safety copy was saved (#260): kept, and nothing replaced
                    vm.work.say(
                        when (it) {
                            is BackupError.ChangedMeanwhile -> changedMeanwhile
                            is BackupError.NoSpace -> noSpace
                            else -> restoreFailed
                        },
                    )
                }
        }
    }
    val askPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingRestore?.let { p -> pendingRestore = null; runRestore(p.info) } ?: vm.run {
            vm.restore.relinkPhotos()
            relinkPending = vm.restore.relinkPending
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!vm.jobs.start(DataJob.RESTORE, DataStep.READING)) { vm.work.say(busyText); return@rememberLauncherForActivityResult }
        val name = fileName(uri)
        restoreName = name
        vm.run {
            runCatching { PendingRestore(vm.restore.inspect(uri), vm.restore.currentCounts()) }
                .onSuccess { vm.jobs.pause(); pendingRestore = it }
                .onFailure {
                    vm.log.w("Restore", "Backup refused: ${it.message}", it)
                    restoreFailedAt(name)
                    vm.work.say(
                        when (it) {
                            is BackupError.NewerVersion -> newer
                            is BackupError.NotABackup -> notBackup
                            is BackupError.Damaged -> damaged
                            is BackupError.NoSpace -> noSpace
                            else -> restoreFailed
                        },
                    )
                }
        }
    }
    // Add from a backup (#209): the same file and checks as Restore; adds, and asks where the two differ
    var pendingMerge by remember { mutableStateOf<PendingMerge?>(null) }
    var mergePicking by remember { mutableStateOf(false) }
    var mergeName by rememberSaveable { mutableStateOf<String?>(null) }
    val mergeDone = stringResource(R.string.merge_done)
    val mergeFailed = stringResource(R.string.merge_failed)
    fun mergeFailedAt(name: String?) = vm.jobs.finish(DataResult(DataJob.MERGE, false, System.currentTimeMillis(), file = name))
    fun cancelMerge() {
        pendingMerge?.let { vm.restore.discard(it.info) }
        pendingMerge = null
        mergePicking = false
    }
    fun runMerge(p: PendingMerge, picks: Map<String, io.github.thisisartman.collectibles.data.MergePick>) {
        pendingMerge = null
        mergePicking = false
        val name = mergeName
        if (!vm.jobs.start(DataJob.MERGE, DataStep.COPY)) { vm.restore.discard(p.info); vm.work.say(busyText); return }
        vm.run {
            runCatching { vm.restore.merge(p.info, picks, vm.jobs::report) }
                .onSuccess {
                    vm.jobs.finish(DataResult(DataJob.MERGE, true, System.currentTimeMillis(), it.finds, it.photos, name))
                    if (it.photosLeftToFind) relinkPending = vm.restore.relinkPending
                    vm.work.say(
                        if (it.finds + it.items + it.photos == 0) app.resources.getQuantityString(R.plurals.merge_fills, it.filled, it.filled)
                        else mergeDone.format(countsText(app.resources, it.finds, it.items, it.photos)),
                    )
                }
                .onFailure {
                    vm.log.e("Merge", "Add from a backup failed", it)
                    mergeFailedAt(name)
                    vm.work.say(if (it is BackupError.NoSpace) noSpace else mergeFailed)
                }
        }
    }
    val openMerge = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!vm.jobs.start(DataJob.MERGE, DataStep.READING)) { vm.work.say(busyText); return@rememberLauncherForActivityResult }
        val name = fileName(uri)
        mergeName = name
        vm.run {
            runCatching {
                val info = vm.restore.inspect(uri)
                try { PendingMerge(info, vm.restore.planMerge(info)) } catch (e: Exception) { vm.restore.discard(info); throw e }
            }
                .onSuccess { vm.jobs.pause(); pendingMerge = it }
                .onFailure {
                    vm.log.w("Merge", "Backup refused: ${it.message}", it)
                    mergeFailedAt(name)
                    vm.work.say(
                        when (it) {
                            is BackupError.NewerVersion -> newer
                            is BackupError.NotABackup -> notBackup
                            is BackupError.Damaged -> damaged
                            is BackupError.NoSpace -> noSpace
                            else -> mergeFailed
                        },
                    )
                }
        }
    }
    pendingMerge?.let { p ->
        if (mergePicking) MergeConflictScreen(
            p.plan.conflicts,
            backupPicture = { id -> vm.restore.backupPicture(p.info, id) },
            onCancel = { cancelMerge() },
            onAdd = { picks -> runMerge(p, picks) },
        ) else MergeDialog(
            p.plan,
            onCancel = { cancelMerge() },
            onNext = { mergePicking = true },
            onAdd = { runMerge(p, emptyMap()) },
        )
    }
    // A photo file (#188): read and shown first, then added on "Add"; nothing is replaced
    var pendingPhotoFile by remember { mutableStateOf<io.github.thisisartman.collectibles.data.PhotoFileInfo?>(null) }
    val photoFileNot = stringResource(R.string.photo_file_not)
    val photoFileFailed = stringResource(R.string.photo_file_failed)
    val photoFileDone = stringResource(R.string.photo_file_done)
    val photoFileSomeFailed = stringResource(R.string.photo_file_some_failed)
    var photoFileName by rememberSaveable { mutableStateOf<String?>(null) }
    fun photoFileFailedAt(name: String?) =
        vm.jobs.finish(DataResult(DataJob.PHOTO_FILE, false, System.currentTimeMillis(), file = name))
    val openPhotoFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!vm.jobs.start(DataJob.PHOTO_FILE, DataStep.READING)) { vm.work.say(busyText); return@rememberLauncherForActivityResult }
        val name = fileName(uri)
        photoFileName = name
        vm.run {
            runCatching { vm.photoFile.inspect(uri) }
                .onSuccess { vm.jobs.pause(); pendingPhotoFile = it }
                .onFailure {
                    vm.log.w("PhotoFile", "Photo file refused: ${it.message}", it)
                    photoFileFailedAt(name)
                    vm.work.say(if (it is io.github.thisisartman.collectibles.data.PhotoFileError) photoFileNot else photoFileFailed)
                }
        }
    }
    pendingPhotoFile?.let { info ->
        val p = info.plan
        // "Add as your own stamp here" ticked, by route (#296); off until you tick it
        val accepted = remember(info) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
        val ja = isJapanese()
        AlertDialog(
            onDismissRequest = { pendingPhotoFile = null; vm.photoFile.discard(info) },
            title = { Text(stringResource(R.string.photo_file_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (info.rows.isNotEmpty()) Text(stringResource(R.string.photo_file_body, p.photos, p.toItems, p.newItems + accepted.count { it.value }))
                    if (p.missing.isNotEmpty()) Text(stringResource(R.string.photo_file_missing, p.missing.size))
                    if (info.problems.isNotEmpty()) Text(stringResource(R.string.photo_file_problems, info.problems.size))
                    // Photos the list doesn't name (#206): read on the phone next, on the same page as photos shared at once
                    if (info.unlisted.isNotEmpty()) Text(pluralStringResource(R.plurals.photo_file_unlisted, info.unlisted.size, info.unlisted.size))
                    // Where a Place's stamp or goshuin goes (#296): the thing there, or your own one made there on a tick
                    info.routes.forEach { r -> PlaceRouteLine(r, ja, accepted[r.key] == true) { accepted[r.key] = it } }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingPhotoFile = null
                    val name = photoFileName
                    val later = vm.photoFile.keepUnlisted(info)
                    if (info.rows.isEmpty()) { vm.photoFile.discard(info); onReview(later); return@TextButton }
                    if (!vm.jobs.start(DataJob.PHOTO_FILE, DataStep.COPY)) { vm.photoFile.discard(info); vm.work.say(busyText); return@TextButton }
                    vm.run {
                        runCatching { vm.photoFile.add(info, vm.jobs::report, accepted.filterValues { it }.keys, ja) }
                            .onSuccess { r ->
                                vm.jobs.finish(DataResult(DataJob.PHOTO_FILE, true, System.currentTimeMillis(), photos = r.added, file = name))
                                vm.work.say(photoFileDone.format(r.added, r.newItems, r.alreadyThere) + if (r.failed > 0) " " + photoFileSomeFailed.format(r.failed) else "")
                                if (later.isNotEmpty()) onReview(later)
                            }
                            .onFailure {
                                vm.log.e("PhotoFile", "Adding a photo file failed", it)
                                photoFileFailedAt(name)
                                vm.work.say(photoFileFailed)
                            }
                    }
                }) { Text(stringResource(if (info.rows.isEmpty()) R.string.photo_file_next else R.string.photo_file_add)) }
            },
            dismissButton = { TextButton(onClick = { pendingPhotoFile = null; vm.photoFile.discard(info) }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    // One Restore backup row (#300, owner 2026-12-01) in place of Restore from a backup, Add from a backup and Add
    // photos from a file: it asks which, then opens that one's file picker. Each way keeps its own checks and dialogs
    var askRestore by remember { mutableStateOf(false) }
    if (askRestore) RestoreChoiceDialog(
        onDismiss = { askRestore = false },
        onPick = { job ->
            askRestore = false
            val types = arrayOf("application/zip", "application/octet-stream", "*/*")
            when (job) {
                DataJob.MERGE -> openMerge.launch(types)
                DataJob.PHOTO_FILE -> openPhotoFile.launch(types)
                else -> openBackup.launch(types)
            }
        },
    )
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { vm.auto.enable(uri); autoTick++ }
    }
    // One file, replaced each week: how Google Drive works through Android's own picker (0.6)
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) { vm.auto.enableFile(uri); autoTick++ }
    }
    var askWhere by remember { mutableStateOf(false) }
    var editServer by remember { mutableStateOf(false) }
    if (askWhere) WhereDialog(
        onPick = { w ->
            askWhere = false
            when (w) {
                AutoBackup.Where.FOLDER -> pickFolder.launch(STARTING_FOLDER)
                AutoBackup.Where.FILE -> pickFile.launch(if (BuildConfig.DEBUG) "meguri-dev-backup.zip" else "meguri-backup.zip")
                AutoBackup.Where.SERVER -> editServer = true
            }
        },
        onDismiss = { askWhere = false },
    )
    if (editServer) ServerDialog(
        saved = remember { vm.auto.server.login },
        onSaved = { login -> vm.auto.server.save(login); vm.auto.enableServer(); editServer = false; autoTick++ },
        onRemove = if (vm.auto.server.address != null) ({
            if (vm.auto.where == AutoBackup.Where.SERVER) vm.auto.disable()
            vm.auto.server.forget(); editServer = false; autoTick++
        }) else null,
        onDismiss = { editServer = false },
    )
    val noServerBackups = stringResource(R.string.restore_server_none)
    fun restoreFromServer() {
        if (!vm.jobs.start(DataJob.RESTORE, DataStep.READING)) { vm.work.say(busyText); return }
        restoreName = null
        vm.run {
            runCatching {
                val newest = vm.auto.serverBackups().firstOrNull()
                if (newest == null) { vm.jobs.pause(); vm.work.say(noServerBackups); return@run }
                restoreName = newest.name
                val uri = vm.auto.downloadFromServer(newest.name)
                val info = try { vm.restore.inspect(uri) } finally { vm.auto.clearServerDownload() }
                PendingRestore(info, vm.restore.currentCounts())
            }.onSuccess { vm.jobs.pause(); pendingRestore = it }.onFailure {
                vm.log.w("Restore", "Server restore refused: ${it.javaClass.simpleName}")
                restoreFailedAt(restoreName)
                vm.work.say(
                    when (it) {
                        is BackupError.NoSpace -> noSpace
                        is BackupError -> notBackup
                        else -> restoreFailed
                    },
                )
            }
        }
    }

    // The worker runs in the background: redraw the status line when it finishes.
    DisposableEffect(Unit) {
        val listener = vm.auto.listen { autoTick++ }
        onDispose { vm.auto.stopListening(listener) }
    }

    pendingRestore?.let { p ->
        RestoreDialog(
            p,
            onCancel = { vm.restore.discard(p.info); pendingRestore = null },
            onConfirm = {
                if (p.info.photos > 0 && !vm.restore.hasPhotoAccess()) {
                    askPhotos.launch(BackupRestore.photoPermission())
                } else {
                    pendingRestore = null
                    runRestore(p.info)
                }
            },
        )
    }
    // Settings as a short list of sections, each its own page (owner's pick B, #71, 2026-11-07). The dialogs and
    // file pickers above stay here, so each section's rows work exactly as before.
    // A button elsewhere can open one page straight away (empty My book's "Download a region")
    var section by rememberSaveable { mutableStateOf<String?>(MoreStart.take()) }
    // The tour's backup step opens Data & backup (#236)
    LaunchedEffect(Tour.section) { Tour.section?.let { section = it; Tour.section = null } }
    // The region pack update notification opens Catalogue also when Settings is already open (#394)
    LaunchedEffect(MoreStart.now) { MoreStart.now?.let { section = it; MoreStart.now = null; MoreStart.take() } }
    // Tablets (#151): sideways the list and a page show side by side (Appearance until you pick another), the page's
    // section highlighted in the list; upright the list or a page, in a sheet as tall as its content
    val wide = rememberWideLayout()
    val shownPage = if (wide == null) section else WideLayout.paneDetail(section, SettingsPages.all, wide.singlePane)
    val highlight = if (wide != null && !wide.singlePane) SettingsPages.topOf(shownPage) else null
    // Back goes up one level; sideways a section is already beside the list, so there Back leaves Settings
    androidx.activity.compose.BackHandler(
        enabled = if (wide == null) section != null else WideLayout.paneBackInside(wide.singlePane, shownPage != null, parentOf(shownPage) != null),
    ) { section = parentOf(shownPage) }
    val autoWhere = remember(autoTick) { vm.auto.where }
    val autoOn = autoWhere != null
    val autoLast = remember(autoTick) { vm.auto.lastSuccessMs }
    val autoFailed = remember(autoTick) { vm.auto.lastFailed }
    val autoProblem = remember(autoTick) { vm.auto.lastProblem }
    val autoSub = when {
        !autoOn -> stringResource(R.string.more_auto_sub_off)
        // The same words as the failure notice (#363)
        autoFailed -> stringResource(io.github.thisisartman.collectibles.alerts.BackupNotices.problemText(autoProblem))
        else -> autoLast?.let { stringResource(R.string.more_auto_sub_last, dateTimeText(it)) }
            ?: stringResource(R.string.more_auto_sub_on)
    }
    val titles = mapOf(
        S_COLLECTIONS to stringResource(R.string.cat_yours),
        S_ALERTS to stringResource(R.string.settings_alerts),
        S_NOTIFY to stringResource(R.string.notify_title),
        S_DATA to stringResource(R.string.settings_data),
        S_LOOK to stringResource(R.string.settings_look),
        S_CATALOGUE to stringResource(R.string.settings_catalogue),
        S_HELP to stringResource(R.string.settings_help),
        S_ABOUT to stringResource(R.string.more_about),
        S_ALERT_CATS to stringResource(R.string.alerts_categories),
        S_SOURCES to stringResource(R.string.about_sources),
        S_ART to stringResource(R.string.about_art),
        S_INSPIRED to stringResource(R.string.about_inspired),
        S_LICENCES to stringResource(R.string.about_licences),
        S_PRIVACY to stringResource(R.string.about_privacy),
        S_CHANGELOG to changelogTitle(),
        S_WEEKLY to stringResource(R.string.more_auto),
        S_PHOTOS to stringResource(R.string.photos_kept),
        S_SHORTCUTS to stringResource(R.string.help_shortcuts),
        S_WHATS_NEW to stringResource(R.string.help_whats_new),
        S_INSTALL_HELP to stringResource(R.string.install_help_title),
    )
    // What's new: a dialog on a phone; on a tablet its own Settings page (#300), beside the list when held sideways
    var whatsNew by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf(false) }
    if (feedback) FeedbackSheet(logFiles = { vm.log.files() }, onDismiss = { feedback = false })
    // Tablets show it as a Settings page instead (S_WHATS_NEW, #300)
    if (whatsNew && wide == null) WhatsNewDialog(onDismiss = { whatsNew = false }, onMore = { whatsNew = false; section = S_CHANGELOG })
    LaunchedEffect(Unit) { vm.refresh() }
    val catalogue by vm.catalogue.collectAsState()
    val customNames by vm.customNames.collectAsState()
    val findCount by vm.findCount.collectAsState()
    // The list ([page] null) or one page of Settings; a tablet held sideways shows both at once (#151)
    @Composable
    fun ColumnScope.Body(page: String?) {
        when (page) {
            null -> {
                // A newer release, when Check for updates is on (#131): first, where people see it
                UpdateNote(onHelp = { section = S_INSTALL_HELP })
                // Each line says what is inside the section, like Android's own Settings ("Mobile, Wi-Fi, hotspot"), not
                // what is set now (owner, 2026-12-01: "the point of those subtitles is to explain what is inside that
                // category"). Order (owner, 2026-11-09): Appearance, Alerts, Notifications, Data & backup, Help; Catalogue is inside
                // Data & backup (owner, 2026-12-06)
                SectionLine(
                    titles.getValue(S_LOOK),
                    stringResource(if (rememberWideLayout() != null) R.string.settings_sub_look_wide else R.string.settings_sub_look),
                    R.drawable.ic_settings_look, selected = highlight == S_LOOK,
                ) { section = S_LOOK }
                SectionLine(
                    titles.getValue(S_ALERTS), stringResource(R.string.settings_sub_alerts),
                    R.drawable.ic_settings_alerts, selected = highlight == S_ALERTS,
                ) { section = S_ALERTS }
                // The four kinds of notification, each a switch (#228)
                SectionLine(
                    titles.getValue(S_NOTIFY), stringResource(R.string.settings_sub_notify),
                    R.drawable.ic_settings_notifications, selected = highlight == S_NOTIFY,
                ) { section = S_NOTIFY }
                // What is inside, unless the weekly backup failed: that still shows here, as it needs doing something
                val dataLine = if (autoOn && autoFailed) autoSub else stringResource(R.string.settings_sub_data)
                SectionLine(titles.getValue(S_DATA), dataLine, R.drawable.ic_settings_backup, selected = highlight == S_DATA, error = autoOn && autoFailed) { section = S_DATA }
                SectionLine(titles.getValue(S_HELP), stringResource(R.string.settings_sub_help), R.drawable.ic_settings_help, last = true, selected = highlight == S_HELP) { section = S_HELP }
            }
            S_COLLECTIONS -> {
                // Grouped (owner, 2026-12-15, boards 15 A and 17): Stamps (with Ekitag since 2027-01-02), Cards and Your
                // own, each category with its sub-categories listed under it. Built-in categories are listed too, so their sub-categories have a home
                val all by vm.customTypes.collectAsState()
                val counts by vm.customCounts.collectAsState()
                val cats = all.filter { it.parentType == null }
                val subs = all.filter { it.parentType != null }
                var editing by remember { mutableStateOf<CollectionType?>(null) }
                var addingIn by remember { mutableStateOf<io.github.thisisartman.collectibles.data.CollectibleGroup?>(null) }
                var subFor by remember { mutableStateOf<String?>(null) }
                var editingSub by remember { mutableStateOf<CollectionType?>(null) }
                // Folded (owner, 2026-12-15): a category's sub-categories and Add sub-category show when it is opened
                var unfolded by rememberSaveable { mutableStateOf(emptyList<String>()) }
                @Composable
                fun CategoryRow(key: String, icon: Int, tint: androidx.compose.ui.graphics.Color?, name: String, n: Int, onTap: (() -> Unit)?, onPhone: Boolean = false) {
                    val isOpen = key in unfolded
                    fun fold() { unfolded = if (isOpen) unfolded - key else unfolded + key }
                    Row(
                        Modifier.fillMaxWidth().tapShape { if (onTap != null) onTap() else fold() }.heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(
                            androidx.compose.ui.res.painterResource(icon), contentDescription = null,
                            tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
                        androidx.compose.foundation.layout.Row(Modifier.weight(1f), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                            if (onPhone) OnPhoneMark(Modifier.padding(start = 6.dp))
                        }
                        Text("$n", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        androidx.compose.material3.IconButton(onClick = { fold() }) {
                            androidx.compose.material3.Icon(
                                if (isOpen) androidx.compose.material.icons.Icons.Outlined.KeyboardArrowUp else androidx.compose.material.icons.Icons.Outlined.KeyboardArrowDown,
                                contentDescription = stringResource(if (isOpen) R.string.cat_fold else R.string.cat_unfold),
                            )
                        }
                    }
                }
                @Composable
                fun SubRows(parent: String) {
                    if (parent !in unfolded) return
                    io.github.thisisartman.collectibles.data.CollectibleGroups.subsOf(parent, subs).forEach { sub ->
                        Row(
                            Modifier.fillMaxWidth().tapShape { editingSub = sub }.heightIn(min = 48.dp).padding(start = 56.dp, end = 16.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Text(if (isJapanese()) sub.nameJa ?: sub.name else sub.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${counts[sub.id] ?: 0}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(onClick = { subFor = parent }, modifier = Modifier.padding(start = 48.dp).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.sub_add))
                    }
                }
                io.github.thisisartman.collectibles.data.CollectibleGroup.ORDER.forEach { g ->
                    Text(
                        stringResource(groupLabel(g)), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
                    )
                    BookKinds.ORDER.filter { io.github.thisisartman.collectibles.data.CollectibleGroups.of(it) == g }.forEach { type ->
                        CategoryRow(type.name, typeIcon(type), null, stringResource(type.pluralLabel()), counts[type.name] ?: 0, null,
                            onPhone = io.github.thisisartman.collectibles.data.CollectibleGroups.onPhone(type, null))
                        SubRows(type.name)
                    }
                    cats.filter { io.github.thisisartman.collectibles.data.CollectibleGroups.of(it) == g }.forEach { t ->
                        CategoryRow(t.id, customIconRes(t.icon), androidx.compose.ui.graphics.Color(t.color), t.name, counts[t.id] ?: 0, { editing = t },
                            onPhone = io.github.thisisartman.collectibles.data.CollectibleGroups.onPhone(t))
                        SubRows(t.id)
                    }
                    TextButton(onClick = { addingIn = g }, modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.cat_add))
                    }
                    RowDivider()
                }
                editing?.let { t ->
                    NewCollectionDialog(
                        onDismiss = { editing = null },
                        existingNames = cats.filter { it.id != t.id }.map { it.name }.toSet(),
                        initial = t, itemCount = counts[t.id] ?: 0,
                        onRemove = { vm.removeCategory(t.id); editing = null },
                    ) { name, color, icon, hasCost ->
                        vm.saveCategory(t.copy(name = name, color = color, icon = icon, hasCost = hasCost)); editing = null
                    }
                }
                addingIn?.let { g ->
                    NewCollectionDialog(onDismiss = { addingIn = null }, existingNames = cats.map { it.name }.toSet()) { name, color, icon, hasCost ->
                        vm.addCategory(name, color, icon, hasCost, g.key); addingIn = null
                    }
                }
                subFor?.let { parent ->
                    SubCategoryDialog(null, 0, subsOfNames(parent, subs), onDismiss = { subFor = null }, onRemove = null) { name ->
                        vm.addSub(name, parent); subFor = null
                    }
                }
                editingSub?.let { sub ->
                    val n = counts[sub.id] ?: 0
                    SubCategoryDialog(sub, n, subsOfNames(sub.parentType!!, subs) - sub.name, onDismiss = { editingSub = null },
                        onRemove = { vm.removeCategory(sub.id); editingSub = null }) { name ->
                        vm.saveCategory(sub.copy(name = name)); editingSub = null
                    }
                }
            }
            S_ALERTS -> AlertsSection(onCategories = { section = S_ALERT_CATS })
            S_NOTIFY -> {
                val alerts: AlertsViewModel = hiltViewModel()
                val suggestionPerms = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {
                    if (alerts.settings.photoHintsOn) {
                        alerts.settings.photoHintsSeenSec = System.currentTimeMillis() / 1000
                        io.github.thisisartman.collectibles.photo.NewPhotoWatcher.schedule(context)
                    }
                }
                // Each its own Android channel too (#228); off here stops that kind everywhere in the app
                val prefs = io.github.thisisartman.collectibles.alerts.NotifyPrefs
                if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    Note(stringResource(R.string.notify_off_in_phone))
                    MoreRow(stringResource(R.string.notify_open_phone), null) {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                listOf(
                    Triple(io.github.thisisartman.collectibles.alerts.NotifyCategory.ALERTS, R.string.notify_alerts, R.string.notify_alerts_sub),
                    Triple(io.github.thisisartman.collectibles.alerts.NotifyCategory.SUGGESTIONS, R.string.notify_suggestions, R.string.notify_suggestions_sub),
                    Triple(io.github.thisisartman.collectibles.alerts.NotifyCategory.BACKUPS, R.string.notify_backups, R.string.notify_backups_sub),
                    Triple(io.github.thisisartman.collectibles.alerts.NotifyCategory.UPDATES, R.string.notify_updates, R.string.notify_updates_sub),
                ).forEach { (c, title, sub) ->
                    ToggleRow(stringResource(title), stringResource(sub), prefs.on(context, c)) { on ->
                        prefs.set(context, c, on)
                        // Suggestions carries the new-photo hint too (one switch, owner 2026-11-28): on asks for
                        // gallery access, which the hint needs; the after-collect suggestion works without it
                        if (c == io.github.thisisartman.collectibles.alerts.NotifyCategory.SUGGESTIONS) {
                            if (on) suggestionPerms.launch(io.github.thisisartman.collectibles.photo.NewPhotoWatcher.permissions())
                            else io.github.thisisartman.collectibles.photo.NewPhotoWatcher.cancel(context)
                        }
                    }
                }
            }
            S_ALERT_CATS -> AlertCategoriesSection()
            S_LOOK -> {
                // Theme (owner, 2026-11-09): the phone's dark mode, or always light, or always dark; the map follows
                SectionTitle(stringResource(R.string.look_theme))
                val theme = AppLook.theme(context)
                Choice(
                    listOf(R.string.look_theme_phone, R.string.look_theme_light, R.string.look_theme_dark).map { stringResource(it) },
                    AppLook.Theme.entries.indexOf(theme),
                ) { AppLook.setTheme(context, AppLook.Theme.entries[it]) }
                if (AppLook.available()) {
                    SectionTitle(stringResource(R.string.look_colours))
                    var device by remember { mutableStateOf(AppLook.deviceColours(context)) }
                    Choice(listOf(stringResource(R.string.look_colours_meguri), stringResource(R.string.look_colours_wallpaper)), if (device) 1 else 0) {
                        device = it == 1; AppLook.setDeviceColours(context, device)
                    }
                    Note(stringResource(R.string.look_device_colours_sub))
                }
                // Nearby's switch with the names and counts, in place of two icons (#192); off by default
                SectionTitle(stringResource(R.string.look_nearby))
                ToggleRow(
                    stringResource(R.string.look_switch_names), stringResource(R.string.look_switch_names_sub),
                    NearbyPrefs.namesOnSwitch(context),
                ) { NearbyPrefs.setNamesOnSwitch(context, it) }
                // Tablets only (#151): Interface alignment (owner, 2026-12-01, for "Handedness"), the side Nearby's list
                // sits on; My location follows it. A line under it says what it does
                if (rememberWideLayout() != null) {
                    SectionTitle(stringResource(R.string.look_hand))
                    Note(stringResource(R.string.look_hand_sub))
                    val hand = Handedness.hand(context)
                    // As pictures (owner, 2026-12-01): the panel's side with both islands, or the one island when
                    // one-handed mode is on
                    HandPicker(
                        hand, OneHandedMode.on(context),
                        stringResource(R.string.look_hand_left), stringResource(R.string.look_hand_right),
                    ) { Handedness.set(context, it) }
                    // One-handed mode (#306), off by default: every control and the sheet on the side chosen above
                    // The tour's last step on a tablet points at it, scrolled into view first
                    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                    LaunchedEffect(Tour.step) { if (Tour.step == TourStep.ONE_HANDED) { kotlinx.coroutines.delay(300); runCatching { bring.bringIntoView() } } }
                    Column(Modifier.bringIntoViewRequester(bring).tourTarget(TourStep.ONE_HANDED)) {
                        ToggleRow(
                            stringResource(R.string.look_one_handed), stringResource(R.string.look_one_handed_sub),
                            OneHandedMode.on(context),
                        ) {
                            // Sideways Appearance may be showing only as the first page; one pane at a time would
                            // otherwise drop back to the Settings list, so it is chosen first
                            if (section == null) section = S_LOOK
                            OneHandedMode.set(context, it)
                        }
                    }
                }
                SectionTitle(stringResource(R.string.more_language))
                Choice(listOf(stringResource(R.string.more_english), stringResource(R.string.more_japanese)), if (ja) 1 else 0) {
                    // The in-app switch needs Android 13; before that the phone's own language page sets it
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) AppLanguage.set(context, japanese = it == 1)
                    else runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCALE_SETTINGS)) }
                }
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) Note(stringResource(R.string.look_language_old))
            }
            S_DATA -> {
                // Data & backup (#300, owner 2026-12-01): the data first, then its backup. Your own types are data,
                // not anything to do with backup (owner, 2026-11-09: "alerts is just about notifications")
                SectionTitle(stringResource(R.string.data_section))
                MoreRow(
                    stringResource(R.string.cat_yours),
                    (listOf(R.string.group_stamps, R.string.group_cards).map { stringResource(it) } + customNames).joinToString(", "),
                    opens = true,
                ) { section = S_COLLECTIONS }
                val photoSummary by vm.photos.collectAsState()
                LaunchedEffect(Unit) { vm.watchPhotos(context) }
                MoreRow(
                    stringResource(R.string.photos_kept),
                    photoSummary?.let { androidx.compose.ui.res.pluralStringResource(R.plurals.photos_kept_sub, it.kept, it.kept, android.text.format.Formatter.formatShortFileSize(context, it.bytes)) },
                    opens = true,
                ) { section = S_PHOTOS }
                // Regions, offline maps, card pictures and place lists are data too (owner, 2026-12-06)
                MoreRow(stringResource(R.string.settings_catalogue), stringResource(R.string.settings_sub_catalogue), divider = false, opens = true) { section = S_CATALOGUE }
                // Owner, 2026-11-09: weekly backup as a row with its own switch; its details one tap in
                SectionTitle(stringResource(R.string.backup_section))
                // Its own choice each time, not the weekly backup's "Include photos" (finding 31)
                // Each says how its last run went until the next one, and how far it is while it runs (#217)
                // The first time Data & backup opens: Back up now and Weekly backup (#224)
                FirstTip(TipId.BACKUP, modifier = Modifier.tourTarget(TourStep.BACKUP), lines = listOf(TipLine(androidx.compose.material.icons.Icons.Outlined.Backup, stringResource(R.string.more_backup), stringResource(R.string.tip_backup)))) {
                    JobRow(stringResource(R.string.more_backup), stringResource(R.string.backup_now_sub), DataJob.BACKUP, running, jobResults) { askBackup = true }
                }
                SplitSwitchRow(stringResource(R.string.more_auto), autoSub, autoOn, onOpen = { section = S_WEEKLY }, error = autoOn && autoFailed) { on ->
                    if (on) askWhere = true else { vm.auto.disable(); autoTick++ }
                }
                // Restore, Add from a backup and Add photos from a file in one row (#300): it shows whichever of the
                // three is running, else the one that ran last
                JobRow(
                    stringResource(R.string.restore_backup), stringResource(R.string.restore_backup_sub),
                    DataJobText.restoreRowJob(running, jobResults), running, jobResults,
                ) { askRestore = true }
                if (remember(autoTick) { vm.auto.server.address } != null) {
                    MoreRow(stringResource(R.string.restore_server), stringResource(R.string.restore_server_sub), enabled = running == null) { restoreFromServer() }
                }
                if (relinkPending) {
                    MoreRow(stringResource(R.string.more_relink), stringResource(R.string.more_relink_sub)) {
                        askPhotos.launch(BackupRestore.photoPermission())
                    }
                }
            }
            S_WEEKLY -> {
                ToggleRow(stringResource(R.string.more_auto), stringResource(R.string.weekly_explain), autoOn) { on ->
                    if (on) askWhere = true else { vm.auto.disable(); autoTick++ }
                }
                if (autoOn) {
                    // A folder deleted since it was chosen has no name any more: "Folder not found"
                    val whereText = remember(autoTick) {
                        val chosen = when (vm.auto.where) {
                            AutoBackup.Where.FOLDER -> vm.auto.folder
                            AutoBackup.Where.FILE -> vm.auto.file
                            AutoBackup.Where.SERVER -> vm.auto.server.address
                            null -> null
                        }
                        val name = runCatching {
                            when (vm.auto.where) {
                                AutoBackup.Where.FOLDER -> vm.auto.folder?.let { androidx.documentfile.provider.DocumentFile.fromTreeUri(context, it)?.name }
                                AutoBackup.Where.FILE -> vm.auto.file?.let { androidx.documentfile.provider.DocumentFile.fromSingleUri(context, it)?.name }
                                AutoBackup.Where.SERVER -> vm.auto.server.address?.let { android.net.Uri.parse(it).host }
                                null -> null
                            }
                        }.getOrNull()
                        BackupLocation.of(vm.auto.where, chosen != null, name)
                    }
                    val whereValue = stringResource(whereText.res) + (whereText.name?.let { ", $it" } ?: "")
                    MoreRow(stringResource(R.string.where_row), whereValue) {
                        askWhere = true
                    }
                    var photos by remember { mutableStateOf(vm.auto.includePhotos) }
                    ToggleRow(stringResource(R.string.weekly_photos), stringResource(R.string.weekly_photos_sub), photos) {
                        photos = it; vm.auto.includePhotos = it; autoTick++
                    }
                    if (autoWhere == AutoBackup.Where.FILE) {
                        Note(stringResource(R.string.where_file_note))
                    } else {
                        SectionTitle(stringResource(R.string.weekly_keep))
                        var keep by remember { mutableStateOf(vm.auto.keep) }
                        Choice(AutoBackup.KEEP_CHOICES.map { stringResource(R.string.weekly_keep_n, it) }, AutoBackup.KEEP_CHOICES.indexOf(keep)) {
                            keep = AutoBackup.KEEP_CHOICES[it]; vm.auto.keep = keep
                        }
                        Note(stringResource(R.string.weekly_keep_sub))
                    }
                    val startedText = stringResource(R.string.weekly_started)
                    MoreRow(stringResource(R.string.more_auto_now), autoSub) {
                        // Told the last backup was kept (A2): this tap replaces it
                        vm.auto.runNow(force = autoFailed && autoProblem == "fewer")
                        scope.launch { snackbar.showSnackbar(startedText) }
                    }
                }
            }
            S_PHOTOS -> {
                val summary by vm.photos.collectAsState()
                LaunchedEffect(Unit) { vm.watchPhotos(context) }
                val sum = summary
                if (sum == null) Note("…")
                else {
                    Note(stringResource(R.string.photos_kept_note, sum.kept, android.text.format.Formatter.formatShortFileSize(context, sum.bytes)))
                    if (sum.groups.isEmpty()) Note(stringResource(R.string.photos_none))
                    sum.groups.forEach { g ->
                        SectionTitle(g.customName ?: stringResource(g.type.pluralLabel()))
                        g.lines.forEach { l ->
                            InfoRow(
                                stringResource(l.kindLabel),
                                pluralStringResource(R.plurals.photos_count, l.count, l.count) + ", " +
                                    android.text.format.Formatter.formatShortFileSize(context, l.bytes),
                            )
                        }
                    }
                    if (sum.linked > 0) Note(pluralStringResource(R.plurals.photos_linked, sum.linked, sum.linked))
                    if (sum.missing > 0) Note(pluralStringResource(R.plurals.photos_missing, sum.missing, sum.missing))
                }
            }
            // One list of regions (#321): each holds its cards and stamps, its offline map and its card pictures. It
            // replaces the Regions, Installed catalogues and Card pictures rows; Load catalogue (CSV) is in its menu
            S_CATALOGUE -> CataloguePage(vm, onLoadCsv = { openCatalog.launch(CATALOGUE_TYPES) })
            S_HELP -> {
                // Feedback by mail to the owner, with screenshots (2026-11-15)
                MoreRow(stringResource(R.string.feedback_title), stringResource(R.string.feedback_row_sub)) { feedback = true }
                // A dialog on a phone; on a tablet a page, beside the list when held sideways (#300)
                // "Changes in 0.8.5", not the build's name with its flavour (review H1, #324)
                MoreRow(stringResource(R.string.help_whats_new), stringResource(R.string.help_whats_new_sub, releaseName(BuildConfig.VERSION_NAME))) {
                    if (wide == null) whatsNew = true else section = S_WHATS_NEW
                }
                // In strings, so translation passes see it (review H5)
                MoreRow(changelogTitle(), stringResource(R.string.help_changelog_sub), opens = true) { section = S_CHANGELOG }
                // A CSV to make your own place list from (#326)
                MoreRow(stringResource(R.string.help_list_template), stringResource(R.string.help_list_template_sub)) { saveTemplate.launch(LIST_TEMPLATE_FILE) }
                // The bottom bar's shortcuts (#223) and the icon's (#205), on a page of their own (#300: the row
                // couldn't be tapped)
                MoreRow(stringResource(R.string.help_shortcuts), stringResource(R.string.help_shortcuts_sub), opens = true) { section = S_SHORTCUTS }
                // The first-run tour once more (#236), from Nearby
                MoreRow(stringResource(R.string.tour_again), stringResource(R.string.tour_again_sub, TourFlow.steps.size)) { Tour.start(); onBack() }
                // Every first-time tip once more (#224)
                val tipsDone = stringResource(R.string.tips_again_done)
                MoreRow(stringResource(R.string.tips_again), stringResource(R.string.tips_again_sub)) {
                    Tips.reset(context); scope.launch { snackbar.showSnackbar(tipsDone) }
                }
                // Check for updates (#131), in Help and About alike (owner, 2026-12-05: B, in the list)
                UpdateRows(snackbar) { section = S_INSTALL_HELP }
                MoreRow(stringResource(R.string.more_logs), stringResource(R.string.help_logs_sub), opens = true, onClick = onLogs)
                MoreRow(stringResource(R.string.more_about), stringResource(R.string.help_about_sub), opens = true) { section = S_ABOUT }
            }
            S_ABOUT -> {
                // Laid out like Fossify, Breezy Weather and Organic Maps (owner, 2026-11-09)
                AboutHeader()
                SectionTitle(stringResource(R.string.about_credits))
                // What the page covers, not every source over three lines (review Ab1, #324)
                MoreRow(stringResource(R.string.about_sources), stringResource(R.string.about_sources_sub), opens = true) { section = S_SOURCES }
                MoreRow(stringResource(R.string.about_art), ART.joinToString(", ") { it.name }, opens = true) { section = S_ART }
                MoreRow(stringResource(R.string.about_inspired), INSPIRATION.joinToString(", ") { it.name }, opens = true) { section = S_INSPIRED }
                // The same update rows as in Help (owner, 2026-12-05), as Mihon, Kotatsu and Seal keep them in About
                SectionTitle(stringResource(R.string.update_check))
                UpdateRows(snackbar) { section = S_INSTALL_HELP }
                SectionTitle(stringResource(R.string.about_legal))
                MoreRow(stringResource(R.string.about_licences), stringResource(R.string.about_licences_sub, LIBRARIES.size), opens = true) { section = S_LICENCES }
                MoreRow(stringResource(R.string.about_privacy), stringResource(R.string.about_privacy_sub), opens = true) { section = S_PRIVACY }
                SectionTitle(stringResource(R.string.about_developer))
                // Developer mode (owner, 2026-11-09): the release writes the detailed log only with this on.
                // The dev build always does, so there it shows on and cannot be changed.
                var dev by remember { mutableStateOf(BuildConfig.DEBUG || io.github.thisisartman.collectibles.debug.DevMode.on(context)) }
                Row(
                    Modifier.fillMaxWidth()
                        .tapShape().toggleable(value = dev, enabled = !BuildConfig.DEBUG, role = Role.Switch, onValueChange = {
                            dev = it; io.github.thisisartman.collectibles.debug.DevMode.set(context, it, vm.log)
                        })
                        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.about_dev_mode), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(if (BuildConfig.DEBUG) R.string.about_dev_mode_dev else R.string.about_dev_mode_sub),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                    androidx.compose.material3.Switch(checked = dev, onCheckedChange = null, enabled = !BuildConfig.DEBUG)
                }
                RowDivider()
                // Each notification on demand, for screenshots (owner, 2027-01-01): the dev app only
                if (DevNotificationTests.shown) DevNotificationRows { t, sub, on, tap -> MoreRow(t, sub, enabled = on, onClick = tap) }
            }
            S_SOURCES -> CreditList(stringResource(R.string.about_sources_intro), SOURCES)
            S_ART -> CreditList(null, ART)
            S_INSPIRED -> CreditList(stringResource(R.string.about_inspired_intro), INSPIRATION)
            S_LICENCES -> CreditList(stringResource(R.string.about_licences_intro), LIBRARIES)
            S_PRIVACY -> PrivacyPage()
            S_CHANGELOG -> ChangelogPage()
            S_INSTALL_HELP -> InstallHelpPage()
            S_SHORTCUTS -> {
                SectionTitle(stringResource(R.string.shortcuts_bar))
                // A second tap steps the Nearby list up (NearbyAgain); holding offers Search (trial 0.8.2, F23.11)
                InfoRow(stringResource(R.string.shortcut_tap_nearby), stringResource(R.string.bar_action_expand))
                InfoRow(stringResource(R.string.shortcut_hold_nearby), stringResource(R.string.bar_action_search))
                InfoRow(stringResource(R.string.shortcut_hold_plus), stringResource(R.string.bar_action_scan))
                InfoRow(stringResource(R.string.shortcut_hold_book), stringResource(R.string.bar_action_settings))
                // The app shortcuts on a long press of the Meguri icon (res/xml/shortcuts.xml)
                SectionTitle(stringResource(R.string.shortcuts_icon))
                InfoRow(stringResource(R.string.shortcut_add), stringResource(R.string.shortcut_add_long))
                InfoRow(stringResource(R.string.shortcut_book), null)
                InfoRow(stringResource(R.string.shortcut_trip), stringResource(R.string.shortcut_trip_long))
            }
            // A tablet's What's new (#300) as a page, with the version chips and More of #309 (owner, 2026-12-01): a chip
            // shows only that version's notes, More opens the Changelog page. The page scrolls, so the notes don't
            S_WHATS_NEW -> {
                var picked by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
                WhatsNewChips(picked, { picked = it }, onMore = { section = S_CHANGELOG }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                WhatsNewReleases(picked, scroll = false)
            }
        }
    }

    if (wide == null) Column(Modifier.fillMaxSize()) {
        // A page of its own, opened from the top-right menu, so it gets a back arrow like the item page. The bar stays
        // on screen while the page scrolls under it, so Back is always in reach (#141)
        Row(Modifier.padding(start = 4.dp, top = 8.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = { if (section != null) section = parentOf(section) else onBack() }) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                )
            }
            Text(section?.let { titles[it] } ?: stringResource(R.string.more_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))
        }

        // A page you go into opens at its top; one you come back up to keeps its place (trial 0.8.2, S23: About opened
        // where Help and about had been scrolled; then Back from Licences put About at its top)
        val scrolls = remember { mutableMapOf<String?, androidx.compose.foundation.ScrollState>() }
        val scroll = remember(section) {
            val kept = SettingsPages.scrollKept(section)
            scrolls.keys.retainAll { it in kept }
            scrolls.getOrPut(section) { androidx.compose.foundation.ScrollState(0) }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll)) { Body(section) }
    } else Box(Modifier.fillMaxSize()) {
        // What's new is a page here (#300), not the separate sheet that hid Settings (#151, option B); it keeps the
        // version chips and More of #309. After an update, App still shows it in its own sheet (WideWhatsNewSheet)
        // Behind Catalogue and its pages, Japan with the prefectures on this phone (#300); elsewhere where you collected
        val catalogueMap = shownPage != null && generateSequence(shownPage) { SettingsPages.parentOf(it) }.any { it == S_CATALOGUE }
        WidePanes(
            wide, pageOpen = shownPage != null, backdrop = if (catalogueMap) ({ CatalogueMap(vm) }) else backdrop,
            list = {
                WideSheetTitle(stringResource(R.string.more_title), onBack = null)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { Body(null) }
            },
            page = {
                shownPage?.let { p ->
                    // Upright the arrow goes back up to the list; sideways only an inner page has one, to its section
                    val up = parentOf(p)
                    WideSheetTitle(titles[p].orEmpty(), onBack = if (wide.singlePane || up != null) ({ section = up }) else null)
                    androidx.compose.runtime.key(p) {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { Body(p) }
                    }
                }
            },
        )
    }
}

/** Inner pages go back to their section; sections go back to the list. */
private fun parentOf(section: String?): String? = SettingsPages.parentOf(section)

/**
 * How Settings' pages hang together, kept apart from the page's file-level values (which need Android) so tests can
 * use it (#151).
 */
internal object SettingsPages {
    /** Every Settings page, Appearance first: the one a tablet held sideways shows until another is chosen. */
    val all = listOf(
        S_LOOK, S_ALERTS, S_NOTIFY, S_DATA, S_HELP,
        S_CATALOGUE, S_COLLECTIONS, S_ABOUT, S_ALERT_CATS, S_SOURCES, S_ART, S_INSPIRED, S_LICENCES, S_PRIVACY, S_WEEKLY, S_PHOTOS, S_CHANGELOG,
        S_SHORTCUTS, S_WHATS_NEW, S_INSTALL_HELP,
    )

    /** Inner pages go back to their section; sections go back to the list. */
    fun parentOf(section: String?): String? = when (section) {
        S_ABOUT, S_CHANGELOG, S_SHORTCUTS, S_WHATS_NEW, S_INSTALL_HELP -> S_HELP
        S_ALERT_CATS -> S_ALERTS
        S_SOURCES, S_ART, S_INSPIRED, S_LICENCES, S_PRIVACY -> S_ABOUT
        S_WEEKLY, S_PHOTOS, S_COLLECTIONS, S_CATALOGUE -> S_DATA
        else -> null
    }

    /**
     * The pages whose scroll is kept while [section] is open: it, the pages above it and the list (trial 0.8.2: About
     * opened where Help had been scrolled, and after the first fix came back from Licences at its top). A page you go
     * into starts at its top; one you come back up to is where you left it.
     */
    fun scrollKept(section: String?): Set<String?> = generateSequence(section) { parentOf(it) }.toSet() + setOf<String?>(null)

    /** The section on the Settings list a page belongs to (itself for a section), for the highlight on a tablet. */
    fun topOf(page: String?): String? = page?.let { p -> generateSequence(p) { parentOf(it) }.last() }
}

/** A one-of-several choice as a segmented row (theme, colours, language). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Choice(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        labels.forEachIndexed { i, l ->
            SegmentedButton(
                selected = i == selected, onClick = { onSelect(i) },
                shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, labels.size),
            ) { Text(l, maxLines = 1) }
        }
    }
}

@Composable
private fun Note(text: String) = Text(
    text, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

private const val S_COLLECTIONS = "collections"
private const val S_ALERTS = "alerts"
private const val S_NOTIFY = "notifications"
private const val S_DATA = MoreStart.DATA
private const val S_LOOK = "look"
private const val S_CATALOGUE = MoreStart.CATALOGUE
private const val S_HELP = "help"
private const val S_ABOUT = "about"
private const val S_ALERT_CATS = "alert_categories"
private const val S_SOURCES = "sources"
private const val S_ART = "art"
private const val S_INSPIRED = "inspired"
private const val S_LICENCES = "licences"
private const val S_PRIVACY = "privacy"
private const val S_CHANGELOG = MoreStart.CHANGELOG
private const val S_WEEKLY = "weekly"
private const val S_PHOTOS = "photos"
private const val S_SHORTCUTS = "shortcuts"
private const val S_WHATS_NEW = "whats_new"
private const val S_INSTALL_HELP = "install_help"

/** One section on the Settings list: its name, what is set now, and an arrow. */
@Composable
private fun SectionLine(title: String, sub: String, icon: Int, last: Boolean = false, selected: Boolean = false, error: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            // The section shown beside the list on a tablet held sideways (#151)
            // and the press, in the same rounded shape (#316)
            // Handbook rule 5: the highlight sits 8 dp in, so it never touches the line between the panes; the icon on the gutter
            .padding(horizontal = GUTTER / 2)
            .tapShape(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer).semantics { this.selected = true } else Modifier)
            .clickable(onClick = onClick).heightIn(min = 68.dp).padding(horizontal = GUTTER / 2, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                androidx.compose.ui.res.painterResource(icon), contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp),
            )
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            // A problem that needs doing something (a failed weekly backup) in the error colour (review Se1, #324)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // From the text's start (gutter, 40 dp icon, 16 dp) to the right gutter
    if (!last) RowDivider(start = GUTTER + 56.dp)
}

/** The file types the catalogue picker offers (Settings and the onboarding). */
internal const val LIST_TEMPLATE_FILE = "meguri-list-template.csv"

internal val CATALOGUE_TYPES =arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream", "*/*")


/** The picker's storage root is refused by Android, so open it somewhere it accepts. */
private val STARTING_FOLDER = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

/** A read backup waiting on the person's OK; also the onboarding's ([rememberOnboardingRestore]). */
internal class PendingRestore(val info: BackupInfo, val now: CurrentCounts)

private class PendingMerge(val info: BackupInfo, val plan: io.github.thisisartman.collectibles.data.BackupMerge.Plan)

@Composable
internal fun RestoreDialog(p: PendingRestore, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val date = p.info.createdMs?.let { dateTimeText(it) } ?: "?"
    // A valid but empty backup would wipe everything: it needs a second, explicit step.
    val wipes = p.info.finds == 0 && p.now.finds > 0
    var sure by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(if (wipes && !sure) R.string.more_restore_empty_title else R.string.more_restore_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.more_restore_backup_line, date, countsText(LocalContext.current.resources, p.info.finds, p.info.items, p.info.photos)))
                Text(stringResource(R.string.more_restore_now_line, countsText(LocalContext.current.resources, p.now.finds, p.now.items, p.now.photos)))
                Text(stringResource(if (wipes) R.string.more_restore_empty_body else R.string.more_restore_body))
            }
        },
        confirmButton = {
            // It replaces everything, so it doesn't look like Cancel.
            TextButton(
                onClick = { if (wipes && !sure) sure = true else onConfirm() },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(if (wipes && !sure) R.string.more_restore_continue else R.string.more_restore_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/**
 * Restore backup's question (#300): replace everything, add only what's missing, or add photos from a photo file, each
 * with the line its own row used to have. A tap answers with that way's job; Cancel or a tap outside does nothing.
 */
@Composable
private fun RestoreChoiceDialog(onDismiss: () -> Unit, onPick: (DataJob) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_backup)) },
        text = {
            Column {
                listOf(
                    Triple(DataJob.RESTORE, R.string.restore_replace, R.string.more_restore_sub),
                    Triple(DataJob.MERGE, R.string.restore_add_missing, R.string.merge_backup_sub),
                    Triple(DataJob.PHOTO_FILE, R.string.restore_add_photos, R.string.photo_file_sub),
                ).forEach { (job, title, sub) ->
                    Column(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onPick(job) }
                            .heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** A whole-row switch, read with its words. */
@Composable
private fun ToggleRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().tapShape().toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = null)
    }
    RowDivider()
}

/** Words that open a page, a thin line, then a switch (Android's own settings pattern; owner, 2026-11-09). */
@Composable
private fun SplitSwitchRow(title: String, sub: String, checked: Boolean, onOpen: () -> Unit, error: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f).tapShape(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.VerticalDivider(Modifier.height(32.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Box(
            Modifier.tapShape().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) { androidx.compose.material3.Switch(checked = checked, onCheckedChange = null) }
    }
    RowDivider()
}

/** A line that only tells (nothing to tap). */
@Composable
private fun InfoRow(title: String, sub: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    RowDivider()
}

@Composable
private fun MoreRow(title: String, sub: String?, enabled: Boolean = true, divider: Boolean = true, opens: Boolean = false, onClick: () -> Unit) {
    // A row that opens a page ends in a chevron, as Settings' own rows do (review D4, #324); actions have none
    Row(
        Modifier.fillMaxWidth().tapShape(enabled = enabled, onClick = onClick)
            .then(if (enabled) Modifier else Modifier.alpha(DISABLED_ALPHA))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (opens) androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (divider) RowDivider()
}

private const val DISABLED_ALPHA = 0.38f

/**
 * The one edge every Settings row lines up on, on both sides (handbook rule 5, owner 2026-12-14: the inner pages'
 * edge spacing felt unpolished): text, icons, dividers, switches, buttons, section labels.
 */
internal val GUTTER = 16.dp

/** A line between two rows, from the text's start [start] to the right gutter; never edge to edge (rule 5). */
@Composable
internal fun RowDivider(start: androidx.compose.ui.unit.Dp = GUTTER) =
    HorizontalDivider(Modifier.padding(start = start, end = GUTTER), color = MaterialTheme.colorScheme.outlineVariant)

/**
 * Check for updates, in Help and About alike (owner, 2026-12-05: B, the rows in the list; the words other apps use,
 * from NewPipe, Seal, Mihon, Breezy Weather, Kotatsu, Read You and Obtainium). "Check for updates" with this
 * version asks GitHub now: a newer version opens [UpdateSheet], anything else says so in a snackbar. Then when it
 * last checked and what it found, the once-a-day switch, the update channel, the note with Update while there is
 * a newer version, and Installing updates.
 */
@Composable
private fun UpdateRows(snackbar: SnackbarHostState, onHelp: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val updates = io.github.thisisartman.collectibles.data.UpdateCheck
    LaunchedEffect(Unit) { updates.refreshNote(app); io.github.thisisartman.collectibles.data.UpdateInstall.restore(app) }
    val checking = updates.checking.value
    var sheet by remember { mutableStateOf<io.github.thisisartman.collectibles.data.UpdateCheck.Release?>(null) }
    val latestText = stringResource(R.string.update_latest)
    val offlineText = stringResource(R.string.update_offline)
    val failedText = stringResource(R.string.update_failed)
    Row(
        Modifier.fillMaxWidth().tapShape(enabled = !checking) {
            scope.launch {
                val (result, release) = updates.checkNow(app)
                when (result) {
                    io.github.thisisartman.collectibles.data.UpdateCheck.Result.FOUND -> sheet = release
                    io.github.thisisartman.collectibles.data.UpdateCheck.Result.LATEST -> snackbar.showSnackbar(latestText)
                    io.github.thisisartman.collectibles.data.UpdateCheck.Result.OFFLINE -> snackbar.showSnackbar(offlineText)
                    io.github.thisisartman.collectibles.data.UpdateCheck.Result.FAILED -> snackbar.showSnackbar(failedText)
                }
            }
        }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.update_check), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (checking) stringResource(R.string.update_checking_now) else stringResource(R.string.update_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (checking) androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
    RowDivider()
    updates.last.value?.let { last ->
        val res = context.resources
        val locale = res.configuration.locales[0] ?: java.util.Locale.getDefault()
        val whenText = DataJobText.whenText(res, DataJobText.dayOf(last.atMs, System.currentTimeMillis()), last.atMs, locale)
            .replaceFirstChar { it.titlecase(locale) }
        val what = stringResource(
            when (last.result) {
                io.github.thisisartman.collectibles.data.UpdateCheck.Result.LATEST -> R.string.update_latest
                io.github.thisisartman.collectibles.data.UpdateCheck.Result.FOUND -> R.string.update_new_title
                io.github.thisisartman.collectibles.data.UpdateCheck.Result.OFFLINE -> R.string.update_offline
                io.github.thisisartman.collectibles.data.UpdateCheck.Result.FAILED -> R.string.update_failed
            },
        )
        InfoRow(stringResource(R.string.update_last_checked), "$whenText, $what")
    }
    ToggleRow(stringResource(R.string.update_auto), stringResource(R.string.update_auto_sub), updates.on(context)) { on ->
        updates.set(context, on)
        if (on) scope.launch { updates.checkIfDue(app) }
    }
    val pre = updates.preRelease(context)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.update_channel), style = MaterialTheme.typography.bodyLarge)
        androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf(R.string.update_channel_stable to false, R.string.update_channel_pre to true).forEachIndexed { i, (label, value) ->
                SegmentedButton(
                    selected = pre == value, onClick = { if (pre != value) updates.setPreRelease(context, value) },
                    shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(stringResource(label), maxLines = 1) }
            }
        }
        Text(
            stringResource(if (pre) R.string.update_channel_pre_sub else R.string.update_channel_stable_sub),
            Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Background downloads and Install automatically (0.8.5, owner 2027-01-02), the last of the download settings
    val downloads = io.github.thisisartman.collectibles.data.BackgroundDownloads
    // Turning it on asks for notifications (Android 13+), with the row saying why; a no keeps the switch on and the
    // progress shows on this page only (round 2)
    fun notificationsAllowed() = android.os.Build.VERSION.SDK_INT < 33 ||
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    var asking by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(notificationsAllowed()) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> asking = false; allowed = ok }
    val bgSub = when (downloads.sub(downloads.on(context), allowed, asking)) {
        io.github.thisisartman.collectibles.data.BackgroundDownloads.Sub.ASKING -> stringResource(R.string.bg_downloads_asking)
        io.github.thisisartman.collectibles.data.BackgroundDownloads.Sub.IN_APP_ONLY -> stringResource(R.string.bg_downloads_in_app)
        io.github.thisisartman.collectibles.data.BackgroundDownloads.Sub.PLAIN -> stringResource(R.string.bg_downloads_sub)
    }
    ToggleRow(stringResource(R.string.bg_downloads), bgSub, downloads.on(context)) { on ->
        downloads.set(context, on)
        allowed = notificationsAllowed()
        if (downloads.askNotifications(android.os.Build.VERSION.SDK_INT, allowed, on)) {
            asking = true
            askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    ToggleRow(stringResource(R.string.auto_install), stringResource(R.string.auto_install_sub), downloads.autoInstall(context)) { downloads.setAutoInstall(context, it) }
    RowDivider()
    UpdateNote(onHelp = onHelp)
    MoreRow(stringResource(R.string.install_help_title), stringResource(R.string.install_help_sub), opens = true, onClick = onHelp)
    sheet?.let { r -> UpdateSheet(r, onDismiss = { sheet = null }) }
}

/**
 * A newer version, from a check you asked for (Mihon, Seal, Kotatsu): its version and download size, what's new,
 * View on GitHub, then Not now or Update, and Skip this version, which asks first. Update starts the download; the
 * note under the rows then shows its progress and Install.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun UpdateSheet(release: io.github.thisisartman.collectibles.data.UpdateCheck.Release, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = release.tag.removePrefix("v")
    var askSkip by remember { mutableStateOf(false) }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.update_new_title), style = MaterialTheme.typography.headlineSmall)
            val size = release.apk?.size?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f MB", it / 1_000_000.0) }
            Text(
                if (size != null) stringResource(R.string.update_new_info, version, size) else stringResource(R.string.update_version, version),
                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            release.notes?.let { md ->
                Text(stringResource(R.string.update_whats_new), Modifier.padding(top = 16.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall)
                Text(
                    io.github.thisisartman.collectibles.data.UpdateCheck.plainNotes(md),
                    Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = { openLink(context, release.url) }, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.update_view_github)) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.update_not_now))
                }
                androidx.compose.material3.Button(
                    onClick = {
                        if (release.apk == null) openLink(context, release.url)
                        else requestUpdate(context, release)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.update_button)) }
            }
            TextButton(onClick = { askSkip = true }, modifier = Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally).padding(top = 4.dp)) {
                Text(stringResource(R.string.update_skip))
            }
        }
    }
    if (askSkip) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askSkip = false },
        title = { Text(stringResource(R.string.update_skip_title, version)) },
        text = { Text(stringResource(R.string.update_skip_text)) },
        confirmButton = {
            TextButton(onClick = { askSkip = false; io.github.thisisartman.collectibles.data.UpdateCheck.skip(context, release.tag); onDismiss() }) {
                Text(stringResource(R.string.update_skip_confirm))
            }
        },
        dismissButton = { TextButton(onClick = { askSkip = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Back up now, Restore or Add photos from a file (#217). While it runs: the step and its count ("Backing up… 45 of
 * 120 photos") over a bar, and nothing to tap. After: how it went, until the next run ("Last backup: today 8:46 ·
 * 90 finds, 120 photos · meguri-backup.zip"); a failure in the error colour, with a Try again button. Waits, faded,
 * while one of the others runs.
 */
@Composable
private fun JobRow(
    title: String, idleSub: String, job: DataJob, running: DataRun?, results: Map<DataJob, DataResult>, onClick: () -> Unit,
) {
    val res = LocalContext.current.resources
    val mine = running?.takeIf { it.job == job }
    val result = results[job]
    val enabled = running == null
    Row(
        Modifier.fillMaxWidth().tapShape(enabled = enabled, onClick = onClick)
            .then(if (enabled || mine != null) Modifier else Modifier.alpha(DISABLED_ALPHA))
            .heightIn(min = 64.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            when {
                mine != null -> {
                    Text(DataJobText.progressText(res, mine), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    val f = DataJobText.fraction(mine)
                    val bar = Modifier.fillMaxWidth().padding(top = 6.dp)
                    if (f != null) androidx.compose.material3.LinearProgressIndicator(progress = { f }, modifier = bar)
                    else androidx.compose.material3.LinearProgressIndicator(modifier = bar)
                }
                result != null -> Text(
                    DataJobText.resultText(res, result),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                else -> Text(idleSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (mine == null && result?.ok == false) {
            androidx.compose.material3.IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.padding(end = 4.dp)) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.job_try_again),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
    RowDivider()
}


/** The title of a group of categories (boards 15 A and 17). */
fun groupLabel(g: io.github.thisisartman.collectibles.data.CollectibleGroup): Int = when (g) {
    io.github.thisisartman.collectibles.data.CollectibleGroup.STAMPS -> R.string.group_stamps
    io.github.thisisartman.collectibles.data.CollectibleGroup.CARDS -> R.string.group_cards
    io.github.thisisartman.collectibles.data.CollectibleGroup.OWN -> R.string.group_own
}

private fun subsOfNames(parent: String, subs: List<CollectionType>) =
    io.github.thisisartman.collectibles.data.CollectibleGroups.subsOf(parent, subs).map { it.name }.toSet()

/** Add or rename a sub-category; Remove only while nothing is in it. */
@Composable
private fun SubCategoryDialog(
    initial: CollectionType?, itemCount: Int, taken: Set<String>, onDismiss: () -> Unit, onRemove: (() -> Unit)?, onSave: (String) -> Unit,
) {
    var name by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial?.name ?: "") }
    val clash = taken.any { it.trim().equals(name.trim(), ignoreCase = true) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.sub_new_title else R.string.sub_edit_title)) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(name, { name = it }, singleLine = true, isError = clash,
                    label = { Text(stringResource(R.string.sub_name_hint)) })
                if (onRemove != null && itemCount > 0) Text(
                    pluralStringResource(R.plurals.items, itemCount, itemCount), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank() && !clash) { Text(stringResource(R.string.edit_save)) } },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                if (onRemove != null && itemCount == 0) TextButton(onClick = onRemove) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
