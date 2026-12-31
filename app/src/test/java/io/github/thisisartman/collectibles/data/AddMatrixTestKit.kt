package io.github.thisisartman.collectibles.data

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.thisisartman.collectibles.alerts.AlertNotifier
import io.github.thisisartman.collectibles.alerts.CollectNudge
import io.github.thisisartman.collectibles.debug.FileLog
import io.github.thisisartman.collectibles.location.LocationSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

/**
 * The adding matrix's world (AddMatrixTest): the app's real repository on a fresh Room database file, a fake gallery
 * that answers the same questions the phone's gallery does (name, size, date taken, folder) and serves real picture
 * files, and a small catalogue of places with every kind of collectible on them.
 */
class MatrixGallery : ContentProvider() {
    data class Entry(val file: File, val name: String, val taken: Long?, val folder: String?, val mime: String)

    companion object {
        const val AUTHORITY = "meguri.matrix.gallery"
        val entries = ConcurrentHashMap<String, Entry>()
        /** Called each time a picture is opened, for a test that closes Meguri while one is read. */
        @Volatile var onOpen: (() -> Unit)? = null
        fun uri(key: String): Uri = Uri.parse("content://$AUTHORITY/$key")
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        val e = entries[uri.lastPathSegment] ?: return null
        val cols = projection ?: arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE)
        val c = MatrixCursor(cols)
        c.addRow(cols.map<String, Any?> { col ->
            when (col) {
                MediaStore.MediaColumns.DISPLAY_NAME -> e.name
                MediaStore.MediaColumns.SIZE -> e.file.length()
                MediaStore.Images.Media.DATE_TAKEN -> e.taken
                MediaStore.MediaColumns.RELATIVE_PATH -> e.folder
                else -> null
            }
        }.toTypedArray())
        return c
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val e = entries[uri.lastPathSegment] ?: return null
        onOpen?.invoke()
        return ParcelFileDescriptor.open(e.file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = entries[uri.lastPathSegment]?.mime
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}

/** The phone's Downloads as far as a restore's safety copy needs it: a file per inserted row. */
class MatrixMediaStore : ContentProvider() {
    companion object {
        val files = ConcurrentHashMap<String, Pair<String, File>>()
        private val dir: File by lazy { kotlin.io.path.createTempDirectory("meguri-matrix-downloads").toFile() }
        private var n = 0
    }

    override fun onCreate() = true

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val name = values?.getAsString(MediaStore.MediaColumns.DISPLAY_NAME) ?: "file"
        val key = "${++n}"
        files[key] = name to File(dir, "$key-$name")
        return Uri.withAppendedPath(uri, key)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val f = files[uri.lastPathSegment]?.second ?: return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode) or ParcelFileDescriptor.MODE_CREATE)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        val e = files[uri.lastPathSegment] ?: return MatrixCursor(projection ?: arrayOf(MediaStore.MediaColumns.DISPLAY_NAME))
        val cols = projection ?: arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        return MatrixCursor(cols).apply {
            addRow(cols.map<String, Any?> { if (it == MediaStore.MediaColumns.DISPLAY_NAME) e.first else if (it == MediaStore.MediaColumns.SIZE) e.second.length() else null }.toTypedArray())
        }
    }

    override fun getType(uri: Uri): String = "application/zip"
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = if (files.remove(uri.lastPathSegment) != null) 1 else 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 1
}

/** Synthetic pictures of each kind a person adds, drawn once per run. */
object MatrixPictures {
    enum class Look { SCREENSHOT, STAMP_ON_PAPER, CARD, COVER, PLACE, GOSHUIN_PAGE }

    private val dir: File by lazy { kotlin.io.path.createTempDirectory("meguri-matrix-pics").toFile() }
    private val drawn = ConcurrentHashMap<Pair<Look, Int>, File>()

    /** One picture per [variant]: each photo a person takes is a different picture, of the same kind of thing. */
    fun file(look: Look, variant: Int = 0): File = drawn.getOrPut(look to variant) { draw(look, variant) }

    private fun draw(look: Look, variant: Int): File {
        System.setProperty("java.awt.headless", "true")
        val (w, h) = when (look) {
            Look.SCREENSHOT -> 1080 to 2400
            Look.CARD, Look.COVER, Look.PLACE -> 1600 to 1200
            Look.STAMP_ON_PAPER, Look.GOSHUIN_PAGE -> 1200 to 1600
        }
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        when (look) {
            Look.SCREENSHOT -> {
                g.color = Color(245, 245, 245); g.fillRect(0, 0, w, h)
                g.color = Color(40, 40, 40); g.fillRect(0, 0, w, 90)
                g.color = Color(200, 30, 60); g.stroke = BasicStroke(18f); g.drawOval(240, 700, 600, 600)
                g.fillRect(300, 1500, 480, 60)
            }
            Look.STAMP_ON_PAPER -> {
                g.color = Color(250, 248, 240); g.fillRect(0, 0, w, h)
                g.color = Color(30, 60, 160); g.stroke = BasicStroke(22f); g.drawOval(300, 500, 600, 600)
                g.fillRect(450, 700, 300, 40)
            }
            Look.GOSHUIN_PAGE -> {
                g.color = Color(120, 90, 60); g.fillRect(0, 0, w, h)
                g.color = Color(250, 248, 240); g.fillRect(200, 150, 800, 1300)
                g.color = Color(20, 20, 20); g.fillRect(560, 250, 80, 1000)
                g.color = Color(200, 20, 20); g.fillOval(450, 600, 300, 300)
            }
            Look.CARD -> {
                g.color = Color(60, 60, 60); g.fillRect(0, 0, w, h)
                g.color = Color(250, 250, 250); g.fillRect(500, 250, 600, 840)
                g.color = Color(30, 90, 170); g.fillOval(560, 320, 480, 480)
            }
            Look.COVER -> {
                g.color = Color(110, 110, 105); g.fillRect(0, 0, w, h)
                g.color = Color(70, 70, 75); g.fillOval(400, 200, 800, 800)
                g.color = Color(150, 120, 60); g.stroke = BasicStroke(12f); g.drawOval(450, 250, 700, 700)
            }
            Look.PLACE -> {
                g.color = Color(120, 170, 230); g.fillRect(0, 0, w, h / 2)
                g.color = Color(90, 140, 70); g.fillRect(0, h / 2, w, h / 2)
                g.color = Color(160, 60, 40); g.fillRect(600, 400, 400, 300)
            }
        }
        // What makes this photo its own: a mark of its own size and place
        if (variant > 0) {
            g.color = Color((variant * 53) % 200, (variant * 97) % 200, (variant * 31) % 200)
            g.fillRect(40 + (variant * 71) % (w / 3), h - 260 - (variant * 43) % (h / 4), 120 + (variant * 29) % 200, 90 + (variant * 17) % 120)
        }
        g.dispose()
        val png = look == Look.SCREENSHOT
        val f = File(dir, look.name.lowercase() + "-$variant" + if (png) ".png" else ".jpg")
        ImageIO.write(img, if (png) "png" else "jpg", f)
        return f
    }
}

/** One fresh app per case: database, repository, gallery and catalogue. */
class MatrixWorld {
    val ctx: Application = ApplicationProvider.getApplicationContext()
    val db: CollectiblesDb = Room.databaseBuilder(ctx, CollectiblesDb::class.java, CollectiblesDb.NAME).allowMainThreadQueries().build()
    val dao = db.dao()
    val log = FileLog(File(ctx.filesDir, "matrix-logs"))
    val catalogue = CatalogAndBackup(ctx, db, log)
    val nudge = CollectNudge(ctx, db, AlertNotifier(ctx), log)
    val repo = CollectionRepository(ctx, db, LocationSource(ctx), log, catalogue, nudge)
    val packs = RegionPacks(ctx, db, catalogue, log)
    val restore = BackupRestore(ctx, db, catalogue, packs, log)
    private var shots = 0

    init {
        MatrixGallery.entries.clear()
        MatrixGallery.onOpen = null
        Robolectric.setupContentProvider(MatrixGallery::class.java, MatrixGallery.AUTHORITY)
        Robolectric.setupContentProvider(MatrixMediaStore::class.java, MediaStore.AUTHORITY)
    }

    /** A picture in the gallery as the phone has it: its name, when it was taken and the folder it is in. */
    fun photo(look: MatrixPictures.Look, taken: Long?, name: String? = null): Uri {
        val key = "p${++shots}"
        val src = MatrixPictures.file(look, shots)
        val shot = look == MatrixPictures.Look.SCREENSHOT
        MatrixGallery.entries[key] = MatrixGallery.Entry(
            src, name ?: (if (shot) "Screenshot_$key.png" else "PXL_$key.jpg"), taken,
            if (shot) "Pictures/Screenshots/" else "DCIM/Camera/", if (shot) "image/png" else "image/jpeg",
        )
        return MatrixGallery.uri(key)
    }

    /** Waits for the repository's background work (position, photo suggestion) so a crash there is seen. */
    fun settle() {
        val f = CollectionRepository::class.java.getDeclaredField("scope").apply { isAccessible = true }
        val scope = f.get(repo) as CoroutineScope
        val job = scope.coroutineContext[Job] ?: return
        runBlocking { kotlinx.coroutines.withTimeoutOrNull(5_000) { job.children.toList().forEach { it.join() } } }
    }

    fun close() { runCatching { db.close() } }
}
