package io.github.thisisartman.collectibles.data

import java.util.Calendar
import java.util.TimeZone

/**
 * The repair of finds made before stations had a stamp per operator and an Ekitag per line (owner, 2026-12-22,
 * Tokamachi: 2 stamps and 2 Ekitags were one find of one item, and Trip report left it out). Pure, so it can be
 * tested and run over a backup: each step plans, the repository applies the plan, and a plan made after it is
 * applied is empty.
 *
 * - [retimes] (a): a catch-up whose time is a photo's taken time is a timed find.
 * - [links] (b): a station you added yourself, with no position, that is a catalogue station: offered for linking.
 * - [regroups] (c, d): a find holding stamps or Ekitags from more than one visit or line, or an Ekitag screenshot
 *   on a stamp, split into finds on the right items, each at its photo's time. Where the station has several
 *   operators (or tags), the person says which each photo is; elsewhere only what is sure is done.
 */
object StationRepair {
    data class Data(
        val items: List<Item>,
        val finds: List<Acquisition>,
        val photos: List<Photo>,
        val lineStations: List<LineStation> = emptyList(),
    )

    /** In the photo passes' preferences: the automatic part ran; links answered Skip (Keep apart before 0.8.5); finds answered or left. */
    const val RAN = "station_repair_1"
    const val DECLINED = "station_repair_declined"
    const val DONE_FINDS = "station_repair_done"
    /** Stations on the phone split into a stamp per operator ([CatalogAndBackup.ensureStationOperators]). */
    const val OPERATORS = "station_operators_1"
    /** Forgotten after a restore, so the restored book is split and repaired again on the next start. */
    val forget = listOf(OPERATORS, RAN, DECLINED, DONE_FINDS)

    /** Photos with a time this close to a catch-up's time are where that time came from. */
    const val SAME_MS = 1000L

    // ---- (a) ----

    data class Retime(val findId: String, val at: Long)

    /**
     * Catch-ups (BULK) whose time is a photo's taken time, to the second: the time came from the photo, so it is real.
     * Not a day picked by hand (stored at noon), and not a batch of catch-ups saved together (one time shared by
     * several finds: a Collection check or a photo file).
     */
    fun retimes(d: Data, tz: TimeZone = TimeZone.getDefault()): List<Retime> {
        val shared = d.finds.mapNotNull { it.acquiredAt }.groupingBy { it }.eachCount()
        val photos = d.photos.groupBy { it.acquisitionId }
        return d.finds.filter { it.via == Via.BULK }.mapNotNull { f ->
            val at = f.acquiredAt ?: return@mapNotNull null
            if (isNoon(at, tz) || (shared[at] ?: 0) > 1) return@mapNotNull null
            val match = photos[f.id].orEmpty().mapNotNull { it.takenAt }.filter { kotlin.math.abs(it - at) < SAME_MS }.minByOrNull { kotlin.math.abs(it - at) }
            match?.let { Retime(f.id, it) }
        }
    }

    private fun isNoon(at: Long, tz: TimeZone): Boolean = Calendar.getInstance(tz).apply { timeInMillis = at }.let {
        it.get(Calendar.HOUR_OF_DAY) == 12 && it.get(Calendar.MINUTE) == 0 && it.get(Calendar.SECOND) == 0 && it.get(Calendar.MILLISECOND) == 0
    }

    // ---- (b) ----

    data class Link(val userItemId: String, val catalogItemId: String)

    /**
     * Station stamps you added yourself with no position whose name is a catalogue station's, in romaji or Japanese
     * ("Tokamachi Station" is 十日町駅): offered for linking, so its finds count on the catalogue's station. Only when
     * exactly one catalogue station has that name. [declined]: the ones answered Skip.
     */
    fun links(d: Data, declined: Set<String> = emptySet()): List<Link> {
        val catalogue = d.items.filter { it.type == ItemType.EKI_STAMP && it.origin != Origin.USER && it.parentItemId == null }
        val byName = HashMap<String, MutableSet<String>>()
        catalogue.forEach { c -> names(c).forEach { byName.getOrPut(it) { mutableSetOf() } += c.id } }
        val hasFinds = d.finds.map { it.itemId }.toSet()
        return d.items.filter { it.type == ItemType.EKI_STAMP && it.origin == Origin.USER && it.lat == null && it.id !in declined && it.id in hasFinds }
            .mapNotNull { u ->
                val hits = names(u).flatMap { byName[it].orEmpty() }.toSet()
                hits.singleOrNull()?.let { Link(u.id, it) }
            }
    }

    private fun names(i: Item): Set<String> = listOfNotNull(i.nameJa, i.nameRomaji).map { MapsLink.stationKey(it) }.filter { it.length >= 2 }.toSet()

    // ---- (c, d) ----

    /** A thing a photo can go on: a stamp (by its lines) or an Ekitag (by its line). */
    data class Option(val itemId: String, val type: ItemType, val lineIds: List<String>, val lineName: String?)

    /** One photo to place: the thing it goes on, chosen by the person when [options] has more than one. */
    data class Entry(val photo: Photo, val options: List<Option>, val preset: String?)

    /**
     * One find to regroup. [ask]: the person says which line each photo is (once per station, the "Which line?"
     * sheet); otherwise [auto] says where each goes and it is done without asking.
     */
    data class Regroup(val findId: String, val stationItemId: String, val entries: List<Entry>, val ask: Boolean) {
        val auto: Map<String, String>? get() = if (ask || entries.any { it.preset == null }) null else entries.associate { it.photo.id to it.preset!! }
    }

    private fun stationOf(i: Item, byId: Map<String, Item>): String {
        val main = i.parentItemId?.let { byId[it] } ?: i
        return if (main.lat != null && main.lng != null) "%.4f,%.4f".format(java.util.Locale.US, main.lat, main.lng) else "id:" + main.id
    }

    /** Whether a photo's time is a find's: taken while out, not added much later (a photo file, a notebook page). */
    private fun thingKind(type: ItemType, role: String): Boolean =
        (type == ItemType.EKI_STAMP && (role == PhotoKind.STAMP || role == PhotoKind.EKITAG)) || (type == ItemType.EKITAG && role == PhotoKind.EKITAG)

    /**
     * The finds to regroup. A find on a station stamp or Ekitag is looked at when it holds:
     * - an Ekitag screenshot on a stamp (d): it goes to the station's Ekitag, or a new one of your own when the station
     *   has none in the catalogue; the line is asked where the station has an Ekitag for several lines;
     * - stamp photos at a station with a stamp for several operators, from before that (c): which operator's each is;
     * - stamps or tags of one thing taken more than 30 minutes apart on the find's day (c): split by time, no question.
     * [done]: finds already answered or left as they were; [waiting]: items offered for linking, not answered yet.
     */
    fun regroups(d: Data, done: Set<String> = emptySet(), waiting: Set<String> = emptySet(), tz: TimeZone = TimeZone.getDefault()): List<Regroup> {
        val byId = d.items.associateBy { it.id }
        val station = d.items.filter { it.type == ItemType.EKI_STAMP || it.type == ItemType.EKITAG }.groupBy { stationOf(it, byId) }
        val linesOf = d.lineStations.groupBy({ it.itemId }, { it.lineId })
        val photos = d.photos.groupBy { it.acquisitionId }
        val out = mutableListOf<Regroup>()
        for (f in d.finds) {
            if (f.id in done || f.itemId in waiting) continue
            val item = byId[f.itemId] ?: continue
            if (item.type != ItemType.EKI_STAMP && item.type != ItemType.EKITAG) continue
            // A station of your own with no position: which station it is waits for a link (a pack may bring it later)
            if (item.origin == Origin.USER && item.lat == null && item.type == ItemType.EKI_STAMP) continue
            val things = photos[f.id].orEmpty().filter { thingKind(item.type, it.role) && !it.missing }
            if (things.isEmpty()) continue
            val here = station[stationOf(item, byId)].orEmpty()
            val stamps = here.filter { it.type == ItemType.EKI_STAMP }.sortedWith(compareBy({ it.parentItemId != null }, { it.createdAt }))
            // The catalogue's tags here, one per line; your own (a design) are not a line to pick
            val tags = here.filter { it.type == ItemType.EKITAG && it.origin != Origin.USER }.sortedWith(compareBy({ it.parentItemId != null }, { it.createdAt }))
                .ifEmpty { listOfNotNull(ownTag(item, here, d.items)) }
            fun option(i: Item) = Option(i.id, i.type, linesOf[i.id].orEmpty(), i.lineName)
            val stampPhotos = things.filter { it.role == PhotoKind.STAMP }
            val tagOnStamp = item.type == ItemType.EKI_STAMP && things.any { it.role == PhotoKind.EKITAG }
            // A stamp find from before this station had a stamp per operator
            val split = item.type == ItemType.EKI_STAMP && stamps.size > 1 && stampPhotos.isNotEmpty() &&
                stamps.filter { it.id != item.id }.all { f.createdAt < it.createdAt }
            val tagAsk = tagOnStamp && tags.size > 1
            val entries = things.map { p ->
                when {
                    item.type == ItemType.EKI_STAMP && p.role == PhotoKind.STAMP ->
                        Entry(p, if (split) stamps.map(::option) else listOf(option(item)), item.id)
                    item.type == ItemType.EKI_STAMP ->
                        // An Ekitag screenshot on a stamp: the station's tag, or one of its own (null) when there is none
                        Entry(p, tags.map(::option), tags.singleOrNull()?.id ?: if (tags.isEmpty()) NEW_TAG else null)
                    else -> Entry(p, listOf(option(item)), item.id)
                }
            }
            val ask = split || tagAsk
            if (!ask && !tagOnStamp && pieces(f, photos[f.id].orEmpty(), entries.associate { it.photo.id to it.preset!! }, tz).size < 2) continue
            out += Regroup(f.id, stamps.firstOrNull()?.id ?: item.id, entries, ask)
        }
        return out
    }

    /**
     * At a station with no Ekitag in the catalogue, the Ekitag of your own that is this station's, when there is exactly
     * one: at the station, or with no position and the station's name (上野駅 added from a photo file), and not a design
     * (a sub-category, or a romaji name that is not the station's: "Penguin Years").
     */
    private fun ownTag(station: Item, here: List<Item>, all: List<Item>): Item? {
        val ja = MapsLink.stationKey(station.nameJa)
        val en = station.nameRomaji?.let { MapsLink.stationKey(it) }
        fun plain(t: Item) = t.type == ItemType.EKITAG && t.origin == Origin.USER && t.subTypeId == null &&
            (t.nameRomaji == null || en == null || MapsLink.stationKey(t.nameRomaji) == en)
        val at = here.filter(::plain)
        val named = all.filter { plain(it) && it.lat == null && MapsLink.stationKey(it.nameJa) == ja && ja.length >= 2 }
        return (at + named).distinctBy { it.id }.singleOrNull()
    }

    /** Where an Ekitag screenshot goes at a station with no Ekitag in the catalogue: a new tag of your own there. */
    const val NEW_TAG = "new-tag"

    // ---- applying (c, d) ----

    /** One find after the split: its item, its photos, its time ([at] null: the find's own), and whether it is the old find. */
    data class Piece(val itemId: String, val photoIds: List<String>, val at: Long?, val keepsFind: Boolean)

    /**
     * How a find splits once each thing photo has its item ([assign]): per item, photos more than 30 minutes apart are
     * separate visits, so separate finds, each at its first photo's time. Only photos on the find's own day are timed
     * that way; a photo added on another day (a photo file, a notebook page) stays with the first visit, as a later
     * picture of the same thing. The old find keeps the first visit on its own item (else the first visit), and the
     * other photos (the place, others) go to the visit nearest in time.
     */
    fun pieces(
        find: Acquisition, photos: List<Photo>, assign: Map<String, String>, tz: TimeZone = TimeZone.getDefault(),
        stays: Boolean = staysOn(find, photos, assign),
    ): List<Piece> {
        val day = find.acquiredAt?.let { TripReport.dayStart(it, tz) }
        fun onDay(p: Photo) = p.takenAt != null && (day == null || TripReport.dayStart(p.takenAt, tz) == day)
        val things = photos.filter { it.id in assign }
        data class Visit(val itemId: String, val photos: MutableList<Photo>, var at: Long?)
        val visits = mutableListOf<Visit>()
        things.groupBy { assign.getValue(it.id) }.forEach { (itemId, ps) ->
            val timed = ps.filter(::onDay).sortedBy { it.takenAt }
            val mine = mutableListOf<Visit>()
            for (p in timed) {
                val last = mine.lastOrNull()
                if (last != null && p.takenAt!! - last.photos.maxOf { it.takenAt!! } <= FindChoice.APART_MS) last.photos += p
                else mine += Visit(itemId, mutableListOf(p), p.takenAt)
            }
            val rest = ps.filter { !onDay(it) }
            if (mine.isEmpty()) mine += Visit(itemId, rest.toMutableList(), null) else mine.first().photos += rest
            visits += mine
        }
        if (visits.isEmpty()) return emptyList()
        // A stamp find holding only an Ekitag screenshot taken well after it keeps its own item: the stamp may have been
        // collected too (a day picked by hand, then the screenshot), so it is not taken away
        val own = visits.filter { it.itemId == find.itemId }.minByOrNull { it.at ?: Long.MAX_VALUE }
            ?: if (stays) Visit(find.itemId, mutableListOf(), null).also { visits += it } else null
        val keep = own ?: visits.minBy { it.at ?: Long.MAX_VALUE }
        // The other photos to the visit nearest in time; with no time, they stay on the old find
        photos.filter { it.id !in assign }.forEach { p ->
            val near = p.takenAt?.let { t -> visits.filter { it.at != null }.minByOrNull { kotlin.math.abs(it.at!! - t) } } ?: keep
            near.photos += p
        }
        return visits.sortedBy { it.at ?: Long.MAX_VALUE }.map { v -> Piece(v.itemId, v.photos.map { it.id }, v.at, v === keep) }
    }

    // ---- the changes, applied by the repository to the database and by [applyTo] to a copy (tests, dry runs) ----

    sealed interface Change {
        data class FindTime(val findId: String, val at: Long, val via: Via) : Change
        data class FindItem(val findId: String, val itemId: String) : Change
        data class NewFind(val find: Acquisition) : Change
        data class PhotoTo(val photoId: String, val findId: String) : Change
        data class NewItem(val item: Item) : Change
        data class DropItem(val itemId: String) : Change
        data class Cover(val itemId: String, val photoId: String) : Change
    }

    fun changes(r: Retime): List<Change> = listOf(Change.FindTime(r.findId, r.at, Via.MANUAL))

    /** Linking: the finds move to the catalogue's station, the cover with them where it has none, and your item goes. */
    fun changes(d: Data, l: Link): List<Change> {
        val user = d.items.firstOrNull { it.id == l.userItemId } ?: return emptyList()
        val cat = d.items.firstOrNull { it.id == l.catalogItemId } ?: return emptyList()
        val out = mutableListOf<Change>()
        d.finds.filter { it.itemId == user.id }.forEach { out += Change.FindItem(it.id, cat.id) }
        if (cat.coverPhotoId == null) user.coverPhotoId?.let { out += Change.Cover(cat.id, it) }
        out += Change.DropItem(user.id)
        return out
    }

    /**
     * A regroup with each thing photo's item ([assign], photo id to item id; [NEW_TAG] for a new tag of your own at
     * the station): the old find keeps its first visit, every other visit is a new find at its photo's time.
     */
    fun changes(d: Data, r: Regroup, assign: Map<String, String>, now: Long, newId: () -> String, tz: TimeZone = TimeZone.getDefault()): List<Change> {
        val find = d.finds.firstOrNull { it.id == r.findId } ?: return emptyList()
        val photos = d.photos.filter { it.acquisitionId == find.id }
        val out = mutableListOf<Change>()
        val resolved = assign.toMutableMap()
        if (NEW_TAG in assign.values) {
            val station = d.items.firstOrNull { it.id == find.itemId } ?: return emptyList()
            val tag = Item(
                id = newId(), type = ItemType.EKITAG, nameJa = station.nameJa, nameRomaji = station.nameRomaji,
                lat = station.lat, lng = station.lng, placeName = station.placeName ?: station.nameJa, address = station.address,
                prefecture = station.prefecture, municipality = station.municipality, origin = Origin.USER, createdAt = now, updatedAt = now,
            )
            out += Change.NewItem(tag)
            resolved.replaceAll { _, v -> if (v == NEW_TAG) tag.id else v }
        }
        val all = pieces(find, photos, resolved, tz)
        for (p in all) {
            if (p.keepsFind) {
                if (p.itemId != find.itemId) out += Change.FindItem(find.id, p.itemId)
                // A catch-up split into visits takes its first visit's time; left whole, it stays a catch-up (a batch
                // saved at once, its photos added a minute later, is still a catch-up)
                if (p.at != null && find.via == Via.BULK && all.size > 1) out += Change.FindTime(find.id, p.at, Via.MANUAL)
            } else {
                val f = Acquisition(
                    id = newId(), itemId = p.itemId, acquiredAt = p.at ?: find.acquiredAt, lat = find.lat, lng = find.lng,
                    via = if (p.at != null) Via.MANUAL else find.via, createdAt = now,
                )
                out += Change.NewFind(f)
                p.photoIds.forEach { out += Change.PhotoTo(it, f.id) }
            }
        }
        return out
    }

    /** [changes] applied to a copy of [d]. */
    fun applyTo(d: Data, changes: List<Change>): Data {
        var items = d.items
        var finds = d.finds
        var photos = d.photos
        for (c in changes) when (c) {
            is Change.FindTime -> finds = finds.map { if (it.id == c.findId) it.copy(acquiredAt = c.at, via = c.via) else it }
            is Change.FindItem -> finds = finds.map { if (it.id == c.findId) it.copy(itemId = c.itemId) else it }
            is Change.NewFind -> finds = finds + c.find
            is Change.PhotoTo -> photos = photos.map { if (it.id == c.photoId) it.copy(acquisitionId = c.findId) else it }
            is Change.NewItem -> items = items + c.item
            is Change.DropItem -> items = items.filter { it.id != c.itemId }
            is Change.Cover -> items = items.map { if (it.id == c.itemId) it.copy(coverPhotoId = c.photoId) else it }
        }
        return d.copy(items = items, finds = finds, photos = photos)
    }

    /** Ten minutes: an Ekitag screenshot this close to its stamp find's time is what made that find. */
    const val MADE_BY_MS = 10 * 60_000L

    /**
     * Whether a find keeps its own item when none of its thing photos stay on it: a stamp find whose Ekitag screenshots
     * are not what made it (the first taken more than [MADE_BY_MS] from its time).
     */
    fun staysOn(find: Acquisition, photos: List<Photo>, assign: Map<String, String>): Boolean {
        if (assign.values.any { it == find.itemId }) return false
        val first = photos.filter { it.id in assign }.mapNotNull { it.takenAt }.minOrNull() ?: return true
        val at = find.acquiredAt ?: return true
        return kotlin.math.abs(first - at) > MADE_BY_MS
    }

    /** The day-start of [ms]; for callers outside the data package. */
    fun dayOf(ms: Long, tz: TimeZone = TimeZone.getDefault()): Long = TripReport.dayStart(ms, tz)
}
