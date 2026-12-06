package com.picklecallback.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.domain.rules.ScheduleEvaluator
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.AppSettings
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.SkipReason
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val scheduleRepository: ScheduleRepository,
    private val callbackLogRepository: CallbackLogRepository,
    private val timeProvider: TimeProvider,
    private val scheduleEvaluator: ScheduleEvaluator,
) : ViewModel() {

    private val refreshTrigger = MutableStateFlow(0L)

    private val recentLogsFlow = refreshTrigger.flatMapLatest {
        val cutoffMillis = timeProvider.nowMillis() - DefaultTemplates.LOG_RETENTION_MILLIS
        callbackLogRepository.observeRecentLogs(cutoffMillis)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        settingsRepository.observeSettings(),
        scheduleRepository.observeSchedules(),
        recentLogsFlow,
        refreshTrigger,
    ) { settings, schedules, logs, _ ->
        buildUiState(settings = settings, schedules = schedules, logs = logs)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(),
    )

    fun toggleAutoReply(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoReplyEnabled(enabled)
        }
    }

    fun refreshStatus() {
        refreshTrigger.value += 1L
    }

    private fun buildUiState(
        settings: AppSettings,
        schedules: List<ActiveSchedule>,
        logs: List<CallbackLog>,
    ): HomeUiState {
        val nowMillis = timeProvider.nowMillis()
        val (statusType, activeLabel) = evaluateStatus(settings, schedules, nowMillis)

        return HomeUiState(
            autoReplyEnabled = settings.autoReplyEnabled,
            scheduleModeEnabled = settings.scheduleModeEnabled,
            activeStatusType = statusType,
            activeScheduleLabel = activeLabel,
            recentLogs = logs.map { log ->
                CallbackLogUiItem(
                    id = log.id,
                    maskedNumber = log.maskedNumber,
                    timeText = timeProvider.formatTimeHHmm(log.occurredAt),
                    status = log.status,
                    reasonText = mapReasonToKorean(log.reason),
                )
            },
            isLoading = false,
        )
    }

    private fun evaluateStatus(
        settings: AppSettings,
        schedules: List<ActiveSchedule>,
        nowMillis: Long,
    ): Pair<ActiveStatusType, String?> {
        if (!settings.autoReplyEnabled) {
            return ActiveStatusType.OFF to null
        }
        if (!settings.scheduleModeEnabled) {
            return ActiveStatusType.ALWAYS_ACTIVE to null
        }
        val dayOfWeek = timeProvider.currentDayOfWeekIso(nowMillis)
        val minuteOfDay = timeProvider.currentMinuteOfDay(nowMillis)
        val activeSchedule = scheduleEvaluator.findActiveSchedule(
            schedules = schedules,
            isoDayOfWeek = dayOfWeek,
            minuteOfDay = minuteOfDay,
        )
        return if (activeSchedule != null) {
            ActiveStatusType.SCHEDULE_ACTIVE to activeSchedule.label
        } else {
            ActiveStatusType.WAITING_OUTSIDE_SCHEDULE to null
        }
    }

    internal companion object {
        fun mapReasonToKorean(reason: String?): String? {
            if (reason.isNullOrBlank()) return null
            return when (reason) {
                SkipReason.NON_MOBILE.name -> "010 휴대폰 번호 아님"
                SkipReason.EXCLUDED_NUMBER.name -> "지정 제외 번호"
                SkipReason.SAVED_CONTACT.name -> "저장된 연락처 제외"
                SkipReason.COOLDOWN.name -> "10분 내 중복 발송 방지"
                SkipReason.AUTO_REPLY_DISABLED.name -> "자동 대응 꺼짐"
                SkipReason.OUTSIDE_SCHEDULE.name -> "동작 시간대 외"
                "SMS_ERROR_GENERIC", "SMS_ERROR_GENERIC_FAILURE" -> "문자 발송 오류 (일반 실패)"
                "SMS_ERROR_NO_SERVICE" -> "문자 발송 오류 (통신 서비스 없음)"
                "SMS_ERROR_RADIO_OFF" -> "문자 발송 오류 (통신 꺼짐)"
                "SMS_ERROR_NULL_PDU" -> "문자 발송 오류 (메시지 형식 오류)"
                "SMS_ERROR_LIMIT_EXCEEDED" -> "문자 발송 오류 (발송 한도 초과)"
                "SMS_ERROR_PERMISSION_DENIED" -> "문자 발송 오류 (권한 없음)"
                "SMS_ERROR_INVALID_INPUT" -> "문자 발송 오류 (잘못된 입력)"
                "SMS_ERROR_MANAGER_UNAVAILABLE" -> "문자 발송 오류 (SMS 기능 사용 불가)"
                else -> if (reason.startsWith("SMS_ERROR")) {
                    "문자 발송 오류 ($reason)"
                } else {
                    reason
                }
            }
        }
    }
}
