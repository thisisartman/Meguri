package io.github.thisisartman.collectibles.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.thisisartman.collectibles.BuildConfig
import io.github.thisisartman.collectibles.debug.FileLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ImportResult(
    val added: Int, val updated: Int, val lines: Int, val skipped: List<String>, val unchanged: Int = 0,
    /** Rows left out because they would change the kind of something you have found ([CatalogImportPlan.kindChanges]). */
    val kindsKept: Int = 0,
)

/** Whether a catalogue row changes what is stored; a reload of the same file changes nothing. */
fun catalogRowChanges(existing: Item?, incoming: Item): Boolean =
    existing == null || incoming.copy(updatedAt = existing.updatedAt) != existing
/** What importing a place list did (#326): the lists in the file, entries added, updated and left alone, rows left out. */
data class ListImport(
    val lists: List<String>, val added: Int, val updated: Int, val unchanged: Int,
    val skipped: List<PlaceList.Skipped>, val missingColumns: List<String>,
)

data class BackupResult(val finds: Int, val items: Int, val photos: Int, val photoFiles: Int = 0)

@Singleton
class CatalogAndBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CollectiblesDb,
    private val log: FileLog,
) {
    private val dao = db.dao()

    /** Held by anything that reads or replaces the whole database, so they never overlap. */
    val lock = Mutex()

    /** Adds or updates items by catalogue key; never deletes an item or a find. */
    suspend fun importCatalog(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        log.d("Catalog", "Import from a file: start")
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        log.d("Catalog", "Read ${text.length} characters in ${System.currentTimeMillis() - t0} ms")
        // Logged here: the welcome card shows the failure but does not log it
        runCatching { importCatalogText(text) }
            .onFailure { if (it !is kotlinx.coroutines.CancellationException) log.e("Catalog", "Import from a file failed after ${System.currentTimeMillis() - t0} ms", it) }
            .getOrThrow()
            .also { log.d("Catalog", "Import from a file done in ${System.currentTimeMillis() - t0} ms") }
    }

    /**
     * The catalogue that ships inside the app (#58), so a first start needs no file. [regions] limits it to those
     * prefectures (onboarding, #81) and is remembered, so later refreshes keep to them; null loads everything.
     */
    suspend fun importBundled(regions: Set<String>? = null): ImportResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        log.d("Catalog", "Bundled catalogue: start, ${regions?.let { "${it.size} prefectures" } ?: "everything"}")
        try {
            val text = bundledText()
            val edit = bundledPrefs.edit()
            if (regions == null) edit.remove(KEY_REGIONS) else edit.putStringSet(KEY_REGIONS, regions)
            edit.apply()
            importRegions(text, regions).also {
                bundledPrefs.edit().putString(KEY_BUNDLED_SHA, sha(text)).apply()
                log.i("Catalog", "Bundled catalogue loaded in ${System.currentTimeMillis() - t0} ms: ${it.added} added, ${it.updated} updated, ${it.lines} lines")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // The onboarding and the welcome card show a message but do not log it
            log.e("Catalog", "Loading the bundled catalogue failed after ${System.currentTimeMillis() - t0} ms", e)
            throw e
        }
    }

    private fun linesIn(maps: List<Map<String, String>>, regions: Set<String>?): Set<String> =
        maps.filter { regions == null || it["prefecture"]?.trim() in regions }.mapNotNull { it["line_id"]?.trim()?.ifEmpty { null } }.toSet()

    /**
     * Prefectures in the bundled catalogue and how many things each has, for the onboarding's region list. Worked out
     * once per catalogue file and kept, since parsing the file is slow on a phone.
     */
    suspend fun bundledPrefectures(): Map<String, Map<ItemType, Int>> = withContext(Dispatchers.IO) {
        val text = bundledText()
        val sha = sha(text)
        bundledPrefs.getString(KEY_COUNTS, null)?.takeIf { bundledPrefs.getString(KEY_COUNTS_SHA, null) == sha }?.let { return@withContext decodeCounts(it) }
        countPrefectures(text).also { bundledPrefs.edit().putString(KEY_COUNTS, encodeCounts(it)).putString(KEY_COUNTS_SHA, sha).apply() }
    }

    private fun countPrefectures(text: String): Map<String, Map<ItemType, Int>> =
        Csv.parseWithHeader(text)
            .mapNotNull { m -> m["prefecture"]?.trim()?.ifEmpty { null }?.let { it to m } }
            // A station on several lines is one item: count it once
            .distinctBy { (_, m) -> m["catalog_key"].orEmpty().ifEmpty { m["code"].orEmpty().ifEmpty { m["name_ja"].orEmpty() } } + m["type"] }
            .groupBy({ it.first }, { it.second["type"].orEmpty() })
            .mapValues { (_, types) -> types.mapNotNull { t -> runCatching { ItemType.valueOf(t) }.getOrNull() }.groupingBy { it }.eachCount() }

    private val savedRegions: Set<String>? get() = bundledPrefs.getStringSet(KEY_REGIONS, null)

    private suspend fun importRegions(text: String, regions: Set<String>?): ImportResult {
        val tParse = System.currentTimeMillis()
        val maps = Csv.parseWithHeader(text).let { all -> if (regions == null) all else all.filter { it["prefecture"]?.trim() in regions } }
        log.i("Catalog", "Parsed the catalogue in ${System.currentTimeMillis() - tParse} ms")
        bundledPrefs.edit().putStringSet(KEY_BUNDLED_LINES, linesIn(maps, null)).apply()
        val asked = System.currentTimeMillis()
        return lock.withLock {
            val waited = System.currentTimeMillis() - asked
            if (waited > 200) log.w("Catalog", "Import waited ${waited} ms for the database lock")
            importRows(maps)
        }
    }

    /**
     * An app update can bring a changed bundled catalogue (phase 4 added the Joetsu Shinkansen for route trips).
     * A phone that loaded the bundled catalogue before gets the new rows on the next start; the import only adds
     * and updates by catalogue key, never deletes an item or a find. A phone that never loaded it is left alone.
     */
    suspend fun refreshBundledIfChanged(): ImportResult? = withContext(Dispatchers.IO) {
        if (usesPacks) return@withContext null
        val text = bundledText()
        val sha = sha(text)
        val have = dao.allLines().map { it.id }.toSet()
        // Loaded before: its lines are here, or regions were chosen (a Tokyo-only choice has no lines)
        val loadedBefore = have.any { it in BUNDLED_LINE_IDS } || savedRegions != null
        if (!loadedBefore) return@withContext null
        // Same file and every line it brings is here: nothing to do, without parsing the file (owner, 2026-11-08:
        // parsing it on every start was part of the delay before the catalogue showed). A restored backup made before
        // a line was added still gets it back, since that line is missing from the database.
        if (bundledPrefs.getString(KEY_BUNDLED_SHA, null) == sha) {
            val expected = bundledPrefs.getStringSet(KEY_BUNDLED_LINES, null)
                ?: linesIn(Csv.parseWithHeader(text), savedRegions).also { bundledPrefs.edit().putStringSet(KEY_BUNDLED_LINES, it).apply() }
            if ((expected - have).isEmpty()) return@withContext null
        }
        importRegions(text, savedRegions).also {
            bundledPrefs.edit().putString(KEY_BUNDLED_SHA, sha).apply()
            log.i("Catalog", "Bundled catalogue updated: ${it.added} added, ${it.updated} updated, ${it.lines} lines")
        }
    }

    /**
     * Once after the update and after a restore (2026-12-22): stations already on the phone split into a stamp per
     * operator from their own lines ([StationOperators.splitExisting]), since packs re-import only when they change and
     * a restore brings the book as it was. Then the app's own catalogue gives the Ekitags it has for each line at those
     * stations (Hokuhoku at Tokamachi). Runs before the station repair, which needs these items. What was done; null
     * when it had run already.
     */
    suspend fun ensureStationOperators(): String? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(io.github.thisisartman.collectibles.photo.PhotoTidy.PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(StationRepair.OPERATORS, false)) return@withContext null
        val result = lock.withLock {
            val split = StationOperators.splitExisting(dao.allItems(), dao.allLineStations(), System.currentTimeMillis()) { UUID.randomUUID().toString() }
            db.withTransaction {
                if (split.items.isNotEmpty()) dao.upsertItems(split.items)
                split.remove.forEach { (line, item) -> dao.deleteLineStation(line, item) }
                if (split.add.isNotEmpty()) dao.upsertLineStations(split.add)
            }
            // Ekitags by line at stations the phone has (StationOperators.tagPass)
            val onPhone = dao.allItems().mapNotNull { it.catalogKey }.toSet()
            val tags = StationOperators.tagPass(Csv.parseWithHeader(bundledText()), onPhone::contains)
            val imported = if (tags.keys.isEmpty()) null else importRows(tags.rows, only = tags.keys)
            "${split.items.size} operator stamps, ${split.remove.size} lines moved, ${imported?.added ?: 0} Ekitags by line added"
        }
        prefs.edit().putBoolean(StationRepair.OPERATORS, true).apply()
        log.i("Catalog", "Stations with several operators: $result")
        result
    }

    /** Region packs are in use (0.5): the catalogue inside the app no longer refreshes over them. */
    fun usePacks() = bundledPrefs.edit().putBoolean(KEY_USES_PACKS, true).apply()
    val usesPacks: Boolean get() = bundledPrefs.getBoolean(KEY_USES_PACKS, false)

    /** For removing a prefecture's pack: its untouched items of [type], then lines left empty. */
    suspend fun removeUntouched(prefecture: String, type: ItemType): Int = removeUntouched(prefecture, listOf(type))

    /**
     * The same for all of a region's [types] in one transaction (Poco, 2027-01-02): a transaction per type let the
     * lists on screen read the region half gone, and read again between each type.
     */
    suspend fun removeUntouched(prefecture: String, types: Collection<ItemType>): Int = lock.withLock {
        if (types.isEmpty()) return@withLock 0
        // Stale display pictures from before 0.7 kept items from going with their region (#168)
        db.withTransaction {
            dao.clearMissingCovers()
            types.sumOf { dao.deleteUntouched(prefecture, it.name) }.also { dao.deleteEmptyLines() }
        }
    }

    /** How many items [removeUntouched] would take from [prefecture] for these [types]. */
    suspend fun countUntouched(prefecture: String, types: Collection<ItemType>): Int =
        if (types.isEmpty()) 0 else withContext(Dispatchers.IO) { dao.countUntouched(prefecture, types.map { it.name }) }

    private val bundledPrefs get() = context.getSharedPreferences("catalogue", Context.MODE_PRIVATE)

    private fun bundledText() = context.assets.open(BUNDLED_CATALOGUE).use { it.readBytes().toString(Charsets.UTF_8) }

    /**
     * Stations in the app's own catalogue and their prefecture, by name without 駅 (folded as [StationMatch] does):
     * where a station read off a photo is when the phone has no item for it (Add photos, 2026-12-22).
     */
    suspend fun bundledStationPrefectures(): Map<String, String> = withContext(Dispatchers.IO) {
        runCatching {
            Csv.parseWithHeader(bundledText()).filter { it["type"] == "EKI_STAMP" || it["type"] == "EKITAG" }
                .mapNotNull { m ->
                    val name = m["name_ja"]?.let(ReadName::core)?.takeIf { it.length >= 2 } ?: return@mapNotNull null
                    val pref = m["prefecture"]?.trim()?.ifEmpty { null } ?: return@mapNotNull null
                    StationMatch.foldJa(name) to pref
                }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun sha(text: String) = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * One of your own place lists, from the template (#326): each `list` in the file is a category of your own, found
     * by its name or made. Entries are recognised by list, name, prefecture and town, so importing the file again
     * updates them; one you edited is left as you made it, as the catalogue does. Nothing is deleted.
     */
    suspend fun importList(uri: Uri): ListImport = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        importListText(PlaceList.decode(bytes))
    }

    suspend fun importListText(text: String): ListImport {
        val read = PlaceList.read(text)
        if (read.missingColumns.isNotEmpty()) return ListImport(emptyList(), 0, 0, 0, emptyList(), read.missingColumns)
        val now = System.currentTimeMillis()
        val names = read.rows.map { it.list }.distinct()
        val merged = lock.withLock {
            db.withTransaction {
                // Categories only: a sub-category (schema v11) never takes a CSV category by its name
                val types = dao.allCollectionTypes().filter { it.parentType == null }.toMutableList()
                // Each new category a millisecond after the one before, so My book lists them in the file's order
                val typeOf = names.withIndex().associate { (i, name) -> name to (
                    types.firstOrNull { it.name.trim().equals(name, ignoreCase = true) || it.nameJa?.trim()?.equals(name, ignoreCase = true) == true }
                        ?: run {
                            // A colour no category has yet, as a new category on New collectible gets
                            val colours = io.github.thisisartman.collectibles.ui.CUSTOM_COLORS
                            val colour = colours.firstOrNull { c -> types.none { it.color == c } } ?: colours[types.size % colours.size]
                            CollectionType(id = UUID.randomUUID().toString(), name = name, color = colour, icon = "collect", createdAt = now + i)
                                .also { dao.upsertCollectionType(it); types += it }
                        })
                }
                val existing = read.rows.map { it.key }.chunked(500).flatMap { dao.itemsByCatalogKeys(it) }.associateBy { it.catalogKey!! }
                PlaceList.merge(read.rows, existing, { typeOf.getValue(it).id }, now) { UUID.randomUUID().toString() }
                    .also { if (it.toWrite.isNotEmpty()) dao.upsertItems(it.toWrite) }
            }
        }
        log.i("Lists", "Imported ${names.size} lists: ${merged.added} added, ${merged.updated} updated, ${merged.unchanged} unchanged, ${read.skipped.size} rows left out")
        return ListImport(names, merged.added, merged.updated, merged.unchanged, read.skipped, emptyList())
    }

    /**
     * Removes a place list (#326): its entries you haven't collected, edited, marked or given a cover go. Those left
     * are your own from then on, in the same category, which goes once nothing is in it. Returns gone and kept.
     */
    suspend fun removeList(typeId: String): Pair<Int, Int> = lock.withLock {
        db.withTransaction {
            val gone = dao.deleteUntouchedListEntries(typeId)
            val kept = dao.keepListEntries(typeId, System.currentTimeMillis())
            if (dao.itemsOfCustomType(typeId).isEmpty()) dao.deleteCollectionType(typeId)
            gone to kept
        }.also { log.i("Lists", "Removed list $typeId: ${it.first} gone, ${it.second} kept") }
    }

    /** One of your categories as a list file to share (#326). Returns how many entries it holds. */
    suspend fun exportCategory(typeId: String, uri: Uri): Int = withContext(Dispatchers.IO) {
        val type = dao.allCollectionTypes().first { it.id == typeId }
        val items = dao.itemsOfCustomType(typeId)
        writeCsv(uri, PlaceList.export(type.name, items))
        log.i("Lists", "Exported category $typeId: ${items.size} entries")
        items.size
    }

    /** The list template, from Help (#326). */
    suspend fun saveListTemplate(uri: Uri) = withContext(Dispatchers.IO) { writeCsv(uri, PlaceList.template()) }

    // With a BOM, so Excel opens Japanese text as UTF-8; the list reader skips it
    private fun writeCsv(uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(("﻿" + text).toByteArray(Charsets.UTF_8)) }
    }

    /**
     * [prune]: a region pack's prefecture and type. A pack update then also takes away what its new file no longer has
     * (#269 D3); a CSV you load yourself only adds and changes.
     */
    suspend fun importCatalogText(text: String, prune: Pair<String, ItemType>? = null): ImportResult {
        val maps = Csv.parseWithHeader(text)
        return lock.withLock { importRows(maps, prune) }
    }

    /** [only]: the items it may write, by key ([StationOperators.tagPass]); null: every row's. */
    private suspend fun importRows(maps: List<Map<String, String>>, prune: Pair<String, ItemType>? = null, only: Set<String>? = null): ImportResult {
        var added = 0
        var updated = 0
        var unchanged = 0
        val lineIds = mutableSetOf<String>()
        val skipped = mutableListOf<String>()
        val now = System.currentTimeMillis()
        val t0 = System.currentTimeMillis()
        val stages = mutableListOf<String>()
        val read = maps.mapIndexedNotNull { i, m -> CatalogRow.from(m).getOrElse { skipped += "row ${i + 2}: ${it.message}"; null }?.let { i + 2 to it } }
        // A row never changes the kind of something you have found (CatalogImportPlan.kindChanges): left out and reported
        val sameKeys = read.map { it.second.catalogKey }.distinct().chunked(500).flatMap { dao.itemsByCatalogKeys(it) }.associateBy { it.catalogKey }
        val kinds = read.map { it.second.catalogKey to it.second.type }.toSet()
        val found = sameKeys.values.filter { e -> kinds.any { (k, t) -> k == e.catalogKey && t != e.type } && dao.findCount(e.id) > 0 }.map { it.id }.toSet()
        val clash = CatalogImportPlan.kindChanges(read.map { it.second }, sameKeys, found::contains).map { it.index }.toSet()
        clash.sorted().forEach { i ->
            val (line, r) = read[i]
            skipped += "row $line: ${r.catalogKey} has finds as ${sameKeys[r.catalogKey]?.type}; left out, as ${r.type} it would change kind"
        }
        val parsed = read.filterIndexed { i, _ -> i !in clash }.map { it.second }
        // A handful of queries for the whole file, not three per row: one row at a time took 36 s for 156 rows on the
        // emulator (2026-11-08), the "opening delay" the owner timed at 8 s on the S23
        stages += "rows ${System.currentTimeMillis() - t0}"
        val tTx = System.currentTimeMillis()
        db.withTransaction {
            stages += "open ${System.currentTimeMillis() - tTx}"
            // A station with several operators: one item each, the main one keeping the station's key (StationOperators)
            val keyed = StationOperators.keys(parsed)
            // The station's main item too, which may come in another file (an Ekitag pack names the stamp's)
            val keys = (keyed.map { it.key } + keyed.mapNotNull { it.parentKey }).distinct()
            val tLookup = System.currentTimeMillis()
            val existing = keys.chunked(500).flatMap { dao.itemsByCatalogKeys(it) }.associateBy { it.catalogKey }
            stages += "lookup ${System.currentTimeMillis() - tLookup}"
            val made = CatalogImportPlan.items(parsed, keyed, existing, now, only) { UUID.randomUUID().toString() }
            val toWrite = mutableListOf<Item>()
            val lines = LinkedHashMap<String, Line>()
            made.values.forEach { item ->
                val before = existing[item.catalogKey]
                val changes = catalogRowChanges(before, item)
                // Unchanged rows are left alone, so their update time (and "recent" order) stays put
                if (changes) toWrite += item
                when {
                    before == null -> added++
                    changes -> updated++
                    else -> unchanged++
                }
            }
            val plan = StationOperators.linePlan(parsed, keyed) { made[it]?.id }
            // A line's colour (v12): the pack's when it gives one, else the one already stored
            val colours = if (parsed.any { it.lineId != null }) dao.allLines().associate { it.id to it.colour } else emptyMap()
            val stations = plan.stations
            parsed.forEach { row ->
                if (row.lineId != null && row.lineSeq != null) {
                    val line = lines.getOrPut(row.lineId) {
                        Line(row.lineId, row.lineNameJa ?: row.lineId, row.lineNameRomaji, StationOperators.operatorOf(row.lineId), colours[row.lineId])
                    }
                    if (row.lineColour != null && line.colour != row.lineColour) lines[row.lineId] = line.copy(colour = row.lineColour)
                    lineIds += row.lineId
                }
            }
            val tWrite = System.currentTimeMillis()
            if (toWrite.isNotEmpty()) dao.upsertItems(toWrite)
            stages += "items ${System.currentTimeMillis() - tWrite}"
            val tLines = System.currentTimeMillis()
            if (lines.isNotEmpty()) dao.upsertLines(lines.values.toList())
            // Another operator's line moved off the main item onto its own (Hokuhoku at Tokamachi, 2026-12-22)
            plan.stale.forEach { (line, item) -> dao.deleteLineStation(line, item) }
            if (plan.stale.isNotEmpty()) log.i("Catalog", "Import: ${plan.stale.size} lines moved to their own operator's stamp")
            if (stations.isNotEmpty()) dao.upsertLineStations(stations)
            stages += "lines ${System.currentTimeMillis() - tLines}"
            if (prune != null) {
                val (prefecture, type) = prune
                // Stale display pictures would keep items that should go, as on Remove (#168)
                dao.clearMissingCovers()
                val prunePlan = PackPrune.plan(
                    dao.untouchedOf(prefecture, type.name).map { it.id to it.catalogKey },
                    dao.lineStationsOf(prefecture, type.name),
                    keyed.map { it.key }.toSet(),
                    stations.map { it.lineId to it.itemId }.toSet(),
                    complete = skipped.isEmpty() && parsed.isNotEmpty(),
                )
                prunePlan.itemIds.chunked(500).forEach { dao.deleteItemsByIds(it) }
                prunePlan.lineStations.forEach { dao.deleteLineStation(it.lineId, it.itemId) }
                if (prunePlan.itemIds.isNotEmpty() || prunePlan.lineStations.isNotEmpty()) dao.deleteEmptyLines()
                stages += "pruned ${prunePlan.itemIds.size} items, ${prunePlan.lineStations.size} line places"
            }
        }
        // New stations: their other operators' Ekitags from the app's own catalogue on the next start (ensureStationOperators)
        if (added > 0) context.getSharedPreferences(io.github.thisisartman.collectibles.photo.PhotoTidy.PREFS, Context.MODE_PRIVATE)
            .edit().remove(StationRepair.OPERATORS).apply()
        // The station passes and Unclassified finds follow straight away, not at the next start (round 6 on the phone)
        if (added > 0 || updated > 0 || prune != null) CatalogueChanges.changed()
        log.i("Catalog", "Import: $added added, $updated updated, $unchanged unchanged, ${lineIds.size} lines, ${skipped.size} skipped ${skipped.take(5)} in ${System.currentTimeMillis() - t0} ms (${stages.joinToString()})")
        return ImportResult(added, updated, lineIds.size, skipped, unchanged, kindsKept = clash.size)
    }

    /**
     * Writes a zip: the database file (the restore source) plus readable CSVs of everything.
     * Photos are not included; they stay in the gallery and are relinked by their fingerprint.
     */
    suspend fun exportBackup(uri: Uri, withPhotos: Boolean = false, onProgress: OnProgress = NO_PROGRESS): BackupResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        log.d("Backup", "Export: start${if (withPhotos) ", with photos" else ""}")
        onProgress(DataStep.WORKING, 0, 0)
        // A failure here is logged as an error by the screen that started it
        val result = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
                lock.withLock { writeBackup(out, withPhotos) { done, total -> onProgress(DataStep.PHOTOS, done, total) } }
            }
        }.onFailure { log.d("Backup", "Export failed after ${System.currentTimeMillis() - t0} ms: $it") }.getOrThrow()
        log.i("Backup", "Exported ${result.finds} finds, ${result.items} items, ${result.photos} photos (${result.photoFiles} files) to $uri in ${System.currentTimeMillis() - t0} ms")
        result
    }

    suspend fun writeBackupLocked(out: OutputStream, withPhotos: Boolean = false): BackupResult = lock.withLock { writeBackup(out, withPhotos) }

    /**
     * Caller holds [lock]. [withPhotos] (#66, moving to a new phone): each photo's picture goes into the zip as
     * `photos/<photo id>`, so a phone that doesn't have it can put it back in its gallery on restore. A photo's kept
     * original (#208) goes in as `originals/<photo id>`, so it can still be edited after a move. [onPhoto] hears each
     * photo done, of all of them (#217).
     */
    suspend fun writeBackup(
        out: OutputStream, withPhotos: Boolean = false, onPhoto: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): BackupResult = withContext(Dispatchers.IO) {
        val snapshot = File(context.noBackupFilesDir, "export-${UUID.randomUUID()}.db")
        try {
            val rows = snapshotDatabase(snapshot)
            val (items, finds, photos, lines, ls) = rows
            val categories = rows.categories
            ZipOutputStream(out).let { zip ->
                fun text(name: String, body: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(body.toByteArray(Charsets.UTF_8)); zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry(CollectiblesDb.NAME)); snapshot.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                text("items.csv", itemsCsv(items))
                text("finds.csv", findsCsv(finds, items.associateBy { it.id }))
                text("photos.csv", photosCsv(photos))
                // Your own categories, which items.csv points at by custom_type_id (#170)
                text("categories.csv", categoriesCsv(categories))
                text("lines.csv", linesCsv(lines, ls))
                // Card details (schema v12), which point at items.csv by item_id
                text("details.csv", detailsCsv(rows.details))
                // Your line marks (schema v12, 0.8.5): stamp and Ekitag per station and line, empty for the catalogue's
                text("line_marks.csv", lineMarksCsv(rows.lineMarks))
                var files = 0
                if (withPhotos) onPhoto(0, photos.size)
                if (withPhotos) photos.forEachIndexed { i, p ->
                    // A picture that can't be read (deleted from the gallery) is left out; the row still travels
                    runCatching {
                        io.github.thisisartman.collectibles.photo.PhotoStore.open(context, p.contentUri)!!.use { input ->
                            zip.putNextEntry(ZipEntry(io.github.thisisartman.collectibles.photo.PhotoNames.backupPhoto(p.id))); input.copyTo(zip); zip.closeEntry()
                        }
                        files++
                    }.onFailure { log.w("Backup", "Photo ${p.id} could not be read, left out") }
                    // Its original, when it has one; a missing one only means it can't be widened on the new phone
                    p.originalUri?.takeIf { io.github.thisisartman.collectibles.photo.PhotoStore.exists(context, it) }?.let { o ->
                        runCatching {
                            io.github.thisisartman.collectibles.photo.PhotoStore.open(context, o)!!.use { input ->
                                zip.putNextEntry(ZipEntry(io.github.thisisartman.collectibles.photo.PhotoNames.backupOriginal(p.id))); input.copyTo(zip); zip.closeEntry()
                            }
                        }.onFailure { log.w("Backup", "Original of photo ${p.id} could not be read, left out") }
                    }
                    onPhoto(i + 1, photos.size)
                }
                text("backup.json", """{"app":"${BuildConfig.APPLICATION_ID}","version":"${BuildConfig.VERSION_NAME}","schema":${CollectiblesDb.VERSION},"created_ms":${System.currentTimeMillis()},"items":${items.size},"finds":${finds.size},"photos":${photos.size},"photo_files":$files}""")
                zip.finish()
                zip.flush()
                BackupResult(finds.size, items.size, photos.size, files)
            }
        } finally {
            listOf("", "-wal", "-shm", "-journal").forEach { File(snapshot.path + it).delete() }
        }
    }

    /**
     * Copies the database with every write included. A transaction holds off writers, so the file and
     * its write-ahead log can be copied together however busy the app is, and the CSV rows read in the
     * same transaction match the copy. The log is then merged into the copy, leaving one complete file.
     */
    private suspend fun snapshotDatabase(target: File): Snapshot {
        val dbFile = context.getDatabasePath(db.openHelper.databaseName!!)
        val wal = File(dbFile.path + "-wal")
        val targetWal = File(target.path + "-wal")
        val rows = db.withTransaction {
            dbFile.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            if (wal.exists() && wal.length() > 0L) wal.inputStream().use { input -> targetWal.outputStream().use { input.copyTo(it) } }
            Snapshot(dao.allItems(), dao.allFinds(), dao.allPhotos(), dao.allLines(), dao.allLineStations(), dao.allCollectionTypes(), dao.allDetails(), dao.allLineMarks())
        }
        SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READWRITE).use { copy ->
            copy.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { c ->
                check(c.moveToFirst() && c.getInt(0) == 0) { "Could not merge the write-ahead log into the backup" }
            }
        }
        return rows
    }

    private data class Snapshot(
        val items: List<Item>,
        val finds: List<Acquisition>,
        val photos: List<Photo>,
        val lines: List<Line>,
        val lineStations: List<LineStation>,
        val categories: List<CollectionType>,
        val details: List<ItemDetail>,
        val lineMarks: List<LineMark>,
    )

    companion object {
        fun itemsCsv(items: List<Item>) = buildString {
            append(Csv.line("id", "type", "catalog_key", "code", "name_ja", "name_romaji", "series", "release_date", "prefecture", "municipality",
                "place_name", "address", "place_phone", "lat", "lng", "hours_text", "closed_days", "notes", "source_url", "origin", "created_at", "updated_at", "none_here_at", "cover_photo_id", "parent_item_id", "custom_type_id", "edited_at", "cover_lat", "cover_lng", "place_kind", "sub_type_id", "line_name",
                "building_spot", "handout_status", "handout_since", "official_text", "price_yen"))
            items.forEach { i ->
                append(Csv.line(i.id, i.type, i.catalogKey, i.code, i.nameJa, i.nameRomaji, i.series, i.releaseDate, i.prefecture, i.municipality,
                    i.placeName, i.address, i.placePhone, i.lat, i.lng, i.hoursText, i.closedDays, i.notes, i.sourceUrl, i.origin, i.createdAt, i.updatedAt, i.noneHereAt, i.coverPhotoId, i.parentItemId, i.customTypeId, i.editedAt, i.coverLat, i.coverLng, i.placeKind, i.subTypeId, i.lineName,
                    i.buildingSpot, i.handoutStatus, i.handoutSince, i.officialText, i.priceYen))
            }
        }

        fun findsCsv(finds: List<Acquisition>, items: Map<String, Item>) = buildString {
            // No before_app: every find has had a date since schema v5 (#194), so the column was always false (#209)
            append(Csv.line("id", "item_id", "item_name_ja", "item_code", "acquired_at_iso", "lat", "lng", "accuracy_m", "cost_yen", "notes", "via", "acquired_at", "created_at", "quantity"))
            val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US)
            finds.forEach { a ->
                val it = items[a.itemId]
                append(Csv.line(a.id, a.itemId, it?.nameJa, it?.code, a.acquiredAt?.let { t -> iso.format(java.util.Date(t)) },
                    a.lat, a.lng, a.accuracyM, a.costYen, a.notes, a.via, a.acquiredAt, a.createdAt, a.quantity))
            }
        }

        /** Each station's place on a line, with the line's name and operator (#209: the operator was left out). */
        fun linesCsv(lines: List<Line>, stations: List<LineStation>) = buildString {
            // The colour (schema v12) as ARGB, as categories.csv writes a category's colour
            append(Csv.line("line_id", "name_ja", "name_romaji", "operator", "station_item_id", "seq", "colour"))
            val byLine = lines.associateBy { it.id }
            stations.forEach { s -> append(Csv.line(s.lineId, byLine[s.lineId]?.nameJa, byLine[s.lineId]?.nameRomaji, byLine[s.lineId]?.operator, s.itemId, s.seq, byLine[s.lineId]?.colour)) }
        }

        fun photosCsv(photos: List<Photo>) = buildString {
            append(Csv.line("id", "find_id", "content_uri", "display_name", "relative_path", "size_bytes", "mediastore_id", "taken_at", "missing",
                "role", "exif_lat", "exif_lng", "created_at", "original_uri", "cleaned", "label"))
            photos.forEach { p ->
                append(Csv.line(p.id, p.acquisitionId, p.contentUri, p.displayName, p.relativePath, p.sizeBytes, p.mediastoreId, p.takenAt, p.missing,
                    p.role, p.exifLat, p.exifLng, p.createdAt, p.originalUri, p.cleaned, p.label))
            }
        }

        /** Card details (schema v12, item pages): one row per detail, from the catalogue or read off a card. */
        fun detailsCsv(details: List<ItemDetail>) = buildString {
            append(Csv.line("id", "item_id", "label_key", "raw_label", "value", "source", "side", "seq", "read_at", "sure"))
            details.forEach { d -> append(Csv.line(d.id, d.itemId, d.labelKey, d.rawLabel, d.value, d.source, d.side, d.seq, d.readAt, d.sure)) }
        }

        /** Line marks (schema v12, 0.8.5): 1 here, 0 not here, empty for the catalogue's say. */
        fun lineMarksCsv(marks: List<LineMark>) = buildString {
            append(Csv.line("station_key", "line_id", "stamp", "ekitag", "updated_at"))
            marks.forEach { m -> append(Csv.line(m.stationKey, m.lineId, m.stamp?.let { if (it) 1 else 0 }, m.ekitag?.let { if (it) 1 else 0 }, m.updatedAt)) }
        }

        fun categoriesCsv(categories: List<CollectionType>) = buildString {
            append(Csv.line("id", "name", "name_ja", "color", "icon", "has_cost", "created_at", "group_key", "parent_type"))
            categories.forEach { c -> append(Csv.line(c.id, c.name, c.nameJa, c.color, c.icon, c.hasCost, c.createdAt, c.groupKey, c.parentType)) }
        }
    }
}

/** The catalogue that ships in the app. It started as tools/trip-catalog/make_catalog.py's output and has been
 * edited in place since, so it holds far more than that script writes: never copy the script's CSV over it. */
const val BUNDLED_CATALOGUE = "catalogue/trip-niigata.csv"
private const val KEY_BUNDLED_SHA = "bundled_sha"
private const val KEY_REGIONS = "regions"
private const val KEY_USES_PACKS = "uses_packs"
private const val KEY_BUNDLED_LINES = "bundled_lines"
private const val KEY_COUNTS = "region_counts"
private const val KEY_COUNTS_SHA = "region_counts_sha"

/** "新潟県|EKI_STAMP=76,MANHOLE_CARD=48;…": small, and no JSON library needed in unit tests. */
internal fun encodeCounts(c: Map<String, Map<ItemType, Int>>): String =
    c.entries.joinToString(";") { (p, m) -> p + "|" + m.entries.joinToString(",") { (t, n) -> "${t.name}=$n" } }

internal fun decodeCounts(s: String): Map<String, Map<ItemType, Int>> =
    s.split(";").filter { "|" in it }.associate { e ->
        val (p, rest) = e.split("|", limit = 2)
        p to rest.split(",").filter { "=" in it }.mapNotNull { kv -> kv.split("=").let { (t, n) -> runCatching { ItemType.valueOf(t) to n.toInt() }.getOrNull() } }.toMap()
    }
/** Lines only the bundled catalogue brings: one of them in the database means it was loaded. */
private val BUNDLED_LINE_IDS = setOf("JR_JOETSU", "JR_SHINETSU", "JR_ECHIGO", "JR_YAHIKO")
