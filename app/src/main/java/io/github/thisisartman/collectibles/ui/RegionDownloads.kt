package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.BackgroundDownloads
import io.github.thisisartman.collectibles.data.PackIndex
import io.github.thisisartman.collectibles.data.RegionPacks
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Region downloads one at a time (#321): a download, Download all and Update all all join one queue, and each region
 * goes through [RegionPacks.install] in turn. It lives as long as the app, so leaving Settings neither stops the queue
 * nor loses what the rows show.
 */
@Singleton
class RegionDownloads @Inject constructor(
    private val packs: RegionPacks,
    private val work: SettingsWork,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) {
    /** The pack index: the last one read, then refreshed from the server when Catalogue opens. */
    val index = MutableStateFlow<PackIndex?>(packs.cachedIndex())
    /** True while the index is being read; false with no index means no connection. */
    val indexLoading = MutableStateFlow(false)
    /** The prefecture downloading and how far (0 to 1), or null. */
    val progress = MutableStateFlow<Pair<String, Float>?>(null)
    /** The last prefecture whose download failed, said once on the page. */
    val error = MutableStateFlow<String?>(null)

    private val _queue = MutableStateFlow(RegionQueue())
    val queue: StateFlow<RegionQueue> = _queue.asStateFlow()

    @Volatile private var stopRunning = false
    private var runner: Job? = null

    fun refreshIndex() = work.launch {
        indexLoading.value = true
        packs.fetchIndex()?.let { index.value = it }
        indexLoading.value = false
    }

    private val _failed = MutableStateFlow<Map<String, RegionJob>>(emptyMap())
    /**
     * Every region whose last download failed, with the job Retry runs again (0.8.5). All of them, not only the last
     * (Poco pass 5: the region downloading when the server dropped lost its Retry to the one waiting behind it).
     */
    val failed: StateFlow<Map<String, RegionJob>> = _failed.asStateFlow()

    /** True while the queue runs in the background (Background downloads, or Wi-Fi jobs): a failure is notified. */
    @Volatile private var background = false

    private fun setFailed(now: Map<String, RegionJob>) {
        _failed.value = now
        // The page's line names the latest failure still standing
        error.value = now.keys.lastOrNull()
        val notifier = io.github.thisisartman.collectibles.alerts.DownloadNotifier(context)
        if (now.isEmpty()) notifier.cancelRegionsFailed()
    }

    /** Retry in the failure notification: every region that failed, queued again as the notification named them. */
    fun retry(jobs: List<RegionJob>) = add(jobs, keepAlive = true)

    /** The region was removed from this phone: it no longer offers Retry. */
    fun forget(prefecture: String) {
        if (prefecture in _failed.value) setFailed(_failed.value - prefecture)
    }

    /**
     * Adds [jobs] to the queue and starts it when idle. With [keepAlive] (Background downloads on, or jobs that waited
     * for Wi-Fi) a foreground job keeps the queue going with Meguri closed.
     */
    fun add(jobs: List<RegionJob>, keepAlive: Boolean = BackgroundDownloads.on(context)) {
        if (jobs.isEmpty()) return
        setFailed(CatalogueRegions.afterAdd(_failed.value, jobs))
        if (keepAlive) background = true
        // Download now, for a region that was waiting for Wi-Fi
        val names = jobs.map { it.prefecture }.toSet()
        val wifi = BackgroundDownloads.wifiJobs(context)
        if (wifi.any { it.first in names }) setWifi(wifi.filter { it.first !in names })
        _queue.value = CatalogueRegions.add(_queue.value, jobs)
        if (runner?.isActive != true) runner = work.launch { drain() }
        if (keepAlive) io.github.thisisartman.collectibles.data.DownloadsWorker.enqueue(context)
    }

    /** Wait for Wi-Fi, at the mobile data question (0.8.5): the regions download by themselves on Wi-Fi. */
    fun waitForWifi(jobs: List<RegionJob>) {
        if (jobs.isEmpty()) return
        setWifi(BackgroundDownloads.addWifiJobs(BackgroundDownloads.wifiJobs(context), jobs.map { it.prefecture to it.withMap }))
    }

    /** Regions waiting for Wi-Fi, for their rows. */
    fun wifiWaiting(): Set<String> = BackgroundDownloads.wifiJobs(context).map { it.first }.toSet()

    private fun setWifi(jobs: List<Pair<String, Boolean>>) {
        BackgroundDownloads.setWifiJobs(context, jobs)
        if (jobs.isEmpty()) io.github.thisisartman.collectibles.data.RegionWifiWorker.cancel(context)
        else io.github.thisisartman.collectibles.data.RegionWifiWorker.enqueue(context)
    }

    /** Wi-Fi came: the regions that waited join the queue (called by [io.github.thisisartman.collectibles.data.RegionWifiWorker]). */
    fun startWifiJobs() {
        val jobs = BackgroundDownloads.wifiJobs(context).map { RegionJob(it.first, it.second) }
        BackgroundDownloads.setWifiJobs(context, emptyList())
        add(jobs, keepAlive = true)
    }

    /** Stops the region downloading and empties the queue (Cancel in the notification). */
    fun cancelAll() {
        _queue.value.waiting.forEach { cancel(it.prefecture) }
        _queue.value.running?.let { cancel(it.prefecture) }
    }

    /** Takes a waiting region out of the queue, or stops the one downloading (what it already installed stays). */
    fun cancel(prefecture: String) {
        if (CatalogueRegions.stopsRunning(_queue.value, prefecture)) stopRunning = true
        _queue.value = CatalogueRegions.cancel(_queue.value, prefecture)
        val wifi = BackgroundDownloads.wifiJobs(context)
        if (wifi.any { it.first == prefecture }) setWifi(wifi.filter { it.first != prefecture })
    }

    private suspend fun drain() {
        while (true) {
            _queue.value = CatalogueRegions.next(_queue.value)
            val job = _queue.value.running ?: break
            stopRunning = false
            val idx = index.value
            if (idx != null) {
                val chosen = CatalogueRegions.packsFor(job, idx, packs.installed.value)
                progress.value = job.prefecture to 0f
                val result = packs.install(chosen, stop = { stopRunning }) { done, total ->
                    progress.value = job.prefecture to (if (total > 0) done.toFloat() / total else 1f)
                }
                val run = when {
                    result.isSuccess -> RegionRun.DONE
                    result.exceptionOrNull() is RegionPacks.Stopped -> RegionRun.STOPPED
                    else -> RegionRun.FAILED
                }
                // The queue goes on to the next region: a dropped server fails it too, and its row says so as well
                setFailed(CatalogueRegions.afterRun(_failed.value, job, run))
                if (run == RegionRun.FAILED && background) notifyFailed()
            }
            progress.value = null
        }
        background = false
    }

    /** "Couldn't download Niigata" with Retry, on the Downloads channel (0.8.5, like the update's failure). */
    private fun notifyFailed() {
        val jobs = _failed.value.values.toList()
        if (jobs.isEmpty()) return
        val ja = context.resources.configuration.locales[0]?.language == "ja"
        val names = jobs.map { j ->
            if (ja) j.prefecture else index.value?.packs?.firstOrNull { it.prefecture == j.prefecture }?.prefectureEn?.ifBlank { null } ?: j.prefecture
        }
        io.github.thisisartman.collectibles.alerts.DownloadNotifier(context).regionsFailed(names.joinToString(if (ja) "、" else ", "), jobs)
    }
}
