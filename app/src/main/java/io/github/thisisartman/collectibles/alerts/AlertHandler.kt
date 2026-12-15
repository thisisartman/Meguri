package io.github.thisisartman.collectibles.alerts

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.CollectiblesDb
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.debug.FileLog
import io.github.thisisartman.collectibles.location.Fix
import io.github.thisisartman.collectibles.location.distanceM
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one place an alert is decided (FR-12c): geofences and Trip mode both end here, so cooldown, quiet hours and
 * type switches apply the same way, and an item never alerts twice for one visit.
 */
@Singleton
class AlertHandler @Inject constructor(
    private val db: CollectiblesDb,
    private val settings: AlertSettings,
    private val notifier: AlertNotifier,
    private val log: FileLog,
    private val trips: io.github.thisisartman.collectibles.data.TripStore,
) {
    private val dao = db.dao()
    private val lock = Mutex()

    /** The route's stations with their places, in order, for "get off next" (stations without a place are left out). */
    suspend fun places(ids: List<String>): List<Pair<Item, Pair<Double, Double>>> = ids.mapNotNull { id ->
        dao.item(id)?.let { i -> if (i.lat != null && i.lng != null) i to (i.lat to i.lng) else null }
    }

    /**
     * Items still to get that have a place, as alert candidates. Station stamps only at stations you get off at in
     * today's planned trip (owner's pick B, #73, 2026-11-07): riding through a station never alerts, and with no
     * trip planned no station alerts at all. Places marked "No stamp here" never alert.
     */
    suspend fun candidates(): List<Item> {
        // The station you get on at counts as a stop too (owner, 2026-12-09): it is no longer ticked by default
        val trip = trips.current()
        val getOff = trip?.let { it.getOff + it.from }.orEmpty()
        if (getOff.isEmpty()) return dao.uncollectedPlaces().filter { it.type != ItemType.EKI_STAMP }
        // Where those stops are: saved with the trip (road stops have no item), else the stations looked up
        val stops = trip?.stopPoints?.filter { it.id in getOff }?.map { it.lat to it.lng }?.ifEmpty { null }
            ?: places(getOff.filterNot { io.github.thisisartman.collectibles.data.isRoadId(it) }).map { it.second }
        // A station stamp alerts at a station you stop at, or at one beside a road stop (within 300 m)
        val places = dao.uncollectedPlaces().filter { p ->
            p.type != ItemType.EKI_STAMP || p.id in getOff || stops.any { (la, ln) -> distanceM(p.lat!!, p.lng!!, la, ln) <= EKITAG_AT_STATION_M }
        }
        // Ekitag follow the station rule too (#138): only those at a stop today, found by place (within 300 m), since
        // an Ekitag and that station's stamp are separate items
        val tags = dao.uncollectedEkitag().filter { t -> stops.any { (la, ln) -> distanceM(t.lat!!, t.lng!!, la, ln) <= EKITAG_AT_STATION_M } }
        return places + tags
    }

    /**
     * What the two-minute question can ask about (board 11; owner 2026-12-14: "any station, but planned first"):
     * [planned] (the alert candidates, so the stops of today's trip come first), then every other station stamp and
     * Ekitag still to get. Arrival alerts keep to [candidates]; only the question reaches stations off the trip.
     */
    suspend fun dwellCandidates(planned: List<Item>? = null): List<Item> {
        val first = planned ?: candidates()
        val ids = first.mapTo(HashSet()) { it.id }
        val others = (dao.uncollectedPlaces().filter { it.type == ItemType.EKI_STAMP } + dao.uncollectedEkitag())
            .filter { it.id !in ids && it.lat != null && it.lng != null }
        return first + others
    }

    /** Trip mode's own "still here" clock for stations (geofences have Android's dwell instead), and the last position. */
    private val dwellClock = DwellRules.Tracker()
    private var lastFix: Fix? = null

    /** Set by each Trip mode position: a station's two minutes are running, so Trip mode looks again sooner. */
    @Volatile var dwellWaiting = false
        private set

    /** A position from Trip mode. Returns the nearest item still to get and its distance, for the status line. */
    suspend fun onPosition(fix: Fix, source: String): Pair<Item, Double>? = lock.withLock {
        val items = candidates()
        alert(fix, items, source)
        val fast = lastFix?.let { DwellRules.fast(it.lat, it.lng, it.timeMs, fix.lat, fix.lng, fix.timeMs, it.accuracyM, fix.accuracyM) } ?: false
        // Keep a position at least 5 s old to measure from: Trip mode can send them closer together
        if (lastFix.let { it == null || fix.timeMs - it.timeMs >= 5_000L || fix.timeMs < it.timeMs }) lastFix = fix
        if (settings.dwellOn) {
            val p = settings.snapshot()
            val stations = dwellCandidates(items)
            // Moving fast (a train through, a car past) starts the clock again
            val inside = if (fast) emptySet() else stations.filter {
                it.type in DwellRules.STATION_TYPES && it.type in p.types && distanceM(fix.lat, fix.lng, it.lat!!, it.lng!!) <= p.radiusFor(it.type)
            }.map { it.id }.toSet()
            val now = System.currentTimeMillis()
            val stayed = dwellClock.update(inside, now)
            dwellWaiting = dwellClock.waiting(now)
            if (stayed.isNotEmpty()) dwell(stayed, stations, source)
        }
        items.minByOrNull { distanceM(fix.lat, fix.lng, it.lat!!, it.lng!!) }?.let { it to distanceM(fix.lat, fix.lng, it.lat!!, it.lng!!) }
    }

    /** A geofence entry: only the items whose fences fired are looked at, still through the same rules. */
    suspend fun onGeofence(itemIds: List<String>, fix: Fix?) = lock.withLock {
        val items = candidates().filter { it.id in itemIds }
        if (fix != null) {
            alert(fix, items, "geofence")
        } else {
            // No position in the event: trust the fence, but keep the cooldown and quiet hours
            val now = System.currentTimeMillis()
            val p = settings.snapshot()
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (p.quietOn && AlertRules.inQuietHours(hour, p.quietFromHour, p.quietToHour)) return@withLock log.d("Alert", "geofence (no position): ${items.size} items, quiet hours")
            val last = settings.lastAlerts()
            val due = items.filter { it.type in p.types && (last[it.id]?.let { t -> now - t >= p.cooldownMs } ?: true) }.take(MAX_PER_CHECK)
            due.forEach { notifier.notifyNear(it, p.radiusFor(it.type).toDouble(), null); log.d("Alert", "Alert for ${it.id} (${it.type}), within ${p.radiusFor(it.type)} m, no position") }
            if (due.isEmpty()) log.d("Alert", "geofence (no position): ${items.size} items, none due (kind off or cooldown)")
            settings.recordAlerts(due.map { it.id }, now)
            if (due.isNotEmpty()) log.i("Alert", "geofence (no position): ${due.size} alerts")
        }
    }

    /** A geofence dwell: two minutes inside a station item's fence (board 11). */
    suspend fun onDwell(itemIds: List<String>, fix: Fix?) = lock.withLock {
        if (!settings.dwellOn) return@withLock
        dwell(itemIds.toSet(), dwellCandidates(), "geofence" + if (fix == null) " (no position)" else "")
    }

    /**
     * Ask once about each station you have stayed at: its stamp and Ekitag still to get, in the kinds switched on,
     * outside quiet hours, once a day per station.
     */
    private fun dwell(stayedIds: Set<String>, items: List<Item>, source: String) {
        val p = settings.snapshot()
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (p.quietOn && AlertRules.inQuietHours(hour, p.quietFromHour, p.quietToHour)) return log.d("Dwell", "$source: quiet hours")
        val byId = items.associateBy { it.id }
        val spots = items.filter { it.type in DwellRules.STATION_TYPES && it.type in p.types }
            .map { DwellRules.Spot(it.id, it.type, it.lat!!, it.lng!!) }
        val today = DwellRules.dayKey(now)
        val asked = settings.dwellAsked().toMutableMap()
        spots.filter { it.id in stayedIds }.forEach { anchor ->
            val group = DwellRules.atStation(anchor, spots)
            if (DwellRules.askedToday(group, asked, today)) return@forEach
            val lead = DwellRules.lead(group)?.let { byId[it.id] } ?: return@forEach
            notifier.notifyDwell(lead, group.mapNotNull { byId[it.id] }, DwellRules.kinds(group))
            group.forEach { asked[it.id] = today }
            settings.recordDwell(asked.filterValues { it == today }.keys, today)
            log.i("Dwell", "$source: asked at ${lead.id} (${group.size} to collect)")
        }
    }

    private fun alert(fix: Fix, items: List<Item>, source: String) {
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val byId = items.associateBy { it.id }
        val cands = items.map { Candidate(it.id, it.type, it.lat!!, it.lng!!) }
        val due = AlertRules.due(fix.lat, fix.lng, cands, settings.snapshot(), settings.lastAlerts(), now, hour).take(MAX_PER_CHECK)
        due.forEach { (c, m) -> byId[c.id]?.let { notifier.notifyNear(it, m, fix); log.d("Alert", "Alert for ${c.id} (${c.type}) at ${m.toInt()} m via $source") } }
        // Trip mode sends a position every few seconds: only geofence checks that alert nothing are written
        if (due.isEmpty() && source == "geofence") log.d("Alert", "geofence: ${items.size} items, none due (distance, kind, cooldown or quiet hours)")
        settings.recordAlerts(due.map { it.first.id }, now)
        if (due.isNotEmpty()) log.i("Alert", "$source: ${due.size} alerts, nearest ${due.first().second.toInt()} m")
    }

    companion object {
        /** A station with several things nearby should not flood the shade. */
        const val MAX_PER_CHECK = 3
    }
}

/** How near a get-off station an Ekitag must be to count as that station's (#138). */
internal const val EKITAG_AT_STATION_M = 300.0
