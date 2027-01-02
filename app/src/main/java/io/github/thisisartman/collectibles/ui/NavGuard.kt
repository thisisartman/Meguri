package io.github.thisisartman.collectibles.ui

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/**
 * Back from a screen only while that screen is on top and another screen is under it.
 *
 * A second Back, or a double tap on Done, that lands while a screen is already closing used to close the screen under
 * it too. On the last screen that left an empty page with nothing on it, which Back could not leave (Poco, 2027-01-01:
 * share a photo, Add 1 photo, open the result, Back twice, Done).
 */
object NavGuard {
    fun canPop(currentId: String?, entryId: String, hasScreenUnder: Boolean): Boolean =
        currentId == entryId && hasScreenUnder
}

/** Closes [entry] if [NavGuard.canPop] allows it; returns whether it closed. */
fun NavHostController.popFrom(entry: NavBackStackEntry): Boolean =
    if (NavGuard.canPop(currentBackStackEntry?.id, entry.id, previousBackStackEntry != null)) popBackStack() else false
