package com.picklecallback.domain.repository

import com.picklecallback.model.AppSettings
import kotlinx.coroutines.flow.Flow

/**
 * Persistence contract for user-facing application settings stored in Preferences DataStore.
 */
interface SettingsRepository {
    /** Emits the latest [AppSettings] whenever any preference changes. */
    fun observeSettings(): Flow<AppSettings>

    /** Reads the current [AppSettings] snapshot once. */
    suspend fun getSettings(): AppSettings

    /** Enables or disables the master auto-reply switch. */
    suspend fun setAutoReplyEnabled(enabled: Boolean)

    /** Enables or disables schedule-only mode (false = always active when enabled). */
    suspend fun setScheduleModeEnabled(enabled: Boolean)

    /** Updates the auto-reply SMS message template. */
    suspend fun setSmsTemplate(template: String)

    /** Updates the Pickle AI prompt template. */
    suspend fun setPromptTemplate(template: String)

    /** Saves the package name of the selected Pickle launcher app (empty string to clear). */
    suspend fun setPicklePackageName(packageName: String)

    /** Enables or disables skipping callers saved in device contacts. */
    suspend fun setExcludeSavedContacts(exclude: Boolean)

    /** Enables or disables treating directly rejected calls (REJECTED) as missed calls. */
    suspend fun setIncludeRejectedCalls(include: Boolean)

    /** Resets the SMS template back to [com.picklecallback.model.DefaultTemplates.DEFAULT_SMS_TEMPLATE]. */
    suspend fun resetSmsTemplate()

    /** Resets the Pickle prompt template back to [com.picklecallback.model.DefaultTemplates.DEFAULT_PROMPT_TEMPLATE]. */
    suspend fun resetPromptTemplate()
}
