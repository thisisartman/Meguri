package io.github.thisisartman.collectibles.alerts

import io.github.thisisartman.collectibles.data.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The trip's "Distance from stops" alerts only once the trip is started with Start trip (owner, 2026-12-18). */
class TripRadiusTest {
    @Test fun aPlanNotStartedKeepsTheUsualDistance() {
        // Today has a plan at 2 km, but Start trip was not tapped: the category's own or main distance applies
        assertNull(AlertSettings.tripRadiusOf(ItemType.MANHOLE_CARD, started = false, planRadiusM = 2000.0))
        assertNull(AlertSettings.tripRadiusOf(ItemType.GOSHUIN, started = false, planRadiusM = 5000.0))
    }

    @Test fun aStartedTripUsesItsDistance() {
        assertEquals(2000, AlertSettings.tripRadiusOf(ItemType.MANHOLE_CARD, started = true, planRadiusM = 2000.0))
        assertEquals(500, AlertSettings.tripRadiusOf(ItemType.GOSHUIN, started = true, planRadiusM = 500.0))
    }

    @Test fun aStartedTripWithNoPlanKeepsTheUsualDistance() =
        assertNull(AlertSettings.tripRadiusOf(ItemType.MANHOLE_CARD, started = true, planRadiusM = null))

    @Test fun stationStampsAndEkitagKeepTheirOwn() {
        assertNull(AlertSettings.tripRadiusOf(ItemType.EKI_STAMP, started = true, planRadiusM = 2000.0))
        assertNull(AlertSettings.tripRadiusOf(ItemType.EKITAG, started = true, planRadiusM = 2000.0))
    }
}
