package com.shennarwp.wheel.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.storage.SyncFile
import com.shennarwp.wheel.core.storage.WheelFormatException
import com.shennarwp.wheel.recording.RecordingController
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class SyncRole {
    OFF,

    /** Records, and saves its data for the other devices after each change. */
    MAIN,

    /** Shows the data of the main phone, and changes nothing. */
    VIEWER,
}

/** The [fileAtUtcMs] is the time of the file that was last saved or loaded. */
data class SyncState(
    val role: SyncRole = SyncRole.OFF,
    val folder: Uri? = null,
    val folderName: String = "",
    val fileAtUtcMs: Long? = null,
    val problem: String? = null,
    val isBusy: Boolean = false,
)

/**
 * Keeps other devices up to date with the main phone through one file in a folder. Another app, such as Syncthing,
 * copies the folder between them. The role belongs to this device, so it is kept apart from the app settings, which
 * are part of the file.
 */
object DeviceSync {
    private const val TAG = "DeviceSync"
    private const val WORK_NAME = "device-sync"
    private const val ROLE = "role"
    private const val FOLDER = "folder"
    private const val FOLDER_NAME = "folderName"
    private const val FILE_AT = "fileAtUtcMs"
    private const val PROBLEM = "problem"

    /** On the main phone, what is in the file. */
    private const val FINGERPRINT = "fingerprint"

    /** On a viewer, which file was loaded, and by which version of the app. */
    private const val LOADED_FILE = "loadedFile"
    private const val LOADED_BY = "loadedBy"

    private val mutex = Mutex()
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    val isViewer: Boolean get() = _state.value.role == SyncRole.VIEWER

    private fun preferences(context: Context) = context.getSharedPreferences("device-sync", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val preferences = preferences(context)
        _state.update { before ->
            SyncState(
                role = SyncRole.entries.firstOrNull { it.name == preferences.getString(ROLE, null) } ?: SyncRole.OFF,
                folder = preferences.getString(FOLDER, null)?.toUri(),
                folderName = preferences.getString(FOLDER_NAME, null).orEmpty(),
                fileAtUtcMs = preferences.getLong(FILE_AT, 0L).takeIf { it > 0L },
                problem = preferences.getString(PROBLEM, null),
                isBusy = before.isBusy,
            )
        }
    }

    /** Gives this device a [role] with the file in [folder]. */
    suspend fun enable(context: Context, role: SyncRole, folder: Uri) = withContext(Dispatchers.IO) {
        mutex.withLock {
            context.contentResolver.takePersistableUriPermission(folder, FOLDER_ACCESS)
            _state.value.folder?.takeIf { it != folder }?.let { release(context, it) }
            val name = SafFiles.displayName(context, documentUri(folder)) ?: "Chosen folder"
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            preferences(context).edit(commit = true) {
                clear()
                putString(ROLE, role.name)
                putString(FOLDER, folder.toString())
                putString(FOLDER_NAME, name)
            }
            load(context)
        }
    }

    /** All data stays, here and in the folder. */
    suspend fun disable(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            _state.value.folder?.let { release(context, it) }
            preferences(context).edit(commit = true) { clear() }
            load(context)
        }
    }

    private fun release(context: Context, folder: Uri) {
        if (folder == AutoBackup.state.value.folder) return
        try {
            context.contentResolver.releasePersistableUriPermission(folder, FOLDER_ACCESS)
        } catch (error: SecurityException) {
            Log.w(TAG, "Access to the folder was already gone", error)
        }
    }

    /** Saves the file soon. Several changes in a row, such as those after a trip, are saved together. */
    fun saveSoon(context: Context) {
        if (_state.value.role != SyncRole.MAIN) return
        val request = OneTimeWorkRequestBuilder<DeviceSyncWorker>().setInitialDelay(20, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /** Saves the file of the main phone if anything has changed since the last time. Returns whether that worked. */
    suspend fun save(context: Context, repository: WheelRepository): Boolean = run(context, SyncRole.MAIN, "Could not save the file") { folder, directory ->
        val zip = File(directory, SyncFile.NAME)
        if (repository.exportBackup(zip).manifest.counts.trips == 0) throw IOException("There are no trips yet")
        val fingerprint = SyncFile.open(zip).use { it.fingerprint() }
        val before = findFile(context, folder)
        val preferences = preferences(context)
        if (before != null && before.size > 0L && preferences.getString(FINGERPRINT, null) == fingerprint) return@run
        // Without it, a file that stays half written is written again.
        preferences.edit(commit = true) { remove(FINGERPRINT) }
        val target = before?.uri
            ?: DocumentsContract.createDocument(context.contentResolver, documentUri(folder), "application/zip", SyncFile.NAME)
            ?: throw IOException("The folder does not accept new files")
        SafFiles.overwrite(context, target, zip)
        preferences.edit(commit = true) {
            putString(FINGERPRINT, fingerprint)
            putLong(FILE_AT, System.currentTimeMillis())
        }
    }

    /** Loads the file of the main phone if it is another one than the last time. Returns whether that worked. */
    suspend fun load(context: Context, repository: WheelRepository): Boolean = run(context, SyncRole.VIEWER, "Could not load the file") { folder, directory ->
        val file = findFile(context, folder) ?: throw IOException("“${SyncFile.NAME}” is not in this folder yet")
        val key = "${file.modifiedAtUtcMs}/${file.size}"
        val preferences = preferences(context)
        // A newer version of the app may understand more of the same file.
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val isSameVersion = preferences.getLong(LOADED_BY, 0L) == version
        if (isSameVersion && preferences.getString(LOADED_FILE, null) == key) return@run
        val copy = SafFiles.copyToTempFile(context, file.uri, directory)
        repository.importSynced(copy, readsAll = !isSameVersion)
        preferences.edit(commit = true) {
            putString(LOADED_FILE, key)
            putLong(LOADED_BY, version)
            putLong(FILE_AT, file.modifiedAtUtcMs)
        }
    }

    /** Runs one [job] at a time if this device has the [role], to its end even if the page closes, and notes down what went wrong. */
    private suspend fun run(context: Context, role: SyncRole, failure: String, job: suspend (Uri, File) -> Unit): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        mutex.withLock {
            val folder = _state.value.folder
            if (_state.value.role != role || folder == null) return@withLock true
            _state.update { it.copy(isBusy = true) }
            val directory = File(context.cacheDir, "device-sync-${System.nanoTime()}").apply { mkdirs() }
            val problem = try {
                job(folder, directory)
                null
            } catch (error: Exception) {
                Log.w(TAG, failure, error)
                "$failure: ${reason(error)}"
            } finally {
                directory.deleteRecursively()
                _state.update { it.copy(isBusy = false) }
            }
            preferences(context).edit { putString(PROBLEM, problem) }
            load(context)
            problem == null
        }
    }

    private fun reason(error: Exception): String = when (error) {
        is SecurityException, is IllegalArgumentException -> "the folder is gone, choose it again"
        is IOException, is WheelFormatException -> error.message?.replaceFirstChar { it.lowercase() } ?: "unknown reason"
        else -> error.message ?: "unknown reason"
    }

    private class FoundFile(val uri: Uri, val modifiedAtUtcMs: Long, val size: Long)

    private fun findFile(context: Context, folder: Uri): FoundFile? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE)
        val cursor = context.contentResolver.query(children, columns, null, null, null) ?: throw IOException("The folder can’t be read")
        return cursor.use {
            while (it.moveToNext()) {
                if (it.getString(0) != SyncFile.NAME) continue
                return@use FoundFile(DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(1)), it.getLong(2), it.getLong(3))
            }
            null
        }
    }

    private const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    private fun documentUri(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
}

class DeviceSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        // The trip that is being recorded saves the file again at its end.
        if (RecordingController.status.value.isRecording) return Result.retry()
        val repository = (applicationContext as WheelApplication).repository
        return when {
            DeviceSync.save(applicationContext, repository) -> Result.success()
            runAttemptCount < 5 -> Result.retry()
            else -> Result.failure()
        }
    }
}
