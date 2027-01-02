package io.github.thisisartman.collectibles.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.thisisartman.collectibles.BuildConfig
import io.github.thisisartman.collectibles.alerts.AlertNotifier
import io.github.thisisartman.collectibles.alerts.BackupNotices
import io.github.thisisartman.collectibles.alerts.NotifyCategory
import io.github.thisisartman.collectibles.alerts.NotifyPrefs
import io.github.thisisartman.collectibles.alerts.Nudge
import io.github.thisisartman.collectibles.data.CollectionDao
import io.github.thisisartman.collectibles.data.DataJob
import io.github.thisisartman.collectibles.data.DataStep
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PackUpdateCheck
import io.github.thisisartman.collectibles.debug.DevMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * "Send test notification" (owner, 2027-01-01): in the dev app's Developer mode only, one row per notification Meguri
 * posts, so each can be seen and screenshotted on a phone. Every row goes through the app's own builder and channel
 * (AlertNotifier, NearbyStack, DataJobs), with places from the catalogue on the phone, so actions, taps and the Nearby
 * stack behave as shipped. English only, as it is never in the release build.
 */
object DevNotificationTests {
    /** Whether the section shows: only in the dev app (its id ends in .dev), never in the release build. */
    val shown: Boolean get() = gate(BuildConfig.DEBUG, BuildConfig.APPLICATION_ID)

    internal fun gate(debugBuild: Boolean, applicationId: String): Boolean = DevMode.devApp(debugBuild, applicationId)

    /** A find id no find has: Undo on the test Collected notification deletes nothing. */
    const val NO_FIND = "devnotif-sample-find"

    /** Places from the bundled Niigata catalogue (Joetsu Line and Shinkansen). */
    const val STATION = "浦佐駅"
    const val ROUTE_FROM = "越後湯沢駅"
    const val ROUTE_TO = "新潟駅"
    val NEARBY = listOf("長岡駅", "越後湯沢駅", "新潟駅")

    /** Saitama and Tokyo, as the region pack index names them. */
    val PACK_REGIONS = listOf(
        PackUpdateCheck.Region("JP-11", "埼玉県", "Saitama"),
        PackUpdateCheck.Region("JP-13", "東京都", "Tokyo"),
    )

    data class Samples(
        /** The station the two-minute alert, Get off and Collected are about: its stamp. */
        val station: Item?,
        /** The same station's Ekitag, when the phone has it. */
        val ekitag: Item?,
        /** Three different places for the Nearby stack. */
        val nearby: List<Item>,
        val routeFrom: Item?,
        val routeTo: Item?,
    )

    /** Picks the sample places from the items on the phone: the named catalogue stations first, then any. */
    internal fun pick(items: List<Item>): Samples {
        val placed = items.filter { it.lat != null && it.lng != null }
        val stamps = placed.filter { it.type == ItemType.EKI_STAMP }
        fun stamp(name: String) = stamps.firstOrNull { it.nameJa == name }
        val tags = placed.filter { it.type == ItemType.EKITAG }
        val station = stamp(STATION)
            ?: stamps.firstOrNull { s -> tags.any { it.nameJa == s.nameJa } }
            ?: stamps.firstOrNull()
        val ekitag = station?.let { s -> tags.firstOrNull { it.nameJa == s.nameJa } }
        val named = NEARBY.mapNotNull { stamp(it) }.filter { it.id != station?.id }
        val others = placed.filter { p -> p.id != station?.id && p.type != ItemType.EKITAG && named.none { it.nameJa == p.nameJa } }
            .distinctBy { it.nameJa }
        val nearby = (named + others).distinctBy { it.nameJa }.take(3)
        return Samples(station, ekitag, nearby, stamp(ROUTE_FROM), stamp(ROUTE_TO))
    }

    /** Why a row can't post now, or null when it can. */
    internal fun blocked(phoneAllows: Boolean, categoryOn: Boolean, hasSample: Boolean, other: String? = null): String? = when {
        !phoneAllows -> "Notifications are off for Meguri in the phone's settings"
        !categoryOn -> "Off in Settings › Notifications"
        !hasSample -> "No sample place: the catalogue isn't on the phone yet"
        else -> other
    }

    /** The sample run shown in the progress notification: "Backing up… 45 of 120 photos". */
    internal val SAMPLE_RUN = DataRun(DataJob.BACKUP, DataStep.PHOTOS, 45, 120)

    /** A finished restore: "Restore finished" over "97 finds", with the file's name opened out. */
    internal fun sampleDone(nowMs: Long) = DataResult(DataJob.RESTORE, true, nowMs, finds = 97, photos = 120, file = "meguri-backup-2026-12-31.zip")

    /** A failed backup: "Back up now" over "Failed …". */
    internal fun sampleFailed(nowMs: Long) = DataResult(DataJob.BACKUP, false, nowMs)

    /** Today at 23:59, for "until 23:59". */
    internal fun endOfDay(nowMs: Long): Long = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** The newest picture on the phone, for the photo suggestion's Attach and Pick another; null without photo access. */
    internal fun latestPhoto(context: Context): Uri? {
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED) return null
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
                if (c.moveToFirst()) ContentUris.withAppendedId(uri, c.getLong(0)) else null
            }
        }.getOrNull()
    }

    fun tripRunning(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        context.getSharedPreferences("alerts", Context.MODE_PRIVATE).getLong("trip_until", 0L) > nowMs
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DevNotificationEntryPoint {
    fun notifier(): AlertNotifier
    fun dataJobs(): DataJobs
    fun dao(): CollectionDao
}

/**
 * The rows, drawn with the screen's own row ([row]: title, line under it, enabled, tap). A row that can't post is
 * greyed out with the reason; the notification permission is never asked for from here.
 */
@Composable
@Suppress("MissingPermission") // every post is behind AlertNotifier.canPost()
fun DevNotificationRows(row: @Composable (title: String, sub: String, enabled: Boolean, onClick: () -> Unit) -> Unit) {
    if (!DevNotificationTests.shown) return
    val context = LocalContext.current
    val app = context.applicationContext
    val deps = remember { EntryPointAccessors.fromApplication(app, DevNotificationEntryPoint::class.java) }
    val notifier = deps.notifier()
    val scope = rememberCoroutineScope()
    var samples by remember { mutableStateOf<DevNotificationTests.Samples?>(null) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    // Read again on return from the phone's settings
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    LaunchedEffect(resumed) {
        withContext(Dispatchers.IO) {
            samples = DevNotificationTests.pick(deps.dao().allItems())
            photo = DevNotificationTests.latestPhoto(app)
        }
    }
    val s = samples
    val phone = remember(resumed) { notifier.canPost() }
    fun on(c: NotifyCategory) = NotifyPrefs.on(context, c)
    val now = System.currentTimeMillis()
    val nm = NotificationManagerCompat.from(app)

    @Composable
    fun test(title: String, sub: String, category: NotifyCategory?, hasSample: Boolean, other: String? = null, post: suspend () -> Unit) {
        val why = DevNotificationTests.blocked(phone, category?.let { on(it) } ?: true, hasSample, other)
        row(title, why ?: sub, why == null) { scope.launch { post() } }
    }

    SectionTitle("Send test notification")
    val st = s?.station
    test("Nearby alert", "${st?.let { notifier.nameOf(it) } ?: "A station"}, 180 m. Collect saves a real find", NotifyCategory.ALERTS, st != null) {
        notifier.notifyNear(st!!, 180.0, null)
    }
    val near = s?.nearby.orEmpty()
    test("Nearby stack", "3 places nearby: ${near.joinToString(", ") { notifier.nameOf(it) }}", NotifyCategory.ALERTS, near.size == 3) {
        // Apart, as the phone's list of shown notifications lags a moment behind and the summary counts from it
        listOf(120.0, 340.0, 800.0).zip(near).forEach { (m, item) -> notifier.notifyNear(item, m, null); delay(600) }
    }
    test("Collected, with Undo", "Undo deletes nothing (no real find)", null, st != null) {
        notifier.notifyLogged(st!!, DevNotificationTests.NO_FIND)
    }
    test("Two minutes at a station", "You are at ${st?.let { notifier.nameOf(it) } ?: "a station"}", NotifyCategory.ALERTS, st != null) {
        val tag = s?.ekitag
        val kinds = if (tag != null) listOf(ItemType.EKITAG, ItemType.EKI_STAMP) else listOf(ItemType.EKI_STAMP)
        notifier.notifyDwell(st!!, listOfNotNull(st, tag), kinds)
    }
    test("Get off", "Get off at ${st?.let { notifier.nameOf(it) } ?: "a station"}, 2 km", NotifyCategory.ALERTS, st != null) {
        notifier.notifyGetOff(st!!.id, notifier.nameOf(st), 2000.0)
    }
    val from = s?.routeFrom
    val to = s?.routeTo
    test(
        "Trip mode", "A planned route, until 23:59. Stop only clears it here", null, from != null && to != null && st != null,
        other = if (DevNotificationTests.tripRunning(context, now)) "Trip mode is on: its own notification is showing" else null,
    ) {
        val until = Dates.time(DevNotificationTests.endOfDay(System.currentTimeMillis()))
        val title = notifier.tripRouteTitle(notifier.nameOf(from!!), notifier.nameOf(to!!), until)
        val nearest = listOfNotNull(
            notifier.getOffText(st!!.id, notifier.nameOf(st), 2000.0),
            notifier.nearestText(s.ekitag ?: st, 350.0),
        ).joinToString("\n")
        if (notifier.canPost()) nm.notify(AlertNotifier.TRIP_ID, notifier.tripNotification(until, nearest, title))
    }
    test(
        "Photo suggestion", "With your newest photo", NotifyCategory.SUGGESTIONS, st != null,
        other = if (photo == null) "Needs photo access: Attach and Pick another use a real photo" else null,
    ) {
        notifier.notifyPhoto(st!!, photo!!, 60.0)
    }
    test("Take a photo, after collecting", "Take photo has no real find to go on", NotifyCategory.SUGGESTIONS, st != null) {
        notifier.notifyNudge(Nudge(listOf(DevNotificationTests.NO_FIND to notifier.nameOf(st!!)), null, null, System.currentTimeMillis()))
    }
    test("Meguri update", "Update starts a real download", NotifyCategory.UPDATES, true) {
        notifier.notifyUpdate("v0.8.6", "https://github.com/thisisartman/Meguri/releases")
    }
    test("Catalogue updates", "Catalogue updates: Saitama, Tokyo", NotifyCategory.UPDATES, true) {
        notifier.notifyPackUpdates(DevNotificationTests.PACK_REGIONS)
    }
    test("Weekly backup failed", "Opens Data & backup", NotifyCategory.BACKUPS, true) {
        notifier.notifyBackupFailed(BackupNotices.noticeText(null, io.github.thisisartman.collectibles.data.AutoBackup.Where.FOLDER))
    }
    test("Backup reminder", "No backup for ${BackupNotices.REMIND_AFTER_DAYS} days", NotifyCategory.BACKUPS, true) {
        notifier.notifyBackupReminder(BackupNotices.REMIND_AFTER_DAYS, null)
    }
    test("Backup reminder, never backed up", "No backup yet", NotifyCategory.BACKUPS, true) {
        notifier.notifyBackupReminder(null, null)
    }
    test("Backup in progress", "45 of 120 photos. Ongoing until cleared", NotifyCategory.BACKUPS, true) {
        if (notifier.canPost()) nm.notify(DataJobs.NOTIFICATION_ID, deps.dataJobs().progressNotification(DevNotificationTests.SAMPLE_RUN))
    }
    test("Restore finished", "97 finds, 120 photos", NotifyCategory.BACKUPS, true) {
        if (notifier.canPost()) nm.notify(DataJobs.NOTIFICATION_ID, deps.dataJobs().doneNotification(DevNotificationTests.sampleDone(System.currentTimeMillis())))
    }
    test("Back up now failed", "A job that ended in a failure", NotifyCategory.BACKUPS, true) {
        if (notifier.canPost()) nm.notify(DataJobs.NOTIFICATION_ID, deps.dataJobs().doneNotification(DevNotificationTests.sampleFailed(System.currentTimeMillis())))
    }
    // Trip mode's own notification can't be cleared while its service runs; everything else goes
    row("Clear Meguri notifications", "Takes away every notification Meguri shows", true) { nm.cancelAll() }
}
