package com.picklecallback.ui.rules

import com.picklecallback.model.ActiveSchedule

data class ExcludedNumberUiItem(
    val id: Long,
    val normalizedNumber: String,
    val formattedNumber: String,
    val memo: String,
)

data class RulesUiState(
    val scheduleModeEnabled: Boolean = false,
    val schedules: List<ActiveSchedule> = emptyList(),
    val excludeSavedContacts: Boolean = true,
    val includeRejectedCalls: Boolean = false,
    val excludedNumbers: List<ExcludedNumberUiItem> = emptyList(),
    val exclusionInputError: String? = null,
    val userMessage: String? = null,
)
