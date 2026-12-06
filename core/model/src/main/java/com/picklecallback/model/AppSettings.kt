package com.picklecallback.model

/**
 * User-configurable application settings stored in Preferences DataStore.
 *
 * Note: Sensitive internal state such as the local hash salt is intentionally excluded from this model.
 */
data class AppSettings(
    val autoReplyEnabled: Boolean = false,
    val scheduleModeEnabled: Boolean = false,
    val smsTemplate: String = DefaultTemplates.DEFAULT_SMS_TEMPLATE,
    val promptTemplate: String = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE,
    val picklePackageName: String = "",
    val excludeSavedContacts: Boolean = true,
    val includeRejectedCalls: Boolean = false,
)
