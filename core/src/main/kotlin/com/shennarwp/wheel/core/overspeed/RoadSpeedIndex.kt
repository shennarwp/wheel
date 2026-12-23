package com.shennarwp.wheel.core.overspeed

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.storage.WheelFormatException
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class RoadSpeedIndex private constructor(
    private val cellSizeUnits: Int,
    private val minLatUnits: Int,
    private val maxLatUnits: Int,
    private val minLngUnits: Int,
    private val maxLngUnits: Int,
    private val gridWidth: Int,
    private val gridHeight: Int,
    private val cellIds: IntArray,
    private val cellOffsets: IntArray,
    private val cellLengths: IntArray,
    private val payload: ByteArray,
) {
    val cellCount: Int get() = cellIds.size

    /** The limit of the nearest road. With [bearingDegrees], only roads that run along that direction count. */
    fun nearestMaxSpeedKmh(
        point: GeoPoint,
        maxDistanceMeters: Double = DEFAULT_MATCH_DISTANCE_METERS,
        bearingDegrees: Double? = null,
    ): Int? {
        if (cellIds.isEmpty() || payload.isEmpty()) return null
        val latUnits = Math.round(point.lat * UNITS_PER_DEGREE).toInt()
        val lngUnits = Math.round(point.lng * UNITS_PER_DEGREE).toInt()
        if (latUnits < minLatUnits || latUnits > maxLatUnits) return null
        if (lngUnits < minLngUnits || lngUnits > maxLngUnits) return null
        val row = Math.floorDiv(latUnits - minLatUnits, cellSizeUnits)
        val col = Math.floorDiv(lngUnits - minLngUnits, cellSizeUnits)
        if (row < 0 || row >= gridHeight || col < 0 || col >= gridWidth) return null

        val maxDistanceSquared = maxDistanceMeters * maxDistanceMeters
        val metersPerUnitLat = UNIT_METERS_PER_DEGREE_LAT
        val metersPerUnitLng = UNIT_METERS_PER_DEGREE_LAT * cos(Math.toRadians(point.lat))
        var bestDistanceSquared = Double.MAX_VALUE
        var bestSpeed: Int? = null
        val reader = ByteVarReader(payload)
        val headingEast = bearingDegrees?.let { sin(Math.toRadians(it)) }
        val headingNorth = bearingDegrees?.let { cos(Math.toRadians(it)) }

        for (rowOffset in -1..1) {
            val cellRow = row + rowOffset
            if (cellRow < 0 || cellRow >= gridHeight) continue
            for (colOffset in -1..1) {
                val cellCol = col + colOffset
                if (cellCol < 0 || cellCol >= gridWidth) continue
                val cellIndex = findCell(cellRow * gridWidth + cellCol)
                if (cellIndex < 0) continue
                val offset = cellOffsets[cellIndex]
                val length = cellLengths[cellIndex]
                if (offset < 0 || length <= 0 || offset + length > payload.size) continue

                reader.position = offset
                reader.end = offset + length
                val segmentCount = reader.readUnsignedVarint().toInt()
                if (segmentCount <= 0) continue
                var previousLat = 0
                var previousLng = 0
                repeat(segmentCount) {
                    val lat1 = previousLat + reader.readSignedVarint()
                    val lng1 = previousLng + reader.readSignedVarint()
                    val lat2 = lat1 + reader.readSignedVarint()
                    val lng2 = lng1 + reader.readSignedVarint()
                    val speedKmh = payload[reader.position++].toInt() and 0xFF

                    val ax = (lng1 - lngUnits).toDouble() * metersPerUnitLng
                    val ay = (lat1 - latUnits).toDouble() * metersPerUnitLat
                    val bx = (lng2 - lngUnits).toDouble() * metersPerUnitLng
                    val by = (lat2 - latUnits).toDouble() * metersPerUnitLat
                    val dx = bx - ax
                    val dy = by - ay
                    val lengthSquared = dx * dx + dy * dy
                    val t = if (lengthSquared <= 1e-9) {
                        0.0
                    } else {
                        ((-ax * dx - ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
                    }
                    val closestX = ax + t * dx
                    val closestY = ay + t * dy
                    val distanceSquared = closestX * closestX + closestY * closestY
                    // Either way along the road is fine, as the data doesn't tell one-way roads apart.
                    val isAlong = headingEast == null || headingNorth == null || lengthSquared <= 1e-9 ||
                        abs(dx * headingEast + dy * headingNorth) >= sqrt(lengthSquared) * MIN_ALONG
                    if (isAlong && distanceSquared <= maxDistanceSquared && distanceSquared < bestDistanceSquared) {
                        bestDistanceSquared = distanceSquared
                        bestSpeed = speedKmh
                    }
                    previousLat = lat2
                    previousLng = lng2
                }
            }
        }
        return bestSpeed
    }

    private fun findCell(cellId: Int): Int {
        var low = 0
        var high = cellIds.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val value = cellIds[middle]
            when {
                value < cellId -> low = middle + 1
                value > cellId -> high = middle - 1
                else -> return middle
            }
        }
        return -1
    }

    private class ByteVarReader(private val bytes: ByteArray) {
        var position: Int = 0
        var end: Int = 0

        fun readUnsignedVarint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                if (position >= end) throw IllegalStateException("Truncated maxspeed index record")
                val byte = bytes[position++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if ((byte and 0x80) == 0) return result
                shift += 7
                if (shift > 63) throw IllegalStateException("Invalid varint in maxspeed index")
            }
        }

        fun readSignedVarint(): Int {
            val raw = readUnsignedVarint().toInt()
            return (raw ushr 1) xor -(raw and 1)
        }
    }

    companion object {
        const val DEFAULT_MATCH_DISTANCE_METERS = 30.0

        /** Cosine of the largest angle between a road and the driving direction, about 35 degrees. */
        private const val MIN_ALONG = 0.82
        private const val MAGIC = 0x57535044 // "WSPD"
        private const val VERSION = 2
        private const val UNITS_PER_DEGREE = 100_000.0
        private const val UNIT_METERS_PER_DEGREE_LAT = 1.1132
        private const val MAX_PAYLOAD_BYTES = 400_000_000

        fun load(file: File): RoadSpeedIndex = file.inputStream().use { load(it) }

        fun load(inputStream: InputStream): RoadSpeedIndex {
            val buffered = BufferedInputStream(inputStream)
            buffered.mark(2)
            val first = buffered.read()
            val second = buffered.read()
            buffered.reset()
            val stream = if (first == 0x1f && second == 0x8b) {
                GZIPInputStream(buffered)
            } else {
                buffered
            }
            DataInputStream(stream).use { input ->
                val magic = input.readInt()
                if (magic != MAGIC) throw WheelFormatException("Invalid maxspeed index file")
                val version = input.readInt()
                if (version != VERSION) {
                    throw WheelFormatException("Unsupported maxspeed index version $version")
                }
                val cellSizeUnits = input.readInt()
                val minLatUnits = input.readInt()
                val maxLatUnits = input.readInt()
                val minLngUnits = input.readInt()
                val maxLngUnits = input.readInt()
                val gridWidth = input.readInt()
                val gridHeight = input.readInt()
                val cellCount = input.readInt()
                val payloadLength = input.readInt()
                if (cellSizeUnits <= 0 || gridWidth <= 0 || gridHeight <= 0 ||
                    cellCount < 0 || payloadLength < 0 || payloadLength > MAX_PAYLOAD_BYTES
                ) {
                    throw WheelFormatException("Invalid maxspeed index header")
                }
                val cellIds = IntArray(cellCount) { input.readInt() }
                val cellOffsets = IntArray(cellCount) { input.readInt() }
                val cellLengths = IntArray(cellCount) { input.readInt() }
                val payload = ByteArray(payloadLength)
                input.readFully(payload)
                return RoadSpeedIndex(
                    cellSizeUnits = cellSizeUnits,
                    minLatUnits = minLatUnits,
                    maxLatUnits = maxLatUnits,
                    minLngUnits = minLngUnits,
                    maxLngUnits = maxLngUnits,
                    gridWidth = gridWidth,
                    gridHeight = gridHeight,
                    cellIds = cellIds,
                    cellOffsets = cellOffsets,
                    cellLengths = cellLengths,
                    payload = payload,
                )
            }
        }
    }
}
