/*
 * WHAT: Collects a lesson request in English or the native language without a Live session.
 * HOW: Saveable input stays on errors; a composition-owned coroutine prepares/saves before
 * navigation. Back and disposal cancel it; backgrounding cancels it without discarding input.
 * The existing theme, a scrollable keyboard-aware form and standard controls are reused.
 */
package com.flux.englishtutor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flux.englishtutor.lesson.TextLessonCreator
import com.flux.englishtutor.settings.AppSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * WHAT: Opens only a successfully saved text-created lesson through the caller's session flow.
 * HOW: No microphone or Live API is used here; cancellation never invokes onCreated.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextLessonScreen(
    settings: AppSettings,
    creator: TextLessonCreator,
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
) {
    var request by rememberSaveable { mutableStateOf("") }
    val state by creator.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val leave = {
        job?.cancel()
        onBack()
    }
    BackHandler(onBack = leave)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { job?.cancel() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New lesson by text") },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("What would you like to practice?", style = MaterialTheme.typography.titleLarge)
            Text("Write in English or ${settings.nativeLanguage}. The tutor will speak English.",
                style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(
                value = request,
                onValueChange = { request = it },
                enabled = !state.preparing,
                label = { Text("Lesson request") },
                placeholder = { Text("For example: checking in at a campsite") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.preparing) {
                CircularProgressIndicator()
                Text("Preparing lesson…", style = MaterialTheme.typography.bodyLarge)
            }
            state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    if (job?.isActive != true) {
                        job = scope.launch {
                            val lesson = creator.create(request, settings)
                            if (lesson != null) onCreated(lesson.id)
                        }
                    }
                },
                enabled = settings.hasApiKey && request.isNotBlank() && !state.preparing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Create lesson") }
            OutlinedButton(onClick = leave, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }
    }
}
