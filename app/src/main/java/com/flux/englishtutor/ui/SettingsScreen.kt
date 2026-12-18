package com.flux.englishtutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.flux.englishtutor.settings.AppSettings

import java.util.Locale

/**
 * WHAT: Edits all settings and returns them via [onSave].
 * HOW:  Form state uses `remember`, not `rememberSaveable`, so the plaintext API key is
 *       never written to the saved-instance-state bundle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    initial: AppSettings,
    onSave: (AppSettings) -> Unit,
    onBack: () -> Unit,
    saving: Boolean = false,
    errorMessage: String? = null,
) {
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var keyVisible by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(initial.level) }
    var nativeLanguage by remember { mutableStateOf(initial.nativeLanguage) }
    var voice by remember { mutableStateOf(initial.voice) }
    var speakingSpeed by remember { mutableFloatStateOf(initial.speakingSpeed) }
    var liveModel by remember { mutableStateOf(initial.liveModel) }
    var textModel by remember { mutableStateOf(initial.textModel) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !saving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        onSave(
                            AppSettings(
                                apiKey = apiKey.trim(),
                                level = level,
                                nativeLanguage = nativeLanguage.trim().ifEmpty { AppSettings.DEFAULT_NATIVE_LANGUAGE },
                                voice = voice,
                                speakingSpeed = speakingSpeed,
                                liveModel = liveModel.trim().ifEmpty { AppSettings.DEFAULT_LIVE_MODEL },
                                textModel = textModel.trim().ifEmpty { AppSettings.DEFAULT_TEXT_MODEL },
                            ),
                        )
                    },
                    enabled = !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .height(56.dp),
                ) {
                    Text(if (saving) "Saving…" else "Save")
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (errorMessage != null) {
                Text(errorMessage, color = MaterialTheme.colorScheme.error)
            }
            Section("Gemini API key") {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                    placeholder = { Text("Paste your key") },
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }, enabled = !saving) {
                            Icon(
                                imageVector = if (keyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (keyVisible) "Hide key" else "Show key",
                            )
                        }
                    },
                    supportingText = { Text("Stored encrypted on this device.") },
                )
            }
            Section("English level") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AppSettings.LEVELS.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = level == option,
                            enabled = !saving,
                            onClick = { level = option },
                            shape = SegmentedButtonDefaults.itemShape(index, AppSettings.LEVELS.size),
                        ) {
                            Text(option)
                        }
                    }
                }
            }
            Section("Native language") {
                OutlinedTextField(
                    value = nativeLanguage,
                    onValueChange = { nativeLanguage = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                    supportingText = { Text("Used for topic requests and single-expression translations.") },
                )
            }
            Section("Tutor voice") {
                VoicePicker(selected = voice, onSelect = { voice = it }, enabled = !saving)
            }
            Section("Tutor speaking speed") {
                Text(String.format(Locale.US, "%.2f×", speakingSpeed), style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = speakingSpeed,
                    enabled = !saving,
                    onValueChange = { speakingSpeed = AppSettings.roundSpeed(it) },
                    valueRange = AppSettings.MIN_SPEAKING_SPEED..AppSettings.MAX_SPEAKING_SPEED,
                    steps = 5,
                )
                Text(
                    "Applies from the next session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Section("Models") {
                OutlinedTextField(
                    value = liveModel,
                    onValueChange = { liveModel = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                    label = { Text("Conversation (Live API)") },
                )
                OutlinedTextField(
                    value = textModel,
                    onValueChange = { textModel = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving,
                    label = { Text("Text tasks") },
                )
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun VoicePicker(selected: String, onSelect: (String) -> Unit, enabled: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text(selected, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppSettings.VOICES.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(name)
                        expanded = false
                    },
                )
            }
        }
    }
}
