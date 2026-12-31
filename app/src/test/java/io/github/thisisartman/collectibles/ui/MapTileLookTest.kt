package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Look C, "Tile" (owner, 2026-12-31): the map markers' sizes, collected against not collected, and groups' kinds. */
class MapTileLookTest {
    private val density = 2.625f // a 420 dpi phone
    private fun px(dp: Float) = Math.round(dp * density)

    @Test fun `a full tile is 40 dp with 4 dp around it for the shadow and the check tag`() {
        val t = MapTileLook.tile(px(40f), density, collected = true)
        assertEquals(px(40f).toFloat(), t.tilePx, 0f)
        assertEquals(4f * density, t.padPx, 0.05f)
        assertEquals(Math.round(px(40f) + 8 * density), t.bitmapPx)
        assertEquals(12f * density, t.radiusPx, 0.05f)
        assertEquals(18f * density, t.tagPx, 0.05f)
    }

    @Test fun `collected has a solid edge, not collected a dashed one`() {
        assertNull(MapTileLook.tile(px(40f), density, collected = true).dash)
        val dash = MapTileLook.tile(px(40f), density, collected = false).dash
        assertNotNull(dash)
        assertArrayEquals(floatArrayOf(5f * density, 3.5f * density), dash, 0.05f)
    }

    @Test fun `the edge is 3 dp at every size, so dashes still read on a small tile`() {
        listOf(26f, 40f).forEach { dp ->
            listOf(true, false).forEach { got ->
                assertEquals(3f * density, MapTileLook.tile(px(dp), density, got).edgePx, 0.01f)
            }
        }
    }

    @Test fun `a card tile scales its corner and padding`() {
        val t = MapTileLook.tile(px(26f), density, collected = false)
        assertEquals(12f * 26f / 40f * density, t.radiusPx, 0.1f)
        assertEquals(4f * 26f / 40f * density, t.padPx, 0.1f)
    }

    @Test fun `a group pill is 56 by 44 dp`() {
        val g = MapTileLook.group(px(40f), density)
        assertEquals(56f * density, g.wPx, 0.2f)
        assertEquals(44f * density, g.hPx, 0.2f)
        assertEquals(14f * density, g.radiusPx, 0.1f)
    }

    @Test fun `a group shows at most three kind colours, each once`() {
        val red = 0xFFF25C6E.toInt(); val teal = 0xFF2EA88B.toInt(); val blue = 0xFF6A87D2.toInt(); val orange = 0xFFE89A4A.toInt()
        assertEquals(listOf(red, teal, blue), MapTileLook.groupKinds(listOf(red, teal, red, blue, orange)))
        assertEquals(listOf(teal), MapTileLook.groupKinds(listOf(teal, teal)))
    }

    @Test fun `a group image name carries its kinds and gives back at most three colours`() {
        val colours = mapOf(0 to 1, 2 to 2, 3 to 3, 7 to 4, 9 to 5)
        val name = MapTileLook.groupImage(setOf(0, 2, 3, 7, 9))
        assertTrue(name.startsWith(MapTileLook.GROUP_IMAGE))
        assertEquals(MapTileLook.GROUP_IMAGE.length + MapTileLook.SLOTS, name.length)
        assertEquals(listOf(1, 2, 3), MapTileLook.groupColours(name) { colours[it] })
        assertEquals(listOf(4), MapTileLook.groupColours(MapTileLook.groupImage(setOf(7))) { colours[it] })
        assertNull(MapTileLook.groupColours("i:123|ff0000|1") { colours[it] })
    }

    @Test fun `your own categories get slots after the built-in kinds, never past the last`() {
        val slots = MapTileLook.customSlots((1..30).map { "c%02d".format(it) }, builtIns = 9)
        assertEquals(MapTileLook.SLOTS - 9, slots.size)
        assertEquals(9, slots["c01"])
        assertTrue(slots.values.all { it in 9 until MapTileLook.SLOTS })
    }

    @Test fun `the icon on a filled tile reads on every kind colour, dark and light theme`() {
        // Theme.kt's kind colours: DarkTypes, then LightTypes (station red, manhole, ekitag, dam, roadside, goshuin, museum, custom, place)
        val dark = listOf(0xFFF25C6E, 0xFF6A87D2, 0xFF2EA88B, 0xFF9AA6B2, 0xFFE89A4A, 0xFFE2603F, 0xFFA8B84E, 0xFFA88AD2, 0xFFE0709E)
        val light = listOf(0xFFC62845, 0xFF3A5BA8, 0xFF00806A, 0xFF5A6470, 0xFFB85C00, 0xFFB83A1E, 0xFF5F6B12, 0xFF7A5AA8, 0xFFB0306A)
        (dark + light).map { it.toInt() }.forEach { c ->
            val ink = MapTileLook.inkOn(c)
            assertTrue("ink on ${Integer.toHexString(c)}: ${MapTileLook.contrast(c, ink)}", MapTileLook.contrast(c, ink) >= 3.0)
        }
        // Dark theme's lighter kinds take dark ink, as in the mockup; light theme's deeper kinds take light ink
        assertEquals(MapTileLook.INK_DARK, MapTileLook.inkOn(0xFF6A87D2.toInt()))
        assertEquals(MapTileLook.INK_LIGHT, MapTileLook.inkOn(0xFF3A5BA8.toInt()))
    }
}
