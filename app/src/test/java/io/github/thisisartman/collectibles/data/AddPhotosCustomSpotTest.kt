package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Custom spots in Add photos (owner, 2027-01-02): any photo with no match in your regions can be added as a custom
 * spot, camera photos too; and a name typed in Name it with no match is offered as one, so Done is never dead.
 */
class AddPhotosCustomSpotTest {
    private val taken = 1_767_000_000_000L

    private fun camera(cands: List<AddPhotos.Cand> = emptyList(), problem: AddPhotos.Problem? = AddPhotos.Problem.NO_TEXT, screenshot: Boolean = false) =
        AddPhotos.P("content://c/1", SharedPhoto("content://c/1", takenAt = taken), screenshot, null, null, cands, null, PhotoKind.OTHER, taken, problem)

    @Test fun `a camera photo with no match offers a custom spot`() {
        assertTrue(AddPhotos.offersCustom(camera()))
        assertTrue(AddPhotos.offersCustom(camera(screenshot = true)))
        // A camera photo with a name read that nothing on the phone has (0.8.4 offered nothing)
        assertTrue(AddPhotos.offersCustom(camera(problem = AddPhotos.Problem.NOT_EKITAG)))
    }

    @Test fun `no custom spot where Yes is offered, for a railway to pick, or once answered`() {
        val best = AddPhotos.Cand("yuzawa", "越後湯沢駅", "Echigo-Yuzawa Station", AddPhotos.Why.NEAR)
        assertFalse(AddPhotos.offersCustom(camera(listOf(best), AddPhotos.Problem.UNSURE)))
        assertFalse(AddPhotos.offersCustom(camera(problem = AddPhotos.Problem.WHICH_COMPANY)))
        assertFalse(AddPhotos.offersCustom(camera(listOf(best)).copy(pick = 0)))
        assertFalse(AddPhotos.offersCustom(camera().copy(skipped = true)))
    }

    @Test fun `a custom spot from a camera photo goes to New as a custom spot`() {
        val p = AddPhotos.asCustom(camera(), "  Takedera ", PhotoKind.GOSHUIN)
        assertEquals("Takedera", p.chosen?.nameJa)
        assertNull(p.chosen?.itemId)
        assertEquals(AddPhotos.Why.CUSTOM, p.chosen?.why)
        assertEquals(PhotoKind.GOSHUIN, p.kind)
        assertEquals("SHRINE", p.placeKind)
        assertNull(p.problem)
        val row = AddPhotos.plan(listOf(p), emptyMap()).single()
        assertEquals(AddPhotos.Outcome.NEW, row.outcome)
        assertEquals(AddPhotos.Line.Custom, row.line)
        assertTrue(AddPhotos.adds(row))
    }

    @Test fun `a second custom name takes the place of the first, matches stay offered`() {
        val best = AddPhotos.Cand("yuzawa", "越後湯沢駅", "Echigo-Yuzawa Station", AddPhotos.Why.NEAR)
        val p = AddPhotos.asCustom(AddPhotos.asCustom(camera(listOf(best)), "Takedera", PhotoKind.STAMP), "Takadera", PhotoKind.STAMP)
        assertEquals(listOf("越後湯沢駅", "Takadera"), p.cands.map { it.nameJa })
        assertEquals("Takadera", p.chosen?.nameJa)
        // A place kind already picked stays
        assertEquals("ROADSIDE", AddPhotos.asCustom(camera().copy(placeKind = "ROADSIDE"), "Kawaguchi", PhotoKind.STAMP).placeKind)
    }

    @Test fun `Done with a typed name and no match adds it as a custom spot of the picked Type`() {
        val p = AddPhotos.done(camera(), typed = "Takedera", hits = 0, kind = PhotoKind.GOSHUIN)
        assertEquals("Takedera", p.chosen?.nameJa)
        assertEquals(PhotoKind.GOSHUIN, p.kind)
        assertEquals(AddPhotos.Outcome.NEW, AddPhotos.plan(listOf(p), emptyMap()).single().outcome)
    }

    @Test fun `Done keeps an answer already picked, and a typed name with results waits for a pick`() {
        val best = AddPhotos.Cand("yuzawa", "越後湯沢駅", "Echigo-Yuzawa Station", AddPhotos.Why.NEAR)
        val picked = camera(listOf(best)).copy(pick = 0, problem = null)
        assertSame(picked, AddPhotos.done(picked, typed = "Takedera", hits = 0, kind = PhotoKind.STAMP))
        val waiting = camera()
        assertSame(waiting, AddPhotos.done(waiting, typed = "Yuzawa", hits = 2, kind = PhotoKind.STAMP))
        assertSame(waiting, AddPhotos.done(waiting, typed = "  ", hits = 0, kind = PhotoKind.STAMP))
    }

    @Test fun `the place a custom spot is follows its Type`() {
        assertEquals("STATION", AddPhotos.customPlaceKind(PhotoKind.EKITAG))
        assertEquals("STATION", AddPhotos.customPlaceKind(PhotoKind.STAMP))
        assertEquals("SHRINE", AddPhotos.customPlaceKind(PhotoKind.GOSHUIN))
        assertEquals("CITY", AddPhotos.customPlaceKind(PhotoKind.MANHOLE))
        assertEquals("CITY", AddPhotos.customPlaceKind(PhotoBundle.CARD))
        assertEquals("OTHER", AddPhotos.customPlaceKind(PhotoKind.OTHER))
    }
}
