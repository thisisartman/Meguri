package io.github.thisisartman.collectibles.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A prefecture and a type with catalogue items on the phone. */
data class CatalogueRegion(val prefecture: String, val type: ItemType)

// A cover find (quantity 0, [CoverFind]) collects nothing: the counts, days and "still to get" go by finds with a quantity
// A photo counts as an item's picture once it is collected: before, only a cover find has photos
private const val COUNTS = "(a.quantity > 0 OR EXISTS (SELECT 1 FROM acquisition b WHERE b.item_id = i.id AND b.quantity > 0))"

private const val ITEM_ROW = """
    SELECT i.*,
      (SELECT COUNT(*) FROM acquisition a WHERE a.item_id = i.id AND a.quantity > 0) AS find_count,
      (SELECT MAX(a.acquired_at) FROM acquisition a WHERE a.item_id = i.id AND a.quantity > 0) AS last_at,
      COALESCE(
        (SELECT c.content_uri FROM photo c WHERE c.id = i.cover_photo_id AND c.missing = 0),
        (SELECT p.content_uri FROM photo p JOIN acquisition a ON p.acquisition_id = a.id
           WHERE a.item_id = i.id AND p.missing = 0 AND $COUNTS
           ORDER BY CASE WHEN p.role IN ('stamp', 'goshuin', 'ekitag', 'proof') THEN 0 ELSE 1 END,
             a.acquired_at IS NULL, a.acquired_at, a.created_at, p.created_at LIMIT 1)) AS photo_uri,
      (SELECT MIN(a.acquired_at) FROM acquisition a WHERE a.item_id = i.id AND a.quantity > 0) AS first_at,
      (SELECT c.content_uri FROM photo c WHERE c.id = i.cover_photo_id AND c.missing = 0) AS cover_uri,
      (SELECT c.role FROM photo c WHERE c.id = i.cover_photo_id AND c.missing = 0) AS cover_role,
      (SELECT p.content_uri FROM photo p JOIN acquisition a ON p.acquisition_id = a.id
           WHERE a.item_id = i.id AND p.missing = 0 AND $COUNTS
           ORDER BY CASE WHEN p.role IN ('stamp', 'goshuin', 'ekitag', 'proof') THEN 0 ELSE 1 END,
             a.acquired_at IS NULL, a.acquired_at, a.created_at, p.created_at LIMIT 1) AS first_photo_uri
    FROM item i
"""

@Dao
interface CollectionDao {
    // Items
    // In a transaction (Poco, 2027-01-02): every item is more than one 2 MB cursor window, and outside one a write that
    // commits between two windows left the cursor short of rows ("Couldn't read row 730" on removing a region)
    @Transaction
    @Query("$ITEM_ROW ORDER BY i.type, i.prefecture, i.code, i.name_ja")
    fun observeItemRows(): Flow<List<ItemRow>>

    @Query("$ITEM_ROW WHERE i.id = :id")
    fun observeItemRow(id: String): Flow<ItemRow?>

    @Query("$ITEM_ROW WHERE i.id = :id")
    suspend fun itemRowOnce(id: String): ItemRow?

    @Query("SELECT * FROM item WHERE id = :id")
    suspend fun item(id: String): Item?

    /** Alert candidates: a place, not an Ekitag, and no find yet. In a transaction: they can span cursor windows. */
    @Transaction
    @Query(
        """
        SELECT * FROM item i
        WHERE i.lat IS NOT NULL AND i.lng IS NOT NULL AND i.type != 'EKITAG'
          AND NOT EXISTS (SELECT 1 FROM acquisition a WHERE a.item_id = i.id AND a.quantity > 0)
          AND i.none_here_at IS NULL
        """,
    )
    suspend fun uncollectedPlaces(): List<Item>

    /** Ekitag still to get that have a place: they alert like station stamps, at stations you get off at (#138). */
    @Query(
        """
        SELECT * FROM item i
        WHERE i.lat IS NOT NULL AND i.lng IS NOT NULL AND i.type = 'EKITAG'
          AND NOT EXISTS (SELECT 1 FROM acquisition a WHERE a.item_id = i.id AND a.quantity > 0)
          AND i.none_here_at IS NULL
        """,
    )
    suspend fun uncollectedEkitag(): List<Item>

    /** The types with at least one item on the phone. */
    @Query("SELECT DISTINCT type FROM item")
    suspend fun typesPresent(): List<ItemType>

    @Query("SELECT * FROM item WHERE catalog_key = :key")
    suspend fun itemByCatalogKey(key: String): Item?

    /** Up to 999 keys per call (SQLite's limit): callers chunk. */
    @Query("SELECT * FROM item WHERE catalog_key IN (:keys)")
    suspend fun itemsByCatalogKeys(keys: List<String>): List<Item>

    @Upsert
    suspend fun upsertItems(items: List<Item>)

    @Upsert
    suspend fun upsertLines(lines: List<Line>)

    @Upsert
    suspend fun upsertLineStations(ls: List<LineStation>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItem(item: Item)

    @Upsert
    suspend fun upsertItem(item: Item)

    @Query("SELECT COUNT(*) FROM item")
    suspend fun itemCount(): Int

    // Finds
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFind(find: Acquisition)

    @Query("UPDATE acquisition SET lat = :lat, lng = :lng, accuracy_m = :accuracy WHERE id = :id AND lat IS NULL")
    suspend fun setFindLocation(id: String, lat: Double, lng: Double, accuracy: Float?)

    @Query("DELETE FROM acquisition WHERE id = :id")
    suspend fun deleteFind(id: String)

    @Query("DELETE FROM item WHERE id = :id")
    suspend fun deleteItem(id: String)


    /** Finds dated in [from, to), oldest first, for the trip report (#61). Finds with no date are left out. */
    @Transaction
    @Query("SELECT * FROM acquisition WHERE acquired_at >= :from AND acquired_at < :to AND quantity > 0 ORDER BY acquired_at")
    fun observeFindsBetween(from: Long, to: Long): Flow<List<FindWithPhotos>>

    @Query("SELECT COUNT(*) FROM acquisition WHERE item_id = :itemId")
    suspend fun findCount(itemId: String): Int

    /** The finds that collect it: every find but a cover find ([CoverFind]). */
    @Query("SELECT COUNT(*) FROM acquisition WHERE item_id = :itemId AND quantity > 0")
    suspend fun collectingFindCount(itemId: String): Int

    /**
     * Removing a prefecture's pack (0.5): its catalogue items of one type that you have not touched. Items with a find
     * cannot go (the find's key forbids it), and anything you edited, marked as none here or gave a cover stays.
     */
    @Query("""DELETE FROM item WHERE prefecture = :prefecture AND type = :type AND origin = 'CSV_IMPORT'
        AND edited_at IS NULL AND none_here_at IS NULL AND cover_photo_id IS NULL
        AND id NOT IN (SELECT item_id FROM acquisition)""")
    suspend fun deleteUntouched(prefecture: String, type: String): Int

    /** The items [deleteUntouched] would take, for a pack update to keep those still in its new file (#269 D3). */
    @Query("""SELECT * FROM item WHERE prefecture = :prefecture AND type = :type AND origin = 'CSV_IMPORT'
        AND edited_at IS NULL AND none_here_at IS NULL AND cover_photo_id IS NULL
        AND id NOT IN (SELECT item_id FROM acquisition)""")
    suspend fun untouchedOf(prefecture: String, type: String): List<Item>

    /** One prefecture's places on lines for one type: a pack's own, never another prefecture's on the same line. */
    @Query("SELECT ls.* FROM line_station ls JOIN item i ON i.id = ls.item_id WHERE i.prefecture = :prefecture AND i.type = :type")
    suspend fun lineStationsOf(prefecture: String, type: String): List<LineStation>

    @Query("DELETE FROM item WHERE id IN (:ids)")
    suspend fun deleteItemsByIds(ids: List<String>): Int

    @Query("DELETE FROM line_station WHERE line_id = :lineId AND item_id = :itemId")
    suspend fun deleteLineStation(lineId: String, itemId: String): Int

    /** How many items [deleteUntouched] would take for these types: said in the Remove dialog before anything goes. */
    @Query("""SELECT COUNT(*) FROM item WHERE prefecture = :prefecture AND type IN (:types) AND origin = 'CSV_IMPORT'
        AND edited_at IS NULL AND none_here_at IS NULL AND cover_photo_id IS NULL
        AND id NOT IN (SELECT item_id FROM acquisition)""")
    suspend fun countUntouched(prefecture: String, types: List<String>): Int

    /**
     * Removing one of your place lists (#326): its entries you have not touched, as [deleteUntouched] does for a region.
     * An entry with a find cannot go (the find's key forbids it), nor one you edited, marked or gave a cover.
     */
    @Query("""DELETE FROM item WHERE custom_type_id = :typeId AND catalog_key LIKE 'LIST:%' AND origin = 'CSV_IMPORT'
        AND edited_at IS NULL AND none_here_at IS NULL AND cover_photo_id IS NULL
        AND id NOT IN (SELECT item_id FROM acquisition)""")
    suspend fun deleteUntouchedListEntries(typeId: String): Int

    /** What is left of a removed list is your own from then on, in the same category (#326). */
    @Query("UPDATE item SET catalog_key = NULL, origin = 'USER', updated_at = :now WHERE custom_type_id = :typeId AND catalog_key LIKE 'LIST:%'")
    suspend fun keepListEntries(typeId: String, now: Long): Int

    @Query("SELECT * FROM item WHERE custom_type_id = :typeId")
    suspend fun itemsOfCustomType(typeId: String): List<Item>

    /** A Spot's place kind (schema v10), set when it is added; null makes it a plain Spot again. */
    @Query("UPDATE item SET place_kind = :kind, updated_at = :now WHERE id = :itemId AND type = 'PLACE'")
    suspend fun setPlaceKind(itemId: String, kind: String?, now: Long): Int

    /** A cover position read off a scanned card (#203): only where there is none yet, and not counted as your edit. */
    @Query("UPDATE item SET cover_lat = :lat, cover_lng = :lng, updated_at = :now WHERE id = :itemId AND cover_lat IS NULL")
    suspend fun setCoverIfEmpty(itemId: String, lat: Double, lng: Double, now: Long): Int

    /** Lines left with no stations after a removal. */
    @Query("DELETE FROM line WHERE id NOT IN (SELECT line_id FROM line_station)")
    suspend fun deleteEmptyLines(): Int

    /** How many place photos the item has, on any find: the photo suggestion after a collect skips it when there is one (#228). */
    @Query("SELECT COUNT(*) FROM photo p JOIN acquisition a ON p.acquisition_id = a.id WHERE a.item_id = :itemId AND p.role = 'place'")
    suspend fun placePhotoCount(itemId: String): Int

    /** The item's most recent find, where shared photos go (#80). */
    @Query("SELECT id FROM acquisition WHERE item_id = :itemId ORDER BY COALESCE(acquired_at, created_at) DESC LIMIT 1")
    suspend fun latestFindId(itemId: String): String?

    @Transaction
    @Query("SELECT * FROM acquisition WHERE item_id = :itemId ORDER BY COALESCE(acquired_at, 0) DESC, created_at DESC")
    fun observeFinds(itemId: String): Flow<List<FindWithPhotos>>

    // Photos
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPhoto(photo: Photo)

    @Query("UPDATE photo SET role = :role WHERE id = :id")
    suspend fun setPhotoRole(id: String, role: String)

    /** A photo's label (item pages, Task 5.7): a built-in kind as its role with no label, or your own label over its role. */
    @Query("UPDATE photo SET role = :role, label = :label WHERE id = :id")
    suspend fun setPhotoRoleAndLabel(id: String, role: String, label: String?)

    /** Every label typed on a photo, with the kind of thing it is on, for the Label sheet's choices. */
    @Query(
        "SELECT DISTINCT p.label AS label, i.type AS type, i.custom_type_id AS customTypeId FROM photo p " +
            "JOIN acquisition a ON a.id = p.acquisition_id JOIN item i ON i.id = a.item_id WHERE p.label IS NOT NULL AND p.label != ''",
    )
    fun observePhotoLabels(): Flow<List<PhotoLabelRow>>

    /** A photo moved to another find (an Ekitag screenshot off a station stamp, [CollectionRepository.tidyPhotos]). */
    @Query("UPDATE photo SET acquisition_id = :findId WHERE id = :id")
    suspend fun movePhoto(id: String, findId: String)

    /** Only the link: the picture itself stays in the gallery. */
    @Query("DELETE FROM photo WHERE id = :id")
    suspend fun deletePhoto(id: String)

    /**
     * Display pictures whose photo is gone (removed, or its find removed) are cleared, so the next photo can become the
     * display picture and the item can go with its region (#168). The column has no foreign key, so this runs after
     * every removal.
     */
    @Query("UPDATE item SET cover_photo_id = NULL WHERE cover_photo_id IS NOT NULL AND cover_photo_id NOT IN (SELECT id FROM photo)")
    suspend fun clearMissingCovers(): Int

    // Lines (eki-stamp book)
    @Query("SELECT * FROM line ORDER BY name_ja")
    fun observeLines(): Flow<List<Line>>

    @Query("SELECT * FROM line WHERE id = :id")
    fun observeLine(id: String): Flow<Line?>

    @Upsert
    suspend fun upsertLine(line: Line)

    @Upsert
    suspend fun upsertLineStation(ls: LineStation)

    @Query("SELECT * FROM line_station ORDER BY line_id, seq")
    fun observeLineStations(): Flow<List<LineStation>>

    @Query(
        """
        SELECT r.*, ls.seq AS seq FROM ($ITEM_ROW) r
        JOIN line_station ls ON ls.item_id = r.id
        WHERE ls.line_id = :lineId ORDER BY ls.seq
        """,
    )
    fun observeStations(lineId: String): Flow<List<StationRow>>

    // Export. In a transaction, as observeItemRows: every item spans cursor windows
    @Transaction
    @Query("SELECT * FROM item ORDER BY type, code, name_ja")
    suspend fun allItems(): List<Item>

    @Query("SELECT * FROM acquisition ORDER BY COALESCE(acquired_at, 0), created_at")
    suspend fun allFinds(): List<Acquisition>

    @Query("SELECT * FROM photo ORDER BY created_at")
    suspend fun allPhotos(): List<Photo>

    /** One photo by id (#269 P1: single-photo actions read one row, not every photo). */
    @Query("SELECT * FROM photo WHERE id = :id")
    suspend fun photo(id: String): Photo?

    /** An item's finds' ids (#269 P1). */
    @Query("SELECT id FROM acquisition WHERE item_id = :itemId")
    suspend fun findIdsOfItem(itemId: String): List<String>

    @Query("SELECT * FROM line ORDER BY id")
    suspend fun allLines(): List<Line>

    @Query("SELECT * FROM line_station ORDER BY line_id, seq")
    suspend fun allLineStations(): List<LineStation>

    // Restore
    @Query("SELECT COUNT(*) FROM acquisition")
    suspend fun findTotal(): Int

    @Query("SELECT COUNT(*) FROM photo")
    suspend fun photoTotal(): Int

    /** Sends again whenever a photo is added, edited or removed (Room re-reads on every change to the table). */
    @Query("SELECT COUNT(*) FROM photo")
    fun observePhotoTotal(): Flow<Int>

    @Query("SELECT COUNT(*) FROM line")
    suspend fun lineCount(): Int

    @Query("DELETE FROM photo")
    suspend fun deleteAllPhotos()

    @Query("DELETE FROM acquisition")
    suspend fun deleteAllFinds()

    @Query("DELETE FROM line_station")
    suspend fun deleteAllLineStations()

    @Query("DELETE FROM line")
    suspend fun deleteAllLines()

    @Query("DELETE FROM item")
    suspend fun deleteAllItems()

    // Line marks (schema v12, 0.8.5): your stamp and Ekitag per station and line
    @Query("SELECT * FROM line_mark")
    fun observeLineMarks(): Flow<List<LineMark>>

    @Query("SELECT * FROM line_mark ORDER BY station_key, line_id")
    suspend fun allLineMarks(): List<LineMark>

    @Query("SELECT * FROM line_mark WHERE station_key = :stationKey AND line_id = :lineId")
    suspend fun lineMark(stationKey: String, lineId: String): LineMark?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLineMark(mark: LineMark)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLineMarks(rows: List<LineMark>)

    @Query("DELETE FROM line_mark WHERE station_key = :stationKey AND line_id = :lineId")
    suspend fun deleteLineMark(stationKey: String, lineId: String)

    @Query("DELETE FROM line_mark")
    suspend fun deleteAllLineMarks()

    // Card details (schema v12, item pages)
    @Query("SELECT * FROM item_detail WHERE item_id = :itemId ORDER BY source, side, seq")
    fun details(itemId: String): Flow<List<ItemDetail>>

    @Query("SELECT * FROM item_detail ORDER BY item_id, source, side, seq")
    suspend fun allDetails(): List<ItemDetail>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDetails(rows: List<ItemDetail>)

    @Query("DELETE FROM item_detail WHERE item_id = :itemId AND source = :source")
    suspend fun deleteDetails(itemId: String, source: String)

    @Query("DELETE FROM item_detail")
    suspend fun deleteAllDetails()

    /** A card read again replaces that card's earlier rows from the same source; the other source's rows stay. */
    @Transaction
    suspend fun replaceDetails(itemId: String, source: String, rows: List<ItemDetail>) {
        deleteDetails(itemId, source)
        insertDetails(rows)
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItems(items: List<Item>)

    // Add from a backup (#209): what was empty here, filled, and the side the person kept
    @Update
    suspend fun updateItems(items: List<Item>): Int

    @Update
    suspend fun updateFinds(finds: List<Acquisition>): Int

    /** The prefectures and types the phone has catalogue items of, to square the installed packs after a restore. */
    // Your place lists (#326) are not regions, though their entries have catalogue keys
    @Query("SELECT DISTINCT prefecture, type FROM item WHERE catalog_key IS NOT NULL AND catalog_key NOT LIKE 'LIST:%' AND prefecture IS NOT NULL")
    suspend fun catalogueRegions(): List<CatalogueRegion>

    // Your own collections (#64, schema v2)
    @Query("SELECT * FROM collection_type ORDER BY created_at")
    fun observeCollectionTypes(): Flow<List<CollectionType>>

    @Query("SELECT * FROM collection_type ORDER BY created_at")
    suspend fun allCollectionTypes(): List<CollectionType>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionType(t: CollectionType)

    @Query("DELETE FROM collection_type")
    suspend fun deleteAllCollectionTypes()

    @Query("DELETE FROM collection_type WHERE id = :id")
    suspend fun deleteCollectionType(id: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCollectionTypes(types: List<CollectionType>)

    @Query("UPDATE acquisition SET quantity = :quantity WHERE id = :id")
    suspend fun setFindQuantity(id: String, quantity: Int)

    @Query("UPDATE acquisition SET cost_yen = :yen WHERE id = :id")
    suspend fun setFindCost(id: String, yen: Int?)

    @Query("UPDATE acquisition SET acquired_at = :at WHERE id = :id")
    suspend fun setFindDate(id: String, at: Long)

    /** A find given its real time ([StationRepair]): the time and how it was made. */
    @Query("UPDATE acquisition SET acquired_at = :at, via = :via WHERE id = :id")
    suspend fun setFindTime(id: String, at: Long, via: String)

    /** A find moved to another item (a stamp of another operator, an Ekitag, the catalogue's station). */
    @Query("UPDATE acquisition SET item_id = :itemId WHERE id = :id")
    suspend fun setFindItem(id: String, itemId: String)

    @Query("SELECT * FROM acquisition WHERE id = :id")
    suspend fun find(id: String): Acquisition?

    @Query("SELECT * FROM photo WHERE acquisition_id = :findId")
    suspend fun photosOfFind(findId: String): List<Photo>

    /** When every find was made, catch-ups too: the one count Timeline, Trip report and My book share ([TripReport.days]). */
    @Query("SELECT acquired_at FROM acquisition WHERE acquired_at IS NOT NULL AND quantity > 0 ORDER BY acquired_at DESC")
    fun observeAllFindTimes(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFinds(finds: List<Acquisition>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPhotos(photos: List<Photo>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLines(lines: List<Line>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLineStations(ls: List<LineStation>)

    @Query("UPDATE photo SET content_uri = :uri, mediastore_id = :mediastoreId, missing = :missing WHERE id = :id")
    suspend fun setPhotoLink(id: String, uri: String, mediastoreId: Long, missing: Boolean)

    @Query("UPDATE photo SET content_uri = :uri, missing = 0 WHERE id = :id")
    suspend fun setPhotoUri(id: String, uri: String)

    /** The original a cut photo was cut from (#208); null when it isn't kept. */
    @Query("UPDATE photo SET original_uri = :uri WHERE id = :id")
    suspend fun setPhotoOriginal(id: String, uri: String?)

    /** The edit screen's Filter for a photo (#295): true cleaned, false as taken. */
    @Query("UPDATE photo SET cleaned = :cleaned WHERE id = :id")
    suspend fun setPhotoCleaned(id: String, cleaned: Boolean)

    /** A photo's last saved edit, for the edit screen to open on. */
    @Query("UPDATE photo SET last_edit = :edit WHERE id = :id")
    suspend fun setPhotoLastEdit(id: String, edit: String?)

    @Query("UPDATE photo SET missing = :missing WHERE id = :id")
    suspend fun setPhotoMissing(id: String, missing: Boolean)

    @Query("UPDATE item SET none_here_at = :at, updated_at = :now WHERE id = :id")
    suspend fun setNoneHere(id: String, at: Long?, now: Long)

    @Query("SELECT i.* FROM item i JOIN acquisition a ON a.item_id = i.id WHERE a.id = :findId")
    suspend fun itemOfFind(findId: String): Item?

    @Query("UPDATE item SET cover_photo_id = :photoId, updated_at = :now WHERE id = :id")
    suspend fun setCover(id: String, photoId: String?, now: Long)

    /** Items you added yourself, for a photo file's own items (#188): found again by type and name, never added twice. */
    @Query("SELECT * FROM item WHERE origin = 'USER'")
    suspend fun ownItems(): List<Item>

    /** Every photo on an item's finds, so a photo file doesn't add one that is already there (#188). */
    @Query("SELECT p.* FROM photo p JOIN acquisition a ON p.acquisition_id = a.id WHERE a.item_id = :itemId")
    suspend fun photosOfItem(itemId: String): List<Photo>
}
