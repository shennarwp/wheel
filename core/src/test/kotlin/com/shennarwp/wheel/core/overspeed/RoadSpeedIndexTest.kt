package com.shennarwp.wheel.core.overspeed

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.storage.WheelFormatException
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal data class TestRoadSegment(
    val lat1: Double,
    val lng1: Double,
    val lat2: Double,
    val lng2: Double,
    val speedKmh: Int,
)

internal fun writeTestRoadSpeedIndex(
    segments: List<TestRoadSegment>,
    cellSizeUnits: Int = 1_000,
    gzip: Boolean = false,
): ByteArray {
    val units = 100_000.0
    val lat1s = IntArray(segments.size) { Math.round(segments[it].lat1 * units).toInt() }
    val lng1s = IntArray(segments.size) { Math.round(segments[it].lng1 * units).toInt() }
    val lat2s = IntArray(segments.size) { Math.round(segments[it].lat2 * units).toInt() }
    val lng2s = IntArray(segments.size) { Math.round(segments[it].lng2 * units).toInt() }
    val speeds = IntArray(segments.size) { segments[it].speedKmh }

    val minLat = (lat1s + lat2s).minOrNull() ?: 0
    val maxLat = (lat1s + lat2s).maxOrNull() ?: 0
    val minLng = (lng1s + lng2s).minOrNull() ?: 0
    val maxLng = (lng1s + lng2s).maxOrNull() ?: 0
    val gridWidth = Math.floorDiv(maxLng - minLng, cellSizeUnits) + 1
    val gridHeight = Math.floorDiv(maxLat - minLat, cellSizeUnits) + 1

    val cells = sortedMapOf<Int, MutableList<Int>>()
    for (index in segments.indices) {
        val rowMin = Math.floorDiv(minOf(lat1s[index], lat2s[index]) - minLat, cellSizeUnits)
        val rowMax = Math.floorDiv(maxOf(lat1s[index], lat2s[index]) - minLat, cellSizeUnits)
        val colMin = Math.floorDiv(minOf(lng1s[index], lng2s[index]) - minLng, cellSizeUnits)
        val colMax = Math.floorDiv(maxOf(lng1s[index], lng2s[index]) - minLng, cellSizeUnits)
        for (row in rowMin..rowMax) {
            for (col in colMin..colMax) {
                cells.getOrPut(row * gridWidth + col) { mutableListOf() }.add(index)
            }
        }
    }

    val payload = ByteArrayOutputStream()
    val cellIds = mutableListOf<Int>()
    val cellOffsets = mutableListOf<Int>()
    val cellLengths = mutableListOf<Int>()
    for ((cellId, members) in cells) {
        cellIds.add(cellId)
        cellOffsets.add(payload.size())
        val block = ByteArrayOutputStream()
        writeVarint(block, members.size.toLong())
        var previousLat = 0
        var previousLng = 0
        for (index in members) {
            writeSignedVarint(block, lat1s[index] - previousLat)
            writeSignedVarint(block, lng1s[index] - previousLng)
            writeSignedVarint(block, lat2s[index] - lat1s[index])
            writeSignedVarint(block, lng2s[index] - lng1s[index])
            block.write(speeds[index])
            previousLat = lat2s[index]
            previousLng = lng2s[index]
        }
        val blockBytes = block.toByteArray()
        payload.write(blockBytes)
        cellLengths.add(blockBytes.size)
    }

    val output = ByteArrayOutputStream()
    val raw = if (gzip) GZIPOutputStream(output) else output
    DataOutputStream(raw).use { out ->
        out.writeInt(0x57535044)
        out.writeInt(2)
        out.writeInt(cellSizeUnits)
        out.writeInt(minLat)
        out.writeInt(maxLat)
        out.writeInt(minLng)
        out.writeInt(maxLng)
        out.writeInt(gridWidth)
        out.writeInt(gridHeight)
        out.writeInt(cellIds.size)
        out.writeInt(payload.size())
        for (cellId in cellIds) out.writeInt(cellId)
        for (offset in cellOffsets) out.writeInt(offset)
        for (length in cellLengths) out.writeInt(length)
        out.write(payload.toByteArray())
    }
    return output.toByteArray()
}

private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
    var remaining = value
    while (remaining >= 0x80L) {
        out.write(((remaining and 0x7FL) or 0x80L).toInt())
        remaining = remaining ushr 7
    }
    out.write(remaining.toInt())
}

private fun writeSignedVarint(out: ByteArrayOutputStream, value: Int) {
    val longValue = value.toLong()
    val zigzag = (longValue shl 1) xor (longValue shr 63)
    writeVarint(out, zigzag)
}

class RoadSpeedIndexTest {
    private val segments = listOf(
        TestRoadSegment(50.0500, 8.0500, 50.0500, 8.0600, 50),
        TestRoadSegment(50.0509, 8.0500, 50.0509, 8.0600, 100),
    )

    @Test
    fun findsNearestRoadSpeedAndRespectsMaxDistance() {
        val bytes = writeTestRoadSpeedIndex(segments)
        val file = Files.createTempFile("road-index", ".idx").toFile()
        try {
            file.writeBytes(bytes)
            val index = RoadSpeedIndex.load(file)

            assertEquals(50, index.nearestMaxSpeedKmh(GeoPoint(50.0500, 8.0550)))
            assertEquals(100, index.nearestMaxSpeedKmh(GeoPoint(50.0509, 8.0550)))
            assertEquals(100, index.nearestMaxSpeedKmh(GeoPoint(50.0509, 8.0550), maxDistanceMeters = 15.0))
            assertNull(index.nearestMaxSpeedKmh(GeoPoint(50.0504, 8.0550)))
            assertNull(index.nearestMaxSpeedKmh(GeoPoint(50.0600, 8.0550)))
        } finally {
            file.delete()
        }
    }

    @Test
    fun loadsGzipIndexAndRejectsInvalidMagic() {
        val gzipBytes = writeTestRoadSpeedIndex(segments, gzip = true)
        val index = RoadSpeedIndex.load(gzipBytes.inputStream())
        assertEquals(100, index.nearestMaxSpeedKmh(GeoPoint(50.0509, 8.0550)))

        assertFailsWith<WheelFormatException> {
            RoadSpeedIndex.load("not an index".toByteArray().inputStream())
        }
    }

    @Test
    fun handlesZeroLengthSegmentAndBounds() {
        val pointSegment = listOf(TestRoadSegment(50.0, 8.0, 50.0, 8.0, 30))
        val index = RoadSpeedIndex.load(writeTestRoadSpeedIndex(pointSegment).inputStream())
        assertEquals(30, index.nearestMaxSpeedKmh(GeoPoint(50.0, 8.0)))
        assertNull(index.nearestMaxSpeedKmh(GeoPoint(49.0, 8.0)))
    }
}
