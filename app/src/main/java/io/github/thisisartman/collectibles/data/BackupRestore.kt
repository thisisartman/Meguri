package io.github.thisisartman.collectibles.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.room.Room
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.thisisartman.collectibles.debug.FileLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Why a backup file can't be restored. The current data is untouched in every case. */
sealed class BackupError(message: String) : Exception(message) {
    class NotABackup : BackupError("not a backup file")
    class NewerVersion(val schema: Int) : BackupError("made by a newer version of the app (schema $schema)")
    class Damaged(reason: String) : BackupError("damaged: $reason")
    /** #260: something was collected, added or changed on the phone while the safety copy was saved; nothing was replaced. */
    class ChangedMeanwhile : BackupError("changed on the phone while restoring")
    /** #263: the phone hasn't the free space to check or unzip the file; the file may be fine. */
    class NoSpace : BackupError("not enough free space")
}

/**
 * #260: whether the phone changed between the start of a restore's safety copy and the moment its rows are replaced.
 * A find, an item, a photo or a custom type added, taken off or edited meanwhile is in neither the safety copy nor the
 * backup, so the restore stops instead. Photos count by id only: Meguri moves a photo to its own copy by itself.
 */
internal object RestoreGuard {
    fun changed(before: AllRows, now: AllRows): Boolean =
        before.items.toSet() != now.items.toSet() || before.finds.toSet() != now.finds.toSet() ||
            before.photos.map { it.id }.toSet() != now.photos.map { it.id }.toSet() ||
            before.collectionTypes.toSet() != now.collectionTypes.toSet() ||
            before.details.toSet() != now.details.toSet() || before.lineMarks.toSet() != now.lineMarks.toSet()
}

/** A checked backup, ready to restore. [dir] holds its extracted database until [BackupRestore.discard]. */
data class BackupInfo(
    val schema: Int,
    val items: Int,
    val finds: Int,
    val photos: Int,
    val lines: Int,
    val createdMs: Long?,
    val dir: File,
)

data class CurrentCounts(val items: Int, val finds: Int, val photos: Int)

data class RestoreResult(val items: Int, val finds: Int, val photos: Int, val safetyCopy: String?, val photosLeftToFind: Boolean)

data class RelinkResult(val found: Int, val missing: Int)

/** What "Add from a backup" did (#209). */
data class MergeResult(
    val items: Int, val finds: Int, val photos: Int, val filled: Int, val safetyCopy: String?, val photosLeftToFind: Boolean,
)

/** Everything in the database, for moving between the backup and the live database. */
class AllRows(
    val items: List<Item>,
    val finds: List<Acquisition>,
    val photos: List<Photo>,
    val lines: List<Line>,
    val lineStations: List<LineStation>,
    // Schema v2: your own collections; empty from a v1 backup
    val collectionTypes: List<CollectionType> = emptyList(),
    // Schema v12 (item pages): card details; empty from an older backup
    val details: List<ItemDetail> = emptyList(),
    // Schema v12 (0.8.5): your line marks; empty from an older backup
    val lineMarks: List<LineMark> = emptyList(),
)

/**
 * Restore (PRD FR-19, FR-9a). The backup's database is checked, opened as its own Room database so
 * older schemas run the normal migrations, and copied row by row into the live database in one
 * transaction, so a failure at any point leaves the current data as it was.
 */
@Singleton
class BackupRestore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CollectiblesDb,
    private val backup: CatalogAndBackup,
    private val packs: RegionPacks,
    private val log: FileLog,
) {
    private val dao = db.dao()
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    /**
     * Reads and checks a backup file without changing anything. Throws [BackupError]. Without [photos] (a backup
     * Meguri has just written, #263) its pictures are checked and sized but not unzipped, so the check needs room for
     * the database only; a restore or Add from a backup unzips them.
     */
    suspend fun inspect(uri: Uri, photos: Boolean = true): BackupInfo = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        log.d("Restore", "Checking a backup file: start${if (photos) "" else ", photos sized only"}")
        val dir = File(context.noBackupFilesDir, "restore-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val dbFile = File(dir, CollectiblesDb.NAME)
            // So many files and bytes in all, never more than the phone has free less a margin (A6)
            val budget = BackupZip.budget(dir)
            val createdMs = try {
                context.contentResolver.openInputStream(uri)!!.use { input -> BackupZip.unpack(input, dir, budget, photos) }
            } catch (e: BackupError) {
                throw e
            } catch (e: SafeFiles.NoSpace) {
                // Short of free space on the phone (#263): not a damaged file
                throw BackupError.NoSpace()
            } catch (e: SafeFiles.TooBig) {
                throw BackupError.Damaged("too large: ${e.message}")
            } catch (e: Exception) {
                throw BackupError.NotABackup()
            }
            if (!dbFile.exists() || dbFile.length() == 0L) throw BackupError.NotABackup()
            checkDatabase(dbFile, createdMs, dir).also {
                log.d("Restore", "Backup checked in ${System.currentTimeMillis() - t0} ms: schema ${it.schema}, ${it.items} items, ${it.finds} finds, ${it.photos} photos, ${it.lines} lines")
            }
        } catch (e: Exception) {
            log.d("Restore", "Backup refused after ${System.currentTimeMillis() - t0} ms: $e")
            dir.deleteRecursively()
            throw e
        }
    }


    private fun checkDatabase(file: File, createdMs: Long?, dir: File): BackupInfo {
        clearWalFlag(file)
        val sql = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupError.Damaged("won't open")
        }
        try {
            return sql.use { d ->
                val schema = d.rawQuery("PRAGMA user_version", null).use { it.moveToFirst(); it.getInt(0) }
                if (schema > CollectiblesDb.VERSION) throw BackupError.NewerVersion(schema)
                if (schema < 1) throw BackupError.Damaged("no schema version")
                val integrity = d.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst(); it.getString(0) }
                if (integrity != "ok") throw BackupError.Damaged("integrity check failed")
                if (d.rawQuery("PRAGMA foreign_key_check", null).use { it.moveToFirst() }) throw BackupError.Damaged("broken links between rows")
                fun count(table: String) = d.rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }
                BackupInfo(schema, count("item"), count("acquisition"), count("photo"), count("line"), createdMs, dir)
            }
        } catch (e: BackupError) {
            throw e
        } catch (e: Exception) {
            throw BackupError.Damaged("not this app's database")
        }
    }

    /** A copied WAL-mode database has no WAL beside it; marking it plain lets it open read-only anywhere. */
    private fun clearWalFlag(file: File) {
        java.io.RandomAccessFile(file, "rw").use { f ->
            val magic = ByteArray(16)
            if (f.length() < 100 || f.read(magic) != 16 || String(magic, Charsets.US_ASCII) != "SQLite format 3\u0000") {
                throw BackupError.Damaged("not a database")
            }
            f.seek(18)
            f.write(byteArrayOf(1, 1))
        }
    }

    fun discard(info: BackupInfo) {
        info.dir.deleteRecursively()
    }

    /** At start (#263): unzipped backups whose confirm dialog went with a screen that was left, over an hour old. */
    fun clearStale() {
        val n = StaleRestores.clear(context.noBackupFilesDir, System.currentTimeMillis())
        if (n > 0) log.i("Restore", "Deleted $n unzipped backups left behind")
    }

    suspend fun currentCounts(): CurrentCounts = CurrentCounts(dao.itemCount(), dao.findTotal(), dao.photoTotal())

    /**
     * Replaces everything with the backup. First saves the current data to Downloads and checks that
     * copy; if it can't be saved, nothing is replaced. Throws on failure, with the current data intact.
     */
    suspend fun restore(info: BackupInfo, onProgress: OnProgress = NO_PROGRESS): RestoreResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        log.d("Restore", "Restore: start, ${info.items} items, ${info.finds} finds, ${info.photos} photos")
        try {
            onProgress(DataStep.WORKING, 0, 0)
            val rows = readBackup(info)
            val safety = backup.lock.withLock {
                onProgress(DataStep.COPY, 0, 0)
                // A find logged while the copy is saved doesn't wait for the lock (#260): what is here now is checked
                // again in the transaction that replaces it
                val before = phoneRows()
                val copy = saveSafetyCopy { done, total -> onProgress(DataStep.COPY, done, total) }
                onProgress(DataStep.WORKING, 0, 0)
                replaceAll(rows, before)
                prefs.edit().putBoolean(KEY_RELINK, rows.photos.isNotEmpty()).commit()
                // Regions whose items the backup didn't carry no longer show as installed, so they can be downloaded again
                runCatching { packs.forgetEmpty(dao.catalogueRegions()) }.onFailure { log.w("Restore", "Could not check the installed regions: $it") }
                copy
            }
            log.i("Restore", "Restored ${rows.finds.size} finds, ${rows.items.size} items, ${rows.photos.size} photos; safety copy $safety")
            // A "with photos" backup (#66): pictures this phone can't open are put back in its gallery first
            val placed = restoreBundledPhotos(File(info.dir, "photos")) { done, total -> onProgress(DataStep.PHOTOS, done, total) }
            restoreOriginals(File(info.dir, "originals"))
            val relink = if (rows.photos.isEmpty() || placed == rows.photos.size) null else relinkPhotos()
            // Every photo already has its picture: nothing left to find, so a later start mustn't relink them
            if (rows.photos.isNotEmpty() && placed == rows.photos.size) prefs.edit().putBoolean(KEY_RELINK, false).commit()
            log.i("Restore", "Restore done in ${System.currentTimeMillis() - t0} ms: $placed photos put back from the backup")
            // The restored book is tidied on the next start (owner, 2026-12-16), and its photos cut as new ones are (2026-12-18)
            val passes = context.getSharedPreferences(io.github.thisisartman.collectibles.photo.PhotoTidy.PREFS, Context.MODE_PRIVATE).edit()
            passes.remove(io.github.thisisartman.collectibles.photo.PhotoTidy.DONE)
            io.github.thisisartman.collectibles.photo.PhotoRecut.forget.forEach { passes.remove(it) }
            // And its finds repaired for stations with several lines (2026-12-22), its questions asked again
            StationRepair.forget.forEach { passes.remove(it) }
            passes.apply()
            CatalogueChanges.changed()
            RestoreResult(rows.items.size, rows.finds.size, rows.photos.size, safety, rows.photos.isNotEmpty() && relink == null)
        } catch (e: Exception) {
            // Logged as an error by the screen that started it
            log.d("Restore", "Restore failed after ${System.currentTimeMillis() - t0} ms: $e")
            throw e
        } finally {
            discard(info)
        }
    }

    private suspend fun readBackup(info: BackupInfo): AllRows {
        val file = File(info.dir, CollectiblesDb.NAME)
        // A backup from a 0.8.5 test build's 12 without line marks restores too
        runCatching { CollectiblesDb.repairOld12(file) }
        val source = Room.databaseBuilder(context, CollectiblesDb::class.java, file.absolutePath)
            .addMigrations(*CollectiblesDb.MIGRATIONS)
            .build()
        try {
            val d = source.dao()
            val rows = AllRows(d.allItems(), d.allFinds(), d.allPhotos(), d.allLines(), d.allLineStations(), d.allCollectionTypes(), d.allDetails(), d.allLineMarks())
            if (rows.items.size != info.items || rows.finds.size != info.finds || rows.photos.size != info.photos) {
                throw BackupError.Damaged("row counts changed while reading")
            }
            return rows
        } catch (e: BackupError) {
            throw e
        } catch (e: Exception) {
            log.e("Restore", "Could not read the backup's database", e)
            throw BackupError.Damaged("not this app's database")
        } finally {
            source.close()
        }
    }

    /**
     * One transaction: on any failure, including a failed check here, the old rows stay. With [before], the rows the
     * safety copy was saved from, it stops with [BackupError.ChangedMeanwhile] when the phone has changed since (#260).
     */
    internal suspend fun replaceAll(rows: AllRows, before: AllRows? = null) {
        db.withTransaction {
            if (before != null && RestoreGuard.changed(before, phoneRows())) throw BackupError.ChangedMeanwhile()
            dao.deleteAllPhotos()
            dao.deleteAllFinds()
            dao.deleteAllLineStations()
            dao.deleteAllLines()
            dao.deleteAllDetails()
            dao.deleteAllLineMarks()
            dao.deleteAllItems()
            dao.deleteAllCollectionTypes()
            dao.insertCollectionTypes(rows.collectionTypes)
            dao.insertItems(rows.items)
            dao.insertLines(rows.lines)
            dao.insertLineStations(rows.lineStations)
            dao.insertFinds(rows.finds)
            dao.insertPhotos(rows.photos)
            dao.insertDetails(rows.details)
            dao.insertLineMarks(rows.lineMarks)
            check(dao.itemCount() == rows.items.size && dao.findTotal() == rows.finds.size && dao.photoTotal() == rows.photos.size) {
                "Row counts differ after copying"
            }
            db.query(SimpleSQLiteQuery("PRAGMA foreign_key_check")).use { check(!it.moveToFirst()) { "Broken links after copying" } }
        }
    }

    private suspend fun phoneRows() =
        AllRows(dao.allItems(), dao.allFinds(), dao.allPhotos(), dao.allLines(), dao.allLineStations(), dao.allCollectionTypes(), dao.allDetails(), dao.allLineMarks())

    /**
     * Add from a backup (#209): reads a checked backup and works out what it adds and where it differs from this phone.
     * Nothing is written; [info] stays until [merge] or [discard], as the conflict screen shows its pictures.
     */
    suspend fun planMerge(info: BackupInfo): BackupMerge.Plan = withContext(Dispatchers.IO) {
        val rows = readBackup(info)
        BackupMerge.plan(phoneRows(), rows).also {
            log.i("Merge", "Plan: ${it.newItems} new items, ${it.newFinds} new finds, ${it.newPhotos} new photos, ${it.matchedItems} items here already, ${it.photosAlreadyHere} photos here already, ${it.conflicts.size} items differ")
        }
    }

    /** The picture a backup carries for one of its photos, for the conflict screen; null in a backup without photos. */
    fun backupPicture(info: BackupInfo, photoId: String): File? =
        File(File(info.dir, "photos"), photoId).takeIf { io.github.thisisartman.collectibles.photo.PhotoNames.parseBackup("photos/$photoId") != null && it.isFile }

    /**
     * Adds what the backup has and this phone doesn't, with [picks] (by this phone's item id) where the two differ.
     * The same checks as a restore; a safety copy goes to Downloads first; one transaction, so on any failure nothing
     * here changes. Removes nothing.
     */
    suspend fun merge(info: BackupInfo, picks: Map<String, MergePick>, onProgress: OnProgress = NO_PROGRESS): MergeResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        try {
            onProgress(DataStep.WORKING, 0, 0)
            val rows = readBackup(info)
            val (ops, safety) = backup.lock.withLock {
                onProgress(DataStep.COPY, 0, 0)
                val copy = saveSafetyCopy("meguri-pre-add") { done, total -> onProgress(DataStep.COPY, done, total) }
                onProgress(DataStep.WORKING, 0, 0)
                // Worked out again under the lock, so anything added on the phone since the screen opened is counted
                val ops = BackupMerge.plan(phoneRows(), rows).resolve(picks, System.currentTimeMillis())
                writeMerge(ops)
                ops to copy
            }
            val placed = placeMergedPhotos(File(info.dir, "photos"), File(info.dir, "originals"), ops.newPhotos) { done, total -> onProgress(DataStep.PHOTOS, done, total) }
            val left = ops.newPhotos.size - placed
            if (left > 0) prefs.edit().putBoolean(KEY_RELINK, true).commit()
            log.i("Merge", "Added in ${System.currentTimeMillis() - t0} ms: ${ops.newItems.size} items, ${ops.newFinds.size} finds, ${ops.newPhotos.size} photos ($left without a picture), ${ops.itemUpdates.size} items and ${ops.findUpdates.size} finds filled in, ${picks.count { it.value == MergePick.BACKUP }} kept from the backup; safety copy $safety")
            MergeResult(ops.newItems.size, ops.newFinds.size, ops.newPhotos.size, ops.itemUpdates.size + ops.findUpdates.size, safety, left > 0)
        } catch (e: Exception) {
            log.d("Merge", "Add from a backup failed after ${System.currentTimeMillis() - t0} ms: $e")
            throw e
        } finally {
            discard(info)
        }
    }

    /** One transaction: adds and fills, then the same checks as a restore; any failure leaves the phone as it was. */
    internal suspend fun writeMerge(ops: MergeOps) {
        val gone = db.withTransaction {
            val items = dao.itemCount(); val finds = dao.findTotal(); val photos = dao.photoTotal()
            dao.insertCollectionTypes(ops.newCategories)
            dao.insertItems(ops.newItems)
            check(dao.updateItems(ops.itemUpdates) == ops.itemUpdates.size) { "An item to fill in is gone" }
            // Finds taken off where the backup's "No stamp here" was kept; their photos go with them (the key cascades)
            val removedSet = ops.removedFinds.toSet()
            val gonePhotos = if (removedSet.isEmpty()) emptyList() else dao.allPhotos().filter { it.acquisitionId in removedSet }
            check(gonePhotos.size == ops.removedPhotos) { "Photos to take off differ" }
            ops.removedFinds.forEach { dao.deleteFind(it) }
            if (removedSet.isNotEmpty()) dao.clearMissingCovers()
            dao.insertLines(ops.newLines)
            dao.insertLineStations(ops.newLineStations)
            dao.insertLineMarks(ops.newLineMarks)
            dao.insertFinds(ops.newFinds)
            check(dao.updateFinds(ops.findUpdates) == ops.findUpdates.size) { "A find to fill in is gone" }
            dao.insertPhotos(ops.newPhotos)
            dao.insertDetails(ops.newDetails)
            check(
                dao.itemCount() == items + ops.newItems.size && dao.findTotal() == finds + ops.newFinds.size - ops.removedFinds.size &&
                    dao.photoTotal() == photos + ops.newPhotos.size - ops.removedPhotos,
            ) { "Row counts differ after adding" }
            db.query(SimpleSQLiteQuery("PRAGMA foreign_key_check")).use { check(!it.moveToFirst()) { "Broken links after adding" } }
            gonePhotos
        }
        // Their pictures, once the rows are gone for good (the safety copy in Downloads still has them)
        gone.forEach { p -> runCatching { io.github.thisisartman.collectibles.photo.PhotoStore.delete(context, p.contentUri, p.originalUri) } }
        if (gone.isNotEmpty() || ops.removedFinds.isNotEmpty()) log.i("Merge", "Took off ${ops.removedFinds.size} finds and ${gone.size} photos where the backup's No stamp here was kept")
    }

    /**
     * Pictures for the photos a merge added: the one at the stored address if it is this photo, else Meguri's copy
     * from the backup (already cut on the phone that made it), and its original where the backup has one. Only these
     * photos: the phone's own are never touched. Returns how many have a picture.
     */
    private suspend fun placeMergedPhotos(dir: File, originals: File, photos: List<Photo>, onPhoto: (done: Int, total: Int) -> Unit): Int {
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        var ok = 0
        photos.forEachIndexed { i, p ->
            onPhoto(i, photos.size)
            val file = File(dir, p.id).takeIf { it.isFile }
            if (samePicture(p)) ok++
            else if (file != null) {
                // An edit keeps its edit's name, so it is still known as edited by hand (2026-12-18, PhotoRecut)
                val name = io.github.thisisartman.collectibles.photo.PhotoNames.restored(p.contentUri, p.id)
                val uri = runCatching { store.restoreCopy(context, file, name) }.getOrNull()
                if (uri != null) { dao.setPhotoUri(p.id, uri); ok++ }
            }
            val o = p.originalUri
            if (o != null && !store.exists(context, o)) {
                val uri = File(originals, p.id).takeIf { it.isFile }?.let { f -> runCatching { store.importOriginal(context, f, p.id) }.getOrNull() }
                dao.setPhotoOriginal(p.id, uri)
            }
        }
        onPhoto(photos.size, photos.size)
        return ok
    }

    /** Null when there is nothing to protect. Caller holds [CatalogAndBackup.lock]. Also before a photo file (#188). */
    internal suspend fun saveSafetyCopy(
        prefix: String = "meguri-pre-restore", onPhoto: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): String? {
        if (dao.itemCount() == 0 && dao.findTotal() == 0 && dao.lineCount() == 0) return null
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = "$prefix-$stamp.zip"
        val resolver = context.contentResolver
        val uri = resolver.insert(
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            },
        ) ?: error("Could not create the safety copy in Downloads")
        try {
            // With photos: a restore replaces the photo rows, and their old copies are cleared once nothing points at them
            resolver.openOutputStream(uri, "wt")!!.use { backup.writeBackup(it, withPhotos = true, onPhoto = onPhoto) }
            // Checked without unzipping its photos (#263): a phone short of space can still protect what it has
            discard(inspect(uri, photos = false))
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        // Android may have renamed it if the name was taken: report the name it really has.
        return resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: name
    }

    val relinkPending: Boolean get() = prefs.getBoolean(KEY_RELINK, false)

    fun hasPhotoAccess(): Boolean = context.checkSelfPermission(photoPermission()) == PackageManager.PERMISSION_GRANTED

    /**
     * Points each photo at its picture in the gallery. Null, with the links left alone, without full
     * access to the gallery ("selected photos only" counts as no access, as it can't see the rest).
     */
    suspend fun relinkPhotos(): RelinkResult? = withContext(Dispatchers.IO) {
        if (!hasPhotoAccess()) return@withContext null
        val media = queryMedia()
        backup.lock.withLock {
            var found = 0
            var missing = 0
            val base = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            db.withTransaction {
                dao.allPhotos().forEach { p ->
                    // Its own copy is already here (#79): nothing to find in the gallery
                    if (io.github.thisisartman.collectibles.photo.PhotoStore.exists(context, p.contentUri)) { found++; return@forEach }
                    val m = PhotoMatcher.match(p, media)
                    if (m != null) {
                        dao.setPhotoLink(p.id, ContentUris.withAppendedId(base, m.id).toString(), m.id, false)
                        found++
                    } else {
                        dao.setPhotoMissing(p.id, true)
                        missing++
                    }
                }
            }
            prefs.edit().putBoolean(KEY_RELINK, false).commit()
            log.i("Restore", "Photos relinked: $found found, $missing missing")
            RelinkResult(found, missing)
        }
    }

    /**
     * For each restored photo whose picture this phone can't open, makes Meguri's own copy (#79) from the one carried
     * in the backup and points the photo at it. A photo whose copy or gallery picture is already here is left alone,
     * so a restore on the same phone adds nothing. Backups from before 0.3.0-beta.6 carry the gallery originals,
     * which are resized to the app's WebP copy on the way in. Returns how many photos now have a working picture.
     */
    private suspend fun restoreBundledPhotos(dir: File, onPhoto: (done: Int, total: Int) -> Unit): Int {
        if (!dir.isDirectory) return 0
        var ok = 0
        val all = dao.allPhotos()
        all.forEachIndexed { i, p ->
            onPhoto(i, all.size)
            // On a new phone the same address can be someone else's picture: keep it only if it is this photo
            if (samePicture(p)) { ok++; return@forEachIndexed }
            val file = File(dir, p.id).takeIf { it.isFile } ?: return@forEachIndexed
            // An edit keeps its edit's name, so it is still known as edited by hand (2026-12-18, PhotoRecut)
            val name = io.github.thisisartman.collectibles.photo.PhotoNames.restored(p.contentUri, p.id)
            val uri = runCatching { io.github.thisisartman.collectibles.photo.PhotoStore.restoreCopy(context, file, name) }.getOrNull()
            if (uri != null) { dao.setPhotoUri(p.id, uri); ok++ }
        }
        onPhoto(all.size, all.size)
        log.i("Restore", "Photos from the backup: $ok of ${dao.photoTotal()} now open")
        return ok
    }

    /**
     * Each restored photo's kept original (#208): left alone when it is already on this phone, else put back from
     * the backup; a photo whose original is in neither place can no longer be widened, so it loses the address.
     */
    private suspend fun restoreOriginals(dir: File) {
        val store = io.github.thisisartman.collectibles.photo.PhotoStore
        var put = 0
        var lost = 0
        for (p in dao.allPhotos()) {
            val o = p.originalUri ?: continue
            if (store.exists(context, o)) continue
            val uri = File(dir, p.id).takeIf { it.isFile }?.let { f -> runCatching { store.importOriginal(context, f, p.id) }.getOrNull() }
            dao.setPhotoOriginal(p.id, uri)
            if (uri != null) put++ else lost++
        }
        if (put + lost > 0) log.i("Restore", "Originals from the backup: $put put back, $lost not in it")
    }

    /**
     * Whether the picture at the photo's stored address is that photo: it opens, and its name and size match the
     * fingerprint where both are known (MediaStore can report size 0 for a fresh picture, which counts as unknown).
     */
    private fun samePicture(p: Photo): Boolean {
        // Meguri's own copy is named by the photo's id, so if it is here it is this photo
        if (io.github.thisisartman.collectibles.photo.PhotoStore.isApp(p.contentUri)) return io.github.thisisartman.collectibles.photo.PhotoStore.exists(context, p.contentUri)
        val uri = runCatching { Uri.parse(p.contentUri) }.getOrNull() ?: return false
        val opens = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.read() }; true }.getOrDefault(false)
        if (!opens) return false
        val cols = arrayOf(MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.SIZE)
        val (name, size) = runCatching {
            context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) to (if (c.isNull(1)) null else c.getLong(1)) else null
            }
        }.getOrNull() ?: return false
        val nameOk = p.displayName == null || name == null || name == p.displayName
        val sizeOk = p.sizeBytes == null || size == null || size == 0L || size == p.sizeBytes
        return nameOk && sizeOk
    }

    /** After a restart that cut a relink short. */
    suspend fun resumeRelinkIfPending() {
        if (relinkPending) relinkPhotos()
    }

    private fun queryMedia(): List<MediaEntry> {
        val cols = arrayOf(
            MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.SIZE, MediaStore.Images.Media.DATE_TAKEN,
        )
        val out = mutableListOf<MediaEntry>()
        context.contentResolver.query(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                out += MediaEntry(c.getLong(0), c.getString(1), c.getString(2), if (c.isNull(3)) null else c.getLong(3), if (c.isNull(4)) null else c.getLong(4))
            }
        }
        return out
    }

    companion object {
        private const val KEY_RELINK = "relink_pending"
        /** A6: the most a server backup download may be (#263), as much as a backup may hold unzipped. */
        const val MAX_DOWNLOAD_BYTES = BackupZip.MAX_TOTAL_BYTES

        fun photoPermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}
