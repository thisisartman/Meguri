package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Pack
import io.github.thisisartman.collectibles.data.PackIndex

/** One region download (#321): a prefecture's cards and stamps, and its offline map when [withMap]. */
data class RegionJob(val prefecture: String, val withMap: Boolean)

/** The download queue: the region downloading now, and the ones waiting their turn, in order. */
data class RegionQueue(val running: RegionJob? = null, val waiting: List<RegionJob> = emptyList()) {
    val isEmpty get() = running == null && waiting.isEmpty()
}

/** How a region's download ended. */
enum class RegionRun { DONE, FAILED, STOPPED }

/** What a region's row says (#321). */
enum class RegionState {
    /** Cards and stamps, and the map when the region has one. */
    DOWNLOADED,
    DOWNLOADED_NO_MAP,
    UPDATE_AVAILABLE,
    /** A download that stopped part way (#134): some main packs are missing. */
    PARTIAL,
    NOT_DOWNLOADED,
    /** Cards and stamps on this phone without a download: from before region downloads, or loaded from a file. */
    ON_PHONE,
    WAITING,
    DOWNLOADING,
    /** Wait for Wi-Fi was chosen at the mobile data question (0.8.5). */
    WAITING_WIFI,
    /** Its last download failed: Retry on the row (0.8.5). */
    FAILED,
}

/**
 * Settings › Catalogue as one list of regions (#321, owner 2026-12-01: regions, catalogues and card pictures "are all
 * essentially the same thing"). The pure parts, kept apart from Compose and Android so tests can use them.
 */
internal object CatalogueRegions {
    /**
     * The packs [job] downloads: the region's main packs and anything of it already here at an older version, and its
     * map when asked for (or already here and changed). A pack here at the same version is not fetched again (#134).
     */
    fun packsFor(job: RegionJob, index: PackIndex, installed: Map<String, String>): List<Pack> =
        index.of(job.prefecture).filter { p ->
            val wanted = if (p.isMap) job.withMap || p.id in installed else p.core || p.id in installed
            wanted && installed[p.id] != p.sha256
        }

    /**
     * What the page's header says is on this phone (round 6 on the phone: it stayed at 20 kB after updates, since a
     * catalogue pack's file goes once imported and only the index and maps were counted): every installed pack at its
     * size in [index], and the card pictures. Without an index, the files in the packs folder ([filesOnPhone]).
     */
    fun onPhoneBytes(index: PackIndex?, installed: Map<String, String>, filesOnPhone: Long, pictures: Long): Long {
        val packs = index?.packs ?: return filesOnPhone + pictures
        return packs.filter { it.id in installed }.sumOf { it.bytes } + pictures
    }

    /** The row's state from what is on the phone, before the queue is taken into account (the sort uses this). */
    fun baseState(packs: List<Pack>, installed: Map<String, String>, local: Boolean): RegionState {
        val have = packs.filter { it.id in installed }
        // On the phone from before region downloads (or the app's own copy), with a pack on the server: nothing records
        // which version is here, so the server's counts as newer (owner, 2026-12-22: "Should say updates available")
        if (have.isEmpty()) return when {
            !local -> RegionState.NOT_DOWNLOADED
            packs.any { !it.isMap && it.core } -> RegionState.UPDATE_AVAILABLE
            else -> RegionState.ON_PHONE
        }
        if (packs.any { !it.isMap && it.core && it.id !in installed }) return RegionState.PARTIAL
        if (have.any { installed[it.id] != it.sha256 }) return RegionState.UPDATE_AVAILABLE
        val map = packs.firstOrNull { it.isMap }
        return if (map != null && map.id !in installed) RegionState.DOWNLOADED_NO_MAP else RegionState.DOWNLOADED
    }

    /**
     * What a row with an update says instead of "Update available" (#394): the version on this phone ([known]) and
     * the server's, as "2.1" and "2.2". Null unless both are known, the server's is newer and a download of the region
     * is still on the phone ([installed]): after Remove, a version recorded before no longer says what is here.
     */
    fun versionChange(code: String?, index: PackIndex?, known: Map<String, String>, installed: Map<String, String>): Pair<String, String>? {
        code ?: return null
        val to = index?.regions?.get(code) ?: return null
        if (index.packs.none { it.code == code && it.id in installed }) return null
        val from = known[code] ?: return null
        if (!io.github.thisisartman.collectibles.data.Versions.isNewer(to, from)) return null
        return shortVersion(from) to shortVersion(to)
    }

    /** "2.1.0" as "2.1"; "2.1.3" stays. */
    fun shortVersion(version: String): String = if (version.count { it == '.' } == 2 && version.endsWith(".0")) version.removeSuffix(".0") else version

    /** The row's state: Downloading or Waiting while the queue holds it, else [base]. */
    fun state(prefecture: String, base: RegionState, queue: RegionQueue, wifi: Set<String> = emptySet(), failed: Set<String> = emptySet()): RegionState = when {
        queue.running?.prefecture == prefecture -> RegionState.DOWNLOADING
        queue.waiting.any { it.prefecture == prefecture } -> RegionState.WAITING
        prefecture in wifi -> RegionState.WAITING_WIFI
        prefecture in failed -> RegionState.FAILED
        else -> base
    }

    /**
     * The regions whose last download failed, each with the job Retry runs again (Poco pass 5: with one region
     * downloading and one waiting, a dropped server left only the last one with Retry). A failure is added; a region
     * that installed, or was stopped with Cancel, is taken out.
     */
    fun afterRun(failed: Map<String, RegionJob>, job: RegionJob, run: RegionRun): Map<String, RegionJob> = when (run) {
        RegionRun.FAILED -> failed - job.prefecture + (job.prefecture to job)
        RegionRun.DONE, RegionRun.STOPPED -> failed - job.prefecture
    }

    /** Regions queued again (Retry, Download) are no longer failed; the others keep their Retry. */
    fun afterAdd(failed: Map<String, RegionJob>, jobs: List<RegionJob>): Map<String, RegionJob> = failed - jobs.map { it.prefecture }.toSet()

    /** True when something of the region is on this phone. */
    fun onPhone(base: RegionState) = base != RegionState.NOT_DOWNLOADED

    /**
     * Regions on this phone first, then the rest, each group in the order given (the pack index lists them north to
     * south). A region keeps its place while it downloads, so rows don't jump as the queue moves.
     */
    fun sorted(prefectures: List<String>, base: (String) -> RegionState): List<String> =
        prefectures.sortedBy { if (onPhone(base(it))) 0 else 1 }

    /**
     * Download all: every region not fully here. A new one gets its map unless [metered] (RG2); one partly here gets
     * the rest, and keeps its map as it is. Card pictures are never in it: they stay a download you ask for.
     */
    fun downloadAll(index: PackIndex, installed: Map<String, String>, local: Set<String>, metered: Boolean): List<RegionJob> =
        index.prefectures.mapNotNull { pref ->
            when (baseState(index.of(pref), installed, pref in local)) {
                RegionState.NOT_DOWNLOADED -> RegionJob(pref, withMap = !metered && index.of(pref).any { it.isMap })
                RegionState.PARTIAL -> RegionJob(pref, withMap = false)
                else -> null
            }
        }

    /**
     * Update all: one job for each region with a newer file on the server, and for each region on the phone ([local])
     * with no record of its version, whose cards and stamps then come from the server.
     */
    fun updateAll(index: PackIndex, installed: Map<String, String>, local: Set<String> = emptySet()): List<RegionJob> =
        index.prefectures.filter { pref ->
            val packs = index.of(pref)
            packs.any { p -> installed[p.id]?.let { it != p.sha256 } == true } ||
                (pref in local && packs.none { it.id in installed } && packs.any { !it.isMap && it.core })
        }.map { RegionJob(it, withMap = false) }

    /** What a region's own Update button downloads, in bytes; 0 when it has nothing to update. */
    fun updateBytes(prefecture: String, index: PackIndex, installed: Map<String, String>, local: Set<String>): Long =
        updateAll(index, installed, local).filter { it.prefecture == prefecture }.let { bytes(it, index, installed) }

    /** Bytes [jobs] download. */
    fun bytes(jobs: List<RegionJob>, index: PackIndex, installed: Map<String, String>): Long =
        jobs.sumOf { j -> packsFor(j, index, installed).sumOf { it.bytes } }

    /**
     * Adds [jobs] to the end of the queue. A region already waiting is not added twice; asking for its map then adds
     * the map to the waiting job. A region downloading now without its map gets a second turn for the map.
     */
    fun add(queue: RegionQueue, jobs: List<RegionJob>): RegionQueue {
        val waiting = queue.waiting.toMutableList()
        for (j in jobs) {
            val i = waiting.indexOfFirst { it.prefecture == j.prefecture }
            val running = queue.running?.prefecture == j.prefecture
            when {
                i >= 0 -> if (j.withMap && !waiting[i].withMap) waiting[i] = waiting[i].copy(withMap = true)
                running -> if (j.withMap && queue.running?.withMap == false) waiting += j
                else -> waiting += j
            }
        }
        return queue.copy(waiting = waiting)
    }

    /** The next region's turn: the first waiting one starts, or the queue is empty. */
    fun next(queue: RegionQueue): RegionQueue =
        if (queue.waiting.isEmpty()) RegionQueue() else RegionQueue(queue.waiting.first(), queue.waiting.drop(1))

    /** Takes a waiting region out of the queue. The one downloading is stopped by the caller ([stopsRunning]). */
    fun cancel(queue: RegionQueue, prefecture: String): RegionQueue =
        queue.copy(waiting = queue.waiting.filterNot { it.prefecture == prefecture })

    fun stopsRunning(queue: RegionQueue, prefecture: String) = queue.running?.prefecture == prefecture
}
