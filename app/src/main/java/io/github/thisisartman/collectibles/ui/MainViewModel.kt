package io.github.thisisartman.collectibles.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.thisisartman.collectibles.data.CollectionRepository
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Line
import io.github.thisisartman.collectibles.data.LineStation
import io.github.thisisartman.collectibles.data.PhotoInfo
import io.github.thisisartman.collectibles.data.Via
import io.github.thisisartman.collectibles.data.LinkEnd
import io.github.thisisartman.collectibles.data.MapsLink
import io.github.thisisartman.collectibles.data.PlaceLookup
import io.github.thisisartman.collectibles.data.RailGraph
import io.github.thisisartman.collectibles.data.SavedTrip
import io.github.thisisartman.collectibles.data.legsFor
import io.github.thisisartman.collectibles.data.TripStore
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import io.github.thisisartman.collectibles.location.Fix
import io.github.thisisartman.collectibles.location.LocationSource
import io.github.thisisartman.collectibles.location.distanceM
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** Where distances are measured from, and whether it is live. */
data class Here(val fix: Fix?, val live: Boolean, val searching: Boolean = false)

data class Ranked(val row: ItemRow, val meters: Double?)

/** One card in "My book": a prefecture of manhole cards, a railway line, goshuin, or other stations. */
data class CollectionSummary(
    val key: String,
    val type: ItemType,
    val title: String,
    val collected: Int,
    val total: Int?,
    val last: ItemRow?,
    val lineId: String? = null,
    val memberIds: Set<String> = emptySet(),
)

/** A collection with its nearest item still to get, for "Around here" on Nearby. */
data class Around(val summary: CollectionSummary, val next: Ranked?)

/** Nearby's lower half: collections with something to get within the radius, nearest first, and the rest. */
data class AroundHere(val near: List<Around>, val elsewhere: List<CollectionSummary>, val located: Boolean)

/** What a pasted link gave: each end as (station id, metres from the place in the link), or why it gave nothing. */
sealed interface LinkRead {
    data class Ends(val from: Pair<String, Double>?, val to: Pair<String, Double>?, val mode: String?) : LinkRead
    data object NotALink : LinkRead
    /** A driving link (owner, 2026-12-09): its places in order, as a road part; [missed] places could not be found. */
    data class Road(val points: List<io.github.thisisartman.collectibles.data.RoadPoint>, val missed: Int) : LinkRead
    /** A short link that could not be opened: it needs the network once. */
    data object Offline : LinkRead
}

/** A snackbar message with an optional undo. */
/** [dayMs]: a find dated by hand (Collected on…); the snackbar names that day instead of the time now. */
data class Logged(val findId: String, val name: String, val atMs: Long, val shownAt: Long = System.nanoTime(), val dayMs: Long? = null)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: CollectionRepository,
    private val location: LocationSource,
    private val trips: TripStore,
    /** The app log; screens use it for one-line detailed entries (screen changes, scans). */
    val log: io.github.thisisartman.collectibles.debug.FileLog,
    /** Long work started from Settings or the onboarding; the app frame shows its messages. */
    val work: SettingsWork,
    /** Region packs: Add photos says whether a region with a name read is a download or an update. */
    private val packs: io.github.thisisartman.collectibles.data.RegionPacks,
) : ViewModel() {

    // Once after the update: Ekitag pictures made again on their ink wash (owner, 2026-12-08); photos tidied, then the
    // photos already in the book cut as new ones are, off the main thread (owner, 2026-12-18)
    // Before init: the repair below sets it
    private val _repair = MutableStateFlow<CollectionRepository.RepairQuestions?>(null)
    val repair: StateFlow<CollectionRepository.RepairQuestions?> = _repair.asStateFlow()
    /** How many rows Unclassified finds on My book has; its row is hidden at 0 (owner, 2026-12-22). */
    // Custom spots a region brought the place of (owner, 2027-01-02) count there too: they are asked in its list
    val unclassifiedCount: StateFlow<Int> = kotlinx.coroutines.flow.combine(_repair, repo.customOffers) { q, offers ->
        (q?.let { io.github.thisisartman.collectibles.data.Unclassified.entries(it.links, it.regroups).size } ?: 0) + offers.size
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** Custom spots whose place a region download or update brought: Merge or Skip (owner, 2027-01-02). */
    val customOffers: StateFlow<List<io.github.thisisartman.collectibles.data.CustomSpots.Offer>> get() = repo.customOffers

    /** The merge a custom spot's page menu offers, a skipped one included ([CollectionRepository.customMergeFor]). */
    suspend fun customMergeFor(spotId: String) = repo.customMergeFor(spotId)

    /** A merge answered; [then] runs once it is done (the custom spot's page then shows the catalogue's item). */
    fun answerCustom(m: io.github.thisisartman.collectibles.data.CustomSpots.Match, merge: Boolean, then: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.answerCustomMatch(m, merge) }.onFailure { log.w("CustomSpot", "Answer failed: $it") }
            refreshRepair()
            then()
        }
    }
    // Before init too: the station passes run under it
    private val passLock = kotlinx.coroutines.sync.Mutex()

    init {
        viewModelScope.launch {
            runCatching { repo.redoEkitagPictures() }; runCatching { repo.seedBuiltInSubs() }; runCatching { repo.tidyPhotos() }
            stationPasses()
            runCatching { repo.recutPhotos("${io.github.thisisartman.collectibles.BuildConfig.VERSION_NAME} (${io.github.thisisartman.collectibles.BuildConfig.VERSION_CODE})") }
        }
        // A catalogue update, a region removed or a restore: the passes again and their questions refreshed, so
        // Unclassified finds and the new totals show without opening the app again (round 6 on the phone)
        viewModelScope.launch {
            io.github.thisisartman.collectibles.data.CatalogueChanges.count.drop(1).conflate().collect {
                // A queue of regions downloads one after another: a moment's wait runs the passes once for several
                kotlinx.coroutines.delay(500)
                stationPasses()
            }
        }
    }

    /**
     * Finds from before stations had a stamp per operator (2026-12-22): what is sure now, the rest asked. The stations
     * split first: the repair asks which operator only where it knows there are several. Each pass does its work once;
     * run again, it only refreshes the questions.
     */
    private suspend fun stationPasses() = passLock.withLock {
        val split = runCatching { repo.ensureStationOperators() }.onFailure { log.w("Repair", "Station split failed: $it") }
        if (split.isSuccess) {
            runCatching { repo.repairStations() }.onFailure { log.w("Repair", "Station repair failed: $it") }
        }
        refreshRepair()
        // A region that brings a custom spot's place asks to merge it, never moves it by itself (owner, 2027-01-02)
        repo.refreshCustomOffers()
    }

    // ---- The station repair's questions (2026-12-22): a link to the catalogue's station, or which line each photo is ----

    private suspend fun refreshRepair() {
        _repair.value = runCatching { repo.repairQuestions() }.getOrNull()?.takeIf { it.links.isNotEmpty() || it.regroups.isNotEmpty() }
    }

    fun answerLink(link: io.github.thisisartman.collectibles.data.StationRepair.Link, yes: Boolean) {
        viewModelScope.launch { runCatching { repo.answerLink(link, yes) }; refreshRepair() }
    }

    fun answerLines(regroups: List<io.github.thisisartman.collectibles.data.StationRepair.Regroup>, assign: Map<String, String>?) {
        viewModelScope.launch { runCatching { repo.answerRegroup(regroups, assign) }; refreshRepair() }
    }

    /** Null until the database has answered once (#78). One query: "loaded" and the rows arrive together. */
    val rowsOrNull: StateFlow<List<ItemRow>?> = repo.itemRows().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---- Places in Nearby's search (owner, 2026-12-22): prefectures, cities and stations, offline ----

    private val _placeIndex = MutableStateFlow<List<PlaceHit>>(emptyList())
    /** Every place Nearby's search can find; empty until first made. */
    val placeIndex: StateFlow<List<PlaceHit>> = _placeIndex.asStateFlow()
    private var placeIndexJob: kotlinx.coroutines.Job? = null

    /**
     * Makes [placeIndex] in the background from the start, and again as the rows change (round 6 on the phone: made
     * only once a search began, the first search showed no Places). Each one is finished before the next starts, at
     * most one a second while the rows change at start, so none is thrown away half made.
     */
    fun startPlaceIndex(context: android.content.Context) {
        if (placeIndexJob != null) return
        val app = context.applicationContext
        placeIndexJob = viewModelScope.launch {
            rowsOrNull.filterNotNull().conflate().collect { list ->
                val made = runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        // Every municipality and prefecture in Japan from the app's own lists too, not only where the catalogue has items
                        PlaceSearch.index(list, io.github.thisisartman.collectibles.data.Municipalities.all(app), runCatching { PrefectureAsset.all(app) }.getOrDefault(emptyList()))
                    }
                }
                made.getOrNull()?.let { _placeIndex.value = it }
                made.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it else log.w("Places", "Place list not made: $it") }
                kotlinx.coroutines.delay(1000)
            }
        }
    }
    val rows: StateFlow<List<ItemRow>> = rowsOrNull.map { it.orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lines: StateFlow<List<Line>> = repo.lines().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lineStations: StateFlow<List<LineStation>> = repo.lineStations().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    // Your stamp and Ekitag marks per station and line (0.8.5)
    val lineMarks: StateFlow<List<io.github.thisisartman.collectibles.data.LineMark>> =
        repo.lineMarks().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun setLineMark(stationKey: String, lineId: String, stamp: Boolean?, ekitag: Boolean?) {
        viewModelScope.launch { repo.setLineMark(stationKey, lineId, stamp, ekitag) }
    }

    private val _here = MutableStateFlow(Here(null, false))
    val here: StateFlow<Here> = _here.asStateFlow()

    private val _logged = MutableStateFlow<Logged?>(null)
    val logged: StateFlow<Logged?> = _logged.asStateFlow()

    /** Uncollected items with a position, nearest first; null distance when there is no fix. */
    val nearest: StateFlow<List<Ranked>> = combine(rows, here) { r, h ->
        val todo = r.filter { !it.collected && !it.noneHere && it.item.type != ItemType.EKITAG }
        val fix = h.fix
        if (fix == null) {
            todo.sortedByDescending { it.item.updatedAt }.map { Ranked(it, null) }
        } else {
            todo.filter { it.item.lat != null && it.item.lng != null }
                .map { Ranked(it, distanceM(fix.lat, fix.lng, it.item.lat!!, it.item.lng!!)) }
                .sortedBy { it.meters }
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val summaries: StateFlow<List<CollectionSummary>> = combine(rows, lines, lineStations) { r, l, ls ->
        summarise(r, l, ls)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val aroundHere: StateFlow<AroundHere> = combine(summaries, nearest, here) { s, n, h ->
        splitAroundHere(s, n, located = h.fix != null)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, AroundHere(emptyList(), emptyList(), false))

    fun itemRow(id: String) = repo.itemRow(id)
    fun finds(itemId: String) = repo.finds(itemId)

    /**
     * The phone's location switch went off: the last position is dropped, so Nearby says "Location is switched off"
     * and lists A to Z instead of keeping distances from where you were (trial 0.8.2, Poco F4.16).
     */
    fun locationSwitchedOff() { _here.value = Here(null, false) }

    fun refreshPosition() {
        if (!location.hasPermission()) return
        location.lastKnown()?.let { _here.value = Here(it, false) }
        // With permission but no fix yet, say so rather than "Location off"
        if (_here.value.fix == null) _here.value = _here.value.copy(searching = true)
        viewModelScope.launch {
            val fix = location.current()
            _here.value = if (fix != null) Here(fix, true) else _here.value.copy(searching = false)
        }
    }

    /**
     * Follows the position while it is collected (Nearby on screen): distances refresh as you move, every 30 s at
     * most, through the same provider as a single fix (finding 41).
     */
    suspend fun followPosition() {
        if (!location.hasPermission()) return
        location.updates(30_000).collect { _here.value = Here(it, true) }
    }

    private var lastGotIt: Pair<String, Long>? = null

    fun gotIt(row: ItemRow, name: String, onLogged: (String) -> Unit = {}) {
        // A double tap must not log the same find twice (overnight review round 13)
        val now = android.os.SystemClock.elapsedRealtime()
        if (isRepeatTap(lastGotIt, row.item.id, now)) { log.d("Tap", "Got it on ${row.item.id} again within ${REPEAT_TAP_MS} ms: ignored"); return }
        log.d("Tap", "Got it on ${row.item.id} (${row.item.type})")
        lastGotIt = row.item.id to now
        viewModelScope.launch {
            val id = repo.logFind(row.item.id, Via.MANUAL)
            emit(Logged(id, name, System.currentTimeMillis()))
            onLogged(id)
        }
    }

    /**
     * Collect by hand on a day picked ("Collected on…", owner, 2026-12-07, trial board 11): a find on that day with no
     * time and no place, as for things you already had ([CollectionRepository.markOn]).
     */
    fun gotItOn(row: ItemRow, name: String, atMs: Long) {
        log.d("Tap", "Collected on a picked day: ${row.item.id}")
        viewModelScope.launch {
            val id = repo.markOn(listOf(row.item.id), atMs).firstOrNull() ?: return@launch
            emit(Logged(id, name, System.currentTimeMillis(), dayMs = atMs))
        }
    }

    /**
     * A gallery photo for something not yet collected (S24 run, finding 2): the find takes the photo's date and place
     * ([CollectionRepository.logFindFromPhoto]), then the photo goes on it.
     */
    fun collectFromGallery(row: ItemRow, name: String, context: android.content.Context, uri: android.net.Uri, kind: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (isRepeatTap(lastGotIt, row.item.id, now)) { log.d("Tap", "Gallery collect on ${row.item.id} again within ${REPEAT_TAP_MS} ms: ignored"); return }
        lastGotIt = row.item.id to now
        log.d("Photo", "Gallery photo picked for ${row.item.id} (not collected yet), kind $kind")
        viewModelScope.launch {
            if (alreadyHere(context, row.item.id, name, uri)) return@launch
            // On the thing the photo's kind is ([routeGallery]): an Ekitag screenshot picked on a station's stamp goes on
            // the station's Ekitag, a cover of a card makes a cover find (owner, 2026-12-31)
            if (routeGallery(context, row.item, name, uri, kind)) return@launch
            // A card's photo may join the cover find of this visit ([CollectionRepository.logFindFromPhoto]); Undo then
            // would take the cover with it, so only a find of its own is offered to undo
            val before = repo.latestFindId(row.item.id)
            val id = repo.logFindFromPhoto(row.item.id, uri, kind)
            if (id != before) emit(Logged(id, name, System.currentTimeMillis()))
            repo.attachFromGallery(context, id, uri, kind, review = true)
        }
    }

    fun setFindDate(findId: String, atMs: Long) { viewModelScope.launch { repo.setFindDate(findId, atMs) } }

    /** The Photo action on an alert: log the find, then open the camera for it. */
    fun logFromAlert(itemId: String, japanese: Boolean, fix: io.github.thisisartman.collectibles.location.Fix?, onLogged: (String) -> Unit) {
        log.d("Tap", "Photo on the alert for $itemId")
        viewModelScope.launch {
            val row = repo.itemRowOnce(itemId) ?: return@launch log.w("Alert", "Photo on an alert for $itemId, which is gone")
            val id = repo.logFindAt(itemId, Via.NOTIFICATION, fix)
            emit(Logged(id, if (japanese) row.item.nameJa else row.item.nameRomaji ?: row.item.nameJa, System.currentTimeMillis()))
            onLogged(id)
        }
    }

    val collectionTypes: StateFlow<List<io.github.thisisartman.collectibles.data.CollectionType>> =
        repo.collectionTypes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun addCollectionType(name: String, color: Long, icon: String, hasCost: Boolean, onDone: (String) -> Unit = {}) {
        viewModelScope.launch { onDone(repo.addCollectionType(name, color, icon, hasCost)) }
    }

    /** Sub-categories (schema v11): Ekitag's designs and any you add under a category. */
    val subTypes: StateFlow<List<io.github.thisisartman.collectibles.data.CollectionType>> =
        repo.subTypes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** A sub-category under [parent] (a built-in type's name or your own category's id), as + New in Which tag? makes. */
    fun addSubType(name: String, parent: String, icon: String, onDone: (String) -> Unit = {}) {
        viewModelScope.launch { onDone(repo.addCollectionType(name, 0xFFE0B252, icon, hasCost = false, parentType = parent)) }
    }

    /**
     * Which tag? saved (board 13 A): the screenshot goes on the station's tag, the same tag again, one of your own with
     * that line and design, or a new one at [station] ([io.github.thisisartman.collectibles.data.TagChoice]).
     */
    /**
     * An Ekitag screenshot at a station, filed at once (owner, 2026-12-15: keep it instant): on [ontoId], a tag here
     * without a picture yet, else as a new tag of your own at the station. Its line and design are asked on its page.
     */
    fun fileTagNow(context: android.content.Context, uri: android.net.Uri, station: io.github.thisisartman.collectibles.data.Item, ontoId: String?, label: String) {
        log.d("Photo", "Ekitag screenshot at ${station.id}: ${if (ontoId != null) "on its tag" else "a new tag"}")
        viewModelScope.launch {
            if (alreadyHere(context, station.id, label, uri)) return@launch
            val itemId = ontoId ?: repo.addOwnTag(station, null, null, null)
            val latest = repo.latestFindId(itemId)
            if (latest != null) {
                // The same tag again on another day, or hours later, is a find of its own at the screenshot's time
                val taken = repo.readShared(uri).takenAt
                val find = repo.findOf(itemId, taken, timed = taken != null, kind = io.github.thisisartman.collectibles.data.PhotoKind.EKITAG)
                if (find != latest) emit(Logged(find, label, System.currentTimeMillis()))
                repo.attachFromGallery(context, find, uri, io.github.thisisartman.collectibles.data.PhotoKind.EKITAG)
            } else {
                val id = repo.logFindFromPhoto(itemId, uri)
                emit(Logged(id, label, System.currentTimeMillis()))
                repo.attachFromGallery(context, id, uri, io.github.thisisartman.collectibles.data.PhotoKind.EKITAG)
            }
        }
    }

    fun changeTag(itemId: String, line: String?, sub: String?, note: String?) {
        viewModelScope.launch { repo.changeTagDetails(itemId, line, sub, note) }
    }

    /** The line an Ekitag screenshot names, of the station's [lines]; null when it names none or can't be read. */
    suspend fun readTagLine(context: android.content.Context, uri: android.net.Uri, lines: List<io.github.thisisartman.collectibles.data.Line>) =
        runCatching {
            io.github.thisisartman.collectibles.photo.PhotoText.open(context).use { r ->
                io.github.thisisartman.collectibles.data.TagChoice.guessLine(r.read(context, uri).text, lines)
            }
        }.getOrNull()

    fun setQuantity(findId: String, quantity: Int) { viewModelScope.launch { repo.setQuantity(findId, quantity) } }

    fun setCost(findId: String, yen: Int?) { viewModelScope.launch { repo.setCost(findId, yen) } }

    suspend fun lookUpPlace(query: String, japanese: Boolean): List<io.github.thisisartman.collectibles.data.PlaceHit> {
        val f = here.value.fix
        return io.github.thisisartman.collectibles.data.PlaceLookup.search(query, f?.lat, f?.lng, japanese)
    }

    /** As [lookUpPlace], and says when the phone is offline rather than "no place found" (#281). */
    suspend fun findPlace(query: String, japanese: Boolean): io.github.thisisartman.collectibles.data.PlaceLookup.Result {
        val f = here.value.fix
        return io.github.thisisartman.collectibles.data.PlaceLookup.lookup(query, f?.lat, f?.lng, japanese)
    }

    fun addNew(
        type: ItemType, nameJa: String, nameRomaji: String?,
        customTypeId: String? = null, place: io.github.thisisartman.collectibles.data.PlaceHit? = null, costYen: Int? = null,
        // A Spot's place kind (schema v10), saved before onDone so the page it opens already shows it
        placeKind: String? = null,
        gallery: Pair<android.content.Context, android.net.Uri>? = null,
        onDone: (itemId: String, findId: String) -> Unit = { _, _ -> },
    ) {
        viewModelScope.launch {
            val (itemId, findId) = repo.addItemWithFind(type, nameJa, nameRomaji, customTypeId, place, costYen, fromPhoto = gallery?.second)
            if (placeKind != null) repo.setPlaceKind(itemId, placeKind)
            emit(Logged(findId, nameRomaji?.ifBlank { null } ?: nameJa, System.currentTimeMillis()))
            onDone(itemId, findId)
            // A gallery photo chosen on New collectible (S24 run, finding 6) goes on the new find, sorted like any other;
            // a screenshot for a new station stamp on the station's Ekitag ([CollectionRepository.addNewItemPhoto])
            gallery?.let { (context, uri) -> repo.addNewItemPhoto(context, itemId, findId, uri) }
        }
    }

    /** A new item with no find yet, for a notebook stamp: saving the page gives it its find (finding 33). */
    fun addItemOnly(
        type: ItemType, nameJa: String, nameRomaji: String?,
        customTypeId: String? = null, place: io.github.thisisartman.collectibles.data.PlaceHit? = null,
        placeKind: String? = null,
        onDone: (itemId: String) -> Unit,
    ) {
        viewModelScope.launch {
            val id = repo.addItem(type, nameJa, nameRomaji, customTypeId, place)
            if (placeKind != null) repo.setPlaceKind(id, placeKind)
            onDone(id)
        }
    }

    private var lastLogged: Logged? = null

    private fun emit(l: Logged) {
        lastLogged = l
        _logged.value = l
    }

    /**
     * Shows "Logged ... Undo" again once the camera closes: the bar timed out or was hidden behind the camera,
     * and without it a cancelled photo left no sign that the find was kept (overnight review round 4).
     */
    fun reshowLogged(findId: String) {
        val l = lastLogged?.takeIf { it.findId == findId } ?: return
        emit(l.copy(shownAt = System.nanoTime()))
    }

    fun undo(findId: String) {
        log.d("Tap", "Undo on the snackbar for find $findId")
        viewModelScope.launch { repo.undoFind(findId) }
        _logged.value = null
    }

    /**
     * The camera came back without a photo for a find made only for that photo: the find goes, and so does its
     * "Logged ... Undo" bar (S24 run, finding 7: cancelling collects nothing).
     */
    fun cancelCollect(findId: String) {
        log.d("Photo", "Camera cancelled for new find $findId: not collected")
        viewModelScope.launch { repo.undoFind(findId) }
        if (_logged.value?.findId == findId) _logged.value = null
    }

    /** "Remove this find" on the item page, after its confirm: the same removal as Undo. */
    fun removeFind(findId: String) {
        log.d("Tap", "Remove this find: $findId")
        viewModelScope.launch { repo.undoFind(findId) }
    }

    fun clearLogged() {
        _logged.value = null
    }

    fun attachPhoto(findId: String, info: PhotoInfo) {
        viewModelScope.launch { repo.attachPhoto(findId, info, review = true) }
    }

    /** A photo just added that the app cut, to look over in the edit screen (owner, 2026-12-16); null when none. */
    val reviewPhoto = repo.review

    fun reviewDone() { repo.review.value = null }

    suspend fun photoAndType(photoId: String) = repo.photoAndType(photoId)

    fun retryPosition(findId: String) = repo.retryPosition(findId)

    // Several photos per find, each with a kind (#54)
    fun nextPhotoKind(findId: String, kind: String) {
        log.d("Photo", "Camera for find $findId, kind $kind")
        repo.setNextPhotoKind(findId, kind)
    }
    /** Take photo on the suggestion after a collect (#228): [open] runs with the camera's kind set, if the find is still there. */
    fun placePhoto(findId: String, open: () -> Unit) {
        viewModelScope.launch {
            if (!repo.findExists(findId)) return@launch log.w("Nudge", "Take photo for find $findId, which is gone")
            nextPhotoKind(findId, io.github.thisisartman.collectibles.data.PhotoKind.PLACE)
            open()
        }
    }
    fun addGalleryPhoto(context: android.content.Context, findId: String, uri: android.net.Uri, kind: String) {
        log.d("Photo", "Gallery photo picked for find $findId, kind $kind")
        viewModelScope.launch { repo.attachFromGallery(context, findId, uri, kind, review = true) }
    }
    /**
     * A gallery photo for something already collected (2026-12-22): on its latest find, or a find of its own at the
     * photo's time when it was taken on another day or is a second stamp or tag hours later ([CollectionRepository.findOf]).
     */
    fun addItemPhoto(context: android.content.Context, itemId: String, name: String, uri: android.net.Uri, kind: String) {
        viewModelScope.launch {
            if (alreadyHere(context, itemId, name, uri)) return@launch
            val item = repo.itemRowOnce(itemId)?.item
            if (item != null && routeGallery(context, item, name, uri, kind)) return@launch
            val latest = repo.latestFindId(itemId)
            val taken = repo.readShared(uri).takenAt
            val find = repo.findOf(itemId, taken, timed = taken != null, kind = kind)
            if (find != latest) emit(Logged(find, name, System.currentTimeMillis()))
            log.d("Photo", "Gallery photo picked for item $itemId, kind $kind, ${if (find == latest) "its latest find" else "a find of its own"}")
            repo.attachFromGallery(context, find, uri, kind, review = true)
        }
    }

    /**
     * A gallery photo picked on an item page that is at the place already ([CollectionRepository.pickedAlreadyHere]):
     * nothing is added, no find made, and "Already added to …" says so. True when it was.
     */
    private suspend fun alreadyHere(context: android.content.Context, itemId: String, name: String, uri: android.net.Uri): Boolean {
        if (!repo.pickedAlreadyHere(itemId, uri)) return false
        log.i("Photo", "Gallery photo picked for $itemId is at its place already: not added again")
        work.say(context.getString(io.github.thisisartman.collectibles.R.string.addp_already_on, name))
        return true
    }

    /** The camera for something already collected: its latest find, or a new one now for a second stamp or tag hours later. */
    fun cameraFind(itemId: String, name: String, kind: String, onReady: (findId: String, isNew: Boolean) -> Unit) {
        viewModelScope.launch {
            val latest = repo.latestFindId(itemId)
            val find = repo.findOf(itemId, System.currentTimeMillis(), timed = true, kind = kind)
            // A cover find collects nothing, so no "Collected" for it ([io.github.thisisartman.collectibles.data.CoverFind])
            val row = repo.itemRowOnce(itemId)
            val cover = row != null && io.github.thisisartman.collectibles.data.CoverFind.starts(row.item.type, kind, row.collected)
            if (find != latest && !cover) emit(Logged(find, name, System.currentTimeMillis()))
            nextPhotoKind(find, kind)
            onReady(find, find != latest)
        }
    }

    /**
     * A gallery photo picked for [item] that belongs on another thing, or on no find that collects (owner, 2026-12-31:
     * stamps and Ekitags, covers and cards were swapped): a screenshot picked on a station's stamp is an Ekitag
     * ([io.github.thisisartman.collectibles.photo.PhotoSort]) and goes on the station's Ekitag, or a new one of your own
     * there; a stamp picked for an Ekitag goes on the station's stamp ([io.github.thisisartman.collectibles.data.KindRoute]);
     * a cover of a card not collected is a cover find, the card still to get
     * ([io.github.thisisartman.collectibles.data.CoverFind]). True when it was filed here; false to file it as before.
     */
    private suspend fun routeGallery(context: android.content.Context, item: io.github.thisisartman.collectibles.data.Item, name: String, uri: android.net.Uri, kind: String): Boolean {
        val pk = io.github.thisisartman.collectibles.data.PhotoKind
        val k = if (item.type == ItemType.EKI_STAMP && kind != pk.PLACE && kind != pk.EKITAG && repo.pickedIsScreenshot(uri)) pk.EKITAG else kind
        val target = repo.routedItem(item.id, k)
        val taken = repo.readShared(uri).takenAt
        if (target == item.id && k == kind) {
            val collected = repo.itemRowOnce(item.id)?.collected == true
            if (!io.github.thisisartman.collectibles.data.CoverFind.starts(item.type, kind, collected)) return false
            val find = repo.findOf(item.id, taken, timed = taken != null, kind = kind)
            log.d("Photo", "Cover photo for card ${item.id}, not collected: cover find $find")
            repo.attachFromGallery(context, find, uri, kind, review = true)
            return true
        }
        log.d("Photo", "Gallery photo picked for ${item.id} as $kind goes on $target as $k")
        val label = rows.value.firstOrNull { it.item.id == target }?.item?.let { it.nameRomaji ?: it.nameJa } ?: name
        val latest = repo.latestFindId(target)
        val find = if (latest != null) repo.findOf(target, taken, timed = taken != null, kind = k) else repo.logFindFromPhoto(target, uri)
        if (find != latest) emit(Logged(find, label, System.currentTimeMillis()))
        repo.attachFromGallery(context, find, uri, k, review = true)
        return true
    }

    /** The camera for a cover of a card not collected: a cover find now, the card still to get ([io.github.thisisartman.collectibles.data.CoverFind]). */
    fun coverCamera(itemId: String, onReady: (findId: String) -> Unit) {
        viewModelScope.launch {
            val kind = io.github.thisisartman.collectibles.data.PhotoKind.MANHOLE
            val find = repo.findOf(itemId, System.currentTimeMillis(), timed = true, kind = kind)
            nextPhotoKind(find, kind)
            onReady(find)
        }
    }

    fun setPhotoKind(photoId: String, kind: String) { viewModelScope.launch { repo.setPhotoKind(photoId, kind) } }
    fun setPhotoLabel(photoId: String, role: String, label: String?) { viewModelScope.launch { repo.setPhotoLabel(photoId, role, label) } }
    /** Labels typed on photos (Task 5.7), offered again at the same kind of place. */
    val photoLabels: StateFlow<List<io.github.thisisartman.collectibles.data.PhotoLabelRow>> =
        repo.photoLabels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun removeItem(itemId: String, alsoItem: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch { repo.removeItem(itemId, alsoItem); onDone() }
    }

    fun removePhoto(photoId: String) { viewModelScope.launch { repo.removePhoto(photoId) } }

    /** Saves a photo edit (#208); [done] says whether it was written, on the main thread. */
    fun editPhoto(photoId: String, edit: io.github.thisisartman.collectibles.photo.PhotoEdit, done: (Boolean) -> Unit) {
        viewModelScope.launch { done(repo.editPhoto(photoId, edit)) }
    }

    fun setCover(itemId: String, photoId: String?) { viewModelScope.launch { repo.setCover(itemId, photoId) } }

    fun setNoneHere(itemId: String, none: Boolean) { viewModelScope.launch { repo.setNoneHere(itemId, none) } }

    /** Things collected on [atMs], no place: a past trip's day, or now for what you already have. */
    fun markOn(ids: Set<String>, atMs: Long, onDone: (List<String>) -> Unit) {
        viewModelScope.launch { onDone(repo.markOn(ids, atMs)) }
    }

    fun removeFinds(findIds: List<String>) { viewModelScope.launch { repo.removeFinds(findIds) } }

    // Route trips (#46, #60, #62): today's plan, and reading a Google Maps link
    val trip: StateFlow<SavedTrip?> = trips.trip

    // Another operator's stamp counts as its station's stop, so trains change where operators meet (2026-12-22)
    private val stationOf = rows.map { r -> RailGraph.stationsOf(r.map { it.item }) }.distinctUntilChanged()
    val railGraph: StateFlow<RailGraph> = combine(lineStations, stationOf) { ls, s -> RailGraph.from(ls, s) }
        .flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, RailGraph(emptyMap()))

    /**
     * Today's planned trip worked out with its radius and the station you get on at (owner, 2026-12-09), or null: the
     * same plan the Trip page shows, for Already went and for the Nearby map while Trip mode runs.
     */
    val tripPlan: StateFlow<io.github.thisisartman.collectibles.data.TripPlan?> =
        kotlinx.coroutines.flow.combine(trips.trip, rows, railGraph) { t, r, g ->
            t?.let { trip ->
                io.github.thisisartman.collectibles.data.TripRules.planTrip(
                    trip.allParts, { p -> g.legsFor(p) },
                    r, trip.getOff, trip.radiusM,
                )
            }
        }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Trip report (#61): the days with finds, catch-ups too, and one day's finds; Timeline and My book count from these
    val findTimes: StateFlow<List<Long>> = repo.findTimes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun findsBetween(from: Long, to: Long) = repo.findsBetween(from, to)

    fun saveTrip(t: SavedTrip) {
        log.d("Trip", "Route trip saved: ${t.getOff.size} stations to get off at")
        trips.save(t)
    }
    fun clearTrip() {
        log.d("Trip", "Route trip cleared")
        trips.clear()
    }
    fun currentTrip() = trips.current()

    /**
     * A name for a place in a link that has only a position: the station, else the collectible, within 300 m of it,
     * else the position itself (Poco, 2026-12-09: stops read "37.1681, 138.9219").
     */
    private fun nameNear(lat: Double, lng: Double, japanese: Boolean): String {
        val near = rows.value.mapNotNull { r ->
            val la = r.item.lat ?: return@mapNotNull null
            val ln = r.item.lng ?: return@mapNotNull null
            (r to io.github.thisisartman.collectibles.location.distanceM(lat, lng, la, ln)).takeIf { it.second <= 300.0 }
        }
        val pick = near.filter { io.github.thisisartman.collectibles.data.TripRules.isStationStamp(it.first.item.type) }.minByOrNull { it.second }
            ?: near.minByOrNull { it.second }
        return pick?.first?.item?.displayName(japanese) ?: String.format(java.util.Locale.US, "%.4f, %.4f", lat, lng)
    }

    /** A Google Maps link shared to the app, for the Trip page to read (2026-12-09). */
    val tripLink = MutableStateFlow<String?>(null)
    /** The route Trip mode ran with on a day, for the report (#276). */
    fun tripRanOn(dayStart: Long) = trips.ranOn(dayStart)

    /**
     * A pasted link to two stations. Each end is matched by name first, then by position (the nearest station on
     * the bundled lines), then by looking the name up on OpenStreetMap. [LinkRead.Ends] carries how far each
     * matched station is from the place in the link, so the screen can say when an end is off the bundled lines.
     */
    /** Where a shared Google Maps link points (its destination, else its start), for editing an item's position. */
    suspend fun positionFromLink(text: String, japanese: Boolean): Pair<Double, Double>? {
        val raw = MapsLink.findUrl(text) ?: return null
        val url = if (MapsLink.isShort(raw)) MapsLink.resolve(raw) ?: return null else raw
        val t = MapsLink.parse(url)
        val e = t?.to ?: t?.from ?: MapsLink.point(url) ?: return null
        if (e.hasPosition) return e.lat!! to e.lng!!
        return e.name?.let { n -> PlaceLookup.search(n, here.value.fix?.lat, here.value.fix?.lng, japanese).firstOrNull()?.let { it.lat to it.lng } }
    }

    /** Photos shared into Meguri (#80): their addresses as they arrive, then what their files say, once read. */
    private val sharedUris = MutableStateFlow<List<android.net.Uri>>(emptyList())
    private val _shared = MutableStateFlow<List<io.github.thisisartman.collectibles.data.SharedPhoto>?>(null)
    val shared: StateFlow<List<io.github.thisisartman.collectibles.data.SharedPhoto>?> = _shared.asStateFlow()
    val shareCount: StateFlow<Int> = sharedUris.map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** What the shared photos are filed as on a manhole card: a scanned card (or cover) says so, a gallery share is Other. */
    private var shareCardKind = io.github.thisisartman.collectibles.data.PhotoKind.OTHER

    /** For a trimmed card scan among the shared photos, its untrimmed page, by the scan's address (#208). */
    private var shareOriginals: Map<String, android.net.Uri> = emptyMap()

    fun openShare(
        uris: List<android.net.Uri>, cardKind: String = io.github.thisisartman.collectibles.data.PhotoKind.OTHER,
        originals: Map<String, android.net.Uri> = emptyMap(),
        /** Read the text even on one photo: a photo file's photos that its list doesn't name (#206). */
        readText: Boolean = false,
    ) {
        log.d("Share", "${uris.size} photos shared into Meguri")
        sharedUris.value = uris
        _shared.value = null
        stopShareText()
        shareCardKind = cardKind
        shareOriginals = originals
        shareReadText = readText
    }

    private var shareReadText = false

    /** The new-photo hint's "Attach" (M7): the photo onto the item, collected on the day it was taken if not yet. */
    /** Notebook stamps: each (item, picture), found on [atMs] or today unless already collected; [onDone] gets how many. */
    fun addNotebookStamps(stamps: List<Pair<String, android.net.Uri>>, atMs: Long? = null, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var n = 0
            val t0 = System.currentTimeMillis()
            for ((itemId, uri) in stamps) if (repo.addNotebookStamp(itemId, uri, atMs)) n++
            log.d("Notebook", "Saved $n of ${stamps.size} stamps from the page in ${System.currentTimeMillis() - t0} ms")
            onDone(n)
        }
    }

    /**
     * Scan, "Collect with this photo" (finding 29): a find now, placed where you are like Got it, with the scan as its
     * photo, and the same "Collected ... Undo" snackbar as every other way of collecting.
     */
    fun collectWithPhoto(
        context: android.content.Context, row: ItemRow, name: String, uri: android.net.Uri, kind: String,
        original: android.net.Uri? = null, onDone: (String) -> Unit,
    ) {
        log.d("Tap", "Collect with this photo on ${row.item.id}")
        viewModelScope.launch {
            val findId = repo.logFind(row.item.id, Via.MANUAL)
            emit(Logged(findId, name, System.currentTimeMillis()))
            repo.attachFromGallery(context.applicationContext, findId, uri, kind, original = original, review = true)
            onDone(findId)
        }
    }

    /** [original]: a trimmed card scan's untrimmed page, kept as the photo's original (#208). */
    fun attachPhoto(
        itemId: String, uri: android.net.Uri, kind: String = io.github.thisisartman.collectibles.data.PhotoKind.OTHER,
        original: android.net.Uri? = null, onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            val p = repo.readShared(uri)
            repo.addShared(itemId, listOf(p), if (p.hasPlace) p.lat!! to p.lng!! else null, kind, original?.let { mapOf(p.uri to it) } ?: emptyMap())
            onDone()
        }
    }

    /** Reads where and when each shared photo was taken; called once "photo locations" has been asked for. */
    fun readShare() {
        val uris = sharedUris.value
        viewModelScope.launch { _shared.value = uris.map { repo.readShared(it) } }
    }

    /** Where each shared photo may go from the text on it (#206), by address; null while it is being read, or not read. */
    private val _suggested = MutableStateFlow<Map<String, io.github.thisisartman.collectibles.data.PhotoSuggest.Suggestion>?>(null)
    val suggested: StateFlow<Map<String, io.github.thisisartman.collectibles.data.PhotoSuggest.Suggestion>?> = _suggested.asStateFlow()
    private val _textRead = MutableStateFlow(0)
    /** Photos read so far, for "Reading the photos… 12 of 47". */
    val textRead: StateFlow<Int> = _textRead.asStateFlow()
    private var textJob: kotlinx.coroutines.Job? = null

    /** Whether the shared photos get read for text: many at once (#206), not a card scan passed on with its kind. */
    val readsShareText: Boolean
        get() = (sharedUris.value.size >= io.github.thisisartman.collectibles.data.PhotoSuggest.READ_FROM || shareReadText) &&
            shareCardKind == io.github.thisisartman.collectibles.data.PhotoKind.OTHER

    /** Reads the text on the shared photos, once per share, and suggests where each goes; suggestions only. */
    fun readShareText() {
        if (textJob != null || !readsShareText) return
        val uris = sharedUris.value
        val known = io.github.thisisartman.collectibles.data.PhotoSuggest.known(rows.value.map { it.item })
        _textRead.value = 0
        textJob = viewModelScope.launch {
            val found = runCatching { repo.suggestFromText(uris, known) { _textRead.value = it } }
                .onFailure { log.w("Share", "Could not read the text on the shared photos: $it") }.getOrDefault(emptyMap())
            if (sharedUris.value == uris) _suggested.value = found
        }
    }

    private fun stopShareText() {
        textJob?.cancel()
        textJob = null
        _suggested.value = null
        _textRead.value = 0
    }

    /**
     * Adds photos to where their text said, as confirmed (#206): a new item of your own is made once, or found again
     * by type and name; a card's printed cover position goes on the card unless it has one. Returns photos and items.
     */
    /** Photos done so far while Add runs on the share page, for its "Adding 12 of 26" (S24 run, finding 10). */
    val shareAdded = kotlinx.coroutines.flow.MutableStateFlow(0)
    private var shareMates: Map<String, List<String>>? = null

    /** Before an Add: the count starts again and the place mates are worked out once for the whole batch. */
    suspend fun startShareAdd() {
        shareAdded.value = 0
        shareMates = repo.placeMates()
    }

    private fun photoAdded() { shareAdded.value += 1 }

    suspend fun addSuggested(groups: List<Pair<io.github.thisisartman.collectibles.data.PhotoSuggest.Suggestion, List<io.github.thisisartman.collectibles.data.SharedPhoto>>>): Pair<Int, Int> {
        var photos = 0
        val own = rows.value.filter { it.item.origin == io.github.thisisartman.collectibles.data.Origin.USER }
            .associate { (it.item.type to it.item.nameJa) to it.item.id }.toMutableMap()
        val items = mutableSetOf<String>()
        for ((s, ps) in groups) {
            val itemId = when (val t = s.target) {
                is io.github.thisisartman.collectibles.data.PhotoSuggest.Target.Existing -> t.id
                is io.github.thisisartman.collectibles.data.PhotoSuggest.Target.New -> own.getOrPut(t.type to t.name) { repo.addItem(t.type, t.name, null) }
            }
            val placed = ps.filter { it.hasPlace }
            val centre = if (placed.isEmpty()) null else placed.map { it.lat!! }.average() to placed.map { it.lng!! }.average()
            photos += repo.addShared(itemId, ps, centre, s.kind, shareOriginals, shareMates, ::photoAdded)
            s.cover?.let { repo.setScannedCover(itemId, it.lat, it.lng) }
            items += itemId
        }
        log.i("Share", "Added ${groups.size} confirmed suggestions: $photos photos on ${items.size} items")
        return photos to items.size
    }

    // ---- Add photos (owner, 2026-12-06): many photos read, checked in a review, then added ----
    // One state for the whole screen, the list after Add included ([AddPhotosState], 0.8.4 rework)
    private val _addPhotos = MutableStateFlow<AddPhotosState?>(null)
    val addPhotos: StateFlow<AddPhotosState?> = _addPhotos.asStateFlow()
    private var addPhotosJob: kotlinx.coroutines.Job? = null

    /** Reads the photos picked in New collectible, on the phone, and builds the review ([io.github.thisisartman.collectibles.data.AddPhotos.build]). */
    fun startAddPhotos(uris: List<android.net.Uri>) {
        val list = uris.distinct()
        addPhotosJob?.cancel()
        _addPhotos.value = AddPhotosState(list.size)
        addPhotosJob = viewModelScope.launch {
            // The items once the database has answered: a share that starts the app cold came here before they loaded,
            // so every read name looked new and was offered as a custom spot (Poco, 2026-12-08: Yahiko's Ekitag)
            val known = io.github.thisisartman.collectibles.data.PhotoSuggest.known(rowsOrNull.filterNotNull().first().map { it.item })
            val t0 = System.currentTimeMillis()
            // Which photos are in Meguri already (owner, 2026-12-26), worked out while the photos are read
            val already = async {
                runCatching { repo.alreadyAdded(list) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; log.w("AddPhotos", "Could not check for photos already added: $it") }
                    .getOrDefault(io.github.thisisartman.collectibles.data.AddPhotos.InMeguri())
            }
            var reads: List<io.github.thisisartman.collectibles.data.PhotoSuggest.Read> = emptyList()
            val found = arrayOfNulls<io.github.thisisartman.collectibles.data.PhotoSuggest.Suggestion>(list.size)
            runCatching {
                // No Share line per photo: Add photos writes its own two (Poco check of addphotos4)
                repo.readAndSuggest(list, known, onRead = { n -> _addPhotos.value = _addPhotos.value?.copy(read = n) }, onReads = { reads = it }, logEach = false) { i, _, s -> found[i] = s }
            }.onFailure { log.w("AddPhotos", "Could not read the photos: $it") }
            val built = list.mapIndexed { i, uri ->
                val photo = runCatching { repo.readShared(uri) }.getOrNull()?.copy(uri = uri.toString())
                    ?: io.github.thisisartman.collectibles.data.SharedPhoto(uri.toString())
                val r = reads.getOrNull(i)
                io.github.thisisartman.collectibles.data.AddPhotos.build(photo, r?.text.orEmpty(), r?.screenshot == true, found[i], known,
                    stamp = r?.stamp == true, cover = r?.cover == true, card = r?.preview != null || r?.card == true)
                    .let { io.github.thisisartman.collectibles.data.AddPhotos.withLook(it, r?.cover == true, r?.preview, r?.stamp == true, card = r?.card == true) }
            }.let { ps ->
                val inMeguri = already.await()
                // An Ekitag screen found by its look only counts on an item of the station it names (owner, 2026-12-31)
                ps.map { p ->
                    val (on, off) = io.github.thisisartman.collectibles.data.AddPhotos.lookCounts(p, inMeguri.already[p.uri], known)
                    p.copy(already = on, look = inMeguri.looks[p.uri], lookOff = off)
                }
            }
            // Photos without a name: the place they were taken at, from their position or the batch's other photos
            // (owner, 2026-12-22); worked out on the phone, positions go nowhere
            val items = rowsOrNull.value.orEmpty().map { it.item }
            // The finds on the phone near the batch's times, for "Same visit as …?" (Poco check of addphotos3)
            val finds = runCatching { repo.findTimes(built.mapNotNull { it.photo.takenAt }) }
                .onFailure { log.w("AddPhotos", "Could not read the finds' times: $it") }.getOrDefault(emptyList())
            var shots = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    io.github.thisisartman.collectibles.data.AddPhotos.placeByPosition(built, io.github.thisisartman.collectibles.data.AddPhotos.spots(items), finds)
                }
            }.getOrDefault(built)
            // A clear station name not on the phone: which region has it, to download or update
            var regionUpdate = emptyMap<String, Boolean>()
            if (shots.any { it.problem == io.github.thisisartman.collectibles.data.AddPhotos.Problem.NOT_ON_PHONE }) runCatching {
                val stations = repo.bundledStationPrefectures()
                val towns = repo.towns().map { it.nameJa to it.prefecture }
                shots = shots.map { p ->
                    if (p.problem != io.github.thisisartman.collectibles.data.AddPhotos.Problem.NOT_ON_PHONE || p.read == null) p
                    // An Ekitag screen's station by the catalogue's stations only, never a town of its name (稚内駅 is
                    // not a Hokkaido download): with none it says "Not in the catalogue yet"
                    else p.copy(region = io.github.thisisartman.collectibles.data.AddPhotos.regionFor(p.read, stations,
                        if (io.github.thisisartman.collectibles.data.EkitagScreen.isScreen(p.text)) emptyList() else towns))
                }
                val index = packs.cachedIndex()
                val installed = packs.installed.value
                val local = items.mapNotNull { it.prefecture }.toSet()
                // A card's code read (Poco check of 0.8.5): its region's download when Meguri has one and it isn't on the
                // phone or is out of date; "isn't in Meguri yet" only when the server's list is known and lacks it
                shots = shots.map { s ->
                    val read = s.cardRead ?: return@map s
                    // A town alone read off a card ("試作村"): its prefecture by the town's name, when only one has it
                    val pref = s.region ?: towns.filter { it.first == read }.map { it.second }.distinct().singleOrNull() ?: return@map s
                    val p = if (s.region == null) s.copy(region = pref) else s
                    val ofPref = index?.of(pref).orEmpty()
                    when {
                        index != null && ofPref.isEmpty() -> if (pref in local) p.copy(region = null) else p.copy(regionPublished = false)
                        index == null -> if (pref in local) p.copy(region = null) else p
                        CatalogueRegions.baseState(ofPref, installed, pref in local) in setOf(RegionState.NOT_DOWNLOADED, RegionState.UPDATE_AVAILABLE, RegionState.PARTIAL) ->
                            p.copy(regionPublished = true)
                        else -> p.copy(region = null)
                    }
                }
                regionUpdate = shots.mapNotNull { it.region }.distinct().associateWith { pref ->
                    index != null && CatalogueRegions.baseState(index.of(pref), installed, pref in local) == RegionState.UPDATE_AVAILABLE
                }
            }.onFailure { log.w("AddPhotos", "Could not place a read name: $it") }
            log.i("AddPhotos", "Read ${list.size} photos in ${System.currentTimeMillis() - t0} ms: " +
                shots.groupingBy { it.section }.eachCount().entries.joinToString { "${it.key} ${it.value}" })
            // Every item offered too, so Yes or a pick shows New or Adds photos rightly from the start
            val before = addPhotosBefore(shots.flatMap { p -> p.cands.mapNotNull { it.itemId } }.toSet())
            // Then two short lines per photo in the groups the screen shows, last so the Logs page opens on them (Poco
            // check of addphotos4)
            // each with the type its sheet shows, by the item picked (round 11: A001's Card photo was logged as "stamp")
            val typeById = items.associate { it.id to it.type }
            runCatching { io.github.thisisartman.collectibles.data.AddPhotos.plan(shots, before, typeOf = typeById::get) }.getOrNull()
                .let { io.github.thisisartman.collectibles.data.AddPhotos.logBatch(log, shots, it.orEmpty(), typeOf = { id -> before[id]?.type ?: typeById[id] }) }
            if (_addPhotos.value != null) _addPhotos.value = AddPhotosState(list.size, list.size, shots, regionUpdate, before)
        }
    }

    /** The items picked, as they are before Add: which find each photo would join, and the picture that stays. */
    private suspend fun addPhotosBefore(ids: Set<String>): Map<String, io.github.thisisartman.collectibles.data.AddPhotos.Before> {
        val byId = rowsOrNull.value.orEmpty().associateBy { it.item.id }
        return ids.mapNotNull { id ->
            val r = byId[id]
            runCatching { repo.addPhotosBefore(id, r?.let { it.coverUri ?: it.photoUri }) }.getOrNull()?.let { id to it }
        }.toMap()
    }

    fun updateAddPhoto(uri: String, change: (io.github.thisisartman.collectibles.data.AddPhotos.P) -> io.github.thisisartman.collectibles.data.AddPhotos.P) {
        val st = _addPhotos.value ?: return
        val now = st.change(uri, change)
        _addPhotos.value = now
        // An item picked in the sheet or by Yes: its finds, so the row shows New or Adds photos rightly
        val missing = now.missing
        if (missing.isNotEmpty()) viewModelScope.launch {
            val more = addPhotosBefore(missing)
            _addPhotos.value = _addPhotos.value?.let { it.copy(before = it.before + more) }
        }
    }

    /**
     * An item picked in a photo's sheet before Done (by search): its finds, so the sheet's top line says "To the … find"
     * or "New visit" for something already collected (Poco check of the rework: picking C001 said "New find").
     */
    fun addPhotosLoad(itemId: String) {
        val st = _addPhotos.value ?: return
        if (itemId in st.before) return
        viewModelScope.launch {
            val more = addPhotosBefore(setOf(itemId))
            _addPhotos.value = _addPhotos.value?.let { it.copy(before = it.before + more) }
        }
    }

    /** A row of the list after Add opened: the list's place, for Back from the item's page. */
    fun addPhotosOpening(index: Int, offset: Int) {
        _addPhotos.value = _addPhotos.value?.opening(index, offset)
    }

    fun endAddPhotos() {
        addPhotosJob?.cancel()
        addPhotosJob = null
        _addPhotos.value = null
    }

    /**
     * Adds every row in New and Adds photos ([AddPhotos.plan]); rows that still need you are left out. Each photo goes
     * on its item's latest find, or a new find on the photo's day (the tag's date, else when it was taken), in the square
     * for its type. A custom spot is made first, as a Spot of your own, placed by an OpenStreetMap lookup of its name
     * when one is found (a request only now, on the person's Add). The screen then stays as the list of what was added.
     */
    suspend fun commitAddPhotos(rows: List<io.github.thisisartman.collectibles.data.AddPhotos.Row>) {
        var inList = 0; var custom = 0; var photos = 0
        val added = mutableListOf<io.github.thisisartman.collectibles.data.AddPhotos.Added>()
        for (row in rows) {
            // Only New and Adds photos: never a row that needs you, or a photo already in Meguri (owner, 2026-12-26)
            if (!io.github.thisisartman.collectibles.data.AddPhotos.adds(row)) continue
            val first = row.first
            val c = first.chosen ?: continue
            val itemId = c.itemId ?: run {
                val hit = runCatching {
                    kotlinx.coroutines.withTimeoutOrNull(8000) { io.github.thisisartman.collectibles.data.PlaceLookup.search(c.nameJa, null, null, true).firstOrNull() }
                }.getOrNull()
                repo.addItem(io.github.thisisartman.collectibles.data.ItemType.PLACE, c.nameJa, null, place = hit)
                    .also { id -> first.placeKind?.let { repo.setPlaceKind(id, it) } }
            }
            if (c.itemId == null) custom++ else inList++
            // Dated from when the photo was taken: the find keeps that time (owner, 2026-12-22); a tag's printed date is a day.
            // Each on the thing its kind is ([CollectionRepository.routedItem]): an Ekitag picked for a station's stamp on
            // the station's Ekitag (owner, 2026-12-31), and the row opens that thing
            var opens: String? = null
            val finds = LinkedHashSet<String>()
            var rowPhotos = 0
            for (s in row.group.shots) {
                val target = repo.routedItem(itemId, s.kind)
                if (opens == null) opens = target
                // A Type picked by hand is kept as picked (owner, 2027-01-01)
                repo.addOldPhotoFind(target, android.net.Uri.parse(s.uri), s.date, s.kind, tag = "AddPhotos", timed = io.github.thisisartman.collectibles.data.AddPhotos.timed(s), asked = s.kindChosen)
                    ?.let { finds += it; rowPhotos++ }
            }
            photos += rowPhotos
            added += io.github.thisisartman.collectibles.data.AddPhotos.Added(row, opens ?: itemId, finds, rowPhotos)
        }
        log.i("AddPhotos", "Added $inList items in the list and $custom custom spots, $photos photos")
        _addPhotos.value = _addPhotos.value?.addedAs(added, photos)
        // Looked for after Add, not before the list after Add shows
        if (custom > 0) viewModelScope.launch { repo.refreshCustomOffers() }
    }

    /**
     * The list after Add without the rows whose finds are gone (Poco retest of 0.8.5: a find removed from its page was
     * still listed on Back), checked each time the collection changes while the list shows.
     */
    fun dropGoneAdded() {
        val finds = _addPhotos.value?.added?.flatMap { it.finds }?.takeIf { it.isNotEmpty() } ?: return
        viewModelScope.launch {
            val gone = repo.goneFinds(finds)
            if (gone.isNotEmpty()) _addPhotos.value = _addPhotos.value?.withoutGone(gone)
        }
    }

    /** Adds each group's photos to the item chosen for it. Returns photos copied and items they went to. */
    suspend fun addShared(choices: List<Pair<String, io.github.thisisartman.collectibles.data.PhotoGroup>>): Pair<Int, Int> {
        var photos = 0
        val types = rows.value.associate { it.item.id to it.item.type }
        for ((itemId, group) in choices) {
            photos += repo.addShared(itemId, group.photos, group.centre, sharedKind(types[itemId], shareCardKind), shareOriginals, shareMates, ::photoAdded)
        }
        shareMates = null
        sharedUris.value = emptyList()
        _shared.value = null
        stopShareText()
        shareCardKind = io.github.thisisartman.collectibles.data.PhotoKind.OTHER
        shareOriginals = emptyMap()
        return photos to choices.map { it.first }.distinct().size
    }

    /** Saves your edits to an item's details; catalogue updates leave it as you made it (owner, 2026-11-08). */
    fun fillPrefectures(found: List<Pair<String, String>>) {
        viewModelScope.launch { repo.fillPrefectures(found) }
    }

    fun editItem(item: io.github.thisisartman.collectibles.data.Item) {
        viewModelScope.launch { repo.editItem(item) }
    }

    /** The cover position printed on a scanned card, kept on that card unless it already has one (#203). */
    fun setScannedCover(itemId: String, cover: io.github.thisisartman.collectibles.data.CoverCoords.LatLng) {
        viewModelScope.launch { repo.setScannedCover(itemId, cover.lat, cover.lng) }
    }

    /** Metres from where you are to a card's cover, when both are known (#203). */
    fun distanceToCover(item: io.github.thisisartman.collectibles.data.Item): Double? {
        val f = _here.value.fix ?: return null
        val lat = item.coverLat ?: return null
        val lng = item.coverLng ?: return null
        return distanceM(f.lat, f.lng, lat, lng)
    }

    suspend fun readLink(text: String, japanese: Boolean): LinkRead {
        val raw = MapsLink.findUrl(text) ?: return LinkRead.NotALink
        val url = if (MapsLink.isShort(raw)) MapsLink.resolve(raw) ?: return LinkRead.Offline else raw
        val t = MapsLink.parse(url) ?: return LinkRead.NotALink
        // By car: every place in the link becomes a road stop, found by its position or, failing that, its name
        if (t.mode == "driving") {
            var missed = 0
            val points = t.stops.mapNotNull { e ->
                val name = e.name?.substringBefore(',')?.trim()?.ifEmpty { null }
                val pos = if (e.hasPosition) e.lat!! to e.lng!! else e.name?.let { n ->
                    PlaceLookup.search(n, here.value.fix?.lat, here.value.fix?.lng, japanese).firstOrNull()?.let { it.lat to it.lng }
                }
                if (pos == null) { missed++; null }
                else io.github.thisisartman.collectibles.data.RoadPoint(name ?: nameNear(pos.first, pos.second, japanese), pos.first, pos.second)
            }
            return LinkRead.Road(points, missed)
        }
        val graph = railGraph.value
        val stations = rows.value.filter { graph.has(it.item.id) && it.item.lat != null && it.item.lng != null }
        suspend fun snap(e: LinkEnd?): Pair<String, Double>? {
            e ?: return null
            e.name?.let { n ->
                // Google adds the town ("Nagaoka Station Niigata"): take the longest station name the link's name starts with
                MapsLink.matchStation(n, stations.map { it.item.id to listOfNotNull(it.item.nameJa, it.item.nameRomaji) })
                    ?.let { return it to 0.0 }
            }
            val pos = if (e.hasPosition) e.lat!! to e.lng!! else e.name?.let { n ->
                PlaceLookup.search(n, here.value.fix?.lat, here.value.fix?.lng, japanese).firstOrNull()?.let { it.lat to it.lng }
            } ?: return null
            return stations.map { it.item.id to distanceM(pos.first, pos.second, it.item.lat!!, it.item.lng!!) }.minByOrNull { it.second }
        }
        return LinkRead.Ends(snap(t.from), snap(t.to), t.mode)
    }

    fun distanceTo(row: ItemRow): Double? {
        val f = _here.value.fix ?: return null
        val lat = row.item.lat ?: return null
        val lng = row.item.lng ?: return null
        return distanceM(f.lat, f.lng, lat, lng)
    }

    companion object {
        /** How long a second Got it on the same item counts as the same tap. */
        const val REPEAT_TAP_MS = 2_000L

        fun isRepeatTap(last: Pair<String, Long>?, itemId: String, nowMs: Long): Boolean =
            last != null && last.first == itemId && nowMs - last.second < REPEAT_TAP_MS

        /**
         * The kind a shared photo is filed as (finding 30): a scan picked by hand onto a manhole card keeps what it is
         * (the card, or a cover); anything else, or onto anything else, is Other, to sort later.
         */
        fun sharedKind(type: ItemType?, cardKind: String): String =
            if (type == ItemType.MANHOLE_CARD) cardKind else io.github.thisisartman.collectibles.data.PhotoKind.OTHER

        fun summarise(rows: List<ItemRow>, lines: List<Line>, ls: List<LineStation>): List<CollectionSummary> {
            val out = mutableListOf<CollectionSummary>()
            fun last(list: List<ItemRow>) = list.filter { it.collected }
                .maxWithOrNull(compareBy<ItemRow> { it.lastAt ?: 0L }.thenBy { it.item.updatedAt })

            rows.filter { it.item.type == ItemType.MANHOLE_CARD }.groupBy { it.item.prefecture.orEmpty() }
                .toSortedMap().forEach { (pref, list) ->
                    out += CollectionSummary("m:$pref", ItemType.MANHOLE_CARD, pref, list.count { it.collected }, list.count { !it.noneHere }, last(list), memberIds = list.ids())
                }

            val byId = rows.associateBy { it.item.id }
            val onLine = mutableSetOf<String>()
            lines.forEach { line ->
                val stations = ls.filter { it.lineId == line.id }.sortedBy { it.seq }.mapNotNull { byId[it.itemId] }
                onLine += stations.map { it.item.id }
                if (stations.isNotEmpty()) {
                    out += CollectionSummary("l:${line.id}", ItemType.EKI_STAMP, line.id, stations.count { it.collected }, stations.count { !it.noneHere }, last(stations), lineId = line.id, memberIds = stations.ids())
                }
            }
            val other = rows.filter { it.item.type == ItemType.EKI_STAMP && it.item.id !in onLine }
            if (other.isNotEmpty()) out += CollectionSummary("l:", ItemType.EKI_STAMP, "", other.count { it.collected }, null, last(other), memberIds = other.ids())

            listOf(
                ItemType.GOSHUIN to "g", ItemType.DAM_CARD to "dam", ItemType.PLACE_CARD to "pcard", ItemType.MUSEUM_STAMP to "mus",
                ItemType.ROADSIDE_STATION to "road", ItemType.FERRY_STAMP to "ferry",
            ).forEach { (kind, key) ->
                val l = rows.filter { it.item.type == kind }
                if (l.isNotEmpty()) out += CollectionSummary(key, kind, "", l.count { it.collected }, null, last(l), memberIds = l.ids())
            }
            return out
        }

        private fun List<ItemRow>.ids() = mapTo(mutableSetOf()) { it.item.id }

        /** How far "Around here" reaches (round 5, A2). */
        const val AROUND_RADIUS_M = 30_000.0

        /**
         * Splits the collections for Nearby (round 5, A2): those with an item still to get within [radiusM],
         * ordered by that item's distance, and the rest. Without a position nothing can be "around here",
         * so every collection is listed as before.
         */
        fun splitAroundHere(summaries: List<CollectionSummary>, nearest: List<Ranked>, located: Boolean, radiusM: Double = AROUND_RADIUS_M): AroundHere {
            if (!located) return AroundHere(summaries.map { Around(it, null) }, emptyList(), located = false)
            val withNext = summaries.map { s -> Around(s, nearest.firstOrNull { it.row.item.id in s.memberIds && it.meters != null }) }
            val (near, far) = withNext.partition { (it.next?.meters ?: Double.MAX_VALUE) <= radiusM }
            // Far from every collection (at home in Tokyo, say): an empty "Around here" helps nobody, so list them all
            if (near.isEmpty()) return AroundHere(summaries.map { Around(it, null) }, emptyList(), located = false)
            return AroundHere(near.sortedBy { it.next?.meters }, far.map { it.summary }, located = true)
        }
    }
}
