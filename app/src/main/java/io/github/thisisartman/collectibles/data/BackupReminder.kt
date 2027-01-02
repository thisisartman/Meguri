package io.github.thisisartman.collectibles.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.thisisartman.collectibles.alerts.AlertNotifier
import io.github.thisisartman.collectibles.alerts.BackupNotices
import io.github.thisisartman.collectibles.debug.FileLog
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The backup notices' memory and posting (#363; rules in [BackupNotices]): the weekly backup's failure notice after a
 * run, and the reminder, checked once a day by [BackupReminderWorker] whether the weekly backup is on or not.
 */
@Singleton
class BackupReminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auto: AutoBackup,
    private val dao: CollectionDao,
    private val notifier: AlertNotifier,
    private val log: FileLog,
) {
    private val prefs get() = prefs(context)

    /** The daily check; kept as it is when already scheduled. */
    fun schedule() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<BackupReminderWorker>(1, TimeUnit.DAYS).build(),
        )
    }

    /** After a weekly backup run: the failure notice once per failing spell; a run that works takes it away. */
    fun afterWeekly(outcome: AutoBackup.Outcome, attempt: Int) {
        if (outcome == AutoBackup.Outcome.Saved) {
            prefs.edit().putBoolean(KEY_FAILURE_TOLD, false).apply()
            notifier.cancelBackupFailed()
            return
        }
        if (outcome != AutoBackup.Outcome.Failed && outcome != AutoBackup.Outcome.LostAccess) return
        if (!BackupNotices.notifyFailure(outcome, attempt, prefs.getBoolean(KEY_FAILURE_TOLD, false))) return
        if (notifier.notifyBackupFailed(BackupNotices.noticeText(auto.lastProblem, auto.where))) {
            log.i("BackupNotice", "Told the weekly backup failed: $outcome")
            prefs.edit().putBoolean(KEY_FAILURE_TOLD, true).apply()
        }
    }

    /** The daily check: the reminder, when it is due. */
    suspend fun check(now: Long = System.currentTimeMillis()) {
        val anchor = prefs.getLong(KEY_ANCHOR, 0L).takeIf { it > 0L } ?: now.also { prefs.edit().putLong(KEY_ANCHOR, it).apply() }
        val working = auto.where != null && !auto.lastFailed
        // The weekly backup switched off and on again, or working again: a new failure is told again
        if (!auto.lastFailed) prefs.edit().putBoolean(KEY_FAILURE_TOLD, false).apply()
        val lastOk = listOfNotNull(auto.lastSuccessMs, prefs.getLong(KEY_LAST_OK, 0L).takeIf { it > 0L }).maxOrNull()
        val reminded = prefs.getLong(KEY_REMINDED, 0L).takeIf { it > 0L }
        if (!BackupNotices.reminderDue(now, lastOk, reminded, anchor, working, hasFinds = dao.findTotal() > 0)) return
        val days = ((now - (lastOk ?: anchor)) / TimeUnit.DAYS.toMillis(1)).toInt()
        val problem = if (auto.where != null) BackupNotices.problemText(auto.lastProblem) else null
        if (notifier.notifyBackupReminder(days.takeIf { lastOk != null }, problem)) {
            log.i("BackupNotice", "Reminded: no backup for $days days")
            prefs.edit().putLong(KEY_REMINDED, now).apply()
        }
    }

    companion object {
        private const val WORK = "backup-reminder"
        private const val PREFS = "backup_reminder"
        private const val KEY_ANCHOR = "anchor_ms"
        private const val KEY_LAST_OK = "last_ok_ms"
        private const val KEY_REMINDED = "reminded_ms"
        private const val KEY_FAILURE_TOLD = "failure_told"

        private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /**
         * Back up now worked (DataJobs keeps only each job's last result, so a later failed one would hide it). The
         * weekly backup's own success is `AutoBackup.lastSuccessMs`.
         */
        fun backedUp(context: Context, at: Long) {
            prefs(context).edit().putLong(KEY_LAST_OK, at).apply()
        }

        /**
         * The weekly backup turned off (Poco check, 2027-01-02): its failure notice goes, and a failure after it is
         * turned on again is told again.
         */
        fun weeklyOff(context: Context) {
            prefs(context).edit().putBoolean(KEY_FAILURE_TOLD, false).apply()
            androidx.core.app.NotificationManagerCompat.from(context).cancel(AlertNotifier.BACKUP_FAILED_ID)
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackupReminderEntryPoint {
    fun backupReminder(): BackupReminder
}

class BackupReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        EntryPointAccessors.fromApplication(applicationContext, BackupReminderEntryPoint::class.java).backupReminder().check()
        return Result.success()
    }
}
