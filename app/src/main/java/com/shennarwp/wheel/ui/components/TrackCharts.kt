package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackSegment

data class ChartPoint(
    val x: Double,
    val y: Double,
)

@Composable
fun LineChart(
    series: List<List<ChartPoint>>,
    formatter: (Double) -> String,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 140.dp,
    fixedMinY: Double? = null,
    cursorX: Double? = null,
) {
    val allPoints = series.flatten()
    if (allPoints.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                "No data",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    val minX = allPoints.minOf { it.x }
    val maxXRaw = allPoints.maxOf { it.x }
    val maxX = if (maxXRaw <= minX) minX + 1.0 else maxXRaw
    val rawMinY = allPoints.minOf { it.y }
    val rawMaxY = allPoints.maxOf { it.y }
    val minY = fixedMinY ?: if (rawMaxY - rawMinY < 1e-6) rawMinY - 1.0 else rawMinY
    val maxY = if (rawMaxY - minY < 1e-6) minY + 1.0 else rawMaxY
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val cursorColor = MaterialTheme.colorScheme.error

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                formatter(minY),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatter(maxY),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
        ) {
            val left = 4.dp.toPx()
            val right = size.width - 4.dp.toPx()
            val top = 4.dp.toPx()
            val bottom = size.height - 4.dp.toPx()
            val chartWidth = right - left
            val chartHeightPx = bottom - top
            for (index in 0..2) {
                val y = top + chartHeightPx * index / 2f
                drawLine(
                    color = gridColor,
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            for (line in series) {
                if (line.size < 2) continue
                val path = Path()
                line.forEachIndexed { index, point ->
                    val x = left + ((point.x - minX) / (maxX - minX)).toFloat() * chartWidth
                    val y = bottom - ((point.y - minY) / (maxY - minY)).toFloat() * chartHeightPx
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
            if (cursorX != null && cursorX in minX..maxX) {
                val x = left + ((cursorX - minX) / (maxX - minX)).toFloat() * chartWidth
                drawLine(
                    color = cursorColor,
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Start",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "End",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun speedChartSeries(
    segments: List<TrackSegment>,
    startUtcMs: Long,
): List<List<ChartPoint>> = segments.mapNotNull { segment ->
    val points = segment.points
    if (points.size < 2) return@mapNotNull null
    points.mapIndexed { index, point ->
        val x = ((point.timestampMs - startUtcMs) / 1000.0).coerceAtLeast(0.0)
        val speedKmh = point.speedMetersPerSecond?.takeIf { it >= 0f }?.toDouble()?.times(3.6)
            ?: if (index > 0) {
                val from = points[index - 1]
                val dtSeconds = (point.timestampMs - from.timestampMs) / 1000.0
                if (dtSeconds > 0.0) {
                    Geodesic.distanceMeters(from.geoPoint, point.geoPoint) / dtSeconds * 3.6
                } else {
                    0.0
                }
            } else {
                0.0
            }
        ChartPoint(x, speedKmh)
    }
}

fun elevationChartSeries(
    segments: List<TrackSegment>,
    startUtcMs: Long,
): List<List<ChartPoint>> = segments.mapNotNull { segment ->
    val points = segment.points.mapNotNull { point ->
        val elevation = point.eleMeters ?: return@mapNotNull null
        val x = ((point.timestampMs - startUtcMs) / 1000.0).coerceAtLeast(0.0)
        ChartPoint(x, elevation)
    }
    points.takeIf { it.size >= 2 }
}
