package io.github.thisisartman.collectibles.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Says when the catalogue or the whole book changed under the app (round 6 on the phone: after a catalogue update and
 * after a restore, Unclassified finds and the new totals only showed after the app was opened again). A catalogue
 * import that adds or takes away, a region removed, and a restore each count one up; the app then runs the station
 * passes again and refreshes what they ask, without a restart.
 */
object CatalogueChanges {
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    fun changed() = _count.update { it + 1 }
}
