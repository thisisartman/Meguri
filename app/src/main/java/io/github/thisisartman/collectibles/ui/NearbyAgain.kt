package io.github.thisisartman.collectibles.ui

/**
 * A tap on Nearby while Nearby is already showing (owner, 2026-12-02): it calls the sheet back, then pulls it up.
 * In order: a sheet stowed to its handle comes back up; a place open in the sheet goes back to the list; a search that
 * has taken the sheet over steps aside so the list shows again (before, the tap focused a field that already had
 * focus, so nothing happened and only a second Back brought the list back); otherwise search opens (owner,
 * 2026-12-15: "nearby stopped allowing search after 2nd tap. It pulls up the sheet just like tap and hold"; full
 * height stays on the hold). Pure, for tests.
 */
object NearbyAgain {
    enum class Step { RAISE, LEAVE_PLACE, CLOSE_SEARCH, SEARCH }

    @Suppress("UNUSED_PARAMETER")
    fun step(stowed: Boolean, placeOpen: Boolean, searchUp: Boolean, full: Boolean): Step = when {
        stowed -> Step.RAISE
        placeOpen -> Step.LEAVE_PLACE
        searchUp -> Step.CLOSE_SEARCH
        else -> Step.SEARCH
    }
}
