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
        if (total in 1..done) {
            b.setContentText(context.getString(R.string.update_checking)).setProgress(1, 1, false)
        } else {
            val pct = if (total > 0) (done * 100 / total).toInt() else 0
            b.setContentText(
                if (total > 0) context.getString(R.string.dl_progress, BackgroundDownloads.mb(done), BackgroundDownloads.mb(total)) else null,
            ).setProgress(100, pct, total <= 0)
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

    /** Android wants a tap to confirm the automatic install (another app installed Meguri, or Android 11 and older). */
    fun confirm(tag: String, confirm: Intent) =
        ready(tag, PendingIntent.getActivity(context, CODE_INSTALL, confirm, flags), context.getString(R.string.dl_ready_text))

    /** The automatic install didn't go through: Install opens Android's installer, as by hand. */
    fun installFailed(tag: String, file: File) {
        val install = PendingIntent.getActivity(context, CODE_INSTALL, UpdateInstall.installerIntent(context, file), flags)
        ready(tag, install, context.getString(R.string.dl_install_failed))
    }

    private fun ready(tag: String, install: PendingIntent, text: String) {
        cancelProgress()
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

    /** The background download failed: the update page offers it again. */
    fun downloadFailed(tag: String, why: UpdateInstall.Why) {
        cancelProgress()
        if (!canPostUpdates()) return
        val text = context.getString(
            when (why) {
                UpdateInstall.Why.DOWNLOAD -> R.string.update_failed_download
                UpdateInstall.Why.CHECK -> R.string.update_failed_check
                UpdateInstall.Why.NOT_THIS_APP -> R.string.update_failed_signature
            },
        )
        post(
            AlertNotifier.UPDATE_ID,
            NotificationCompat.Builder(context, AlertNotifier.CH_UPDATES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.update_notify_title, version(tag)))
                .setContentText(text)
                .setGroup(alone("UPDATE", AlertNotifier.UPDATE_ID))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(page())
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
            ACTION_DOWNLOAD_UPDATE -> {
                UpdateCheck.refreshNote(context)
                val release = UpdateCheck.available.value
                if (release?.apk != null) {
                    // The new-version notification goes: the progress notification takes its place
                    NotificationManagerCompat.from(context).cancel(AlertNotifier.UPDATE_ID)
                    UpdateInstall.start(context, release)
                } else {
                    context.startActivity(MainActivity.updateIntent(context, start = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            ACTION_CANCEL_UPDATE -> {
                UpdateInstall.cancel(context)
                DownloadNotifier(context).cancelProgress()
            }
            ACTION_CANCEL_PACKS -> regions.cancelAll()
        }
    }

    companion object {
        const val ACTION_DOWNLOAD_UPDATE = "io.github.thisisartman.collectibles.DOWNLOAD_UPDATE"
        const val ACTION_CANCEL_UPDATE = "io.github.thisisartman.collectibles.CANCEL_UPDATE"
        const val ACTION_CANCEL_PACKS = "io.github.thisisartman.collectibles.CANCEL_PACKS"
    }
}
