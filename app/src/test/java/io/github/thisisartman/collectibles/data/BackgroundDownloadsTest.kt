package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.UpdateInstall.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Background downloads (0.8.5, owner 2027-01-02): the update's steps, auto install, the one-time prompt and routing. */
class BackgroundDownloadsTest {
    private val file = File("Meguri-0.8.6.apk")

    // ---------------------------------------------------------------- the update's steps
    @Test fun startFromIdleDownloadsFromZero() {
        assertEquals(State.Downloading(0, 100), UpdateFlow.next(null, UpdateFlow.Event.Start(100)))
    }

    @Test fun progressMovesTheBar() {
        assertEquals(State.Downloading(40, 100), UpdateFlow.next(State.Downloading(0, 100), UpdateFlow.Event.Progress(40, 100)))
    }

    @Test fun downloadedThenChecking() {
        assertEquals(State.Checking, UpdateFlow.next(State.Downloading(100, 100), UpdateFlow.Event.Downloaded))
    }

    @Test fun checkedIsReady() {
        assertEquals(State.Ready(file), UpdateFlow.next(State.Checking, UpdateFlow.Event.Checked(file)))
    }

    @Test fun aFailedCheckIsFailed() {
        assertEquals(State.Failed(UpdateInstall.Why.CHECK), UpdateFlow.next(State.Checking, UpdateFlow.Event.Rejected(UpdateInstall.Why.CHECK)))
        assertEquals(State.Failed(UpdateInstall.Why.DOWNLOAD), UpdateFlow.next(State.Downloading(5, 100), UpdateFlow.Event.Rejected(UpdateInstall.Why.DOWNLOAD)))
    }

    @Test fun readyThenInstalling() {
        assertEquals(State.Installing(file), UpdateFlow.next(State.Ready(file), UpdateFlow.Event.InstallStarted))
    }

    @Test fun aFailedInstallFallsBackToInstall() {
        assertEquals(State.Ready(file), UpdateFlow.next(State.Installing(file), UpdateFlow.Event.InstallFailed))
    }

    @Test fun oneDownloadAtATime() {
        val s = State.Downloading(10, 100)
        assertSame(s, UpdateFlow.next(s, UpdateFlow.Event.Start(100)))
        assertSame(State.Checking, UpdateFlow.next(State.Checking, UpdateFlow.Event.Start(100)))
        val i = State.Installing(file)
        assertSame(i, UpdateFlow.next(i, UpdateFlow.Event.Start(100)))
    }

    @Test fun aFailureCanBeTriedAgain() {
        assertEquals(State.Downloading(0, 100), UpdateFlow.next(State.Failed(UpdateInstall.Why.DOWNLOAD), UpdateFlow.Event.Start(100)))
    }

    @Test fun cancelGoesBackToIdle() {
        assertNull(UpdateFlow.next(State.Downloading(10, 100), UpdateFlow.Event.Cancel))
        assertNull(UpdateFlow.next(State.Checking, UpdateFlow.Event.Cancel))
    }

    @Test fun cancelLeavesAFinishedDownload() {
        assertEquals(State.Ready(file), UpdateFlow.next(State.Ready(file), UpdateFlow.Event.Cancel))
    }

    @Test fun eventsOutOfTurnChangeNothing() {
        assertNull(UpdateFlow.next(null, UpdateFlow.Event.Progress(1, 2)))
        assertNull(UpdateFlow.next(null, UpdateFlow.Event.InstallStarted))
        assertEquals(State.Ready(file), UpdateFlow.next(State.Ready(file), UpdateFlow.Event.Downloaded))
    }

    @Test fun installStartsOnlyFromReady() {
        assertEquals(State.Checking, UpdateFlow.next(State.Checking, UpdateFlow.Event.InstallStarted))
    }

    // ---------------------------------------------------------------- install automatically, and the prompt
    @Test fun autoInstallOnInstallsAndNeverPrompts() {
        assertEquals(BackgroundDownloads.AfterReady(install = true, prompt = false), BackgroundDownloads.afterReady(autoInstall = true, prompted = false))
        assertEquals(BackgroundDownloads.AfterReady(install = true, prompt = false), BackgroundDownloads.afterReady(autoInstall = true, prompted = true))
    }

    @Test fun autoInstallOffWaitsForInstall() {
        assertFalse(BackgroundDownloads.afterReady(autoInstall = false, prompted = true).install)
        assertFalse(BackgroundDownloads.afterReady(autoInstall = false, prompted = false).install)
    }

    @Test fun thePromptShowsOnceOnly() {
        var prompted = false
        val shown = (1..3).count {
            val a = BackgroundDownloads.afterReady(autoInstall = false, prompted = prompted)
            if (a.prompt) prompted = true
            a.prompt
        }
        assertEquals(1, shown)
    }

    // ---------------------------------------------------------------- how it installs
    @Test fun android12UpWithMeguriAsInstallerInstallsWithoutAsking() {
        assertEquals(BackgroundDownloads.InstallMode.SILENT, BackgroundDownloads.installMode(sdk = 31, installerIsUs = true, canInstall = true))
        assertEquals(BackgroundDownloads.InstallMode.SILENT, BackgroundDownloads.installMode(sdk = 36, installerIsUs = true, canInstall = true))
    }

    @Test fun anotherInstallerOrOlderAndroidAsksToConfirm() {
        assertEquals(BackgroundDownloads.InstallMode.CONFIRM, BackgroundDownloads.installMode(sdk = 34, installerIsUs = false, canInstall = true))
        assertEquals(BackgroundDownloads.InstallMode.CONFIRM, BackgroundDownloads.installMode(sdk = 30, installerIsUs = true, canInstall = true))
        assertEquals(BackgroundDownloads.InstallMode.CONFIRM, BackgroundDownloads.installMode(sdk = 29, installerIsUs = false, canInstall = true))
    }

    @Test fun notAllowedToInstallFallsBackToTheInstallButton() {
        assertEquals(BackgroundDownloads.InstallMode.INSTALL_BUTTON, BackgroundDownloads.installMode(sdk = 34, installerIsUs = true, canInstall = false))
    }

    // ---------------------------------------------------------------- where downloads run
    @Test fun offKeepsTheDownloadInTheApp() {
        assertEquals(BackgroundDownloads.Route.IN_APP, BackgroundDownloads.route(false))
        assertEquals(BackgroundDownloads.Route.BACKGROUND, BackgroundDownloads.route(true))
    }

    @Test fun regionAndCardDownloadsGoToTheBackgroundOnlyWhenOn() {
        assertTrue(BackgroundDownloads.keepAlive(on = true, regionBusy = true, cardsBusy = false))
        assertTrue(BackgroundDownloads.keepAlive(on = true, regionBusy = false, cardsBusy = true))
        assertFalse(BackgroundDownloads.keepAlive(on = true, regionBusy = false, cardsBusy = false))
        assertFalse(BackgroundDownloads.keepAlive(on = false, regionBusy = true, cardsBusy = true))
    }

    @Test fun theRegionLineNamesTheRegionItsPercentAndTheQueue() {
        assertEquals(BackgroundDownloads.PackLine("東京都", 45, 2, null), BackgroundDownloads.packLine("東京都" to 0.452f, "東京都", 2, null))
        assertEquals(BackgroundDownloads.PackLine("東京都", 100, 0, null), BackgroundDownloads.packLine("東京都" to 1.7f, "東京都", 0, null))
    }

    @Test fun cardPicturesShowWhenNoRegionRuns() {
        assertEquals(BackgroundDownloads.PackLine(null, 25, 0, 20 to 80), BackgroundDownloads.packLine(null, null, 0, 20 to 80))
        assertEquals(BackgroundDownloads.PackLine(null, 0, 0, 0 to 0), BackgroundDownloads.packLine(null, null, 0, 0 to 0))
    }

    @Test fun nothingRunningIsNoLine() {
        assertNull(BackgroundDownloads.packLine(null, null, 0, null))
    }

    @Test fun waitingRegionsBeforeTheFirstStartsStillShow() {
        assertEquals(BackgroundDownloads.PackLine(null, 0, 3, null), BackgroundDownloads.packLine(null, null, 3, null))
    }

    @Test fun theLastRegionBetweenFilesStillShows() {
        // drain() clears the progress before the next file starts: the last region keeps its line, so the job stays
        assertEquals(BackgroundDownloads.PackLine("東京都", 0, 0, null), BackgroundDownloads.packLine(null, "東京都", 0, null))
    }

    @Test fun megabytesWithOneDecimal() {
        assertEquals("4.2", BackgroundDownloads.mb(4_200_000))
        assertEquals("12.6", BackgroundDownloads.mb(12_649_999))
    }
}
