package io.github.thisisartman.collectibles.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Schema changes always ship with a migration and a migration test; there is no destructive
 * fallback, because this database holds real finds (BUILD_PLAN ground rules).
 */
@Database(
    entities = [Item::class, Acquisition::class, Photo::class, Line::class, LineStation::class, CollectionType::class, ItemDetail::class, LineMark::class],
    version = CollectiblesDb.VERSION,
    exportSchema = true,
)
abstract class CollectiblesDb : RoomDatabase() {
    abstract fun dao(): CollectionDao

    companion object {
        const val NAME = "collectibles.db"
        const val VERSION = 12

        /**
         * v1 to v2 (2026-11-07), additions only, so every v1 row and every v1 backup stays as it is:
         * custom collections (a new table, and a nullable column on item) and a quantity per find (default 1).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collection_type` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `name_ja` TEXT, " +
                        "`color` INTEGER NOT NULL, `icon` TEXT NOT NULL, `has_cost` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("ALTER TABLE `item` ADD COLUMN `custom_type_id` TEXT")
                db.execSQL("ALTER TABLE `acquisition` ADD COLUMN `quantity` INTEGER NOT NULL DEFAULT 1")
            }
        }

        /** v2 to v3 (2026-11-07), two nullable columns: when you found nothing at an item's place, and its chosen photo. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `item` ADD COLUMN `none_here_at` INTEGER")
                db.execSQL("ALTER TABLE `item` ADD COLUMN `cover_photo_id` TEXT")
            }
        }

        /** v3 to v4 (2026-11-08): when you edited an item's details, so catalogue updates keep your edits. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `item` ADD COLUMN `edited_at` INTEGER")
            }
        }

        /**
         * v4 to v5 (2026-11-26, #194): no more "had before Meguri". Every undated find gets the day it was added (its
         * created_at; the moment of the migration if that is missing), and its before_app flag is cleared. Rows only,
         * no schema change: the column stays, so older backups still read, and they come through here too.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE `acquisition` SET `acquired_at` = COALESCE(NULLIF(`created_at`, 0), ?), `before_app` = 0 " +
                        "WHERE `before_app` = 1 OR `acquired_at` IS NULL",
                    arrayOf<Any>(System.currentTimeMillis()),
                )
            }
        }

        /** v5 to v6 (2026-11-26): where a card's cover is, as printed on the card, beside where it is handed out (#203). */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `item` ADD COLUMN `cover_lat` REAL")
                db.execSQL("ALTER TABLE `item` ADD COLUMN `cover_lng` REAL")
            }
        }

        /** v6 to v7 (2026-11-28, #208): the original a cut photo was cut from, for the edit screen. Null for older photos. */
        const val SQL_6_7 = "ALTER TABLE `photo` ADD COLUMN `original_uri` TEXT"
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(SQL_6_7)
            }
        }

        /**
         * v7 to v8 (2026-12-01, #295): the edit screen's Filter choice for a photo. Null for every older photo, which
         * the edit screen reads as it was cut on the way in.
         */
        const val SQL_7_8 = "ALTER TABLE `photo` ADD COLUMN `cleaned` INTEGER"
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(SQL_7_8)
            }
        }

        /**
         * v8 to v9 (2026-12-02): a photo's last saved edit, so the edit screen opens where it was left instead of on the
         * original (a second Save undid the first). Null for every older photo, which opens as before.
         */
        const val SQL_8_9 = "ALTER TABLE `photo` ADD COLUMN `last_edit` TEXT"
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(SQL_8_9)
            }
        }

        /** v9 to v10 (2026-12-05): a Spot's place kind (a station, shrine...). Null for every older item: a plain Spot. */
        const val SQL_9_10 = "ALTER TABLE `item` ADD COLUMN `place_kind` TEXT"
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(SQL_9_10)
            }
        }

        /** v10 to v11 (2026-12-15): category groups and sub-categories; an item's sub-category and line. All null for older rows. */
        val SQL_10_11 = listOf(
            "ALTER TABLE `item` ADD COLUMN `sub_type_id` TEXT",
            "ALTER TABLE `item` ADD COLUMN `line_name` TEXT",
            "ALTER TABLE `collection_type` ADD COLUMN `group_key` TEXT",
            "ALTER TABLE `collection_type` ADD COLUMN `parent_type` TEXT",
        )
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                SQL_10_11.forEach { db.execSQL(it) }
            }
        }

        /**
         * v11 to v12 (2026-12-30, item pages): additions only. On item: where in the building, the hand-out status and
         * its day, the official hand-out text, the listed price; on photo, a label you typed; on line, its colour; and
         * the card details table. Every column added is nullable with no default, so every older row reads as before.
         * The table and its index are exactly as Room writes them (12.json), or an older backup would not open.
         * Line marks (2027-01-02, still 0.8.5 and 12 unreleased): the line_mark table, your stamp and Ekitag per
         * station and line ([LineMark]); a test build's 12 from before gets it through [old12Repair].
         */
        val SQL_11_12 = listOf(
            "ALTER TABLE `item` ADD COLUMN `building_spot` TEXT",
            "ALTER TABLE `item` ADD COLUMN `handout_status` TEXT",
            "ALTER TABLE `item` ADD COLUMN `handout_since` TEXT",
            "ALTER TABLE `item` ADD COLUMN `official_text` TEXT",
            "ALTER TABLE `item` ADD COLUMN `price_yen` INTEGER",
            "ALTER TABLE `photo` ADD COLUMN `label` TEXT",
            "ALTER TABLE `line` ADD COLUMN `colour` INTEGER",
            "CREATE TABLE IF NOT EXISTS `item_detail` (`id` TEXT NOT NULL, `item_id` TEXT NOT NULL, `label_key` TEXT, `raw_label` TEXT, " +
                "`value` TEXT NOT NULL, `source` TEXT NOT NULL, `side` TEXT, `seq` INTEGER NOT NULL, `read_at` INTEGER, `sure` INTEGER, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`item_id`) REFERENCES `item`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_item_detail_item_id` ON `item_detail` (`item_id`)",
            LINE_MARK_SQL,
        )
        const val LINE_MARK_SQL = "CREATE TABLE IF NOT EXISTS `line_mark` (`station_key` TEXT NOT NULL, `line_id` TEXT NOT NULL, " +
            "`stamp` INTEGER, `ekitag` INTEGER, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`station_key`, `line_id`))"

        /**
         * A database at 12 from a 0.8.5 test build made before line marks joined 12 (2027-01-02): it lacks line_mark, and
         * Room would refuse it (its identity differs) and the app would not start, nor a backup from it restore. The SQL
         * that fixes it, run before Room opens it: the table, then Room's identity table goes, so Room checks every
         * table against the schema and writes its identity afresh. Empty for any other database. Pure, for tests.
         */
        fun old12Repair(userVersion: Int, tables: Set<String>): List<String> =
            if (userVersion != 12 || "line_mark" in tables) emptyList() else listOf(LINE_MARK_SQL, "DROP TABLE IF EXISTS room_master_table")

        /** [old12Repair] on the database file at [path], when there is one. */
        fun repairOld12(path: java.io.File) {
            if (!path.isFile) return
            android.database.sqlite.SQLiteDatabase.openDatabase(path.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use { d ->
                val version = d.version
                val tables = d.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                    buildSet { while (c.moveToNext()) add(c.getString(0)) }
                }
                old12Repair(version, tables).forEach { d.execSQL(it) }
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                SQL_11_12.forEach { db.execSQL(it) }
            }
        }

        /** Used by the app and by restore, so an older backup migrates the same way the app does. */
        val MIGRATIONS = arrayOf<Migration>(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DbModule {
    @Provides
    @Singleton
    fun db(@ApplicationContext context: Context): CollectiblesDb {
        // A 0.8.5 test build's 12 without line marks opens instead of stopping the app
        runCatching { CollectiblesDb.repairOld12(context.getDatabasePath(CollectiblesDb.NAME)) }
        return Room.databaseBuilder(context, CollectiblesDb::class.java, CollectiblesDb.NAME).addMigrations(*CollectiblesDb.MIGRATIONS).build()
    }

    @Provides
    fun dao(db: CollectiblesDb): CollectionDao = db.dao()
}
