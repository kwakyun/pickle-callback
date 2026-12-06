package com.picklecallback.ui.blackbox

import android.app.Application
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.domain.rules.ScheduleEvaluator
import com.picklecallback.domain.rules.SmsLengthChecker
import com.picklecallback.domain.usecase.BuildPicklePromptUseCase
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.AppSettings
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.ui.FakeCallbackHandoffStrategy
import com.picklecallback.ui.FakeCallbackLogRepository
import com.picklecallback.ui.FakeExclusionRepository
import com.picklecallback.ui.FakeInstalledAppProvider
import com.picklecallback.ui.FakeScheduleRepository
import com.picklecallback.ui.FakeSettingsRepository
import com.picklecallback.ui.FakeTimeProvider
import com.picklecallback.ui.home.HomeScreen
import com.picklecallback.ui.home.HomeViewModel
import com.picklecallback.ui.message.MessageScreen
import com.picklecallback.ui.message.MessageViewModel
import com.picklecallback.ui.rules.RulesScreen
import com.picklecallback.ui.rules.RulesViewModel
import com.picklecallback.ui.theme.PickleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * User-centric Compose UI Black-Box Tests across the 3 primary tabs:
 * - HomeScreen: status badge transitions ("꺼짐" -> "항상 동작 중") and 24-hour masked log display
 * - MessageScreen: 68/70 char counter, >70-char warning, default restore, and "테스트 알림 보내기"
 * - RulesScreen: invalid non-010 rejection vs valid 010 normalization & display
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE],
    qualifiers = "w412dp-h2400dp-xhdpi",
    application = Application::class,
)
class ComposeBlackBoxUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `HomeScreen renders OFF state, empty logs, and updates to active with masked logs`() {
        val settingsRepo = FakeSettingsRepository(AppSettings(autoReplyEnabled = false))
        val scheduleRepo = FakeScheduleRepository(
            listOf(
                ActiveSchedule(
                    id = 1L,
                    label = "수업 시간",
                    daysOfWeekMask = ActiveSchedule.ALL_DAYS_MASK,
                    startMinute = 9 * 60,
                    endMinute = 18 * 60,
                    enabled = true,
                ),
            ),
        )
        val now = 1_700_000_000_000L
        val logRepo = FakeCallbackLogRepository(
            listOf(
                CallbackLog(
                    id = 1L,
                    callLogId = 101L,
                    maskedNumber = "010-****-5678",
                    occurredAt = now - 60_000L,
                    status = CallbackStatus.SENT,
                    createdAt = now - 60_000L,
                ),
            ),
        )
        val viewModel = HomeViewModel(
            settingsRepository = settingsRepo,
            scheduleRepository = scheduleRepo,
            callbackLogRepository = logRepo,
            timeProvider = FakeTimeProvider(currentNowMillis = now, dayOfWeekIso = 1, minuteOfDay = 600),
            scheduleEvaluator = ScheduleEvaluator(),
        )

        composeRule.setContent {
            PickleTheme {
                HomeScreen(viewModel = viewModel)
            }
        }

        // Initial OFF badge and masked log entry visible
        composeRule.onNodeWithText("꺼짐").assertIsDisplayed()
        composeRule.onNodeWithText("010-****-5678").assertIsDisplayed()
        composeRule.onNodeWithText("발송됨").assertIsDisplayed()

        // Toggle ON -> "항상 동작 중" badge appears
        viewModel.toggleAutoReply(true)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("항상 동작 중").assertIsDisplayed()
    }

    @Test
    fun `MessageScreen enforces 70-char boundary warning, restores default, and triggers test handoff`() {
        val settingsRepo = FakeSettingsRepository()
        val handoff = FakeCallbackHandoffStrategy()
        val timeProvider = FakeTimeProvider(formattedTime = "14:30")
        val viewModel = MessageViewModel(
            settingsRepository = settingsRepo,
            installedAppProvider = FakeInstalledAppProvider(),
            callbackHandoffStrategy = handoff,
            buildPicklePromptUseCase = BuildPicklePromptUseCase(PhoneNormalizer(), timeProvider),
            smsLengthChecker = SmsLengthChecker(),
            timeProvider = timeProvider,
        )

        composeRule.setContent {
            PickleTheme {
                MessageScreen(viewModel = viewModel)
            }
        }

        // Default 68 / 70자 counter visible
        composeRule.onNodeWithText("68 / 70자").assertIsDisplayed()

        // Enter 71 chars -> over-limit warning shown
        val overLimitText = "가".repeat(71)
        composeRule.onNodeWithText("상대방에게 보낼 안내 문구").performTextReplacement(overLimitText)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("71 / 70자").assertIsDisplayed()
        composeRule.onNodeWithText("70자를 초과해 분할 발송 또는 장문(LMS, 예상 2건)으로 전송될 수 있습니다.")
            .assertIsDisplayed()

        // Restore default -> back to 68 / 70자
        composeRule.onNodeWithText("기본 문구 복원").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("68 / 70자").assertIsDisplayed()

        // Scroll to and tap "테스트 알림 보내기"
        composeRule.onNodeWithText("테스트 알림 보내기").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, handoff.calls.size)
        assertTrue(handoff.calls.single().isTest)
        assertTrue(handoff.calls.single().prompt.contains(DefaultTemplates.SAMPLE_TEST_PHONE))
    }

    @Test
    fun `RulesScreen rejects malformed short phone input and normalizes valid +82 010 number`() {
        val exclusionRepo = FakeExclusionRepository()
        val viewModel = RulesViewModel(
            settingsRepository = FakeSettingsRepository(),
            scheduleRepository = FakeScheduleRepository(),
            exclusionRepository = exclusionRepo,
            phoneNormalizer = PhoneNormalizer(),
        )

        composeRule.setContent {
            PickleTheme {
                RulesScreen(viewModel = viewModel)
            }
        }

        // Scroll to excluded numbers section & input malformed short number (< 8 digits)
        composeRule.onNodeWithText("전화번호").performScrollTo().performTextInput("010-123")
        composeRule.onNodeWithText("추가").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Validation error displayed and list count remains (0)
        composeRule.onNodeWithText("올바른 전화번호를 입력해 주세요. (예: 010-1234-5678)").assertIsDisplayed()
        composeRule.onNodeWithText("지정 제외 번호 (0)").assertIsDisplayed()

        // Non-010 landline is also guided clearly by 010-only policy
        composeRule.onNodeWithText("전화번호").performTextReplacement("02-123-4567")
        composeRule.onNodeWithText("추가").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("010 휴대폰 번호만 등록할 수 있습니다. (010 외 번호는 별도 등록 없이 자동 제외됩니다)")
            .assertIsDisplayed()
        composeRule.onNodeWithText("지정 제외 번호 (0)").assertIsDisplayed()

        // Replace with valid +82-10-9999-8888 + memo and add
        composeRule.onNodeWithText("전화번호").performTextReplacement("+82-10-9999-8888")
        composeRule.onNodeWithText("메모 (선택)").performTextInput("거래처")
        composeRule.onNodeWithText("추가").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("지정 제외 번호 (1)").assertIsDisplayed()
        composeRule.onNodeWithText("010-9999-8888").performScrollTo().assertIsDisplayed()
    }
}
