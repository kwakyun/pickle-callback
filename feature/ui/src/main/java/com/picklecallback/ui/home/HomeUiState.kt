package com.picklecallback.ui.home

import com.picklecallback.model.CallbackStatus

enum class ActiveStatusType {
    OFF,
    ALWAYS_ACTIVE,
    SCHEDULE_ACTIVE,
    WAITING_OUTSIDE_SCHEDULE,
}

data class CallbackLogUiItem(
    val id: Long,
    val maskedNumber: String,
    val timeText: String,
    val status: CallbackStatus,
    val reasonText: String?,
)

data class HomeUiState(
    val autoReplyEnabled: Boolean = false,
    val scheduleModeEnabled: Boolean = false,
    val activeStatusType: ActiveStatusType = ActiveStatusType.OFF,
    val activeScheduleLabel: String? = null,
    val recentLogs: List<CallbackLogUiItem> = emptyList(),
    val isLoading: Boolean = true,
)
