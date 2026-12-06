package com.picklecallback.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.picklecallback.domain.port.LocalSaltProvider
import com.picklecallback.model.AppSettings
import com.picklecallback.model.DefaultTemplates
import java.io.IOException
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : LocalSaltProvider {

    private val saltMutex = Mutex()

    @Volatile
    private var cachedSalt: String? = null

    private val safePreferencesFlow: Flow<Preferences> =
        dataStore.data.catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    fun observeSettings(): Flow<AppSettings> =
        safePreferencesFlow.map { prefs ->
            AppSettings(
                autoReplyEnabled = prefs[KEY_AUTO_REPLY_ENABLED] ?: false,
                scheduleModeEnabled = prefs[KEY_SCHEDULE_MODE_ENABLED] ?: false,
                smsTemplate = prefs[KEY_SMS_TEMPLATE] ?: DefaultTemplates.DEFAULT_SMS_TEMPLATE,
                promptTemplate = prefs[KEY_PROMPT_TEMPLATE] ?: DefaultTemplates.DEFAULT_PROMPT_TEMPLATE,
                picklePackageName = prefs[KEY_PICKLE_PACKAGE_NAME] ?: "",
                excludeSavedContacts = prefs[KEY_EXCLUDE_SAVED_CONTACTS] ?: true,
                includeRejectedCalls = prefs[KEY_INCLUDE_REJECTED_CALLS] ?: false,
            )
        }

    suspend fun getSettings(): AppSettings = observeSettings().first()

    suspend fun setAutoReplyEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_REPLY_ENABLED] = enabled
        }
    }

    suspend fun setScheduleModeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SCHEDULE_MODE_ENABLED] = enabled
        }
    }

    suspend fun setSmsTemplate(template: String) {
        dataStore.edit { prefs ->
            prefs[KEY_SMS_TEMPLATE] = template
        }
    }

    suspend fun setPromptTemplate(template: String) {
        dataStore.edit { prefs ->
            prefs[KEY_PROMPT_TEMPLATE] = template
        }
    }

    suspend fun setPicklePackageName(packageName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_PICKLE_PACKAGE_NAME] = packageName
        }
    }

    suspend fun setExcludeSavedContacts(exclude: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_EXCLUDE_SAVED_CONTACTS] = exclude
        }
    }

    suspend fun setIncludeRejectedCalls(include: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_INCLUDE_REJECTED_CALLS] = include
        }
    }

    suspend fun resetSmsTemplate() {
        setSmsTemplate(DefaultTemplates.DEFAULT_SMS_TEMPLATE)
    }

    suspend fun resetPromptTemplate() {
        setPromptTemplate(DefaultTemplates.DEFAULT_PROMPT_TEMPLATE)
    }

    override suspend fun getOrCreateSalt(): String {
        cachedSalt?.let { return it }
        return saltMutex.withLock {
            cachedSalt?.let { return@withLock it }

            val existing = safePreferencesFlow.first()[KEY_LOCAL_HASH_SALT]
            if (!existing.isNullOrBlank()) {
                cachedSalt = existing
                return@withLock existing
            }

            val generated = generateRandomHexSalt()
            var persisted = generated
            dataStore.edit { prefs ->
                val current = prefs[KEY_LOCAL_HASH_SALT]
                if (!current.isNullOrBlank()) {
                    persisted = current
                } else {
                    prefs[KEY_LOCAL_HASH_SALT] = generated
                }
            }
            cachedSalt = persisted
            persisted
        }
    }

    private fun generateRandomHexSalt(): String {
        val bytes = ByteArray(SALT_BYTE_LENGTH)
        secureRandom.nextBytes(bytes)
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val unsigned = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[unsigned ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[unsigned and 0x0F]
        }
        return String(chars)
    }

    companion object {
        private const val SALT_BYTE_LENGTH = 32
        private val HEX_CHARS = charArrayOf(
            '0', '1', '2', '3', '4', '5', '6', '7',
            '8', '9', 'a', 'b', 'c', 'd', 'e', 'f',
        )
        private val secureRandom = SecureRandom()

        private val KEY_AUTO_REPLY_ENABLED = booleanPreferencesKey("auto_reply_enabled")
        private val KEY_SCHEDULE_MODE_ENABLED = booleanPreferencesKey("schedule_mode_enabled")
        private val KEY_SMS_TEMPLATE = stringPreferencesKey("sms_template")
        private val KEY_PROMPT_TEMPLATE = stringPreferencesKey("prompt_template")
        private val KEY_PICKLE_PACKAGE_NAME = stringPreferencesKey("pickle_package_name")
        private val KEY_EXCLUDE_SAVED_CONTACTS = booleanPreferencesKey("exclude_saved_contacts")
        private val KEY_INCLUDE_REJECTED_CALLS = booleanPreferencesKey("include_rejected_calls")
        private val KEY_LOCAL_HASH_SALT = stringPreferencesKey("local_hash_salt")
    }
}
