package io.github.thisisartman.collectibles.data

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.thisisartman.collectibles.alerts.DownloadNotifier
import io.github.thisisartman.collectibles.debug.FileLog
import io.github.thisisartman.collectibles.ui.RegionDownloads
import io.github.thisisartman.collectibles.ui.SettingsWork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DownloadsEntryPoint {
    fun regions(): RegionDownloads
    fun work(): SettingsWork
    fun log(): FileLog
}

/**
 * The update's download with Background downloads on (0.8.5): a foreground job (data sync) with the live progress
 * notification, so it keeps going with Meguri closed. The release comes with the job, so it also runs after the app
 * was closed. If Android refuses the foreground notification (started from the background), it runs as a plain job.
 */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val tag get() = inputData.getString(KEY_TAG).orEmpty()
    private val notifier by lazy { DownloadNotifier(applicationContext) }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        ForegroundInfo(DownloadNotifier.UPDATE_PROGRESS_ID, notifier.progress(tag, 0, inputData.getLong(KEY_SIZE, -1L)), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    override suspend fun doWork(): Result {
        val log = EntryPointAccessors.fromApplication(applicationContext, DownloadsEntryPoint::class.java).log()
        val release = release(inputData) ?: return Result.failure()
        runCatching { setForeground(getForegroundInfo()) }.onFailure { log.i("Update", "Background download without its notification: ${it.javaClass.simpleName}") }
        var shownAt = 0L
        val end = withContext(Dispatchers.IO) {
            UpdateInstall.download(applicationContext, release, stop = { isStopped }) { done, total ->
                val now = System.currentTimeMillis()
                // Live, but not more than twice a second (Android drops faster updates)
                if (now - shownAt >= 500 || done >= total) { shownAt = now; notifier.showProgress(release.tag, done, total) }
            }
        }
        log.i("Update", "Background download of ${release.tag}: ${end?.javaClass?.simpleName ?: "cancelled"}")
        when (end) {
            is UpdateInstall.State.Ready -> UpdateInstall.finished(applicationContext, fromBackground = true, tag = release.tag)
            is UpdateInstall.State.Failed -> notifier.downloadFailed(release.tag, end.why)
            else -> notifier.cancelProgress()
        }
        return Result.success()
    }

    companion object {
        const val WORK = "update_download"
        private const val KEY_TAG = "tag"
        private const val KEY_PAGE = "page"
        private const val KEY_URL = "url"
        private const val KEY_SIZE = "size"
        private const val KEY_SHA = "sha256"

        /**
         * The download now, or with [wifiOnly] (Wait for Wi-Fi) once an unmetered network is there. It takes the place
         * of one already queued, so Download now is never held up by a download waiting for Wi-Fi.
         */
        fun enqueue(context: Context, release: UpdateCheck.Release, wifiOnly: Boolean = false) {
            val apk = release.apk ?: return
            val data = Data.Builder().putString(KEY_TAG, release.tag).putString(KEY_PAGE, release.url).putString(KEY_URL, apk.url)
                .putLong(KEY_SIZE, apk.size).putString(KEY_SHA, apk.sha256).build()
            val builder = OneTimeWorkRequestBuilder<UpdateDownloadWorker>().setInputData(data)
            // A job that waits for a network can't be expedited
            if (wifiOnly) builder.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            else builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, builder.build())
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK)

        private fun release(d: Data): UpdateCheck.Release? {
            val tag = d.getString(KEY_TAG) ?: return null
            val url = d.getString(KEY_URL)?.takeIf { it.startsWith(UpdateCheck.DOWNLOADS) } ?: return null
            val size = d.getLong(KEY_SIZE, -1L).takeIf { it > 0 } ?: return null
            return UpdateCheck.Release(tag, d.getString(KEY_PAGE).orEmpty(), UpdateCheck.Apk(url, size, d.getString(KEY_SHA)))
        }
    }
}

/**
 * Region downloads and card pictures with Background downloads on (0.8.5): they run in the app's own queue as
 * before, and this foreground job keeps Meguri alive while they do, with "Downloading Tokyo" and its progress in the
 * notification. It ends when the queue and the card pictures are done.
 */
class DownloadsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val notifier by lazy { DownloadNotifier(applicationContext) }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        ForegroundInfo(DownloadNotifier.PACKS_PROGRESS_ID, notifier.packs(null, null), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, DownloadsEntryPoint::class.java)
        val regions = deps.regions()
        val work = deps.work()
        running = true
        try {
            runCatching { setForeground(getForegroundInfo()) }.onFailure { deps.log().i("Packs", "Downloads kept without a notification: ${it.javaClass.simpleName}") }
            val ja = applicationContext.resources.configuration.locales[0]?.language == "ja"
            // Ends only when the queue is empty and no card pictures download, never between two regions
            combine(regions.progress, regions.queue, work.cardProgress) { p, q, cards ->
                if (BackgroundDownloads.keepAlive(true, !q.isEmpty, cards != null)) Busy(BackgroundDownloads.packLine(p, q.running?.prefecture, q.waiting.size, cards)) else null
            }
                .takeWhile { it != null }
                .conflate()
                .collect { busy ->
                    val line = busy?.line
                    val name = line?.region?.let { pref ->
                        if (ja) pref else regions.index.value?.packs?.firstOrNull { it.prefecture == pref }?.prefectureEn?.ifBlank { null } ?: pref
                    }
                    notifier.showPacks(line, name)
                    delay(500)
                }
        } finally {
            running = false
            notifier.cancelPacks()
        }
        return Result.success()
    }

    /** A line to show while something downloads (the line itself may be null for a moment). */
    private data class Busy(val line: BackgroundDownloads.PackLine?)

    companion object {
        const val WORK = "downloads"
        @Volatile private var running = false

        /** Keeps Meguri alive for the downloads that just started, unless a job already does. */
        fun enqueue(context: Context) {
            if (running) return
            val request = OneTimeWorkRequestBuilder<DownloadsWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
            // Appended, so a job that is just ending is followed by this one rather than kept in its place
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}

/**
 * Regions waiting for Wi-Fi (0.8.5, Wait for Wi-Fi at the mobile data question): when an unmetered network is there,
 * they join the region queue, kept going by [DownloadsWorker] whichever way Background downloads is. The regions are
 * kept in [BackgroundDownloads.wifiJobs], so their rows say so and Cancel on a row takes one out.
 */
class RegionWifiWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val regions = EntryPointAccessors.fromApplication(applicationContext, DownloadsEntryPoint::class.java).regions()
        withContext(Dispatchers.Main) { regions.startWifiJobs() }
        return Result.success()
    }

    companion object {
        const val WORK = "regions_wifi"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<RegionWifiWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            // The regions themselves are kept apart, so one job is enough however many regions wait
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
}
