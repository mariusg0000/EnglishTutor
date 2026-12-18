package com.flux.englishtutor.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Exposes settings to the UI; `null` until DataStore has emitted the first value. */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application)
    private val saver = SettingsSaver(repository::save)
    val saveState = saver.state

    val settings: StateFlow<AppSettings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * WHAT: Saves settings and invokes onSaved only after persistence succeeds.
     * HOW: Runs in the view-model scope; recoverable failures remain in saveState for the UI to retry.
     */
    fun save(settings: AppSettings, onSaved: () -> Unit) {
        viewModelScope.launch { if (saver.save(settings)) onSaved() }
    }

    fun clearSaveError() = saver.clearError()
}
