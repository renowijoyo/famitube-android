package com.famitube.app

import android.app.Application
import com.famitube.app.data.local.ParentalPreferences
import com.famitube.app.data.repository.FamiTubeRepository
import com.famitube.app.util.CrashReporter

class FamiTubeApp : Application() {

    lateinit var preferences: ParentalPreferences
        private set

    lateinit var repository: FamiTubeRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = ParentalPreferences(this)
        CrashReporter.init(this, preferences)
        repository = FamiTubeRepository(preferences)
        CrashReporter.dispatchPendingCrashReports(this, repository)
    }
}
