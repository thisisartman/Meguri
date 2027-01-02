package io.github.thisisartman.collectibles.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/**
 * Back for something drawn over every page, such as the tour or the hold fan (#288). A plain BackHandler there loses
 * to the page under it, whose handlers register later (each time a page opens), so Back went to the page instead.
 * This one sits at the overlay priority, ahead of every page's own Back, while [enabled].
 */
@Composable
fun OverlayBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val owner = LocalNavigationEventDispatcherOwner.current ?: return
    val back by rememberUpdatedState(onBack)
    val handler = remember {
        object : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, enabled) {
            override fun onBackCompleted() { back() }
        }
    }
    SideEffect { handler.isBackEnabled = enabled }
    DisposableEffect(owner, handler) {
        owner.navigationEventDispatcher.addHandler(handler, NavigationEventDispatcher.PRIORITY_OVERLAY)
        onDispose { handler.remove() }
    }
}
