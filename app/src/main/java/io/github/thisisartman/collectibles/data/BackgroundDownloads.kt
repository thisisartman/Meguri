package io.github.thisisartman.collectibles.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import io.github.thisisartman.collectibles.data.UpdateInstall.State
import java.io.File
import java.util.Locale

/**
 * Background downloads (0.8.5, owner 2027-01-02). Two switches under Check for updates:
 * - "Background downloads": the update's Download (in the notification, the note or the sheet) runs in a WorkManager
 *   job with a progress notification, so it keeps going with Meguri closed; region downloads and card pictures keep
 *   the same job alive while they run. Off: as before, the notification opens the update page and the download runs
 *   in the app.
 * - "Install automatically": the update installs as soon as it is downloaded and checked, with no Install tap
 *   ([AutoInstall]). On Android 12 and up a self-update needs no confirm, whoever installed Meguri; Android 10 and 11
 *   always ask.
 * The first time an update download finishes, a one-time prompt offers the second switch. Round 2 (owner, "all 7"):
 * Retry on a failure, "Meguri updated to X" after an automatic install, a question before downloading on mobile data
 * (Download or Wait for Wi-Fi), Cancel resumes on the next Download, a moving bar while checking, and the notification
 * permission asked when the switch is turned on. The parts that decide are pure, so they are unit tested.
 */
object BackgroundDownloads {
    private const val PREFS = "downloads"
    private const val KEY_ON = "background"
    private const val KEY_AUTO = "auto_install"
    private const val KEY_PROMPTED = "auto_prompted"
    private const val KEY_PROMPT_DUE = "auto_prompt_due"

    private val onState = mutableStateOf<Boolean?>(null)
    private val autoState = mutableStateOf<Boolean?>(null)

    /** True while the one-time prompt should show. */
    val prompt = mutableStateOf(false)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun on(context: Context): Boolean = onState.value ?: prefs(context).getBoolean(KEY_ON, false).also { onState.value = it }

    fun set(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply()
        onState.value = on
    }

    fun autoInstall(context: Context): Boolean = autoState.value ?: prefs(context).getBoolean(KEY_AUTO, false).also { autoState.value = it }

    fun setAutoInstall(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, on).apply()
        autoState.value = on
    }

    /** Reads whether the prompt is waiting (it is kept when the download finished with Meguri closed). */
    fun loadPrompt(context: Context) {
        val p = prefs(context)
        prompt.value = p.getBoolean(KEY_PROMPT_DUE, false) && !p.getBoolean(KEY_PROMPTED, false)
    }

    /** The prompt was answered (Done or Not now): it never shows again. */
    fun promptDone(context: Context) {
        prefs(context).edit().putBoolean(KEY_PROMPTED, true).putBoolean(KEY_PROMPT_DUE, false).apply()
        prompt.value = false
    }

    // ---------------------------------------------------------------- kept across a closed app (round 2)
    private const val KEY_AUTO_INSTALLED = "auto_installed_tag"
    private const val KEY_FAILED_TAG = "failed_tag"
    private const val KEY_FAILED_WHY = "failed_why"
    private const val KEY_WIFI_TAG = "wifi_update_tag"
    private const val KEY_WIFI_REGIONS = "wifi_regions"

    /** The version handed to Android by Install automatically with no Install tap; null once a tap was needed. */
    fun autoInstalled(context: Context): String? = prefs(context).getString(KEY_AUTO_INSTALLED, null)

    fun setAutoInstalled(context: Context, tag: String?) = prefs(context).edit().putString(KEY_AUTO_INSTALLED, tag).apply()

    /** A background download that failed, so the page still says so after Meguri was closed. */
    fun saveFailed(context: Context, tag: String?, why: UpdateInstall.Why?) =
        prefs(context).edit().putString(KEY_FAILED_TAG, tag).putString(KEY_FAILED_WHY, why?.name).apply()

    fun savedFailure(context: Context, availableTag: String?): UpdateInstall.Why? =
        prefs(context).let { restoreFailed(it.getString(KEY_FAILED_TAG, null), it.getString(KEY_FAILED_WHY, null), availableTag) }

    /** The update waiting for Wi-Fi (its tag), or null. */
    fun wifiUpdate(context: Context): String? = prefs(context).getString(KEY_WIFI_TAG, null)

    fun setWifiUpdate(context: Context, tag: String?) = prefs(context).edit().putString(KEY_WIFI_TAG, tag).apply()

    /** Regions waiting for Wi-Fi, for their rows. */
    val wifiRegions = mutableStateOf<List<Pair<String, Boolean>>?>(null)

    fun wifiJobs(context: Context): List<Pair<String, Boolean>> = wifiRegions.value
        ?: decodeWifiJobs(prefs(context).getString(KEY_WIFI_REGIONS, "").orEmpty().split('\n').filter { it.isNotEmpty() }.toSet())
            .also { wifiRegions.value = it }

    fun setWifiJobs(context: Context, jobs: List<Pair<String, Boolean>>) {
        // One line each, in order (a string set would lose the order)
        prefs(context).edit().putString(KEY_WIFI_REGIONS, encodeWifiJobs(jobs).joinToString("\n")).apply()
        wifiRegions.value = jobs
    }

    /** What to do when an update is downloaded and checked: install it, and whether to ask about installing by itself. */
    fun afterReady(context: Context): AfterReady {
        val p = prefs(context)
        val a = afterReady(autoInstall(context), p.getBoolean(KEY_PROMPTED, false) || p.getBoolean(KEY_PROMPT_DUE, false))
        if (a.prompt) {
            p.edit().putBoolean(KEY_PROMPT_DUE, true).apply()
            prompt.value = true
        }
        return a
    }

    // ---------------------------------------------------------------- pure
    data class AfterReady(val install: Boolean, val prompt: Boolean)

    /** Install when the switch is on; otherwise ask once, the first time, whether it should be. */
    fun afterReady(autoInstall: Boolean, prompted: Boolean) = AfterReady(install = autoInstall, prompt = !autoInstall && !prompted)

    enum class Route { IN_APP, BACKGROUND }

    fun route(on: Boolean) = if (on) Route.BACKGROUND else Route.IN_APP

    /** How an automatic install goes. */
    enum class InstallMode {
        /**
         * Android 12 and up: no question. Meguri updating itself qualifies whoever installed it (a browser, Obtainium):
         * PackageInstallerSession accepts `isInstallerOfRecord || isSelfUpdate` (Android 12 and 14 sources).
         */
        SILENT,
        /** Android shows its confirm: before 12, or while another app holds update ownership of Meguri (14+). */
        CONFIRM,
        /** Meguri may not install apps yet: the Install button, which leads to the setting. */
        INSTALL_BUTTON,
    }

    fun installMode(sdk: Int, canInstall: Boolean, otherUpdateOwner: Boolean): InstallMode = when {
        !canInstall -> InstallMode.INSTALL_BUTTON
        otherUpdateOwner -> InstallMode.CONFIRM
        sdk >= 31 -> InstallMode.SILENT
        else -> InstallMode.CONFIRM
    }

    /** Retry helps a download or a check that failed; never an update signed unlike the app. */
    fun retryable(why: UpdateInstall.Why) = why != UpdateInstall.Why.NOT_THIS_APP

    /** A failure the background job kept, for the page: only while that version is still the one offered. */
    fun restoreFailed(savedTag: String?, savedWhy: String?, availableTag: String?): UpdateInstall.Why? {
        if (savedTag == null || savedTag != availableTag) return null
        return UpdateInstall.Why.entries.firstOrNull { it.name == savedWhy }
    }

    /** "Meguri updated to X": only after an install that needed no Install tap, and for the version now installed. */
    fun announceUpdated(marker: String?, installedVersion: String) = marker != null && marker.removePrefix("v") == installedVersion

    /** Each Download tapped on mobile data (or any metered network) asks first. */
    fun askMobileData(metered: Boolean) = metered

    /** The notification permission is asked when Background downloads is turned on, on Android 13 and up. */
    fun askNotifications(sdk: Int, granted: Boolean, turningOn: Boolean) = turningOn && sdk >= 33 && !granted

    /** The Background downloads row's second line. */
    enum class Sub { PLAIN, ASKING, IN_APP_ONLY }

    fun sub(on: Boolean, notificationsAllowed: Boolean, asking: Boolean) = when {
        asking -> Sub.ASKING
        on && !notificationsAllowed -> Sub.IN_APP_ONLY
        else -> Sub.PLAIN
    }

    /** A notification's bar: how far, or moving (checking the download, or a size not known). */
    data class Bar(val max: Int, val progress: Int, val moving: Boolean)

    fun bar(done: Long, total: Long): Bar = when {
        total in 1..done -> Bar(0, 0, moving = true)
        total <= 0 -> Bar(100, 0, moving = true)
        else -> Bar(100, (done * 100 / total).toInt(), moving = false)
    }

    /** Regions waiting for Wi-Fi, kept as "prefecture|1" (1 = with its map). */
    fun encodeWifiJobs(jobs: List<Pair<String, Boolean>>): Set<String> = jobs.map { (p, m) -> "$p|${if (m) 1 else 0}" }.toSet()

    fun decodeWifiJobs(saved: Set<String>): List<Pair<String, Boolean>> = saved.mapNotNull { s ->
        val i = s.lastIndexOf('|')
        if (i <= 0) null else when (s.substring(i + 1)) {
            "1" -> s.substring(0, i) to true
            "0" -> s.substring(0, i) to false
            else -> null
        }
    }

    /** Adds [more] to the regions waiting for Wi-Fi; a region already there takes the newer choice of map. */
    fun addWifiJobs(waiting: List<Pair<String, Boolean>>, more: List<Pair<String, Boolean>>): List<Pair<String, Boolean>> {
        val names = more.map { it.first }.toSet()
        return more + waiting.filter { it.first !in names }
    }

    /** Region and card downloads run under the background job only with the switch on and while one runs. */
    fun keepAlive(on: Boolean, regionBusy: Boolean, cardsBusy: Boolean) = on && (regionBusy || cardsBusy)

    /** The region notification: the region downloading, its percent and how many wait; or card pictures, done of total. */
    data class PackLine(val region: String?, val percent: Int, val waiting: Int, val cards: Pair<Int, Int>?)

    fun packLine(progress: Pair<String, Float>?, running: String?, waiting: Int, cards: Pair<Int, Int>?): PackLine? = when {
        progress != null -> PackLine(progress.first, (progress.second.coerceIn(0f, 1f) * 100).toInt(), waiting, null)
        // Between two regions, or before the first file starts: the region the queue runs, at its start
        running != null -> PackLine(running, 0, waiting, null)
        waiting > 0 -> PackLine(null, 0, waiting, null)
        cards != null -> PackLine(null, if (cards.second > 0) cards.first * 100 / cards.second else 0, 0, cards)
        else -> null
    }

    /** "4.2" for 4,200,000 bytes. */
    fun mb(bytes: Long): String = String.format(Locale.US, "%.1f", bytes / 1_000_000.0)
}

/**
 * The update's steps: idle (null) → Downloading → Checking → Ready → Installing, or Failed. One download at a time;
 * Cancel goes back to idle while downloading or checking; an install that fails goes back to Ready, so Install can be
 * tapped. Pure, so it is unit tested.
 */
object UpdateFlow {
    sealed interface Event {
        data class Start(val total: Long) : Event
        data class Progress(val done: Long, val total: Long) : Event
        data object Downloaded : Event
        data class Checked(val file: File) : Event
        data class Rejected(val why: UpdateInstall.Why) : Event
        data object InstallStarted : Event
        data object InstallFailed : Event
        data object Cancel : Event
        /** Wait for Wi-Fi, chosen at the mobile data question. */
        data object Wait : Event
    }

    fun next(state: State?, event: Event): State? = when (event) {
        is Event.Start -> if (state == null || state is State.Failed || state is State.Ready || state is State.Waiting) State.Downloading(0, event.total) else state
        Event.Wait -> if (state == null || state is State.Failed) State.Waiting else state
        is Event.Progress -> if (state is State.Downloading) State.Downloading(event.done, event.total) else state
        Event.Downloaded -> if (state is State.Downloading) State.Checking else state
        is Event.Checked -> if (state is State.Checking) State.Ready(event.file) else state
        is Event.Rejected -> if (state is State.Downloading || state is State.Checking) State.Failed(event.why) else state
        Event.InstallStarted -> if (state is State.Ready) State.Installing(state.file) else state
        Event.InstallFailed -> if (state is State.Installing) State.Ready(state.file) else state
        Event.Cancel -> if (state is State.Downloading || state is State.Checking || state is State.Waiting) null else state
    }
}

/**
 * Resuming the update's download (round 2, no Pause: Cancel, a failure or a lost connection keep the part downloaded,
 * and the next Download asks for the rest). GitHub's release files answer a range with 206 Partial Content (checked
 * 2027-01-02 on v0.8.4: "Content-Range: bytes 1000-1999/27954879"). The whole file is still checked (size, SHA-256,
 * signature) before it can install. Pure, so it is unit tested.
 */
object UpdateResume {
    /** Where to ask from: the part already downloaded, when it is shorter than the release. */
    fun rangeFrom(partLen: Long, total: Long): Long = if (partLen in 1 until total) partLen else 0L

    sealed interface Answer {
        /** Add to the part from [offset]. */
        data class Append(val offset: Long) : Answer
        /** The whole file came: start the part again. */
        data object Restart : Answer
        /** The range was refused or came from elsewhere: ask again for the whole file. */
        data object Again : Answer
        data object Fail : Answer
    }

    fun answer(offset: Long, code: Int, contentRange: String?): Answer = when {
        code == 200 -> Answer.Restart
        offset > 0 && code == 206 && contentRange?.startsWith("bytes $offset-") == true -> Answer.Append(offset)
        offset > 0 && (code == 206 || code == 416) -> Answer.Again
        else -> Answer.Fail
    }
}
