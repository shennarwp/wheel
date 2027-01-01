package com.shennarwp.wheel.storage

import android.app.Application
import com.shennarwp.wheel.core.storage.CostStoreTest
import com.shennarwp.wheel.core.storage.CsvExporterTest
import com.shennarwp.wheel.core.storage.FuelStoreTest
import com.shennarwp.wheel.core.storage.FuelioImporterTest
import com.shennarwp.wheel.core.storage.RecordingCheckpointStoreTest
import com.shennarwp.wheel.core.storage.SyncFileTest
import com.shennarwp.wheel.core.storage.TripStoreTest
import com.shennarwp.wheel.data.AndroidSqliteConnection
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// The storage tests of the core once more, with the database of Android. That one passes all values of a query as text.

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidCostStoreTest : CostStoreTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidCsvExporterTest : CsvExporterTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidFuelStoreTest : FuelStoreTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidFuelioImporterTest : FuelioImporterTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidRecordingCheckpointStoreTest : RecordingCheckpointStoreTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidSyncFileTest : SyncFileTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class AndroidTripStoreTest : TripStoreTest() {
    override fun openDatabase(directory: File) = AndroidSqliteConnection.open(directory)
}
