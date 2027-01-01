package com.shennarwp.wheel.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.edit
import com.shennarwp.wheel.core.recording.LookupTries
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex

/** Looks up what trips are missing when the app is opened, once a day. */
object DailyLookup {
    private const val NAME = "daily-lookup"
    private const val DAY = "day"
    private val mutex = Mutex()

    suspend fun run(context: Context, repository: WheelRepository) {
        if (!mutex.tryLock()) return
        try {
            val preferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            val today = LocalDate.now().toString()
            if (preferences.getString(DAY, null) == today || !isOnline(context)) return
            val tries = LookupTries({ preferences.getInt(it, 0) }, { key, count -> preferences.edit { putInt(key, count) } })
            // Without a connection until the end, the next opening tries again.
            if (repository.lookups.lookUpMissingDaily(AutomaticLookup(tries) { isOnline(context) })) preferences.edit { putString(DAY, today) }
        } finally {
            mutex.unlock()
        }
    }

    private fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}
