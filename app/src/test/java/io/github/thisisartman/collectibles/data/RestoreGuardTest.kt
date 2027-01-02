package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #260: a find logged while a restore saves its safety copy is in neither the copy nor the backup, so the restore
 * must see that the phone changed since the copy began and stop before it replaces anything.
 */
class RestoreGuardTest {
    private val stamp = Item(id = "i1", type = ItemType.EKI_STAMP, nameJa = "八海山 スタンプ", origin = Origin.USER, createdAt = 1, updatedAt = 1)
    private val first = Acquisition(id = "f1", itemId = "i1", acquiredAt = 10, via = Via.MANUAL, createdAt = 10)
    private val pic = Photo(id = "p1", acquisitionId = "f1", contentUri = "app:photos/p1.webp", role = PhotoKind.STAMP, createdAt = 11)
    private fun rows(items: List<Item> = listOf(stamp), finds: List<Acquisition> = listOf(first), photos: List<Photo> = listOf(pic)) =
        AllRows(items, finds, photos, emptyList(), emptyList(), emptyList())

    @Test fun aFindLoggedDuringTheSafetyCopyStopsTheRestore() {
        val before = rows()
        // Collected from an alert while the "with photos" safety copy was being written
        val during = Acquisition(id = "f2", itemId = "i1", acquiredAt = 20, via = Via.NOTIFICATION, createdAt = 20)
        assertTrue(RestoreGuard.changed(before, rows(finds = listOf(first, during))))
    }

    @Test fun aNewItemWithItsFindStopsTheRestore() {
        val added = stamp.copy(id = "i2", nameJa = "新しい スタンプ")
        val find = first.copy(id = "f2", itemId = "i2")
        assertTrue(RestoreGuard.changed(rows(), rows(items = listOf(stamp, added), finds = listOf(first, find))))
    }

    @Test fun anEditOrAnUndoStopsTheRestore() {
        assertTrue(RestoreGuard.changed(rows(), rows(items = listOf(stamp.copy(nameJa = "八海山神社 スタンプ")))))
        assertTrue(RestoreGuard.changed(rows(), rows(finds = emptyList(), photos = emptyList())))
        assertTrue(RestoreGuard.changed(rows(), rows(photos = listOf(pic, pic.copy(id = "p2")))))
    }

    // Item pages (schema v12): a card read added or changed meanwhile is in neither the safety copy nor the backup
    @Test fun aChangedDetailStopsARestore() {
        val d1 = ItemDetail("d1", "i1", labelKey = "lot", value = "003", source = ItemDetail.SOURCE_CARD, sure = true)
        val with = AllRows(listOf(stamp), listOf(first), listOf(pic), emptyList(), emptyList(), emptyList(), listOf(d1))
        assertTrue(RestoreGuard.changed(with, AllRows(listOf(stamp), listOf(first), listOf(pic), emptyList(), emptyList(), emptyList(), listOf(d1.copy(value = "x")))))
        assertTrue(RestoreGuard.changed(rows(), with))
        assertFalse(RestoreGuard.changed(with, AllRows(listOf(stamp), listOf(first), listOf(pic), emptyList(), emptyList(), emptyList(), listOf(d1))))
    }

    @Test fun nothingNewLetsTheRestoreGoOn() {
        assertFalse(RestoreGuard.changed(rows(), rows()))
        // Rows can come back in another order
        val two = rows(finds = listOf(first, first.copy(id = "f2")))
        assertFalse(RestoreGuard.changed(two, rows(finds = listOf(first.copy(id = "f2"), first))))
        // A photo moved to its own copy in Meguri's storage is still the same photo
        assertFalse(RestoreGuard.changed(rows(), rows(photos = listOf(pic.copy(contentUri = "content://media/1")))))
    }
}
