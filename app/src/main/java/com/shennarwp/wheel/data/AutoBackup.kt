package com.shennarwp.wheel.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.storage.AutoBackupFiles
import com.shennarwp.wheel.recording.RecordingController
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Automatic backup is on while there is a [folder]. */
data class AutoBackupState(
    val folder: Uri? = null,
    val folderName: String = "",
    val lastSavedAtUtcMs: Long? = null,
    val hasFailed: Boolean = false,
)

/**
 * Saves a backup every week to a folder the user has chosen. The folder belongs to this phone, so it is kept apart
 * from the app settings, which are part of the backups.
 */
object AutoBackup {
    private const val TAG = "AutoBackup"
    private const val WORK_NAME = "auto-backup"
    private const val FOLDER = "folder"
    private const val FOLDER_NAME = "folderName"
    private const val LAST_SAVED = "lastSavedAtUtcMs"
    private const val HAS_FAILED = "hasFailed"
    private const val UNFINISHED = "unfinished"
    private const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    private val _state = MutableStateFlow(AutoBackupState())
    val state: StateFlow<AutoBackupState> = _state.asStateFlow()

    private fun preferences(context: Context) = context.getSharedPreferences("auto-backup", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val preferences = preferences(context)
        _state.value = AutoBackupState(
            folder = preferences.getString(FOLDER, null)?.toUri(),
            folderName = preferences.getString(FOLDER_NAME, null).orEmpty(),
            lastSavedAtUtcMs = preferences.getLong(LAST_SAVED, 0L).takeIf { it > 0L },
            hasFailed = preferences.getBoolean(HAS_FAILED, false),
        )
    }

    /** Starts saving to [folder], with the first backup right away. */
    suspend fun enable(context: Context, folder: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.takePersistableUriPermission(folder, FOLDER_ACCESS)
        _state.value.folder?.takeIf { it != folder }?.let { release(context, it) }
        val name = SafFiles.displayName(context, documentUri(folder)) ?: "Chosen folder"
        preferences(context).edit {
            clear()
            putString(FOLDER, folder.toString())
            putString(FOLDER_NAME, name)
        }
        load(context)
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    /** Stops saving. Backups that are already in the folder stay there. */
    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        _state.value.folder?.let { release(context, it) }
        preferences(context).edit { clear() }
        load(context)
    }

    private fun release(context: Context, folder: Uri) {
        if (folder == DeviceSync.state.value.folder) return
        try {
            context.contentResolver.releasePersistableUriPermission(folder, FOLDER_ACCESS)
        } catch (error: SecurityException) {
            Log.w(TAG, "Access to the backup folder was already gone", error)
        }
    }

    /** Saves one backup and removes the oldest ones. Returns whether that worked. */
    internal suspend fun save(context: Context, repository: WheelRepository): Boolean = withContext(Dispatchers.IO) {
        val folder = _state.value.folder ?: return@withContext true
        val directory = File(context.cacheDir, "auto-backup-${System.nanoTime()}").apply { mkdirs() }
        val saved = try {
            deleteUnfinished(context)
            val zip = File(directory, "wheel-backup.zip")
            repository.exportBackup(zip)
            write(context, folder, zip)
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not save the backup", error)
            false
        } finally {
            directory.deleteRecursively()
        }
        // The user may have chosen another folder, or none, in the meantime.
        if (_state.value.folder == folder) {
            preferences(context).edit {
                putBoolean(HAS_FAILED, !saved)
                if (saved) putLong(LAST_SAVED, System.currentTimeMillis())
            }
            load(context)
        }
        saved
    }

    private fun write(context: Context, folder: Uri, zip: File) {
        val resolver = context.contentResolver
        val target = DocumentsContract.createDocument(
            resolver,
            documentUri(folder),
            "application/zip",
            AutoBackupFiles.name(LocalDateTime.now()),
        ) ?: throw IOException("The folder does not accept new files")
        // Remembered so that half a backup is removed even if Android ends the app here.
        preferences(context).edit(commit = true) { putString(UNFINISHED, target.toString()) }
        try {
            SafFiles.writeFileToUri(context, target, zip)
        } catch (error: Exception) {
            deleteUnfinished(context)
            throw error
        }
        preferences(context).edit(commit = true) { remove(UNFINISHED) }
        try {
            deleteOutdated(context, folder, DocumentsContract.getDocumentId(target))
        } catch (error: Exception) {
            Log.w(TAG, "Could not remove old backups", error)
        }
    }

    private fun deleteUnfinished(context: Context) {
        val unfinished = preferences(context).getString(UNFINISHED, null)?.toUri() ?: return
        try {
            DocumentsContract.deleteDocument(context.contentResolver, unfinished)
        } catch (error: Exception) {
            Log.w(TAG, "Could not remove an unfinished backup", error)
        }
        preferences(context).edit(commit = true) { remove(UNFINISHED) }
    }

    private fun deleteOutdated(context: Context, folder: Uri, savedId: String) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val ids = mutableMapOf<String, String>()
        resolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) ids[cursor.getString(1) ?: continue] = cursor.getString(0)
        }
        val saved = ids.entries.firstOrNull { it.value == savedId }?.key ?: return
        AutoBackupFiles.outdated(ids.keys.toList(), saved).forEach { name ->
            DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(folder, ids.getValue(name)))
        }
    }

    private fun documentUri(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
}

class AutoBackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        // A running recording must not wait for the backup to finish reading.
        if (RecordingController.status.value.isRecording) return Result.retry()
        val repository = (applicationContext as WheelApplication).repository
        return when {
            AutoBackup.save(applicationContext, repository) -> Result.success()
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    private companion object {
        /** After these the backup waits for the next week. */
        const val MAX_ATTEMPTS = 8
    }
}
