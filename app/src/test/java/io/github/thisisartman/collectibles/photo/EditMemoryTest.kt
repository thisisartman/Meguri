package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.data.CollectiblesDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A saved edit comes back as it was saved, so reopening the editor keeps it (owner's Sado stamp, 2026-12-02). */
class EditMemoryTest {
    @Test fun `a straightened crop comes back as saved`() {
        val m = EditMemory(1, -4.5f, "SQUARE", EditRect(0.1f, 0.2f, 0.8f, 0.9f), null)
        assertEquals(m, EditMemory.decode(m.encode()))
    }

    @Test fun `free corners come back as saved`() {
        val q = listOf(0.05f, 0.1f, 0.9f, 0.08f, 0.95f, 0.9f, 0.02f, 0.92f)
        val m = EditMemory(0, 0f, "FREE", EditRect(0f, 0f, 1f, 1f), q)
        assertEquals(m, EditMemory.decode(m.encode()))
    }

    @Test fun `nothing saved or a line it can't read opens as before`() {
        assertNull(EditMemory.decode(null))
        assertNull(EditMemory.decode(""))
        assertNull(EditMemory.decode("3;0;0;FREE;0,0,1,1;-"))
        assertNull(EditMemory.decode("1;0;0;FREE;0,0,1;-"))
        assertNull(EditMemory.decode("1;x;0;FREE;0,0,1,1;-"))
        // A crop with no size
        assertNull(EditMemory.decode("1;0;0;FREE;0.5,0,0.5,1;-"))
    }

    @Test fun `bad corners are dropped and the crop kept`() {
        val m = EditMemory.decode("1;0;0;FREE;0,0,1,1;0.1,0.2")
        assertEquals(EditRect(0f, 0f, 1f, 1f), m?.crop)
        assertNull(m?.quad)
    }

    @Test fun `the column is added without a default, so older photos have none`() {
        assertEquals("ALTER TABLE `photo` ADD COLUMN `last_edit` TEXT", CollectiblesDb.SQL_8_9)
        assertTrue(CollectiblesDb.VERSION >= 9)
    }
}
