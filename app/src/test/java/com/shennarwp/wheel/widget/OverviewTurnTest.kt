package com.shennarwp.wheel.widget

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class OverviewTurnTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun goesOnWithEveryHourAndUnlock() {
        OverviewWidget.changeWithUnlocking(app)
        val first = OverviewWidget.turn(app, 0L)
        assertEquals(first, OverviewWidget.turn(app, HOUR_MS - 1))
        assertEquals(first + 1, OverviewWidget.turn(app, HOUR_MS))
        repeat(2) { app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT)) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(first + 2, OverviewWidget.turn(app, 0L))
    }

    private companion object {
        const val HOUR_MS = 60 * 60 * 1000L
    }
}
