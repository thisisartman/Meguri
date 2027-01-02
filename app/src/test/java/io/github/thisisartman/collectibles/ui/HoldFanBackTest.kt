package io.github.thisisartman.collectibles.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #288: Back closes an open hold fan first, and collects nothing. */
class HoldFanBackTest {
    @Test fun `Back closes the fan without collecting`() {
        val fan = QuickFanState()
        val collected = mutableListOf<QuickItem>()
        fan.open = FanOpen(Rect.Zero, emptyList(), { collected += it }, {})
        fan.hovered = 0
        fan.cancel()
        assertNull(fan.open)
        assertEquals(-1, fan.hovered)
        assertTrue(collected.isEmpty())
    }

    @Test fun `with no fan open there is nothing for Back to close`() {
        val fan = QuickFanState()
        fan.cancel()
        assertNull(fan.open)
        assertEquals(-1, fan.hovered)
    }
}
