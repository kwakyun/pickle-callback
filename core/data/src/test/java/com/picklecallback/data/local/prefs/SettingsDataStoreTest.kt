package com.picklecallback.data.local.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.picklecallback.model.AppSettings
import com.picklecallback.model.DefaultTemplates
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsDataStoreTest {

    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    @Test
    fun `default settings match policy defaults`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "defaults.preferences_pb") },
        )
        val settingsDataStore = SettingsDataStore(dataStore)

        val defaults = settingsDataStore.getSettings()
        assertEquals(
            AppSettings(
                autoReplyEnabled = false,
                scheduleModeEnabled = false,
                smsTemplate = DefaultTemplates.DEFAULT_SMS_TEMPLATE,
                promptTemplate = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE,
                picklePackageName = "",
                excludeSavedContacts = true,
                includeRejectedCalls = false,
            ),
            defaults,
        )
    }

    @Test
    fun `updating and resetting settings persists expected values`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "updates.preferences_pb") },
        )
        val settingsDataStore = SettingsDataStore(dataStore)

        settingsDataStore.setAutoReplyEnabled(true)
        settingsDataStore.setScheduleModeEnabled(true)
        settingsDataStore.setSmsTemplate("커스텀 안내 문자입니다.")
        settingsDataStore.setPromptTemplate("커스텀 프롬프트 {phone}")
        settingsDataStore.setPicklePackageName("com.example.pickle")
        settingsDataStore.setExcludeSavedContacts(false)
        settingsDataStore.setIncludeRejectedCalls(true)

        assertEquals(
            AppSettings(
                autoReplyEnabled = true,
                scheduleModeEnabled = true,
                smsTemplate = "커스텀 안내 문자입니다.",
                promptTemplate = "커스텀 프롬프트 {phone}",
                picklePackageName = "com.example.pickle",
                excludeSavedContacts = false,
                includeRejectedCalls = true,
            ),
            settingsDataStore.getSettings(),
        )

        settingsDataStore.resetSmsTemplate()
        settingsDataStore.resetPromptTemplate()

        val afterReset = settingsDataStore.getSettings()
        assertEquals(DefaultTemplates.DEFAULT_SMS_TEMPLATE, afterReset.smsTemplate)
        assertEquals(DefaultTemplates.DEFAULT_PROMPT_TEMPLATE, afterReset.promptTemplate)
    }

    @Test
    fun `getOrCreateSalt generates 32-byte hex once and stays stable across concurrency and reloads`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "salt.preferences_pb") },
        )
        val firstInstance = SettingsDataStore(dataStore)

        val concurrentSalts = (1..16).map {
            async { firstInstance.getOrCreateSalt() }
        }.awaitAll()

        val salt = concurrentSalts.first()
        assertTrue(
            "Expected 64 lowercase hex chars, got length=${salt.length}",
            Regex("^[0-9a-f]{64}$").matches(salt),
        )
        assertTrue(concurrentSalts.all { it == salt })

        // Cold reload simulation (new SettingsDataStore instance with empty in-memory cache)
        val reloadedInstance = SettingsDataStore(dataStore)
        assertEquals(salt, reloadedInstance.getOrCreateSalt())
    }
}
