package io.github.thisisartman.collectibles.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.thisisartman.collectibles.MainActivity
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.location.Fix
import io.github.thisisartman.collectibles.ui.HERE_M
import io.github.thisisartman.collectibles.ui.formatDistance
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Alert notifications with Done, Photo and Dismiss (FR-12, M4); the Trip mode notification. */
@Singleton
class AlertNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val nm = NotificationManagerCompat.from(context)

    fun createChannels() {
        val m = context.getSystemService(NotificationManager::class.java) ?: return
        // The four categories (#228), named as in Settings › Notifications; the ids stay, so earlier choices in the
        // phone's settings are kept
        m.createNotificationChannel(
            NotificationChannel(CH_ALERTS, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = context.getString(R.string.alerts_channel_sub) },
        )
        // A fresh id, so phones that had the quiet photo-hint channel get this one's importance; the old one goes
        m.deleteNotificationChannel(OLD_CH_PHOTOS)
        m.createNotificationChannel(
            NotificationChannel(CH_PHOTOS, context.getString(R.string.channel_suggestions), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.channel_suggestions_sub); setShowBadge(false) },
        )
        m.createNotificationChannel(
            NotificationChannel(CH_UPDATES, context.getString(R.string.channel_updates), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.channel_updates_sub) },
        )
        m.createNotificationChannel(
            NotificationChannel(CH_TRIP, context.getString(R.string.trip_channel), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.trip_channel_sub); setShowBadge(false) },
        )
        m.createNotificationChannel(
            NotificationChannel(CH_DATA, context.getString(R.string.channel_backups), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.job_channel_sub); setShowBadge(false) },
        )
        // Progress of background downloads (0.8.5)
        DownloadNotifier.createChannel(m, context)
        // The weekly backup's failure sounds once (Poco check, 2027-01-02); the Backups switch still governs it
        m.createNotificationChannel(
            NotificationChannel(BackupNotices.FAILED_CHANNEL, context.getString(R.string.channel_backup_failed), BackupNotices.FAILED_IMPORTANCE)
                .apply { description = context.getString(R.string.channel_backup_failed_sub) },
        )
    }

    fun canPost(): Boolean = nm.areNotificationsEnabled() &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Allowed by the phone and by its category's switch in Settings › Notifications (#228). */
    fun canPost(category: NotifyCategory): Boolean = canPost() && NotifyPrefs.on(context, category)

    /** Names follow the app's own language (English mode shows romaji, as everywhere else). */
    internal fun nameOf(item: Item): String {
        val ja = context.resources.configuration.locales[0]?.language == "ja"
        return if (ja) item.nameJa else item.nameRomaji ?: item.nameJa
    }

    private fun typeLabel(type: ItemType): String = context.getString(
        when (type) {
            ItemType.MANHOLE_CARD -> R.string.type_manhole
            ItemType.GOSHUIN -> R.string.type_goshuin
            ItemType.EKI_STAMP -> R.string.type_eki
            ItemType.EKITAG -> R.string.type_ekitag
            ItemType.CUSTOM -> R.string.type_custom
            ItemType.DAM_CARD -> R.string.type_dam
            ItemType.PLACE -> R.string.type_place
            ItemType.MUSEUM_STAMP -> R.string.type_museum
            ItemType.ROADSIDE_STATION -> R.string.type_roadside
            ItemType.PLACE_CARD -> R.string.type_place_card
            ItemType.FERRY_STAMP -> R.string.type_ferry
        },
    )

    /** Same wording as the screens: "here" under 25 m, then metres, then kilometres. */
    private fun distance(m: Double): String = formatDistance(m).let { (res, v) -> context.getString(res, v) }

    fun notifyNear(item: Item, meters: Double, fix: Fix?) {
        if (!canPost(NotifyCategory.ALERTS)) return
        val id = notificationId(item.id)
        val open = PendingIntent.getActivity(
            context, id, MainActivity.openItemIntent(context, item.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Collect works from the lock screen without opening Meguri (#241, owner 2026-11-29); the Collected notification
        // that replaces this one opens the place page on a tap, for photos
        val collect = broadcast(AlertReceiver.ACTION_DONE, id + 1) {
            putExtra(AlertReceiver.EXTRA_ITEM, item.id)
            if (fix != null) {
                putExtra(AlertReceiver.EXTRA_LAT, fix.lat); putExtra(AlertReceiver.EXTRA_LNG, fix.lng)
                putExtra(AlertReceiver.EXTRA_TIME, fix.timeMs)
                fix.accuracyM?.let { putExtra(AlertReceiver.EXTRA_ACC, it) }
            }
        }
        val dismiss = broadcast(AlertReceiver.ACTION_DISMISS, id + 3) { putExtra(AlertReceiver.EXTRA_ITEM, item.id) }
        val where = listOfNotNull(item.placeName?.takeIf { it != item.nameJa }, item.hoursText).joinToString(", ")
        val text = if (meters < HERE_M) context.getString(R.string.alert_text_here, typeLabel(item.type))
        else context.getString(R.string.alert_text, typeLabel(item.type), distance(meters))
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(nameOf(item))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (where.isEmpty()) text else "$text\n$where"))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.alert_done), collect)
            .addAction(0, context.getString(R.string.alert_dismiss), dismiss)
            .stack(NearbyStack.Kind.NEAR, id)
            .build()
        post(id, n)
        NearbyStack.refresh(context, posted = id)
    }

    /**
     * A new camera photo taken near something still to get (M7): "Attach" puts it on that item, "Pick another" opens
     * the share screen with it. Quiet, on its own channel, so it can be turned off separately from alerts.
     */
    fun notifyPhoto(item: Item, photo: android.net.Uri, meters: Double) {
        if (!canPost(NotifyCategory.SUGGESTIONS)) return
        val id = notificationId("photo:" + photo)
        val attach = PendingIntent.getActivity(
            context, id + 1, MainActivity.attachIntent(context, item.id, photo), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pick = PendingIntent.getActivity(
            context, id + 2, MainActivity.shareOneIntent(context, photo), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.photo_hint_text, typeLabel(item.type), distance(meters))
        val n = NotificationCompat.Builder(context, CH_PHOTOS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.photo_hint_title, nameOf(item)))
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setContentIntent(pick)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.photo_hint_attach), attach)
            .addAction(0, context.getString(R.string.photo_hint_pick), pick)
            .stack(NearbyStack.Kind.PHOTO, id)
            .build()
        post(id, n)
    }

    /** Replaces the alert after Collect (#241): what was collected, Undo for a while (M4), and a tap opens the place page. */
    fun notifyLogged(item: Item, findId: String) {
        if (!canPost()) return
        val id = notificationId(item.id)
        val open = PendingIntent.getActivity(
            context, id + 5, MainActivity.openItemIntent(context, item.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val undo = broadcast(AlertReceiver.ACTION_UNDO, id + 4) {
            putExtra(AlertReceiver.EXTRA_ITEM, item.id); putExtra(AlertReceiver.EXTRA_FIND, findId)
        }
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.alert_logged, nameOf(item)))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setTimeoutAfter(UNDO_WINDOW_MS)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.undo), undo)
            .stack(NearbyStack.Kind.LOGGED, id)
            .build()
        post(id, n)
        NearbyStack.refresh(context, posted = id)
    }

    fun cancel(itemId: String) {
        val id = notificationId(itemId)
        nm.cancel(id)
        NearbyStack.refresh(context, removed = listOf(id))
    }

    /**
     * Puts a Nearby alert in the stack (#363, option B): the summary counts it, and swiping it away updates the count.
     * Other kinds stay on their own, each in a group of one, so Android does not bundle them into one card
     * ([NearbyStack.groupOf], owner 2027-01-01).
     */
    private fun NotificationCompat.Builder.stack(kind: NearbyStack.Kind, id: Int): NotificationCompat.Builder {
        if (NearbyStack.group(kind) == null) return setGroup(NearbyStack.groupOf(kind, id))
        return setGroup(NearbyStack.groupOf(kind, id)).setDeleteIntent(broadcast(AlertReceiver.ACTION_GONE, id + 7) { putExtra(AlertReceiver.EXTRA_ID, id) })
    }

    /**
     * Two minutes at a station (board 11): "You are at Asakadai Station / Available to collect: Ekitag & Stamp". It takes
     * the arrival alert's place (the station's alerts are cleared, this one goes where the station's own would be).
     * Collect opens the station page, where a chip collects; nothing is saved from here. Dismiss closes it.
     */
    fun notifyDwell(station: Item, group: List<Item>, kinds: List<ItemType>) {
        if (!canPost(NotifyCategory.ALERTS) || kinds.isEmpty()) return
        val id = notificationId(station.id)
        group.forEach { if (it.id != station.id) cancel(it.id) }
        val open = PendingIntent.getActivity(
            context, id + 6, MainActivity.openItemIntent(context, station.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismiss = broadcast(AlertReceiver.ACTION_DISMISS, id + 3) { putExtra(AlertReceiver.EXTRA_ITEM, station.id) }
        val names = kinds.map { context.getString(if (it == ItemType.EKITAG) R.string.type_ekitag else R.string.dwell_stamp) }
        val what = if (names.size == 2) context.getString(R.string.dwell_two, names[0], names[1]) else names.first()
        val title = context.getString(R.string.dwell_title, nameOf(station))
        val text = context.getString(R.string.dwell_text, what)
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.alert_done), open)
            .addAction(0, context.getString(R.string.alert_dismiss), dismiss)
            .stack(NearbyStack.Kind.DWELL, id)
            .build()
        post(id, n)
        // On its own (owner, 2026-12-31): it takes the station's alert out of the stack
        NearbyStack.refresh(context, removed = group.map { notificationId(it.id) } + id)
    }

    /**
     * After a collect (#228): "Collected <name>. Take a photo of the place, or a selfie with it?", with Take photo
     * (the camera, the picture going on the newest find as its place photo) and Not now. One notification for a
     * whole [Nudge], updated as it grows; quiet after the first.
     */
    fun notifyNudge(n: Nudge) {
        if (!canPost(NotifyCategory.SUGGESTIONS)) return
        val take = PendingIntent.getActivity(
            context, NUDGE_ID + 1, MainActivity.placePhotoIntent(context, n.findId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notNow = broadcast(AlertReceiver.ACTION_NUDGE_DISMISS, NUDGE_ID + 2) {}
        val names = n.names.joinToString(context.getString(R.string.nudge_names_sep))
        val text = context.getString(R.string.nudge_text)
        val built = NotificationCompat.Builder(context, CH_PHOTOS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.nudge_title, names))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setOnlyAlertOnce(true)
            .setContentIntent(take)
            .setAutoCancel(true)
            .setTimeoutAfter(NUDGE_TIMEOUT_MS)
            .addAction(0, context.getString(R.string.nudge_take), take)
            .addAction(0, context.getString(R.string.nudge_not_now), notNow)
            .stack(NearbyStack.Kind.NUDGE, NUDGE_ID)
            .build()
        post(NUDGE_ID, built)
    }

    fun cancelNudge() = nm.cancel(NUDGE_ID)

    /**
     * A newer Meguri (#228, Updates). Only when Check for updates found one. A tap opens More with the update note;
     * Update starts the download there (owner, 2026-12-04: it opened the release page in the browser). [url] is kept
     * for a release with no APK, where the note's button opens the page.
     */
    @Suppress("UNUSED_PARAMETER")
    fun notifyUpdate(tag: String, url: String) {
        if (!canPost(NotifyCategory.UPDATES)) return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(context, UPDATE_ID, MainActivity.updateIntent(context, start = false), flags)
        // Download (0.8.5): with Background downloads on it downloads with Meguri closed; off, it opens the update page
        // and the download runs there, as before
        val start = if (io.github.thisisartman.collectibles.data.BackgroundDownloads.on(context) && io.github.thisisartman.collectibles.data.UpdateCheck.available.value?.apk != null) {
            DownloadNotifier.downloadAction(context)
        } else PendingIntent.getActivity(context, UPDATE_ID + 100, MainActivity.updateIntent(context, start = true), flags)
        val n = NotificationCompat.Builder(context, CH_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            // No "Tap to update.": the Update button says it (#363)
            .setContentTitle(context.getString(R.string.update_notify_title, tag.removePrefix("v")))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.update_download_action), start)
            .setAutoCancel(true)
            .stack(NearbyStack.Kind.UPDATE, UPDATE_ID)
            .build()
        post(UPDATE_ID, n)
    }

    private fun dataPage(code: Int): PendingIntent = PendingIntent.getActivity(
        context, code, MainActivity.pageIntent(context, BackupNotices.TAP_PAGE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * The weekly backup failed or lost its folder (#363): "Weekly backup" over one sentence ([BackupNotices.noticeText]),
     * on its own channel so it sounds once. A tap opens Data & backup. False when the phone or the Backups switch keeps
     * it from showing.
     */
    fun notifyBackupFailed(text: Int): Boolean {
        if (!canPost(NotifyCategory.BACKUPS)) return false
        val line = context.getString(text)
        val n = NotificationCompat.Builder(context, BackupNotices.FAILED_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.more_auto))
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(line))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setContentIntent(dataPage(BACKUP_FAILED_ID))
            .stack(NearbyStack.Kind.BACKUP, BACKUP_FAILED_ID)
            .setAutoCancel(true)
            .build()
        post(BACKUP_FAILED_ID, n)
        return true
    }

    fun cancelBackupFailed() = nm.cancel(BACKUP_FAILED_ID)

    /**
     * No backup for a while (#363): "No backup for 15 days" ([days]; null: never backed up, "No backup yet"), then
     * what to do, or with the weekly backup on but failing, its [problem]. A tap opens Data & backup.
     */
    fun notifyBackupReminder(days: Int?, problem: Int?): Boolean {
        if (!canPost(NotifyCategory.BACKUPS)) return false
        val title = if (days == null) context.getString(R.string.backup_remind_never)
        else context.resources.getQuantityString(R.plurals.backup_remind_days, days, days)
        val line = context.getString(problem ?: R.string.backup_remind_text)
        val n = NotificationCompat.Builder(context, CH_DATA)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(line))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(dataPage(BACKUP_REMIND_ID))
            .stack(NearbyStack.Kind.BACKUP, BACKUP_REMIND_ID)
            .setAutoCancel(true)
            .build()
        post(BACKUP_REMIND_ID, n)
        return true
    }

    /**
     * Region pack updates found by the daily check (#394, Updates): "Catalogue updates: Saitama, Tokyo". A tap opens
     * Settings › Catalogue, where "Update all" is. One at a time: a newer list replaces it.
     */
    fun notifyPackUpdates(regions: List<io.github.thisisartman.collectibles.data.PackUpdateCheck.Region>) {
        if (!canPost(NotifyCategory.UPDATES) || regions.isEmpty()) return
        val ja = context.resources.configuration.locales[0]?.language == "ja"
        val names = io.github.thisisartman.collectibles.data.PackUpdateCheck.names(regions, ja, context.getString(R.string.nudge_names_sep))
        val open = PendingIntent.getActivity(
            context, PACKS_ID, MainActivity.catalogueIntent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = context.getString(R.string.packs_notify_title, names)
        val text = context.getString(R.string.packs_notify_text)
        val n = NotificationCompat.Builder(context, CH_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(title).bigText(text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .setAutoCancel(true)
            .stack(NearbyStack.Kind.UPDATE, PACKS_ID)
            .build()
        post(PACKS_ID, n)
    }

    /** "浦佐 → 新潟 until 23:59" when a route is planned for today. */
    fun tripRouteTitle(from: String, to: String, untilText: String): String = context.getString(R.string.trip_route_until, from, to, untilText)

    /** "Get off next: 浦佐, 2 km" for a station; a road stop on a drive is "Next stop: …" (0.8.3 check, 2026-12-14). */
    fun getOffText(id: String, stop: String, meters: Double): String = context.getString(
        if (io.github.thisisartman.collectibles.data.isRoadId(id)) R.string.trip_road_next else R.string.trip_get_off_next, stop, distance(meters),
    )

    /**
     * "Get off at 浦佐" (ergonomics review, finding 3): a sounding alert on the Alerts channel when the next stop to get
     * off at comes near, as the trip notification itself is silent. One at a time: a newer stop replaces it.
     */
    fun notifyGetOff(id: String, name: String, meters: Double) {
        if (!canPost(NotifyCategory.ALERTS)) return
        // A road stop is no item: its alert opens the app, and it is a stop on a drive, not a station to get off at
        val road = io.github.thisisartman.collectibles.data.isRoadId(id)
        val intent = if (road) MainActivity.launchIntent(context) else MainActivity.openItemIntent(context, id)
        val open = PendingIntent.getActivity(
            context, GET_OFF_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(if (road) R.string.trip_stop_here_at else R.string.get_off_title, name))
            .setContentText(context.getString(R.string.get_off_text, distance(meters)))
            .stack(NearbyStack.Kind.GET_OFF, GET_OFF_ID)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        post(GET_OFF_ID, n)
    }

    fun tripNotification(untilText: String, nearest: String?, title: String? = null): android.app.Notification {
        val open = PendingIntent.getActivity(context, 1, MainActivity.launchIntent(context), PendingIntent.FLAG_IMMUTABLE)
        val stop = broadcast(AlertReceiver.ACTION_STOP_TRIP, 2) {}
        return NotificationCompat.Builder(context, CH_TRIP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title ?: context.getString(R.string.trip_on_until, untilText))
            .setContentText(nearest ?: context.getString(R.string.trip_checking))
            .setStyle(NotificationCompat.BigTextStyle().bigText(nearest ?: context.getString(R.string.trip_checking)))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.trip_stop), stop)
            .stack(NearbyStack.Kind.TRIP, TRIP_ID)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun quietSuffix(text: String): String = context.getString(R.string.trip_quiet, text, String.format(Locale.US, "%02d:00", AlertSettings.QUIET_TO))

    fun nearestText(item: Item, meters: Double): String = context.getString(R.string.trip_nearest, nameOf(item), distance(meters))

    private fun broadcast(action: String, code: Int, extras: Intent.() -> Unit): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, AlertReceiver::class.java).setAction(action).apply(extras),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    @Suppress("MissingPermission") // checked in canPost()
    private fun post(id: Int, n: android.app.Notification) {
        if (canPost()) nm.notify(id, n)
    }

    companion object {
        const val CH_ALERTS = "alerts"
        const val CH_TRIP = "trip"
        const val CH_PHOTOS = "suggestions"
        /** The photo hints' channel before Suggestions (deleted at start). */
        const val OLD_CH_PHOTOS = "photo_hints"
        /** Back up now, Restore, Add from a backup and Add photos from a file (#217); the backup notices (#363). */
        const val CH_DATA = "backup_restore"
        /** A newer release (#228). */
        const val CH_UPDATES = "updates"
        const val TRIP_ID = 1
        /** The photo suggestion after a collect (#228), and its two buttons' codes; below every item's id (16 and up). */
        const val NUDGE_ID = 4
        const val UPDATE_ID = 8
        /** Region pack updates from the daily check (#394); below every item's id. */
        const val PACKS_ID = 10
        /** "Get off at …" on a planned route (ergonomics review, finding 3); below every item's id. */
        const val GET_OFF_ID = 12
        /** The weekly backup failed, and the reminder (#363); below every item's id, clear of the codes above. */
        const val BACKUP_FAILED_ID = 13
        const val BACKUP_REMIND_ID = 14
        /** A suggestion not acted on goes by itself after an hour: you have left the place by then. */
        const val NUDGE_TIMEOUT_MS = 60 * 60_000L
        const val UNDO_WINDOW_MS = 30_000L

        /** One notification per item; even numbers step by 8 so each item's PendingIntent codes stay apart. */
        fun notificationId(itemId: String): Int = (itemId.hashCode() and 0x0FFFFFFF) / 8 * 8 + 16
    }
}
