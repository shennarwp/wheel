package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
