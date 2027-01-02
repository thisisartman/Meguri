package io.github.thisisartman.collectibles.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.BuildConfig
import io.github.thisisartman.collectibles.R

/**
 * About, laid out like the open-source apps on the owner's phone (Fossify Gallery and Calendar, Breezy Weather,
 * Organic Maps; owner 2026-11-09): a header with icon, name and version, then credits, privacy and developer
 * sections. Every credit links to its project and to its licence.
 */
data class Credit(val name: String, @StringRes val use: Int, val licence: String?, val url: String?, val licenceUrl: String?)

private const val APACHE = "https://www.apache.org/licenses/LICENSE-2.0"
private const val OFL = "https://openfontlicense.org"
private const val CC0 = "https://creativecommons.org/publicdomain/zero/1.0/"

/** Map, places and catalogue data. */
val SOURCES = listOf(
    Credit("OpenStreetMap", R.string.credit_osm, "ODbL", "https://www.openstreetmap.org/copyright", "https://opendatacommons.org/licenses/odbl/"),
    Credit("OpenFreeMap", R.string.credit_openfreemap, "OpenMapTiles", "https://openfreemap.org", "https://github.com/openmaptiles/openmaptiles/blob/master/LICENSE.md"),
    Credit("Protomaps", R.string.credit_protomaps, "BSD-3-Clause", "https://protomaps.com", "https://github.com/protomaps/basemaps/blob/main/LICENSE.md"),
    Credit("Nominatim", R.string.credit_nominatim, "ODbL", "https://nominatim.org", "https://operations.osmfoundation.org/policies/nominatim/"),
    Credit("Eki kara Manhole", R.string.credit_ekikara, "© GKP", "https://ekikaramanhole.whitebeach.org/", "https://www.gk-p.jp/mhcard/"),
    Credit("国土交通省 (MLIT): dam cards", R.string.credit_mlit_dams, "PDL 1.0", "https://www.mlit.go.jp/river/kankyo/campaign/shunnkan/damcard.html", "https://www.digital.go.jp/resources/open_data/public_data_license_v1.0"),
    // Roadside stations: MLIT's list.xlsx (as of R8.9.4), positions from OpenStreetMap (build_michi.py, 2026-11-08)
    Credit("国土交通省 (MLIT): roadside stations", R.string.credit_mlit_michi, "PDL 1.0", "https://www.mlit.go.jp/road/Michi-no-Eki/list.html", "https://www.digital.go.jp/resources/open_data/public_data_license_v1.0"),
    // A few dam positions came from Wikidata (loadgeo.py: wikidata_st_dams.json, wikidata_gongendo.json)
    Credit("Wikidata", R.string.credit_wikidata, "CC0 1.0", "https://www.wikidata.org", CC0),
    // Railway line colours missing from OpenStreetMap (tools: line_colours.py, data/line-colours.json)
    Credit("Wikipedia (日本語)", R.string.credit_wikipedia, "CC BY-SA 4.0", "https://ja.wikipedia.org", "https://creativecommons.org/licenses/by-sa/4.0/"),
    Credit("国土地理院 (GSI)", R.string.credit_gsi, "Terms", "https://www.gsi.go.jp/kikakuchousei/kikakuchousei40182.html", "https://www.gsi.go.jp/LAW/2930-index.html"),
)

/** Fonts and icon sets. */
val ART = listOf(
    Credit("Noto Sans", R.string.credit_noto, "SIL OFL 1.1", "https://fonts.google.com/noto/specimen/Noto+Sans", OFL),
    Credit("M PLUS Rounded 1c", R.string.credit_mplus, "SIL OFL 1.1", "https://fonts.google.com/specimen/M+PLUS+Rounded+1c", OFL),
    Credit("Material Icons", R.string.credit_material_icons, "Apache 2.0", "https://fonts.google.com/icons", APACHE),
    Credit("Maki", R.string.credit_maki, "CC0 1.0", "https://github.com/mapbox/maki", CC0),
    Credit("Temaki", R.string.credit_temaki, "CC0 1.0", "https://github.com/rapideditor/temaki", CC0),
)

/** Libraries the app is built with. */
val LIBRARIES = listOf(
    Credit("Jetpack Compose and Material 3", R.string.credit_compose, "Apache 2.0", "https://developer.android.com/compose", APACHE),
    Credit("AndroidX (Activity, Lifecycle, Navigation)", R.string.credit_androidx, "Apache 2.0", "https://developer.android.com/jetpack/androidx", APACHE),
    Credit("Room", R.string.credit_room, "Apache 2.0", "https://developer.android.com/jetpack/androidx/releases/room", APACHE),
    Credit("WorkManager", R.string.credit_work, "Apache 2.0", "https://developer.android.com/jetpack/androidx/releases/work", APACHE),
    Credit("Hilt (Dagger)", R.string.credit_hilt, "Apache 2.0", "https://dagger.dev/hilt/", APACHE),
    Credit("kotlinx.serialization", R.string.credit_serialization, "Apache 2.0", "https://github.com/Kotlin/kotlinx.serialization", APACHE),
    Credit("MapLibre Native", R.string.credit_maplibre, "BSD-2-Clause", "https://github.com/maplibre/maplibre-native", "https://github.com/maplibre/maplibre-native/blob/main/LICENSE.md"),
    Credit("Google Play services location", R.string.credit_play_location, "Android SDK terms", "https://developers.google.com/android/guides/overview", "https://developer.android.com/studio/terms"),
    Credit("ML Kit (Japanese text)", R.string.credit_mlkit, "ML Kit terms", "https://developers.google.com/ml-kit", "https://developers.google.com/ml-kit/terms"),
)

/**
 * Apps whose ideas Meguri follows; no code is taken from any of them (owner, 2026-11-28). Each says what came from it,
 * as the code and its history record it (#300): Immich's map (MapMarkers, MeguriMap), Organic Maps' distance arrow,
 * detail rows and About (Compass, ThingDetails, AboutPages), Image Toolbox's crop frames (PhotoEdit), AFinity's What's
 * new box (WhatsNew), Fossify's and Breezy Weather's About (AboutPages), KashCal's changelog list. Several are GPL or
 * have no standard licence, so from them only the idea, never code.
 */
val INSPIRATION = listOf(
    Credit("Immich", R.string.credit_immich, "AGPL 3.0", "https://github.com/immich-app/immich", "https://www.gnu.org/licenses/agpl-3.0.html"),
    Credit("Organic Maps", R.string.credit_organic_maps, "Apache 2.0", "https://github.com/organicmaps/organicmaps", APACHE),
    Credit("Image Toolbox", R.string.credit_image_toolbox, "Apache 2.0", "https://github.com/T8RIN/ImageToolbox", APACHE),
    Credit("AFinity", R.string.credit_afinity, "GPL 3.0", "https://github.com/MakD/AFinity", "https://www.gnu.org/licenses/gpl-3.0.html"),
    Credit("Fossify Gallery and Calendar", R.string.credit_about_layout, "GPL 3.0", "https://github.com/FossifyOrg", "https://www.gnu.org/licenses/gpl-3.0.html"),
    Credit("Breezy Weather", R.string.credit_about_layout, "LGPL 3.0", "https://github.com/breezy-weather/breezy-weather", "https://www.gnu.org/licenses/lgpl-3.0.html"),
    Credit("Cashew", R.string.credit_cashew, "GPL 3.0", "https://github.com/jameskokoska/Cashew", "https://www.gnu.org/licenses/gpl-3.0.html"),
    Credit("KashCal", R.string.credit_kashcal, null, "https://github.com/KashCal/KashCal", null),
)

fun openLink(context: Context, url: String) {
    // With nothing to open it (no browser, a work profile), copy the address and say so (#282 AB1: it did nothing)
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        runCatching {
            context.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("link", url))
            // Android 13 and later confirms a copy itself (#282 AB2); the link still needs saying why it was copied
            android.widget.Toast.makeText(context, context.getString(io.github.thisisartman.collectibles.R.string.link_copied), android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

/** Icon, name and version at the top of About; tapping the version copies it (for bug reports). */
@Composable
fun AboutHeader() {
    val context = LocalContext.current
    val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val copied = stringResource(R.string.about_version_copied)
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_launcher_monochrome), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        }
        Text(stringResource(R.string.about_app_name), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.about_version, version),
            Modifier.clip(MaterialTheme.shapes.small).clickable {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Meguri", version))
                // Android 13 and later shows its own "Copied" (#282 AB2)
                if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            }.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 14.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One credit: name (opens the project), what it is used for, and the licence (opens the licence). The address under
 * it only with [showUrl], on Privacy, where which site you reach is the point; on the credit lists the linked name
 * already opens it (review So1, #324)
 */
@Composable
fun CreditRow(c: Credit, showUrl: Boolean = false) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().then(if (c.url != null) Modifier.tapShape { openLink(context, c.url) } else Modifier).heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(c.use), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (showUrl && c.url != null) Text(c.url.removePrefix("https://").removeSuffix("/"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (c.licence != null && c.licenceUrl != null) TextButton(onClick = { openLink(context, c.licenceUrl) }) { Text(c.licence, maxLines = 1) }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun CreditList(intro: String?, credits: List<Credit>) {
    Column(verticalArrangement = Arrangement.Top) {
        if (intro != null) Text(
            intro, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        credits.forEach { CreditRow(it) }
    }
}

/** What stays on the phone and what goes online, each service linked. */
@Composable
fun PrivacyPage() {
    Text(
        stringResource(R.string.privacy_intro), Modifier.padding(16.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
    // B3: what the files you save hold
    Text(
        stringResource(R.string.privacy_exact), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        stringResource(R.string.privacy_online), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
    )
    Text(
        stringResource(R.string.privacy_online_sub), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    listOf(
        Credit("OpenFreeMap", R.string.privacy_tiles, "Privacy", "https://openfreemap.org", "https://openfreemap.org/privacy/"),
        Credit("Nominatim", R.string.privacy_places, "Privacy", "https://nominatim.org", "https://osmfoundation.org/wiki/Privacy_Policy"),
        Credit("FOSSGIS routing", R.string.privacy_route, "Privacy", "https://routing.openstreetmap.de", "https://www.fossgis.de/datenschutzerkl%C3%A4rung/"),
        // Region downloads come from the meguri-data releases (was missing from this list, found 2026-11-20)
        Credit("GitHub", R.string.privacy_regions, "Privacy", "https://github.com/thisisartman/meguri-data", "https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement"),
        // Check for updates (#131), only with its switch on in Help and about
        Credit("GitHub", R.string.privacy_updates, "Privacy", "https://github.com/thisisartman/Meguri/releases", "https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement"),
        Credit("Eki kara Manhole", R.string.privacy_cards, "Site", "https://ekikaramanhole.whitebeach.org/", "https://ekikaramanhole.whitebeach.org/"),
        Credit("Google Maps", R.string.privacy_directions, "Privacy", "https://www.google.com/maps", "https://policies.google.com/privacy"),
        // Backup places added in 0.6.0 (#137)
        Credit("Google Drive", R.string.privacy_drive, "Privacy", "https://drive.google.com", "https://policies.google.com/privacy"),
        Credit("WebDAV", R.string.privacy_webdav, null, null, null),
        // B2: Send feedback mails the developer
        Credit(stringResource(R.string.feedback_title), R.string.privacy_feedback, null, null, null),
        // Reports from an item's page mail the developer too (0.8.5; were GitHub forms)
        Credit(stringResource(R.string.report_privacy_name), R.string.privacy_reports, null, null, null),
        Credit("Google Play services", R.string.privacy_play, "Privacy", "https://developers.google.com/ml-kit", "https://policies.google.com/privacy"),
    ).forEach { CreditRow(it, showUrl = true) }
}

/**
 * "Update available: v0.7.0" with Update (#131, #222): Update downloads the release's APK with its progress shown,
 * checks it, then Install hands it to Android's installer. A release with no APK, or a check that fails, offers the
 * release page instead. Nothing when there is no newer release.
 */
@Composable
fun UpdateNote(onHelp: (() -> Unit)? = null) {
    val release = io.github.thisisartman.collectibles.data.UpdateCheck.available.value ?: return
    val context = LocalContext.current
    val install = io.github.thisisartman.collectibles.data.UpdateInstall
    val state = install.state.value
    androidx.compose.material3.Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val text = when (state) {
                    is io.github.thisisartman.collectibles.data.UpdateInstall.State.Downloading ->
                        stringResource(R.string.update_downloading, if (state.total > 0) (state.done * 100 / state.total).toInt() else 0)
                    io.github.thisisartman.collectibles.data.UpdateInstall.State.Checking -> stringResource(R.string.update_checking)
                    is io.github.thisisartman.collectibles.data.UpdateInstall.State.Installing -> stringResource(R.string.update_installing, release.tag)
                    io.github.thisisartman.collectibles.data.UpdateInstall.State.Waiting -> stringResource(R.string.dl_waiting_wifi)
                    is io.github.thisisartman.collectibles.data.UpdateInstall.State.Ready -> stringResource(R.string.update_ready, release.tag)
                    is io.github.thisisartman.collectibles.data.UpdateInstall.State.Failed -> stringResource(
                        when (state.why) {
                            io.github.thisisartman.collectibles.data.UpdateInstall.Why.DOWNLOAD -> R.string.update_failed_download
                            io.github.thisisartman.collectibles.data.UpdateInstall.Why.CHECK -> R.string.update_failed_check
                            io.github.thisisartman.collectibles.data.UpdateInstall.Why.NOT_THIS_APP -> R.string.update_failed_signature
                        },
                    )
                    null -> stringResource(R.string.update_available, release.tag)
                }
                Text(
                    text, Modifier.weight(1f).padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                when {
                    state is io.github.thisisartman.collectibles.data.UpdateInstall.State.Ready ->
                        TextButton(onClick = { install.install(context) }) { Text(stringResource(R.string.update_install)) }
                    // Retry continues the download from where it stopped (0.8.5); an update signed unlike the app offers its page
                    state is io.github.thisisartman.collectibles.data.UpdateInstall.State.Failed && release.apk != null &&
                        io.github.thisisartman.collectibles.data.BackgroundDownloads.retryable(state.why) ->
                        TextButton(onClick = { requestUpdate(context, release) }) { Text(stringResource(R.string.dl_retry)) }
                    state is io.github.thisisartman.collectibles.data.UpdateInstall.State.Failed ->
                        TextButton(onClick = { install.clear(context); openLink(context, release.url) }) { Text(stringResource(R.string.update_page)) }
                    // Cancel (no Pause): the next Update continues where it stopped
                    state is io.github.thisisartman.collectibles.data.UpdateInstall.State.Downloading ||
                        state == io.github.thisisartman.collectibles.data.UpdateInstall.State.Waiting ->
                        TextButton(onClick = { install.cancel(context); io.github.thisisartman.collectibles.alerts.DownloadNotifier(context).cancelProgress() }) {
                            Text(stringResource(R.string.cancel))
                        }
                    state != null -> Unit
                    // No APK in this release (or not one named for it): its page, as before
                    release.apk == null -> TextButton(onClick = { openLink(context, release.url) }) { Text(stringResource(R.string.update_button)) }
                    else -> TextButton(onClick = { requestUpdate(context, release) }) { Text(stringResource(R.string.update_button)) }
                }
            }
            if (state is io.github.thisisartman.collectibles.data.UpdateInstall.State.Downloading) androidx.compose.material3.LinearProgressIndicator(
                progress = { if (state.total > 0) (state.done.toFloat() / state.total).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 8.dp),
            )
            // Checking the download: a moving bar, as in the notification (0.8.5)
            if (state == io.github.thisisartman.collectibles.data.UpdateInstall.State.Checking) androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 8.dp),
            )
            // Just before Android's installer opens (owner, 2026-12-04): what to do when Play Protect warns
            // Pulled left by the button's own 12 dp, so its words start under the line above (handbook rule 5)
            if (onHelp != null && release.apk != null) TextButton(onClick = onHelp, modifier = Modifier.offset(x = (-12).dp).padding(bottom = 2.dp)) {
                Text(stringResource(R.string.install_help_link))
            }
        }
    }
}

/**
 * Installing updates: Play Protect warnings (owner, 2026-12-04). Meguri comes from GitHub, not the Play Store, so
 * Android asks once to allow installs from Meguri, and Play Protect may warn about an app it has not scanned. Each
 * step has the owner's S23 screenshot of it (2026-12-14), and its words follow what those show.
 */
@Composable
fun InstallHelpPage() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        listOf(
            R.string.install_help_intro to emptyList(),
            R.string.install_help_1 to listOf(R.drawable.install_help_allow),
            R.string.install_help_2 to listOf(R.drawable.install_help_update),
            // Before and after More details
            R.string.install_help_3 to listOf(R.drawable.install_help_scan, R.drawable.install_help_details),
            R.string.install_help_4 to listOf(R.drawable.install_help_done),
            R.string.install_help_safe to emptyList(),
        ).forEach { (s, pictures) ->
            Text(stringResource(s), Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium)
            // What Android shows at this step; the words above say it, so the pictures need no description of their own
            if (pictures.isNotEmpty()) Row(Modifier.padding(top = 2.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pictures.forEach { p ->
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(p), contentDescription = null,
                        modifier = Modifier.weight(1f, fill = false).widthIn(max = 280.dp).clip(MaterialTheme.shapes.medium),
                        contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                    )
                }
            }
        }
    }
}


/**
 * The one-time prompt (0.8.5, owner 2027-01-02): the first time an update download finishes, it asks once whether
 * updates should install by themselves. Two buttons, no switch (round 2): Install automatically turns the switch on,
 * Not now leaves it off; either way it never shows again.
 */
@Composable
fun AutoInstallPrompt() {
    val context = LocalContext.current
    val downloads = io.github.thisisartman.collectibles.data.BackgroundDownloads
    androidx.compose.runtime.LaunchedEffect(Unit) { downloads.loadPrompt(context) }
    if (!downloads.prompt.value) return
    val version = io.github.thisisartman.collectibles.data.UpdateCheck.available.value?.tag?.removePrefix("v")
    val canInstall = context.packageManager.canRequestPackageInstalls()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { downloads.promptDone(context) },
        title = { Text(stringResource(R.string.auto_prompt_title)) },
        text = {
            Column {
                if (version != null) Text(stringResource(R.string.auto_prompt_text, version))
                // Android asks once before Meguri may install apps at all
                if (!canInstall) Text(stringResource(R.string.auto_prompt_allow), Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { downloads.setAutoInstall(context, true); downloads.promptDone(context) }) { Text(stringResource(R.string.auto_install)) }
        },
        dismissButton = { TextButton(onClick = { downloads.promptDone(context) }) { Text(stringResource(R.string.update_not_now)) } },
    )
}

/**
 * The mobile data question (0.8.5, round 2): a Download tapped on a metered network asks each time, with the size.
 * Download goes ahead; Wait for Wi-Fi queues it to start by itself on Wi-Fi.
 */
@Composable
fun MobileDataDialog(size: String, onDownload: () -> Unit, onWait: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dl_metered_title)) },
        text = { Text(stringResource(R.string.dl_metered_text, size)) },
        confirmButton = { TextButton(onClick = onDownload) { Text(stringResource(R.string.update_download_action)) } },
        dismissButton = { TextButton(onClick = onWait) { Text(stringResource(R.string.dl_wait_wifi)) } },
    )
}

/** Update, Download in the sheet, or Download in the notification with Meguri opening: asks first on mobile data. */
fun requestUpdate(context: android.content.Context, release: io.github.thisisartman.collectibles.data.UpdateCheck.Release) {
    val metered = context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
    if (io.github.thisisartman.collectibles.data.BackgroundDownloads.askMobileData(metered)) updateAsk.value = release
    else io.github.thisisartman.collectibles.data.UpdateInstall.start(context, release)
}

/** The release waiting on the mobile data question, or null. */
val updateAsk = androidx.compose.runtime.mutableStateOf<io.github.thisisartman.collectibles.data.UpdateCheck.Release?>(null)

/** Shown from the app frame, so the question appears wherever the Download was tapped. */
@Composable
fun UpdateMobileDataAsk() {
    val context = LocalContext.current
    val release = updateAsk.value ?: return
    val size = android.text.format.Formatter.formatShortFileSize(context, release.apk?.size ?: 0L)
    MobileDataDialog(
        size = size,
        onDownload = { updateAsk.value = null; io.github.thisisartman.collectibles.data.UpdateInstall.start(context, release) },
        onWait = { updateAsk.value = null; io.github.thisisartman.collectibles.data.UpdateInstall.start(context, release, waitForWifi = true) },
        onDismiss = { updateAsk.value = null },
    )
}
