package com.shennarwp.wheel.ui.screens

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.data.WheelRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MaxspeedSection(repository: WheelRepository) {
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var downloaded by remember { mutableStateOf(false) }
    var indexBytes by remember { mutableStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository) {
        downloaded = withContext(Dispatchers.IO) { repository.hasMaxspeedIndex() }
        indexBytes = withContext(Dispatchers.IO) { repository.maxspeedIndexBytes() }
    }

    fun startDownload() {
        if (busy) return
        scope.launch {
            busy = true
            progress = 0f
            message = null
            try {
                val bytes = repository.downloadMaxspeedIndex { fraction ->
                    mainHandler.post { progress = fraction }
                }
                downloaded = true
                indexBytes = bytes
                message = "Maxspeed data ready; analyzing saved trips…"
                try {
                    repository.analyzePendingOverspeed()
                } catch (_: Exception) {
                }
                message = "Maxspeed data ready; over-speed analysis enabled"
            } catch (error: Exception) {
                message = "Download failed: ${error.message}"
                downloaded = repository.hasMaxspeedIndex()
                indexBytes = repository.maxspeedIndexBytes()
            } finally {
                busy = false
                progress = null
            }
        }
    }

    fun deleteData() {
        if (busy) return
        scope.launch {
            busy = true
            message = null
            try {
                repository.deleteMaxspeedIndex()
                downloaded = false
                indexBytes = 0L
                message = "Downloaded maxspeed data deleted"
            } catch (error: Exception) {
                message = "Could not delete data: ${error.message}"
            } finally {
                busy = false
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Over-speed data", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Offline OSM maxspeed (Germany)", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (downloaded) "Downloaded (${formatBytes(indexBytes)})" else "Not downloaded",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (downloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            Text(
                "Post-trip comparison against offline OSM maxspeed. Download the ~55 MB index " +
                    "(checksum verified) to enable it; roads without a maxspeed tag are skipped.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (busy && progress != null) {
                val fraction = (progress ?: 0f).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Downloading… ${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                OutlinedButton(
                    onClick = { startDownload() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (downloaded) "Update maxspeed data (~55 MB)" else "Download maxspeed data (~55 MB)")
                }
            }
            if (downloaded && !busy) {
                OutlinedButton(
                    onClick = { deleteData() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete downloaded maxspeed data")
                }
            }
            if (busy && progress == null) {
                Text("Working…", style = MaterialTheme.typography.bodySmall)
            }
            message?.let { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
