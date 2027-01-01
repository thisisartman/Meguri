package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.AddPhotos
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.PhotoKind
import io.github.thisisartman.collectibles.data.SharedPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Add photos as one screen (0.8.4 rework, round 2 Flow): review, Add, the list of what was added, an item's page, Back
 * to the list at the same place, Done.
 */
class AddPhotosFlowTest {
    private fun shot(uri: String, item: String?, sure: Boolean = true) = AddPhotos.P(
        uri, SharedPhoto(uri, takenAt = 1_000L), false, null, null,
        listOfNotNull(item?.let { AddPhotos.Cand(it, it, it, AddPhotos.Why.NAME) }), if (item != null && sure) 0 else null,
        PhotoKind.STAMP, 1_000L, if (item != null && sure) null else AddPhotos.Problem.UNSURE,
    )

    private val review = AddPhotosState(3, 3, listOf(shot("a", "matsudai"), shot("b", "kurosu", sure = false), shot("c", "tag")),
        before = mapOf("matsudai" to AddPhotos.Before(ItemType.ROADSIDE_STATION, null), "tag" to AddPhotos.Before(ItemType.EKITAG, null)))

    @Test fun `reading, then the review, then the list after Add`() {
        assertEquals(AddPhotosState.Phase.READING, AddPhotosState(3).phase)
        assertEquals(AddPhotosState.Phase.REVIEW, review.phase)
        val rows = review.rows(now = 2_000L)
        val added = rows.filter { it.outcome != AddPhotos.Outcome.NEEDS_YOU }.map { AddPhotos.Added(it, it.itemId!!) }
        val after = review.addedAs(added, 2)
        assertEquals(AddPhotosState.Phase.RESULT, after.phase)
        assertEquals(listOf("matsudai", "tag"), after.added!!.map { it.itemId })
        assertEquals(2, after.photosAdded)
        // The same groups as the review
        assertEquals(listOf(AddPhotos.Outcome.NEW, AddPhotos.Outcome.NEW), after.added.map { it.row.outcome })
    }

    @Test fun `opening a row keeps the list and its place, so Back returns to it as it was`() {
        val added = review.rows(now = 2_000L).filter { it.outcome != AddPhotos.Outcome.NEEDS_YOU }.map { AddPhotos.Added(it, it.itemId!!) }
        val list = review.addedAs(added, 2)
        val opened = list.opening(index = 4, offset = 120)
        // While the item's page is open and after Back: still the list, the same rows, at the same place
        assertEquals(AddPhotosState.Phase.RESULT, opened.phase)
        assertEquals(list.added, opened.added)
        assertEquals(4, opened.scrollIndex)
        assertEquals(120, opened.scrollOffset)
        // A change to a photo no longer touches what was added
        assertEquals(opened, opened.change("a") { it.copy(skipped = true) })
        // A new Add photos (a share) starts afresh, at its top
        val again = AddPhotosState(5)
        assertEquals(AddPhotosState.Phase.READING, again.phase)
        assertNull(again.added)
        assertEquals(0, again.scrollIndex)
    }

    @Test fun `an item picked later is loaded before its row shows New or Adds photos`() {
        val picked = review.change("b") { AddPhotos.answerYes(it, ItemType.ROADSIDE_STATION) }
        assertEquals(setOf("kurosu"), picked.missing)
        // An item only offered is loaded too, so Yes shows the right group at once
        assertEquals(setOf("kurosu"), review.missing)
        val loaded = review.copy(before = review.before + ("kurosu" to AddPhotos.Before(ItemType.ROADSIDE_STATION, null)))
        assertTrue(loaded.missing.isEmpty())
    }

    // Poco retest of 0.8.5: a find removed from its page after Add, Back showed its row still in the list
    @Test fun `a row whose finds were removed leaves the list after Add`() {
        val rows = review.rows(now = 2_000L).filter { it.outcome != AddPhotos.Outcome.NEEDS_YOU }
        val added = listOf(
            AddPhotos.Added(rows[0], rows[0].itemId!!, finds = setOf("f1"), photos = 1),
            AddPhotos.Added(rows[1], rows[1].itemId!!, finds = setOf("f2", "f3"), photos = 2),
        )
        val list = review.addedAs(added, 3).opening(index = 2, offset = 40)
        // Nothing removed: the same list
        assertEquals(list, list.withoutGone(emptySet()))
        // The first row's only find removed: its row goes, and its photo from the count
        val after = list.withoutGone(setOf("f1"))
        assertEquals(listOf(rows[1].itemId), after.added!!.map { it.itemId })
        assertEquals(2, after.photosAdded)
        assertEquals(AddPhotosState.Phase.RESULT, after.phase)
        // One of two finds removed: the row stays, it still has photos in Meguri
        assertEquals(list.added, list.withoutGone(setOf("f2")).added)
        // All gone: an empty list, still the list after Add
        val none = list.withoutGone(setOf("f1", "f2", "f3"))
        assertTrue(none.added!!.isEmpty())
        assertEquals(0, none.photosAdded)
        assertEquals(AddPhotosState.Phase.RESULT, none.phase)
    }
}
