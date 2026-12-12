package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tablet layout's pure rules (#151): when it applies, and which side the sheet and My location take. */
class WideLayoutTest {
    @Test fun `phones keep the phone layout in any orientation`() {
        // Galaxy S23 and a large phone, upright and sideways: sideways is over 840 dp wide, still a phone
        assertFalse(WideLayout.isWide(widthDp = 360, smallestWidthDp = 360))
        assertFalse(WideLayout.isWide(widthDp = 780, smallestWidthDp = 360))
        assertFalse(WideLayout.isWide(widthDp = 412, smallestWidthDp = 412))
        assertFalse(WideLayout.isWide(widthDp = 892, smallestWidthDp = 412))
        assertFalse(WideLayout.isWide(widthDp = 915, smallestWidthDp = 599))
    }

    @Test fun `tablets take the wide layout sideways and upright`() {
        // Galaxy Tab S9: 1280 by 800 dp
        assertTrue(WideLayout.isWide(widthDp = 1280, smallestWidthDp = 800))
        assertTrue(WideLayout.isWide(widthDp = 800, smallestWidthDp = 800))
        // A small tablet upright, exactly 600 dp
        assertTrue(WideLayout.isWide(widthDp = 600, smallestWidthDp = 600))
    }

    @Test fun `a tablet window narrower than 600 dp keeps the phone layout`() {
        assertFalse(WideLayout.isWide(widthDp = 599, smallestWidthDp = 600))
    }

    @Test fun `a foldable's near-square inner screen docks the sheet sideways`() {
        // Z Fold 8 open, sideways: 1088 by 821 dp; Pixel Fold open: about 841 by 701 dp
        assertTrue(WideLayout.isDocked(widthDp = 1088, heightDp = 821))
        assertTrue(WideLayout.isDocked(widthDp = 841, heightDp = 701))
        // Fold 8 open with a pinned taskbar: less tall
        assertTrue(WideLayout.isDocked(widthDp = 1088, heightDp = 733))
    }

    @Test fun `tablets and upright windows keep the floating panel`() {
        // Galaxy Tab S9 sideways (1280 by 800): too wide for its height
        assertFalse(WideLayout.isDocked(widthDp = 1280, heightDp = 800))
        // A 4:3 tablet such as a OnePlus Pad (about 1400 by 1000): near square but tall
        assertFalse(WideLayout.isDocked(widthDp = 1400, heightDp = 1000))
        // The Fold upright, and a square window
        assertFalse(WideLayout.isDocked(widthDp = 821, heightDp = 1088))
        assertFalse(WideLayout.isDocked(widthDp = 800, heightDp = 800))
    }

    @Test fun `a docked pane takes its width from the fold it runs on`() {
        // Fold 8 open (1088 dp): 40 percent of the window
        assertEquals(435, WideLayout.dockedPanelDp(1088))
        // Pixel Fold open (841 dp) and smaller: never under 400, so labels and tile names fit
        assertEquals(400, WideLayout.dockedPanelDp(841))
        assertEquals(400, WideLayout.dockedPanelDp(700))
        // Kept from growing past a useful width on a big one
        assertEquals(480, WideLayout.dockedPanelDp(1300))
        // Tile sizes follow the same width sideways
        assertEquals(435, WideLayout.sheetWidthDp(1088, portrait = false, panelDp = 435))
    }

    @Test fun `docking stops at the height and shape limits`() {
        assertTrue(WideLayout.isDocked(widthDp = 1000, heightDp = 899))
        assertFalse(WideLayout.isDocked(widthDp = 1000, heightDp = 900))
        assertTrue(WideLayout.isDocked(widthDp = 1279, heightDp = 800))   // 1.599
        assertFalse(WideLayout.isDocked(widthDp = 1280, heightDp = 800))  // 1.6
    }

    @Test fun `one-handed mode never docks`() {
        assertTrue(WideLayout.docks(1088, 821, oneHanded = false, foldable = true))
        assertFalse(WideLayout.docks(1088, 821, oneHanded = true, foldable = true))
    }

    @Test fun `only a device that folds docks`() {
        // A 4:3 tablet with its display size turned up can be Fold-shaped, but has no hinge
        assertFalse(WideLayout.docks(1200, 850, oneHanded = false, foldable = false))
        assertTrue(WideLayout.docks(1200, 850, oneHanded = false, foldable = true))
    }

    @Test fun `a docked sheet covers the island column and the list from its edge`() {
        val docked = Wide(portrait = false, docked = true, panelDp = 435)
        assertEquals(539.dp, wideMapSideInset(docked, SheetStop.HALF))
        assertEquals(539.dp, wideMapSideInset(docked, SheetStop.FULL))
        // Hidden, the island's column stays on that edge
        assertEquals(104.dp, wideMapSideInset(docked, SheetStop.STOWED))
        assertEquals(539.dp, WideLayout.pageCover(false, side = true, SheetStop.FULL, 0.dp, sideLeft = false, panel = docked.panel, docked = true).side)
        assertEquals(104.dp, WideLayout.pageCover(false, side = true, SheetStop.STOWED, 0.dp, sideLeft = false, panel = docked.panel, docked = true).side)
        // A tablet's floating panel is unchanged
        assertEquals(524.dp, wideMapSideInset(Wide(portrait = false), SheetStop.HALF))
    }

    @Test fun `a hidden docked list leaves the island column, on either hand`() {
        for (left in listOf(true, false)) {
            val c = WideLayout.pageCover(portrait = false, side = true, SheetStop.STOWED, PEEK, sideLeft = left, panel = 435.dp, docked = true)
            assertEquals(SheetCover(0.dp, CORNER_W, left), c)
        }
        assertEquals(CORNER_W, wideMapSideInset(Wide(portrait = false, hand = Hand.LEFT, docked = true, panelDp = 400), SheetStop.STOWED))
    }

    @Test fun `only a docked sheet keeps its column when hidden`() {
        // Not docked, a stowed side sheet asks for nothing
        assertEquals(0.dp, WideLayout.pageCover(false, side = true, SheetStop.STOWED, PEEK, sideLeft = false, panel = 435.dp, docked = false).side)
        assertEquals(0.dp, wideMapSideInset(Wide(portrait = false, panelDp = 435), SheetStop.STOWED))
        // Between the islands, docked or not, a page asks for nothing
        for (s in SheetStop.values()) {
            assertEquals(0.dp, WideLayout.pageCover(false, side = false, s, 700.dp, sideLeft = false, panel = 435.dp, docked = true).side)
        }
        // Upright, docked never applies to the side
        assertEquals(0.dp, wideMapSideInset(Wide(portrait = true, docked = true, panelDp = 435), SheetStop.STOWED))
    }

    @Test fun `a tablet's floating panel frames the map as before`() {
        val tablet = Wide(portrait = false)
        assertEquals(0.dp, wideMapSideInset(tablet, SheetStop.STOWED))
        assertEquals(524.dp, wideMapSideInset(tablet, SheetStop.HALF))
        assertEquals(524.dp, wideMapSideInset(tablet, SheetStop.FULL))
        assertEquals(524.dp, WideLayout.pageCover(false, side = true, SheetStop.FULL, 0.dp, sideLeft = false).side)
        assertEquals(0.dp, WideLayout.pageCover(false, side = true, SheetStop.STOWED, 0.dp, sideLeft = false).side)
    }

    @Test fun `the hidden list's column shows up to four, as many as fit`() {
        // Fold 8 at full height (813 dp): four fit; with a pinned taskbar (725 dp) three; never more than four
        assertEquals(4, WideLayout.railFit(813f, 64f, 242f, 112f))
        assertEquals(3, WideLayout.railFit(725f, 64f, 242f, 112f))
        assertEquals(4, WideLayout.railFit(2000f, 64f, 242f, 112f))
        assertEquals(0, WideLayout.railFit(200f, 64f, 242f, 112f))
    }

    @Test fun `the sheet follows the hand`() {
        assertFalse(WideLayout.sheetOnLeft(Hand.RIGHT))
        assertTrue(WideLayout.sheetOnLeft(Hand.LEFT))
    }

    @Test fun `my location sits opposite the sheet sideways and on the hand's side upright`() {
        // My location stays on the Settings island's side (the right), whichever side and way up (owner, 2026-12-01)
        for (h in Hand.values()) for (p in listOf(true, false)) assertFalse(WideLayout.locationOnLeft(h, portrait = p))
    }

    @Test fun `the sheet width is the panel sideways and the room between the islands upright`() {
        assertEquals(420, WideLayout.sheetWidthDp(1280, portrait = false))
        assertEquals(800 - 2 * 104, WideLayout.sheetWidthDp(800, portrait = true))
    }

    @Test fun `a let-go sheet settles at the nearest stop`() {
        assertEquals(SheetStop.STOWED, WideLayout.nearestStop(50f, peekPx = 36f, halfPx = 400f, fullPx = 800f))
        assertEquals(SheetStop.HALF, WideLayout.nearestStop(500f, peekPx = 36f, halfPx = 400f, fullPx = 800f))
        assertEquals(SheetStop.FULL, WideLayout.nearestStop(700f, peekPx = 36f, halfPx = 400f, fullPx = 800f))
        // During the onboarding it cannot be put away
        assertEquals(SheetStop.HALF, WideLayout.nearestStop(50f, peekPx = 36f, halfPx = 400f, fullPx = 800f, canStow = false))
    }

    @Test fun `back steps out one level at a time`() {
        fun step(pin: Boolean = false, place: Boolean = false, search: Boolean = false, full: Boolean = false, onb: Boolean = false) =
            WideLayout.backStep(pin, place, search, full, onb)
        assertEquals(WideBack.PIN, step(pin = true, place = true, search = true, full = true))
        assertEquals(WideBack.PLACE, step(place = true, search = true, full = true))
        assertEquals(WideBack.SEARCH, step(search = true, full = true))
        assertEquals(WideBack.LOWER, step(full = true))
        // Nothing left to undo: Back leaves it to the app
        assertNull(step())
        // The onboarding has its own Back
        assertNull(step(pin = true, place = true, onb = true))
    }

    @Test fun `back on a docked sheet with nothing open leaves`() {
        // Docked, Nearby passes full = false (the sheet is always full height), so there is no lowering step
        assertNull(WideLayout.backStep(pinOpen = false, placeOpen = false, searching = false, full = false, inOnboarding = false))
        // A place or search still steps back first
        assertEquals(WideBack.PLACE, WideLayout.backStep(pinOpen = false, placeOpen = true, searching = false, full = false, inOnboarding = false))
        assertEquals(WideBack.SEARCH, WideLayout.backStep(pinOpen = false, placeOpen = false, searching = true, full = false, inOnboarding = false))
    }

    @Test fun `back on a hidden docked list brings it back before leaving`() {
        assertEquals(WideBack.SHOW, WideLayout.backStep(pinOpen = false, placeOpen = false, searching = false, full = false, inOnboarding = false, stowed = true))
        // Anything open still goes first
        assertEquals(WideBack.PIN, WideLayout.backStep(pinOpen = true, placeOpen = false, searching = false, full = false, inOnboarding = false, stowed = true))
        assertEquals(WideBack.SEARCH, WideLayout.backStep(pinOpen = false, placeOpen = false, searching = true, full = false, inOnboarding = false, stowed = true))
        // The onboarding has its own Back
        assertNull(WideLayout.backStep(pinOpen = false, placeOpen = false, searching = false, full = false, inOnboarding = true, stowed = true))
    }

    @Test fun `a place takes the sheet to half at least`() {
        // Sideways: full height
        assertEquals(SheetStop.FULL, WideLayout.placeStop(SheetStop.STOWED, portrait = false))
        assertEquals(SheetStop.FULL, WideLayout.placeStop(SheetStop.HALF, portrait = false))
        // Upright: halfway, so the map keeps the rest; a full sheet stays full
        assertEquals(SheetStop.HALF, WideLayout.placeStop(SheetStop.STOWED, portrait = true))
        assertEquals(SheetStop.HALF, WideLayout.placeStop(SheetStop.HALF, portrait = true))
        assertEquals(SheetStop.FULL, WideLayout.placeStop(SheetStop.FULL, portrait = true))
    }

    @Test fun `the sheet's side of the map is covered sideways only`() {
        assertEquals(PANEL_W + CORNER_W, wideMapSideInset(Wide(portrait = false), SheetStop.HALF))
        assertEquals(0.dp, wideMapSideInset(Wide(portrait = true), SheetStop.FULL))
        assertEquals(0.dp, wideMapSideInset(Wide(portrait = false), SheetStop.STOWED))
    }

    @Test fun `a page's sheet opens at full, which upright is only as tall as the page`() {
        assertEquals(SheetStop.FULL, WideLayout.PAGE_OPEN_STOP)
    }

    @Test fun `back on a page's sheet brings a stowed sheet back first, and leaves the rest to the page`() {
        // Back to full, where a page lives (owner, 2026-12-01: My book and Settings snap back to full)
        assertEquals(SheetStop.FULL, WideLayout.pageBackStep(SheetStop.STOWED))
        // Half and full: the page's own Back (inside My book or Settings, Discard changes?, leave)
        assertNull(WideLayout.pageBackStep(SheetStop.HALF))
        assertNull(WideLayout.pageBackStep(SheetStop.FULL))
    }

    @Test fun `one-handed sideways opens pages at half, everything else at full`() {
        assertEquals(SheetStop.HALF, WideLayout.pageOpenStop(oneHanded = true, portrait = false))
        assertEquals(SheetStop.FULL, WideLayout.pageOpenStop(oneHanded = true, portrait = true))
        assertEquals(SheetStop.FULL, WideLayout.pageOpenStop(oneHanded = false, portrait = false))
        assertEquals(SheetStop.HALF, WideLayout.pageBackStep(SheetStop.STOWED, SheetStop.HALF))
        assertEquals(SheetStop.HALF, WideLayout.pageReturnStop(SheetStop.STOWED, SheetStop.HALF))
    }

    @Test fun `coming back to a page finds a stowed sheet full again, and keeps a half or full one`() {
        assertEquals(SheetStop.FULL, WideLayout.pageReturnStop(SheetStop.STOWED))
        assertEquals(SheetStop.HALF, WideLayout.pageReturnStop(SheetStop.HALF))
        assertEquals(SheetStop.FULL, WideLayout.pageReturnStop(SheetStop.FULL))
    }

    @Test fun `a page's sheet covers the map below it upright and beside it sideways`() {
        // Upright: its drawn height, whatever the stop (a short page at full is only as tall as the page)
        assertEquals(SheetCover(300.dp, 0.dp, false), WideLayout.pageCover(portrait = true, side = false, SheetStop.FULL, 300.dp, sideLeft = false))
        assertEquals(SheetCover(PEEK, 0.dp, true), WideLayout.pageCover(portrait = true, side = true, SheetStop.STOWED, PEEK, sideLeft = true))
        // Sideways on the hand's side: that side, as Nearby's; nothing once stowed
        assertEquals(SheetCover(0.dp, CORNER_W + PANEL_W, true), WideLayout.pageCover(portrait = false, side = true, SheetStop.HALF, 400.dp, sideLeft = true))
        assertEquals(SheetCover(0.dp, 0.dp, false), WideLayout.pageCover(portrait = false, side = true, SheetStop.STOWED, PEEK, sideLeft = false))
        // Sideways between the islands (My book, Settings): it covers nearly all of the map, so no framing room asked
        assertEquals(SheetCover(0.dp, 0.dp, false), WideLayout.pageCover(portrait = false, side = false, SheetStop.FULL, 700.dp, sideLeft = false))
    }

    @Test fun `upright, the map leaves room for the sheet at its height`() {
        assertEquals(0.dp, wideMapInset(Wide(portrait = false), SheetStop.FULL, 1000))
        assertEquals(450.dp, wideMapInset(Wide(portrait = true), SheetStop.HALF, 1000))
        assertEquals(900.dp, wideMapInset(Wide(portrait = true), SheetStop.FULL, 1000))
    }
}
