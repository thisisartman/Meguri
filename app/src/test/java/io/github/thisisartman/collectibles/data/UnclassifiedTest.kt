package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unclassified finds on My Book (owner, 2026-12-22): the station repair's questions as a list, not pop-ups. */
class UnclassifiedTest {
    private fun photo(id: String) = Photo(id = id, acquisitionId = "f", contentUri = "file://$id", role = PhotoKind.STAMP, takenAt = 1L, createdAt = 2L)
    private fun entry(id: String) = StationRepair.Entry(photo(id), listOf(StationRepair.Option("a", ItemType.EKI_STAMP, listOf("l1"), null)), null)
    private fun regroup(find: String, station: String, vararg photos: String, ask: Boolean = true) =
        StationRepair.Regroup(find, station, photos.map(::entry), ask)

    @Test fun `links first, then one row per station, only what asks`() {
        val links = listOf(StationRepair.Link("mine", "toka"), StationRepair.Link("mine", "toka"))
        val regroups = listOf(
            regroup("f1", "nagaoka", "p1", "p2"), regroup("f2", "urasa", "p3"), regroup("f3", "nagaoka", "p4"),
            regroup("f4", "niigata", "p5", ask = false),
        )
        val e = Unclassified.entries(links, regroups)
        assertEquals(listOf("link:mine", "lines:nagaoka", "lines:urasa"), e.map { it.key })
        val nagaoka = e[1] as Unclassified.Entry.Lines
        assertEquals(3, nagaoka.photos)
        assertEquals(listOf("f1", "f3"), nagaoka.regroups.map { it.findId })
    }

    @Test fun `an answered station leaves the list, and the row hides when it is empty`() {
        val before = Unclassified.entries(emptyList(), listOf(regroup("f1", "nagaoka", "p1")))
        assertEquals("nagaoka", Unclassified.lines(before, "nagaoka")?.stationItemId)
        val after = Unclassified.entries(emptyList(), emptyList())
        assertNull(Unclassified.lines(after, "nagaoka"))
        assertTrue(after.isEmpty())
    }
}
