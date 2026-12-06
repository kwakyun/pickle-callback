package com.picklecallback.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picklecallback.domain.repository.ExclusionRepository
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.model.ActiveSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class RulesViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val scheduleRepository: ScheduleRepository,
    private val exclusionRepository: ExclusionRepository,
    private val phoneNormalizer: PhoneNormalizer,
) : ViewModel() {

    private val exclusionInputError = MutableStateFlow<String?>(null)
    private val userMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<RulesUiState> = combine(
        settingsRepository.observeSettings(),
        scheduleRepository.observeSchedules(),
        exclusionRepository.observeExcludedNumbers(),
        exclusionInputError,
        userMessage,
    ) { settings, schedules, excludedNumbers, inputError, message ->
        RulesUiState(
            scheduleModeEnabled = settings.scheduleModeEnabled,
            schedules = schedules,
            excludeSavedContacts = settings.excludeSavedContacts,
            includeRejectedCalls = settings.includeRejectedCalls,
            excludedNumbers = excludedNumbers.map { entry ->
                ExcludedNumberUiItem(
                    id = entry.id,
                    normalizedNumber = entry.normalizedNumber,
                    formattedNumber = phoneNormalizer.formatForDisplay(entry.normalizedNumber),
                    memo = entry.memo,
                )
            },
            exclusionInputError = inputError,
            userMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RulesUiState(),
    )

    fun setScheduleModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setScheduleModeEnabled(enabled)
        }
    }

    fun upsertSchedule(schedule: ActiveSchedule): Boolean {
        val maskedDays = schedule.daysOfWeekMask and ActiveSchedule.ALL_DAYS_MASK
        if (maskedDays == 0) {
            userMessage.value = "요일을 하나 이상 선택해 주세요."
            return false
        }
        val clampedStart = schedule.startMinute.coerceIn(0, 1439)
        val clampedEnd = schedule.endMinute.coerceIn(0, 1439)
        if (clampedStart == clampedEnd) {
            userMessage.value = "시작 시각과 종료 시각은 서로 다르게 설정해 주세요."
            return false
        }
        val cleanSchedule = schedule.copy(
            label = schedule.label.trim().ifEmpty { "지정 시간대" },
            daysOfWeekMask = maskedDays,
            startMinute = clampedStart,
            endMinute = clampedEnd,
        )
        viewModelScope.launch {
            scheduleRepository.upsert(cleanSchedule)
            userMessage.value = if (schedule.id == 0L) {
                "동작 시간대가 추가되었습니다."
            } else {
                "동작 시간대가 수정되었습니다."
            }
        }
        return true
    }

    fun toggleScheduleEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            scheduleRepository.setEnabled(id = id, enabled = enabled)
        }
    }

    fun deleteSchedule(id: Long) {
        viewModelScope.launch {
            scheduleRepository.delete(id = id)
            userMessage.value = "동작 시간대가 삭제되었습니다."
        }
    }

    fun setExcludeSavedContacts(exclude: Boolean) {
        viewModelScope.launch {
            settingsRepository.setExcludeSavedContacts(exclude)
        }
    }

    fun setIncludeRejectedCalls(include: Boolean) {
        viewModelScope.launch {
            settingsRepository.setIncludeRejectedCalls(include)
        }
    }

    fun addExcludedNumber(rawNumber: String, memo: String): Boolean {
        val normalized = phoneNormalizer.normalize(rawNumber)
        if (normalized.isBlank()) {
            exclusionInputError.value = "제외할 전화번호를 입력해 주세요."
            return false
        }
        if (!normalized.all { it.isDigit() } || normalized.length !in 8..15) {
            exclusionInputError.value = "올바른 전화번호를 입력해 주세요. (예: 010-1234-5678)"
            return false
        }
        if (!phoneNormalizer.isKoreanMobile010(normalized)) {
            exclusionInputError.value =
                "010 휴대폰 번호만 등록할 수 있습니다. (010 외 번호는 별도 등록 없이 자동 제외됩니다)"
            return false
        }
        exclusionInputError.value = null
        val cleanMemo = memo.trim()
        viewModelScope.launch {
            exclusionRepository.add(normalizedNumber = normalized, memo = cleanMemo)
            userMessage.value = "지정 제외 번호가 추가되었습니다."
        }
        return true
    }

    fun clearExclusionInputError() {
        exclusionInputError.value = null
    }

    fun deleteExcludedNumber(id: Long) {
        viewModelScope.launch {
            exclusionRepository.delete(id = id)
            userMessage.value = "제외 번호가 삭제되었습니다."
        }
    }

    fun consumeUserMessage() {
        userMessage.value = null
    }
}
