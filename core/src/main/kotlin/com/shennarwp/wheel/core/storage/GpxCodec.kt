package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

data class ParsedGpx(
    val name: String?,
    val segments: List<TrackSegment>,
)

object GpxCodec {
    fun write(trip: Trip): String = write(trip.segments, trip.title, trip.startUtcMs)

    fun write(
        segments: List<TrackSegment>,
        title: String = "",
        startUtcMs: Long? = null,
        creator: String = "Wheel",
    ): String {
        val builder = StringBuilder()
        builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        builder.append("<gpx version=\"1.1\" creator=\"").append(escapeXml(creator)).append('"')
        builder.append(" xmlns=\"http://www.topografix.com/GPX/1/1\"")
        builder.append(" xmlns:wheel=\"").append(escapeXml(WheelFormat.GPX_EXTENSION_NAMESPACE)).append("\">\n")
        builder.append("  <metadata>\n")
        if (title.isNotBlank()) {
            builder.append("    <name>").append(escapeXml(title)).append("</name>\n")
        }
        if (startUtcMs != null) {
            builder.append("    <time>").append(TimeFormat.formatUtc(startUtcMs)).append("</time>\n")
        }
        builder.append("  </metadata>\n")
        builder.append("  <trk>\n")
        if (title.isNotBlank()) {
            builder.append("    <name>").append(escapeXml(title)).append("</name>\n")
        }
        for (segment in segments) {
            builder.append("    <trkseg>\n")
            for (point in segment.points) {
                appendPoint(builder, point)
            }
            builder.append("    </trkseg>\n")
        }
        builder.append("  </trk>\n")
        builder.append("</gpx>\n")
        return builder.toString()
    }

    fun parse(xml: String): ParsedGpx = parse(InputSource(StringReader(xml)))

    fun parse(stream: InputStream): ParsedGpx = parse(InputSource(stream))

    fun parse(bytes: ByteArray): ParsedGpx = parse(InputSource(ByteArrayInputStream(bytes)))

    private fun parse(source: InputSource): ParsedGpx {
        val document = try {
            newDocumentBuilderFactory().newDocumentBuilder().parse(source)
        } catch (error: Exception) {
            throw WheelFormatException("Invalid GPX XML", error)
        }
        val root = document.documentElement ?: throw WheelFormatException("Empty GPX document")
        if (localName(root) != "gpx") throw WheelFormatException("Root element is not <gpx>")

        val metadata = childElements(root).firstOrNull { localName(it) == "metadata" }
        val metadataName = metadata?.let { meta ->
            childElements(meta).firstOrNull { localName(it) == "name" }?.textContent?.trim()?.takeIf { it.isNotBlank() }
        }

        var trackName: String? = null
        val segments = mutableListOf<TrackSegment>()

        for (track in childElements(root).filter { localName(it) == "trk" }) {
            if (trackName == null) {
                trackName = childElements(track)
                    .firstOrNull { localName(it) == "name" }
                    ?.textContent?.trim()?.takeIf { it.isNotBlank() }
            }
            for (segmentElement in childElements(track).filter { localName(it) == "trkseg" }) {
                val points = mutableListOf<TrackPoint>()
                for (pointElement in childElements(segmentElement).filter { localName(it) == "trkpt" }) {
                    val lat = pointElement.getAttribute("lat").trim().toDoubleOrNull() ?: continue
                    val lon = pointElement.getAttribute("lon").trim().toDoubleOrNull() ?: continue
                    if (lat.isNaN() || lon.isNaN() || lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
                        continue
                    }
                    var ele: Double? = null
                    var time: Long? = null
                    var extensions = PointExtensions()
                    for (child in childElements(pointElement)) {
                        when (localName(child)) {
                            "ele" -> ele = child.textContent.trim().toDoubleOrNull()
                            "time" -> time = TimeFormat.parseUtcOrNull(child.textContent)
                            "extensions" -> extensions = parsePointExtensions(child)
                        }
                    }
                    if (time == null) continue
                    points.add(
                        TrackPoint(
                            timestampMs = time,
                            lat = lat,
                            lng = lon,
                            eleMeters = ele,
                            speedMetersPerSecond = extensions.speed,
                            bearingDegrees = extensions.bearing,
                            accuracyMeters = extensions.accuracy,
                            speedAccuracyMps = extensions.speedAccuracy,
                            provider = null,
                            isMock = false,
                        ),
                    )
                }
                if (points.isNotEmpty()) segments.add(TrackSegment(points))
            }
        }

        val name = (trackName ?: metadataName)?.takeIf { it.isNotBlank() }
        return ParsedGpx(name = name, segments = segments)
    }

    private fun appendPoint(builder: StringBuilder, point: TrackPoint) {
        builder.append("      <trkpt lat=\"")
            .append(format(point.lat, 7))
            .append("\" lon=\"")
            .append(format(point.lng, 7))
            .append("\">\n")
        point.eleMeters?.let {
            builder.append("        <ele>").append(format(it, 2)).append("</ele>\n")
        }
        builder.append("        <time>").append(TimeFormat.formatUtc(point.timestampMs)).append("</time>\n")
        val speed = point.speedMetersPerSecond?.takeIf { it >= 0f }
        val course = point.bearingDegrees
        val accuracy = point.accuracyMeters?.takeIf { it >= 0f }
        if (speed != null || course != null || accuracy != null) {
            builder.append("        <extensions>\n")
            speed?.let { builder.append("          <wheel:speed>").append(format(it, 3)).append("</wheel:speed>\n") }
            course?.let { builder.append("          <wheel:course>").append(format(it, 1)).append("</wheel:course>\n") }
            accuracy?.let { builder.append("          <wheel:accuracy>").append(format(it, 2)).append("</wheel:accuracy>\n") }
            builder.append("        </extensions>\n")
        }
        builder.append("      </trkpt>\n")
    }

    private fun newDocumentBuilderFactory(): DocumentBuilderFactory {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        } catch (_: Exception) {
        }
        try {
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        } catch (_: Exception) {
        }
        try {
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        } catch (_: Exception) {
        }
        try {
            factory.setXIncludeAware(false)
        } catch (_: Exception) {
        }
        return factory
    }

    private fun localName(element: Element): String =
        element.localName ?: element.nodeName.substringAfter(':')

    private fun childElements(parent: Element): List<Element> {
        val result = mutableListOf<Element>()
        val children = parent.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node.nodeType == Node.ELEMENT_NODE) {
                result.add(node as Element)
            }
        }
        return result
    }

    private fun parsePointExtensions(root: Element): PointExtensions {
        var speed: Float? = null
        var bearing: Float? = null
        var accuracy: Float? = null
        var speedAccuracy: Float? = null

        fun visit(element: Element) {
            for (child in childElements(element)) {
                val key = localName(child).lowercase(Locale.ROOT)
                val text = child.textContent.trim()
                when (key) {
                    "speed" -> if (speed == null) speed = text.toFloatOrNull()?.takeIf { it >= 0f }
                    "course", "bearing", "heading" -> if (bearing == null) bearing = text.toFloatOrNull()
                    "accuracy", "hacc" -> if (accuracy == null) accuracy = text.toFloatOrNull()?.takeIf { it >= 0f }
                    "speedaccuracy", "speedaccuracymps" -> if (speedAccuracy == null) speedAccuracy = text.toFloatOrNull()
                }
                visit(child)
            }
        }
        visit(root)
        return PointExtensions(speed, bearing, accuracy, speedAccuracy)
    }

    private fun format(value: Double, decimals: Int): String =
        String.format(Locale.ROOT, "%.${decimals}f", value)

    private fun format(value: Float, decimals: Int): String =
        String.format(Locale.ROOT, "%.${decimals}f", value)

    private fun escapeXml(value: String): String = buildString(value.length) {
        for (char in value) {
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(char)
            }
        }
    }

    private data class PointExtensions(
        val speed: Float? = null,
        val bearing: Float? = null,
        val accuracy: Float? = null,
        val speedAccuracy: Float? = null,
    )
}
