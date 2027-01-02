package io.github.thisisartman.collectibles.data

import android.app.Application
import android.database.Cursor
import android.database.CursorWrapper
import android.os.CancellationSignal
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.thisisartman.collectibles.debug.FileLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Removing a region crashed Meguri on the Poco (0.8.5 test build, 2027-01-02, 2 of 2 times): "Couldn't read row 730,
 * col 37 from CursorWindow" in observeItemRows. The list of every item is bigger than one 2 MB cursor window, so the
 * cursor reads it in windows and runs the query again for each one. Outside a transaction, a delete that commits
 * between two windows leaves the cursor with the old row count and a result that ends sooner: the next window does not
 * have the row it was asked for. Row 730 is the new window's own row number, a third of the first window's rows.
 *
 * Here the rows carry 16 kB of notes, so a few hundred of them fill several windows, and the delete is made to land
 * after the first window, as the region's delete did on the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RemoveRegionCrashTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val hook = Hook()
    private lateinit var db: CollectiblesDb
    private val dao get() = db.dao()

    @Before fun open() {
        ctx.deleteDatabase(CollectiblesDb.NAME)
        db = Room.databaseBuilder(ctx, CollectiblesDb::class.java, CollectiblesDb.NAME).openHelperFactory(hook).build()
    }

    @After fun close() {
        db.close()
        ctx.deleteDatabase(CollectiblesDb.NAME)
    }

    private fun item(i: Int, prefecture: String) = Item(
        id = "id-%04d".format(i), type = ItemType.EKI_STAMP, catalogKey = "EKI_STAMP:駅$i", nameJa = "駅$i",
        prefecture = prefecture, notes = "x".repeat(16_000), origin = Origin.CSV_IMPORT, createdAt = 0, updatedAt = 0,
    )

    /** 300 items, the first 150 (by the list's order: 京都府 sorts before 埼玉県) in the region that goes. */
    private fun fill() = runBlocking {
        dao.insertItems((0 until 150).map { item(it, "京都府") } + (150 until 300).map { item(it, "埼玉県") })
    }

    /** Runs [write] on another thread once the list query has read its first rows, and waits for it (at most 2 s). */
    private fun duringTheList(write: suspend () -> Unit): Thread {
        val t = Thread { runBlocking { write() } }
        hook.onRow = { row -> if (row == 2) { hook.onRow = null; t.start(); t.join(2_000) } }
        return t
    }

    @Test fun theItemListSurvivesARegionRemovedWhileItIsRead() {
        fill()
        val writer = duringTheList { CatalogAndBackup(ctx, db, FileLog(File(ctx.filesDir, "logs"))).removeUntouched("京都府", listOf(ItemType.EKI_STAMP)) }
        val rows = runBlocking { withTimeout(30_000) { dao.observeItemRows().first() } }
        writer.join(TimeUnit.SECONDS.toMillis(10))
        assertTrue("the hook ran", hook.fired)
        // One state or the other, never a mix: all 300 (read before the delete) or the 150 left
        assertTrue("got ${rows.size} rows", rows.size == 300 || rows.size == 150)
        assertEquals(rows.size, rows.map { it.item.id }.toSet().size)
        assertEquals(150, runBlocking { dao.allItems() }.size)
    }

    @Test fun allItemsSurvivesADeleteWhileItIsRead() {
        fill()
        val writer = duringTheList { dao.deleteUntouched("京都府", ItemType.EKI_STAMP.name) }
        val rows = runBlocking { dao.allItems() }
        writer.join(TimeUnit.SECONDS.toMillis(10))
        assertTrue("the hook ran", hook.fired)
        assertTrue("got ${rows.size} rows", rows.size == 300 || rows.size == 150)
    }

    @Test fun removingARegionTakesEveryTypeInOneGo() = runBlocking {
        val cards = (0 until 3).map { item(1000 + it, "京都府").copy(type = ItemType.MANHOLE_CARD, catalogKey = "MANHOLE_CARD:$it") }
        val kept = item(2000, "京都府").copy(editedAt = 1)
        val other = item(3000, "埼玉県")
        dao.insertItems((0 until 4).map { item(it, "京都府") } + cards + kept + other)
        val removed = CatalogAndBackup(ctx, db, FileLog(File(ctx.filesDir, "logs"))).removeUntouched("京都府", listOf(ItemType.EKI_STAMP, ItemType.MANHOLE_CARD))
        assertEquals(7, removed)
        assertEquals(setOf(kept.id, other.id), dao.allItems().map { it.id }.toSet())
    }

    /** The app's own database, with a cursor that calls [onRow] before it moves to each row of an item list. */
    class Hook : SupportSQLiteOpenHelper.Factory {
        @Volatile var onRow: ((Int) -> Unit)? = null
        @Volatile var fired = false
        private val framework = FrameworkSQLiteOpenHelperFactory()

        override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
            val helper = framework.create(configuration)
            return object : SupportSQLiteOpenHelper by helper {
                override val writableDatabase: SupportSQLiteDatabase get() = wrap(helper.writableDatabase)
                override val readableDatabase: SupportSQLiteDatabase get() = wrap(helper.readableDatabase)
            }
        }

        private fun wrap(d: SupportSQLiteDatabase): SupportSQLiteDatabase = object : SupportSQLiteDatabase by d {
            override fun query(query: SupportSQLiteQuery): Cursor = watch(query.sql, d.query(query))
            override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor =
                watch(query.sql, d.query(query, cancellationSignal))
        }

        private fun watch(sql: String, c: Cursor): Cursor =
            if (!Regex("""FROM item\b""").containsMatchIn(sql) || "ORDER BY" !in sql) c
            else object : CursorWrapper(c) {
                override fun moveToNext(): Boolean {
                    onRow?.let { fired = true; it(position + 1) }
                    return super.moveToNext()
                }
            }
    }
}
