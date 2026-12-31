package com.shennarwp.wheel.core.recording

/** How close the live map is: near where a car is slow, as at a junction, and further away where it is fast. */
class LiveZoom {
    private var lastKmh: Double? = null
    private var lastMs = 0L

    var zoom: Float = zoomAt(0.0)
        private set

    /** Takes the next speed. While the car brakes, the map is already as near as for the speed a few seconds later. */
    fun update(speedKmh: Double, timestampMs: Long): Float {
        val before = lastKmh
        val seconds = (timestampMs - lastMs) / 1_000.0
        lastKmh = speedKmh
        lastMs = timestampMs
        val change = if (before != null && seconds in 0.2..5.0) (speedKmh - before) / seconds else 0.0
        // Lifting the foot off the pedal is not braking yet.
        val expected = if (change < -BRAKING_KMH) speedKmh + change * AHEAD_SECONDS else speedKmh
        zoom = zoomAt(expected.coerceAtLeast(0.0))
        return zoom
    }

    companion object {
        private const val BRAKING_KMH = 3.0
        private const val AHEAD_SECONDS = 3.0

        private val STEPS = listOf(10.0 to 18f, 30.0 to 17.5f, 50.0 to 17f, 100.0 to 16.2f, 130.0 to 15.7f)

        /** The zoom for a steady speed. */
        fun zoomAt(speedKmh: Double): Float {
            val above = STEPS.indexOfFirst { speedKmh < it.first }
            if (above == 0) return STEPS.first().second
            if (above < 0) return STEPS.last().second
            val (from, near) = STEPS[above - 1]
            val (to, far) = STEPS[above]
            return near + (far - near) * ((speedKmh - from) / (to - from)).toFloat()
        }
    }
}
