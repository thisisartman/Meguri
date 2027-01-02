package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.UpdateInstall.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Background downloads, round 2 (owner 2027-01-02, "all 7" of the research's changes): Retry, updated after an
 * automatic install, the mobile data question and Wait for Wi-Fi, resuming a download, the moving bar while checking,
 * the notification permission line, and installing without a confirm as a self-update.
 */
class BackgroundDownloadsRound2Test {
    private val file = File("Meguri-0.8.6.apk")

    // ---------------------------------------------------------------- 1. Retry
    @Test fun aFailedDownloadOrCheckCanBeRetried() {
        assertTrue(BackgroundDownloads.retryable(UpdateInstall.Why.DOWNLOAD))
        assertTrue(BackgroundDownloads.retryable(UpdateInstall.Why.CHECK))
    }

    @Test fun anUpdateSignedDifferentlyIsNotRetried() {
        assertFalse(BackgroundDownloads.retryable(UpdateInstall.Why.NOT_THIS_APP))
    }

    @Test fun aFailureFromTheBackgroundIsShownOnThePageForThatVersionOnly() {
        assertEquals(UpdateInstall.Why.DOWNLOAD, BackgroundDownloads.restoreFailed("v0.8.6", "DOWNLOAD", "v0.8.6"))
        assertNull(BackgroundDownloads.restoreFailed("v0.8.6", "DOWNLOAD", "v0.8.7"))
        assertNull(BackgroundDownloads.restoreFailed(null, null, "v0.8.6"))
        assertNull(BackgroundDownloads.restoreFailed("v0.8.6", "SOMETHING_ELSE", "v0.8.6"))
    }

    @Test fun theFailureNotificationHasAnIdOfItsOwn() {
        // Sharing an id would replace another notification (the backup failure took 13 on testing)
        val ids = listOf(
            io.github.thisisartman.collectibles.alerts.AlertNotifier.TRIP_ID, io.github.thisisartman.collectibles.alerts.AlertNotifier.NUDGE_ID,
            io.github.thisisartman.collectibles.alerts.AlertNotifier.UPDATE_ID, io.github.thisisartman.collectibles.alerts.AlertNotifier.PACKS_ID,
            io.github.thisisartman.collectibles.alerts.AlertNotifier.GET_OFF_ID, io.github.thisisartman.collectibles.alerts.AlertNotifier.BACKUP_FAILED_ID,
            io.github.thisisartman.collectibles.alerts.AlertNotifier.BACKUP_REMIND_ID, io.github.thisisartman.collectibles.alerts.NearbyStack.SUMMARY_ID,
            io.github.thisisartman.collectibles.alerts.DownloadNotifier.UPDATE_PROGRESS_ID, io.github.thisisartman.collectibles.alerts.DownloadNotifier.PACKS_PROGRESS_ID,
            io.github.thisisartman.collectibles.alerts.DownloadNotifier.UPDATE_FAILED_ID,
            io.github.thisisartman.collectibles.alerts.DownloadNotifier.REGIONS_FAILED_ID,
        )
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it < 16 })
    }

    // ---------------------------------------------------------------- 2. Updated, after an automatic install
    @Test fun updatedIsToldWhenTheAutomaticInstallIsTheVersionNowInstalled() {
        assertTrue(BackgroundDownloads.announceUpdated("v0.8.6", "0.8.6"))
    }

    @Test fun updatedIsNotToldWithoutAnAutomaticInstall() {
        assertFalse(BackgroundDownloads.announceUpdated(null, "0.8.6"))
    }

    @Test fun updatedIsNotToldForAnotherVersion() {
        // An automatic install that never went through, then a version installed by hand
        assertFalse(BackgroundDownloads.announceUpdated("v0.8.6", "0.8.7"))
    }

    // ---------------------------------------------------------------- 3. Mobile data, Wait for Wi-Fi
    @Test fun aDownloadOnMobileDataAsksFirst() {
        assertTrue(BackgroundDownloads.askMobileData(metered = true))
        assertFalse(BackgroundDownloads.askMobileData(metered = false))
    }

    @Test fun waitForWifiWaitsThenDownloads() {
        val waiting = UpdateFlow.next(null, UpdateFlow.Event.Wait)
        assertEquals(State.Waiting, waiting)
        assertEquals(State.Downloading(0, 100), UpdateFlow.next(waiting, UpdateFlow.Event.Start(100)))
    }

    @Test fun waitingCanBeCancelled() {
        assertNull(UpdateFlow.next(State.Waiting, UpdateFlow.Event.Cancel))
    }

    @Test fun aFailureCanWaitForWifi() {
        assertEquals(State.Waiting, UpdateFlow.next(State.Failed(UpdateInstall.Why.DOWNLOAD), UpdateFlow.Event.Wait))
    }

    @Test fun aRunningDownloadDoesNotStartWaiting() {
        val s = State.Downloading(5, 100)
        assertEquals(s, UpdateFlow.next(s, UpdateFlow.Event.Wait))
        assertEquals(State.Ready(file), UpdateFlow.next(State.Ready(file), UpdateFlow.Event.Wait))
    }

    @Test fun regionsWaitingForWifiAreKeptAndReadBack() {
        val jobs = listOf("東京都" to true, "埼玉県" to false)
        assertEquals(jobs, BackgroundDownloads.decodeWifiJobs(BackgroundDownloads.encodeWifiJobs(jobs)))
        assertEquals(emptyList<Pair<String, Boolean>>(), BackgroundDownloads.decodeWifiJobs(emptySet()))
        // Something unreadable is left out, not a crash
        assertEquals(listOf("東京都" to false), BackgroundDownloads.decodeWifiJobs(setOf("東京都|0", "nonsense")))
    }

    @Test fun aRegionAddedTwiceWaitsOnce() {
        val jobs = BackgroundDownloads.addWifiJobs(listOf("東京都" to false), listOf("東京都" to true, "千葉県" to false))
        assertEquals(listOf("東京都" to true, "千葉県" to false), jobs)
    }

    // ---------------------------------------------------------------- 4. Resume where it stopped
    @Test fun aPartialDownloadAsksForTheRest() {
        assertEquals(4_000L, UpdateResume.rangeFrom(partLen = 4_000, total = 12_000))
    }

    @Test fun nothingToResumeStartsFromTheBeginning() {
        assertEquals(0L, UpdateResume.rangeFrom(partLen = 0, total = 12_000))
        // Longer than the release, or all of it (a check that failed): start again
        assertEquals(0L, UpdateResume.rangeFrom(partLen = 12_000, total = 12_000))
        assertEquals(0L, UpdateResume.rangeFrom(partLen = 13_000, total = 12_000))
    }

    @Test fun thePartialAnswerIsAppended() {
        assertEquals(UpdateResume.Answer.Append(4_000), UpdateResume.answer(4_000, 206, "bytes 4000-11999/12000"))
    }

    @Test fun aWholeFileAnswerStartsAgain() {
        assertEquals(UpdateResume.Answer.Restart, UpdateResume.answer(4_000, 200, null))
        assertEquals(UpdateResume.Answer.Restart, UpdateResume.answer(0, 200, null))
    }

    @Test fun aPartialAnswerFromElsewhereAsksAgainWithoutTheRange() {
        assertEquals(UpdateResume.Answer.Again, UpdateResume.answer(4_000, 206, "bytes 0-11999/12000"))
        assertEquals(UpdateResume.Answer.Again, UpdateResume.answer(4_000, 206, null))
        assertEquals(UpdateResume.Answer.Again, UpdateResume.answer(4_000, 416, null))
    }

    @Test fun anyOtherAnswerFails() {
        assertEquals(UpdateResume.Answer.Fail, UpdateResume.answer(0, 404, null))
        assertEquals(UpdateResume.Answer.Fail, UpdateResume.answer(0, 206, "bytes 0-9/12000"))
        assertEquals(UpdateResume.Answer.Fail, UpdateResume.answer(4_000, 500, null))
    }

    // ---------------------------------------------------------------- 5. The moving bar while checking
    @Test fun checkingTheDownloadMovesTheBar() {
        assertEquals(BackgroundDownloads.Bar(0, 0, moving = true), BackgroundDownloads.bar(12_000, 12_000))
    }

    @Test fun downloadingShowsHowFar() {
        assertEquals(BackgroundDownloads.Bar(100, 33, moving = false), BackgroundDownloads.bar(4_000, 12_000))
    }

    @Test fun anUnknownSizeMovesTheBar() {
        assertEquals(BackgroundDownloads.Bar(100, 0, moving = true), BackgroundDownloads.bar(4_000, -1))
    }

    // ---------------------------------------------------------------- 7. Notification permission
    @Test fun theRowSaysWhyWhileAndroidAsks() {
        assertEquals(BackgroundDownloads.Sub.ASKING, BackgroundDownloads.sub(on = true, notificationsAllowed = false, asking = true))
    }

    @Test fun refusedNotificationsKeepTheSwitchAndSaySo() {
        assertEquals(BackgroundDownloads.Sub.IN_APP_ONLY, BackgroundDownloads.sub(on = true, notificationsAllowed = false, asking = false))
    }

    @Test fun otherwiseTheRowKeepsItsLine() {
        assertEquals(BackgroundDownloads.Sub.PLAIN, BackgroundDownloads.sub(on = true, notificationsAllowed = true, asking = false))
        assertEquals(BackgroundDownloads.Sub.PLAIN, BackgroundDownloads.sub(on = false, notificationsAllowed = false, asking = false))
    }

    @Test fun onlyAndroid13AndUpAsks() {
        assertTrue(BackgroundDownloads.askNotifications(sdk = 33, granted = false, turningOn = true))
        assertFalse(BackgroundDownloads.askNotifications(sdk = 32, granted = false, turningOn = true))
        assertFalse(BackgroundDownloads.askNotifications(sdk = 34, granted = true, turningOn = true))
        assertFalse(BackgroundDownloads.askNotifications(sdk = 34, granted = false, turningOn = false))
    }

    // ---------------------------------------------------------------- self-update without a confirm
    @Test fun android12UpInstallsItsOwnUpdateWithoutAskingWhoeverInstalledIt() {
        // A self-update qualifies whether or not Meguri is the installer of record (PackageInstallerSession, isSelfUpdate)
        assertEquals(BackgroundDownloads.InstallMode.SILENT, BackgroundDownloads.installMode(sdk = 31, canInstall = true, otherUpdateOwner = false))
        assertEquals(BackgroundDownloads.InstallMode.SILENT, BackgroundDownloads.installMode(sdk = 36, canInstall = true, otherUpdateOwner = false))
    }

    @Test fun anotherUpdateOwnerOrOlderAndroidAsksToConfirm() {
        assertEquals(BackgroundDownloads.InstallMode.CONFIRM, BackgroundDownloads.installMode(sdk = 34, canInstall = true, otherUpdateOwner = true))
        assertEquals(BackgroundDownloads.InstallMode.CONFIRM, BackgroundDownloads.installMode(sdk = 30, canInstall = true, otherUpdateOwner = false))
        assertEquals(BackgroundDownloads.InstallMode.CONFIRM, BackgroundDownloads.installMode(sdk = 29, canInstall = true, otherUpdateOwner = false))
    }

    @Test fun notAllowedToInstallAppsFallsBackToTheInstallButton() {
        assertEquals(BackgroundDownloads.InstallMode.INSTALL_BUTTON, BackgroundDownloads.installMode(sdk = 34, canInstall = false, otherUpdateOwner = false))
    }
}
