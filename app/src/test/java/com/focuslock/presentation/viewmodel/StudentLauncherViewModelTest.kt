package com.focuslock.presentation.viewmodel

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.service.blocking.AppLaunchTracker
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.blocking.UsageLimitChecker
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.FocusModePrefs
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.security.StudentLauncherPrefs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies that StudentLauncherViewModel hides and automatically restores apps
 * whenever BlockingStateStore emits a new blockingStateVersion (even if activeRuleCount
 * stays unchanged or schedule/location flips in real time).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class StudentLauncherViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun resolveInfoFor(pkg: String, label: String, pm: PackageManager): ResolveInfo {
        val appInfo = ApplicationInfo().apply { packageName = pkg }
        val actInfo = ActivityInfo().apply {
            packageName = pkg
            applicationInfo = appInfo
        }
        every { pm.getApplicationLabel(appInfo) } returns label
        return ResolveInfo().apply { activityInfo = actInfo }
    }

    @Test
    fun blockingStateVersionChangeDynamicallyHidesAndRestoresPinnedApp() = runTest(testDispatcher) {
        val pm = mockk<PackageManager>(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        every { context.packageManager } returns pm
        every { context.packageName } returns "com.focuslock"

        val insta = resolveInfoFor("com.instagram.android", "Instagram", pm)
        val keep = resolveInfoFor("com.google.android.keep", "Keep Notes", pm)
        every { pm.queryIntentActivities(any(), PackageManager.MATCH_ALL) } returns listOf(insta, keep)
        every { pm.resolveActivity(any(), PackageManager.MATCH_DEFAULT_ONLY) } returns null

        val blockedSet = mutableSetOf<String>()
        val versionFlow = MutableStateFlow(0L)
        val activeRuleCountFlow = MutableStateFlow(1)
        val allowlistInfoFlow = MutableStateFlow<Pair<String, Int>?>(null)
        val statusSummaryFlow = MutableStateFlow<String?>(null)
        val unlockHintFlow = MutableStateFlow<String?>(null)
        val quickFocusFlow = MutableStateFlow(0)

        val blockingStateStore = mockk<BlockingStateStore>()
        every { blockingStateStore.blockingStateVersion } returns versionFlow
        every { blockingStateStore.activeRuleCount } returns activeRuleCountFlow
        every { blockingStateStore.allowlistInfoFlow } returns allowlistInfoFlow
        every { blockingStateStore.activeStatusSummary } returns statusSummaryFlow
        every { blockingStateStore.nextUnlockHint } returns unlockHintFlow
        every { blockingStateStore.quickFocusRemainingMin } returns quickFocusFlow
        every { blockingStateStore.isBlocked(any()) } answers { firstArg<String>() in blockedSet }
        every { blockingStateStore.refresh() } just runs

        val securityStateStore = mockk<SecurityStateStore>()
        every { securityStateStore.focusModePrefsFlow } returns flowOf(FocusModePrefs())
        every { securityStateStore.studentLauncherPrefsFlow } returns flowOf(
            StudentLauncherPrefs(
                pinnedPackages = listOf("com.google.android.keep", "com.instagram.android"),
                hideBlockedInDrawer = false // Must still be strictly hidden while rule is active!
            )
        )
        every { securityStateStore.studySessionsFlow } returns flowOf(emptyList())

        val blockLogRepository = mockk<BlockLogRepository>()
        every { blockLogRepository.getDailyCounts(30) } returns flowOf(emptyList())

        val usageLimitChecker = mockk<UsageLimitChecker>()
        every { usageLimitChecker.isLimitExceeded(any(), any()) } returns false

        val appLaunchTracker = mockk<AppLaunchTracker>()
        every { appLaunchTracker.getAllTodayCounts() } returns emptyMap()

        val locationStateRefresher = mockk<LocationStateRefresher>(relaxed = true)

        val vm = StudentLauncherViewModel(
            context = context,
            blockingStateStore = blockingStateStore,
            securityStateStore = securityStateStore,
            blockLogRepository = blockLogRepository,
            usageLimitChecker = usageLimitChecker,
            appLaunchTracker = appLaunchTracker,
            locationStateRefresher = locationStateRefresher
        )

        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        // Wait for Dispatchers.IO inside refreshApps() to publish installed apps on JVM.
        val deadline = System.currentTimeMillis() + 3_000L
        while (vm.uiState.value.homeApps.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(15)
            advanceUntilIdle()
        }

        // Initially unlocked: both pinned apps visible on Home & Drawer.
        assertEquals(
            listOf("com.google.android.keep", "com.instagram.android"),
            vm.uiState.value.homeApps.map { it.packageName }
        )

        // Enter 25m zone -> Instagram blocked while activeRuleCount stays 1!
        blockedSet.add("com.instagram.android")
        statusSummaryFlow.value = "LIBRARY"
        unlockHintFlow.value = "Leave Library to unlock"
        versionFlow.value = 1L
        advanceUntilIdle()

        assertTrue(vm.uiState.value.strictHideLocked)
        assertEquals(listOf("com.google.android.keep"), vm.uiState.value.homeApps.map { it.packageName })
        assertTrue(vm.uiState.value.drawerApps.none { it.packageName == "com.instagram.android" })
        assertEquals(1, vm.uiState.value.hiddenBlockedCount)

        // Leave 25m zone -> Instagram automatically reappears at index 1!
        blockedSet.clear()
        activeRuleCountFlow.value = 0
        statusSummaryFlow.value = null
        unlockHintFlow.value = null
        versionFlow.value = 2L
        advanceUntilIdle()

        assertFalse(vm.uiState.value.strictHideLocked)
        assertEquals(
            listOf("com.google.android.keep", "com.instagram.android"),
            vm.uiState.value.homeApps.map { it.packageName }
        )
        assertEquals(0, vm.uiState.value.hiddenBlockedCount)

        collector.cancel()
    }
}
