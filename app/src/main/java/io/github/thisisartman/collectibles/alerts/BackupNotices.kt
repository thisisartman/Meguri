package io.github.thisisartman.collectibles.alerts

import androidx.core.app.NotificationManagerCompat
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.AutoBackup
import io.github.thisisartman.collectibles.ui.MoreStart

/**
 * The backup notices (#363, owner 2026-12-31), on the Backups channel, each opening Data & backup on a tap:
 * - the weekly backup failed, or lost access to its folder or file: once per failing spell, cleared by a backup that
 *   works. A backup kept because the new one had far fewer finds is not a failure and posts nothing;
 * - no successful backup (weekly, or Back up now) for [REMIND_AFTER_DAYS] days: at most once in that many days, never
 *   while the weekly backup is on and working, and only once something has been collected.
 * Pure rules, so they are unit tested; [BackupReminder] keeps the times and posts.
 */
object BackupNotices {
    /** An assumed wait (owner to confirm); change it here only. */
    const val REMIND_AFTER_DAYS = 14
    const val REMIND_AFTER_MS = REMIND_AFTER_DAYS * 24 * 60 * 60 * 1000L

    /** The weekly backup worker's last try: it retries a failure twice (`AutoBackupWorker`). */
    const val LAST_ATTEMPT = 2

    /** Where a tap on a backup notice goes: Settings › Data & backup. */
    const val TAP_PAGE = MoreStart.DATA

    /** Whether a weekly backup run that ended in [outcome], on try [attempt] (from 0), posts the failure notice. */
    fun notifyFailure(outcome: AutoBackup.Outcome, attempt: Int, alreadyNotified: Boolean): Boolean = when {
        alreadyNotified -> false
        outcome == AutoBackup.Outcome.LostAccess -> true
        outcome == AutoBackup.Outcome.Failed -> attempt >= LAST_ATTEMPT
        else -> false
    }

    /**
     * Whether the reminder is due at [now]. The wait counts from the last successful backup, or with none from
     * [anchorMs] (the first check on this phone), and again from the last reminder.
     */
    fun reminderDue(
        now: Long, lastSuccessMs: Long?, lastRemindedMs: Long?, anchorMs: Long, autoWorking: Boolean, hasFinds: Boolean,
    ): Boolean {
        if (autoWorking || !hasFinds) return false
        val since = maxOf(lastSuccessMs ?: anchorMs, lastRemindedMs ?: Long.MIN_VALUE)
        return now - since >= REMIND_AFTER_MS
    }

    /**
     * The failure notice's own channel (Poco check, 2027-01-02): it sounds once, where the Backups channel's job cards
     * stay quiet. A fresh id, as Android keeps a channel's importance once it is made.
     */
    const val FAILED_CHANNEL = "backup_failed"
    const val FAILED_IMPORTANCE = NotificationManagerCompat.IMPORTANCE_DEFAULT

    /**
     * The failure notice's line, one sentence, as a collapsed card shows one line: a folder that failed says "Failed:
     * choose a new folder." under the title "Weekly backup" (about 36 characters fit on the Poco, 17 in Japanese); the
     * rest say what the Weekly backup row says.
     */
    fun noticeText(problem: String?, where: AutoBackup.Where?): Int {
        val row = problemText(problem)
        return if (row == R.string.more_auto_sub_failed && where == AutoBackup.Where.FOLDER) R.string.backup_failed_notice else row
    }

    /** What went wrong, in the Weekly backup row's own words (`AutoBackup.lastProblem`). */
    fun problemText(problem: String?): Int = when (problem) {
        "fewer" -> R.string.auto_kept_fewer
        "login" -> R.string.auto_failed_login
        "certificate" -> R.string.auto_failed_certificate
        "offline" -> R.string.auto_failed_offline
        "space" -> R.string.auto_failed_space
        else -> R.string.more_auto_sub_failed
    }
}
