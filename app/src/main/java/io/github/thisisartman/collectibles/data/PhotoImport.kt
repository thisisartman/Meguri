package io.github.thisisartman.collectibles.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.thisisartman.collectibles.debug.FileLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/** A photo file read and checked, nothing written yet (#188). */
class PhotoFileInfo internal constructor(
    internal val dir: File,
    internal val rows: List<PhotoBundle.Row>,
    val plan: PhotoBundle.Plan,
    /** Lines of the list that couldn't be used, and photos the list names that aren't in the file. */
    val problems: List<String>,
    /** Photos in `photos/` that the list doesn't name at all (#206): read on the phone and suggested next. */
    val unlisted: List<String> = emptyList(),
    /** Stamp and goshuin photos meant for one of your own Places, and where they go instead (#296). */
    val routes: List<StampRoute.PlaceRoute> = emptyList(),
)

data class PhotoFileResult(val added: Int, val newItems: Int, val alreadyThere: Int, val failed: Int, val safetyCopy: String?)

sealed class PhotoFileError(message: String) : Exception(message) {
    class NotAPhotoFile : PhotoFileError("no ${PhotoBundle.MANIFEST} in the file")
    class Empty : PhotoFileError("nothing to add")
}

/**
 * Adds a photo file's photos to what is on the phone (#188); never replaces or removes anything. Each photo goes
 * through the same save as a gallery pick, sorted by what it shows (photo/PhotoSort.kt): a card goes to the Card
 * slot, trimmed to the card and never cut to a circle; only a real cover photo is; Ekitag screenshots get their
 * stamp picture; a stamp photo is cut to its stamp (StampCrop), a goshuin stays whole. A photo already on its item, or on another thing at the same place (same name and
 * size, #296), is skipped, so adding the same file twice changes nothing. A stamp or goshuin meant for your own Place
 * goes to the thing at the place that collects it, or to your own one made there when the review says so ([StampRoute]).
 */
@Singleton
class PhotoImport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CollectiblesDb,
    private val repo: CollectionRepository,
    private val restore: BackupRestore,
    private val backup: CatalogAndBackup,
    private val log: FileLog,
) {
    private val dao = db.dao()

    suspend fun inspect(uri: Uri): PhotoFileInfo = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "photo-file").apply { deleteRecursively(); mkdirs() }
        try {
            unzip(uri, dir)
            val manifest = File(dir, PhotoBundle.MANIFEST).takeIf { it.isFile }
            val files = File(dir, PhotoBundle.PHOTOS).listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
            // Without a list, a file of photos only: every photo is read on the phone and suggested (#206)
            if (manifest == null && files.isEmpty()) throw PhotoFileError.NotAPhotoFile()
            val parsed = manifest?.let { PhotoBundle.parse(it.readText()) } ?: PhotoBundle.Parsed(emptyList(), 0, emptyList())
            val unlisted = PhotoBundle.unlisted(files, parsed.named)
            val absent = parsed.rows.filter { !File(dir, PhotoBundle.PHOTOS + it.photo).isFile }
            val rows = parsed.rows - absent.toSet()
            if (rows.isEmpty() && unlisted.isEmpty()) throw if (manifest == null) PhotoFileError.NotAPhotoFile() else PhotoFileError.Empty()
            val keys = rows.mapNotNull { (it.target as? PhotoBundle.Target.Catalogue)?.key }.distinct()
            val onPhone = keys.chunked(500).flatMap { dao.itemsByCatalogKeys(it) }.mapNotNull { it.catalogKey }.toSet()
            val ownItems = dao.ownItems()
            val own = ownItems.map { it.type to it.nameJa }.toSet()
            val plan = PhotoBundle.plan(rows, onPhone, own)
            // A stamp or goshuin meant for your own Place goes to the thing there that collects it (#296)
            val routes = StampRoute.plan(rows, ownItems.associateBy { it.type to it.nameJa }, repo.itemRows().first())
            log.i("PhotoFile", "Read: ${rows.size} photos, plan $plan, ${parsed.bad.size} bad lines, ${absent.size} photos not in the file, ${unlisted.size} not on the list, ${routes.size} Place stamp or goshuin routes")
            PhotoFileInfo(dir, rows, plan, parsed.bad + absent.map { "${it.photo}: not in the file" }, unlisted, routes)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun discard(info: PhotoFileInfo) {
        info.dir.deleteRecursively()
    }

    /**
     * The photos the list doesn't name, moved out of the file's folder before it is cleared (#206), for the same
     * page as photos shared at once. Kept in the cache until the next photo file.
     */
    fun keepUnlisted(info: PhotoFileInfo): List<Uri> {
        val keep = File(context.cacheDir, UNLISTED).apply { deleteRecursively(); mkdirs() }
        return info.unlisted.mapNotNull { name ->
            val from = File(info.dir, PhotoBundle.PHOTOS + name)
            val to = File(keep, name)
            if (from.renameTo(to) || runCatching { from.copyTo(to, overwrite = true) }.isSuccess) Uri.fromFile(to) else null
        }
    }

    /**
     * [accepted] are the [StampRoute.PlaceRoute.key]s whose "Add as your own stamp here" was ticked on the review;
     * [japanese] names those new items in the language on screen.
     */
    suspend fun add(
        info: PhotoFileInfo, onProgress: OnProgress = NO_PROGRESS, accepted: Set<String> = emptySet(), japanese: Boolean = false,
    ): PhotoFileResult = withContext(Dispatchers.IO) {
        try {
            onProgress(DataStep.COPY, 0, 0)
            val safety = backup.lock.withLock {
                restore.saveSafetyCopy("meguri-pre-photos") { done, total -> onProgress(DataStep.COPY, done, total) }
            }
            val keys = info.rows.mapNotNull { (it.target as? PhotoBundle.Target.Catalogue)?.key }.distinct()
            val byKey = keys.chunked(500).flatMap { dao.itemsByCatalogKeys(it) }.associate { it.catalogKey to (it.id to it.type) }
            val own = dao.ownItems().associate { (it.type to it.nameJa) to it.id }.toMutableMap()
            // Where each thing is: a new item made below has no position, so it is a place of its own
            val mates = repo.placeMates().toMutableMap()
            // A Place's stamp or goshuin goes to the thing there (#296); your own one made here is made once per run
            val routes = info.routes.associateBy { it.key }
            val made = mutableMapOf<String, String>()
            var routed = 0
            // Something not collected yet is found on the row's day, or now, as the file is added (owner, 2026-11-26:
            // "just assign it the date it was added"; never "had before Meguri")
            val now = System.currentTimeMillis()
            var added = 0; var newItems = 0; var already = 0; var failed = 0; var covers = 0
            for ((i, row) in info.rows.withIndex()) {
                onProgress(DataStep.PHOTOS, i, info.rows.size)
                val (meantId, _) = when (val t = row.target) {
                    is PhotoBundle.Target.Catalogue -> byKey[t.key] ?: continue // region not on this phone: in the plan's "missing"
                    is PhotoBundle.Target.Own -> own.getOrPut(t.type to t.name) { newItems++; repo.addItem(t.type, t.name, null) } to t.type
                }
                // The row's cover position goes only onto an item with none yet; a set one is never changed by a later
                // import or scan (owner rule), and the update itself checks again that it is still empty
                if (row.cover != null) {
                    val at = PhotoBundle.coverToSet(row, dao.item(meantId)?.coverLat)
                    if (at != null && dao.setCoverIfEmpty(meantId, at.lat, at.lng, now) > 0) covers++
                }
                var itemId = meantId
                var kind = row.kind
                routes[StampRoute.key(meantId, row.kind)]?.let { r ->
                    when {
                        r.to != null -> { itemId = r.to.id; kind = PhotoKind.STAMP; routed++ }
                        r.offer != null && r.key in accepted -> {
                            itemId = made.getOrPut(r.key) {
                                newItems++
                                val name = StampRoute.ownName(r.kind, r.place.nameJa, japanese)
                                val romaji = r.place.nameRomaji?.let { StampRoute.ownName(r.kind, it, false) }
                                repo.addItemAt(r.offer, name, romaji, r.place).also { id ->
                                    // Beside the Place, so a photo already there is still found
                                    mates[id] = (mates[r.place.id] ?: listOf(r.place.id)) + id
                                }
                            }
                            kind = PhotoKind.STAMP; routed++
                        }
                        // Left on the Place, which no longer has a Stamp or Goshuin square: an Other photo
                        else -> kind = PhotoKind.OTHER
                    }
                }
                val file = File(info.dir, PhotoBundle.PHOTOS + row.photo)
                // The name and size are the file's own, cut or not, so adding the same file again still finds it
                if (SamePhoto.isIn(row.photo, file.length(), dao.photosOfItem(itemId))) { already++; continue }
                // On another thing at the item's place (#296): the item is still collected on the row's day, but the
                // picture is not stored a second time
                if (SamePhoto.isIn(row.photo, file.length(), repo.photosAtPlace(itemId, mates))) {
                    repo.findOf(itemId, row.date?.let { PhotoBundle.findDate(row, now) }); already++; continue
                }
                // Sorted on the photo as it is in the file, before any cut (photo/PhotoSort.kt): a card filed as a cover
                // goes to the card, a screenshot of a station to its Ekitag; a stamp photo is cut to its stamp, as from a
                // notebook page, and with no stamp found it stays whole
                val ok = repo.addOldPhoto(
                    itemId, Uri.fromFile(file), row.date?.let { PhotoBundle.findDate(row, now) }, kind,
                    name = row.photo, size = file.length(), tag = "PhotoFile", cutStamps = true,
                )
                if (ok) added++ else failed++
            }
            onProgress(DataStep.PHOTOS, info.rows.size, info.rows.size)
            log.i("PhotoFile", "Added $added photos, $newItems new items, $already already there, $failed failed, $covers cover positions given, $routed Place stamps or goshuin sent to the thing there; safety copy $safety")
            PhotoFileResult(added, newItems, already, failed, safety)
        } finally {
            discard(info)
        }
    }

    /**
     * Unpacks [uri] into [dir]; only plain names, so nothing can land outside it. Capped (A6): so many files, so
     * many bytes each and in all, and never more than the phone has free less a margin, so a zip bomb can't fill it.
     */
    private fun unzip(uri: Uri, dir: File) {
        val root = dir.canonicalPath + File.separator
        val input = context.contentResolver.openInputStream(uri) ?: throw PhotoFileError.NotAPhotoFile()
        val budget = SafeFiles.Budget(minOf(MAX_TOTAL, dir.usableSpace - FREE_MARGIN), MAX_ENTRIES)
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                budget.entry()
                val out = File(dir, e.name)
                if (!out.canonicalPath.startsWith(root)) continue
                out.parentFile?.mkdirs()
                out.outputStream().use { budget.copy(zip, it, MAX_ENTRY) }
            }
        }
    }

    companion object {
        /** Where a photo file's unlisted photos wait for the suggestion page (#206), under the cache. */
        const val UNLISTED = "photo-file-unlisted"
        private const val MAX_ENTRIES = 20_000
        private const val MAX_ENTRY = 64L * 1024 * 1024
        private const val MAX_TOTAL = 4L * 1024 * 1024 * 1024
        private const val FREE_MARGIN = 200L * 1024 * 1024
    }
}
