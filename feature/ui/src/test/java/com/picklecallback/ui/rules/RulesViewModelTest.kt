package com.picklecallback.ui.rules

import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.ui.FakeExclusionRepository
import com.picklecallback.ui.FakeScheduleRepository
import com.picklecallback.ui.FakeSettingsRepository
import com.picklecallback.ui.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RulesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun addExcludedNumber_validatesAndNormalizesPhoneNumber() = runTest {
        val exclusionRepo = FakeExclusionRepository()
        val viewModel = RulesViewModel(
            settingsRepository = FakeSettingsRepository(),
            scheduleRepository = FakeScheduleRepository(),
            exclusionRepository = exclusionRepo,
            phoneNormalizer = PhoneNormalizer(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        assertFalse(viewModel.addExcludedNumber("", "빈 번호"))
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.exclusionInputError)

        assertFalse(viewModel.addExcludedNumber("123", "짧은 번호"))
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.exclusionInputError)

        assertFalse(viewModel.addExcludedNumber("02-123-4567", "유선 번호"))
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.exclusionInputError)

        assertTrue(viewModel.addExcludedNumber("+82 10-1234-5678", "가족"))
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.exclusionInputError)
        assertEquals(1, viewModel.uiState.value.excludedNumbers.size)
        val saved = viewModel.uiState.value.excludedNumbers.first()
        assertEquals("01012345678", saved.normalizedNumber)
        assertEquals("010-1234-5678", saved.formattedNumber)
        assertEquals("가족", saved.memo)

        viewModel.deleteExcludedNumber(saved.id)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.excludedNumbers.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun scheduleCrudAndValidation_worksProperly() = runTest {
        val scheduleRepo = FakeScheduleRepository()
        val viewModel = RulesViewModel(
            settingsRepository = FakeSettingsRepository(),
            scheduleRepository = scheduleRepo,
            exclusionRepository = FakeExclusionRepository(),
            phoneNormalizer = PhoneNormalizer(),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Invalid: no days selected
        assertFalse(
            viewModel.upsertSchedule(
                ActiveSchedule(
                    label = "빈 요일",
                    daysOfWeekMask = 0,
                    startMinute = 540,
                    endMinute = 660,
                ),
            ),
        )
        // Invalid: start == end
        assertFalse(
            viewModel.upsertSchedule(
                ActiveSchedule(
                    label = "동일 시각",
                    daysOfWeekMask = ActiveSchedule.MONDAY_BIT,
                    startMinute = 540,
                    endMinute = 540,
                ),
            ),
        )

        // Valid schedule
        assertTrue(
            viewModel.upsertSchedule(
                ActiveSchedule(
                    label = "수업 시간",
                    daysOfWeekMask = ActiveSchedule.WEEKDAYS_MASK,
                    startMinute = 540,
                    endMinute = 720,
                ),
            ),
        )
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.schedules.size)
        val created = viewModel.uiState.value.schedules.first()
        assertEquals("수업 시간", created.label)
        assertTrue(created.enabled)

        viewModel.toggleScheduleEnabled(created.id, false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.schedules.first().enabled)

        viewModel.deleteSchedule(created.id)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.schedules.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun toggles_updateSettingsRepository() = runTest {
        val settingsRepo = FakeSettingsRepository()
        val viewModel = RulesViewModel(
            settingsRepository = settingsRepo,
            scheduleRepository = FakeScheduleRepository(),
            exclusionRepository = FakeExclusionRepository(),
            phoneNormalizer = PhoneNormalizer(),
        )

        viewModel.setScheduleModeEnabled(true)
        viewModel.setExcludeSavedContacts(false)
        viewModel.setIncludeRejectedCalls(true)
        advanceUntilIdle()

        val settings = settingsRepo.getSettings()
        assertTrue(settings.scheduleModeEnabled)
        assertFalse(settings.excludeSavedContacts)
        assertTrue(settings.includeRejectedCalls)
    }

    @Test
    fun scheduleFormatting_formatsDaysAndOvernightRange() {
        assertEquals("매일", ScheduleFormatting.formatDaysMask(ActiveSchedule.ALL_DAYS_MASK))
        assertEquals("평일 (월~금)", ScheduleFormatting.formatDaysMask(ActiveSchedule.WEEKDAYS_MASK))
        assertEquals("주말 (토·일)", ScheduleFormatting.formatDaysMask(ActiveSchedule.WEEKEND_MASK))
        assertEquals(
            "월·수·금",
            ScheduleFormatting.formatDaysMask(
                ActiveSchedule.MONDAY_BIT or ActiveSchedule.WEDNESDAY_BIT or ActiveSchedule.FRIDAY_BIT,
            ),
        )
        assertEquals("09:00 ~ 12:30", ScheduleFormatting.formatTimeRange(540, 750))
        assertEquals("22:00 ~ 익일 02:00", ScheduleFormatting.formatTimeRange(1320, 120))
    }
}
