package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.core.model.TrackSegment

class CountryDetector(
    private val polygons: CountryPolygons,
    private val minSustainedPoints: Int = 3,
) {
    init {
        require(minSustainedPoints >= 1) { "minSustainedPoints must be at least 1" }
    }

    fun detect(segments: List<TrackSegment>): List<String> {
        val present = linkedSetOf<String>()
        for (segment in segments) {
            var currentCode: String? = null
            var runLength = 0
            for (point in segment.points) {
                val code = polygons.lookup(point.lat, point.lng)
                if (code != null && code == currentCode) {
                    runLength++
                } else {
                    currentCode = code
                    runLength = if (code != null) 1 else 0
                }
                if (currentCode != null && runLength >= minSustainedPoints) {
                    present.add(currentCode)
                }
            }
        }
        return present.toList()
    }
}
