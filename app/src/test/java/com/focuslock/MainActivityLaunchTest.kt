package com.focuslock

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focuslock.presentation.ui.MainActivity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Launch smoke test on the JVM (Robolectric): verifies that MainActivity,
 * Hilt graph, Compose UI, Room and DataStore initialize without crashing.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, sdk = [33])
class MainActivityLaunchTest {

    @get:Rule
    var hiltRule = HiltAndroidRule(this)

    @Test
    fun mainActivityLaunchesWithoutCrash() {
        hiltRule.inject()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
                assertFalse("Activity should not finish during launch", activity.isFinishing)
            }
        }
    }
}
