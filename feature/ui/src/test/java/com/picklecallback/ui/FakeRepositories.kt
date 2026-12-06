package com.picklecallback.ui

import com.picklecallback.domain.handoff.CallbackHandoffStrategy
import com.picklecallback.domain.port.InstalledAppProvider
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.ExclusionRepository
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.AppSettings
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.ExcludedNumber
import com.picklecallback.model.InstalledAppInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(
    initial: AppSettings = AppSettings(),
) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override fun observeSettings(): Flow<AppSettings> = state

    override suspend fun getSettings(): AppSettings = state.value

    override suspend fun setAutoReplyEnabled(enabled: Boolean) {
        state.update { it.copy(autoReplyEnabled = enabled) }
    }

    override suspend fun setScheduleModeEnabled(enabled: Boolean) {
        state.update { it.copy(scheduleModeEnabled = enabled) }
    }

    override suspend fun setSmsTemplate(template: String) {
        state.update { it.copy(smsTemplate = template) }
    }

    override suspend fun setPromptTemplate(template: String) {
        state.update { it.copy(promptTemplate = template) }
    }

    override suspend fun setPicklePackageName(packageName: String) {
        state.update { it.copy(picklePackageName = packageName) }
    }

    override suspend fun setExcludeSavedContacts(exclude: Boolean) {
        state.update { it.copy(excludeSavedContacts = exclude) }
    }

    override suspend fun setIncludeRejectedCalls(include: Boolean) {
        state.update { it.copy(includeRejectedCalls = include) }
    }

    override suspend fun resetSmsTemplate() {
        state.update { it.copy(smsTemplate = DefaultTemplates.DEFAULT_SMS_TEMPLATE) }
    }

    override suspend fun resetPromptTemplate() {
        state.update { it.copy(promptTemplate = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE) }
    }
}

class FakeScheduleRepository(
    initial: List<ActiveSchedule> = emptyList(),
) : ScheduleRepository {
    private val state = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeSchedules(): Flow<List<ActiveSchedule>> = state

    override suspend fun getEnabledSchedules(): List<ActiveSchedule> =
        state.value.filter { it.enabled }

    override suspend fun upsert(schedule: ActiveSchedule): Long {
        if (schedule.id == 0L) {
            val assignedId = nextId++
            state.update { it + schedule.copy(id = assignedId) }
            return assignedId
        }
        state.update { list ->
            list.map { existing -> if (existing.id == schedule.id) schedule else existing }
        }
        return schedule.id
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        state.update { list ->
            list.map { existing ->
                if (existing.id == id) existing.copy(enabled = enabled) else existing
            }
        }
    }

    override suspend fun delete(id: Long) {
        state.update { list -> list.filterNot { it.id == id } }
    }
}

class FakeCallbackLogRepository(
    initial: List<CallbackLog> = emptyList(),
) : CallbackLogRepository {
    private val state = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L
    val observedCutoffs: MutableList<Long> = mutableListOf()

    override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> {
        observedCutoffs += cutoffMillis
        return state.map { logs ->
            logs.filter { it.createdAt >= cutoffMillis }
                .sortedByDescending { it.occurredAt }
        }
    }

    override suspend fun existsByCallLogId(callLogId: Long): Boolean =
        state.value.any { it.callLogId == callLogId }

    override suspend fun insert(log: CallbackLog): Long {
        if (state.value.any { it.callLogId == log.callLogId }) return -1L
        val id = nextId++
        state.update { it + log.copy(id = id) }
        return id
    }

    override suspend fun updateStatus(logId: Long, status: CallbackStatus, reason: String?) {
        state.update { list ->
            list.map { existing ->
                if (existing.id == logId) existing.copy(status = status, reason = reason) else existing
            }
        }
    }

    override suspend fun deleteExpired(cutoffMillis: Long): Int {
        val before = state.value.size
        state.update { list -> list.filter { it.createdAt >= cutoffMillis } }
        return before - state.value.size
    }
}

class FakeExclusionRepository(
    initial: List<ExcludedNumber> = emptyList(),
) : ExclusionRepository {
    private val state = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeExcludedNumbers(): Flow<List<ExcludedNumber>> = state

    override suspend fun isExcluded(normalizedNumber: String): Boolean =
        state.value.any { it.normalizedNumber == normalizedNumber }

    override suspend fun add(normalizedNumber: String, memo: String): Long {
        val existing = state.value.firstOrNull { it.normalizedNumber == normalizedNumber }
        if (existing != null) {
            state.update { list ->
                list.map { item ->
                    if (item.id == existing.id) item.copy(memo = memo) else item
                }
            }
            return existing.id
        }
        val id = nextId++
        val item = ExcludedNumber(
            id = id,
            normalizedNumber = normalizedNumber,
            memo = memo,
            createdAt = id * 1000L,
        )
        state.update { listOf(item) + it }
        return id
    }

    override suspend fun delete(id: Long) {
        state.update { list -> list.filterNot { it.id == id } }
    }
}

class FakeInstalledAppProvider(
    var apps: List<InstalledAppInfo> = emptyList(),
) : InstalledAppProvider {
    override suspend fun getLaunchableApps(): List<InstalledAppInfo> = apps
}

data class RecordedHandoffCall(
    val prompt: String,
    val maskedNumber: String,
    val occurredAtMillis: Long,
    val isTest: Boolean,
)

class FakeCallbackHandoffStrategy : CallbackHandoffStrategy {
    val calls: MutableList<RecordedHandoffCall> = mutableListOf()

    override suspend fun trigger(
        prompt: String,
        maskedNumber: String,
        occurredAtMillis: Long,
        isTest: Boolean,
    ) {
        calls += RecordedHandoffCall(
            prompt = prompt,
            maskedNumber = maskedNumber,
            occurredAtMillis = occurredAtMillis,
            isTest = isTest,
        )
    }
}

class FakeTimeProvider(
    var currentNowMillis: Long = 1_700_000_000_000L,
    var dayOfWeekIso: Int = 1,
    var minuteOfDay: Int = 600,
    var formattedTime: String = "10:00",
) : TimeProvider {
    override fun nowMillis(): Long = currentNowMillis

    override fun currentDayOfWeekIso(nowMillis: Long): Int = dayOfWeekIso

    override fun currentMinuteOfDay(nowMillis: Long): Int = minuteOfDay

    override fun formatTimeHHmm(epochMillis: Long): String = formattedTime
}
