package com.picklecallback.data.repository

import com.picklecallback.data.local.prefs.SettingsDataStore
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.model.AppSettings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> = settingsDataStore.observeSettings()

    override suspend fun getSettings(): AppSettings = settingsDataStore.getSettings()

    override suspend fun setAutoReplyEnabled(enabled: Boolean) {
        settingsDataStore.setAutoReplyEnabled(enabled)
    }

    override suspend fun setScheduleModeEnabled(enabled: Boolean) {
        settingsDataStore.setScheduleModeEnabled(enabled)
    }

    override suspend fun setSmsTemplate(template: String) {
        settingsDataStore.setSmsTemplate(template)
    }

    override suspend fun setPromptTemplate(template: String) {
        settingsDataStore.setPromptTemplate(template)
    }

    override suspend fun setPicklePackageName(packageName: String) {
        settingsDataStore.setPicklePackageName(packageName)
    }

    override suspend fun setExcludeSavedContacts(exclude: Boolean) {
        settingsDataStore.setExcludeSavedContacts(exclude)
    }

    override suspend fun setIncludeRejectedCalls(include: Boolean) {
        settingsDataStore.setIncludeRejectedCalls(include)
    }

    override suspend fun resetSmsTemplate() {
        settingsDataStore.resetSmsTemplate()
    }

    override suspend fun resetPromptTemplate() {
        settingsDataStore.resetPromptTemplate()
    }
}
