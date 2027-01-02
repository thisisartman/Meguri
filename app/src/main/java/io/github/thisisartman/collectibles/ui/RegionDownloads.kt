package io.github.thisisartman.collectibles.ui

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

    /** Adds [jobs] to the queue and starts it when idle. */
    fun add(jobs: List<RegionJob>) {
        if (jobs.isEmpty()) return
        error.value = null
        _queue.value = CatalogueRegions.add(_queue.value, jobs)
        if (runner?.isActive != true) runner = work.launch { drain() }
        // Background downloads (0.8.5): a foreground job keeps the queue going with Meguri closed
        if (io.github.thisisartman.collectibles.data.BackgroundDownloads.on(context)) io.github.thisisartman.collectibles.data.DownloadsWorker.enqueue(context)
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
                packs.install(chosen, stop = { stopRunning }) { done, total ->
                    progress.value = job.prefecture to (if (total > 0) done.toFloat() / total else 1f)
                }.onFailure { if (it !is RegionPacks.Stopped) error.value = job.prefecture }
            }
            progress.value = null
        }
    }
}
