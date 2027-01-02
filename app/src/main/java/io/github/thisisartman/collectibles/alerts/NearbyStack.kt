package io.github.thisisartman.collectibles.alerts

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.thisisartman.collectibles.MainActivity
import io.github.thisisartman.collectibles.R

/**
 * Nearby alerts stack under one summary (#363, option B, owner 2026-12-31): "3 places nearby", and a tap on it opens
 * Nearby. Get off, the two-minute station alert, Travelling Alerts and the job notifications stay on their own.
 *
 * One alert shows alone; the summary comes with the second. It stays while one alert is left, since taking a summary
 * away takes its alerts with it, and goes with the last. The count is read from the phone's own list each time, with
 * the notification just posted or removed counted at once, as the list can lag a moment behind.
 */
object NearbyStack {
    const val GROUP = "io.github.thisisartman.collectibles.NEARBY"
    /** Below every item's id (16 and up), clear of the app's other fixed ids. */
    const val SUMMARY_ID = 15
    /** The page the summary opens ([io.github.thisisartman.collectibles.ui.AppRequest.openPage]). */
    const val PAGE = "nearby"

    enum class Kind { NEAR, LOGGED, DWELL, GET_OFF, TRIP, PHOTO, NUDGE, UPDATE, BACKUP, JOB }

    /** The stack a notification of [kind] joins, or null when it stays on its own. */
    fun group(kind: Kind): String? = when (kind) {
        Kind.NEAR, Kind.LOGGED -> GROUP
        else -> null
    }

    /** Where the groups of one of [groupOf] start. */
    const val ALONE = "io.github.thisisartman.collectibles.ALONE."

    /**
     * The group a notification of [kind] with [id] is posted in: the Nearby stack ([group]), else a group of its own.
     * Android bundles an app's notifications that have no group into one collapsed card of its own (Poco, 2027-01-01:
     * "ranker_group" took Get off and the two-minute station alert, and showed only Get off), so a notification that
     * stays on its own is never left without one.
     */
    fun groupOf(kind: Kind, id: Int): String = group(kind) ?: "$ALONE${kind.name}.$id"

    /** The stacked alerts' ids among [active] (id to group), with [posted] added and [removed] taken out. */
    fun stacked(active: Map<Int, String?>, posted: Int? = null, removed: Collection<Int> = emptyList()): Set<Int> =
        (active.filter { (id, g) -> g == GROUP && id != SUMMARY_ID }.keys + listOfNotNull(posted)) - removed.toSet()

    enum class Summary { POST, CANCEL, LEAVE }

    /**
     * What the summary does with [count] alerts in the stack, [shown] or not yet. After an alert was only taken away
     * ([mayShow] false) a summary not shown is never brought back: when Clear all takes every alert at once, the
     * phone's list can still hold the others for a moment.
     */
    fun summary(count: Int, shown: Boolean, mayShow: Boolean = true): Summary = when {
        count <= 0 -> Summary.CANCEL
        !shown && !mayShow -> Summary.LEAVE
        count >= 2 || shown -> Summary.POST
        else -> Summary.LEAVE
    }

    /** After an alert was posted ([posted]) or taken away ([removed]): posts, updates or clears the summary. */
    fun refresh(context: Context, posted: Int? = null, removed: Collection<Int> = emptyList()) {
        val m = context.getSystemService(NotificationManager::class.java) ?: return
        val active = runCatching { m.activeNotifications.associate { it.id to it.notification.group } }.getOrNull() ?: return
        val ids = stacked(active, posted, removed)
        when (summary(ids.size, SUMMARY_ID in active, mayShow = posted != null)) {
            Summary.CANCEL -> NotificationManagerCompat.from(context).cancel(SUMMARY_ID)
            Summary.LEAVE -> {}
            Summary.POST -> post(context, ids.size)
        }
    }

    @Suppress("MissingPermission") // only after an alert was posted, which checked it
    private fun post(context: Context, count: Int) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            context, SUMMARY_ID, MainActivity.pageIntent(context, PAGE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.resources.getQuantityString(R.plurals.nearby_stack, count, count)
        val n = NotificationCompat.Builder(context, AlertNotifier.CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text)
            // The line a collapsed stack's header tends to show on Android 7 and later, where the title often is not
            .setSubText(text)
            .setGroup(GROUP)
            .setGroupSummary(true)
            // The alerts sound; the summary never does, so a new alert is heard once
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            // Not cancelled by a tap: a summary going takes its alerts with it
            .setContentIntent(open)
            .build()
        runCatching { nm.notify(SUMMARY_ID, n) }
    }
}
