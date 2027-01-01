package com.shennarwp.wheel.recording

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.shennarwp.wheel.WheelApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Looks up addresses, the ETA and more for a trip that is already saved, as soon as there is a connection. */
class TripLookupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val tripId = inputData.getString(TRIP_ID) ?: return Result.failure()
        val isComplete = try {
            (applicationContext as WheelApplication).repository.lookups.lookUpRecordedTrip(tripId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not look up the recorded trip", error)
            false
        }
        return when {
            isComplete -> Result.success()
            runAttemptCount < MAX_ATTEMPTS - 1 -> Result.retry()
            // The daily lookup goes on with what is still missing.
            else -> Result.failure()
        }
    }

    companion object {
        private const val TAG = "TripLookupWorker"
        private const val TRIP_ID = "tripId"
        private const val MAX_ATTEMPTS = 3

        fun enqueue(context: Context, tripId: String) {
            val request = OneTimeWorkRequestBuilder<TripLookupWorker>()
                .setInputData(workDataOf(TRIP_ID to tripId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .apply {
                    // Before Android 12 this would need a notification of its own.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    }
                }
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("trip-lookup-$tripId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
