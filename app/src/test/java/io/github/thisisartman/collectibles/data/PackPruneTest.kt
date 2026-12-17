package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackPruneTest {
    private val untouched = listOf("a" to "K:a", "b" to "K:b", "c" to "K:c", "own" to null)
    private val onLines = listOf(LineStation("L1", "a", 1), LineStation("L1", "b", 2), LineStation("L2", "a", 1))

    @Test
    fun anUntouchedItemWhoseKeyIsGoneGoes() {
        val p = PackPrune.plan(untouched, emptyList(), setOf("K:a", "K:b"), emptySet(), complete = true)
        assertEquals(listOf("c"), p.itemIds)
    }

    @Test
    fun anItemWithNoKeyIsNeverTaken() {
        val p = PackPrune.plan(untouched, emptyList(), setOf("K:a"), emptySet(), complete = true)
        assertTrue("own" !in p.itemIds)
    }

    @Test
    fun aStationMovedOffALineLosesThatPlaceOnly() {
        val p = PackPrune.plan(untouched, onLines, setOf("K:a", "K:b", "K:c"), setOf("L1" to "a", "L1" to "b"), complete = true)
        assertEquals(listOf(LineStation("L2", "a", 1)), p.lineStations)
        assertTrue(p.itemIds.isEmpty())
    }

    @Test
    fun placesOfItemsThatGoAreNotListedTwice() {
        val p = PackPrune.plan(untouched, onLines, setOf("K:a", "K:c"), setOf("L1" to "a", "L2" to "a"), complete = true)
        assertEquals(listOf("b"), p.itemIds)
        assertTrue(p.lineStations.isEmpty())
    }

    @Test
    fun aFileReadOnlyInPartTakesNothing() {
        val p = PackPrune.plan(untouched, onLines, setOf("K:a"), emptySet(), complete = false)
        assertTrue(p.itemIds.isEmpty() && p.lineStations.isEmpty())
    }

    @Test
    fun anEmptyFileTakesNothing() {
        val p = PackPrune.plan(untouched, onLines, emptySet(), emptySet(), complete = true)
        assertTrue(p.itemIds.isEmpty() && p.lineStations.isEmpty())
    }
}
