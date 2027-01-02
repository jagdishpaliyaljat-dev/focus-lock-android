package com.focuslock.presentation.viewmodel

import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Settings
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.security.FocusModePrefs
import com.focuslock.service.security.SecurityStateStore
import io.mockk.every
import io.mockk.mockk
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
import java.time.LocalDate

class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiStateHandlesNonEmptyRepositoryDailyCountsWithoutClassCastException() = runTest {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)

        val ruleRepository = mockk<RuleRepository>()
        val settingsRepository = mockk<SettingsRepository>()
        val blockLogRepository = mockk<BlockLogRepository>()
        val blockingStateStore = mockk<BlockingStateStore>()
        val securityStateStore = mockk<SecurityStateStore>()

        every { ruleRepository.getEnabledRules() } returns flowOf(emptyList())
        every { settingsRepository.getSettings() } returns flowOf(Settings())
        every { blockLogRepository.getDailyCounts(30) } returns flowOf(
            listOf(
                BlockLogRepository.DailyCount(day = today.toString(), count = 3),
                BlockLogRepository.DailyCount(day = yesterday.toString(), count = 1)
            )
        )
        every { blockingStateStore.activeRuleCount } returns MutableStateFlow(1)
        every { blockingStateStore.locationActiveRuleIdsFlow } returns MutableStateFlow(setOf("rule-1"))
        every { blockingStateStore.quickFocusRemainingMin } returns MutableStateFlow(0)
        every { blockingStateStore.focusModePrefs } returns FocusModePrefs(quickFocusMinutes = 25)
        every { securityStateStore.focusModePrefsFlow } returns flowOf(FocusModePrefs(quickFocusMinutes = 25))
        every { securityStateStore.tapTimerStateFlow } returns flowOf(com.focuslock.service.study.TapTimerState())

        val vm = HomeViewModel(
            ruleRepository = ruleRepository,
            settingsRepository = settingsRepository,
            blockLogRepository = blockLogRepository,
            blockingStateStore = blockingStateStore,
            securityStateStore = securityStateStore
        )

        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.streakDays)
        assertTrue(state.isFocusActive)
        assertEquals(1, state.activeRuleCount)
        assertEquals(setOf("rule-1"), state.locationActiveIds)

        collector.cancel()
    }
}
