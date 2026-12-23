package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.SwipeableTripCard
import com.shennarwp.wheel.ui.groupTripsByMonth
import kotlinx.coroutines.launch

@Composable
fun AllTripsScreen(
    repository: WheelRepository,
    onOpenTrip: (String) -> Unit,
    onEditTrip: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceState(initialValue = emptyList<Trip>(), repository, dataVersion) {
        value = repository.listTripSummaries()
    }
    val groups = remember(trips) { groupTripsByMonth(trips) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    "All trips",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (trips.isEmpty()) {
            item {
                Text("No trips saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            groups.forEach { group ->
                item(key = "month-${group.key}") {
                    Text(
                        group.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(group.trips, key = { it.id }) { trip ->
                    SwipeableTripCard(
                        trip = trip,
                        onOpen = { onOpenTrip(trip.id) },
                        onEdit = { onEditTrip(trip.id) },
                        onDelete = {
                            scope.launch { repository.deleteTrip(trip.id) }
                        },
                    )
                }
            }
        }
    }
}
