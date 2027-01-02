package io.github.thisisartman.collectibles.data

import kotlinx.coroutines.flow.map
import androidx.room.withTransaction
import io.github.thisisartman.collectibles.debug.FileLog
import io.github.thisisartman.collectibles.location.LocationSource
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CollectionRepository @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val db: CollectiblesDb,
    private val location: LocationSource,
    private val log: FileLog,
    private val backup: CatalogAndBackup,
    /** The photo suggestion after a collect (#228). */
    private val nudge: io.github.thisisartman.collectibles.alerts.CollectNudge,
) {
    private val dao = db.dao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private fun now() = System.currentTimeMillis()
    private fun newId() = UUID.randomUUID().toString()

    fun itemRows(): Flow<List<ItemRow>> = dao.observeItemRows()
    fun itemRow(id: String): Flow<ItemRow?> = dao.observeItemRow(id)
    suspend fun itemRowOnce(id: String): ItemRow? = dao.itemRowOnce(id)
    fun finds(itemId: String): Flow<List<FindWithPhotos>> = dao.observeFinds(itemId)
    fun findsBetween(from: Long, to: Long): Flow<List<FindWithPhotos>> = dao.observeFindsBetween(from, to)
    /** Every find's time, catch-ups too: the one count Timeline, Trip report and My book share ([TripReport.days]). */
    fun findTimes(): Flow<List<Long>> = dao.observeAllFindTimes()
    fun lines(): Flow<List<Line>> = dao.observeLines()
    fun line(id: String): Flow<Line?> = dao.observeLine(id)
    fun lineStations(): Flow<List<LineStation>> = dao.observeLineStations()

    /** Your stamp and Ekitag marks per station and line (0.8.5). */
    fun lineMarks(): Flow<List<LineMark>> = dao.observeLineMarks()

    /** Sets what is at a line at a station; null for either follows the catalogue, and both null drops the mark. */
    suspend fun setLineMark(stationKey: String, lineId: String, stamp: Boolean?, ekitag: Boolean?) {
        val m = LineAvailability.marked(dao.lineMark(stationKey, lineId), stationKey, lineId, stamp, ekitag, System.currentTimeMillis())
        if (m == null) dao.deleteLineMark(stationKey, lineId) else dao.upsertLineMark(m)
        log.i("Log", "Line mark $lineId at $stationKey: stamp $stamp, Ekitag $ekitag")
    }
    fun stations(lineId: String): Flow<List<StationRow>> = dao.observeStations(lineId)

    /**
     * Logs a find straight away (time now, no position) and returns its id; the position is
     * filled in later from a fresh fix or a recent last-known one. Never waits on GPS.
     */
    suspend fun logFind(itemId: String, via: Via = Via.MANUAL): String {
        val id = newId()
        dao.insertFind(Acquisition(id = id, itemId = itemId, acquiredAt = now(), via = via, createdAt = now()))
        log.i("Log", "Find $id for item $itemId")
        if (via != Via.BULK) scope.launch { nudge.collected(itemId, id) }
        scope.launch {
            val fix = location.currentOrRecent()
            if (fix != null) {
                dao.setFindLocation(id, fix.lat, fix.lng, fix.accuracyM)
                log.d("Log", "Position for find $id: ${fix.accuracyM?.let { "±${it.toInt()} m" } ?: "no accuracy"}, ${(now() - fix.timeMs) / 1000} s old")
            } else log.w("Log", "No position for find $id")
        }
        return id
    }

    /**
     * A find made by picking a gallery photo for something not yet collected (S24 run, finding 2): dated when the photo
     * was taken (its EXIF, else the gallery's date taken) and placed where it was taken (its EXIF GPS). The time now and
     * the phone's position are never used. With no date at all the date stays empty, for "Add date"; such a find is a
     * day without a time (BULK), so the day added later shows as a day.
     */
    suspend fun logFindFromPhoto(itemId: String, picked: android.net.Uri, kind: String? = null): String {
        val p = kotlinx.coroutines.withContext(Dispatchers.IO) { SharedPhotoReader.read(context, picked) }
        // The card's own photo for a card whose cover was photographed on this visit joins that cover find, which it
        // then collects ([CoverFind.collects]), as Add photos does (adding matrix, 2026-12-31: two finds a minute apart)
        val type = dao.item(itemId)?.type
        if (kind != null && type == ItemType.MANHOLE_CARD && CoverFind.collects(type, kind)) {
            val cover = dao.latestFindId(itemId)?.let { dao.find(it) }?.takeIf { !CoverFind.counts(it) }
            if (cover != null && FindChoice.joins(cover, dao.photosOfFind(cover.id), p.takenAt, p.takenAt != null, type, kind)) {
                log.i("Log", "Card photo for item $itemId joins its cover find ${cover.id}")
                return cover.id
            }
        }
        val id = newId()
        dao.insertFind(
            Acquisition(
                id = id, itemId = itemId, acquiredAt = p.takenAt, lat = p.lat, lng = p.lng,
                via = if (p.takenAt == null) Via.BULK else Via.MANUAL, createdAt = now(),
            ),
        )
        log.i("Log", "Find $id for item $itemId from a gallery photo (date: ${p.takenAt != null}, place: ${p.hasPlace})")
        return id
    }

    /**
     * Logs a find from an alert (Done on the notification). Uses [fix], the position that set off the alert, when it
     * is under 10 minutes old; otherwise looks for a position the usual way.
     */
    suspend fun logFindAt(itemId: String, via: Via, fix: io.github.thisisartman.collectibles.location.Fix?): String {
        val fresh = fix?.takeIf { now() - it.timeMs <= 10 * 60_000 }
        if (fresh == null) return logFind(itemId, via)
        val id = newId()
        dao.insertFind(
            Acquisition(
                id = id, itemId = itemId, acquiredAt = now(), lat = fresh.lat, lng = fresh.lng, accuracyM = fresh.accuracyM,
                via = via, createdAt = now(),
            ),
        )
        log.i("Log", "Find $id for item $itemId from an alert")
        scope.launch { nudge.collected(itemId, id) }
        return id
    }

    /**
     * Another try at a find's position once the camera has closed: Android stops a "while using the app"
     * location request while the camera is in front. Keeps a position the find already has.
     */
    fun retryPosition(findId: String) {
        scope.launch {
            val fix = location.currentOrRecent()
            if (fix != null) {
                dao.setFindLocation(findId, fix.lat, fix.lng, fix.accuracyM)
                log.i("Log", "Position after the camera for find $findId")
            } else {
                log.w("Log", "No position after the camera for find $findId")
            }
        }
    }

    /** Whether a find is still there (a notification can outlive its find's Undo). */
    suspend fun findExists(findId: String): Boolean = dao.itemOfFind(findId) != null

    /** Undo: removes the find (and its photo links; the photos stay in the gallery). */
    suspend fun undoFind(findId: String) {
        // Its photos go with it; a display picture that was one of them is cleared too (#269 D4), as removeFinds does
        db.withTransaction { dao.deleteFind(findId); dao.clearMissingCovers() }
        log.i("Log", "Undo find $findId")
        nudge.undone(findId)
    }

    /**
     * "Not in the list?": a new item and its find together. Returns the item id.
     * [customTypeId] puts it in one of your own collections (type CUSTOM); [place] is a place looked up on
     * OpenStreetMap (else your position is used); [costYen] is what you paid, where the kind has a cost.
     * [fromPhoto]: a gallery photo chosen for it (S24 run, finding 6): the find takes the photo's date and place, as
     * [logFindFromPhoto], and the item the place looked up, else the photo's; the phone's position is never used.
     */
    suspend fun addItemWithFind(
        type: ItemType, nameJa: String, nameRomaji: String?,
        customTypeId: String? = null, place: PlaceHit? = null, costYen: Int? = null, fromPhoto: android.net.Uri? = null,
    ): Pair<String, String> {
        val itemId = newId()
        val findId = newId()
        val shot = fromPhoto?.let { kotlinx.coroutines.withContext(Dispatchers.IO) { SharedPhotoReader.read(context, it) } }
        val fix = if (shot != null) null else location.lastKnown()?.takeIf { it.freshAt(now()) }
        db.withTransaction {
            dao.insertItem(
                Item(
                    id = itemId, type = type, nameJa = nameJa.trim(), nameRomaji = nameRomaji?.trim()?.ifEmpty { null },
                    lat = place?.lat ?: shot?.lat ?: fix?.lat, lng = place?.lng ?: shot?.lng ?: fix?.lng,
                    placeName = place?.name, address = place?.address,
                    sourceUrl = place?.osmUrl,
                    origin = Origin.USER, createdAt = now(), updatedAt = now(), customTypeId = customTypeId,
                ),
            )
            dao.insertFind(
                if (shot == null) Acquisition(id = findId, itemId = itemId, acquiredAt = now(), via = Via.MANUAL, createdAt = now(), costYen = costYen)
                else Acquisition(
                    id = findId, itemId = itemId, acquiredAt = shot.takenAt, lat = shot.lat, lng = shot.lng,
                    via = if (shot.takenAt == null) Via.BULK else Via.MANUAL, createdAt = now(), costYen = costYen,
                ),
            )
        }
        log.i("Log", "New item $itemId ($type) with find $findId" + if (shot != null) " from a gallery photo (date: ${shot.takenAt != null}, place: ${shot.hasPlace})" else "")
        if (shot != null) return itemId to findId
        scope.launch { nudge.collected(itemId, findId) }
        scope.launch {
            val f = location.currentOrRecent() ?: return@launch
            dao.setFindLocation(findId, f.lat, f.lng, f.accuracyM)
            dao.item(itemId)?.takeIf { it.lat == null }?.let { dao.upsertItem(it.copy(lat = f.lat, lng = f.lng, updatedAt = now())) }
        }
        return itemId to findId
    }

    /**
     * A new item with no find yet (finding 33): "Not in Meguri? Add it" from a notebook page. Saving the page then
     * gives it its find, today or on the date chosen, like every other stamp on the page. No position
     * from the phone: the page is photographed at home, so only a place looked up counts.
     */
    suspend fun addItem(type: ItemType, nameJa: String, nameRomaji: String?, customTypeId: String? = null, place: PlaceHit? = null): String {
        val itemId = newId()
        dao.insertItem(
            Item(
                id = itemId, type = type, nameJa = nameJa.trim(), nameRomaji = nameRomaji?.trim()?.ifEmpty { null },
                lat = place?.lat, lng = place?.lng, placeName = place?.name, address = place?.address, sourceUrl = place?.osmUrl,
                origin = Origin.USER, createdAt = now(), updatedAt = now(), customTypeId = customTypeId,
            ),
        )
        log.i("Log", "New item $itemId ($type) from a notebook page, no find yet")
        return itemId
    }

    /**
     * Your own stamp or goshuin made at the place of [at] (#296, "Add as your own stamp here" on an import review):
     * its position and place copied, so it groups with [at] on Nearby. No find yet: the photo added next gives it one.
     */
    suspend fun addItemAt(type: ItemType, nameJa: String, nameRomaji: String?, at: Item): String {
        val itemId = newId()
        dao.insertItem(
            Item(
                id = itemId, type = type, nameJa = nameJa.trim(), nameRomaji = nameRomaji?.trim()?.ifEmpty { null },
                lat = at.lat, lng = at.lng, placeName = at.placeName ?: at.nameJa, address = at.address,
                prefecture = at.prefecture, municipality = at.municipality,
                origin = Origin.USER, createdAt = now(), updatedAt = now(),
            ),
        )
        log.i("Log", "New item $itemId ($type) at the place of ${at.id}, from an import")
        return itemId
    }

    /** Gives items you added their prefecture from their position ([Prefectures.missing]); only where still empty. */
    suspend fun fillPrefectures(found: List<Pair<String, String>>) {
        if (found.isEmpty()) return
        db.withTransaction {
            found.forEach { (id, pref) ->
                dao.item(id)?.takeIf { it.prefecture.isNullOrBlank() }?.let { dao.upsertItem(it.copy(prefecture = pref, updatedAt = now())) }
            }
        }
        log.i("Log", "Prefecture filled from position for ${found.size} item(s)")
    }

    // Your own collections (#64) and the details of a collection: how many (duplicates) and what you paid
    /** Categories only; sub-categories (schema v11) come from [subTypes], so no list shows one as a category. */
    fun collectionTypes(): kotlinx.coroutines.flow.Flow<List<CollectionType>> =
        dao.observeCollectionTypes().map { all -> all.filter { it.parentType == null } }

    fun subTypes(): kotlinx.coroutines.flow.Flow<List<CollectionType>> =
        dao.observeCollectionTypes().map { all -> all.filter { it.parentType != null } }

    /**
     * An Ekitag of your own at the station [at] (board 13 A): its position and place copied, so it groups with the
     * station, with the line and design picked in Which tag?. No find yet: the screenshot added next gives it one.
     */
    suspend fun addOwnTag(at: Item, lineName: String?, subTypeId: String?, note: String?): String {
        val itemId = newId()
        dao.insertItem(
            Item(
                id = itemId, type = ItemType.EKITAG, nameJa = at.nameJa, nameRomaji = at.nameRomaji,
                lat = at.lat, lng = at.lng, placeName = at.placeName ?: at.nameJa, address = at.address,
                prefecture = at.prefecture, municipality = at.municipality, origin = Origin.USER,
                lineName = lineName?.trim()?.ifEmpty { null }, subTypeId = subTypeId, notes = note?.trim()?.ifEmpty { null },
                createdAt = now(), updatedAt = now(),
            ),
        )
        log.i("Log", "New Ekitag $itemId at ${at.id}, design ${subTypeId ?: "regular"}")
        return itemId
    }

    /** The line and design picked on a tag's page (Yes or Change): they replace what it had; a note is added. */
    suspend fun changeTagDetails(itemId: String, lineName: String?, subTypeId: String?, note: String?) {
        val i = dao.item(itemId) ?: return
        val n = note?.trim()?.ifEmpty { null }
        val notes = when { n == null -> i.notes; i.notes.isNullOrBlank() -> n; n in i.notes -> i.notes; else -> i.notes + "\n" + n }
        dao.upsertItem(i.copy(lineName = lineName?.trim()?.ifEmpty { null }, subTypeId = subTypeId, notes = notes, updatedAt = now()))
    }

    suspend fun latestFindId(itemId: String): String? = dao.latestFindId(itemId)

    /** A category of your own in [groupKey] (stamps, cards; null = Your own; "digital" from before 2027-01-02 reads as stamps), or a sub-category of [parentType]. */
    suspend fun addCollectionType(name: String, color: Long, icon: String, hasCost: Boolean, groupKey: String? = null, parentType: String? = null): String {
        val id = newId()
        dao.upsertCollectionType(CollectionType(id = id, name = name.trim(), color = color, icon = icon, hasCost = hasCost, createdAt = now(),
            groupKey = groupKey, parentType = parentType))
        log.i("Log", if (parentType != null) "New sub-category $id under $parentType" else "New collection $id in ${groupKey ?: "own"}")
        return id
    }

    /**
     * Ekitag's built-in sub-categories (Limited edition, Custom design), added once (owner, 2026-12-15): a flag keeps
     * one you removed from coming back.
     */
    suspend fun seedBuiltInSubs(): Int = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("photo_passes", android.content.Context.MODE_PRIVATE)
        val add = CollectibleGroups.missingBuiltIns(dao.allCollectionTypes(), now(), prefs.getBoolean(SUBS_SEEDED, false))
        if (add.isNotEmpty()) dao.insertCollectionTypes(add)
        prefs.edit().putBoolean(SUBS_SEEDED, true).apply()
        if (add.isNotEmpty()) log.i("Log", "Built-in sub-categories added: ${add.size}")
        add.size
    }

    suspend fun setQuantity(findId: String, quantity: Int) {
        dao.setFindQuantity(findId, quantity.coerceIn(1, 99))
        log.d("Log", "Find $findId: quantity ${quantity.coerceIn(1, 99)}")
    }

    /** "Add date" on a find with none (a gallery photo that didn't say when it was taken): [atMs] is a day at noon. */
    suspend fun setFindDate(findId: String, atMs: Long) {
        dao.setFindDate(findId, atMs)
        log.d("Log", "Find $findId: date added")
    }

    suspend fun setCost(findId: String, yen: Int?) {
        dao.setFindCost(findId, yen?.coerceAtLeast(0))
        log.d("Log", "Find $findId: cost ${yen?.coerceAtLeast(0) ?: "none"}")
    }

    /**
     * A trip that already happened (#46, #68), or things you already have (onboarding, Collection check, My book,
     * the deck; #194: dated now, never "had before Meguri"): a find on that day for each item, no place or photo.
     * Skips items already collected. Returns the new finds, so Undo can take exactly these back.
     */
    suspend fun markOn(itemIds: Collection<String>, atMs: Long): List<String> {
        val made = mutableListOf<String>()
        db.withTransaction {
            for (id in itemIds) {
                // A card with only its cover photographed is still to get ([CoverFind])
                if (dao.collectingFindCount(id) > 0) continue
                val f = newId()
                dao.insertFind(Acquisition(id = f, itemId = id, acquiredAt = atMs, via = Via.BULK, createdAt = now()))
                made += f
            }
        }
        log.i("Log", "Marked ${made.size} items as collected, without a place")
        return made
    }

    /**
     * Removes every find of an item with its photos (Meguri's copies; camera originals stay in the gallery). An item
     * you added yourself goes too; a catalogue item stays, back to not collected (owner, 2026-11-09: "yes. or remove").
     */
    suspend fun removeItem(itemId: String, alsoItem: Boolean) {
        val findIds = dao.findIdsOfItem(itemId).toSet()
        val photos = dao.photosOfItem(itemId)
        db.withTransaction {
            // Cleared whether the item goes or stays: its photos are all gone either way (#168)
            dao.setCover(itemId, null, now())
            photos.forEach { dao.deletePhoto(it.id) }
            findIds.forEach { dao.deleteFind(it) }
            if (alsoItem) dao.deleteItem(itemId)
        }
        photos.forEach { io.github.thisisartman.collectibles.photo.PhotoStore.delete(context, it.contentUri, it.originalUri) }
        findIds.forEach { nudge.undone(it) }
        log.i("Log", if (alsoItem) "Removed item $itemId with ${findIds.size} finds and ${photos.size} photos" else "Took $itemId out of the collection: ${findIds.size} finds, ${photos.size} photos")
    }

    suspend fun removeFinds(findIds: Collection<String>) {
        db.withTransaction { findIds.forEach { dao.deleteFind(it) }; dao.clearMissingCovers() }
        log.i("Log", "Removed ${findIds.size} finds")
        findIds.forEach { nudge.undone(it) }
    }

    /** The photo that stands for the item in lists, on tiles and on the map (null: the latest one). */
    suspend fun setCover(itemId: String, photoId: String?) {
        dao.setCover(itemId, photoId, System.currentTimeMillis())
        log.i("Photo", "Cover of item $itemId: ${photoId ?: "latest"}")
    }

    /** You checked and there was nothing here (true), or there is after all (false). */
    suspend fun setNoneHere(itemId: String, none: Boolean) {
        dao.setNoneHere(itemId, if (none) System.currentTimeMillis() else null, System.currentTimeMillis())
        log.i("Log", (if (none) "Marked nothing here: item " else "Cleared nothing here: item ") + itemId)
    }


    /**
     * The kind the next camera photo for a find gets (#54). Also kept on disk ([kindPrefs]) until the photo lands:
     * Android may stop the app while the camera is open, and the photo still gets the kind asked for.
     */
    private val nextKind = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Kept on disk too: the S23 restarts Meguri while the camera is open, and the kind asked for was lost (2026-12-14 log). */
    private val kindPrefs = context.getSharedPreferences("photo_next_kind", android.content.Context.MODE_PRIVATE)

    fun setNextPhotoKind(findId: String, kind: String) {
        nextKind[findId] = kind
        kindPrefs.edit().putString(findId, kind).apply()
    }

    private fun savedKind(findId: String): String? = kindPrefs.getString(findId, null)

    /**
     * A picture chosen from the gallery (a screenshot of an Ekitag, say) gets only Meguri's own copy (#79), with no
     * second copy in the gallery; the picker's short-lived access does not matter once it is copied.
     */
    suspend fun attachFromGallery(
        context: android.content.Context, findId: String, picked: android.net.Uri, kind: String,
        name: String? = null, size: Long? = null, cutStamps: Boolean = true, original: android.net.Uri? = null,
        review: Boolean = false,
        /** Photos added to something already collected keep the picture it shows ([AutoCover.sets]). */
        keepCover: Boolean = false,
    ): Boolean {
        val item = dao.itemOfFind(findId)
        val copied = copyPicked(context, item, findId, picked, kind, name, size, cutStamps, original) ?: return false
        recordPicked(findId, copied, keepCover)
        if (review) offerReview(copied.id, copied.decision.kind, copied.decision.crop, copied.cut, copied.upright, item?.code)
        return true
    }

    /** A picked picture copied into Meguri's own photos ([copyPicked]), not yet on any find ([recordPicked]). */
    private class Copied(
        val id: String, val info: PhotoInfo, val kind: String, val kept: String?,
        val decision: io.github.thisisartman.collectibles.photo.PhotoSort.Decision, val cut: Boolean,
        val upright: io.github.thisisartman.collectibles.photo.CardUpright,
    )

    /**
     * Copies a picked picture into Meguri's own photos, sorted and cut for [item], without touching the database: the
     * slow part of adding a photo, done before the find it goes on is written ([addOldPhoto], Poco 2027-01-01: Meguri
     * closed during Add left Yairo Station collected with no photo). Null when it could not be copied. [where] only
     * names the photo in the log.
     */
    private suspend fun copyPicked(
        context: android.content.Context, item: Item?, where: String, picked: android.net.Uri, kind: String,
        name: String? = null, size: Long? = null, cutStamps: Boolean = true, original: android.net.Uri? = null,
        /** [kind] was picked by hand: filed as it, not by what the picture shows ([PhotoSort.decide]). */
        asked: Boolean = false,
    ): Copied? =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            // A file from a photo file (#188) has no picker details: its own name and size are kept, to spot it again
            val info = pickedInfo(picked).let { if (name != null) it.copy(displayName = name, sizeBytes = size ?: it.sizeBytes) else it }
            val id = newId()
            // An Ekitag screenshot is titled with the station's name on two lines, the app's language first (owner, Telegram 491)
            val title = item?.let { i ->
                val en = i.nameRomaji?.takeIf { it.isNotBlank() && it != i.nameJa }
                val ja = context.resources.configuration.locales[0]?.language == "ja"
                if (en == null) i.nameJa else if (ja) "${i.nameJa}\n$en" else "$en\n${i.nameJa}"
            }
            // Filed by what the picture shows, not only by what it was filed as (2026-11-27): a card is the card, a screenshot an Ekitag
            val camera = hasCameraExif(picked)
            val folder = pickedFolder(picked)
            val upright = io.github.thisisartman.collectibles.photo.CardUpright()
            val sorted = io.github.thisisartman.collectibles.photo.PhotoStore.importSorted(context, picked, id, decide = { bmp ->
                sort(item?.type, kind, bmp, info.displayName, folder, camera, cutStamps, asked)
            }, ekitagTitle = title, turnCard = upright::turn)
            val uri = sorted?.uri
            if (uri == null) {
                sorted?.originalUri?.let { io.github.thisisartman.collectibles.photo.PhotoStore.delete(context, it) }
                log.w("Photo", "Could not copy a gallery photo for $where")
                return@withContext null
            }
            val d = sorted.decision
            if (d.kind != kind) log.i("Photo", "Filed as $kind, sorted to ${d.kind} (${d.crop})") else log.d("Photo", "Kind $kind, cut ${d.crop}")
            // A scanned card comes in already trimmed: its untrimmed page is the original (#208), in place of any the import kept
            val kept = original?.let { io.github.thisisartman.collectibles.photo.PhotoStore.importOriginal(context, it, id) } ?: sorted.originalUri
            if (original != null) log.d("Photo", "Scan original kept: ${kept != null}")
            Copied(id, info.copy(uri = uri), kind, kept, d, sorted.originalUri != null || original != null, upright)
        }

    /** A copied picture ([copyPicked]) put on find [findId], filed as what it was sorted to. */
    private suspend fun recordPicked(findId: String, c: Copied, keepCover: Boolean) {
        nextKind[findId] = c.decision.kind
        insertPhoto(c.id, findId, c.info, c.kept, keepCover)
    }

    /** [PhotoSort.decide] on a picture as read: a card item's photo is looked at for a card, any photo for a screenshot. */
    private fun sort(
        type: ItemType?, kind: String, bmp: android.graphics.Bitmap, name: String?, path: String?, camera: Boolean, cutStamps: Boolean,
        asked: Boolean = false,
    ): io.github.thisisartman.collectibles.photo.PhotoSort.Decision {
        val sort = io.github.thisisartman.collectibles.photo.PhotoSort
        // The card is looked for once; its corners go with the decision, so the cut doesn't look again (2026-12-18)
        val found = if (sort.checksCard(type, kind)) runCatching { io.github.thisisartman.collectibles.photo.CardTrim.corners(bmp) }.getOrNull() else null
        val shot = sort.isScreenshot(name, path, bmp.width, bmp.height, camera)
        // A stamp item's photo given no kind: a clear stamp on paper makes it the stamp (#221)
        val stamp = cutStamps && !shot && sort.checksStamp(type, kind) &&
            io.github.thisisartman.collectibles.photo.StampCrop.plan(bmp) != null
        val d = sort.decide(type, kind, io.github.thisisartman.collectibles.photo.PhotoSort.Facts(found?.second, shot, stamp), cutStamps, asked)
        return if (d.crop == io.github.thisisartman.collectibles.photo.PhotoSort.Crop.CARD) d.copy(cardCorners = found?.first?.toList()) else d
    }

    /** Whether the picture says which camera took it (EXIF make or model); a screenshot doesn't. */
    private fun hasCameraExif(uri: android.net.Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { s ->
            val exif = android.media.ExifInterface(s)
            !exif.getAttribute(android.media.ExifInterface.TAG_MAKE).isNullOrBlank() ||
                !exif.getAttribute(android.media.ExifInterface.TAG_MODEL).isNullOrBlank()
        } ?: false
    }.getOrDefault(false)

    /**
     * What the picker tells about a picked picture: its name, size and when it was taken, dated as its find is
     * ([SharedPhotoReader.takenAt]: EXIF first; the gallery's date taken is the file's time on many photos). [dated]
     * false skips the date, for a look at the name only.
     */
    private fun pickedInfo(picked: android.net.Uri, dated: Boolean = true): PhotoInfo {
        val cols = arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, android.provider.MediaStore.MediaColumns.SIZE)
        var name: String? = null
        var size: Long? = null
        runCatching {
            context.contentResolver.query(picked, cols, null, null, null)?.use { c ->
                if (c.moveToFirst()) { name = c.getString(0); size = if (c.isNull(1)) null else c.getLong(1) }
            }
        }
        val taken = if (dated) runCatching { SharedPhotoReader.takenAt(context, picked) }.getOrNull() else null
        return PhotoInfo(picked.toString(), null, name, null, size, taken ?: now())
    }

    /** The gallery folder a picked picture is in (Pictures/Screenshots/, say), where the picker tells; for sorting only. */
    private fun pickedFolder(picked: android.net.Uri): String? = runCatching {
        context.contentResolver.query(picked, arrayOf(android.provider.MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)
            ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null }
    }.getOrNull()

    /** Whether a picture is a phone screenshot ([PhotoSort.isScreenshot]), for a text suggestion (#206); [width] and [height] as read. */
    private suspend fun isScreenshot(uri: android.net.Uri, width: Int, height: Int): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val name = pickedInfo(uri, dated = false).displayName ?: uri.lastPathSegment
        io.github.thisisartman.collectibles.photo.PhotoSort.isScreenshot(name, pickedFolder(uri), width, height, hasCameraExif(uri))
    }

    /**
     * Many photos coming in at once (#206): reads the text on each on the phone and suggests where it goes
     * ([PhotoSuggest]), by photo address. A photo with nothing to go on is left out. [onRead] hears each photo done.
     */
    suspend fun suggestFromText(
        uris: List<android.net.Uri>, known: List<PhotoSuggest.Known>, onRead: (done: Int) -> Unit = {},
    ): Map<String, PhotoSuggest.Suggestion> {
        val out = LinkedHashMap<String, PhotoSuggest.Suggestion>()
        readAndSuggest(uris, known, onRead) { i, _, s -> s?.let { out[uris[i].toString()] = it } }
        return out
    }

    /** [suggestFromText] photo by photo, with the text read: also what the dev build's bulk-suggest page shows. */
    suspend fun readAndSuggest(
        uris: List<android.net.Uri>, known: List<PhotoSuggest.Known>, onRead: (done: Int) -> Unit = {},
        // Every photo as read, before the suggestions: Add photos needs whether each is a screenshot
        onReads: (List<PhotoSuggest.Read>) -> Unit = {},
        // A line per photo with what was read, and a summary; Add photos writes its own instead
        logEach: Boolean = true,
        each:(index: Int, text: String, suggestion: PhotoSuggest.Suggestion?) -> Unit,
    ) {
        val t0 = now()
        val reads = mutableListOf<PhotoSuggest.Read>()
        io.github.thisisartman.collectibles.photo.PhotoText.open(context).use { reader ->
            uris.forEachIndexed { i, uri ->
                val read = reader.read(context, uri, deep = true, named = { AddPhotos.namesKnown(it, known) })
                // The Ekitag app's own screen is a screenshot whatever its file is called (owner, 2026-12-22)
                reads += PhotoSuggest.Read(read.text, (read.width > 0 && isScreenshot(uri, read.width, read.height)) || PhotoSuggest.looksLikeEkitag(read.text), read.cover, read.preview, read.stamp, read.card)
                onRead(i + 1)
            }
        }
        // All together: a station one letter off is only guessed among the prefectures the other photos are in
        onReads(reads)
        val found = PhotoSuggest.suggestAll(reads, known)
        // What was read off each photo, in the detailed log (the dev app always): a later phone check can see why a photo
        // found nothing (round 10: Tokamachi Station's stamp said No name found, and nothing showed what was read)
        if (logEach) reads.forEachIndexed { i, r ->
            log.d("Share", "Photo ${i + 1}: stamp ${r.stamp}, cover ${r.cover}, screenshot ${r.screenshot}, rule ${found[i]?.rule}; read \"" +
                r.text.replace(Regex("[\\r\\n\\u2028\\u2029]+"), " / ").take(400) + "\"")
        }
        found.forEachIndexed { i, s -> each(i, reads[i].text, s) }
        val rules = found.filterNotNull().map { it.rule }
        // Add photos writes its own summary ("Read 6 photos in … ms"), so no Share line there either (round 11 on the phone)
        if (logEach) log.i("Share", "Read the text on ${uris.size} photos in ${now() - t0} ms: ${rules.size} suggested (" +
            rules.groupingBy { it }.eachCount().entries.joinToString { "${it.key} ${it.value}" } + ")")
    }

    /** Stations in the app's own catalogue by name, with their prefecture ([CatalogAndBackup.bundledStationPrefectures]). */
    suspend fun bundledStationPrefectures(): Map<String, String> = backup.bundledStationPrefectures()

    /** Every municipality in Japan, from the app's own list ([Municipalities]). */
    suspend fun towns(): List<Municipalities.Town> = kotlinx.coroutines.withContext(Dispatchers.IO) { Municipalities.all(context) }

    /** Every item on the phone, as the suggestion rules see them (#206). */
    suspend fun suggestKnown(): List<PhotoSuggest.Known> = PhotoSuggest.known(dao.allItems())

    /** Catalogue key (empty for your own) and name of these items, for the dev build's bulk-suggest page. */
    suspend fun itemsById(ids: Collection<String>): Map<String, Pair<String, String>> {
        val want = ids.toSet()
        return dao.allItems().filter { it.id in want }.associate { it.id to ((it.catalogKey ?: "") to it.nameJa) }
    }

    suspend fun readShared(uri: android.net.Uri): SharedPhoto =
        kotlinx.coroutines.withContext(Dispatchers.IO) { SharedPhotoReader.read(context, uri) }

    /**
     * Photos shared into Meguri for one item (#80): they go on its latest find, or on a new find dated when the newest
     * was taken (#280) and placed where they were taken. Each gets Meguri's own copy, filed as Other to sort later. Returns
     * how many were copied.
     */
    suspend fun addShared(
        itemId: String, photos: List<SharedPhoto>, centre: Pair<Double, Double>?, kind: String = PhotoKind.OTHER,
        originals: Map<String, android.net.Uri> = emptyMap(),
        // Many photos at once (S24 run, finding 10): the place mates worked out once for the whole batch, and each photo
        // done reported, added or already there; all of it off the main thread
        mates: Map<String, List<String>>? = null, onPhoto: () -> Unit = {},
    ): Int = kotlinx.coroutines.withContext(Dispatchers.IO) {
        // Screenshots shared to a station's stamp with no kind are Ekitags ([PhotoSort]): they go on the station's
        // Ekitag as an Ekitag photo, the rest on the stamp (kind-swap leftover, 2026-12-31: they went on the stamp)
        if (kind == PhotoKind.OTHER && dao.item(itemId)?.type == ItemType.EKI_STAMP) {
            val (shots, rest) = photos.partition { pickedIsScreenshot(android.net.Uri.parse(it.uri)) }
            if (shots.isNotEmpty()) {
                val tags = addShared(itemId, shots, centre, PhotoKind.EKITAG, originals, mates, onPhoto)
                return@withContext tags + if (rest.isEmpty()) 0 else addShared(itemId, rest, centre, kind, originals, mates, onPhoto)
            }
        }
        // Covers shared with no kind to a card not collected: cover photos, read as Add photos reads a cover's look
        // ([io.github.thisisartman.collectibles.photo.PhotoText]), so they make a cover find and never collect the card
        // (owner, 2026-12-31: only a card photo collects the card; the adding matrix's share of a cover collected it)
        if (kind == PhotoKind.OTHER && dao.item(itemId)?.type == ItemType.MANHOLE_CARD && dao.collectingFindCount(itemId) == 0) {
            val (covers, rest) = photos.partition { looksLikeCover(android.net.Uri.parse(it.uri)) }
            if (covers.isNotEmpty()) {
                val n = addShared(itemId, covers, centre, PhotoKind.MANHOLE, originals, mates, onPhoto)
                return@withContext n + if (rest.isEmpty()) 0 else addShared(itemId, rest, centre, kind, originals, mates, onPhoto)
            }
        }
        // An Ekitag picked for a station's stamp goes on its Ekitag, a stamp picked for an Ekitag on its stamp ([KindRoute])
        val picked = itemId
        @Suppress("NAME_SHADOWING") val itemId = routedItem(picked, kind)
        // The latest find, unless these were taken on another day or are a second stamp or tag (FindChoice); then a
        // find of its own, at the time the newest was taken (#280) and where they were taken
        val at = ShareGrouping.findTime(photos, now())
        val timed = photos.any { it.takenAt != null }
        val latest = dao.latestFindId(itemId)?.let { dao.find(it) }
        val itemType = dao.item(itemId)?.type
        val type = latest?.let { itemType }
        // Covers of a card not collected: a cover find, the card still to get (owner, 2026-12-31)
        val cover = CoverFind.starts(itemType, kind, collected = dao.collectingFindCount(itemId) > 0)
        val joins = latest != null && FindChoice.joins(latest, dao.photosOfFind(latest.id), at.takeIf { timed }, timed, type, kind)
        val findId = if (joins) latest!!.id else newId().also { f ->
            dao.insertFind(
                Acquisition(
                    id = f, itemId = itemId, acquiredAt = at,
                    lat = centre?.first, lng = centre?.second, via = Via.MANUAL, createdAt = now(),
                    quantity = if (cover) CoverFind.QUANTITY else 1,
                ),
            )
            if (cover) log.i("Share", "Cover find $f for card $itemId: not collected")
        }
        // A picture already at the place, on this thing or another one there, is not added again (#296)
        val here = photosAtPlace(itemId, mates ?: placeMates())
        var copied = 0
        var already = 0
        for (p in photos) {
            val uri = android.net.Uri.parse(p.uri)
            val info = pickedInfo(uri)
            if (SamePhoto.isIn(info.displayName, info.sizeBytes, here)) { already++; onPhoto(); continue }
            if (attachFromGallery(context, findId, uri, kind, original = originals[p.uri], keepCover = true)) copied++
            onPhoto()
        }
        log.i("Share", "Added $copied of ${photos.size} shared photos to item $itemId ($already already at the place)")
        copied
    }

    /**
     * Whether a picture picked on an item page is at [itemId]'s place already, on it or another thing there, by the name
     * and size the gallery gives ([SamePhoto]), as a share checks (adding matrix, 2026-12-31: the same gallery photo
     * chosen twice on a stamp's page was added twice). Asked before any find is made for it.
     */
    suspend fun pickedAlreadyHere(itemId: String, picked: android.net.Uri): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val info = pickedInfo(picked)
        SamePhoto.isIn(info.displayName, info.sizeBytes, photosAtPlace(itemId, placeMates()))
    }

    /**
     * A gallery photo chosen on New collectible (S24 run, finding 6), on the new thing's find [findId] and sorted like
     * any other. A screenshot chosen for a new station stamp is an Ekitag ([PhotoSort]): it goes on the station's Ekitag,
     * or a new one of your own there, as on the stamp's page ([KindRoute]; kind-swap leftover, 2026-12-31: it went on
     * the stamp). Returns the find it went on.
     */
    suspend fun addNewItemPhoto(context: android.content.Context, itemId: String, findId: String, picked: android.net.Uri): String {
        if (dao.item(itemId)?.type != ItemType.EKI_STAMP || !pickedIsScreenshot(picked)) {
            attachFromGallery(context, findId, picked, PhotoKind.OTHER)
            return findId
        }
        val tag = routedItem(itemId, PhotoKind.EKITAG)
        val taken = readShared(picked).takenAt
        val find = if (dao.latestFindId(tag) != null) findOf(tag, taken, timed = taken != null, kind = PhotoKind.EKITAG) else logFindFromPhoto(tag, picked)
        log.i("Photo", "A screenshot chosen for new station stamp $itemId goes on Ekitag $tag")
        attachFromGallery(context, find, picked, PhotoKind.EKITAG)
        return find
    }

    /**
     * Whether a picked picture looks like a manhole cover and shows no card, as Add photos reads it
     * ([io.github.thisisartman.collectibles.photo.PhotoText]: no card frame at all, and a cover's rim found). Read at
     * about 1000 px; false when it can't be read.
     */
    private suspend fun looksLikeCover(uri: android.net.Uri): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 1000) sample *= 2
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching false
            try {
                !io.github.thisisartman.collectibles.photo.CardTrim.looksLikeCard(bmp) && io.github.thisisartman.collectibles.photo.CoverCrop.looksLikeCover(bmp)
            } finally { bmp.recycle() }
        }.getOrDefault(false)
    }

    /** Each thing's place mates by id, as Nearby groups them ([io.github.thisisartman.collectibles.ui.Places.mates]). */
    suspend fun placeMates(): Map<String, List<String>> = kotlinx.coroutines.withContext(Dispatchers.Default) {
        io.github.thisisartman.collectibles.ui.Places.mates(dao.observeItemRows().first())
    }

    /** Every photo on the things at [itemId]'s place ([mates]), its own included. */
    suspend fun photosAtPlace(itemId: String, mates: Map<String, List<String>>): List<Photo> =
        (mates[itemId] ?: listOf(itemId)).flatMap { dao.photosOfItem(it) }

    /**
     * A stamp from a notebook page (owner, 2026-11-09). Never the photo's time and place: the page is photographed
     * at home long after. An item already collected only gains the photo; otherwise it is found on [acquiredAt] when
     * the person gives a day, else today (#194: never "had before Meguri").
     */
    suspend fun addNotebookStamp(itemId: String, picture: android.net.Uri, acquiredAt: Long?): Boolean {
        // The same picture saved again is not added twice (adding matrix, 2026-12-31), as on the item page
        if (pickedAlreadyHere(itemId, picture)) { log.i("Notebook", "Stamp picture for item $itemId is at its place already: not added again"); return false }
        return addOldPhoto(itemId, picture, acquiredAt, PhotoKind.STAMP, tag = "Notebook")
    }

    /**
     * A photo of something collected earlier: from a notebook page, or from a photo file (#188). An item already
     * collected only gains the photo; otherwise it is found on [acquiredAt] (a day at noon), or now (#194).
     */
    suspend fun addOldPhoto(
        itemId: String, picture: android.net.Uri, acquiredAt: Long?, kind: String,
        name: String? = null, size: Long? = null, tag: String = "Import", cutStamps: Boolean = false, timed: Boolean = false,
        /** [kind] was picked by hand in Add photos: kept as picked (owner, 2027-01-01). */
        asked: Boolean = false,
    ): Boolean = addOldPhotoFind(itemId, picture, acquiredAt, kind, name, size, tag, cutStamps, timed, asked) != null

    /** [addOldPhoto], giving the find the photo landed on; null when nothing was added. */
    suspend fun addOldPhotoFind(
        itemId: String, picture: android.net.Uri, acquiredAt: Long?, kind: String,
        name: String? = null, size: Long? = null, tag: String = "Import", cutStamps: Boolean = false, timed: Boolean = false,
        asked: Boolean = false,
    ): String? {
        // An Ekitag picked for a station's stamp goes on its Ekitag, a stamp picked for an Ekitag on its stamp ([KindRoute])
        @Suppress("NAME_SHADOWING") val itemId = routedItem(itemId, kind)
        val item = dao.item(itemId)
        // The photo is copied first, and the find and its photo are written together after (Poco, 2027-01-01: Meguri
        // closed during Add left Yairo Station collected with no photo): closed before, nothing is added; a photo that
        // can't be copied adds nothing either, so no find is left without the picture it was added for
        val copied = copyPicked(context, item, "item $itemId", picture, kind, name, size, cutStamps, asked = asked)
        // Named as the review names it: a card's Card photo is a card, not a stamp (round 7 on the phone)
        val word = AddPhotos.count(kind, item?.type).name.lowercase().replace('_', ' ')
        if (copied == null) { log.w(tag, "Old $word photo for item $itemId could not be copied: nothing added"); return null }
        val findId = db.withTransaction {
            findOf(itemId, acquiredAt, timed, kind).also { recordPicked(it, copied, keepCover = true) }
        }
        log.i(tag, "Old $word photo for item $itemId (photo copied: true)")
        return findId
    }

    /** Of [findIds], those no longer in Meguri (removed, or their item deleted). */
    suspend fun goneFinds(findIds: Collection<String>): Set<String> =
        findIds.filterTo(HashSet()) { dao.find(it) == null }

    private val looks by lazy { io.github.thisisartman.collectibles.photo.PictureLooks(context) }

    /**
     * The picked photos that are in Meguri already ([AddPhotos.alreadyIn], owner 2026-12-26), by address: the same file
     * by the name and size the gallery gives, as kept for every photo added; else a picture on an item that looks the
     * same ([PictureLook]): each stored photo by its picture before any cut and by its copy as shown
     * ([AddPhotos.lookAddresses]). Photos whose file is gone count by name and size only. Every picked photo's look
     * comes back too, so copies of one picture in the batch count as one ([AddPhotos.placeByPosition]).
     */
    suspend fun alreadyAdded(uris: List<android.net.Uri>): AddPhotos.InMeguri = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext AddPhotos.InMeguri()
        val t0 = now()
        val picked = uris.associate { it.toString() to looks.of(it.toString()) }
        val pickedLooks = picked.mapNotNull { (u, l) -> l?.let { u to it } }.toMap()
        val finds = dao.allFinds()
        val itemOf = finds.associate { it.id to it.itemId }
        val photos = dao.allPhotos().filter { itemOf[it.acquisitionId] != null }
        if (photos.isEmpty()) return@withContext AddPhotos.InMeguri(looks = pickedLooks)
        val stored0 = photos.map { AddPhotos.Stored(itemOf[it.acquisitionId]!!, it.displayName, it.sizeBytes) }
        val out = LinkedHashMap<String, AddPhotos.Already>()
        val rest = mutableListOf<String>()
        for (u in uris) {
            val info = pickedInfo(u)
            val hit = AddPhotos.alreadyIn(info.displayName, info.sizeBytes, null, stored0)
            if (hit != null) out[u.toString()] = hit else rest += u.toString()
        }
        if (rest.isNotEmpty()) {
            val addresses = photos.flatMap { AddPhotos.lookAddresses(it) }
            val stored = looks.stored(addresses)
            // Each with its find's day: an Ekitag screen of another day is another visit (Poco, 2027-01-01)
            val withLooks = AddPhotos.storedLooks(photos, itemOf, stored, finds.associate { it.id to it.acquiredAt })
            log.d("AddPhotos", "Looks of ${uris.size} picked and ${addresses.size} stored pictures in ${now() - t0} ms; " +
                "${stored.count { it.value == null }} stored and ${picked.count { it.value == null }} picked could not be read")
            // One line per photo for the next phone check: the nearest stored look, and how many bits apart
            for ((i, u) in uris.map { it.toString() }.withIndex()) {
                if (u !in rest) { log.d("AddPhotos", "Look ${i + 1}/${uris.size}: same file"); continue }
                val look = picked[u]
                if (look == null) { log.d("AddPhotos", "Look ${i + 1}/${uris.size}: could not be read"); continue }
                AddPhotos.alreadyIn(null, null, look, withLooks)?.let { out[u] = it }
                val near = AddPhotos.nearestLook(look, withLooks)
                log.d("AddPhotos", "Look ${i + 1}/${uris.size}: " + (near?.let { "nearest ${it.first}, ${it.second} bits apart" } ?: "no stored look"))
            }
        }
        AddPhotos.InMeguri(out, pickedLooks)
    }

    /** An item as it is before Add photos adds to it ([AddPhotos.plan]): its latest find and that find's photos. */
    /** The finds on the phone within the 30-minute rule of any of [times] ([AddPhotos.findTimes]). */
    suspend fun findTimes(times: List<Long>): List<AddPhotos.FindTime> =
        if (times.isEmpty()) emptyList()
        else kotlinx.coroutines.withContext(Dispatchers.IO) { AddPhotos.findTimes(dao.allFinds(), dao.allPhotos(), times) }

    suspend fun addPhotosBefore(itemId: String, cover: String?): AddPhotos.Before? {
        val item = dao.item(itemId) ?: return null
        val latest = dao.latestFindId(itemId)?.let { dao.find(it) }
        return AddPhotos.Before(item.type, latest, latest?.let { dao.photosOfFind(it.id) }.orEmpty(), cover, collected = dao.collectingFindCount(itemId) > 0)
    }

    /**
     * The find an old photo goes on ([FindChoice.joins]): the item's latest find, or a find of its own on another day
     * or for a second stamp or tag. [timed]: [acquiredAt] is when the photo was taken, so the find keeps that time and
     * is not a catch-up (owner, 2026-12-22: "The date was in the photo metadata"). Otherwise [acquiredAt] is a day at
     * noon, or null for now: a day without a time (BULK), like "Already went", so no time shows.
     */
    suspend fun findOf(itemId: String, acquiredAt: Long?, timed: Boolean = false, kind: String? = null): String {
        val latest = dao.latestFindId(itemId)?.let { dao.find(it) }
        val itemType = if (kind != null) dao.item(itemId)?.type else null
        val type = if (latest != null) itemType else null
        // A cover photo of a card not collected: a cover find, the card still to get (owner, 2026-12-31)
        val cover = kind != null && CoverFind.starts(itemType, kind, collected = dao.collectingFindCount(itemId) > 0)
        val photos = if (type != null && latest != null) dao.photosOfFind(latest.id) else emptyList()
        if (latest != null && FindChoice.joins(latest, photos, acquiredAt, timed, type, kind ?: PhotoKind.OTHER)) return latest.id
        val f = if (cover) CoverFind.newFind(newId(), itemId, acquiredAt, timed, now()) else FindChoice.newFind(newId(), itemId, acquiredAt, timed, now())
        dao.insertFind(f)
        log.i("Log", "${if (cover) "Cover find" else "Find"} ${f.id} for item $itemId from an old photo (${if (f.via == Via.BULK) "day only" else "with its time"}${if (latest != null) ", a find of its own" else ""})")
        return f.id
    }

    /**
     * The thing a photo of [kind] picked for [itemId] goes on ([KindRoute]): the station's Ekitag for an Ekitag picked
     * for its stamp, its stamp for a stamp picked for an Ekitag, a new Ekitag of your own at a station with none; else
     * [itemId] itself.
     */
    suspend fun routedItem(itemId: String, kind: String): String {
        val item = dao.item(itemId) ?: return itemId
        // Only an Ekitag photo on a stamp or a stamp photo on an Ekitag goes elsewhere: nothing else reads the place
        val swaps = (item.type == ItemType.EKI_STAMP && kind == PhotoKind.EKITAG) || (item.type == ItemType.EKITAG && kind == PhotoKind.STAMP)
        if (!swaps) return itemId
        val mates = placeMates()[itemId].orEmpty().toSet()
        val here = dao.allItems().filter { it.id in mates }
        return when (val to = KindRoute.route(item, kind, here)) {
            is KindRoute.To.Item -> to.id.also { if (it != itemId) log.i("Photo", "A $kind photo picked for $itemId (${item.type}) goes on $it") }
            is KindRoute.To.NewTag -> addOwnTag(item, null, null, null).also { log.i("Photo", "An Ekitag photo picked for station stamp $itemId goes on a new Ekitag $it") }
        }
    }

    /** Whether a picked picture is a phone screenshot ([io.github.thisisartman.collectibles.photo.PhotoSort.isScreenshot]), read from its size. */
    suspend fun pickedIsScreenshot(picked: android.net.Uri): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { context.contentResolver.openInputStream(picked)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) } }
        isScreenshot(picked, o.outWidth.coerceAtLeast(0), o.outHeight.coerceAtLeast(0))
    }

    /**
     * Edit details' Save: only the fields that page edits ([EditedFields]) go onto the item as it is now, so a display
     * picture or "No stamp here" set while the page was open is kept (#269 D5: the whole item as it was when the page
     * opened used to be written back).
     */
    suspend fun editItem(item: Item) {
        val now = now()
        db.withTransaction {
            val current = dao.item(item.id) ?: item
            dao.upsertItem(EditedFields.onto(current, item).copy(editedAt = now, updatedAt = now))
        }
        log.i("Item", "Edited ${item.id}: name, place or position")
    }

    /**
     * The cover position read off a scanned card (#203). Only fills an empty one, so a position you set in Edit details
     * (or one the catalogue gave) stays; and it is not an edit, so catalogue updates still reach the card.
     */
    /** What your new Spot is (owner, 2026-12-05): a station, shrine, roadside station, dam, city or town. */
    suspend fun setPlaceKind(itemId: String, kind: String?) {
        if (dao.setPlaceKind(itemId, kind, now()) > 0) log.i("Add", "Spot $itemId is a ${kind ?: "plain Spot"}")
    }

    suspend fun setScannedCover(itemId: String, lat: Double, lng: Double): Boolean {
        val n = dao.setCoverIfEmpty(itemId, lat, lng, now())
        if (n > 0) log.i("Scan", "Cover position for $itemId read off the card")
        return n > 0
    }

    fun photoLabels(): Flow<List<PhotoLabelRow>> = dao.observePhotoLabels()

    /** A photo's label (Task 5.7): a default sets the role and clears the label; your own label keeps the role (a Cover stays a Cover). */
    suspend fun setPhotoLabel(photoId: String, role: String, label: String?) {
        dao.setPhotoRoleAndLabel(photoId, role, label)
        log.i("Photo", "Label of $photoId is now $role" + if (label != null) " (own label)" else "")
        dao.photo(photoId)?.let { autoCover(photoId, it.acquisitionId) }
    }

    suspend fun setPhotoKind(photoId: String, kind: String) {
        dao.setPhotoRole(photoId, kind)
        log.i("Photo", "Kind of $photoId is now $kind")
        dao.photo(photoId)?.let { collectOnCard(it.acquisitionId, kind) }
        // Marking a photo as the item's main kind can make it the display picture too
        dao.photo(photoId)?.let { autoCover(photoId, it.acquisitionId) }
    }

    suspend fun removePhoto(photoId: String) {
        val p = dao.photo(photoId)
        db.withTransaction { dao.deletePhoto(photoId); dao.clearMissingCovers() }
        p?.let { io.github.thisisartman.collectibles.photo.PhotoStore.delete(context, it.contentUri, it.originalUri) }
        log.i("Photo", "Removed photo $photoId from its find, with Meguri's copy (a camera original stays in the gallery)")
    }

    /**
     * Saves an edit of a photo (#208): a new copy cut from its kept original, under a new name so nothing shows the
     * old picture; the photo keeps its id, kind and display-picture choice, and its original stays. A photo with no
     * original first gets the photo as it is as its original ([io.github.thisisartman.collectibles.photo.EditOriginal]).
     * False if the picture couldn't be read or written; then the photo shows as before.
     */
    suspend fun editPhoto(photoId: String, edit: io.github.thisisartman.collectibles.photo.PhotoEdit): Boolean = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        // The backup lock, so a backup never zips a photo halfway through being replaced
        backup.lock.withLock {
            val p = dao.photo(photoId) ?: return@withLock false
            val plan = io.github.thisisartman.collectibles.photo.EditOriginal.plan(
                p.contentUri, p.originalUri, p.originalUri?.let { store.exists(context, it) } == true, store.isApp(p.contentUri),
            )
            val source = plan.source
            if (!store.exists(context, source)) {
                log.w("Photo", "Edit of $photoId: its picture isn't in the app")
                return@withLock false
            }
            // A photo with no original keeps itself, as it was before this edit, as its original (owner, 2026-11-28),
            // so the first crop is never for good
            val original = plan.storeOriginal?.also { dao.setPhotoOriginal(photoId, it) } ?: p.originalUri
            val uri = store.saveEdit(context, source, photoId, edit) ?: run {
                log.w("Photo", "Edit of $photoId could not be written")
                return@withLock false
            }
            dao.setPhotoUri(photoId, uri)
            edit.clean?.let { dao.setPhotoCleaned(photoId, it) }
            // Where the edit screen opens next time: this edit, made on the original kept above
            edit.memory?.let { dao.setPhotoLastEdit(photoId, it) }
            if (p.contentUri != uri && p.contentUri != original) store.delete(context, p.contentUri)
            log.i("Photo", "Edited $photoId: ${edit.quarterTurns} turns, ${edit.degrees} degrees, circle ${edit.circle}, corners ${edit.quad != null}, filter ${edit.clean}, original stored now ${plan.storeOriginal != null}")
            true
        }
    }

    /**
     * Once, and again after every restore (owner, 2026-12-16, on their backup): photos already in the book put where
     * they belong. An Ekitag screenshot on a station stamp is dropped when it is a copy of an Ekitag picture already
     * there ([io.github.thisisartman.collectibles.photo.PhotoTidy.isCopy], or the same file as one dropped), else moved
     * to an Ekitag of its own at the station, found on the same day, whose line its page asks. A photo kept as Other
     * that shows a card, a cover or a stamp is filed as that and cut, through the edit (its original kept, so the cut
     * can be undone in the edit screen). What was done, for the log; null when it had run already.
     */
    suspend fun tidyPhotos(): String? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val tidy = io.github.thisisartman.collectibles.photo.PhotoTidy
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        val prefs = context.getSharedPreferences(tidy.PREFS, android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(tidy.DONE, false)) return@withContext null
        val items = dao.allItems().associateBy { it.id }
        val finds = dao.allFinds().associateBy { it.id }
        val photos = dao.allPhotos()
        fun itemOf(p: Photo) = finds[p.acquisitionId]?.let { items[it.itemId] }
        fun thumb(p: Photo) = runCatching { store.load(context, p.contentUri, 128)?.let { b -> tidy.thumb(b).also { b.recycle() } } }.getOrNull()
        fun hash(p: Photo) = runCatching {
            if (!store.isApp(p.contentUri)) null
            else java.security.MessageDigest.getInstance("SHA-256").digest(store.file(context, p.contentUri).readBytes()).joinToString("") { "%02x".format(it) }
        }.getOrNull()
        var dropped = 0; var moved = 0; var sorted = 0
        // Ekitag screenshots on station stamps: copies first, by look, then by file, so the order of the book doesn't matter
        val tags = photos.filter { it.role == PhotoKind.EKITAG && itemOf(it)?.type == ItemType.EKITAG }
            .mapNotNull { p -> thumb(p)?.let { t -> itemOf(p)!! to t } }.toMutableList()
        val onStamps = photos.filter { it.role == PhotoKind.EKITAG && itemOf(it)?.type == ItemType.EKI_STAMP }
        val droppedFiles = mutableSetOf<String>()
        val rest = mutableListOf<Photo>()
        for (p in onStamps) {
            val station = itemOf(p) ?: continue
            val t = thumb(p) ?: continue
            if (tags.any { (tag, u) -> tidy.isCopy(tidy.diff(t, u), tidy.sameStation(tag, station)) }) {
                hash(p)?.let { droppedFiles += it }
                removePhoto(p.id); dropped++
                log.i("Photo", "Tidy: Ekitag screenshot ${p.id} on the ${station.id} stamp is a copy of a tag's picture, dropped")
            } else rest += p
        }
        for (p in rest) {
            val station = itemOf(p) ?: continue
            if (finds[p.acquisitionId] == null) continue
            if (hash(p)?.let { it in droppedFiles } == true) {
                removePhoto(p.id); dropped++
                log.i("Photo", "Tidy: Ekitag screenshot ${p.id} on the ${station.id} stamp is the same file as one dropped, dropped")
                continue
            }
            val t = thumb(p)
            // A second copy of this screenshot on another stamp drops against the tag made now
            if (t != null && tags.any { (tag, u) -> tidy.isCopy(tidy.diff(t, u), tidy.sameStation(tag, station)) }) {
                removePhoto(p.id); dropped++
                continue
            }
            // Not a copy: the station repair moves it to the station's Ekitag at its own time (2026-12-22, [repairStations])
            moved++
            log.d("Photo", "Tidy: Ekitag screenshot ${p.id} on the ${station.id} stamp is left for the station repair")
        }
        // Photos kept as Other, filed by what they show and cut as they would be on the way in
        for (p in photos.filter { it.role == PhotoKind.OTHER && !it.missing }) {
            val item = itemOf(p) ?: continue
            val bmp = runCatching { store.load(context, p.contentUri, 1600) }.getOrNull() ?: continue
            val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
            val card = io.github.thisisartman.collectibles.photo.PhotoSort.isCardType(item.type)
            val plan: Pair<String, io.github.thisisartman.collectibles.photo.PhotoEdit>? = runCatching {
                val whole = io.github.thisisartman.collectibles.photo.EditRect(0f, 0f, 1f, 1f)
                fun cut(kind: String, crop: io.github.thisisartman.collectibles.photo.EditRect, circle: Boolean = false, quad: List<Float>? = null, clean: Boolean? = null, enhance: Boolean = false) =
                    kind to io.github.thisisartman.collectibles.photo.PhotoEdit(0, 0f, crop, circle, false, quad = quad, clean = clean, enhance = enhance)
                when {
                    card -> {
                        val corners = io.github.thisisartman.collectibles.photo.CardTrim.corners(bmp)
                        if (corners.second == io.github.thisisartman.collectibles.photo.CardTrim.Result.OK && corners.first != null) {
                            val q = io.github.thisisartman.collectibles.photo.EditQuad.clamp(corners.first!!, w, h)
                            cut(PhotoKind.STAMP, whole, quad = io.github.thisisartman.collectibles.photo.EditQuad.toShares(q, w, h), enhance = true)
                        } else io.github.thisisartman.collectibles.photo.CoverCrop.find(bmp)?.let { c ->
                            val r = c.r * 1.03f
                            cut(PhotoKind.MANHOLE, io.github.thisisartman.collectibles.photo.EditRect(
                                ((c.cx - r) / w).coerceAtLeast(0f), ((c.cy - r) / h).coerceAtLeast(0f),
                                ((c.cx + r) / w).coerceAtMost(1f), ((c.cy + r) / h).coerceAtMost(1f)), circle = true)
                        }
                    }
                    item.type != ItemType.PLACE && io.github.thisisartman.collectibles.data.PhotoBundle.cropsStamp(item.type, PhotoKind.STAMP) ->
                        // An oval or a flattened page isn't a plain box: the tidy pass leaves those to the recut pass
                        io.github.thisisartman.collectibles.photo.StampCrop.plan(bmp)?.takeIf { it.ellipse == null && it.page == null }?.let { s ->
                            val b = s.square
                            cut(if (item.type == ItemType.GOSHUIN) PhotoKind.GOSHUIN else PhotoKind.STAMP,
                                io.github.thisisartman.collectibles.photo.EditRect(b.left, b.top, b.right, b.bottom),
                                circle = s.shape == io.github.thisisartman.collectibles.photo.StampShape.Shape.ROUND, clean = s.clean)
                        }
                    else -> null
                }
            }.getOrNull()
            bmp.recycle()
            if (plan == null) continue
            dao.setPhotoRole(p.id, plan.first)
            editPhoto(p.id, plan.second)
            sorted++
            log.i("Photo", "Tidy: Other photo ${p.id} on ${item.id} filed as ${plan.first} and cut")
        }
        prefs.edit().putBoolean(tidy.DONE, true).apply()
        "dropped $dropped, left for the station repair $moved, sorted $sorted".also { log.i("Photo", "Tidy: $it") }
    }

    // ---- Stations with several lines (owner, 2026-12-22): finds made before, repaired ([StationRepair]) ----

    private val passPrefs get() = context.getSharedPreferences(io.github.thisisartman.collectibles.photo.PhotoTidy.PREFS, android.content.Context.MODE_PRIVATE)

    /** Stations on the phone split into a stamp per operator, before the repair ([CatalogAndBackup.ensureStationOperators]). */
    suspend fun ensureStationOperators(): String? = backup.ensureStationOperators()

    suspend fun repairData(): StationRepair.Data = kotlinx.coroutines.withContext(Dispatchers.IO) {
        StationRepair.Data(dao.allItems(), dao.allFinds(), dao.allPhotos(), dao.allLineStations())
    }

    fun repairDeclined(): Set<String> = passPrefs.getStringSet(StationRepair.DECLINED, null).orEmpty().toSet()
    fun repairDone(): Set<String> = passPrefs.getStringSet(StationRepair.DONE_FINDS, null).orEmpty().toSet()
    private fun remember(key: String, id: String) {
        val now = passPrefs.getStringSet(key, null).orEmpty().toSet() + id
        passPrefs.edit().putStringSet(key, now).apply()
    }

    /** [changes] written in one transaction, each logged with what it replaced, so it can be put back by hand. */
    private suspend fun applyRepair(changes: List<StationRepair.Change>, why: String) {
        if (changes.isEmpty()) return
        backup.lock.withLock {
            db.withTransaction {
                for (c in changes) {
                    when (c) {
                        is StationRepair.Change.FindTime -> dao.find(c.findId)?.let { f ->
                            log.i("Repair", "$why: find ${f.id} time ${f.acquiredAt} ${f.via} -> ${c.at} ${c.via}")
                            dao.setFindTime(f.id, c.at, c.via.name)
                        }
                        is StationRepair.Change.FindItem -> dao.find(c.findId)?.let { f ->
                            log.i("Repair", "$why: find ${f.id} item ${f.itemId} -> ${c.itemId}")
                            dao.setFindItem(f.id, c.itemId)
                        }
                        is StationRepair.Change.NewFind -> { log.i("Repair", "$why: new find ${c.find.id} on ${c.find.itemId} at ${c.find.acquiredAt} ${c.find.via}"); dao.insertFind(c.find) }
                        is StationRepair.Change.PhotoTo -> dao.photo(c.photoId)?.let { p ->
                            log.i("Repair", "$why: photo ${p.id} find ${p.acquisitionId} -> ${c.findId}")
                            dao.movePhoto(p.id, c.findId)
                        }
                        is StationRepair.Change.NewItem -> { log.i("Repair", "$why: new Ekitag of your own ${c.item.id} at ${c.item.nameJa}"); dao.insertItem(c.item) }
                        is StationRepair.Change.DropItem -> dao.item(c.itemId)?.let { i ->
                            log.i("Repair", "$why: your item ${i.id} (${i.type}, ${i.nameJa}, ${i.nameRomaji}, notes ${i.notes}) removed, its finds moved")
                            if (dao.findCount(i.id) == 0) dao.deleteItem(i.id)
                        }
                        is StationRepair.Change.Cover -> dao.item(c.itemId)?.let { i -> dao.setCover(i.id, c.photoId, now()) }
                    }
                }
            }
        }
    }

    /**
     * Once after the update and again after a restore: catch-ups timed from a photo get their time, and finds split
     * where it is sure (a second visit on one line, an Ekitag screenshot on a stamp where the station has one tag).
     * What needs the person (links, which line) waits for [repairQuestions]. What was done, for the log; null when it
     * had run already.
     */
    suspend fun repairStations(force: Boolean = false): String? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (!force && passPrefs.getBoolean(StationRepair.RAN, false)) return@withContext null
        var d = repairData()
        val retimes = StationRepair.retimes(d)
        applyRepair(retimes.flatMap { StationRepair.changes(it) }, "Re-timed from its photo")
        d = repairData()
        val split = autoRegroups(d)
        passPrefs.edit().putBoolean(StationRepair.RAN, true).apply()
        "re-timed ${retimes.size}, split or moved $split".also { log.i("Repair", "Stations: $it") }
    }

    private suspend fun autoRegroups(d: StationRepair.Data, only: Set<String>? = null): Int {
        val waiting = StationRepair.links(d, repairDeclined()).map { it.userItemId }.toSet()
        var n = 0
        for (r in StationRepair.regroups(d, repairDone(), waiting)) {
            if (only != null && r.findId !in only) continue
            val auto = r.auto ?: continue
            applyRepair(StationRepair.changes(repairData(), r, auto, now(), ::newId), "Split")
            n++
        }
        return n
    }

    /** What the repair asks: the next link offer, else the finds of one station whose photos need a line. */
    data class RepairQuestions(val links: List<StationRepair.Link>, val regroups: List<StationRepair.Regroup>, val data: StationRepair.Data)

    suspend fun repairQuestions(): RepairQuestions = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val d = repairData()
        val links = StationRepair.links(d, repairDeclined())
        RepairQuestions(links, StationRepair.regroups(d, repairDone(), links.map { it.userItemId }.toSet()).filter { it.ask }, d)
    }

    /** A link answered: Merge moves the finds to the catalogue's station (and splits what is sure); Skip is kept. */
    suspend fun answerLink(link: StationRepair.Link, yes: Boolean) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (!yes) { remember(StationRepair.DECLINED, link.userItemId); log.i("Repair", "Link ${link.userItemId} to ${link.catalogItemId}: kept apart"); return@withContext }
        val d = repairData()
        val moved = d.finds.filter { it.itemId == link.userItemId }.map { it.id }.toSet()
        applyRepair(StationRepair.changes(d, link), "Linked")
        autoRegroups(repairData(), moved)
    }

    // ---- Custom spots (owner, 2027-01-02): a region that brings one's place asks to merge, never moves it by itself ----

    fun customDeclined(): Set<String> = passPrefs.getStringSet(CustomSpots.DECLINED, null).orEmpty().toSet()

    /** The merges to offer now ([CustomSpots.matches]), without the pairs answered Skip. */
    suspend fun customMatches(): List<CustomSpots.Match> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        CustomSpots.matches(repairData(), customDeclined())
    }

    private val _customOffers = kotlinx.coroutines.flow.MutableStateFlow<List<CustomSpots.Offer>>(emptyList())
    /** The merges waiting for an answer, for the region's row, the custom spot's page and Unclassified finds. */
    val customOffers: kotlinx.coroutines.flow.StateFlow<List<CustomSpots.Offer>> = _customOffers

    /**
     * The merge the custom spot's page menu offers (owner, 2027-01-02: after Skip the page still offers Merge): the
     * best match for [spotId], a skipped pair included; null when nothing is like it.
     */
    suspend fun customMergeFor(spotId: String): CustomSpots.Offer? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching { CustomSpots.offers(repairData(), emptySet(), only = spotId).firstOrNull() }.getOrNull()
    }

    /** Looks again, after a region download or update, an Add, or an answer. */
    suspend fun refreshCustomOffers() = kotlinx.coroutines.withContext(Dispatchers.IO) {
        _customOffers.value = runCatching { CustomSpots.offers(repairData(), customDeclined()) }
            .onFailure { log.w("CustomSpot", "Looking for merges failed: $it") }.getOrDefault(emptyList())
    }

    /**
     * A merge answered. Merge: the custom spot's finds (with their days, photos and notes) go to the catalogue's item,
     * its own notes on its first find, its cover where the item has none, then the spot goes; an Ekitag photo on a
     * station's stamp is put on the station's Ekitag as the repair does. Skip: remembered, never asked again.
     */
    suspend fun answerCustomMatch(m: CustomSpots.Match, merge: Boolean) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (!merge) {
            remember(CustomSpots.DECLINED, m.key)
            log.i("CustomSpot", "Spot ${m.spotId} and ${m.catalogItemId}: not the same")
            refreshCustomOffers()
            return@withContext
        }
        val plan = CustomSpots.merge(repairData(), m)
        if (plan.drop == null) { refreshCustomOffers(); return@withContext }
        backup.lock.withLock {
            db.withTransaction {
                plan.notes?.let { (findId, notes) -> dao.find(findId)?.let { dao.updateFinds(listOf(it.copy(notes = notes))) } }
            }
        }
        applyRepair(plan.moves + listOfNotNull(plan.cover?.let { StationRepair.Change.Cover(m.catalogItemId, it) }) + StationRepair.Change.DropItem(plan.drop), "Merged custom spot")
        autoRegroups(repairData(), plan.moves.map { it.findId }.toSet())
        log.i("CustomSpot", "Spot ${m.spotId} merged into ${m.catalogItemId}: ${plan.moves.size} finds")
        refreshCustomOffers()
    }

    /** Which line each photo is, answered ([assign]: photo id to item id); null leaves the finds as they are. */
    suspend fun answerRegroup(regroups: List<StationRepair.Regroup>, assign: Map<String, String>?) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        for (r in regroups) {
            if (assign != null) {
                val mine = r.entries.associate { e -> e.photo.id to (assign[e.photo.id] ?: e.preset ?: StationRepair.NEW_TAG) }
                applyRepair(StationRepair.changes(repairData(), r, mine, now(), ::newId), "Split by line")
            } else log.i("Repair", "Find ${r.findId}: left as it is")
            remember(StationRepair.DONE_FINDS, r.findId)
        }
    }

    /**
     * Once after each update and again after a restore (owner, 2026-12-18): photos already in the book cut as a photo
     * coming in is now, through the import's own cut ([io.github.thisisartman.collectibles.photo.PhotoRecut]). One
     * photo at a time, off the main thread; a photo edited by hand is never touched, and one the app isn't sure of
     * stays as it is. [version] is the app's version. What was done, for the log; null when it had run already.
     */
    suspend fun recutPhotos(version: String): String? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val recut = io.github.thisisartman.collectibles.photo.PhotoRecut
        val prefs = context.getSharedPreferences(io.github.thisisartman.collectibles.photo.PhotoTidy.PREFS, android.content.Context.MODE_PRIVATE)
        // Once per version of the app and of the card finder, so a new finder looks again at photos it left
        val key = recut.key(version)
        if (!recut.due(prefs.getString(recut.RAN, null), key)) return@withContext null
        // Photos left by a pass for this key that stopped halfway are not looked at again; a new key looks again
        if (prefs.getString(recut.LOOKED_FOR, null) != key) prefs.edit().putString(recut.LOOKED_FOR, key).remove(recut.LOOKED).commit()
        val looked = prefs.getStringSet(recut.LOOKED, null).orEmpty().toMutableSet()
        val items = dao.allItems().associateBy { it.id }
        val finds = dao.allFinds().associateBy { it.id }
        val t0 = System.currentTimeMillis()
        var cut = 0; var left = 0
        for (p in dao.allPhotos()) {
            if (p.id in looked) continue
            val item = finds[p.acquisitionId]?.let { items[it.itemId] } ?: continue
            if (recutSource(p, item.type) == null) continue
            if (recutPhoto(p.id, item)) cut++
            else {
                left++
                looked += p.id
                prefs.edit().putStringSet(recut.LOOKED, looked.toSet()).apply()
            }
            kotlinx.coroutines.yield()
        }
        prefs.edit().putString(recut.RAN, key).apply()
        "cut $cut, left $left in ${System.currentTimeMillis() - t0} ms".also { log.i("Photo", "Photos already in the book: $it") }
    }

    private fun recutSource(p: Photo, type: ItemType): io.github.thisisartman.collectibles.photo.PhotoRecut.Source? {
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        return io.github.thisisartman.collectibles.photo.PhotoRecut.source(
            p, type, p.originalUri?.let { store.exists(context, it) } == true, store.exists(context, p.contentUri),
        )
    }

    /**
     * One photo of [item] cut by [recutPhotos], as it is now (an edit saved meanwhile is left alone), under the backup
     * lock as an edit is; its original kept first. Whether it was cut.
     */
    private suspend fun recutPhoto(photoId: String, item: Item): Boolean = backup.lock.withLock {
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        val recut = io.github.thisisartman.collectibles.photo.PhotoRecut
        val p = dao.photo(photoId) ?: return@withLock false
        val s = recutSource(p, item.type) ?: return@withLock false
        val upright = io.github.thisisartman.collectibles.photo.CardUpright()
        var decision: io.github.thisisartman.collectibles.photo.PhotoSort.Decision? = null
        val uri = store.recut(
            context, s.uri, p.id,
            // As on the way in, the photo's kind given: the app's own copy, so no screenshot by its shape
            decide = { bmp ->
                sort(item.type, p.role, bmp, p.displayName, p.relativePath, camera = true, cutStamps = true)
                    .takeIf { recut.fits(p.role, it) }.also { decision = it }
            },
            turnCard = upright::turn,
            keep = { d -> io.github.thisisartman.collectibles.photo.PhotoSort.sure(d.crop, true, upright.code, item.code) },
        )
        if (uri == null) {
            log.d("Photo", "Photos already in the book: ${p.id} (${p.role}) left, ${decision?.crop ?: "no cut"}" + (upright.code?.let { ", card reads $it" } ?: ""))
            return@withLock false
        }
        s.keepFirst?.let { dao.setPhotoOriginal(p.id, it) }
        dao.setPhotoUri(p.id, uri)
        val after = recut.applied(p, s, uri)
        if (p.contentUri != uri && p.contentUri != after.originalUri) store.delete(context, p.contentUri)
        log.i("Photo", "Photos already in the book: ${p.id} (${p.role}) cut ${decision?.crop}, original kept now ${s.keepFirst != null}")
        true
    }

    /**
     * Once (owner, 2026-12-08): every Ekitag picture made again as the stamp at 80% on a pale wash of its ink
     * ([io.github.thisisartman.collectibles.photo.EkitagArt.crop]), from its kept screenshot, or from the picture as it
     * is when none was kept (that picture then stays as its original). Pictures edited by hand are left alone. The
     * number made again.
     */
    suspend fun redoEkitagPictures(): Int = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("photo_passes", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(EKITAG_WASH, false)) return@withContext 0
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        var done = 0
        backup.lock.withLock {
            for (p in dao.allPhotos()) {
                if (p.role != PhotoKind.EKITAG || p.lastEdit != null || p.missing || !store.exists(context, p.contentUri)) continue
                val kept = p.originalUri?.takeIf { store.exists(context, it) }
                val uri = store.recutEkitag(context, kept ?: p.contentUri, p.id) ?: continue
                if (kept == null) dao.setPhotoOriginal(p.id, p.contentUri)
                dao.setPhotoUri(p.id, uri)
                if (kept != null && p.contentUri != kept) store.delete(context, p.contentUri)
                done++
            }
        }
        prefs.edit().putBoolean(EKITAG_WASH, true).apply()
        log.i("Photo", "Ekitag pictures made again on the ink wash: $done")
        done
    }

    /**
     * A photo just added by hand that the app cuts (a card, a stamp, a goshuin, a cover), to show in the edit screen
     * (owner, 2026-12-16: auto-crop, then "adjust the corners in case it's not perfectly aligned"). An Ekitag stays
     * instant. Null when there is none to show.
     */
    val review = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /**
     * Instant when the app is sure, as an Ekitag is (owner, 2026-12-16): a card cut flat whose code was read and is this
     * card's, a stamp cut by its shape, a cover cut as a circle. Anything the app cuts but couldn't ([cut] false), or a
     * card that reads as another card or not at all, opens in the edit screen.
     */
    private fun offerReview(
        photoId: String, kind: String, crop: io.github.thisisartman.collectibles.photo.PhotoSort.Crop, cut: Boolean,
        upright: io.github.thisisartman.collectibles.photo.CardUpright? = null, itemCode: String? = null,
    ) {
        if (crop == io.github.thisisartman.collectibles.photo.PhotoSort.Crop.EKITAG) return
        if (kind != PhotoKind.STAMP && kind != PhotoKind.GOSHUIN && kind != PhotoKind.MANHOLE) return
        val sure = io.github.thisisartman.collectibles.photo.PhotoSort.sure(crop, cut, upright?.code, itemCode)
        log.i("Photo", "Added $photoId as $kind, cut $crop: ${if (sure) "kept as cut" else "opened to check"}" + (upright?.let { ", card reads ${it.code ?: "nothing"}" } ?: ""))
        if (!sure) review.value = photoId
    }

    /** The photo to show in the edit screen and its thing's type. */
    suspend fun photoAndType(photoId: String): Pair<io.github.thisisartman.collectibles.data.Photo, ItemType?>? =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            dao.photo(photoId)?.let { p -> p to dao.itemOfFind(p.acquisitionId)?.type }
        }

    /** A camera photo: Meguri keeps its own copy (#79); if the copy fails, the photo points at the gallery and a later start copies it. */
    suspend fun attachPhoto(findId: String, photo: PhotoInfo, review: Boolean = false) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val id = newId()
        // Sorted like a gallery pick (2026-11-27): a card photographed for the cover slot goes to the card, uncut
        val thing = dao.itemOfFind(findId)
        val type = thing?.type
        val asked = nextKind[findId] ?: savedKind(findId) ?: PhotoKind.OTHER
        val source = android.net.Uri.parse(photo.uri)
        val camera = hasCameraExif(source)
        val upright = io.github.thisisartman.collectibles.photo.CardUpright()
        val sorted = io.github.thisisartman.collectibles.photo.PhotoStore.importSorted(context, source, id, decide = { bmp ->
            sort(type, asked, bmp, photo.displayName, photo.relativePath, camera, cutStamps = true)
        }, turnCard = upright::turn)
        val uri = sorted?.uri
        if (uri == null) sorted?.originalUri?.let { io.github.thisisartman.collectibles.photo.PhotoStore.delete(context, it) }
        // A photo that couldn't be read keeps the kind asked for; the copy is tried again later
        sorted?.decision?.let { d ->
            if (d.kind != asked) log.i("Photo", "Camera photo filed as $asked, sorted to ${d.kind} (${d.crop})")
            nextKind[findId] = d.kind
        }
        insertPhoto(id, findId, if (uri != null) photo.copy(uri = uri) else photo, sorted?.originalUri?.takeIf { uri != null })
        if (review && uri != null) sorted.decision.let { offerReview(id, it.kind, it.crop, sorted.originalUri != null, upright, thing?.code) }
    }

    private suspend fun insertPhoto(id: String, findId: String, photo: PhotoInfo, originalUri: String? = null, keepCover: Boolean = false) {
        val role = nextKind.remove(findId) ?: savedKind(findId) ?: PhotoKind.OTHER
        kindPrefs.edit().remove(findId).apply()
        // Undo can remove the find while its photo is still being read and trimmed (a second or more): the photo then
        // has nothing to go on, so it is dropped instead of closing Meguri (review C1, 2026-11-29)
        try {
            dao.insertPhoto(
                Photo(
                    id = id, acquisitionId = findId, contentUri = photo.uri, takenAt = photo.takenAt,
                    role = role,
                    mediastoreId = photo.mediastoreId, displayName = photo.displayName, relativePath = photo.relativePath,
                    sizeBytes = photo.sizeBytes, createdAt = now(), originalUri = originalUri,
                ),
            )
        } catch (e: android.database.sqlite.SQLiteConstraintException) {
            log.w("Photo", "Find $findId was undone before its photo ${photo.displayName} was attached; photo dropped")
            return
        }
        log.i("Photo", "Attached ${photo.displayName} to find $findId")
        if (role == PhotoKind.PLACE) nudge.placePhotoAdded(findId)
        collectOnCard(findId, role)
        autoCover(id, findId, keepCover)
    }

    /** A cover find ([CoverFind]) given the card itself ([role]) becomes a find like any other: the card is collected. */
    private suspend fun collectOnCard(findId: String, role: String) {
        val f = dao.find(findId) ?: return
        if (CoverFind.counts(f)) return
        if (!CoverFind.collects(dao.itemOfFind(findId)?.type, role)) return
        dao.setFindQuantity(findId, 1)
        log.i("Log", "Cover find $findId has the card now: collected")
    }

    /**
     * The first photo of an item's main kind becomes its display picture when it has none (owner, 2026-11-08):
     * a manhole card's cover, a station's Ekitag screenshot, a goshuin itself.
     */
    private suspend fun autoCover(photoId: String, findId: String, keepCover: Boolean = false) {
        val item = dao.itemOfFind(findId) ?: return
        if (item.coverPhotoId != null) return
        val role = dao.photo(photoId)?.role ?: return
        val others = if (keepCover) dao.photosOfItem(item.id).filter { it.id != photoId && !it.missing }.map { it.role } else emptyList()
        if (AutoCover.sets(item.type, role, others, keepCover)) {
            dao.setCover(item.id, photoId, now())
            log.i("Photo", "Photo $photoId is now the display picture of ${item.id}")
        }
    }
}

/** What the app records about a gallery photo (PRD FR-9, FR-9a). */
data class PhotoInfo(
    val uri: String,
    val mediastoreId: Long?,
    val displayName: String?,
    val relativePath: String?,
    val sizeBytes: Long?,
    val takenAt: Long?,
)

/** What Edit details changes on an item (#269 D5); everything else stays as the database has it. Pure, for tests. */
internal object EditedFields {
    fun onto(current: Item, edited: Item): Item = current.copy(
        type = edited.type, nameJa = edited.nameJa, nameRomaji = edited.nameRomaji, placeName = edited.placeName,
        address = edited.address, hoursText = edited.hoursText, notes = edited.notes, lat = edited.lat, lng = edited.lng,
        coverLat = edited.coverLat, coverLng = edited.coverLng, placeKind = edited.placeKind,
        buildingSpot = edited.buildingSpot, priceYen = edited.priceYen,
    )
}

/** The once-only pass that made every Ekitag picture again on its ink wash (owner, 2026-12-08). */
private const val EKITAG_WASH = "ekitag_wash_80"
private const val SUBS_SEEDED = "subs_seeded_11"
