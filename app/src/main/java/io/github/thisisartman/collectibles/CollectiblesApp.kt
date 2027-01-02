package io.github.thisisartman.collectibles

import android.app.Application
import android.os.Build
import dagger.hilt.android.HiltAndroidApp
import io.github.thisisartman.collectibles.data.AutoBackup
import io.github.thisisartman.collectibles.data.BackupRestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import io.github.thisisartman.collectibles.debug.CrashLogger
import io.github.thisisartman.collectibles.debug.FileLog
import io.github.thisisartman.collectibles.ui.AppLanguage
import javax.inject.Inject

@HiltAndroidApp
class CollectiblesApp : Application() {
    @Inject lateinit var log: FileLog
    @Inject lateinit var restore: BackupRestore
    @Inject lateinit var autoBackup: AutoBackup
    @Inject lateinit var backupReminder: io.github.thisisartman.collectibles.data.BackupReminder
    @Inject lateinit var notifier: io.github.thisisartman.collectibles.alerts.AlertNotifier
    @Inject lateinit var geofences: io.github.thisisartman.collectibles.alerts.Geofences
    @Inject lateinit var catalogue: io.github.thisisartman.collectibles.data.CatalogAndBackup
    @Inject lateinit var photoCopier: io.github.thisisartman.collectibles.photo.PhotoCopier
    @Inject lateinit var alertSettings: io.github.thisisartman.collectibles.alerts.AlertSettings

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(log)
        io.github.thisisartman.collectibles.ui.Dates.readClock(this)
        AppLanguage.ensureDefault(this)
        log.i(
            "App",
            "Start ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · " +
                "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · " +
                "detailed log ${if (log.isDetailed) "on" else "off"}",
        )
        autoBackup.catchUpIfOverdue()
        notifier.createChannels()
        // No backup for a while (#363): checked once a day, the weekly backup on or not
        backupReminder.schedule()
        geofences.refreshInBackground()
        // The daily region pack check (#394) runs while "Automatically check for updates" is on
        io.github.thisisartman.collectibles.data.PackUpdateCheck.schedule(this, io.github.thisisartman.collectibles.data.UpdateCheck.on(this))
        // The new-photo hint waits for the next gallery photo again after each start (M7)
        if (alertSettings.photoHintsOn) io.github.thisisartman.collectibles.photo.NewPhotoWatcher.schedule(this, androidx.work.ExistingWorkPolicy.KEEP)
        CoroutineScope(Dispatchers.IO).launch {
            // A backup unzipped for a check whose dialog was never answered (#263)
            runCatching { restore.clearStale() }.onFailure { log.w("Restore", "Could not clear old unzipped backups: $it") }
            // Which card pictures are on the phone: a folder listing and, for old placeholders, a hash (#167)
            runCatching { io.github.thisisartman.collectibles.photo.CardPictures.load(this@CollectiblesApp) }
            runCatching { restore.resumeRelinkIfPending() }.onFailure { log.e("Restore", "Relink failed", it) }
            runCatching { photoCopier.copyAll() }.onFailure { log.e("Photo", "Copying photos into the app failed", it) }
            runCatching { catalogue.refreshBundledIfChanged() }.onFailure { log.e("Catalog", "Bundled refresh failed", it) }
        }
    }
}
