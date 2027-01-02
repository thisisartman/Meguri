package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.AutoBackup.Where
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The Weekly backup page's "Backup location" row (Poco check, 2027-01-02: it read "Folder, ?" once the folder was gone). */
class BackupLocationTest {
    @Test fun `a folder that can be read shows its kind and name`() =
        assertEquals(BackupLocation.Text(R.string.where_folder, "Backups"), BackupLocation.of(Where.FOLDER, chosen = true, name = "Backups"))

    @Test fun `a chosen folder that is gone says Folder not found`() =
        assertEquals(BackupLocation.Text(R.string.where_folder_not_found), BackupLocation.of(Where.FOLDER, chosen = true, name = null))

    @Test fun `no folder ever chosen says No folder chosen`() {
        assertEquals(BackupLocation.Text(R.string.where_none), BackupLocation.of(Where.FOLDER, chosen = false, name = null))
        assertEquals(BackupLocation.Text(R.string.where_none), BackupLocation.of(null, chosen = false, name = null))
    }

    @Test fun `one file and a server keep their kind and name`() {
        assertEquals(BackupLocation.Text(R.string.where_file, "meguri-backup.zip"), BackupLocation.of(Where.FILE, chosen = true, name = "meguri-backup.zip"))
        assertEquals(BackupLocation.Text(R.string.where_server, "cloud.example.com"), BackupLocation.of(Where.SERVER, chosen = true, name = "cloud.example.com"))
    }

    private fun string(path: String, name: String): String? =
        Regex("""<string name="$name">(.*?)</string>""").find(File(path).readText())?.groupValues?.get(1)

    @Test fun `the row's words in English and Japanese`() {
        val en = "src/main/res/values/strings_backup.xml"
        val ja = "src/main/res/values-ja/strings_backup.xml"
        assertEquals("Backup location", string(en, "where_row"))
        assertEquals("Folder not found", string(en, "where_folder_not_found"))
        assertEquals("No folder chosen", string(en, "where_none"))
        assertEquals("バックアップの保存先", string(ja, "where_row"))
        assertEquals("フォルダが見つかりません", string(ja, "where_folder_not_found"))
        assertEquals("フォルダ未選択", string(ja, "where_none"))
    }
}
