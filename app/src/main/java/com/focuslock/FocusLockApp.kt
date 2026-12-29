package com.focuslock

import android.app.Application
import android.content.Context
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.util.CrashReporter
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class FocusLockApp : Application() {

    @Inject lateinit var blockingStateStore: dagger.Lazy<BlockingStateStore>

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        CrashReporter.install(base)
    }

    override fun onCreate() {
        super.onCreate()
        if (CrashReporter.isCrashProcess(this)) return

        CrashReporter.install(this)

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // Start in-memory rule snapshot for fast blocking decisions.
        blockingStateStore.get().start()
    }
}
