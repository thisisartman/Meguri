package io.github.thisisartman.collectibles.alerts

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.thisisartman.collectibles.MainActivity
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.BackgroundDownloads
import io.github.thisisartman.collectibles.data.UpdateCheck
import io.github.thisisartman.collectibles.data.UpdateInstall
import io.github.thisisartman.collectibles.ui.RegionDownloads
import io.github.thisisartman.collectibles.ui.RegionJob
import java.io.File
import javax.inject.Inject

/**
 * Background downloads' notifications (0.8.5): the live progress of the update and of region downloads under a new
 * quiet Downloads channel, and, under Updates, the update ready with Install (in place of Download), an install that
 * didn't go through, and a download that failed. Kept apart from [AlertNotifier] so its ids stay clear of the others.
 */
class DownloadNotifier(context: Context) {
    private val context = context.applicationContext
    private val nm = NotificationManagerCompat.from(this.context)
    private val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun canPost(): Boolean = nm.areNotificationsEnabled() &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun canPostUpdates(): Boolean = canPost() && NotifyPrefs.on(context, NotifyCategory.UPDATES)

    @Suppress("MissingPermission") // checked in canPost()
    private fun post(id: Int, n: Notification) {
        if (canPost()) nm.notify(id, n)
    }

    private fun page(): PendingIntent = PendingIntent.getActivity(context, CODE_PAGE, MainActivity.updateIntent(context, start = false), flags)

    private fun broadcast(action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code, Intent(context, DownloadReceiver::class.java).setAction(action), flags,
    )

    private fun version(tag: String) = tag.removePrefix("v")

    /**
     * A group of one, named as the Nearby stack names its loners (#414, NearbyStack.groupOf), so Android never bundles
     * these with another notification of Meguri into one card.
     */
    private fun alone(kind: String, id: Int) = "io.github.thisisartman.collectibles.ALONE.$kind.$id"

    /** The update downloading: "Downloading Meguri 0.8.6", "4.2 of 12.6 MB" over the bar, with Cancel. */
    fun progress(tag: String, done: Long, total: Long): Notification {
        val b = NotificationCompat.Builder(context, CH_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.dl_update_title, version(tag)))
            .setGroup(alone("JOB", UPDATE_PROGRESS_ID))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(page())
        val bar = BackgroundDownloads.bar(done, total)
        if (total in 1..done) {
            // Checking the download: a moving bar (a full one read as done, round 2)
            b.setContentText(context.getString(R.string.update_checking)).setProgress(bar.max, bar.progress, bar.moving)
        } else {
            b.setContentText(
                if (total > 0) context.getString(R.string.dl_progress, BackgroundDownloads.mb(done), BackgroundDownloads.mb(total)) else null,
            ).setProgress(bar.max, bar.progress, bar.moving)
                .addAction(0, context.getString(R.string.cancel), broadcast(DownloadReceiver.ACTION_CANCEL_UPDATE, CODE_CANCEL_UPDATE))
        }
        return b.build()
    }

    fun showProgress(tag: String, done: Long, total: Long) = post(UPDATE_PROGRESS_ID, progress(tag, done, total))

    /** Install automatically handed the update to Android: "Installing Meguri 0.8.6…". */
    fun installing(tag: String) = post(
        UPDATE_PROGRESS_ID,
        NotificationCompat.Builder(context, CH_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.dl_installing, version(tag)))
            .setGroup(alone("JOB", UPDATE_PROGRESS_ID))
            .setProgress(0, 0, true).setOngoing(true).setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(page())
            .build(),
    )

    fun cancelProgress() = nm.cancel(UPDATE_PROGRESS_ID)

    /** The update is downloaded and checked: the Updates notification comes back with Install in place of Download. */
    fun ready(tag: String, file: File) {
        val install = if (context.packageManager.canRequestPackageInstalls()) {
            PendingIntent.getActivity(context, CODE_INSTALL, UpdateInstall.installerIntent(context, file), flags)
        } else {
            // Not allowed to install apps yet: the update page, where Install leads to the setting (Android asks once)
            page()
        }
        ready(tag, install, context.getString(R.string.dl_ready_text))
    }

    /**
     * Android wants a tap to confirm the automatic install: Android 11 and older, another app holding update ownership,
     * or a second install soon after one (Android's silent-update throttle).
     */
    fun confirm(tag: String, confirm: Intent) =
        ready(tag, PendingIntent.getActivity(context, CODE_INSTALL, confirm, flags), context.getString(R.string.dl_ready_text))

    /** The automatic install didn't go through: Install opens Android's installer, as by hand. */
    fun installFailed(tag: String, file: File) {
        val install = PendingIntent.getActivity(context, CODE_INSTALL, UpdateInstall.installerIntent(context, file), flags)
        ready(tag, install, context.getString(R.string.dl_install_failed))
    }

    private fun ready(tag: String, install: PendingIntent, text: String) {
        cancelProgress()
        cancelFailed()
        if (!canPostUpdates()) return
        val title = context.getString(R.string.dl_ready_title, version(tag))
        post(
            AlertNotifier.UPDATE_ID,
            NotificationCompat.Builder(context, AlertNotifier.CH_UPDATES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setGroup(alone("UPDATE", AlertNotifier.UPDATE_ID))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(page())
                .addAction(0, context.getString(R.string.update_install), install)
                .setAutoCancel(true)
                .build(),
        )
    }

    /**
     * The background download failed (round 2): "Couldn't download Meguri 0.8.6" with Retry, which continues from where
     * it stopped; no Retry for an update signed unlike the app. On the quiet Downloads channel, where its progress was
     * (no channel is made louder), under an id of its own so the job ending never takes it away; the update page says
     * the same, with Retry.
     */
    fun downloadFailed(tag: String, why: UpdateInstall.Why) {
        cancelProgress()
        val text = context.getString(
            when (why) {
                UpdateInstall.Why.DOWNLOAD -> R.string.dl_retry_text
                UpdateInstall.Why.CHECK -> R.string.update_failed_check
                UpdateInstall.Why.NOT_THIS_APP -> R.string.update_failed_signature
            },
        )
        val b = NotificationCompat.Builder(context, CH_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.dl_failed_title, version(tag)))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setGroup(alone("FAILED", UPDATE_FAILED_ID))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(page())
            .setAutoCancel(true)
        if (BackgroundDownloads.retryable(why)) b.addAction(0, context.getString(R.string.dl_retry), downloadAction(context))
        post(UPDATE_FAILED_ID, b.build())
    }

    fun cancelFailed() = nm.cancel(UPDATE_FAILED_ID)

    /**
     * A region download failed in the background (Poco pass 5: only the update had this): "Couldn't download Niigata",
     * "Retry continues where it stopped", with Retry, which queues every region named again. The jobs travel in the
     * Retry intent, so it still works after Android closed Meguri. On the quiet Downloads channel, like the update's,
     * under an id of its own.
     */
    fun regionsFailed(names: String, jobs: List<RegionJob>) {
        val text = context.getString(R.string.dl_retry_text)
        val retry = PendingIntent.getBroadcast(
            context, CODE_RETRY_REGIONS,
            Intent(context, DownloadReceiver::class.java).setAction(DownloadReceiver.ACTION_RETRY_REGIONS)
                .putStringArrayListExtra(DownloadReceiver.EXTRA_REGIONS, retryExtra(jobs)),
            flags,
        )
        post(
            REGIONS_FAILED_ID,
            NotificationCompat.Builder(context, CH_DOWNLOADS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.dl_region_failed_title, names))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setGroup(alone("FAILED", REGIONS_FAILED_ID))
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setContentIntent(PendingIntent.getActivity(context, CODE_CATALOGUE, MainActivity.catalogueIntent(context), flags))
                .addAction(0, context.getString(R.string.dl_retry), retry)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun cancelRegionsFailed() = nm.cancel(REGIONS_FAILED_ID)

    /**
     * After Install automatically installed an update with no Install tap (round 2): "Meguri updated to 0.8.6", "Tap to
     * see what's new"; the tap opens Meguri, which shows What's new for the version.
     */
    fun updated(version: String) {
        if (!canPostUpdates()) return
        post(
            AlertNotifier.UPDATE_ID,
            NotificationCompat.Builder(context, AlertNotifier.CH_UPDATES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.dl_updated_title, version.removePrefix("v")))
                .setContentText(context.getString(R.string.dl_updated_text))
                .setGroup(alone("UPDATE", AlertNotifier.UPDATE_ID))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(PendingIntent.getActivity(context, CODE_UPDATED, MainActivity.launchIntent(context), flags))
                .setAutoCancel(true)
                .build(),
        )
    }

    /**
     * Download tapped on mobile data with Meguri closed (round 2): "Download on mobile data?", "Meguri 0.8.6, 12.6 MB",
     * with Download (now) and Wait for Wi-Fi. It takes the new-version notification's place.
     */
    fun askMobileData(tag: String, bytes: Long) {
        if (!canPostUpdates()) return
        post(
            AlertNotifier.UPDATE_ID,
            NotificationCompat.Builder(context, AlertNotifier.CH_UPDATES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.dl_metered_title))
                .setContentText(context.getString(R.string.dl_metered_note, version(tag), BackgroundDownloads.mb(bytes)))
                .setGroup(alone("UPDATE", AlertNotifier.UPDATE_ID))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(page())
                .addAction(0, context.getString(R.string.update_download_action), broadcast(DownloadReceiver.ACTION_DOWNLOAD_METERED, CODE_DOWNLOAD_METERED))
                .addAction(0, context.getString(R.string.dl_wait_wifi), broadcast(DownloadReceiver.ACTION_WAIT_WIFI, CODE_WAIT_WIFI))
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Region downloads and card pictures: "Downloading Tokyo", "45%, 2 more waiting", with Cancel for regions. */
    fun packs(line: BackgroundDownloads.PackLine?, regionName: String?): Notification {
        val b = NotificationCompat.Builder(context, CH_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setGroup(alone("JOB", PACKS_PROGRESS_ID))
            .setContentIntent(PendingIntent.getActivity(context, CODE_CATALOGUE, MainActivity.catalogueIntent(context), flags))
        when {
            line == null -> b.setContentTitle(context.getString(R.string.dl_regions_title)).setProgress(0, 0, true)
            line.cards != null -> b.setContentTitle(context.getString(R.string.dl_cards_title))
                .setContentText(context.getString(R.string.dl_cards_text, line.cards.first, line.cards.second))
                .setProgress(100, line.percent, line.cards.second == 0)
            else -> {
                b.setContentTitle(if (regionName != null) context.getString(R.string.dl_region_title, regionName) else context.getString(R.string.dl_regions_title))
                    .setContentText(
                        if (line.waiting > 0) context.resources.getQuantityString(R.plurals.dl_region_waiting, line.waiting, line.percent, line.waiting)
                        else context.getString(R.string.dl_percent, line.percent),
                    )
                    .setProgress(100, line.percent, regionName == null)
                    .addAction(0, context.getString(R.string.cancel), broadcast(DownloadReceiver.ACTION_CANCEL_PACKS, CODE_CANCEL_PACKS))
            }
        }
        return b.build()
    }

    fun showPacks(line: BackgroundDownloads.PackLine?, regionName: String?) = post(PACKS_PROGRESS_ID, packs(line, regionName))

    fun cancelPacks() = nm.cancel(PACKS_PROGRESS_ID)

    companion object {
        /** Progress of the update and of region downloads (0.8.5); quiet, like Updates. */
        const val CH_DOWNLOADS = "downloads"
        /** Below every item's id (16 and up), clear of [AlertNotifier]'s 1 to 14. */
        const val UPDATE_PROGRESS_ID = 9
        const val PACKS_PROGRESS_ID = 11
        /**
         * A failed update download, with Retry (round 2): apart from the job's own id, which goes when the job ends.
         * 3 is free below every item's id (1 trip, 4 nudge, 8 to 15 taken).
         */
        const val UPDATE_FAILED_ID = 3
        /** A failed region download, with Retry (Poco pass 5); 2 is free below every item's id, like 3. */
        const val REGIONS_FAILED_ID = 2
        private const val CODE_RETRY_REGIONS = 210
        private const val CODE_UPDATED = 207
        private const val CODE_DOWNLOAD_METERED = 208
        private const val CODE_WAIT_WIFI = 209
        private const val CODE_PAGE = 201
        private const val CODE_INSTALL = 202
        private const val CODE_CANCEL_UPDATE = 203
        private const val CODE_CANCEL_PACKS = 204
        private const val CODE_CATALOGUE = 205
        private const val CODE_DOWNLOAD = 206

        fun createChannel(m: NotificationManager, context: Context) {
            m.createNotificationChannel(
                NotificationChannel(CH_DOWNLOADS, context.getString(R.string.channel_downloads), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_downloads_sub); setShowBadge(false) },
            )
        }

        /** The regions Retry queues again, with their maps, as the notification carries them ("新潟県|1"). */
        fun retryExtra(jobs: List<RegionJob>): ArrayList<String> = ArrayList(BackgroundDownloads.encodeWifiJobs(jobs.map { it.prefecture to it.withMap }))

        fun retryJobs(extra: List<String>?): List<RegionJob> =
            BackgroundDownloads.decodeWifiJobs(extra.orEmpty().toSet()).map { (p, m) -> RegionJob(p, m) }

        /** Download in the new-version notification with Background downloads on: starts it with Meguri closed. */
        fun downloadAction(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, CODE_DOWNLOAD, Intent(context, DownloadReceiver::class.java).setAction(DownloadReceiver.ACTION_DOWNLOAD_UPDATE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Download and Cancel in the notifications above. */
@AndroidEntryPoint
class DownloadReceiver : BroadcastReceiver() {
    @Inject lateinit var regions: RegionDownloads

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // Download, and Retry after a failure; on mobile data it asks first (round 2). The question's own Download
            // and Wait for Wi-Fi come back here as the two actions after it
            ACTION_DOWNLOAD_UPDATE, ACTION_DOWNLOAD_METERED, ACTION_WAIT_WIFI -> {
                UpdateCheck.refreshNote(context)
                val release = UpdateCheck.available.value
                val apk = release?.apk
                val notifier = DownloadNotifier(context)
                notifier.cancelFailed()
                val metered = context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
                if (release != null && apk != null && intent.action == ACTION_DOWNLOAD_UPDATE && BackgroundDownloads.askMobileData(metered)) {
                    notifier.askMobileData(release.tag, apk.size)
                } else if (release != null && apk != null) {
                    // The new-version notification goes: the progress notification takes its place
                    NotificationManagerCompat.from(context).cancel(AlertNotifier.UPDATE_ID)
                    UpdateInstall.start(context, release, waitForWifi = intent.action == ACTION_WAIT_WIFI)
                } else {
                    context.startActivity(MainActivity.updateIntent(context, start = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            ACTION_CANCEL_UPDATE -> {
                UpdateInstall.cancel(context)
                DownloadNotifier(context).cancelProgress()
            }
            ACTION_CANCEL_PACKS -> regions.cancelAll()
            ACTION_RETRY_REGIONS -> {
                DownloadNotifier(context).cancelRegionsFailed()
                regions.retry(DownloadNotifier.retryJobs(intent.getStringArrayListExtra(EXTRA_REGIONS)))
            }
        }
    }

    companion object {
        const val ACTION_DOWNLOAD_UPDATE = "io.github.thisisartman.collectibles.DOWNLOAD_UPDATE"
        const val ACTION_CANCEL_UPDATE = "io.github.thisisartman.collectibles.CANCEL_UPDATE"
        const val ACTION_CANCEL_PACKS = "io.github.thisisartman.collectibles.CANCEL_PACKS"
        const val ACTION_DOWNLOAD_METERED = "io.github.thisisartman.collectibles.DOWNLOAD_METERED"
        const val ACTION_WAIT_WIFI = "io.github.thisisartman.collectibles.WAIT_WIFI"
        const val ACTION_RETRY_REGIONS = "io.github.thisisartman.collectibles.RETRY_REGIONS"
        const val EXTRA_REGIONS = "regions"
    }
}
