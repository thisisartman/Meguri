package io.github.thisisartman.collectibles.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.thisisartman.collectibles.alerts.AlertNotifier
import io.github.thisisartman.collectibles.alerts.NotifyCategory
import io.github.thisisartman.collectibles.debug.FileLog
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Region pack updates found by themselves (#394, owner 2026-12-31). Once a day, while "Automatically check for
 * updates" is on, Meguri reads the pack list from the same server the packs come from and, when a region on this
 * phone has a newer pack, posts one notification under Updates naming those regions. A tap opens Settings ›
 * Catalogue, where "Update all" is. With the switch off it never asks. Each pack list is told about once: the same
 * list (its date and every pack's checksum) is not told about again, so a region you leave for later doesn't come
 * back every day. The parts that decide are pure, so they are unit tested with a fake list.
 */
object PackUpdateCheck {
    const val WORK = "pack_update_check"
    private const val PREFS = "pack_check"
    private const val KEY_TOLD = "told"

    /** A region on this phone with a newer pack: its code and its names. */
    data class Region(val code: String, val ja: String, val en: String)

    /** What a run did. */
    sealed interface Outcome {
        /** "Automatically check for updates" is off: nothing was asked. */
        data object Off : Outcome
        /** Notifications for Updates can't be shown: nothing was asked, as there is no one to tell. */
        data object Muted : Outcome
        data object Offline : Outcome
        data object NoUpdates : Outcome
        data object AlreadyTold : Outcome
        data class Told(val regions: List<Region>, val key: String) : Outcome
    }

    /**
     * The regions with a pack on this phone whose file has changed on the server, once each, in the list's order
     * (north to south). A region with nothing downloaded is not one of them, also when it came with the app.
     */
    fun regionsWithUpdates(index: PackIndex, installed: Map<String, String>): List<Region> =
        index.packs.filter { p -> installed[p.id]?.let { it != p.sha256 } == true }
            .distinctBy { it.code }
            .map { Region(it.code, it.prefecture, RegionPacks.regionName(it.prefecture, false, index)) }

    /** Which pack list was told about: its date and a hash of every pack's checksum, so two lists of one day differ. */
    fun key(index: PackIndex): String {
        val md = MessageDigest.getInstance("SHA-256")
        index.packs.sortedBy { it.id }.forEach { md.update("${it.id}=${it.sha256}\n".toByteArray()) }
        return index.version + ":" + md.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * One check: [fetch] only when the switch is [on] and a notification [canPost]; [post] only for a list with
     * updates not told about before ([told] is the last list's [key]).
     */
    suspend fun run(
        on: Boolean, canPost: Boolean, told: String?,
        installed: () -> Map<String, String>, fetch: suspend () -> PackIndex?, post: (List<Region>) -> Unit,
    ): Outcome {
        if (!on) return Outcome.Off
        if (!canPost) return Outcome.Muted
        val index = fetch() ?: return Outcome.Offline
        val regions = regionsWithUpdates(index, installed())
        if (regions.isEmpty()) return Outcome.NoUpdates
        val k = key(index)
        if (k == told) return Outcome.AlreadyTold
        post(regions)
        return Outcome.Told(regions, k)
    }

    /** "Saitama, Tokyo" or 埼玉県、東京都: romaji in English, as everywhere else. */
    fun names(regions: List<Region>, ja: Boolean, separator: String): String =
        regions.joinToString(separator) { if (ja) it.ja else it.en }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun told(context: Context): String? = prefs(context).getString(KEY_TOLD, null)

    fun setTold(context: Context, key: String) = prefs(context).edit().putString(KEY_TOLD, key).apply()

    /** The daily check runs while the switch is [on] and stops when it is turned off. */
    fun schedule(context: Context, on: Boolean) {
        val work = WorkManager.getInstance(context)
        if (!on) {
            work.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<PackUpdateWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PackUpdateEntryPoint {
    fun packs(): RegionPacks
    fun notifier(): AlertNotifier
    fun log(): FileLog
}

/** The daily region pack check (#394): see [PackUpdateCheck]. */
class PackUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, PackUpdateEntryPoint::class.java)
        val packs = deps.packs()
        val notifier = deps.notifier()
        val outcome = PackUpdateCheck.run(
            on = UpdateCheck.on(applicationContext),
            canPost = notifier.canPost(NotifyCategory.UPDATES),
            told = PackUpdateCheck.told(applicationContext),
            installed = { packs.installed.value },
            fetch = { packs.fetchIndex() },
            post = { notifier.notifyPackUpdates(it) },
        )
        if (outcome is PackUpdateCheck.Outcome.Told) PackUpdateCheck.setTold(applicationContext, outcome.key)
        deps.log().i("Packs", "Daily check: $outcome")
        // A day without a connection waits for the next day's run
        return Result.success()
    }
}
