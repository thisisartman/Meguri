package io.github.thisisartman.collectibles.ui

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import io.github.thisisartman.collectibles.alerts.AlertNotifier

/** Clears an item's alert once the app has opened for it. */
object AlertNotifierCancel {
    fun cancel(context: Context, itemId: String) {
        val id = AlertNotifier.notificationId(itemId)
        NotificationManagerCompat.from(context).cancel(id)
        // A Nearby alert leaves the stack: its summary's count follows (#363)
        io.github.thisisartman.collectibles.alerts.NearbyStack.refresh(context, removed = listOf(id))
    }
}
