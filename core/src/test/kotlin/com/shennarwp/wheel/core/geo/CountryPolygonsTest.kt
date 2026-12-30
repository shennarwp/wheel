package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.recording.CountryDetector
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val testCountriesJson = """
    {
      "countries": [
        {
          "code": "DE",
          "polygons": [[[7,49, 9,49, 9,51, 7,51, 7,49]]]
        },
        {
          "code": "AT",
          "polygons": [[[9,49, 11,49, 11,51, 9,51, 9,49]]]
        },
        {
          "code": "ZA",
          "polygons": [[
            [20,-30, 30,-30, 30,-20, 20,-20, 20,-30],
            [24,-28, 26,-28, 26,-26, 24,-26, 24,-28]
          ]]
        },
        {
          "code": "LS",
          "polygons": [[[24.4,-27.6, 25.6,-27.6, 25.6,-26.4, 24.4,-26.4, 24.4,-27.6]]]
        }
      ]
    }
""".trimIndent()

class CountryPolygonsTest {
    private val polygons = CountryPolygons.load(testCountriesJson.byteInputStream())

    @Test
    fun looksUpCountriesAndHandlesHoles() {
        assertEquals(4, polygons.countryCount)
        assertEquals("DE", polygons.lookup(50.0, 8.0))
        assertEquals("AT", polygons.lookup(50.0, 10.0))
        assertEquals("ZA", polygons.lookup(-25.0, 22.0))
        assertEquals("LS", polygons.lookup(-27.0, 25.0))
        assertNull(polygons.lookup(45.0, 8.0))
        assertNull(polygons.lookup(50.0, 12.0))
    }

    @Test
    fun outlinesACountryWithItsHolesButWithoutTinyIslands() {
        val area = polygons.outline("ZA")!!.areas.single()
        assertEquals(GeoPoint(-30.0, 20.0), area.border.first())
        assertEquals(5, area.border.size)
        assertEquals(5, area.holes.single().size)
        assertNull(polygons.outline("FR"))

        val islands = """{"countries": [{"code": "XX", "polygons": [[[1,1, 1.01,1, 1.01,1.01, 1,1]], [[2,2, 3,2, 3,3, 2,2]], [[5,5, 9,5, 7,5, 9,9, 5,5]]]}]}"""
        val areas = CountryPolygons.load(islands.byteInputStream()).outline("XX")!!.areas
        assertEquals(listOf(5.0, 2.0), areas.map { it.border.first().lat })
    }
}

class CountryDetectorTest {
    private val detector = CountryDetector(
        CountryPolygons.load(testCountriesJson.byteInputStream()),
        minSustainedPoints = 3,
    )

    private fun point(second: Double, lat: Double, lng: Double) =
        TrackPoint(timestampMs = (second * 1000).toLong(), lat = lat, lng = lng)

    @Test
    fun ignoresTransientVisitsAndRequiresSustainedPresence() {
        val segment = TrackSegment(
            listOf(
                point(0.0, 50.0, 8.0),
                point(1.0, 50.0, 8.0),
                point(2.0, 50.0, 8.0),
                point(3.0, 50.0, 10.0),
                point(4.0, 50.0, 8.0),
            ),
        )

        assertEquals(listOf("DE"), detector.detect(listOf(segment)))
    }

    @Test
    fun reportsBothCountriesWhenCrossingBorderSustained() {
        val segment = TrackSegment(
            listOf(
                point(0.0, 50.0, 8.0),
                point(1.0, 50.0, 8.1),
                point(2.0, 50.0, 8.2),
                point(3.0, 50.0, 10.0),
                point(4.0, 50.0, 10.1),
                point(5.0, 50.0, 10.2),
            ),
        )

        assertEquals(listOf("DE", "AT"), detector.detect(listOf(segment)))
    }

    @Test
    fun resetsSustainedRunAcrossSegmentsAndUnknownAreas() {
        val first = TrackSegment(
            listOf(
                point(0.0, 50.0, 8.0),
                point(1.0, 50.0, 8.0),
                point(2.0, 40.0, 0.0),
            ),
        )
        val second = TrackSegment(
            listOf(
                point(3.0, 50.0, 8.0),
                point(4.0, 50.0, 8.0),
                point(5.0, 50.0, 8.0),
            ),
        )

        assertEquals(listOf("DE"), detector.detect(listOf(first, second)))
    }

    @Test
    fun findsTheCountriesAroundAPlace() {
        assertEquals(listOf("DE"), detector.around(GeoPoint(50.0, 8.0), 25).toList())
        assertEquals(listOf("DE", "AT"), detector.around(GeoPoint(50.0, 8.9), 10).toList())
        assertEquals(listOf("DE"), detector.around(GeoPoint(50.0, 8.9), 5).toList())
        assertEquals(emptyList(), detector.around(GeoPoint(40.0, 0.0), 25).toList())
    }

    @Test
    fun findsThePointsWhereMostWasDriven() {
        val inGermany = List(5) { point(it.toDouble(), 50.0, 8.0 + it * 0.001) }
        // Fewer points, but a longer way.
        val inAustria = listOf(point(0.0, 50.0, 9.5), point(60.0, 50.0, 10.5))
        val abroad = listOf(point(0.0, 45.0, 8.0), point(60.0, 45.0, 12.0))
        val routes = listOf(listOf(TrackSegment(inGermany)), listOf(TrackSegment(inAustria), TrackSegment(abroad)))

        assertEquals(inAustria, detector.pointsWhereMostDriven(routes))
        assertEquals(emptyList(), detector.pointsWhereMostDriven(listOf(listOf(TrackSegment(abroad)))))
    }
}
