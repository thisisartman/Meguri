package io.github.thisisartman.collectibles.alerts

import io.github.thisisartman.collectibles.ui.RegionJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A region download that fails in the background posts "Couldn't download Niigata" with Retry (Poco pass 5: only the
 * update's download had a failure notification).
 */
class RegionFailedNotificationTest {
    private fun string(path: String, name: String): String? =
        Regex("""<string name="$name">(.*?)</string>""").find(File(path).readText())?.groupValues?.get(1)

    @Test fun retryCarriesEveryRegionAndItsMap() {
        val jobs = listOf(RegionJob("新潟県", true), RegionJob("愛知県", false))
        assertEquals(jobs.toSet(), DownloadNotifier.retryJobs(DownloadNotifier.retryExtra(jobs)).toSet())
    }

    @Test fun retryWithNothingCarriedQueuesNothing() {
        assertTrue(DownloadNotifier.retryJobs(null).isEmpty())
        assertTrue(DownloadNotifier.retryJobs(listOf("broken")).isEmpty())
    }

    @Test fun itHasAnIdOfItsOwnBesideTheUpdatesFailure() {
        assertNotEquals(DownloadNotifier.UPDATE_FAILED_ID, DownloadNotifier.REGIONS_FAILED_ID)
        assertNotEquals(DownloadNotifier.PACKS_PROGRESS_ID, DownloadNotifier.REGIONS_FAILED_ID)
        assertNotEquals(DownloadReceiver.ACTION_DOWNLOAD_UPDATE, DownloadReceiver.ACTION_RETRY_REGIONS)
    }

    @Test fun itSaysCouldntDownloadTheRegionInEnglishAndJapanese() {
        assertEquals("Couldn\\'t download %1\$s", string("src/main/res/values/strings_update.xml", "dl_region_failed_title"))
        assertEquals("%1\$sをダウンロードできませんでした", string("src/main/res/values-ja/strings_update.xml", "dl_region_failed_title"))
        // Its second line and button are the update's own
        assertEquals("Retry continues where it stopped", string("src/main/res/values/strings_update.xml", "dl_retry_text"))
        assertEquals("再試行", string("src/main/res/values-ja/strings_update.xml", "dl_retry"))
    }
}
