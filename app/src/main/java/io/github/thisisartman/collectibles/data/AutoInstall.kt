package io.github.thisisartman.collectibles.data

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import io.github.thisisartman.collectibles.alerts.DownloadNotifier
import java.io.File

/**
 * Install automatically (0.8.5): a checked update goes to Android's package installer in a session. On Android 12 and
 * up the session asks for no confirm ([PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED]); Android grants that
 * only when Meguri is the app that installed Meguri, so after a browser or Obtainium install the first one still shows
 * Android's confirm, and Android 10 and 11 always do. The confirm opens at once while Meguri is on screen, and
 * otherwise waits behind Install in the notification. Anything that goes wrong falls back to Install as by hand.
 */
object AutoInstall {
    const val ACTION_RESULT = "io.github.thisisartman.collectibles.INSTALL_RESULT"
    const val EXTRA_TAG = "tag"
    const val EXTRA_FILE = "file"

    /** Whether Meguri is the app of record that installed Meguri (needed to skip the confirm). */
    fun installerIsUs(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
        }
        installer == context.packageName
    }.getOrDefault(false)

    fun mode(context: Context): BackgroundDownloads.InstallMode = BackgroundDownloads.installMode(
        Build.VERSION.SDK_INT, installerIsUs(context), context.packageManager.canRequestPackageInstalls(),
    )

    /** Hands [file] (checked) to Android's installer; or, when Meguri may not install apps, tells with Install. */
    fun begin(context: Context, file: File, tag: String) {
        val app = context.applicationContext
        val notifier = DownloadNotifier(app)
        if (mode(app) == BackgroundDownloads.InstallMode.INSTALL_BUTTON) {
            notifier.ready(tag, file)
            return
        }
        UpdateInstall.event(UpdateFlow.Event.InstallStarted)
        notifier.installing(tag)
        runCatching {
            val installer = app.packageManager.packageInstaller
            // A session left waiting by an earlier try goes first
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                setSize(file.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val result = Intent(app, InstallResultReceiver::class.java).setAction(ACTION_RESULT)
                    .putExtra(EXTRA_TAG, tag).putExtra(EXTRA_FILE, file.path)
                // Mutable: the installer adds its status to it
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(app, id, result, flags).intentSender)
            }
        }.onFailure { failed(app, tag, file) }
    }

    /** Back to Ready, with Install in the notification. */
    fun failed(context: Context, tag: String, file: File) {
        UpdateInstall.event(UpdateFlow.Event.InstallFailed)
        DownloadNotifier(context).installFailed(tag, file)
    }

    /** Meguri is on screen (not only running a background job), so an activity may open. */
    fun onScreen(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}

/** The package installer's answer to [AutoInstall.begin]. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AutoInstall.ACTION_RESULT) return
        val tag = intent.getStringExtra(AutoInstall.EXTRA_TAG) ?: return
        val file = File(intent.getStringExtra(AutoInstall.EXTRA_FILE) ?: return)
        val app = context.applicationContext
        val notifier = DownloadNotifier(app)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm == null) { AutoInstall.failed(app, tag, file); return }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                // The page offers Install again meanwhile, so nothing waits on a confirm never opened
                UpdateInstall.event(UpdateFlow.Event.InstallFailed)
                notifier.confirm(tag, confirm)
                if (AutoInstall.onScreen()) runCatching { app.startActivity(confirm) }
            }
            // Usually never heard: Android replaces Meguri, and the new version starts fresh
            PackageInstaller.STATUS_SUCCESS -> notifier.cancelProgress()
            // Cancel in Android's confirm: back to Install, no error
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                UpdateInstall.event(UpdateFlow.Event.InstallFailed)
                notifier.ready(tag, file)
            }
            else -> AutoInstall.failed(app, tag, file)
        }
    }
}
