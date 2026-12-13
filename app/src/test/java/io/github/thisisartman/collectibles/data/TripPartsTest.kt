package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Driving trips (owner, 2026-12-09): road parts, train and car in one trip, and what is along the road. */
class TripPartsTest {
    private fun row(id: String, type: ItemType, lat: Double, lng: Double, collected: Boolean = false) = ItemRow(
        Item(id = id, type = type, nameJa = id, lat = lat, lng = lng, origin = Origin.CSV_IMPORT, createdAt = 0, updatedAt = 0),
        findCount = if (collected) 1 else 0, lastAt = null, photoUri = null,
    )

    // Two stations about 3.3 km apart on one line, east of them a drive along latitude 37.0
    private val graph = RailGraph(mapOf("L" to listOf("a", "b")))
    private val a = row("a", ItemType.EKI_STAMP, 37.0, 138.90)
    private val b = row("b", ItemType.EKI_STAMP, 37.0, 138.937)
    private val p1 = RoadPoint("Lake", 37.0, 139.00)
    private val p2 = RoadPoint("Pass", 37.0, 139.10)
    // About 300 m north of the road, halfway between the two road stops (4.4 km from each)
    private val roadside = row("rs", ItemType.ROADSIDE_STATION, 37.0027, 139.05)
    // Within 2 km of the Lake stop
    private val manhole = row("mh", ItemType.MANHOLE_CARD, 37.005, 139.005)
    private val rows = listOf(a, b, roadside, manhole)
    private fun legs(p: TripPart.Rail) = graph.legsFor(p)

    @Test fun partsSurviveTheTripToTextAndBack() {
        val parts = listOf(
            TripPart.Rail("a", "b", localOnly = true),
            TripPart.Road(listOf(p1, p2), listOf(37.0 to 139.0, 37.0005 to 139.05, 37.0 to 139.1)),
            TripPart.Rail(null, null),
        )
        assertEquals(parts, TripParts.decode(TripParts.encode(parts)))
        assertEquals(emptyList<TripPart>(), TripParts.decode(""))
        assertEquals(emptyList<TripPart>(), TripParts.decode(null))
    }

    @Test fun polylineRoundTrips() {
        val pts = listOf(38.5 to -120.2, 40.7 to -120.95, 43.252 to -126.453)
        // Google's own example
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", Polyline.encode(pts))
        assertEquals(pts, Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@"))
    }

    @Test fun anOsrmAnswerGivesItsShape() {
        val json = """{"code":"Ok","routes":[{"geometry":"_p~iF~ps|U_ulLnnqC_mqNvxq`@","legs":[],"distance":12345.6,"duration":900}],"waypoints":[]}"""
        val r = RoadRouter.parse(json)!!
        assertEquals(3, r.shape.size)
        assertEquals(12345.6, r.meters, 0.01)
        assertNull(RoadRouter.parse("""{"code":"NoRoute","message":"x"}"""))
    }

    @Test fun aRoadPartIsComplete_withTwoPlaces() {
        assertFalse(TripPart.Road(listOf(p1)).complete)
        assertTrue(TripPart.Road(listOf(p1, p2)).complete)
        assertNull(TripRules.planTrip(listOf(TripPart.Road(listOf(p1))), ::legs, rows, emptySet()))
    }

    @Test fun aDriveListsItsStopsAndWhatIsNearThem() {
        val plan = TripRules.planTrip(listOf(TripPart.Road(listOf(p1, p2))), ::legs, rows, setOf(p2.id))!!
        assertEquals(listOf(p1.id, p2.id), plan.stops.map { it.stationId })
        assertTrue(plan.stops.all { it.road })
        assertEquals("Lake", plan.stops[0].label)
        // You start at the Lake, so what is near it counts
        assertEquals(listOf("mh"), plan.countedIds)
        // Ticked to start with: the last stop
        assertEquals(setOf(p2.id), plan.defaultOff)
    }

    @Test fun whatIsNearTheRoadBetweenStopsIsAlongTheWayAndDoesNotCount() {
        val plan = TripRules.planTrip(listOf(TripPart.Road(listOf(p1, p2))), ::legs, rows, setOf(p2.id))!!
        val along = plan.stops[0].along
        assertEquals(listOf("rs"), along.map { it.row.item.id })
        assertFalse(along.single().counts)
        assertTrue(along.single().meters < 400)
        assertFalse("rs" in plan.countedIds)
        assertTrue("rs" in plan.itemIds)
    }

    @Test fun stoppingThereMakesItCount() {
        val stop = RoadPoint("Roadside", roadside.item.lat!!, roadside.item.lng!!)
        val plan = TripRules.planTrip(listOf(TripPart.Road(listOf(p1, stop, p2))), ::legs, rows, setOf(stop.id, p2.id))!!
        assertTrue("rs" in plan.countedIds)
        assertTrue(plan.stops.none { s -> s.along.any { it.row.item.id == "rs" } })
    }

    @Test fun trainThenCarMeetAtOneStop() {
        // The drive starts at station b: one stop, where you change
        val start = RoadPoint("b Station", 37.0, 138.937)
        val plan = TripRules.planTrip(listOf(TripPart.Rail("a", "b"), TripPart.Road(listOf(start, p1, p2))), ::legs, rows, emptySet())!!
        assertEquals(listOf("a", "b", p1.id, p2.id), plan.stops.map { it.stationId })
        assertTrue(plan.stops[1].change)
        assertFalse(plan.stops[1].road)
        // Get off where the train ends and the car begins, and at the end
        assertEquals(setOf("b", p2.id), plan.defaultOff)
        assertNotNull(plan.path.firstOrNull())
    }

    @Test fun aCarPartThatStartsElsewhereKeepsBothStops() {
        val plan = TripRules.planTrip(listOf(TripPart.Rail("a", "b"), TripPart.Road(listOf(p1, p2))), ::legs, rows, emptySet())!!
        assertEquals(listOf("a", "b", p1.id, p2.id), plan.stops.map { it.stationId })
        assertTrue(plan.stops[1].change)
    }

    @Test fun theTrainOnlyPlanIsUnchanged() {
        val old = TripRules.plan(graph.route("a", "b")!!, rows, setOf("b"), boarding = "a")
        val new = TripRules.planTrip(listOf(TripPart.Rail("a", "b")), ::legs, rows, setOf("b"))!!
        assertEquals(old.stops, new.stops)
    }

    @Test fun stopPointsNameRoadStopsByTheirOwnName() {
        val plan = TripRules.planTrip(listOf(TripPart.Rail("a", "b"), TripPart.Road(listOf(p1, p2))), ::legs, rows, emptySet())!!
        val pts = plan.stopPoints { id -> "$id Station" }
        assertEquals(listOf("a Station", "b Station", "Lake", "Pass"), pts.map { it.name })
    }

    @Test fun aSavedTripFromBeforePartsIsOneTrainPart() {
        val t = SavedTrip("a", "b", true, setOf("b"), listOf("a", "b"), 0L)
        assertEquals(listOf(TripPart.Rail("a", "b", true)), t.allParts)
    }

    @Test fun aLongDriveWithManyThingsIsQuickAndStillFindsWhatIsAlongIt() {
        // About 150 km due north, its shape a point every 100 m, and 5000 things spread over a wide area
        val shape = (0..1500).map { 36.0 + it * 0.0009 to 139.0 }
        val road = TripPart.Road(listOf(RoadPoint("S", 36.0, 139.0), RoadPoint("E", 36.0 + 1500 * 0.0009, 139.0)), shape)
        val rnd = java.util.Random(7)
        val many = (0 until 5000).map { row("x$it", ItemType.PLACE, 35.0 + rnd.nextDouble() * 3, 137.5 + rnd.nextDouble() * 3) }
        val beside = row("beside", ItemType.ROADSIDE_STATION, 36.6, 139.01) // ~900 m east of the road, ~66 km from either end
        val t0 = System.nanoTime()
        val plan = TripRules.planTrip(listOf(road), ::legs, many + beside, emptySet())!!
        val ms = (System.nanoTime() - t0) / 1e6
        assertTrue("beside" in plan.stops.first().along.map { it.row.item.id })
        assertTrue("took $ms ms", ms < 1_500)
    }

    @Test fun aDrivingLinkKeepsItsStopsInOrder() {
        val t = MapsLink.parse("https://www.google.com/maps/dir/?api=1&origin=37.0,139.0&destination=37.0,139.1&waypoints=37.0,139.03%7C37.0,139.06&travelmode=driving")!!
        assertEquals("driving", t.mode)
        assertEquals(4, t.stops.size)
        assertEquals(139.03, t.stops[1].lng!!, 1e-9)
    }

    @Test fun aDirPathLinkKeepsItsStopsInOrder() {
        val t = MapsLink.parse("https://www.google.com/maps/dir/37.0,139.0/37.0,139.03/37.0,139.1/data=!4m2!4m1!3e0")!!
        assertEquals(3, t.stops.size)
    }
}
