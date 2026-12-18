/*
 * WHAT: Reports settings-save progress and recoverable storage/Keystore failures.
 * HOW: Only a successful save permits navigation; concurrent submissions are ignored and
 * cancellation propagates. The save operation is supplied by SettingsRepository in the app.
 */
package com.flux.englishtutor.settings

import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsSaveState(val saving: Boolean = false, val errorMessage: String? = null)

internal class SettingsSaver(private val persist: suspend (AppSettings) -> Unit) {
    private val _state = MutableStateFlow(SettingsSaveState())
    val state = _state.asStateFlow()

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    suspend fun save(settings: AppSettings): Boolean {
        if (_state.value.saving) return false
        _state.value = SettingsSaveState(saving = true)
        try {
            persist(settings)
            _state.value = SettingsSaveState()
            return true
        } catch (e: Exception) {
            if (e !is IOException && e !is GeneralSecurityException && e !is ProviderException) throw e
            _state.value = SettingsSaveState(
                errorMessage = "Could not save settings. Try Save again: ${e.message ?: e.javaClass.simpleName}",
            )
            return false
        } finally {
            _state.update { it.copy(saving = false) }
        }
    }
}
