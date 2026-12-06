package com.picklecallback.ui.message

import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.InstalledAppInfo

data class MessageUiState(
    val smsDraft: String = DefaultTemplates.DEFAULT_SMS_TEMPLATE,
    val savedSmsTemplate: String = DefaultTemplates.DEFAULT_SMS_TEMPLATE,
    val smsLength: Int = DefaultTemplates.DEFAULT_SMS_TEMPLATE.length,
    val smsMaxSingleLength: Int = DefaultTemplates.SMS_MAX_SINGLE_LENGTH,
    val isSmsOverLimit: Boolean = false,
    val smsSegmentCount: Int = 1,
    val promptDraft: String = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE,
    val savedPromptTemplate: String = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE,
    val promptPreview: String = "",
    val selectedPicklePackage: String = "",
    val selectedPickleAppLabel: String? = null,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val isSendingTest: Boolean = false,
    val userMessage: String? = null,
) {
    val hasUnsavedSmsChanges: Boolean
        get() = smsDraft != savedSmsTemplate

    val hasUnsavedPromptChanges: Boolean
        get() = promptDraft != savedPromptTemplate
}
