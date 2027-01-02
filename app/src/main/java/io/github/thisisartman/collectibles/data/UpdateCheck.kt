package io.github.thisisartman.collectibles.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableStateOf
import io.github.thisisartman.collectibles.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Version numbers like "v0.6.0" or "0.6.0-dev", compared by MAJOR.MINOR.PATCH (#131). Pure, so it is unit tested. */
object Versions {
    private val NUMBER = Regex("""\d{1,6}""")

    /** [major, minor, patch] from "v0.6.0", "0.6.0-devrelease" or "0.7.0-beta.9"; null when it is not a version. */
    fun parse(text: String): List<Int>? {
        val core = text.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        if (parts.size != 3 || parts.any { !NUMBER.matches(it) }) return null
        return parts.map { it.toInt() }
    }

    /** Whether [latest] is a newer version than [installed]. Anything that does not read as a version is not newer. */
    fun isNewer(latest: String, installed: String): Boolean {
        val a = parse(latest) ?: return false
        val b = parse(installed) ?: return false
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }
}

/**
 * "Check for updates" in Help and About (#131; fleshed out on 2026-12-05 after NewPipe, Seal, Mihon, Breezy Weather,
 * Kotatsu, Read You and Obtainium). The automatic check is on by default for new installs since 0.7.2 (#222; an
 * install from before keeps the choice it had) and asks GitHub at most once a day; "Check for updates" asks now,
 * whatever the switch. Every check is kept with its time and result for "Last checked". The update channel picks
 * Stable (GitHub's latest release) or Pre-release (the newest release, pre-releases included). A newer release shows
 * a note with Update and, from a check you asked for, a sheet with its notes; "Skip this version" stops the note and
 * the notification for that one release only. Update downloads that release's APK ([UpdateInstall]), checks it, and
 * hands it to Android's installer; nothing is downloaded or installed without that tap.
 */
object UpdateCheck {
    private const val PREFS = "update_check"
    private const val KEY_ON = "on"
    private const val KEY_LAST = "last_check"
    private const val KEY_RESULT = "last_result"
    private const val KEY_TAG = "latest_tag"
    private const val KEY_URL = "latest_url"
    private const val KEY_NOTES = "latest_notes"
    /** The last release a notification told about. */
    private const val KEY_TOLD = "told_tag"
    private const val KEY_SKIP = "skipped_tag"
    private const val KEY_PRE = "prerelease"
    private const val KEY_APK_URL = "apk_url"
    private const val KEY_APK_SIZE = "apk_size"
    private const val KEY_APK_SHA = "apk_sha256"
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val API = "https://api.github.com/repos/thisisartman/Meguri/releases/latest"
    private const val API_ALL = "https://api.github.com/repos/thisisartman/Meguri/releases?per_page=20"
    private const val PAGES = "https://github.com/thisisartman/Meguri/releases/"
    /** Where a release's APK must come from; GitHub then sends it on from its own file server. */
    const val DOWNLOADS = "https://github.com/thisisartman/Meguri/releases/download/"
    /** Release notes kept for the sheet, at most this long. */
    private const val NOTES_MAX = 4000

    /** A release's APK: where to get it, its size, and its SHA-256 from GitHub's asset digest (null when not given). */
    data class Apk(val url: String, val size: Long, val sha256: String?)

    /** A release: its tag ("v0.7.0"), its page, its APK when it has one named Meguri-x.y.z.apk, and its notes. */
    data class Release(val tag: String, val url: String, val apk: Apk? = null, val notes: String? = null, val pre: Boolean = false)

    /** What a check found. */
    enum class Result { LATEST, FOUND, OFFLINE, FAILED }

    /** The last check: when, and what it found. */
    data class Last(val atMs: Long, val result: Result)

    /** The newer release to tell about, or null. */
    val available = mutableStateOf<Release?>(null)
    val last = mutableStateOf<Last?>(null)
    val checking = mutableStateOf(false)
    private val onState = mutableStateOf<Boolean?>(null)
    private val preState = mutableStateOf<Boolean?>(null)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Whether the switch starts on (#222): yes for an app installed fresh (installed and last updated at the same
     * moment), no for one updated from a version that had the switch, so an existing choice of off stands.
     */
    fun startsOn(firstInstall: Long, lastUpdate: Long): Boolean = firstInstall == lastUpdate

    fun on(context: Context): Boolean = onState.value ?: run {
        val p = prefs(context)
        if (!p.contains(KEY_ON)) {
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            // Decided once and kept: a later update must not read as a fresh install
            p.edit().putBoolean(KEY_ON, info != null && startsOn(info.firstInstallTime, info.lastUpdateTime)).apply()
        }
        p.getBoolean(KEY_ON, false)
    }.also { onState.value = it }

    fun set(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply()
        onState.value = on
        refreshNote(context)
        // The same switch runs the daily region pack check (#394)
        PackUpdateCheck.schedule(context.applicationContext, on)
    }

    /** The Pre-release channel: pre-releases are offered too. Off (Stable) unless chosen. */
    fun preRelease(context: Context): Boolean = preState.value ?: prefs(context).getBoolean(KEY_PRE, false).also { preState.value = it }

    /** A new channel forgets the last answer, so the next check (automatic or not) asks again at once. */
    fun setPreRelease(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_PRE, on).remove(KEY_LAST).remove(KEY_RESULT).apply()
        preState.value = on
        last.value = null
    }

    /** Never tell about [tag] again; a newer release is told about as usual (Mihon, Read You). */
    fun skip(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_SKIP, tag).apply()
        refreshNote(context)
    }

    /** The note from the last answer, kept between days so it does not need asking again; and the last check. */
    fun refreshNote(context: Context) {
        val p = prefs(context)
        val tag = p.getString(KEY_TAG, null)
        val url = p.getString(KEY_URL, null)
        val apk = p.getString(KEY_APK_URL, null)?.let { Apk(it, p.getLong(KEY_APK_SIZE, -1L), p.getString(KEY_APK_SHA, null)) }
        available.value = if (tag != null && url != null && Versions.isNewer(tag, BuildConfig.VERSION_NAME) && p.getString(KEY_SKIP, null) != tag) {
            Release(tag, url, apk, p.getString(KEY_NOTES, null))
        } else null
        val at = p.getLong(KEY_LAST, 0L)
        val saved = p.getString(KEY_RESULT, null)?.let { r -> Result.entries.firstOrNull { it.name == r } }
        last.value = if (at > 0 && saved != null) Last(at, lastResult(saved, tag, BuildConfig.VERSION_NAME)) else null
    }

    /**
     * What "Last checked" says. A check that reached GitHub is read again against the app installed now, so after
     * updating it no longer says a new version is available (and the other way round). Pure, so it is unit tested.
     */
    fun lastResult(saved: Result, latestTag: String?, installed: String): Result = when (saved) {
        Result.OFFLINE, Result.FAILED -> saved
        Result.LATEST, Result.FOUND -> if (latestTag != null && Versions.isNewer(latestTag, installed)) Result.FOUND else Result.LATEST
    }

    /** Asks GitHub when the switch is on and the last ask was a day or more ago. */
    suspend fun checkIfDue(context: Context) {
        refreshNote(context)
        if (!on(context)) return
        val now = System.currentTimeMillis()
        if (now - prefs(context).getLong(KEY_LAST, 0L) in 0 until DAY_MS) return
        check(context, notify = true)
    }

    /**
     * "Check for updates": asks GitHub now, whether the switch is on or not, and says what it found. A release you
     * skipped is offered again here, since you asked.
     */
    suspend fun checkNow(context: Context): Pair<Result, Release?> = check(context, notify = false)

    private suspend fun check(context: Context, notify: Boolean): Pair<Result, Release?> {
        if (checking.value) return Result.FAILED to null
        checking.value = true
        try {
            val p = prefs(context)
            val now = System.currentTimeMillis()
            // Counted as tried even if it fails, so a failed automatic check waits until the next day
            fun done(r: Result) { p.edit().putLong(KEY_LAST, now).putString(KEY_RESULT, r.name).apply(); refreshNote(context) }
            if (!online(context)) { done(Result.OFFLINE); return Result.OFFLINE to null }
            val pre = preRelease(context)
            val fetched = withContext(Dispatchers.IO) { runCatching { fetch(pre) } }
            val release = fetched.getOrElse { e ->
                val r = if (e is java.net.UnknownHostException) Result.OFFLINE else Result.FAILED
                done(r); return r to null
            } ?: run { done(Result.FAILED); return Result.FAILED to null }
            val e = p.edit().putString(KEY_TAG, release.tag).putString(KEY_URL, release.url)
            if (release.notes != null) e.putString(KEY_NOTES, release.notes) else e.remove(KEY_NOTES)
            val a = release.apk
            if (a != null) e.putString(KEY_APK_URL, a.url).putLong(KEY_APK_SIZE, a.size).putString(KEY_APK_SHA, a.sha256)
            else e.remove(KEY_APK_URL).remove(KEY_APK_SIZE).remove(KEY_APK_SHA)
            e.apply()
            val newer = Versions.isNewer(release.tag, BuildConfig.VERSION_NAME)
            done(if (newer) Result.FOUND else Result.LATEST)
            // Each newer release told about once in a notification too, under Updates (#228), unless skipped
            if (notify && newer && p.getString(KEY_TOLD, null) != release.tag && p.getString(KEY_SKIP, null) != release.tag) {
                p.edit().putString(KEY_TOLD, release.tag).apply()
                io.github.thisisartman.collectibles.alerts.AlertNotifier(context.applicationContext).notifyUpdate(release.tag, release.url)
            }
            return if (newer) Result.FOUND to release else Result.LATEST to null
        } finally {
            checking.value = false
        }
    }

    /** Whether the phone has a network that reaches the internet right now. */
    private fun online(context: Context): Boolean {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun fetch(pre: Boolean): Release? {
        val c = (URL(if (pre) API_ALL else API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
            setRequestProperty("User-Agent", "Meguri/${BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (c.responseCode != 200) return null
            val text = c.inputStream.bufferedReader().use { it.readText() }
            return if (pre) newest(org.json.JSONArray(text)) else parse(JSONObject(text))
        } finally {
            c.disconnect()
        }
    }

    /**
     * The newest release in GitHub's list of releases, pre-releases included, drafts left out. Of two with the same
     * version, the one listed first (GitHub lists the newest first). Pure, so it is unit tested.
     */
    fun newest(list: org.json.JSONArray): Release? {
        var best: Release? = null
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            if (o.optBoolean("draft")) continue
            val r = parse(o) ?: continue
            if (Versions.parse(r.tag) == null) continue
            if (best == null || Versions.isNewer(r.tag, best.tag)) best = r
        }
        return best
    }

    /**
     * The release in GitHub's answer, or null. Its APK is the one asset named Meguri-<version>.apk for its tag
     * (one APK per release, as Obtainium expects), downloaded only from this repository's releases, with a size;
     * its SHA-256 is read from the asset's `digest` when given. Its notes are its description, cut to [NOTES_MAX].
     */
    fun parse(o: JSONObject): Release? {
        val tag = o.optString("tag_name").ifBlank { return null }
        val url = o.optString("html_url").takeIf { it.startsWith(PAGES) } ?: return null
        val want = "Meguri-${tag.removePrefix("v")}.apk"
        val assets = o.optJSONArray("assets")
        var apk: Apk? = null
        if (assets != null) for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (a.optString("name") != want) continue
            val link = a.optString("browser_download_url").takeIf { it.startsWith(DOWNLOADS) } ?: continue
            val size = a.optLong("size", -1L).takeIf { it > 0 } ?: continue
            val sha = a.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
                ?.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
            apk = Apk(link, size, sha)
        }
        val notes = o.optString("body").takeIf { it.isNotBlank() && !o.isNull("body") }?.take(NOTES_MAX)
        return Release(tag, url, apk, notes, o.optBoolean("prerelease"))
    }

    /**
     * Release notes as plain lines for the sheet: Markdown headings, bold and links shown as their words, list items
     * as "•", blank runs kept to one. Pure, so it is unit tested.
     */
    fun plainNotes(md: String): String = md.lines().map { raw ->
        var s = raw.trimEnd()
        s = s.replace(Regex("""^\s{0,3}#{1,6}\s+"""), "")
        s = s.replace(Regex("""^(\s*)[-*+]\s+"""), "$1• ")
        s = s.replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
        s.replace("**", "").replace("__", "").replace("`", "")
    }.joinToString("\n").replace(Regex("""\n{3,}"""), "\n\n").trim()
}
/**
 * Update from inside the app (#222): the release's APK is downloaded with progress, checked, and handed to
 * Android's installer, which asks the user once to allow Meguri to install apps. Checked before it is offered:
 * its size, its SHA-256 when GitHub gives one, that it is this app (same package), and that it is signed with the
 * same certificate as the app installed, so only a real Meguri release can replace this one. With Background
 * downloads on (0.8.5) the download runs in [UpdateDownloadWorker] with a progress notification; with Install
 * automatically on, a checked download goes to [AutoInstall]. The steps follow [UpdateFlow].
 */
object UpdateInstall {
    sealed interface State {
        data class Downloading(val done: Long, val total: Long) : State
        data object Checking : State
        data class Ready(val file: File) : State
        /** Handed to Android's package installer by Install automatically, waiting for its answer. */
        data class Installing(val file: File) : State
        data class Failed(val why: Why) : State
        /** Wait for Wi-Fi was chosen at the mobile data question: it downloads by itself on Wi-Fi (0.8.5). */
        data object Waiting : State
    }

    /** What went wrong, for the note: the download, the check of size and SHA-256, or not this app's signature. */
    enum class Why { DOWNLOAD, CHECK, NOT_THIS_APP }

    val state = mutableStateOf<State?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    /** Cancel for a download running in the app (Background downloads off). */
    @Volatile private var stopInApp = false

    /** Moves the steps on by [event] ([UpdateFlow]). */
    fun event(event: UpdateFlow.Event) = synchronized(lock) { state.value = UpdateFlow.next(state.value, event) }

    private fun busy(s: State?) = s is State.Downloading || s is State.Checking || s is State.Installing

    /**
     * Starts downloading [release]'s APK; one at a time. With Background downloads on it goes to the background job,
     * otherwise it runs while the app is open, as before. With [waitForWifi] (the mobile data question's Wait for
     * Wi-Fi) it goes to the background job with an unmetered network required, whichever way the switch is, so it
     * starts by itself on Wi-Fi. A download cancelled or failed earlier continues from where it stopped.
     */
    fun start(context: Context, release: UpdateCheck.Release, waitForWifi: Boolean = false) {
        val apk = release.apk ?: return
        if (busy(state.value)) return
        val app = context.applicationContext
        BackgroundDownloads.saveFailed(app, null, null)
        if (waitForWifi) {
            event(UpdateFlow.Event.Wait)
            BackgroundDownloads.setWifiUpdate(app, release.tag)
            UpdateDownloadWorker.enqueue(app, release, wifiOnly = true)
            return
        }
        // Download now, over a download waiting for Wi-Fi: that one goes
        if (state.value is State.Waiting || BackgroundDownloads.wifiUpdate(app) != null) UpdateDownloadWorker.cancel(app)
        BackgroundDownloads.setWifiUpdate(app, null)
        stopInApp = false
        event(UpdateFlow.Event.Start(apk.size))
        when (BackgroundDownloads.route(BackgroundDownloads.on(app))) {
            BackgroundDownloads.Route.BACKGROUND -> UpdateDownloadWorker.enqueue(app, release)
            BackgroundDownloads.Route.IN_APP -> scope.launch {
                download(app, release, stop = { stopInApp })
                finished(app, fromBackground = false, tag = release.tag)
            }
        }
    }

    /**
     * Downloads and checks [release]'s APK, moving [state] along; [progress] hears each step of the bar and [stop]
     * ends it early (Cancel). For the app and the background job alike.
     */
    fun download(context: Context, release: UpdateCheck.Release, stop: () -> Boolean, progress: (Long, Long) -> Unit = { _, _ -> }): State? {
        val apk = release.apk ?: return state.value
        // A background job that starts after the app was closed begins from idle
        if (state.value !is State.Downloading) event(UpdateFlow.Event.Start(apk.size))
        BackgroundDownloads.setWifiUpdate(context, null)
        val end = runCatching { fetchAndCheck(context, release.tag, apk, stop, progress) }
            .getOrElse { UpdateFlow.Event.Rejected(Why.DOWNLOAD) }
        // Cancel keeps the part downloaded: the next Download continues from there (no Pause, round 2)
        event(end)
        // Kept, so the page still shows it (with Retry) after Meguri was closed
        if (end is UpdateFlow.Event.Rejected) BackgroundDownloads.saveFailed(context, release.tag, end.why)
        return state.value
    }

    /**
     * After a download: installs it when Install automatically is on, otherwise (from the background job) tells with
     * a notification whose button is Install. The first finished download also asks once about installing by itself.
     */
    fun finished(context: Context, fromBackground: Boolean, tag: String) {
        val ready = state.value as? State.Ready ?: return
        val after = BackgroundDownloads.afterReady(context)
        if (after.install) AutoInstall.begin(context, ready.file, tag)
        else if (fromBackground) io.github.thisisartman.collectibles.alerts.DownloadNotifier(context).ready(tag, ready.file)
    }

    /** Stops the download running (the notification's Cancel). */
    fun cancel(context: Context) {
        stopInApp = true
        UpdateDownloadWorker.cancel(context.applicationContext)
        BackgroundDownloads.setWifiUpdate(context.applicationContext, null)
        event(UpdateFlow.Event.Cancel)
    }

    private fun open(url: String, from: Long): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Meguri/${BuildConfig.VERSION_NAME} (Android)")
        if (from > 0) setRequestProperty("Range", "bytes=$from-")
    }

    private fun fetchAndCheck(context: Context, tag: String, apk: UpdateCheck.Apk, stop: () -> Boolean, progress: (Long, Long) -> Unit): UpdateFlow.Event {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, fileName(tag))
        val part = File(dir, file.name + ".part")
        // Only this version's part is kept, to continue from
        dir.listFiles()?.forEach { if (it != part) it.deleteRecursively() }
        var offset = UpdateResume.rangeFrom(part.length(), apk.size)
        if (offset == 0L) part.delete()
        val md = MessageDigest.getInstance("SHA-256")
        var c = open(apk.url, offset)
        try {
            when (UpdateResume.answer(offset, c.responseCode, c.getHeaderField("Content-Range"))) {
                is UpdateResume.Answer.Append -> Unit
                UpdateResume.Answer.Restart -> { offset = 0; part.delete() }
                UpdateResume.Answer.Again -> {
                    c.disconnect(); offset = 0; part.delete()
                    c = open(apk.url, 0)
                    if (c.responseCode != 200) return UpdateFlow.Event.Rejected(Why.DOWNLOAD)
                }
                UpdateResume.Answer.Fail -> return UpdateFlow.Event.Rejected(Why.DOWNLOAD)
            }
            if (c.url.protocol != "https") return UpdateFlow.Event.Rejected(Why.DOWNLOAD)
            // The bytes already here count towards the SHA-256 of the whole file
            if (offset > 0) part.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var left = offset
                while (left > 0) { val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (r < 0) break; md.update(buf, 0, r); left -= r }
            }
            if (offset > 0) { event(UpdateFlow.Event.Progress(offset, apk.size)); progress(offset, apk.size) }
            c.inputStream.use { input ->
                java.io.FileOutputStream(part, offset > 0).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var n = offset
                    var shown = offset
                    while (true) {
                        if (stop()) return UpdateFlow.Event.Cancel
                        val r = input.read(buf)
                        if (r < 0) break
                        n += r
                        // Never more than the release says it is
                        if (n > apk.size) { out.close(); part.delete(); return UpdateFlow.Event.Rejected(Why.CHECK) }
                        out.write(buf, 0, r)
                        md.update(buf, 0, r)
                        if (n - shown > 256 * 1024) {
                            event(UpdateFlow.Event.Progress(n, apk.size)); progress(n, apk.size); shown = n
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        event(UpdateFlow.Event.Downloaded)
        progress(apk.size, apk.size)
        return check(context, part, file, md.digest().joinToString("") { "%02x".format(it) }, apk)
    }

    private fun check(context: Context, part: File, file: File, sha: String, apk: UpdateCheck.Apk): UpdateFlow.Event {
        if (!sizeAndHashOk(part.length(), sha, apk)) { part.delete(); return UpdateFlow.Event.Rejected(Why.CHECK) }
        if (part != file && !part.renameTo(file)) return UpdateFlow.Event.Rejected(Why.DOWNLOAD)
        if (!sameApp(context, file)) { file.delete(); return UpdateFlow.Event.Rejected(Why.NOT_THIS_APP) }
        return UpdateFlow.Event.Checked(file)
    }

    private fun fileName(tag: String) = "Meguri-${tag.removePrefix("v")}.apk"

    /**
     * A download finished while Meguri was closed: the checked file is still in the cache, so it is checked again
     * (size, SHA-256, signature) and offered with Install, with no second download.
     */
    fun restore(context: Context) {
        if (state.value != null) return
        val release = UpdateCheck.available.value ?: return
        val apk = release.apk ?: return
        val file = File(File(context.cacheDir, "updates"), fileName(release.tag))
        val app = context.applicationContext
        if (!file.isFile || file.length() != apk.size) {
            // Waiting for Wi-Fi, or a background download that failed (with Retry), as Meguri left it
            synchronized(lock) {
                if (state.value != null) return
                if (BackgroundDownloads.wifiUpdate(app) == release.tag) state.value = State.Waiting
                else BackgroundDownloads.savedFailure(app, release.tag)?.let { state.value = State.Failed(it) }
            }
            return
        }
        scope.launch {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) { val r = input.read(buf); if (r < 0) break; md.update(buf, 0, r) }
            }
            val end = check(app, file, file, md.digest().joinToString("") { "%02x".format(it) }, apk)
            if (end is UpdateFlow.Event.Checked) synchronized(lock) { if (state.value == null) state.value = State.Ready(end.file) }
        }
    }

    /** The download is the release's: its size, and its SHA-256 when GitHub gave one. Pure, for tests. */
    fun sizeAndHashOk(size: Long, sha256: String, apk: UpdateCheck.Apk): Boolean =
        size == apk.size && (apk.sha256 == null || apk.sha256.equals(sha256, ignoreCase = true))

    /** Signed by the same certificates: both known and the same. Pure, for tests. */
    fun sameSigners(installed: Set<String>, download: Set<String>): Boolean = installed.isNotEmpty() && installed == download

    /** The download is this app (same package) signed with the installed app's certificate. */
    private fun sameApp(context: Context, file: File): Boolean {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val theirs = pm.getPackageArchiveInfo(file.path, flags) ?: return false
        if (theirs.packageName != context.packageName) return false
        val ours = pm.getPackageInfo(context.packageName, flags)
        return sameSigners(certs(ours), certs(theirs))
    }

    /** SHA-256 of the signing certificates in use: all of them for several signers, else the current one. */
    private fun certs(info: android.content.pm.PackageInfo): Set<String> {
        val si = info.signingInfo ?: return emptySet()
        val sigs = if (si.hasMultipleSigners()) si.apkContentsSigners.orEmpty().toList() else listOfNotNull(si.signingCertificateHistory?.lastOrNull())
        return sigs.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    /** Android's installer on [file], for Install here and in the notification. */
    fun installerIntent(context: Context, file: File): Intent {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Opens Android's installer on the checked file; the user confirms there. If Meguri may not install apps yet,
     * opens the setting to allow it instead (Android asks once); then Install is tapped again.
     */
    fun install(context: Context) {
        val ready = state.value as? State.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        runCatching { context.startActivity(installerIntent(context, ready.file)) }
    }

    /** Back to the note after a failure, so Update can be tried again. */
    fun clear(context: Context) {
        BackgroundDownloads.saveFailed(context.applicationContext, null, null)
        state.value = null
    }
}
