package io.github.thisisartman.collectibles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState

/**
 * Leaving a place or collectible page, by Back or after Remove (Poco, 2027-01-01: a new collectible's page was the only
 * screen left, so Remove left it open and Back closed Meguri). The page closes only while it is on top, as
 * [NavHostController.popBackStack] from a page already closing would close the screen under it too; with no screen
 * under it, Nearby takes its place, so Back from a page never leaves Meguri.
 */
object PageLeave {
    enum class Do { NOTHING, CLOSE, NEARBY }

    fun what(onTop: Boolean, screenUnder: Boolean): Do = when {
        !onTop -> Do.NOTHING
        screenUnder -> Do.CLOSE
        else -> Do.NEARBY
    }
}

/** Leaves the page [entry] by [PageLeave.what]. */
fun NavHostController.leavePage(entry: NavBackStackEntry) {
    when (PageLeave.what(currentBackStackEntry?.id == entry.id, previousBackStackEntry != null)) {
        PageLeave.Do.NOTHING -> Unit
        PageLeave.Do.CLOSE -> popBackStack()
        PageLeave.Do.NEARBY -> navigate(WideRoutes.NEARBY) { popUpTo(graph.id) { inclusive = true } }
    }
}

/**
 * Back on page [entry] with no screen under it: Nearby, not out of Meguri ([leavePage]). Composed before the page, so
 * the page's own Back (a tab back to Info, a sheet) still comes first.
 */
@Composable
fun PageBack(nav: NavHostController, entry: NavBackStackEntry) {
    val top by nav.currentBackStackEntryAsState()
    BackHandler(enabled = top?.id == entry.id && nav.previousBackStackEntry == null) { nav.leavePage(entry) }
}
