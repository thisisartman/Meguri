package io.github.thisisartman.collectibles.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round 9 on the phone (2026-12-23): turning Free off snapped the Matsudai oval to a circle, it stayed a circle when
 * Free came back on, and the straighten angle went from -1.0° to 0.0°. Owner: Free only turns the handles on or off;
 * the shape stays as it is.
 */
class EditFreeHandlesTest {
    @Test fun `Free off keeps the oval and hides its handles, Free on shows them on the same oval`() {
        val off = EditFrame.tapFree(EditFrame.OVAL, handles = true)
        assertEquals(EditFrame.OVAL to false, off)
        assertFalse(EditFrame.freeOn(off.first, off.second))
        val on = EditFrame.tapFree(off.first, off.second)
        assertEquals(EditFrame.OVAL to true, on)
        assertTrue(EditFrame.freeOn(on.first, on.second))
        // Square with Free: its corners stay too
        assertEquals(EditFrame.FREE to false, EditFrame.tapFree(EditFrame.FREE, handles = true))
    }

    @Test fun `Free on a plain circle or square puts corners on it, handles showing`() {
        assertEquals(EditFrame.OVAL to true, EditFrame.tapFree(EditFrame.CIRCLE, handles = false))
        assertEquals(EditFrame.FREE to true, EditFrame.tapFree(EditFrame.SQUARE, handles = false))
        assertFalse(EditFrame.freeOn(EditFrame.CIRCLE, handles = true))
    }

    @Test fun `only switching between Circle and Square changes the shape`() {
        // The shape already chosen: nothing changes, an oval stays an oval with or without handles
        assertEquals(EditFrame.OVAL to false, EditFrame.tapShape(EditFrame.OVAL, handles = false, round = true))
        assertEquals(EditFrame.OVAL to true, EditFrame.tapShape(EditFrame.OVAL, handles = true, round = true))
        assertEquals(EditFrame.CIRCLE to false, EditFrame.tapShape(EditFrame.CIRCLE, handles = false, round = true))
        // The other shape: on its corners while the handles show
        assertEquals(EditFrame.FREE to true, EditFrame.tapShape(EditFrame.OVAL, handles = true, round = false))
        assertEquals(EditFrame.OVAL to true, EditFrame.tapShape(EditFrame.FREE, handles = true, round = true))
        // With them hidden, the plain shape
        assertEquals(EditFrame.SQUARE to false, EditFrame.tapShape(EditFrame.OVAL, handles = false, round = false))
        assertEquals(EditFrame.CIRCLE to false, EditFrame.tapShape(EditFrame.SQUARE, handles = false, round = true))
        // So back to a true circle from an oval: Square, then Circle
        val square = EditFrame.tapShape(EditFrame.OVAL, handles = false, round = false)
        assertEquals(EditFrame.CIRCLE, EditFrame.tapShape(square.first, square.second, round = true).first)
    }

    @Test fun `an oval's straightening is kept in the saved edit, with its corners`() {
        val q = listOf(0.1f, 0.2f, 0.9f, 0.2f, 0.9f, 0.8f, 0.1f, 0.8f)
        val m = EditMemory(0, -1.0f, EditFrame.OVAL.name, EditRect(0.1f, 0.2f, 0.9f, 0.8f), q)
        val back = EditMemory.decode(m.encode())!!
        assertEquals(-1.0f, back.degrees, 0f)
        assertEquals(q, back.quad)
        assertEquals("OVAL", back.frame)
    }
}
