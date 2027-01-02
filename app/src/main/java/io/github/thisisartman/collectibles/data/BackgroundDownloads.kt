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
 *   ([AutoInstall]). Android asks to confirm until Meguri is the app that installed Meguri, and always before 12.
 * The first time an update download finishes, a one-time prompt offers the second switch. The parts that decide are
 * pure, so they are unit tested.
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
        /** Android 12 and up, with Meguri as the app that installed Meguri: no question. */
        SILENT,
        /** Android shows its confirm: before 12, or while another app (browser, Obtainium) is the installer. */
        CONFIRM,
        /** Meguri may not install apps yet: the Install button, which leads to the setting. */
        INSTALL_BUTTON,
    }

    fun installMode(sdk: Int, installerIsUs: Boolean, canInstall: Boolean): InstallMode = when {
        !canInstall -> InstallMode.INSTALL_BUTTON
        sdk >= 31 && installerIsUs -> InstallMode.SILENT
        else -> InstallMode.CONFIRM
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
    }

    fun next(state: State?, event: Event): State? = when (event) {
        is Event.Start -> if (state == null || state is State.Failed || state is State.Ready) State.Downloading(0, event.total) else state
        is Event.Progress -> if (state is State.Downloading) State.Downloading(event.done, event.total) else state
        Event.Downloaded -> if (state is State.Downloading) State.Checking else state
        is Event.Checked -> if (state is State.Checking) State.Ready(event.file) else state
        is Event.Rejected -> if (state is State.Downloading || state is State.Checking) State.Failed(event.why) else state
        Event.InstallStarted -> if (state is State.Ready) State.Installing(state.file) else state
        Event.InstallFailed -> if (state is State.Installing) State.Ready(state.file) else state
        Event.Cancel -> if (state is State.Downloading || state is State.Checking) null else state
    }
}
