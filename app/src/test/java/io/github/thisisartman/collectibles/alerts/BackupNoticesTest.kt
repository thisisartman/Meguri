package io.github.thisisartman.collectibles.alerts

import androidx.core.app.NotificationManagerCompat
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.AutoBackup
import io.github.thisisartman.collectibles.data.AutoBackup.Outcome
import io.github.thisisartman.collectibles.ui.MoreStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** #363 (owner, 2026-12-31): a notice when the weekly backup fails, and a reminder after 14 days without a backup. */
class BackupNoticesTest {
    private val day = 24 * 60 * 60 * 1000L
    private val t0 = 1_800_000_000_000L

    private fun due(
        nowDays: Int, lastOkDays: Int? = 0, remindedDays: Int? = null, anchorDays: Int = 0,
        working: Boolean = false, hasFinds: Boolean = true,
    ) = BackupNotices.reminderDue(
        now = t0 + nowDays * day, lastSuccessMs = lastOkDays?.let { t0 + it * day },
        lastRemindedMs = remindedDays?.let { t0 + it * day }, anchorMs = t0 + anchorDays * day,
        autoWorking = working, hasFinds = hasFinds,
    )

    @Test fun `the wait is one constant of 14 days`() = assertEquals(14, BackupNotices.REMIND_AFTER_DAYS)

    @Test fun `no reminder at 13 days, one at 14 and at 15`() {
        assertFalse(due(13))
        assertTrue(due(14))
        assertTrue(due(15))
    }

    @Test fun `a backup resets the wait`() {
        // Backed up on day 10: nothing on day 23, the reminder on day 24
        assertFalse(due(23, lastOkDays = 10))
        assertTrue(due(24, lastOkDays = 10))
    }

    @Test fun `at most one reminder every 14 days`() {
        // Reminded on day 14: not again on day 15 or 27, again on day 28
        assertFalse(due(15, remindedDays = 14))
        assertFalse(due(27, remindedDays = 14))
        assertTrue(due(28, remindedDays = 14))
    }

    @Test fun `a backup after the reminder resets the wait again`() {
        // Reminded on day 14, backed up on day 20: nothing on day 28 or 33, the next reminder on day 34
        assertFalse(due(28, lastOkDays = 20, remindedDays = 14))
        assertFalse(due(33, lastOkDays = 20, remindedDays = 14))
        assertTrue(due(34, lastOkDays = 20, remindedDays = 14))
    }

    @Test fun `never backed up counts from the first check, not from 1970`() {
        assertFalse(due(0, lastOkDays = null, anchorDays = 0))
        assertFalse(due(13, lastOkDays = null, anchorDays = 0))
        assertTrue(due(14, lastOkDays = null, anchorDays = 0))
        assertTrue(due(15, lastOkDays = null, anchorDays = 0))
    }

    @Test fun `never while the weekly backup is working`() {
        assertFalse(due(40, working = true))
        assertFalse(due(40, lastOkDays = null, working = true))
    }

    @Test fun `nothing collected, nothing to remind about`() = assertFalse(due(40, hasFinds = false))

    @Test fun `lost access tells at once, a failure only after the last retry`() {
        assertTrue(BackupNotices.notifyFailure(Outcome.LostAccess, attempt = 0, alreadyNotified = false))
        assertFalse(BackupNotices.notifyFailure(Outcome.Failed, attempt = 0, alreadyNotified = false))
        assertFalse(BackupNotices.notifyFailure(Outcome.Failed, attempt = 1, alreadyNotified = false))
        assertTrue(BackupNotices.notifyFailure(Outcome.Failed, attempt = 2, alreadyNotified = false))
    }

    @Test fun `one notice per failing spell, and none for a saved, kept or switched-off backup`() {
        assertFalse(BackupNotices.notifyFailure(Outcome.LostAccess, attempt = 0, alreadyNotified = true))
        assertFalse(BackupNotices.notifyFailure(Outcome.Failed, attempt = 2, alreadyNotified = true))
        listOf(Outcome.Saved, Outcome.Kept, Outcome.NoFolder).forEach {
            assertFalse(BackupNotices.notifyFailure(it, attempt = 2, alreadyNotified = false))
        }
    }

    @Test fun `a failure notice says what the Weekly backup row says`() {
        assertEquals(R.string.auto_failed_login, BackupNotices.problemText("login"))
        assertEquals(R.string.auto_failed_certificate, BackupNotices.problemText("certificate"))
        assertEquals(R.string.auto_failed_offline, BackupNotices.problemText("offline"))
        assertEquals(R.string.auto_failed_space, BackupNotices.problemText("space"))
        assertEquals(R.string.auto_kept_fewer, BackupNotices.problemText("fewer"))
        assertEquals(R.string.more_auto_sub_failed, BackupNotices.problemText("folder"))
        assertEquals(R.string.more_auto_sub_failed, BackupNotices.problemText(null))
    }

    @Test fun `a tap on a backup notice opens Data and backup`() = assertEquals(MoreStart.DATA, BackupNotices.TAP_PAGE)

    // Poco check, 2027-01-02: the failure notice sat silent, collapsed to one line, among the quiet job cards
    @Test fun `the failure notice sounds once, on a channel of its own`() {
        assertNotEquals(AlertNotifier.CH_DATA, BackupNotices.FAILED_CHANNEL)
        assertEquals(NotificationManagerCompat.IMPORTANCE_DEFAULT, BackupNotices.FAILED_IMPORTANCE)
    }

    @Test fun `a lost folder says so in one sentence`() {
        assertEquals(R.string.backup_failed_notice, BackupNotices.noticeText(null, AutoBackup.Where.FOLDER))
        assertEquals(R.string.backup_failed_notice, BackupNotices.noticeText("folder", AutoBackup.Where.FOLDER))
        // The server's own lines stay as the Weekly backup row says them
        assertEquals(R.string.auto_failed_login, BackupNotices.noticeText("login", AutoBackup.Where.SERVER))
        assertEquals(R.string.more_auto_sub_failed, BackupNotices.noticeText(null, AutoBackup.Where.FILE))
    }

    private fun string(path: String, name: String): String? =
        Regex("""<string name="$name">(.*?)</string>""").find(File(path).readText())?.groupValues?.get(1)

    @Test fun `the failure notice is one sentence in English and Japanese`() {
        // The title already says "Weekly backup"; the line fits a collapsed card (Poco, 2027-01-02: the longer one was cut)
        val en = string("src/main/res/values/strings_notify.xml", "backup_failed_notice")!!
        assertEquals("Failed: choose a new folder.", en)
        assertTrue(en.length <= 36)
        val ja = string("src/main/res/values-ja/strings_notify.xml", "backup_failed_notice")!!
        assertEquals("失敗：保存先を選び直してください。", ja)
        assertTrue(ja.length <= 17)
        assertEquals(1, ja.count { it == '。' })
    }
}
