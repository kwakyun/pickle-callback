package com.picklecallback.ui.message

import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.domain.rules.SmsLengthChecker
import com.picklecallback.domain.usecase.BuildPicklePromptUseCase
import com.picklecallback.model.AppSettings
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.InstalledAppInfo
import com.picklecallback.ui.FakeCallbackHandoffStrategy
import com.picklecallback.ui.FakeInstalledAppProvider
import com.picklecallback.ui.FakeSettingsRepository
import com.picklecallback.ui.FakeTimeProvider
import com.picklecallback.ui.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MessageViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
        appProvider: FakeInstalledAppProvider = FakeInstalledAppProvider(),
        handoff: FakeCallbackHandoffStrategy = FakeCallbackHandoffStrategy(),
        timeProvider: FakeTimeProvider = FakeTimeProvider(formattedTime = "14:25"),
    ): MessageViewModel {
        return MessageViewModel(
            settingsRepository = settingsRepo,
            installedAppProvider = appProvider,
            callbackHandoffStrategy = handoff,
            buildPicklePromptUseCase = BuildPicklePromptUseCase(PhoneNormalizer(), timeProvider),
            smsLengthChecker = SmsLengthChecker(),
            timeProvider = timeProvider,
        )
    }

    @Test
    fun smsDraftOver70Chars_marksOverLimitAndUpdatesSegments() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSmsOverLimit)
        assertEquals(DefaultTemplates.DEFAULT_SMS_TEMPLATE.length, viewModel.uiState.value.smsLength)

        val longText = "가".repeat(75)
        viewModel.onSmsDraftChanged(longText)

        assertEquals(75, viewModel.uiState.value.smsLength)
        assertTrue(viewModel.uiState.value.isSmsOverLimit)
        assertTrue(viewModel.uiState.value.smsSegmentCount >= 2)
        assertTrue(viewModel.uiState.value.hasUnsavedSmsChanges)
    }

    @Test
    fun saveAndResetSmsTemplate_updatesRepositoryAndState() = runTest {
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(settingsRepo = settingsRepo)
        advanceUntilIdle()

        val customSms = "회의 중이라 전화를 받지 못했습니다. 곧 피클 AI가 연락드리겠습니다."
        viewModel.onSmsDraftChanged(customSms)
        viewModel.saveSmsTemplate()
        advanceUntilIdle()

        assertEquals(customSms, settingsRepo.getSettings().smsTemplate)
        assertFalse(viewModel.uiState.value.hasUnsavedSmsChanges)

        viewModel.resetSmsTemplate()
        advanceUntilIdle()

        assertEquals(DefaultTemplates.DEFAULT_SMS_TEMPLATE, settingsRepo.getSettings().smsTemplate)
        assertEquals(DefaultTemplates.DEFAULT_SMS_TEMPLATE, viewModel.uiState.value.smsDraft)
    }

    @Test
    fun promptDraft_updatesLiveSamplePreview() = runTest {
        val viewModel = createViewModel(
            timeProvider = FakeTimeProvider(formattedTime = "15:30"),
        )
        advanceUntilIdle()

        viewModel.onPromptDraftChanged("번호={phone}, 시각={missed_time}")

        assertEquals("번호=010-0000-0000, 시각=15:30", viewModel.uiState.value.promptPreview)
    }

    @Test
    fun selectPickleApp_resolvesLabelAndPersistsPackage() = runTest {
        val pickleApp = InstalledAppInfo(packageName = "ai.pickle.app", label = "피클")
        val settingsRepo = FakeSettingsRepository(AppSettings(picklePackageName = ""))
        val viewModel = createViewModel(
            settingsRepo = settingsRepo,
            appProvider = FakeInstalledAppProvider(listOf(pickleApp)),
        )
        advanceUntilIdle()

        viewModel.selectPickleApp(pickleApp)
        advanceUntilIdle()

        assertEquals("ai.pickle.app", settingsRepo.getSettings().picklePackageName)
        assertEquals("피클", viewModel.uiState.value.selectedPickleAppLabel)
    }

    @Test
    fun sendTestNotification_triggersHandoffWithTestFlagAndSamplePhone() = runTest {
        val handoff = FakeCallbackHandoffStrategy()
        val timeProvider = FakeTimeProvider(
            currentNowMillis = 1_750_000_000_000L,
            formattedTime = "09:45",
        )
        val viewModel = createViewModel(
            handoff = handoff,
            timeProvider = timeProvider,
        )
        advanceUntilIdle()

        viewModel.sendTestNotification()
        advanceUntilIdle()

        assertEquals(1, handoff.calls.size)
        val recorded = handoff.calls.first()
        assertTrue(recorded.isTest)
        assertEquals("010-****-0000", recorded.maskedNumber)
        assertEquals(1_750_000_000_000L, recorded.occurredAtMillis)
        assertTrue(recorded.prompt.contains("010-0000-0000"))
        assertTrue(recorded.prompt.contains("09:45"))
    }
}
