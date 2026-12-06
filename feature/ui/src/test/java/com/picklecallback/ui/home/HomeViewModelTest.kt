package com.picklecallback.ui.home

import com.picklecallback.domain.rules.ScheduleEvaluator
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.AppSettings
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.SkipReason
import com.picklecallback.ui.FakeCallbackLogRepository
import com.picklecallback.ui.FakeScheduleRepository
import com.picklecallback.ui.FakeSettingsRepository
import com.picklecallback.ui.FakeTimeProvider
import com.picklecallback.ui.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun autoReplyOff_showsOffStatus() = runTest {
        val settingsRepo = FakeSettingsRepository(AppSettings(autoReplyEnabled = false))
        val viewModel = HomeViewModel(
            settingsRepository = settingsRepo,
            scheduleRepository = FakeScheduleRepository(),
            callbackLogRepository = FakeCallbackLogRepository(),
            timeProvider = FakeTimeProvider(),
            scheduleEvaluator = ScheduleEvaluator(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.autoReplyEnabled)
        assertEquals(ActiveStatusType.OFF, state.activeStatusType)
        assertNull(state.activeScheduleLabel)
        collectJob.cancel()
    }

    @Test
    fun autoReplyOn_withoutScheduleMode_showsAlwaysActive() = runTest {
        val settingsRepo = FakeSettingsRepository(
            AppSettings(autoReplyEnabled = true, scheduleModeEnabled = false),
        )
        val viewModel = HomeViewModel(
            settingsRepository = settingsRepo,
            scheduleRepository = FakeScheduleRepository(),
            callbackLogRepository = FakeCallbackLogRepository(),
            timeProvider = FakeTimeProvider(),
            scheduleEvaluator = ScheduleEvaluator(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(ActiveStatusType.ALWAYS_ACTIVE, viewModel.uiState.value.activeStatusType)
        collectJob.cancel()
    }

    @Test
    fun scheduleModeOn_insideActiveWindow_showsActiveScheduleLabel() = runTest {
        val settingsRepo = FakeSettingsRepository(
            AppSettings(autoReplyEnabled = true, scheduleModeEnabled = true),
        )
        val scheduleRepo = FakeScheduleRepository(
            listOf(
                ActiveSchedule(
                    id = 1L,
                    label = "수업 시간",
                    daysOfWeekMask = ActiveSchedule.MONDAY_BIT,
                    startMinute = 540, // 09:00
                    endMinute = 660, // 11:00
                    enabled = true,
                ),
            ),
        )
        val timeProvider = FakeTimeProvider(dayOfWeekIso = 1, minuteOfDay = 600) // Mon 10:00

        val viewModel = HomeViewModel(
            settingsRepository = settingsRepo,
            scheduleRepository = scheduleRepo,
            callbackLogRepository = FakeCallbackLogRepository(),
            timeProvider = timeProvider,
            scheduleEvaluator = ScheduleEvaluator(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(ActiveStatusType.SCHEDULE_ACTIVE, viewModel.uiState.value.activeStatusType)
        assertEquals("수업 시간", viewModel.uiState.value.activeScheduleLabel)

        // Move time outside schedule and refresh
        timeProvider.minuteOfDay = 700 // 11:40
        viewModel.refreshStatus()
        advanceUntilIdle()

        assertEquals(
            ActiveStatusType.WAITING_OUTSIDE_SCHEDULE,
            viewModel.uiState.value.activeStatusType,
        )
        assertNull(viewModel.uiState.value.activeScheduleLabel)
        collectJob.cancel()
    }

    @Test
    fun recentLogs_filtersBy24hCutoff_andMapsKoreanReasons() = runTest {
        val now = 2_000_000_000_000L
        val withinWindow = now - 60_000L
        val expired = now - DefaultTemplates.LOG_RETENTION_MILLIS - 1_000L

        val logRepo = FakeCallbackLogRepository(
            listOf(
                CallbackLog(
                    id = 1L,
                    callLogId = 101L,
                    maskedNumber = "010-****-1111",
                    occurredAt = withinWindow,
                    status = CallbackStatus.SKIPPED,
                    reason = SkipReason.SAVED_CONTACT.name,
                    createdAt = withinWindow,
                ),
                CallbackLog(
                    id = 2L,
                    callLogId = 102L,
                    maskedNumber = "010-****-2222",
                    occurredAt = expired,
                    status = CallbackStatus.SENT,
                    reason = null,
                    createdAt = expired,
                ),
            ),
        )
        val timeProvider = FakeTimeProvider(
            currentNowMillis = now,
            formattedTime = "14:25",
        )

        val viewModel = HomeViewModel(
            settingsRepository = FakeSettingsRepository(),
            scheduleRepository = FakeScheduleRepository(),
            callbackLogRepository = logRepo,
            timeProvider = timeProvider,
            scheduleEvaluator = ScheduleEvaluator(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertEquals(now - DefaultTemplates.LOG_RETENTION_MILLIS, logRepo.observedCutoffs.first())
        val logs = viewModel.uiState.value.recentLogs
        assertEquals(1, logs.size)
        assertEquals("010-****-1111", logs.first().maskedNumber)
        assertEquals("14:25", logs.first().timeText)
        assertEquals("저장된 연락처 제외", logs.first().reasonText)
        collectJob.cancel()
    }

    @Test
    fun toggleAutoReply_persistsNewState() = runTest {
        val settingsRepo = FakeSettingsRepository(AppSettings(autoReplyEnabled = false))
        val viewModel = HomeViewModel(
            settingsRepository = settingsRepo,
            scheduleRepository = FakeScheduleRepository(),
            callbackLogRepository = FakeCallbackLogRepository(),
            timeProvider = FakeTimeProvider(),
            scheduleEvaluator = ScheduleEvaluator(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.toggleAutoReply(true)
        advanceUntilIdle()

        assertTrue(settingsRepo.getSettings().autoReplyEnabled)
        assertTrue(viewModel.uiState.value.autoReplyEnabled)
        collectJob.cancel()
    }
}
