package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.Trip
import java.io.File

enum class BackupImportMode {
    MERGE,
    REPLACE,
}

data class BackupExportResult(
    val file: File,
    val manifest: Manifest,
)

data class BackupImportResult(
    val mode: BackupImportMode,
    val importedTrips: List<Trip>,
    val skippedTripIds: List<String>,
    val vehiclesAdded: Int,
    val settingsReplaced: Boolean,
)

/** What a file from the main phone changed here, and how many [trips] there are now. */
data class SyncResult(
    val trips: Int,
    val tripsChanged: Int,
    val tripsDeleted: Int,
)

data class GpxImportResult(
    val imported: List<Trip>,
    val duplicateCount: Int,
    val errors: List<String>,
)

data class FuelioImportResult(
    val importedTrips: List<Trip>,
    val vehiclesAdded: Int,
    val vehiclesUpdated: Int,
    val duplicateCount: Int,
    val warnings: List<String>,
)

data class CsvImportResult(val added: Int, val duplicateCount: Int, val unreadable: Int)

enum class TripChangeKind { DELETE, TRIM, SPLIT, JOIN }

/** A change that took [originals] away. It can be undone unless a later change took its results away in turn. */
data class TripChangeRecord(
    val id: Long,
    val kind: TripChangeKind,
    val atUtcMs: Long,
    val originals: List<Trip>,
    val canUndo: Boolean,
)
