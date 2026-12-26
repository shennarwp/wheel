package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A stretch of road, and how often it was driven as an index into [RoadMap.LEVELS]. */
data class Road(val level: Int, val points: List<GeoPoint>)

/** Every road of many trips once, with the total length of them. */
data class RoadMap(val roads: List<Road>, val meters: Double, val tripCount: Int) {
    companion object {
        /** The number of trips from which a road belongs to each level. */
        val LEVELS = listOf(1, 2, 5, 15)

        internal fun levelOf(trips: Int): Int = LEVELS.indexOfLast { trips >= it }.coerceAtLeast(0)
    }
}

/** What a trip added to the roads driven before it. */
data class NewRoads(val meters: Double, val lines: List<List<GeoPoint>>)

/**
 * Lays the routes of trips over each other. A road is drawn along the first trip that used it. Later trips that stay
 * close to it only count for it, since GPS never takes quite the same line twice.
 */
class RoadMapBuilder {
    /** A square of the ground that a drawn road passes through, with the first point of the road in it. */
    private class Cell(val lat: Double, val lng: Double, val step: Int) {
        var trips = 0
        var lastTrip = -1
    }

    private class Line(val points: List<GeoPoint>, val cells: List<Cell>)

    private val cells = HashMap<Long, Cell>()
    private val lines = mutableListOf<Line>()
    private var meters = 0.0
    private var trip = 0

    /** Adds a trip by the stretches of its route. */
    fun add(route: List<List<GeoPoint>>) {
        val steps = route.flatMap(::splitAtJumps).map(::evenSteps).filter { it.size >= 2 }
        // Compared with earlier trips first, before this one adds roads of its own.
        val known = steps.map { points -> points.map { nearest(it) } }
        var step = 0
        steps.zip(known).forEach { (points, before) ->
            val isNew = BooleanArray(points.size) { before[it] == null }
            // Crossing a known road doesn't interrupt a new one, and straying from a known road isn't a new one.
            flipShortRuns(isNew, from = false, shorterThan = CROSSING_STEPS)
            flipShortRuns(isNew, from = true, shorterThan = STRAY_STEPS)
            val own = arrayOfNulls<Cell>(points.size)
            for (index in points.indices) {
                step++
                if (!isNew[index]) {
                    own[index] = before[index]
                    continue
                }
                // The way back on the same road, but not the few steps that were just added.
                val passed = nearest(points[index]) { it.lastTrip == trip && step - it.step > CROSSING_STEPS }
                own[index] = passed ?: cells.getOrPut(key(points[index])) { Cell(points[index].lat, points[index].lng, step) }
                if (passed != null) isNew[index] = false else own[index]?.let(::count)
            }
            flipShortRuns(isNew, from = false, shorterThan = CROSSING_STEPS)
            before.forEach { it?.let(::count) }
            addLines(points, isNew, own, before)
        }
        trip++
    }

    /** Adds a trip like [add], and returns the roads that none of the trips before it used. */
    fun addNew(route: List<List<GeoPoint>>): NewRoads {
        val metersBefore = meters
        val linesBefore = lines.size
        add(route)
        return NewRoads(meters - metersBefore, lines.drop(linesBefore).map { simplify(it.points) })
    }

    /** Makes roads known that an earlier [addNew] returned. They are not part of what [build] returns. */
    fun addKnown(known: List<List<GeoPoint>>) {
        for (point in known.flatMap(::evenSteps)) cells.putIfAbsent(key(point), Cell(point.lat, point.lng, 0))
    }

    fun build(): RoadMap = RoadMap(lines.flatMap(::roadsOf), meters, trip)

    private fun count(cell: Cell) {
        if (cell.lastTrip == trip) return
        cell.lastTrip = trip
        cell.trips++
    }

    private fun addLines(points: List<GeoPoint>, isNew: BooleanArray, own: Array<Cell?>, before: List<Cell?>) {
        forEachRun(isNew) { first, end, new ->
            if (!new) return@forEachRun
            for (index in first + 1 until end) {
                if (before[index] == null) meters += Geodesic.distanceMeters(points[index - 1], points[index])
            }
            // Ends on the road that it leaves or joins.
            val joints = listOf(first - 1, end).map { own.getOrNull(it) }
            val line = (first until end).mapNotNull { index -> own[index]?.let { points[index] to it } }
            val all = listOfNotNull(joints[0]?.let { it.point to it }) + line + listOfNotNull(joints[1]?.let { it.point to it })
            if (all.size >= 2) lines += Line(all.map { it.first }, all.map { it.second })
        }
    }

    private val Cell.point: GeoPoint get() = GeoPoint(lat, lng)

    /** Splits a line where the number of trips on it changes. */
    private fun roadsOf(line: Line): List<Road> {
        val size = line.points.size
        // A trip can miss single squares of a road that it took.
        val levels = IntArray(size) { index ->
            RoadMap.levelOf((max(0, index - 2)..min(size - 1, index + 2)).maxOf { line.cells[it].trips })
        }
        // Next to a crossing, the trips on the other road count too.
        val runs = mutableListOf<IntArray>()
        var first = 0
        for (index in 1..size) {
            if (index < size && levels[index] == levels[first]) continue
            val previous = runs.lastOrNull()
            when {
                previous != null && (index - first < CROSSING_STEPS || previous[2] == levels[first]) -> previous[1] = index
                previous != null && previous[1] - previous[0] < CROSSING_STEPS -> {
                    previous[1] = index
                    previous[2] = levels[first]
                }
                else -> runs += intArrayOf(first, index, levels[first])
            }
            first = index
        }
        return runs.map { (from, end, level) -> Road(level, simplify(line.points.subList(from, min(size, end + 1)))) }
            .filter { it.points.size >= 2 }
    }

    private fun splitAtJumps(points: List<GeoPoint>): List<List<GeoPoint>> {
        val parts = mutableListOf(mutableListOf<GeoPoint>())
        points.forEach { point ->
            val previous = parts.last().lastOrNull()
            if (previous != null && Geodesic.distanceMeters(previous, point) > MAX_JUMP_METERS) parts += mutableListOf<GeoPoint>()
            parts.last() += point
        }
        return parts
    }

    /** Points about [STEP_METERS] apart along the route, so that standing still or driving fast makes no difference. */
    private fun evenSteps(points: List<GeoPoint>): List<GeoPoint> {
        val steps = mutableListOf(points.firstOrNull() ?: return emptyList())
        points.forEachIndexed { index, point ->
            val from = steps.last()
            val distance = Geodesic.distanceMeters(from, point)
            if (distance < STEP_METERS && index < points.lastIndex) return@forEachIndexed
            val count = ceil(distance / STEP_METERS - 0.5).toInt().coerceAtLeast(1)
            if (distance > 0.0) {
                for (part in 1..count) {
                    val share = part.toDouble() / count
                    steps += GeoPoint(from.lat + (point.lat - from.lat) * share, from.lng + (point.lng - from.lng) * share)
                }
            }
        }
        return steps
    }

    private fun row(lat: Double): Int = floor(lat * METERS_PER_DEGREE / CELL_METERS).toInt()

    private fun column(row: Int, lng: Double): Int {
        // Squares keep their width over some kilometres from south to north.
        val lat = Math.floorDiv(row, ROWS_PER_BAND) * ROWS_PER_BAND * CELL_METERS / METERS_PER_DEGREE
        return floor(lng * METERS_PER_DEGREE * cos(Math.toRadians(lat)) / CELL_METERS).toInt()
    }

    private fun key(row: Int, column: Int): Long = (row.toLong() shl 32) or (column.toLong() and 0xFFFFFFFFL)

    private fun key(point: GeoPoint): Long = row(point.lat).let { key(it, column(it, point.lng)) }

    private inline fun nearest(point: GeoPoint, accepts: (Cell) -> Boolean = { true }): Cell? {
        val row = row(point.lat)
        val metersPerLng = METERS_PER_DEGREE * cos(Math.toRadians(point.lat))
        var best: Cell? = null
        var distance = SAME_ROAD_METERS
        for (y in row - 1..row + 1) {
            val column = column(y, point.lng)
            for (x in column - 1..column + 1) {
                val cell = cells[key(y, x)] ?: continue
                val away = hypot((cell.lat - point.lat) * METERS_PER_DEGREE, (cell.lng - point.lng) * metersPerLng)
                if (away < distance && accepts(cell)) {
                    best = cell
                    distance = away
                }
            }
        }
        return best
    }

    private companion object {
        const val METERS_PER_DEGREE = 111_195.0
        const val CELL_METERS = 40.0
        const val ROWS_PER_BAND = 300
        const val STEP_METERS = 20.0
        const val SAME_ROAD_METERS = 40.0
        const val CROSSING_STEPS = 8
        const val STRAY_STEPS = 4
        const val MAX_JUMP_METERS = 2_000.0
        const val TOLERANCE_METERS = 6.0

        inline fun forEachRun(values: BooleanArray, action: (first: Int, end: Int, value: Boolean) -> Unit) {
            var first = 0
            for (index in 1..values.size) {
                if (index < values.size && values[index] == values[first]) continue
                action(first, index, values[first])
                first = index
            }
        }

        /** Runs of [from] between two others become like these. */
        fun flipShortRuns(values: BooleanArray, from: Boolean, shorterThan: Int) {
            val flipped = mutableListOf<IntRange>()
            forEachRun(values) { first, end, value ->
                if (value == from && end - first < shorterThan && first > 0 && end < values.size) flipped += first until end
            }
            flipped.forEach { run -> run.forEach { values[it] = !from } }
        }

        /** Leaves out the points that lie on a straight line between others (Douglas-Peucker). */
        fun simplify(points: List<GeoPoint>): List<GeoPoint> {
            if (points.size < 3) return points
            val metersPerLng = METERS_PER_DEGREE * cos(Math.toRadians(points.first().lat))
            val keeps = BooleanArray(points.size)
            keeps[0] = true
            keeps[points.lastIndex] = true
            val open = ArrayDeque(listOf(0 to points.lastIndex))
            while (open.isNotEmpty()) {
                val (first, last) = open.removeLast()
                val a = points[first]
                val dx = (points[last].lng - a.lng) * metersPerLng
                val dy = (points[last].lat - a.lat) * METERS_PER_DEGREE
                val length = hypot(dx, dy)
                var furthest = -1
                var distance = TOLERANCE_METERS
                for (index in first + 1 until last) {
                    val x = (points[index].lng - a.lng) * metersPerLng
                    val y = (points[index].lat - a.lat) * METERS_PER_DEGREE
                    val away = if (length < 1.0) hypot(x, y) else abs(x * dy - y * dx) / length
                    if (away > distance) {
                        furthest = index
                        distance = away
                    }
                }
                if (furthest < 0) continue
                keeps[furthest] = true
                open += first to furthest
                open += furthest to last
            }
            return points.filterIndexed { index, _ -> keeps[index] }
        }
    }
}
