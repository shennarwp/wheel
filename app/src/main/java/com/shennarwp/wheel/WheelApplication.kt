package com.shennarwp.wheel

import android.app.Application
import com.shennarwp.wheel.data.WheelRepository
import java.io.File

class WheelApplication : Application() {
    lateinit var repository: WheelRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = WheelRepository(File(filesDir, "wheel"))
    }
}
