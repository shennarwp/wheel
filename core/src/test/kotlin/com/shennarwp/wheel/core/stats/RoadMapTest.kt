package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoadMapTest {
    private val random = Random(7)

    private fun at(x: Double, y: Double) = GeoPoint(50.0 + y / 111_195.0, 8.0 + x / (111_195.0 * cos(Math.toRadians(50.0))))

    /** Drives through [corners], given in meters, with a point every 14 m that is up to about 10 m off. */
    private fun drive(vararg corners: Pair<Int, Int>, noise: Double = 4.0): List<List<GeoPoint>> = listOf(
        corners.toList().zipWithNext().flatMap { (from, to) ->
            val length = abs(to.first - from.first) + abs(to.second - from.second)
            (0 until length step 14).map {
                val share = it.toDouble() / length
                at(
                    from.first + (to.first - from.first) * share + random.nextGaussian() * noise,
                    from.second + (to.second - from.second) * share + random.nextGaussian() * noise,
                )
            }
        } + at(corners.last().first.toDouble(), corners.last().second.toDouble()),
    )

    private fun map(vararg trips: List<List<GeoPoint>>) = RoadMapBuilder().apply { trips.forEach(::add) }.build()

    private fun RoadMap.metersAt(level: Int) =
        roads.filter { it.level == level }.sumOf { road -> road.points.zipWithNext().sumOf { (a, b) -> Geodesic.distanceMeters(a, b) } }

    @Test
    fun drawsARoadOnceHoweverOftenItIsDriven() {
        val map = map(*Array(20) { if (it % 2 == 0) drive(0 to 0, 5_000 to 0) else drive(5_000 to 0, 0 to 0) })
        assertEquals(20, map.tripCount)
        assertEquals(5_000.0, map.meters, 300.0)
        assertEquals(listOf(3), map.roads.map { it.level })
        assertEquals(5_000.0, map.metersAt(3), 300.0)
    }

    @Test
    fun countsOnlyTheSharedPartOfTwoTrips() {
        val map = map(drive(0 to 0, 4_000 to 0), drive(2_000 to 0, 4_000 to 0, 4_000 to 3_000))
        assertEquals(7_000.0, map.meters, 350.0)
        assertEquals(2_000.0, map.metersAt(1), 250.0)
        assertEquals(5_000.0, map.metersAt(0), 350.0)
    }

    @Test
    fun aCrossingInterruptsNeitherRoad() {
        val map = map(*Array(6) { drive(0 to 0, 4_000 to 0) }, drive(2_000 to -2_000, 2_000 to 2_000))
        assertEquals(listOf(0, 2), map.roads.map { it.level }.sorted())
        assertEquals(4_000.0, map.metersAt(0), 250.0)
    }

    @Test
    fun aTripThereAndBackCountsOnce() {
        val map = map(drive(0 to 0, 3_000 to 0, 0 to 0))
        assertEquals(3_000.0, map.meters, 250.0)
        assertEquals(setOf(0), map.roads.map { it.level }.toSet())
    }

    @Test
    fun keepsParallelStreetsApart() {
        val map = map(drive(0 to 0, 2_000 to 0), drive(0 to 90, 2_000 to 90))
        assertEquals(4_000.0, map.meters, 250.0)
        assertEquals(setOf(0), map.roads.map { it.level }.toSet())
    }

    @Test
    fun handlesMissingAndStationaryTracks() {
        val map = map(emptyList(), listOf(emptyList()), listOf(List(500) { at(random.nextGaussian(), 0.0) }), listOf(listOf(at(0.0, 0.0), at(90_000.0, 0.0))))
        assertEquals(4, map.tripCount)
        assertTrue(map.meters < 60.0)
    }

    @Test
    fun isFastForManyTrips() {
        val commute = List(400) { drive(0 to 0, 9_000 to 0, 9_000 to 8_000 + it % 5 * 400) }
        val start = System.nanoTime()
        val map = map(*commute.toTypedArray())
        println("400 trips: ${(System.nanoTime() - start) / 1_000_000} ms, ${map.roads.size} roads, ${map.roads.sumOf { it.points.size }} points")
        assertEquals(18_600.0, map.meters, 1_200.0)
        assertTrue(map.roads.size < 20)
    }

    @Test
    fun tellsWhatATripAdded() {
        val roads = RoadMapBuilder()
        val first = roads.addNew(drive(0 to 0, 6_000 to 0))
        assertEquals(6_000.0, first.meters, 300.0)
        assertEquals(0.0, roads.addNew(drive(6_000 to 0, 0 to 0)).meters, 60.0)
        val turn = drive(0 to 0, 3_000 to 0, 3_000 to 2_000)
        val added = roads.addNew(turn)
        assertEquals(2_000.0, added.meters, 150.0)
        assertTrue(added.lines.flatten().all { it.lat > 50.0 - 0.0005 })
        // The same from the lines alone, even over a straight road that needs only its two ends.
        val later = RoadMapBuilder().apply { addKnown(listOf(listOf(at(0.0, 0.0), at(6_000.0, 0.0)))) }
        assertEquals(added.meters, later.addNew(turn).meters, 60.0)
    }
}
