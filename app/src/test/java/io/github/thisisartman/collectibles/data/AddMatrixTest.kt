package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.MatrixPictures.Look
import io.github.thisisartman.collectibles.ui.BookKinds
import io.github.thisisartman.collectibles.ui.MainViewModel
import io.github.thisisartman.collectibles.ui.Places
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Trying to break adding (owner, 2026-12-31: "test adding things to random places. Intentionally try to break the app.
 * All permutations and combinations."). Every way of adding, every kind, every kind of place, in sequences, on the
 * app's real repository and database. Each case checks the same promises: the right thing collected and nothing else,
 * kinds unchanged, counts that agree, photos on the right thing under the right label, dates kept, Undo puts
 * everything back, no crash, no duplicate finds.
 *
 * Its failures are findings, so it is left out of the usual test run: `gradlew :app:testDebugUnitTest -PaddMatrix`
 * runs it alone and writes app/build/add-matrix/results.csv (every case) and summary.md.
 *
 * Each route copies the calls the screen's ViewModel makes (the MainViewModel line is given), so the database sees
 * what it sees on the phone. Pictures are drawn, not the owner's; how the app reads text off a real photo is not tried
 * here (the read is given as text).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddMatrixTest(private val caseId: String) {

    @Test fun run() {
        val case = Matrix.byId.getValue(caseId)
        val w = MatrixWorld()
        val ctx = Ctx(w)
        val crashes = mutableListOf<Throwable>()
        val oldHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> synchronized(crashes) { crashes += e } }
        try {
            runBlocking {
                ctx.fx = Fixture.seed(w)
                try {
                    case.body(ctx)
                } catch (e: Throwable) {
                    ctx.crash += "${e.javaClass.simpleName}: ${e.message?.take(200)} at ${appFrame(e)}"
                }
                w.settle()
            }
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(oldHandler)
            w.close()
        }
        synchronized(crashes) { crashes.forEach { ctx.crash += "in the background: ${it.javaClass.simpleName}: ${it.message?.take(200)} at ${appFrame(it)}" } }
        val status = ctx.status()
        Results.add(case, status, ctx)
        if (status == "FAIL" || status == "CRASH") throw AssertionError((ctx.crash + ctx.fails).joinToString("; "))
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): Collection<Array<Any>> = Matrix.cases.map { arrayOf<Any>(it.id) }

        @JvmStatic @AfterClass fun summary() = Results.summary()

        fun appFrame(e: Throwable): String =
            e.stackTrace.firstOrNull { it.className.startsWith("io.github.thisisartman.collectibles") && !it.className.contains("AddMatrix") && !it.className.contains("Matrix") }
                ?.let { "${it.fileName}:${it.lineNumber}" } ?: e.stackTrace.firstOrNull()?.toString().orEmpty()
    }
}

/** One case: its route, its name, what should happen, and what it does. */
class Case(val route: String, val name: String, val expected: String, val body: suspend Ctx.() -> Unit) {
    val id: String = "$route | $name"
}

// ---- The fixture: places with every kind on them, loaded the way a region pack loads ----

class Fixture(val ids: Map<String, String>, val ferryType: String, val pinType: String) {
    operator fun get(k: String): String = ids.getValue(k)

    companion object {
        val CSV = listOf(
            "type,catalog_key,code,name_ja,name_romaji,series,release_date,prefecture,municipality,place_name,address,place_phone,lat,lng,hours_text,closed_days,notes,source_url,line_id,line_name_ja,line_name_romaji,line_seq",
            // One operator: Echigo-Yuzawa (JR East), its stamp and its Ekitag
            "EKI_STAMP,,,越後湯沢駅,Echigo-Yuzawa Station,,,新潟県,湯沢町,越後湯沢駅,,,36.935878,138.809423,,,,,JR_JOETSU,上越線,Joetsu Line,20",
            "EKITAG,,,越後湯沢駅,Echigo-Yuzawa Station,,,新潟県,湯沢町,越後湯沢駅,,,36.935878,138.809423,,,,,JR_JOETSU,上越線,Joetsu Line,20",
            // Several operators: Tokamachi (JR East and Hokuetsu Express), a stamp and an Ekitag each
            "EKI_STAMP,,,十日町駅,Tokamachi Station,,,新潟県,十日町市,十日町駅,,,37.134697,138.755940,,,,,JR_IIYAMA,飯山線,Iiyama Line,26",
            "EKI_STAMP,,,十日町駅,Tokamachi Station,,,新潟県,十日町市,十日町駅,,,37.134697,138.755940,,,,,HOKUETSU_HOKUHOKU,ほくほく線,Hokuhoku Line,5",
            "EKITAG,,,十日町駅,Tokamachi Station,,,新潟県,十日町市,十日町駅,,,37.134697,138.755940,,,,,JR_IIYAMA,飯山線,Iiyama Line,26",
            "EKITAG,,,十日町駅,Tokamachi Station,,,新潟県,十日町市,十日町駅,,,37.134697,138.755940,,,,,HOKUETSU_HOKUHOKU,ほくほく線,Hokuhoku Line,5",
            // A station with a stamp and no Ekitag
            "EKI_STAMP,,,まつだい駅,Matsudai Station,,,新潟県,十日町市,まつだい駅,,,37.132214,138.613731,,,,,HOKUETSU_HOKUHOKU,ほくほく線,Hokuhoku Line,6",
            "MANHOLE_CARD,,15-210-A001,十日町市 A001,Tokamachi-shi A001,10,,新潟県,十日町市,十日町市役所,,,37.127700,138.755900,,,,,,,,",
            "DAM_CARD,,,宮中ダム,Miyanaka Dam,,,新潟県,十日町市,宮中ダム,,,37.065400,138.697500,,,,,,,,",
            "ROADSIDE_STATION,,,クロステン十日町,Crossten Tokamachi,,,新潟県,十日町市,クロステン十日町,,,37.131900,138.758700,,,,,,,,",
            "GOSHUIN,,,諏訪神社,Suwa Shrine,,,新潟県,十日町市,諏訪神社,,,37.140500,138.763000,,,,,,,,",
            "MUSEUM_STAMP,,,十日町市博物館,Tokamachi City Museum,,,新潟県,十日町市,十日町市博物館,,,37.128900,138.760300,,,,,,,,",
        ).joinToString("\n")

        suspend fun seed(w: MatrixWorld): Fixture {
            val r = w.catalogue.importCatalogText(CSV)
            check(r.skipped.isEmpty()) { "fixture rows skipped: ${r.skipped}" }
            val byKey = w.dao.allItems().associateBy { it.catalogKey }
            fun key(k: String) = byKey[k]?.id ?: error("no fixture item $k; keys ${byKey.keys}")
            val now = System.currentTimeMillis()
            val ids = mutableMapOf(
                "yuzawa" to key("EKI_STAMP:越後湯沢駅"),
                "yuzawaTag" to key("EKITAG:越後湯沢駅"),
                "tokaJR" to key("EKI_STAMP:十日町駅"),
                "tokaHK" to (byKey.keys.firstOrNull { it?.startsWith("EKI_STAMP:十日町駅:") == true }?.let { key(it) } ?: error("no second operator")),
                "tokaTagJR" to key("EKITAG:十日町駅"),
                "tokaTagHK" to (byKey.keys.firstOrNull { it?.startsWith("EKITAG:十日町駅:") == true }?.let { key(it) } ?: error("no second operator tag")),
                "matsudai" to key("EKI_STAMP:まつだい駅"),
                "card" to key("MANHOLE_CARD:15-210-A001"),
                "dam" to key("DAM_CARD:宮中ダム"),
                "roadside" to key("ROADSIDE_STATION:クロステン十日町"),
                "shrine" to key("GOSHUIN:諏訪神社"),
                "museum" to key("MUSEUM_STAMP:十日町市博物館"),
            )
            // A Spot of your own, a ferry stamp in a category of your own, and a pin with no place at all
            ids["spot"] = "spot-kiyotsu"
            w.dao.insertItem(Item(id = "spot-kiyotsu", type = ItemType.PLACE, nameJa = "清津峡", lat = 36.9900, lng = 138.6800, origin = Origin.USER, createdAt = now, updatedAt = now))
            val ferryType = w.repo.addCollectionType("Ferry stamps", 0xFF3366CCL, "ferry", hasCost = false)
            // Made a moment apart, as by hand (two in the same millisecond is a case of its own below)
            Thread.sleep(5)
            val pinType = w.repo.addCollectionType("Pins", 0xFFCC6633L, "collect", hasCost = true)
            ids["ferry"] = "ferry-ryotsu"
            w.dao.insertItem(Item(id = "ferry-ryotsu", type = ItemType.CUSTOM, customTypeId = ferryType, nameJa = "両津港", lat = 38.0800, lng = 138.4400, origin = Origin.USER, createdAt = now, updatedAt = now))
            ids["pin"] = "pin-tokamachi"
            w.dao.insertItem(Item(id = "pin-tokamachi", type = ItemType.CUSTOM, customTypeId = pinType, nameJa = "十日町ピンバッジ", origin = Origin.USER, createdAt = now, updatedAt = now))
            return Fixture(ids, ferryType, pinType)
        }
    }
}

// ---- What a person adds ----

/** A kind of thing a person adds: the picture, the square it is filed under, and the thing it belongs to. */
enum class K(val label: String, val look: Look, val asked: String, val own: String, val role: String, val collects: Boolean?) {
    STATION_STAMP("station stamp", Look.STAMP_ON_PAPER, PhotoKind.STAMP, "yuzawa", PhotoKind.STAMP, true),
    EKITAG("Ekitag", Look.SCREENSHOT, PhotoKind.EKITAG, "yuzawaTag", PhotoKind.EKITAG, true),
    MANHOLE_CARD("manhole card", Look.CARD, PhotoKind.STAMP, "card", PhotoKind.STAMP, true),
    // Owner's direction (the kind_swaps work): a cover photo does not collect the card
    MANHOLE_COVER("manhole cover photo", Look.COVER, PhotoKind.MANHOLE, "card", PhotoKind.MANHOLE, false),
    DAM_CARD("dam card", Look.CARD, PhotoKind.STAMP, "dam", PhotoKind.STAMP, true),
    GOSHUIN("goshuin", Look.GOSHUIN_PAGE, PhotoKind.STAMP, "shrine", PhotoKind.STAMP, true),
    // There is no Place card kind in the app: the nearest is a place's own photo, on a Spot
    PLACE_PHOTO("Place photo (no Place card kind)", Look.PLACE, PhotoKind.PLACE, "spot", PhotoKind.PLACE, null),
    FERRY_STAMP("Ferry stamp (own category)", Look.STAMP_ON_PAPER, PhotoKind.STAMP, "ferry", PhotoKind.STAMP, true),
    ROADSIDE_STAMP("roadside station stamp", Look.STAMP_ON_PAPER, PhotoKind.STAMP, "roadside", PhotoKind.STAMP, true),
    MUSEUM_STAMP("museum stamp", Look.STAMP_ON_PAPER, PhotoKind.STAMP, "museum", PhotoKind.STAMP, true),
    CUSTOM("own category item (a pin)", Look.PLACE, PhotoKind.OTHER, "pin", PhotoKind.OTHER, true),
    ;

    /** Labels this picture must never end up under: the kind swaps (a stamp as an Ekitag, a cover as a card, ...). */
    fun never(targetType: ItemType): Set<String> = when (look) {
        Look.SCREENSHOT -> setOf(PhotoKind.STAMP, PhotoKind.MANHOLE)
        Look.STAMP_ON_PAPER, Look.GOSHUIN_PAGE -> setOf(PhotoKind.EKITAG, PhotoKind.MANHOLE)
        Look.CARD -> setOf(PhotoKind.EKITAG, PhotoKind.MANHOLE)
        Look.COVER -> setOf(PhotoKind.EKITAG) + if (targetType == ItemType.MANHOLE_CARD) setOf(PhotoKind.STAMP) else emptySet()
        Look.PLACE -> setOf(PhotoKind.EKITAG, PhotoKind.MANHOLE) + if (this == PLACE_PHOTO) setOf(PhotoKind.STAMP) else emptySet()
    }
}

/** Where it goes. */
enum class T(val label: String, val key: String?) {
    OWN("its own thing", null),
    STATION_ONE("station, one operator (Echigo-Yuzawa stamp)", "yuzawa"),
    STATION_MULTI("station, several operators (Tokamachi JR stamp)", "tokaJR"),
    STATION_MULTI_OTHER("station, several operators (Tokamachi Hokuetsu stamp)", "tokaHK"),
    ROADSIDE("roadside station", "roadside"),
    SHRINE("shrine", "shrine"),
    SPOT("Spot of your own", "spot"),
    NO_TAG_STATION("place without that kind (Matsudai, no Ekitag)", "matsudai"),
    CUSTOM_NO_PLACE("item of your own with no place (pin)", "pin"),
    ALREADY("its own thing, already collected", null),
    REMOVED("its own thing, collected then removed", null),
}

// ---- The case's view of the app ----

class Ctx(val w: MatrixWorld) {
    lateinit var fx: Fixture
    val repo get() = w.repo
    val dao get() = w.dao
    val fails = mutableListOf<String>()
    val known = mutableListOf<String>()
    val questions = mutableListOf<String>()
    val crash = mutableListOf<String>()
    val got = mutableListOf<String>()
    var poco: String? = null

    fun fail(msg: String) { fails += msg }
    inline fun check(ok: Boolean, msg: () -> String) { if (!ok) fails += msg() }
    /** A failure the kind_swaps branch is fixing (stamp and Ekitag, cover and card, a cover collecting the card). */
    inline fun knownIf(ok: Boolean, msg: () -> String) { if (!ok) known += msg() }
    inline fun ask(ok: Boolean, msg: () -> String) { if (!ok) questions += msg() }

    fun status(): String = when {
        crash.isNotEmpty() -> "CRASH"
        fails.isNotEmpty() -> "FAIL"
        known.isNotEmpty() -> "KNOWN"
        questions.isNotEmpty() -> "QUESTION"
        poco != null -> "POCO"
        else -> "PASS"
    }

    // Times: a visit two days ago at 10:00, photos of it at 10:05
    private val zone = ZoneId.systemDefault()
    fun at(daysAgo: Long, h: Int, m: Int = 0): Long = LocalDate.now(zone).minusDays(daysAgo).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    fun noon(daysAgo: Long) = at(daysAgo, 12)
    fun day(ms: Long?): String = ms?.let { DateTimeFormatter.ofPattern("MM-dd HH:mm").format(Instant.ofEpochMilli(it).atZone(zone)) } ?: "no date"
    fun sameDay(a: Long?, b: Long?) = a != null && b != null && TripReport.dayStart(a) == TripReport.dayStart(b)

    suspend fun item(id: String) = dao.item(id)!!
    suspend fun name(id: String): String = dao.item(id)?.let { i -> "${i.nameRomaji ?: i.nameJa} (${i.type.name.lowercase()})" } ?: id
    suspend fun row(id: String): ItemRow = dao.itemRowOnce(id)!!
    fun targetOf(k: K, t: T): String = fx[t.key ?: k.own]

    // ---- Setting up a thing's state ----

    /** Collected two days ago at 10:00, as a tap there would have. */
    suspend fun collectBefore(id: String): String {
        val f = "pre-" + id.take(8)
        dao.insertFind(Acquisition(id = f, itemId = id, acquiredAt = at(2, 10), via = Via.MANUAL, createdAt = at(2, 10)))
        return f
    }

    /** Collected, then "Remove from collection" (the catalogue item stays, not collected). */
    suspend fun collectThenRemove(id: String) {
        val f = repo.logFind(id)
        w.settle()
        repo.attachFromGallery(w.ctx, f, w.photo(Look.PLACE, at(3, 9)), PhotoKind.PLACE)
        repo.removeItem(id, alsoItem = false)
    }

    suspend fun prepare(k: K, t: T): String {
        val id = targetOf(k, t)
        when (t) { T.ALREADY -> collectBefore(id); T.REMOVED -> collectThenRemove(id); else -> {} }
        return id
    }

    // ---- The routes, as the ViewModel calls the repository ----

    /** Item page or a chip: Collect (MainViewModel.kt:240 gotIt). */
    suspend fun collectTap(id: String): List<String> = listOf(repo.logFind(id, Via.MANUAL))

    /** Collected on a picked day (MainViewModel.kt:257 gotItOn): no find when it is collected already. */
    suspend fun collectOn(id: String, dayMs: Long): List<String> = listOfNotNull(repo.markOn(listOf(id), dayMs).firstOrNull())

    /** Bulk add with a date (MainViewModel.kt:511 markOn: Collection check, a past trip). */
    suspend fun bulk(ids: List<String>, dayMs: Long): List<String> = repo.markOn(ids, dayMs)

    /** Scan a card, Collect / Add photo (ScanCard.kt:395, MainViewModel.kt:633 collectWithPhoto, 646 attachPhoto). */
    suspend fun scan(id: String, kind: String, uri: android.net.Uri): List<String> {
        return if (row(id).collected) {
            val p = repo.readShared(uri)
            repo.addShared(id, listOf(p), if (p.hasPlace) p.lat!! to p.lng!! else null, kind)
            emptyList()
        } else {
            val f = repo.logFind(id, Via.MANUAL)
            repo.attachFromGallery(w.ctx, f, uri, kind, review = true)
            listOf(f)
        }
    }

    /** Scan: a cover photo picked onto a card nearby (ScanCard.kt:384 attachPhoto with MANHOLE). */
    suspend fun scanCoverNear(id: String, uri: android.net.Uri): List<String> {
        val p = repo.readShared(uri)
        repo.addShared(id, listOf(p), if (p.hasPlace) p.lat!! to p.lng!! else null, PhotoKind.MANHOLE)
        return emptyList()
    }

    /**
     * Item page, Choose photo (PlaceScreen.kt:203): an Ekitag at a station is filed at once on the station's tag, else
     * a new tag of your own (fileTagNow, MainViewModel.kt:318); collected already, addItemPhoto (MainViewModel.kt:470);
     * not yet, collectFromGallery (MainViewModel.kt:269).
     */
    suspend fun choosePhoto(id: String, kind: String, uri: android.net.Uri): List<String> {
        val thing = item(id)
        // A picture at the place already is not added again (MainViewModel alreadyHere)
        if (repo.pickedAlreadyHere(id, uri)) return emptyList()
        val station = thing.type == ItemType.EKI_STAMP || thing.type == ItemType.EKITAG
        if (kind == PhotoKind.EKITAG && station) {
            // The place's tag (owner of an Ekitag photo): the tag at this station of the item's own operator first
            val tags = dao.allItems().filter { t -> t.type == ItemType.EKITAG && t.nameJa == thing.nameJa && t.lat == thing.lat }
            val tag = if (thing.type == ItemType.EKITAG) thing else tags.firstOrNull { t -> t.parentItemId == thing.parentItemId } ?: tags.firstOrNull()
            val onto = tag?.takeIf { t -> dao.findIdsOfItem(t.id).all { f -> dao.photosOfFind(f).isEmpty() } }?.id
            val anchor = dao.allItems().firstOrNull { s -> s.type == ItemType.EKI_STAMP && s.nameJa == thing.nameJa && s.parentItemId == null } ?: thing
            val itemId = onto ?: repo.addOwnTag(anchor, null, null, null)
            val latest = repo.latestFindId(itemId)
            return if (latest != null) {
                val taken = repo.readShared(uri).takenAt
                val find = repo.findOf(itemId, taken, timed = taken != null, kind = PhotoKind.EKITAG)
                repo.attachFromGallery(w.ctx, find, uri, PhotoKind.EKITAG)
                if (find != latest) listOf(find) else emptyList()
            } else {
                val f = repo.logFindFromPhoto(itemId, uri)
                repo.attachFromGallery(w.ctx, f, uri, PhotoKind.EKITAG)
                listOf(f)
            }
        }
        return if (row(id).collected) {
            val latest = repo.latestFindId(id)
            val taken = repo.readShared(uri).takenAt
            val find = repo.findOf(id, taken, timed = taken != null, kind = kind)
            repo.attachFromGallery(w.ctx, find, uri, kind, review = true)
            if (find != latest) listOf(find) else emptyList()
        } else if (CoverFind.starts(thing.type, kind, collected = false)) {
            // A cover of a card not collected: a cover find (MainViewModel routeGallery)
            val taken = repo.readShared(uri).takenAt
            val f = repo.findOf(id, taken, timed = taken != null, kind = kind)
            repo.attachFromGallery(w.ctx, f, uri, kind, review = true)
            listOf(f)
        } else {
            // A card photo may join the cover find of this visit (MainViewModel collectFromGallery)
            val latest = repo.latestFindId(id)
            val f = repo.logFindFromPhoto(id, uri, kind)
            repo.attachFromGallery(w.ctx, f, uri, kind, review = true)
            if (f != latest) listOf(f) else emptyList()
        }
    }

    /** Item page, Take photo (PlaceScreen.kt:199): cameraFind when collected (MainViewModel.kt:484), else gotIt then the camera. */
    suspend fun takePhoto(id: String, kind: String, look: Look, taken: Long): Pair<List<String>, android.net.Uri> {
        val uri = w.photo(look, taken)
        val e = MatrixGallery.entries[uri.lastPathSegment]!!
        val find: String
        val handles: List<String>
        if (row(id).collected) {
            val latest = repo.latestFindId(id)
            find = repo.findOf(id, System.currentTimeMillis(), timed = true, kind = kind)
            handles = if (find != latest) listOf(find) else emptyList()
        } else if (CoverFind.starts(item(id).type, kind, collected = false)) {
            // A cover of a card not collected: a cover find now (PlaceScreen takePhoto, MainViewModel coverCamera)
            find = repo.findOf(id, System.currentTimeMillis(), timed = true, kind = kind)
            handles = listOf(find)
        } else {
            find = repo.logFind(id, Via.MANUAL)
            handles = listOf(find)
        }
        repo.setNextPhotoKind(find, kind)
        repo.attachPhoto(find, PhotoInfo(uri.toString(), null, e.name, e.folder, e.file.length(), taken), review = true)
        return handles to uri
    }

    /** New collectible (MainViewModel.kt:362 addNew). */
    suspend fun newItem(type: ItemType, name: String, custom: String? = null, gallery: android.net.Uri? = null, placeKind: String? = null): Pair<String, String> {
        val (itemId, findId) = repo.addItemWithFind(type, name, null, custom, null, null, fromPhoto = gallery)
        if (placeKind != null) repo.setPlaceKind(itemId, placeKind)
        gallery?.let { repo.addNewItemPhoto(w.ctx, itemId, findId, it) }
        return itemId to findId
    }

    /** Hold a tile, Collect (QuickCollect.kt:104 gotIt) with the ViewModel's double-tap guard (MainViewModel.kt:243). */
    private var lastTap: Pair<String, Long>? = null
    suspend fun quickCollect(id: String, tapAt: Long): List<String> {
        if (MainViewModel.isRepeatTap(lastTap, id, tapAt)) return emptyList()
        lastTap = id to tapAt
        return collectTap(id)
    }

    /** Add photos: one photo as the review builds it, then picked onto [id] in its sheet (AddPhotosScreen.kt:671). */
    suspend fun addPhotoRow(k: K, uri: android.net.Uri, id: String?, customName: String? = null, text: String = ""): AddPhotos.P {
        val photo = repo.readShared(uri).copy(uri = uri.toString())
        val known = PhotoSuggest.known(dao.allItems())
        val base = AddPhotos.build(photo, text, k.look == Look.SCREENSHOT, null, known,
            stamp = k.look == Look.STAMP_ON_PAPER || k.look == Look.GOSHUIN_PAGE, cover = k.look == Look.COVER, card = k.look == Look.CARD)
            .let { AddPhotos.withLook(it, k.look == Look.COVER, if (k.look == Look.CARD) "preview" else null, k.look == Look.STAMP_ON_PAPER) }
        if (id == null) {
            val c = AddPhotos.Cand(null, customName ?: "新しい場所", null, AddPhotos.Why.CUSTOM)
            return base.copy(cands = listOf(c), pick = 0, problem = null)
        }
        val i = item(id)
        val c = AddPhotos.Cand(id, i.nameJa, i.nameRomaji, AddPhotos.Why.PICKED)
        return base.copy(cands = listOf(c) + base.cands.filter { it.itemId != id }, pick = 0, problem = null,
            kind = AddPhotos.kindFor(i.type, base.kind, false, base.screenshot))
    }

    /** Add photos, Add (MainViewModel.kt:871 commitAddPhotos): the plan's New and Adds photos rows, each photo by addOldPhoto. */
    suspend fun addPhotosCommit(ps: List<AddPhotos.P>): List<AddPhotos.Row> {
        val ids = ps.flatMap { p -> p.cands.mapNotNull { it.itemId } }.toSet()
        val before = ids.mapNotNull { id -> repo.addPhotosBefore(id, null)?.let { id to it } }.toMap()
        val types = dao.allItems().associate { it.id to it.type }
        // Which photos are in Meguri already (MainViewModel.kt:731)
        val inMeguri = repo.alreadyAdded(ps.map { android.net.Uri.parse(it.uri) })
        val marked = ps.map { p -> val (on, _) = AddPhotos.lookCounts(p, inMeguri.already[p.uri], PhotoSuggest.known(dao.allItems())); p.copy(already = on) }
        val rows = AddPhotos.plan(marked, before, typeOf = types::get)
        for (row in rows) {
            if (!AddPhotos.adds(row)) continue
            val c = row.first.chosen ?: continue
            val itemId = c.itemId ?: repo.addItem(ItemType.PLACE, c.nameJa, null, place = null).also { id -> row.first.placeKind?.let { repo.setPlaceKind(id, it) } }
            for (s in row.group.shots) repo.addOldPhoto(itemId, android.net.Uri.parse(s.uri), s.date, s.kind, tag = "AddPhotos", timed = AddPhotos.timed(s))
        }
        return rows
    }

    /** Photos shared into Meguri, then Add onto one item (MainViewModel.kt:895 addShared, kind by sharedKind). */
    suspend fun share(id: String, uris: List<android.net.Uri>): Int {
        val ps = uris.map { repo.readShared(it) }
        val placed = ps.filter { it.hasPlace }
        val centre = if (placed.isEmpty()) null else placed.map { it.lat!! }.average() to placed.map { it.lng!! }.average()
        return repo.addShared(id, ps, centre, MainViewModel.sharedKind(item(id).type, PhotoKind.OTHER), mates = repo.placeMates())
    }

    // ---- Looking at the result ----

    data class Snap(val items: Map<String, Item>, val finds: List<Acquisition>, val photos: List<Photo>, val types: List<CollectionType>)

    suspend fun snap() = Snap(dao.allItems().associateBy { it.id }, dao.allFinds(), dao.allPhotos(), dao.allCollectionTypes())

    /** What changed, in words, for the report's "got" column. */
    suspend fun describe(a: Snap, b: Snap): String {
        val parts = mutableListOf<String>()
        val newItems = b.items.keys - a.items.keys
        newItems.forEach { parts += "new item ${b.items[it]!!.nameJa} (${b.items[it]!!.type.name.lowercase()})" }
        (a.items.keys - b.items.keys).forEach { parts += "item gone: ${a.items[it]!!.nameJa}" }
        a.items.values.forEach { i -> b.items[i.id]?.let { j -> if (j.type != i.type) parts += "${i.nameJa} changed kind ${i.type} to ${j.type}" } }
        val aF = a.finds.associateBy { it.id }; val bF = b.finds.associateBy { it.id }
        (bF.keys - aF.keys).forEach { f -> val x = bF[f]!!; parts += "find on ${name(x.itemId)} at ${day(x.acquiredAt)}${if (x.via == Via.BULK) " (day only)" else ""}" }
        (aF.keys - bF.keys).forEach { f -> parts += "find gone from ${name(aF[f]!!.itemId)}" }
        aF.values.forEach { f -> bF[f.id]?.let { g -> if (g.itemId != f.itemId) parts += "find moved to ${name(g.itemId)}"; if (g.acquiredAt != f.acquiredAt) parts += "find date ${day(f.acquiredAt)} to ${day(g.acquiredAt)}" } }
        val aP = a.photos.associateBy { it.id }
        b.photos.filter { it.id !in aP }.forEach { p -> parts += "photo ${p.role} on ${bF[p.acquisitionId]?.let { name(it.itemId) } ?: "?"}" }
        a.photos.filter { p -> b.photos.none { it.id == p.id } }.forEach { parts += "photo gone (${it.role})" }
        b.items.values.forEach { j -> val i = a.items[j.id]; if (j.coverPhotoId != null && j.coverPhotoId != i?.coverPhotoId) parts += "${j.nameJa} picture: ${b.photos.firstOrNull { it.id == j.coverPhotoId }?.role}" }
        return parts.joinToString("; ").ifEmpty { "nothing changed" }
    }

    /** The counts every screen works from agree: rows, the database, My book's kinds and the places on Nearby. */
    suspend fun checkCounts() {
        val rows = dao.observeItemRows().first()
        // A cover find (quantity 0, CoverFind) collects nothing: rows count the finds that collect
        for (r in rows) check(r.findCount == dao.collectingFindCount(r.item.id)) { "count: ${r.item.nameJa} row says ${r.findCount} finds, database ${dao.collectingFindCount(r.item.id)}" }
        val created = dao.allCollectionTypes().associate { it.id to it.createdAt }
        val kinds = BookKinds.kinds(rows, { emptySet() }, { created[it] ?: Long.MAX_VALUE })
        for (k in kinds) {
            val of = BookKinds.rowsOf(k.key, rows).filter { !it.noneHere }
            check(k.collected == of.count { it.collected }) { "count: My book ${k.key} says ${k.collected}, items say ${of.count { it.collected }}" }
        }
        val places = Places.group(rows)
        val inPlaces = places.flatMap { p -> p.things.map { it.item.id } }
        check(inPlaces.size == inPlaces.toSet().size) { "count: an item is in two places on Nearby" }
        check(places.sumOf { it.collected } == rows.count { it.collected }) { "count: places say ${places.sumOf { it.collected }} collected, items ${rows.count { it.collected }}" }
        // Every photo is on a find, and every find on an item
        val finds = dao.allFinds().associateBy { it.id }
        for (p in dao.allPhotos()) check(p.acquisitionId in finds) { "photo ${p.id} on no find" }
        // A card's picture is the card, never its cover photo (the tiles' circles)
        for (i in dao.allItems()) if (i.type == ItemType.MANHOLE_CARD && i.coverPhotoId != null)
            knownIf(dao.photo(i.coverPhotoId)?.role != PhotoKind.MANHOLE) { "${i.nameJa}: its cover photo became the card's picture" }
    }

    /** No item has the same picture twice (by its file name), and no two finds of one item in the same minute. */
    suspend fun checkDuplicates(allowSameMinute: Boolean = false) {
        val finds = dao.allFinds()
        val byFind = finds.associateBy { it.id }
        val photos = dao.allPhotos().groupBy { byFind[it.acquisitionId]?.itemId }
        for ((id, ps) in photos) {
            val dupes = ps.groupBy { it.displayName }.filter { it.key != null && it.value.size > 1 }
            check(dupes.isEmpty()) { "duplicate: ${name(id ?: "?")} has ${dupes.keys.first()} ${dupes.values.first().size} times" }
            val sameFile = ps.filter { !it.missing }.groupBy { it.sizeBytes to it.displayName?.removePrefix("copy-") }.filter { it.key.first != null && it.value.size > 1 }
            check(dupes.isNotEmpty() || sameFile.isEmpty()) { "duplicate: ${name(id ?: "?")} has one picture ${sameFile.values.first().size} times (copies)" }
        }
        if (!allowSameMinute) for ((id, fs) in finds.groupBy { it.itemId }) {
            val same = fs.groupBy { (it.acquiredAt ?: 0) / 60_000 }.filter { it.value.size > 1 }
            check(same.isEmpty()) { "duplicate: ${name(id)} has ${same.values.first().size} finds at ${day(same.values.first().first().acquiredAt)}" }
        }
    }

    /**
     * The promises after one action: [collect] gained [newFinds] finds and no other item gained or lost any (new items
     * apart); kinds unchanged; the photo named [photo] is on [photoOn] with [role] (or not under [never]); counts agree.
     */
    suspend fun expect(
        before: Snap, collect: String?, newFinds: Int, photo: String? = null, photoOn: String? = null, role: String? = null,
        never: Set<String> = emptySet(), findAt: Long? = null, dayOnly: Boolean = false, findNear: Long? = null,
        coverKnown: Boolean = false, collectsQuestion: Boolean = false,
    ) {
        val after = snap()
        got += describe(before, after)
        for ((id, i) in before.items) {
            val j = after.items[id]
            if (j == null) { fail("${i.nameJa} was deleted"); continue }
            check(j.type == i.type) { "${i.nameJa} changed kind from ${i.type} to ${j.type}" }
            check(j.customTypeId == i.customTypeId) { "${i.nameJa} moved category" }
            // Finds that collect: a cover find (quantity 0, CoverFind) is no find of the card
            val n0 = before.finds.count { it.itemId == id && CoverFind.counts(it) }
            val n1 = after.finds.count { it.itemId == id && CoverFind.counts(it) }
            val want = if (id == collect) n0 + newFinds else n0
            if (n1 != want) {
                val msg = "${name(id)}: ${n1 - n0} new finds, expected ${want - n0}"
                when {
                    coverKnown && id == collect -> knownIf(false) { "$msg (a cover photo collected the card)" }
                    collectsQuestion && id == collect -> ask(false) { "$msg (should this photo by itself collect it?)" }
                    else -> fail(msg)
                }
            }
        }
        // Earlier finds keep their item and date
        val bF = after.finds.associateBy { it.id }
        for (f in before.finds) {
            val g = bF[f.id] ?: continue
            check(g.itemId == f.itemId) { "an earlier find moved from ${name(f.itemId)} to ${name(g.itemId)}" }
            check(g.acquiredAt == f.acquiredAt) { "an earlier find of ${name(f.itemId)} changed date ${day(f.acquiredAt)} to ${day(g.acquiredAt)}" }
        }
        val newF = after.finds.filter { f -> before.finds.none { it.id == f.id } && f.itemId == collect }
        if (findAt != null) for (f in newF) check(f.acquiredAt == findAt || (dayOnly && sameDay(f.acquiredAt, findAt))) { "find dated ${day(f.acquiredAt)}, expected ${day(findAt)}" }
        if (findNear != null) for (f in newF) check(f.acquiredAt != null && kotlin.math.abs(f.acquiredAt - findNear) < 5 * 60_000) { "find dated ${day(f.acquiredAt)}, expected about ${day(findNear)}" }
        if (dayOnly) for (f in newF) check(f.via == Via.BULK) { "find has a time; expected the day only" }
        if (photo != null) {
            val p = after.photos.firstOrNull { it.displayName == photo }
            if (p == null) fail("photo $photo was not added")
            else {
                val on = bF[p.acquisitionId]?.itemId
                if (photoOn != null) check(on == photoOn) { "photo landed on ${name(on ?: "?")}, expected ${name(photoOn)}" }
                val tType = on?.let { after.items[it]?.type }
                if (role != null && p.role != role) {
                    val msg = "photo filed as ${p.role}, expected $role"
                    if (swap(role, p.role)) knownIf(false) { msg } else fail(msg)
                }
                if (p.role in never && (role == null || p.role == role)) knownIf(false) { "photo filed as ${p.role}: a ${tType?.name?.lowercase()} photo swapped kind" }
            }
        }
        checkCounts()
        checkDuplicates()
    }

    /** Stamp and Ekitag, cover and card: the swaps being fixed on kind_swaps. */
    private fun swap(a: String, b: String) = setOf(a, b) == setOf(PhotoKind.STAMP, PhotoKind.EKITAG) || setOf(a, b) == setOf(PhotoKind.STAMP, PhotoKind.MANHOLE)

    /** Undo on the "Collected · Undo" bar for each find the route offered (MainViewModel.kt:412 undo), then all as it was. */
    suspend fun undoAndCompare(before: Snap, handles: List<String>, bulk: Boolean = false, ownItemStays: Boolean = false) {
        if (handles.isEmpty()) { got += "no Undo offered"; return }
        if (bulk) repo.removeFinds(handles) else handles.forEach { repo.undoFind(it) }
        w.settle()
        val after = snap()
        val diff = describe(before, after)
        got += "after Undo: $diff"
        val items = { s: Snap -> s.items.values.map { it.copy(updatedAt = 0) }.sortedBy { it.id } }
        val left = after.items.values.filter { it.id !in before.items }
        val onlyOwnLeft = left.isNotEmpty() && left.all { it.origin == Origin.USER && after.finds.none { f -> f.itemId == it.id } } &&
            items(before) == items(after.copy(items = after.items - left.map { it.id }.toSet()))
        if (ownItemStays && onlyOwnLeft) ask(false) { "Undo leaves the new item ${left.joinToString { it.nameJa }}, not collected (as docs/APP_GUIDE.md:1380 says for an item of your own)" }
        else check(items(before) == items(after)) { "Undo left items changed: $diff" }
        check(before.finds.map { it.id }.toSet() == after.finds.map { it.id }.toSet()) { "Undo left finds changed: $diff" }
        check(before.photos.map { it.id }.toSet() == after.photos.map { it.id }.toSet()) { "Undo left photos changed: $diff" }
        checkCounts()
    }
}

// ---- The cases ----

object Matrix {
    private val stationTargets = listOf("yuzawa", "yuzawaTag", "tokaJR", "tokaHK", "tokaTagJR", "tokaTagHK", "matsudai")
    private val allKeys = stationTargets + listOf("card", "dam", "roadside", "shrine", "museum", "spot", "ferry", "pin")

    val cases: List<Case> by lazy { build() }
    val byId: Map<String, Case> by lazy { cases.associateBy { it.id } }

    private fun build(): List<Case> {
        val out = mutableListOf<Case>()
        fun add(route: String, name: String, expected: String, body: suspend Ctx.() -> Unit) { out += Case(route, name, expected, body) }

        // ---- Collect without a photo: item page Collect, hold fan, station tile, picked day, bulk ----
        for (key in allKeys) for (state in listOf("not collected", "already collected", "collected then removed")) {
            suspend fun Ctx.setUp(): String { val id = fx[key]; if (state == "already collected") collectBefore(id) else if (state == "collected then removed") collectThenRemove(id); return id }
            add("Item page Collect", "$key, $state", "One find on it, now; nothing else; Undo puts it back") {
                val id = setUp(); val b = snap()
                val h = collectTap(id); w.settle()
                expect(b, id, 1, findNear = System.currentTimeMillis())
                undoAndCompare(b, h)
            }
            add("Hold fan Collect", "$key, $state", "One find on it, now; Undo puts it back") {
                val id = setUp(); val b = snap()
                val h = quickCollect(id, 1_000_000); w.settle()
                expect(b, id, 1, findNear = System.currentTimeMillis())
                undoAndCompare(b, h)
            }
            add("Collected on a picked day", "$key, $state", if (state == "already collected") "Something happens: a find on that day, or a message" else "One find on that day (day only); Undo puts it back") {
                val id = setUp(); val b = snap()
                val h = collectOn(id, noon(5)); w.settle()
                if (state == "already collected") {
                    got += describe(b, snap())
                    ask(h.isNotEmpty()) { "Collected on 5 days ago for something already collected: nothing happens and no message (markOn skips it)" }
                    checkCounts()
                } else {
                    expect(b, id, 1, findAt = noon(5), dayOnly = true)
                    undoAndCompare(b, h)
                }
            }
            add("Bulk add (with a date)", "$key, $state", if (state == "already collected") "Left as it is (bulk skips what you have)" else "One find on that day; Undo takes back exactly those") {
                val id = setUp(); val b = snap()
                val h = bulk(listOf(id), noon(7)); w.settle()
                expect(b, id, if (state == "already collected") 0 else 1, findAt = noon(7), dayOnly = true)
                if (h.isNotEmpty()) undoAndCompare(b, h, bulk = true)
            }
        }
        for (key in stationTargets) add("Station tile collect", key, "Only that tile's thing is collected, not the other operator's or the tag") {
            val id = fx[key]; val b = snap()
            val h = collectTap(id); w.settle()
            expect(b, id, 1)
            undoAndCompare(b, h)
        }
        add("Bulk add (with a date)", "every place at once, some collected", "Each one not collected gets one find on that day; collected ones left") {
            val ids = allKeys.map { fx[it] }
            collectBefore(fx["yuzawa"]); collectBefore(fx["card"])
            val b = snap()
            val h = bulk(ids + ids, noon(7)); w.settle()
            got += describe(b, snap())
            check(h.size == ids.size - 2) { "made ${h.size} finds for ${ids.size - 2} things not collected (the list had each twice)" }
            checkCounts(); checkDuplicates()
            undoAndCompare(b, h, bulk = true)
        }

        // ---- Photo routes: every kind onto every target ----
        for (k in K.values()) for (t in T.values()) {
            val photoAt = { c: Ctx -> c.at(2, 10, 5) }
            add("Item page Add photo (gallery)", "${k.label} -> ${t.label}", expectPhoto(k, t)) {
                val id = prepare(k, t); val b = snap()
                val uri = w.photo(k.look, photoAt(this))
                val h = choosePhoto(id, k.asked, uri); w.settle()
                photoCase(k, t, id, b, uri, h, photoAt(this))
            }
            add("Item page Take photo (camera)", "${k.label} -> ${t.label}", expectPhoto(k, t, camera = true)) {
                val id = prepare(k, t); val b = snap()
                val now = System.currentTimeMillis()
                val (h, uri) = takePhoto(id, k.asked, k.look, now); w.settle()
                photoCase(k, t, id, b, uri, h, now, camera = true)
            }
            add("Add photos (picked in the sheet)", "${k.label} -> ${t.label}", expectPhoto(k, t, addPhotos = true)) {
                val id = prepare(k, t); val b = snap()
                val uri = w.photo(k.look, photoAt(this))
                addPhotosCommit(listOf(addPhotoRow(k, uri, id))); w.settle()
                photoCase(k, t, id, b, uri, emptyList(), photoAt(this), addPhotos = true)
            }
            add("Share into Meguri", "${k.label} -> ${t.label}", "Photo on it, filed to sort later (or by its look); one find at the photo's time when not collected") {
                val id = prepare(k, t); val b = snap()
                val uri = w.photo(k.look, photoAt(this))
                share(id, listOf(uri)); w.settle()
                val collected = b.finds.any { it.itemId == id }
                val n = MatrixGallery.entries[uri.lastPathSegment]!!.name
                if (k == K.EKITAG && item(id).type == ItemType.EKI_STAMP) {
                    // A screenshot shared to a station stamp goes on the station's Ekitag (KindRoute, CollectionRepository.addShared)
                    got += describe(b, snap())
                    val p = dao.allPhotos().firstOrNull { it.displayName == n }
                    val onItem = p?.let { pp -> dao.find(pp.acquisitionId)?.itemId }?.let { dao.item(it) }
                    check(onItem?.type == ItemType.EKITAG && onItem.nameJa == item(id).nameJa) { "shared screenshot landed on ${onItem?.nameJa} (${onItem?.type})" }
                    check(p?.role == PhotoKind.EKITAG) { "shared screenshot filed as ${p?.role}" }
                    check(b.finds.count { it.itemId == id } == dao.findCount(id)) { "the stamp gained or lost a find" }
                    checkCounts(); checkDuplicates()
                    return@add
                }
                val coverOnCard = k == K.MANHOLE_COVER && item(id).type == ItemType.MANHOLE_CARD
                expect(b, id, if (collected) 0 else if (coverOnCard) 0 else 1, photo = n, photoOn = id, never = k.never(item(id).type),
                    coverKnown = coverOnCard, collectsQuestion = k.collects == null)
            }
        }
        // Notebook stamps: a stamp off a notebook page, with a day or none
        for (key in listOf("yuzawa", "tokaJR", "matsudai", "roadside", "shrine", "museum", "ferry", "card")) for (state in listOf("not collected", "already collected")) for (dated in listOf(true, false)) {
            add("Notebook page stamp", "$key, $state, ${if (dated) "day given" else "no day"}",
                if (state == "already collected") (if (dated) "Already collected on another day: a find of its own on the day given (docs/APP_GUIDE.md, Finds and their time)" else "Already collected: the photo joins its latest find") else "One find on the day given, else today, day only") {
                val id = fx[key]; if (state == "already collected") collectBefore(id)
                val b = snap()
                val uri = w.photo(Look.STAMP_ON_PAPER, null)
                repo.addNotebookStamp(id, uri, if (dated) noon(20) else null); w.settle()
                val n = MatrixGallery.entries[uri.lastPathSegment]!!.name
                if (state == "already collected") expect(b, id, if (dated) 1 else 0, photo = n, photoOn = id, findAt = if (dated) noon(20) else null, dayOnly = dated)
                else expect(b, id, 1, photo = n, photoOn = id, findAt = if (dated) noon(20) else noon(0), dayOnly = true)
            }
        }

        // ---- Scan ----
        for (k in listOf(K.MANHOLE_CARD, K.DAM_CARD)) for (state in listOf("not collected", "already collected", "collected then removed")) {
            add("Scan", "${k.label}, $state", "Card collected now with the scan as its card photo (or joins the find); Undo when it collected") {
                val id = fx[k.own]; if (state == "already collected") collectBefore(id) else if (state == "collected then removed") collectThenRemove(id)
                val b = snap(); val wasCollected = state == "already collected"
                // The scanner's picture is new, with no date or position in it (docs/APP_GUIDE.md:361)
                val uri = w.photo(Look.CARD, null)
                val h = scan(id, PhotoKind.STAMP, uri); w.settle()
                val n = MatrixGallery.entries[uri.lastPathSegment]!!.name
                expect(b, id, if (wasCollected) 0 else 1, photo = n, photoOn = id, role = PhotoKind.STAMP, never = k.never(item(id).type))
                if (!wasCollected) undoAndCompare(b, h)
            }
        }
        for (state in listOf("not collected", "already collected")) add("Scan", "cover photo onto a card nearby, $state", "Photo on the card as its cover; does not collect the card") {
            val id = fx["card"]; if (state == "already collected") collectBefore(id)
            val b = snap()
            val uri = w.photo(Look.COVER, null)
            scanCoverNear(id, uri); w.settle()
            val n = MatrixGallery.entries[uri.lastPathSegment]!!.name
            expect(b, id, 0, photo = n, photoOn = id, role = PhotoKind.MANHOLE, never = K.MANHOLE_COVER.never(ItemType.MANHOLE_CARD), coverKnown = true)
        }

        // ---- New item ----
        val newTypes = listOf(ItemType.EKI_STAMP, ItemType.EKITAG, ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.GOSHUIN, ItemType.ROADSIDE_STATION, ItemType.MUSEUM_STAMP, ItemType.PLACE)
        for (type in newTypes + listOf(ItemType.CUSTOM)) for (photo in listOf(false, true)) {
            add("New item", "${type.name.lowercase()}${if (photo) ", with a gallery photo" else ""}", "One new item of that kind with one find; nothing else; Undo takes the find and the item") {
                val b = snap()
                val uri = if (photo) w.photo(Look.STAMP_ON_PAPER, at(1, 15)) else null
                val (itemId, findId) = newItem(type, "新しい${type.name}", if (type == ItemType.CUSTOM) fx.ferryType else null, uri); w.settle()
                val after = snap()
                got += describe(b, after)
                check(after.items[itemId]?.type == type) { "new item has kind ${after.items[itemId]?.type}" }
                check(after.finds.count { it.itemId == itemId } == 1) { "new item has ${after.finds.count { it.itemId == itemId }} finds" }
                if (photo) check(after.finds.first { it.id == findId }.acquiredAt == at(1, 15)) { "find not dated when the photo was taken" }
                if (photo) check(after.photos.any { it.acquisitionId == findId }) { "gallery photo not on the new find" }
                check(after.finds.size == b.finds.size + 1) { "${after.finds.size - b.finds.size} finds made" }
                checkCounts(); checkDuplicates()
                undoAndCompare(b, listOf(findId), ownItemStays = true)
            }
        }
        add("New item", "a name already in the catalogue (越後湯沢駅 as a station stamp)", "Says it exists, or adds to the catalogue's item; no second Echigo-Yuzawa") {
            val b = snap()
            val (itemId, _) = newItem(ItemType.EKI_STAMP, "越後湯沢駅"); w.settle()
            got += describe(b, snap())
            ask(itemId == fx["yuzawa"]) { "a second Echigo-Yuzawa station stamp was made beside the catalogue's" }
            checkCounts()
        }
        add("New item", "a blank name", "Refused") {
            val b = snap()
            val r = runCatching { newItem(ItemType.GOSHUIN, "   ") }
            got += describe(b, snap())
            ask(r.isFailure || r.getOrNull()?.let { dao.item(it.first)?.nameJa?.isNotBlank() } == true) { "an item with an empty name was saved (the screen should stop it; the database does not)" }
        }
        add("New item", "a Spot with a place kind (shrine)", "A Spot with kind SHRINE and one find") {
            val b = snap()
            val (itemId, _) = newItem(ItemType.PLACE, "新しい神社", placeKind = "SHRINE"); w.settle()
            got += describe(b, snap())
            check(item(itemId).placeKind == "SHRINE") { "place kind ${item(itemId).placeKind}" }
            checkCounts()
        }

        add("Counts", "My book kind page with two categories of your own", "Each category has its own tile and count") {
            collectTap(fx["ferry"]); w.settle()
            val rows = dao.observeItemRows().first()
            // The kind page and the category page look their kind up like this (BookKinds.kt:254 and :359)
            val kinds = BookKinds.kinds(rows, { emptySet() })
            got += kinds.filter { it.type == ItemType.CUSTOM }.joinToString { "${it.key.take(15)}: ${it.collected} of ${it.total}" }
            check(kinds.firstOrNull { it.key == "custom:${fx.ferryType}" }?.collected == 1) { "the Ferry stamps page finds ${kinds.firstOrNull { it.key == "custom:${fx.ferryType}" }?.let { "${it.collected} of ${it.total}" } ?: "no such kind"}: with the default order every category of your own is one key (BookKinds.kinds sorts them with compareBy { 0L })" }
            check(kinds.firstOrNull { it.key == "custom:${fx.pinType}" } != null) { "the Pins page finds no such kind" }
        }

        // ---- Add photos: read off the photo ----
        readCases(out)

        // ---- Sequences ----
        sequences(out)

        // ---- Backups and imports ----
        backupCases(out)
        return out
    }

    private fun expectPhoto(k: K, t: T, camera: Boolean = false, addPhotos: Boolean = false): String {
        val coll = when {
            t == T.ALREADY && camera -> "a new visit now (collected two days ago)"
            t == T.ALREADY -> "joins its find (same visit)"
            k.collects == false -> "does not collect it"
            k.collects == null -> "collects it? (ask)"
            else -> "one find at the photo's time"
        }
        val role = if (t == T.OWN || t == T.ALREADY || t == T.REMOVED) "filed as ${k.role}" else "never a swapped kind"
        val undo = if (!addPhotos && t != T.ALREADY) "; Undo puts it back" else ""
        return "Photo on the thing picked, $role; $coll$undo"
    }

    /** The checks for one photo added by a route. */
    private suspend fun Ctx.photoCase(k: K, t: T, id: String, b: Ctx.Snap, uri: android.net.Uri, h: List<String>, taken: Long, camera: Boolean = false, addPhotos: Boolean = false) {
        val n = MatrixGallery.entries[uri.lastPathSegment]!!.name
        val type = item(id).type
        val station = type == ItemType.EKI_STAMP || type == ItemType.EKITAG
        val collected = b.finds.any { it.itemId == id }
        // An Ekitag chosen at a station goes on the station's tag, or a new tag of its own (PlaceScreen.kt:205)
        // Add photos too (KindRoute, the kind-swap fix): an Ekitag picked for a station stamp goes on the station's Ekitag
        if (k == K.EKITAG && station && !camera) {
            val after = snap()
            got += describe(b, after)
            val p = after.photos.firstOrNull { it.displayName == n }
            val on = p?.let { pp -> after.finds.first { it.id == pp.acquisitionId }.itemId }
            val onItem = on?.let { after.items[it] }
            check(onItem?.type == ItemType.EKITAG) { "Ekitag screenshot landed on ${onItem?.type}" }
            check(p?.role == PhotoKind.EKITAG) { "screenshot filed as ${p?.role}" }
            check(onItem?.nameJa == item(id).nameJa) { "Ekitag landed on another station: ${onItem?.nameJa}" }
            val newTag = after.items.keys - b.items.keys
            if (t == T.NO_TAG_STATION) check(newTag.size == 1) { "no own tag made at a station without one" }
            else check(newTag.isEmpty()) { "a new own tag was made where the station has one: ${newTag.map { after.items[it]!!.nameJa }}" }
            // Other things here untouched
            for ((iid, _) in b.items) if (iid != on) check(after.finds.count { it.itemId == iid } == b.finds.count { it.itemId == iid }) { "${name(iid)} gained or lost a find" }
            checkCounts(); checkDuplicates()
            if (h.isNotEmpty()) undoAndCompare(b, h, ownItemStays = true)
            return
        }
        // An item of your own has one square for the thing itself (Stamp) and Other: either is right for a pin's photo
        val role = if (k == K.CUSTOM) null
            else if (t == T.OWN || t == T.ALREADY || t == T.REMOVED) k.role
            else if (k.look == Look.SCREENSHOT && station) PhotoKind.EKITAG
            else if (k == K.PLACE_PHOTO) PhotoKind.PLACE else null
        val coverOnCard = k == K.MANHOLE_COVER && type == ItemType.MANHOLE_CARD
        // The camera on something collected two days ago is a new visit now (FindChoice.joins: another day)
        val newVisit = collected && camera
        val want = when {
            newVisit -> 1
            collected -> 0
            coverOnCard -> 0
            else -> 1
        }
        val plainAsStamp = addPhotos && k.look == Look.PLACE && type != ItemType.PLACE && t != T.OWN
        expect(b, id, want, photo = n, photoOn = id, role = if (plainAsStamp) null else role, never = if (plainAsStamp) k.never(type) - PhotoKind.STAMP else k.never(type),
            findAt = if (!collected && !camera && k.collects != false) taken else null,
            findNear = if ((!collected || newVisit) && camera) taken else null,
            coverKnown = coverOnCard, collectsQuestion = k.collects == null)
        if (plainAsStamp) {
            val r = dao.allPhotos().firstOrNull { it.displayName == n }?.role
            ask(r != PhotoKind.STAMP) { "a plain photo picked onto ${name(id)} goes in as its stamp: Add photos files a photo in the thing's own square (AddPhotos.kt:418, owner's Kurosu Ten rule); the sheet can change it" }
        }
        if (h.isNotEmpty()) undoAndCompare(b, h, ownItemStays = true)
    }

    /** Add photos reading the text off each photo (the read given as the phone's reader gives it). */
    private fun readCases(out: MutableList<Case>) {
        fun tag(name: String, company: String?, day: String) = listOfNotNull("12:41", "エリアで探す", company, name, "10P", "獲得！", name, "スタンプ獲得！", day, "×").joinToString("\n")
        data class R(val name: String, val text: (Ctx) -> String, val look: Look, val k: K, val expectId: String?, val section: AddPhotos.Section, val note: String)
        val reads = listOf(
            R("Ekitag screen, Echigo-Yuzawa (one operator)", { c -> tag("越後湯沢駅", "JR東日本", c.tagDay()) }, Look.SCREENSHOT, K.EKITAG, "yuzawaTag", AddPhotos.Section.READY, "Ready, on Echigo-Yuzawa's Ekitag"),
            R("Ekitag screen, Tokamachi, JR named", { c -> tag("十日町駅", "JR東日本", c.tagDay()) }, Look.SCREENSHOT, K.EKITAG, "tokaTagJR", AddPhotos.Section.READY, "Ready, on Tokamachi's JR Ekitag"),
            R("Ekitag screen, Tokamachi, no company", { c -> tag("十日町駅", null, c.tagDay()) }, Look.SCREENSHOT, K.EKITAG, "tokaTagJR", AddPhotos.Section.READY, "Ready on JR's tag (Ekitag is JR East's) or asks which company"),
            R("Ekitag screen, Matsudai (no Ekitag there)", { c -> tag("まつだい駅", null, c.tagDay()) }, Look.SCREENSHOT, K.EKITAG, null, AddPhotos.Section.CHECK, "Needs you: no Ekitag at Matsudai; never on the station stamp"),
            R("Ekitag screen, a station not on the phone", { c -> tag("稚内駅", "JR北海道", c.tagDay()) }, Look.SCREENSHOT, K.EKITAG, null, AddPhotos.Section.CHECK, "Needs you: not on the phone; never another station"),
            R("stamp photo reading 越後湯沢駅", { "越後湯沢駅\nJR東日本" }, Look.STAMP_ON_PAPER, K.STATION_STAMP, "yuzawa", AddPhotos.Section.READY, "Ready, on Echigo-Yuzawa's stamp, filed as stamp"),
            R("stamp photo reading 十日町駅 (two companies)", { "十日町駅" }, Look.STAMP_ON_PAPER, K.STATION_STAMP, null, AddPhotos.Section.CHECK, "Needs you: which company's stamp"),
            R("stamp photo reading まつだい駅", { "まつだい駅\nほくほく線" }, Look.STAMP_ON_PAPER, K.STATION_STAMP, "matsudai", AddPhotos.Section.READY, "Ready, on Matsudai's stamp"),
            R("stamp photo reading the roadside station", { "道の駅\nクロステン十日町" }, Look.STAMP_ON_PAPER, K.ROADSIDE_STAMP, "roadside", AddPhotos.Section.READY, "Ready, on the roadside station, a stamp"),
            R("stamp photo reading the museum", { "十日町市博物館\n記念スタンプ" }, Look.STAMP_ON_PAPER, K.MUSEUM_STAMP, "museum", AddPhotos.Section.READY, "Ready, on the museum stamp"),
            R("goshuin page reading the shrine", { "奉拝\n諏訪神社\n令和八年十二月" }, Look.GOSHUIN_PAGE, K.GOSHUIN, "shrine", AddPhotos.Section.READY, "Ready, on Suwa Shrine's goshuin"),
            R("manhole card reading its code", { "十日町市\n15-210-A001\nマンホールカード" }, Look.CARD, K.MANHOLE_CARD, "card", AddPhotos.Section.READY, "Ready, on the card, filed as the card"),
            R("cover photo with no text", { "" }, Look.COVER, K.MANHOLE_COVER, null, AddPhotos.Section.CHECK, "Needs you (or near the card by position); never collects the card by itself"),
            R("a photo with no text", { "" }, Look.PLACE, K.PLACE_PHOTO, null, AddPhotos.Section.CHECK, "Needs you; nothing added"),
        )
        for (r in reads) out += Case("Add photos (read off the photo)", r.name, r.note) {
            val b = snap()
            val uri = w.photo(r.look, at(2, 10, 5))
            val photo = repo.readShared(uri).copy(uri = uri.toString())
            val text = r.text(this)
            val known = PhotoSuggest.known(dao.allItems())
            val read = PhotoSuggest.Read(text, r.look == Look.SCREENSHOT, cover = r.look == Look.COVER, preview = if (r.look == Look.CARD) "preview" else null, stamp = r.look == Look.STAMP_ON_PAPER)
            val s = PhotoSuggest.suggestAll(listOf(read), known).single()
            val p = AddPhotos.build(photo, text, read.screenshot, s, known, stamp = read.stamp, cover = read.cover, card = read.preview != null)
                .let { AddPhotos.withLook(it, read.cover, read.preview, read.stamp) }
            val placed = AddPhotos.placeByPosition(listOf(p), AddPhotos.spots(dao.allItems()), emptyList()).single()
            val want = r.expectId?.let { fx[it] }
            got += "read as ${placed.section}, picked ${placed.chosen?.itemId?.let { name(it) } ?: "nothing"}${placed.problem?.let { ", says $it" } ?: ""}, kind ${placed.kind}"
            if (r.name.contains("no company")) {
                check(placed.section != AddPhotos.Section.READY || placed.chosen?.itemId == want) { "picked ${placed.chosen?.itemId?.let { name(it) }}" }
            } else {
                check(placed.section == r.section) { "section ${placed.section}, expected ${r.section}" }
                if (want != null) check(placed.chosen?.itemId == want) { "picked ${placed.chosen?.itemId?.let { name(it) } ?: "nothing"}, expected ${name(want)}" }
            }
            if (r.section == AddPhotos.Section.CHECK && r.expectId == null) check(placed.pick == null || placed.chosen?.itemId == null) { "ticked ${placed.chosen?.itemId?.let { name(it) }} by itself" }
            val pickedType = placed.chosen?.itemId?.let { item(it).type }
            if (r.look == Look.SCREENSHOT) knownIf(placed.kind == PhotoKind.EKITAG) { "screenshot read as kind ${placed.kind}" }
            if (r.look == Look.STAMP_ON_PAPER && pickedType != null) knownIf(placed.kind != PhotoKind.EKITAG) { "stamp photo read as an Ekitag" }
            // Then Add: only what is ticked goes in
            addPhotosCommit(listOf(placed)); w.settle()
            val after = snap()
            got += "Add: " + describe(b, after)
            if (placed.section == AddPhotos.Section.READY && want != null) {
                check(after.finds.count { it.itemId == want } == 1) { "Add did not collect ${name(want)}" }
                val ph = after.photos.firstOrNull { it.displayName == MatrixGallery.entries[uri.lastPathSegment]!!.name }
                check(ph != null && after.finds.first { it.id == ph.acquisitionId }.itemId == want) { "photo not on ${name(want)}" }
                if (ph != null && r.k.role != PhotoKind.OTHER) knownIf(ph.role == r.k.role) { "photo filed as ${ph.role}, expected ${r.k.role}" }
            }
            if (placed.section == AddPhotos.Section.CHECK) check(after.finds.size == b.finds.size && after.photos.size == b.photos.size) { "Add added a photo that still needed you" }
            checkCounts(); checkDuplicates()
        }
    }

    private fun Ctx.tagDay(): String = DateTimeFormatter.ofPattern("yyyy.MM.dd").format(Instant.ofEpochMilli(at(2, 10)).atZone(ZoneId.systemDefault()))

    private fun sequences(out: MutableList<Case>) {
        fun add(route: String, name: String, expected: String, body: suspend Ctx.() -> Unit) { out += Case(route, name, expected, body) }
        val S = "Sequence"
        // Same thing twice
        for (k in listOf(K.STATION_STAMP, K.EKITAG, K.MANHOLE_CARD, K.GOSHUIN, K.FERRY_STAMP)) {
            add(S, "same photo twice, Item page Add photo: ${k.label}", "The second time adds nothing (already there), one find") {
                val id = fx[k.own]; val b = snap()
                val uri = w.photo(k.look, at(2, 10, 5))
                choosePhoto(id, k.asked, uri); w.settle(); choosePhoto(id, k.asked, uri); w.settle()
                got += describe(b, snap())
                val on = if (k == K.EKITAG) fx["yuzawaTag"] else id
                check(dao.findCount(on) == 1) { "${dao.findCount(on)} finds after the same photo twice" }
                checkDuplicates(); checkCounts()
            }
            add(S, "same photo twice, Add photos: ${k.label}", "The second batch shows it as Already added and adds nothing") {
                val id = fx[k.own]; val b = snap()
                val uri = w.photo(k.look, at(2, 10, 5))
                addPhotosCommit(listOf(addPhotoRow(k, uri, id))); w.settle()
                val rows = addPhotosCommit(listOf(addPhotoRow(k, uri, id))); w.settle()
                got += describe(b, snap()) + "; second batch: ${rows.map { it.outcome }}"
                check(rows.all { it.outcome == AddPhotos.Outcome.ALREADY }) { "second batch said ${rows.map { it.outcome }}, expected ALREADY" }
                checkDuplicates(); checkCounts()
            }
            add(S, "two copies of one picture in one Add photos batch: ${k.label}", "One photo added, one find") {
                val id = fx[k.own]; val b = snap()
                // The same picture under two names (a copy in another folder); the screen drops repeat addresses itself
                val uri = w.photo(k.look, at(2, 10, 5))
                val e = MatrixGallery.entries[uri.lastPathSegment]!!
                MatrixGallery.entries["copy"] = e.copy(name = "copy-" + e.name)
                val copy = MatrixGallery.uri("copy")
                val ps = listOf(addPhotoRow(k, uri, id), addPhotoRow(k, copy, id))
                // Copies of one picture in the batch count as one (MainViewModel.kt startAddPhotos: looks, then placeByPosition)
                val looks = repo.alreadyAdded(listOf(uri, copy)).looks
                addPhotosCommit(AddPhotos.placeByPosition(ps.map { it.copy(look = looks[it.uri]) }, AddPhotos.spots(dao.allItems()), emptyList())); w.settle()
                got += describe(b, snap())
                checkDuplicates(); checkCounts()
            }
            add(S, "same photo shared twice: ${k.label}", "The second share adds nothing (already at the place)") {
                val id = fx[k.own]; val b = snap()
                val uri = w.photo(k.look, at(2, 10, 5))
                share(id, listOf(uri)); w.settle(); val n = share(id, listOf(uri)); w.settle()
                got += describe(b, snap()) + "; second share copied $n"
                check(n == 0) { "second share copied $n photos" }
                checkDuplicates(); checkCounts()
            }
        }
        add(S, "Collect twice, 3 s apart (item page)", "One find, or the second asks; not two finds in the same minute") {
            val id = fx["yuzawa"]; val b = snap()
            quickCollect(id, 1_000_000); quickCollect(id, 1_003_000); w.settle()
            got += describe(b, snap())
            ask(dao.findCount(id) == 1) { "two finds of Echigo-Yuzawa a few seconds apart (the double-tap guard is 2 s)" }
            checkCounts()
        }
        add(S, "Collect twice within 1 s (hold fan double tap)", "One find") {
            val id = fx["yuzawa"]; val b = snap()
            quickCollect(id, 1_000_000); quickCollect(id, 1_000_800); w.settle()
            got += describe(b, snap())
            check(dao.findCount(id) == 1) { "${dao.findCount(id)} finds" }
        }
        add(S, "New item twice with the same name", "The second is the same item, or it asks") {
            val b = snap()
            val (a, _) = newItem(ItemType.GOSHUIN, "白山神社"); val (c, _) = newItem(ItemType.GOSHUIN, "白山神社"); w.settle()
            got += describe(b, snap())
            ask(a == c) { "two items called 白山神社 (goshuin)" }
        }
        add(S, "Scan the same card twice", "The second joins the first find, photo not twice") {
            val id = fx["card"]; val b = snap()
            val uri = w.photo(Look.CARD, null)
            scan(id, PhotoKind.STAMP, uri); w.settle(); scan(id, PhotoKind.STAMP, uri); w.settle()
            got += describe(b, snap())
            check(dao.findCount(id) == 1) { "${dao.findCount(id)} finds" }
            checkDuplicates()
        }
        add(S, "Notebook stamp twice, same picture and day", "One find, photo not twice") {
            val id = fx["yuzawa"]; val b = snap()
            val uri = w.photo(Look.STAMP_ON_PAPER, null)
            repo.addNotebookStamp(id, uri, noon(20)); repo.addNotebookStamp(id, uri, noon(20)); w.settle()
            got += describe(b, snap())
            check(dao.findCount(id) == 1) { "${dao.findCount(id)} finds" }
            checkDuplicates()
        }

        // Two kinds at one place, either order
        val pairs = listOf(
            Triple(K.STATION_STAMP, K.EKITAG, "Echigo-Yuzawa"),
            Triple(K.EKITAG, K.STATION_STAMP, "Echigo-Yuzawa"),
            Triple(K.MANHOLE_CARD, K.MANHOLE_COVER, "the card"),
            Triple(K.MANHOLE_COVER, K.MANHOLE_CARD, "the card"),
            Triple(K.GOSHUIN, K.PLACE_PHOTO, "the shrine"),
            Triple(K.ROADSIDE_STAMP, K.PLACE_PHOTO, "the roadside station"),
        )
        for ((a, c, where) in pairs) for (route in listOf("Item page Add photo", "Add photos")) {
            add(S, "$route: ${a.label} then ${c.label} at $where", "Each photo on its own thing under its own label; kinds unchanged; collected as each kind says") {
                val ida = if (a == K.PLACE_PHOTO) fx[c.own] else fx[a.own]
                val idc = if (c == K.PLACE_PHOTO) fx[a.own] else fx[c.own]
                val b = snap()
                val ua = w.photo(a.look, at(2, 10, 5)); val uc = w.photo(c.look, at(2, 10, 8))
                if (route == "Add photos") addPhotosCommit(listOf(addPhotoRow(a, ua, ida), addPhotoRow(c, uc, idc)))
                else { choosePhoto(ida, a.asked, ua); w.settle(); choosePhoto(idc, c.asked, uc) }
                w.settle()
                val after = snap()
                got += describe(b, after)
                for ((k, id, u) in listOf(Triple(a, ida, ua), Triple(c, idc, uc))) {
                    val n = MatrixGallery.entries[u.lastPathSegment]!!.name
                    val p = after.photos.firstOrNull { it.displayName == n }
                    if (p == null) { fail("${k.label} photo not added"); continue }
                    val on = after.finds.first { it.id == p.acquisitionId }.itemId
                    check(on == id) { "${k.label} photo landed on ${name(on)}" }
                    if (p.role != k.role) knownIf(false) { "${k.label} photo filed as ${p.role}" }
                }
                for ((id, i) in b.items) check(after.items[id]?.type == i.type) { "${i.nameJa} changed kind" }
                if (a == K.MANHOLE_COVER || c == K.MANHOLE_COVER) {
                    // The card is collected only by the card photo
                    check(dao.findCount(fx["card"]) == 1) { "card has ${dao.findCount(fx["card"])} finds" }
                }
                checkCounts(); checkDuplicates()
            }
        }
        add(S, "Ekitag then stamp at Tokamachi (two companies), Item page", "Screenshot on a Tokamachi Ekitag, stamp on the JR stamp; Hokuetsu's untouched") {
            val b = snap()
            choosePhoto(fx["tokaJR"], PhotoKind.EKITAG, w.photo(Look.SCREENSHOT, at(2, 10, 5))); w.settle()
            choosePhoto(fx["tokaJR"], PhotoKind.STAMP, w.photo(Look.STAMP_ON_PAPER, at(2, 10, 8))); w.settle()
            got += describe(b, snap())
            check(dao.findCount(fx["tokaHK"]) == 0) { "Hokuetsu stamp collected" }
            check(dao.findCount(fx["tokaJR"]) == 1) { "JR stamp has ${dao.findCount(fx["tokaJR"])} finds" }
            check(dao.findCount(fx["tokaTagJR"]) + dao.findCount(fx["tokaTagHK"]) == 1) { "Ekitag finds: JR ${dao.findCount(fx["tokaTagJR"])}, Hokuetsu ${dao.findCount(fx["tokaTagHK"])}" }
            checkCounts()
        }
        add(S, "Ekitag screenshot at a station whose tag already has a picture", "A second screenshot of the same tag hours later is a find of its own on that tag; no new tag") {
            val tag = fx["yuzawaTag"]
            choosePhoto(tag, PhotoKind.EKITAG, w.photo(Look.SCREENSHOT, at(2, 10, 5))); w.settle()
            val b = snap()
            choosePhoto(fx["yuzawa"], PhotoKind.EKITAG, w.photo(Look.SCREENSHOT, at(2, 15, 0))); w.settle()
            got += describe(b, snap())
            val newItems = snap().items.keys - b.items.keys
            ask(newItems.isEmpty()) { "a new own Ekitag was made at Echigo-Yuzawa (PlaceScreen.kt:207 files onto the tag only when it has no picture)" }
            checkCounts()
        }

        // Undo after each step of a two-step add
        add(S, "Collect, add a photo, Undo", "Undo takes the find and its photo; nothing left") {
            val id = fx["roadside"]; val b = snap()
            val f = collectTap(id).single(); w.settle()
            repo.attachFromGallery(w.ctx, f, w.photo(Look.STAMP_ON_PAPER, at(0, 9)), PhotoKind.STAMP, review = true)
            undoAndCompare(b, listOf(f))
        }
        add(S, "Undo while the photo is still being attached", "No crash; find and photo both gone") {
            val id = fx["card"]; val b = snap()
            val f = collectTap(id).single()
            val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).async { repo.attachFromGallery(w.ctx, f, w.photo(Look.CARD, at(0, 9)), PhotoKind.STAMP) }
            repo.undoFind(f)
            job.await(); w.settle()
            undoAndCompare(b, listOf(f))
        }
        add(S, "New item from Add photos (custom spot), then Add photos again with the same name", "The second batch uses the same Spot, no second Spot") {
            val b = snap()
            addPhotosCommit(listOf(addPhotoRow(K.PLACE_PHOTO, w.photo(Look.PLACE, at(2, 10, 5)), null, "星峠の棚田"))); w.settle()
            addPhotosCommit(listOf(addPhotoRow(K.PLACE_PHOTO, w.photo(Look.PLACE, at(1, 11, 0)), null, "星峠の棚田"))); w.settle()
            val after = snap(); got += describe(b, after)
            val spots = after.items.values.filter { it.nameJa == "星峠の棚田" }
            ask(spots.size == 1) { "${spots.size} Spots called 星峠の棚田 (commitAddPhotos makes a new Spot each time: MainViewModel.kt:880)" }
            checkCounts()
        }

        // Remove, then add again
        for (k in listOf(K.STATION_STAMP, K.MANHOLE_CARD, K.GOSHUIN, K.EKITAG)) add(S, "Remove then re-add: ${k.label}", "After removing: not collected, photos and picture gone; re-added: one find, the new photo is the picture") {
            val id = fx[k.own]
            val f = collectTap(id).single(); w.settle()
            repo.attachFromGallery(w.ctx, f, w.photo(k.look, at(0, 8)), k.asked)
            repo.removeItem(id, alsoItem = false)
            check(!row(id).collected) { "still collected after Remove" }
            check(item(id).coverPhotoId == null) { "picture kept after Remove" }
            check(dao.photosOfItem(id).isEmpty()) { "photos kept after Remove" }
            val b = snap()
            val h = choosePhoto(id, k.asked, w.photo(k.look, at(0, 9))); w.settle()
            got += describe(b, snap())
            check(dao.findCount(id) == 1) { "${dao.findCount(id)} finds after re-adding" }
            checkCounts(); checkDuplicates()
            undoAndCompare(b, h)
        }
        add(S, "Remove an own item (and the item), then New item with its name", "Gone, then one new item") {
            val (id, _) = newItem(ItemType.GOSHUIN, "白山神社"); w.settle()
            repo.removeItem(id, alsoItem = true)
            check(dao.item(id) == null) { "item still there" }
            val b = snap()
            newItem(ItemType.GOSHUIN, "白山神社"); w.settle()
            got += describe(b, snap())
            checkCounts()
        }

        // Earlier and future dates
        add(S, "Collected today, then a photo taken 10 days ago (gallery)", "A find of its own 10 days ago; today's find kept; still one item collected") {
            val id = fx["yuzawa"]; collectTap(id); w.settle()
            val b = snap()
            val uri = w.photo(Look.STAMP_ON_PAPER, at(10, 9))
            val h = choosePhoto(id, PhotoKind.STAMP, uri); w.settle()
            expect(b, id, 1, photo = MatrixGallery.entries[uri.lastPathSegment]!!.name, photoOn = id, role = PhotoKind.STAMP, findAt = at(10, 9))
            check(dao.latestFindId(id) != h.firstOrNull()) { "the old photo's find became the latest" }
            undoAndCompare(b, h)
        }
        add(S, "Collected today, then Collected on 10 days ago", "Something happens: an earlier find, or the date moves, or a message") {
            val id = fx["yuzawa"]; collectTap(id); w.settle()
            val b = snap()
            val h = collectOn(id, noon(10)); w.settle()
            got += describe(b, snap())
            ask(h.isNotEmpty()) { "nothing happens and nothing is said (markOn skips collected things)" }
        }
        add(S, "Collected 10 days ago by bulk, then Collect today", "Two finds, the first kept on its day") {
            val id = fx["shrine"]; bulk(listOf(id), noon(10)); w.settle()
            val b = snap()
            collectTap(id); w.settle()
            expect(b, id, 1, findNear = System.currentTimeMillis())
        }
        add(S, "Add photos with a photo taken 10 days before the find", "A find of its own 10 days ago; the existing find untouched") {
            val id = fx["roadside"]; collectBefore(id)
            val b = snap()
            val uri = w.photo(Look.STAMP_ON_PAPER, at(12, 10))
            addPhotosCommit(listOf(addPhotoRow(K.ROADSIDE_STAMP, uri, id))); w.settle()
            expect(b, id, 1, photo = MatrixGallery.entries[uri.lastPathSegment]!!.name, photoOn = id, findAt = at(12, 10))
        }
        val future = { c: Ctx -> System.currentTimeMillis() + 5 * 86_400_000L }
        add(S, "Bulk add dated 5 days in the future", "Refused, or asked") {
            val id = fx["dam"]; val b = snap()
            bulk(listOf(id), future(this)); w.settle()
            got += describe(b, snap())
            ask(dao.findCount(id) == 0) { "a find dated 5 days ahead was saved (the screen's date picker may stop it; the data layer does not)" }
            checkCounts()
        }
        add(S, "Collected on a day 5 days in the future", "Refused, or asked") {
            val id = fx["dam"]; val b = snap()
            collectOn(id, future(this)); w.settle()
            got += describe(b, snap())
            ask(dao.findCount(id) == 0) { "a find dated 5 days ahead was saved" }
        }
        add(S, "Gallery photo whose date is 5 days in the future (phone clock wrong)", "Collected, dated now or asked; not in the future") {
            val id = fx["museum"]; val b = snap()
            choosePhoto(id, PhotoKind.STAMP, w.photo(Look.STAMP_ON_PAPER, future(this))); w.settle()
            got += describe(b, snap())
            val at = dao.allFinds().firstOrNull { it.itemId == id }?.acquiredAt
            ask(at == null || at <= System.currentTimeMillis()) { "find dated ${day(at)}, in the future" }
            checkCounts()
        }
        add(S, "Notebook stamp dated 5 days in the future", "Refused or asked") {
            val id = fx["museum"]; val b = snap()
            repo.addNotebookStamp(id, w.photo(Look.STAMP_ON_PAPER, null), future(this)); w.settle()
            got += describe(b, snap())
            ask(dao.allFinds().none { it.itemId == id && (it.acquiredAt ?: 0) > System.currentTimeMillis() }) { "find dated in the future" }
        }

        // Changing an item's place after collecting
        for (key in listOf("yuzawa", "card", "spot", "pin")) add(S, "Move $key 30 km after collecting", "Finds and photos stay on it; counts agree; the place it left is unchanged") {
            val id = fx[key]
            val f = collectTap(id).single(); w.settle()
            repo.attachFromGallery(w.ctx, f, w.photo(Look.PLACE, at(0, 8)), PhotoKind.PLACE)
            val b = snap()
            val i = item(id)
            repo.editItem(i.copy(lat = (i.lat ?: 37.0) + 0.27, lng = (i.lng ?: 138.7) + 0.1))
            w.settle()
            expect(b, null, 0)
            check(dao.findCount(id) == 1 && dao.photosOfItem(id).size == 1) { "finds or photos lost after moving" }
            check(item(id).type == i.type && item(id).catalogKey == i.catalogKey) { "kind or catalogue key changed" }
        }
        add(S, "Move the Ekitag away from its station after collecting the stamp", "Stamp stays collected at the station; the tag not collected") {
            val st = fx["yuzawa"]; val tag = fx["yuzawaTag"]
            collectTap(st); w.settle()
            val b = snap()
            val t = item(tag); repo.editItem(t.copy(lat = t.lat!! + 0.2))
            expect(b, null, 0)
            check(dao.findCount(tag) == 0) { "tag collected by moving it" }
        }
        add(S, "Change a collected item's kind in Edit details (station stamp to goshuin)", "Kind changes only when asked; finds and photos kept") {
            val id = fx["matsudai"]; collectTap(id); w.settle()
            val b = snap()
            repo.editItem(item(id).copy(type = ItemType.GOSHUIN)); w.settle()
            got += describe(b, snap())
            check(dao.findCount(id) == 1) { "find lost" }
            ask(item(id).type == ItemType.EKI_STAMP) { "Edit details can change a catalogue station stamp into a goshuin (EditedFields copies type, CollectionRepository.kt:1176); the line book then loses it" }
            checkCounts()
        }
    }

    private fun backupCases(out: MutableList<Case>) {
        fun add(route: String, name: String, expected: String, body: suspend Ctx.() -> Unit) { out += Case(route, name, expected, body) }

        /** A phone with a bit of everything: stamp with photo, Ekitag, card with card and cover photos, ferry, Spot. */
        suspend fun Ctx.everything() {
            choosePhoto(fx["yuzawa"], PhotoKind.STAMP, w.photo(Look.STAMP_ON_PAPER, at(3, 10)))
            choosePhoto(fx["yuzawaTag"], PhotoKind.EKITAG, w.photo(Look.SCREENSHOT, at(3, 10, 2)))
            choosePhoto(fx["card"], PhotoKind.STAMP, w.photo(Look.CARD, at(3, 14)))
            choosePhoto(fx["card"], PhotoKind.MANHOLE, w.photo(Look.COVER, at(3, 14, 3)))
            choosePhoto(fx["ferry"], PhotoKind.STAMP, w.photo(Look.STAMP_ON_PAPER, at(4, 9)))
            choosePhoto(fx["spot"], PhotoKind.PLACE, w.photo(Look.PLACE, at(4, 16)))
            bulk(listOf(fx["shrine"], fx["pin"]), noon(30))
            w.settle()
        }

        suspend fun Ctx.backupFile(photos: Boolean): File {
            val f = File(w.ctx.cacheDir, "matrix-backup-${System.nanoTime()}.zip")
            f.outputStream().use { w.catalogue.writeBackup(it, withPhotos = photos) }
            return f
        }

        fun key(s: Ctx.Snap) = Triple(
            s.items.values.map { "${it.id}|${it.type}|${it.nameJa}|${it.customTypeId}|${it.coverPhotoId != null}" }.sorted(),
            s.finds.map { "${it.itemId}|${it.acquiredAt}|${it.via}" }.sorted(),
            s.photos.map { p -> "${s.finds.firstOrNull { it.id == p.acquisitionId }?.itemId}|${p.role}|${p.displayName}" }.sorted(),
        )

        for (photos in listOf(true, false)) {
            add("Backup restore (replace)", "restore ${if (photos) "with" else "without"} photos after changes on the phone", "The phone is exactly the backup again: same things, finds, photos and labels, kinds unchanged") {
                everything()
                val want = snap()
                val file = backupFile(photos)
                // Changes after the backup
                collectTap(fx["dam"]); repo.removeItem(fx["yuzawa"], alsoItem = false); newItem(ItemType.GOSHUIN, "白山神社"); w.settle()
                val info = w.restore.inspect(android.net.Uri.fromFile(file))
                w.restore.restore(info); w.settle()
                val now = snap()
                got += "after restore: ${now.items.size} items, ${now.finds.size} finds, ${now.photos.size} photos (backup had ${want.items.size}, ${want.finds.size}, ${want.photos.size})"
                val (wi, wf, wp) = key(want); val (ni, nf, np) = key(now)
                check(wi == ni) { "items differ: ${(wi - ni.toSet()).take(3)} / ${(ni - wi.toSet()).take(3)}" }
                check(wf == nf) { "finds differ: ${(wf - nf.toSet()).take(3)} / ${(nf - wf.toSet()).take(3)}" }
                check(wp == np) { "photos differ: ${(wp - np.toSet()).take(3)} / ${(np - wp.toSet()).take(3)}" }
                check(want.types.map { it.name }.sorted() == now.types.map { it.name }.sorted()) { "own categories differ" }
                checkCounts(); checkDuplicates()
                // Adding still works after the restore
                val b = snap(); collectTap(fx["museum"]); w.settle(); expect(b, fx["museum"], 1)
            }
        }
        add("Backup restore (replace)", "restore the same backup twice", "Same result both times; nothing doubled") {
            everything(); val want = snap(); val file = backupFile(true)
            repeat(2) { w.restore.restore(w.restore.inspect(android.net.Uri.fromFile(file))); w.settle() }
            val now = snap()
            got += "${now.items.size} items, ${now.finds.size} finds, ${now.photos.size} photos"
            check(key(want) == key(now)) { "differs from the backup after restoring twice" }
            checkDuplicates()
        }
        add("Add from a backup (merge)", "backup has finds the phone lost; phone has new ones", "Both kept; nothing doubled; kinds unchanged") {
            everything(); val file = backupFile(true)
            repo.removeItem(fx["yuzawa"], alsoItem = false); collectTap(fx["dam"]); w.settle()
            val b = snap()
            val info = w.restore.inspect(android.net.Uri.fromFile(file))
            val plan = w.restore.planMerge(info)
            w.restore.merge(info, plan.conflicts.associate { it.phone.id to MergePick.PHONE }); w.settle()
            got += describe(b, snap())
            check(dao.findCount(fx["yuzawa"]) == 1) { "Echigo-Yuzawa's find not brought back (${dao.findCount(fx["yuzawa"])})" }
            check(dao.findCount(fx["dam"]) == 1) { "the dam's new find lost" }
            check(dao.photosOfItem(fx["yuzawa"]).size == 1) { "Echigo-Yuzawa's photo: ${dao.photosOfItem(fx["yuzawa"]).size}" }
            for ((id, i) in b.items) check(dao.item(id)?.type == i.type) { "${i.nameJa} changed kind" }
            checkCounts(); checkDuplicates()
        }
        add("Add from a backup (merge)", "the same backup added twice", "The second time adds nothing") {
            everything(); val file = backupFile(true)
            repo.removeItem(fx["card"], alsoItem = false); w.settle()
            repeat(2) {
                val info = w.restore.inspect(android.net.Uri.fromFile(file))
                val plan = w.restore.planMerge(info)
                w.restore.merge(info, plan.conflicts.associate { it.phone.id to MergePick.PHONE }); w.settle()
            }
            val s = snap(); got += "${s.finds.size} finds, ${s.photos.size} photos"
            check(dao.findCount(fx["card"]) == 1) { "card has ${dao.findCount(fx["card"])} finds" }
            checkDuplicates(); checkCounts()
        }
        add("Add from a backup (merge)", "a backup of this same phone, nothing changed", "Adds nothing") {
            everything(); val file = backupFile(true); val b = snap()
            val info = w.restore.inspect(android.net.Uri.fromFile(file))
            w.restore.merge(info, emptyMap()); w.settle()
            got += describe(b, snap())
            check(key(b) == key(snap())) { "merge of an identical backup changed: ${describe(b, snap())}" }
        }
        add("Add from a backup (merge)", "own Spot and own item of the same name made on both phones", "Matched by kind and name: one each, finds of both") {
            // The backup's phone made 白山神社 and a Spot 星峠 on its own
            newItem(ItemType.GOSHUIN, "白山神社"); newItem(ItemType.PLACE, "星峠"); w.settle()
            val file = backupFile(false)
            // This phone: the same names made again after a reset
            dao.allItems().filter { it.nameJa == "白山神社" || it.nameJa == "星峠" }.forEach { repo.removeItem(it.id, alsoItem = true) }
            newItem(ItemType.GOSHUIN, "白山神社"); newItem(ItemType.PLACE, "星峠"); w.settle()
            val b = snap()
            val info = w.restore.inspect(android.net.Uri.fromFile(file))
            w.restore.merge(info, emptyMap()); w.settle()
            got += describe(b, snap())
            val items = dao.allItems()
            check(items.count { it.nameJa == "白山神社" } == 1) { "${items.count { it.nameJa == "白山神社" }} items called 白山神社" }
            check(items.count { it.nameJa == "星峠" } == 1) { "${items.count { it.nameJa == "星峠" }} Spots called 星峠" }
            checkCounts()
        }
        add("Add from a backup (merge)", "the backup's own Ekitag at a station the phone also has an own tag at", "Matched, not doubled") {
            val tag = repo.addOwnTag(item(fx["matsudai"]), null, null, null); repo.logFind(tag); w.settle()
            val file = backupFile(false)
            repo.removeItem(tag, alsoItem = true)
            val t2 = repo.addOwnTag(item(fx["matsudai"]), null, null, null); repo.logFind(t2); w.settle()
            val b = snap()
            val info = w.restore.inspect(android.net.Uri.fromFile(file))
            w.restore.merge(info, emptyMap()); w.settle()
            got += describe(b, snap())
            check(dao.allItems().count { it.type == ItemType.EKITAG && it.nameJa == "まつだい駅" } == 1) { "${dao.allItems().count { it.type == ItemType.EKITAG && it.nameJa == "まつだい駅" }} own Matsudai Ekitags" }
        }

        // Catalogue CSV and place lists
        add("CSV import (catalogue)", "re-import the region after collecting everything", "Finds, photos, kinds and pictures all kept") {
            everything(); val b = snap()
            val csv = Fixture.CSV
            w.catalogue.importCatalogText(csv); w.settle()
            expect(b, null, 0)
        }
        add("CSV import (catalogue)", "a row with a collected stamp's key but another kind", "The collected stamp keeps its kind; the row is refused or made separately") {
            collectTap(fx["matsudai"]); w.settle(); val b = snap()
            w.catalogue.importCatalogText("type,catalog_key,name_ja,prefecture,lat,lng\nGOSHUIN,EKI_STAMP:まつだい駅,まつだい駅,新潟県,37.132214,138.613731"); w.settle()
            got += describe(b, snap())
            check(item(fx["matsudai"]).type == ItemType.EKI_STAMP) { "a catalogue row turned the collected Matsudai stamp into ${item(fx["matsudai"]).type} (CatalogRow.toItem takes the row's type, Csv.kt:120)" }
        }
        add("CSV import (catalogue)", "a row that renames a collected item", "Renamed in place; finds kept") {
            collectTap(fx["roadside"]); w.settle(); val b = snap()
            w.catalogue.importCatalogText("type,catalog_key,name_ja,prefecture,lat,lng\nROADSIDE_STATION,ROADSIDE_STATION:クロステン十日町,クロステン十日町,新潟県,37.1319,138.7587"); w.settle()
            expect(b, null, 0)
        }
        add("CSV import (catalogue)", "remove the region's pack after collecting some", "Collected things and things with photos stay; the rest go") {
            everything(); val b = snap()
            for (t in listOf(ItemType.EKI_STAMP, ItemType.EKITAG, ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.ROADSIDE_STATION, ItemType.GOSHUIN, ItemType.MUSEUM_STAMP)) w.catalogue.removeUntouched("新潟県", t)
            w.settle()
            val after = snap(); got += describe(b, after)
            for (f in b.finds) check(after.items.containsKey(f.itemId)) { "a collected item went with the pack" }
            check(after.finds.size == b.finds.size && after.photos.size == b.photos.size) { "finds or photos lost" }
            checkCounts()
        }
        add("CSV import (place list)", "one file with two lists, then My book", "Two categories, each its own tile and count") {
            val csv = Csv.line(*PlaceList.COLUMNS.toTypedArray()) +
                Csv.line("Ferry stamps 2", "佐渡汽船 新潟港", null, "37.9300", "139.0600", "新潟県", "新潟市", null, null) +
                Csv.line("Lighthouses", "弾埼灯台", null, "38.3200", "138.5000", "新潟県", "佐渡市", null, null)
            w.catalogue.importListText(csv); w.settle()
            val ids = dao.allItems().filter { it.catalogKey?.startsWith("LIST:") == true }.map { it.id }
            ids.forEach { collectTap(it) }; w.settle()
            val types = dao.allCollectionTypes().filter { it.name == "Ferry stamps 2" || it.name == "Lighthouses" }
            got += types.joinToString { "${it.name} made at ${it.createdAt}" }
            val rows = dao.observeItemRows().first()
            // As My book orders them (BookScreen.kt:94): by when each category was made
            val created = dao.allCollectionTypes().associate { it.id to it.createdAt }
            val kinds = BookKinds.kinds(rows, { emptySet() }, { created[it] ?: Long.MAX_VALUE })
            got += kinds.filter { it.type == ItemType.CUSTOM }.joinToString { "tile ${it.key.take(14)}: ${it.collected} of ${it.total}" }
            for (t in types) check(kinds.any { it.key == "custom:${t.id}" && it.collected == 1 }) { "My book has no tile of its own for ${t.name}: categories made in the same import share one time, and My book merges them (BookKinds.kinds sorts by that time)" }
        }
        add("CSV import (place list)", "import a list, collect one, import it again", "No duplicates; the collected entry keeps its find") {
            val csv = PlaceList.template()
            // A moment after the fixture's own categories, so My book does not merge them (the case above)
            Thread.sleep(5)
            w.catalogue.importListText(csv); w.settle()
            val entries = dao.allItems().filter { it.catalogKey?.startsWith("LIST:") == true }
            check(entries.isNotEmpty()) { "the template list made no entries" }
            if (entries.isEmpty()) return@add
            collectTap(entries.first().id); w.settle()
            val cr = dao.allCollectionTypes().associate { it.id to it.createdAt }
            got += dao.allCollectionTypes().joinToString { "${it.name}@${it.createdAt}" }
            got += BookKinds.kinds(dao.observeItemRows().first(), { emptySet() }, { id -> cr[id] ?: 0L }).filter { it.type == ItemType.CUSTOM }.joinToString { "${it.key.take(14)} ${it.collected}/${it.total}" }
            val b = snap()
            w.catalogue.importListText(csv); w.settle()
            expect(b, null, 0)
            check(dao.allItems().count { it.catalogKey?.startsWith("LIST:") == true } == entries.size) { "list entries doubled" }
        }
    }
}

/** Every case's result, written as it finishes; the summary at the end. */
object Results {
    private val dir: File by lazy { File(System.getProperty("addMatrix.out") ?: "build/add-matrix").apply { mkdirs() } }
    private val csv: File by lazy {
        File(dir, "results.csv").apply {
            if (System.getProperty("addMatrix.started") == null) { System.setProperty("addMatrix.started", "1"); writeText("route,case,expected,got,status,findings\n") }
        }
    }

    private fun q(s: String) = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""

    @Synchronized fun add(case: Case, status: String, ctx: Ctx) {
        val findings = (ctx.crash.map { "CRASH: $it" } + ctx.fails + ctx.known.map { "KNOWN: $it" } + ctx.questions.map { "ASK: $it" } + listOfNotNull(ctx.poco?.let { "POCO: $it" }))
        csv.appendText(listOf(case.route, case.name, case.expected, ctx.got.joinToString(" | "), status, findings.joinToString(" | ")).joinToString(",") { q(it) } + "\n")
    }

    @Synchronized fun summary() {
        val rows = csv.readLines().drop(1)
        val md = StringBuilder("# Adding matrix\n\n${rows.size} cases\n\n")
        val status = Regex("\"([A-Z]+)\",\"[^\"]*\"$")
        val counts = rows.mapNotNull { status.find(it)?.groupValues?.get(1) }.groupingBy { it }.eachCount()
        counts.forEach { (k, v) -> md.append("- $k: $v\n") }
        File(dir, "summary.md").writeText(md.toString())
    }
}
