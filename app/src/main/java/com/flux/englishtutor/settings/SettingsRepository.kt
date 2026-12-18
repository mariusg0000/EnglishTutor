package com.flux.englishtutor.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/**
 * WHAT: Persists [AppSettings] in DataStore and exposes them as a Flow.
 * HOW:  The API key is stored only as [ApiKeyCipher] ciphertext and is never logged.
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.dataStore
    private val cipher = ApiKeyCipher()

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            // A ciphertext that no longer decrypts (Keystore key lost) reads as "no key",
            // so the user is asked to enter it again instead of the app failing.
            apiKey = prefs[API_KEY]?.let { runCatching { cipher.decrypt(it) }.getOrNull() }.orEmpty(),
            level = prefs[LEVEL] ?: AppSettings.DEFAULT_LEVEL,
            nativeLanguage = prefs[NATIVE_LANGUAGE] ?: AppSettings.DEFAULT_NATIVE_LANGUAGE,
            voice = prefs[VOICE] ?: AppSettings.DEFAULT_VOICE,
            liveModel = prefs[LIVE_MODEL] ?: AppSettings.DEFAULT_LIVE_MODEL,
            textModel = prefs[TEXT_MODEL] ?: AppSettings.DEFAULT_TEXT_MODEL,
            speakingSpeed = prefs[SPEAKING_SPEED] ?: AppSettings.DEFAULT_SPEAKING_SPEED,
        )
    }

    suspend fun save(settings: AppSettings) {
        dataStore.edit { prefs ->
            if (settings.apiKey.isBlank()) {
                prefs.remove(API_KEY)
            } else {
                prefs[API_KEY] = cipher.encrypt(settings.apiKey)
            }
            prefs[LEVEL] = settings.level
            prefs[NATIVE_LANGUAGE] = settings.nativeLanguage
            prefs[VOICE] = settings.voice
            prefs[LIVE_MODEL] = settings.liveModel
            prefs[TEXT_MODEL] = settings.textModel
            prefs[SPEAKING_SPEED] = settings.speakingSpeed
        }
    }

    private companion object {
        val API_KEY = stringPreferencesKey("api_key_encrypted")
        val LEVEL = stringPreferencesKey("level")
        val NATIVE_LANGUAGE = stringPreferencesKey("native_language")
        val VOICE = stringPreferencesKey("voice")
        val LIVE_MODEL = stringPreferencesKey("live_model")
        val TEXT_MODEL = stringPreferencesKey("text_model")
        val SPEAKING_SPEED = floatPreferencesKey("speaking_speed")
    }
}
