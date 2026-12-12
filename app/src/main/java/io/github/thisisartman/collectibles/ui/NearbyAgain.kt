package io.github.thisisartman.collectibles.ui

/**
 * A tap on Nearby while Nearby is already showing (owner, 2026-12-02): it calls the sheet back, then pulls it up.
 * In order: a sheet stowed to its handle comes back up; a place open in the sheet goes back to the list; a search that
 * has taken the sheet over steps aside so the list shows again (before, the tap focused a field that already had
 * focus, so nothing happened and only a second Back brought the list back); otherwise the sheet goes to full height.
 * Search itself stays on + → Search, Nearby's hold menu and the search bar. Pure, for tests.
 */
object NearbyAgain {
    enum class Step { RAISE, LEAVE_PLACE, CLOSE_SEARCH, FULL, TOP, NONE }

    // Docked (a Fold sideways) the list is always full height, so going full changed nothing you could see: the
    // list goes back to its top instead (owner, 2026-12-10)
    fun step(stowed: Boolean, placeOpen: Boolean, searchUp: Boolean, full: Boolean, docked: Boolean = false): Step = when {
        stowed -> Step.RAISE
        placeOpen -> Step.LEAVE_PLACE
        searchUp -> Step.CLOSE_SEARCH
        docked -> Step.TOP
        !full -> Step.FULL
        else -> Step.NONE
    }
}
