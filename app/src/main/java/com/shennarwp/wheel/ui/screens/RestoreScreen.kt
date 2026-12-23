package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.storage.TripChangeKind
import com.shennarwp.wheel.core.storage.TripChangeRecord
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.RowDivider
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatMoment
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripTitle
import kotlinx.coroutines.launch

@Composable
fun RestoreScreen(repository: WheelRepository, onOpenTrip: (String) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf<String?>(null) }
    val changes by produceState<List<TripChangeRecord>?>(null, repository, dataVersion) {
        value = runCatching { repository.listTripChanges() }.getOrDefault(emptyList())
    }
    RestoreContent(
        changes = changes,
        error = error,
        onUndo = { change ->
            scope.launch {
                runCatching { repository.undoTripChange(change.id).first() }
                    .onSuccess(onOpenTrip)
                    .onFailure { error = "Could not restore the trip: ${it.message}" }
            }
        },
        onBack = onBack,
    )
}

@Composable
internal fun RestoreContent(
    changes: List<TripChangeRecord>?,
    error: String?,
    onUndo: (TripChangeRecord) -> Unit,
    onBack: () -> Unit,
) {
    WheelPage(header = { BackHeader("Restore trips", onBack) }) {
        Caption("Deleted, trimmed, split and joined trips are kept for 30 days.", Modifier.padding(top = 14.dp, bottom = 6.dp))
        error?.let { Caption(it, Modifier.padding(bottom = 6.dp), WheelColors.RedInk) }
        if (changes != null && changes.isEmpty()) Caption("Nothing to restore.", Modifier.padding(top = 8.dp))
        if (!changes.isNullOrEmpty()) {
            Group(Modifier.padding(top = 6.dp)) {
                changes.forEachIndexed { index, change ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        Arrangement.spacedBy(14.dp),
                        Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(change.originals.joinToString(" and ") { tripTitle(it) }, style = WheelType.BodyBold)
                            val distance = formatDistance(change.originals.sumOf { it.stats?.distanceMeters ?: 0.0 })
                            change.originals.firstOrNull()?.let { Caption("${formatTripDate(it)}, $distance") }
                            Caption("${actionOf(change.kind)} ${formatMoment(change.atUtcMs).replaceFirst("Today", "today")}")
                            if (!change.canUndo) Caption("Changed again since. Restore the later change first.")
                        }
                        SmallKey("Restore", { onUndo(change) }, height = 44.dp, enabled = change.canUndo)
                    }
                    if (index < changes.lastIndex) RowDivider()
                }
            }
        }
    }
}

private fun actionOf(kind: TripChangeKind) = when (kind) {
    TripChangeKind.DELETE -> "Deleted"
    TripChangeKind.TRIM -> "Trimmed"
    TripChangeKind.SPLIT -> "Split"
    TripChangeKind.JOIN -> "Joined"
}
