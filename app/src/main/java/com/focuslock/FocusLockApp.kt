package com.focuslock

import android.app.Application
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.util.CrashReporter
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class FocusLockApp : Application() {

    @Inject lateinit var blockingStateStore: BlockingStateStore

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // Start in-memory rule snapshot for fast blocking decisions.
        blockingStateStore.start()
    }
}
