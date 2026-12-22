package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp

@Composable
fun BarHistogram(
    counts: List<Int>,
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    if (counts.isEmpty()) {
        Text("No data", modifier = modifier, style = MaterialTheme.typography.bodySmall)
        return
    }
    val maxCount = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    val barColor = MaterialTheme.colorScheme.primary
    Column(modifier = modifier) {
        Text(
            "Max $maxCount trip(s)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        ) {
            val gap = 2.dp.toPx()
            val barWidth = size.width / counts.size
            counts.forEachIndexed { index, count ->
                if (count <= 0) return@forEachIndexed
                val barHeight = (count.toFloat() / maxCount) * size.height
                drawRect(
                    color = barColor,
                    topLeft = Offset(index * barWidth + gap / 2f, size.height - barHeight),
                    size = Size((barWidth - gap).coerceAtLeast(1f), barHeight),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            labels.forEach { label ->
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun HorizontalBarHistogram(
    entries: List<Pair<String, Double>>,
    formatter: (Double) -> String,
    modifier: Modifier = Modifier,
) {
    val maxValue = entries.maxOfOrNull { it.second }?.coerceAtLeast(1e-9) ?: 1.0
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        entries.forEach { (label, value) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, style = MaterialTheme.typography.bodySmall)
                    Text(
                        formatter(value),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(trackColor, RoundedCornerShape(3.dp)),
                ) {
                    val fraction = (value / maxValue).toFloat().coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(6.dp)
                                .background(barColor, RoundedCornerShape(3.dp)),
                        )
                    }
                }
            }
        }
    }
}
