package io.github.thisisartman.collectibles.ui

import android.content.Intent
import io.github.thisisartman.collectibles.MainActivity
import io.github.thisisartman.collectibles.location.Fix

/** Something the app was opened for from outside: an alert tapped, its Collect action, or the Trip mode tile. */
sealed interface AppRequest {
    data class OpenItem(val itemId: String) : AppRequest
    data class Collect(val itemId: String, val fix: Fix?) : AppRequest
    data object StartTrip : AppRequest
    data class Share(val uris: List<android.net.Uri>) : AppRequest
    /** A Google Maps link shared from Maps (2026-12-09): Trip, reading it. */
    data class TripLink(val text: String) : AppRequest
    data class Attach(val itemId: String, val uri: android.net.Uri) : AppRequest
    /** An app shortcut on the launcher icon (#205). */
    data class Shortcut(val target: ShortcutTarget) : AppRequest
    /** Take photo on the suggestion after a collect (#228): the camera, for that find's place photo. */
    data class PlacePhoto(val findId: String) : AppRequest
    /** The update notification: More with the update note; [start] also starts the download, as its Update button does. */
    data class Update(val start: Boolean) : AppRequest
    /** A backup, restore or backup reminder notification (#363): a Settings page, Data & backup. */
    data class OpenPage(val page: String) : AppRequest
    /** The region pack update notification (#394): Settings › Catalogue, where "Update all" is. */
    data object Catalogue : AppRequest

    companion object {
        /**
         * Whether an intent's internal extras are the app's own (A8): its notifications, the Trip tile and the
         * new-photo hint carry this install's token ([InternalToken]); another app can't know it, so what it sends
         * in those extras is ignored. The launcher shortcuts carry no token and only open a page.
         */
        fun trusted(sent: String?, ours: String?): Boolean = sent != null && ours != null && sent == ours

        /** Only the pages a notification opens (Data & backup; Nearby, from the stacked alerts, #363); any other name opens nothing. */
        fun openPage(page: String?): OpenPage? =
            page?.takeIf { it == MoreStart.DATA || it == io.github.thisisartman.collectibles.alerts.NearbyStack.PAGE }?.let { OpenPage(it) }

        /** A picture's address from the app's own hint: only a content address, never a file in the app's folders. */
        fun contentOnly(uri: String?): android.net.Uri? =
            uri?.takeIf { it.startsWith("content://") }?.let { android.net.Uri.parse(it) }

        fun from(intent: Intent?, token: String?): AppRequest? {
            intent ?: return null
            // Photos shared from the gallery (#80): one, or several at once
            when (intent.action) {
                Intent.ACTION_SEND -> {
                    androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
                        ?.let { return Share(listOf(it)) }
                    // Text with a web address in it: only read as a link, never run
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.take(4_000)?.takeIf { t ->
                        io.github.thisisartman.collectibles.data.MapsLink.findUrl(t)?.let { u ->
                            io.github.thisisartman.collectibles.data.MapsLink.isShort(u) || io.github.thisisartman.collectibles.data.MapsLink.parse(u) != null
                        } == true
                    }?.let { return TripLink(it) }
                }
                Intent.ACTION_SEND_MULTIPLE -> androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
                    ?.takeIf { it.isNotEmpty() }?.let { return Share(it.toList()) }
            }
            // Only a launcher shortcut from anyone; everything below only from the app itself (A8)
            if (!trusted(intent.getStringExtra(MainActivity.EXTRA_TOKEN), token)) {
                return ShortcutTarget.from(intent.getStringExtra(MainActivity.EXTRA_SHORTCUT))?.let { Shortcut(it) }
            }
            // The new-photo hint (M7)
            intent.getStringExtra(MainActivity.EXTRA_ATTACH_ITEM)?.let { id ->
                contentOnly(intent.getStringExtra(MainActivity.EXTRA_ATTACH_URI))?.let { return Attach(id, it) }
            }
            contentOnly(intent.getStringExtra(MainActivity.EXTRA_SHARE_URI))?.let { return Share(listOf(it)) }
            intent.getStringExtra(MainActivity.EXTRA_PLACE_PHOTO_FIND)?.let { return PlacePhoto(it) }
            intent.getStringExtra(MainActivity.EXTRA_COLLECT_ITEM)?.let { id ->
                val fix = if (intent.hasExtra(MainActivity.EXTRA_FIX_LAT)) Fix(
                    intent.getDoubleExtra(MainActivity.EXTRA_FIX_LAT, 0.0), intent.getDoubleExtra(MainActivity.EXTRA_FIX_LNG, 0.0),
                    if (intent.hasExtra(MainActivity.EXTRA_FIX_ACC)) intent.getFloatExtra(MainActivity.EXTRA_FIX_ACC, 0f) else null,
                    intent.getLongExtra(MainActivity.EXTRA_FIX_TIME, 0L),
                ) else null
                return Collect(id, fix)
            }
            intent.getStringExtra(MainActivity.EXTRA_OPEN_ITEM)?.let { return OpenItem(it) }
            if (intent.getBooleanExtra(MainActivity.EXTRA_START_TRIP, false)) return StartTrip
            when (intent.getStringExtra(MainActivity.EXTRA_UPDATE)) {
                MainActivity.UPDATE_SHOW -> return Update(start = false)
                MainActivity.UPDATE_START -> return Update(start = true)
            }
            openPage(intent.getStringExtra(MainActivity.EXTRA_OPEN_PAGE))?.let { return it }
            if (intent.getBooleanExtra(MainActivity.EXTRA_CATALOGUE, false)) return Catalogue
            ShortcutTarget.from(intent.getStringExtra(MainActivity.EXTRA_SHORTCUT))?.let { return Shortcut(it) }
            return null
        }
    }
}
