package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavGuardTest {
    @Test fun closesTheScreenOnTopWithAScreenUnderIt() = assertTrue(NavGuard.canPop("a", "a", hasScreenUnder = true))

    // The second tap of a double tap: the screen already closed, so the one under it must stay
    @Test fun secondTapDoesNotCloseTheScreenUnderneath() = assertFalse(NavGuard.canPop("under", "a", hasScreenUnder = true))

    // The blank page: never close the last screen
    @Test fun neverClosesTheLastScreen() = assertFalse(NavGuard.canPop("a", "a", hasScreenUnder = false))

    @Test fun nothingOnTopClosesNothing() = assertFalse(NavGuard.canPop(null, "a", hasScreenUnder = true))
}
