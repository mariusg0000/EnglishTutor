/*
 * WHAT: Home lists catalog and custom lessons with settings, history and creation access.
 * HOW: Existing lesson tiles/actions are reused; New lesson offers voice or text creation.
 * Sessions and creation need an API key; local Level history and My mistakes need no key or microphone.
 * Saved reviews open from lesson menus without starting a session.
 */
package com.flux.englishtutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flux.englishtutor.lesson.Lesson
import com.flux.englishtutor.settings.AppSettings

/**
 * WHAT: Lists available lessons and exposes settings, level checks, saved level history and saved mistakes.
 * HOW: Session actions require an API key; local history/mistakes callbacks are independent of sessions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: AppSettings,
    lessons: List<Lesson>?,
    micPermissionDenied: Boolean,
    errorMessage: String?,
    onRetryLessons: () -> Unit,
    onOpenLesson: (id: String) -> Unit,
    onRestartLesson: (Lesson) -> Unit,
    onDeleteLesson: (Lesson) -> Unit,
    onNewLessonByVoice: () -> Unit,
    onNewLessonByText: () -> Unit,
    onCheckLevel: () -> Unit,
    onOpenLevelHistory: () -> Unit,
    onOpenMistakes: () -> Unit,
    onOpenReviews: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var chooseCreation by rememberSaveable { mutableStateOf(false) }
    if (chooseCreation) {
        AlertDialog(
            onDismissRequest = { chooseCreation = false },
            title = { Text("New lesson") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose how to describe what you want to practice.")
                    Button(
                        onClick = { chooseCreation = false; onNewLessonByVoice() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("By voice") }
                    OutlinedButton(
                        onClick = { chooseCreation = false; onNewLessonByText() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("By text") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseCreation = false }) { Text("Cancel") } },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("English Tutor", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            if (settings.hasApiKey) {
                ExtendedFloatingActionButton(
                    onClick = { chooseCreation = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New lesson") },
                )
            }
        },
    ) { padding ->
        val now = System.currentTimeMillis()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            // The bottom space keeps the last card clear of the New lesson button.
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Level ${settings.level} · ${settings.nativeLanguage}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = onCheckLevel, enabled = settings.hasApiKey) { Text("Check my level") }
                }
            }
            item {
                OutlinedButton(onClick = onOpenLevelHistory) { Text("Level history") }
            }
            item {
                OutlinedButton(onClick = onOpenMistakes) { Text("My mistakes") }
            }
            if (!settings.hasApiKey) {
                item { ApiKeyMissingCard(onOpenSettings) }
            }
            if (micPermissionDenied) {
                item {
                    Text(
                        text = "Microphone access is required so the tutor can hear you. " +
                            "Allow it when asked, or enable it in the system settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (errorMessage != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(errorMessage, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = onRetryLessons) { Text("Reload lessons") }
                    }
                }
            } else if (lessons == null) {
                item { CircularProgressIndicator() }
            }
            item {
                Text(
                    text = "Lessons",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(lessons.orEmpty(), key = { it.id }) { lesson ->
                LessonCard(
                    lesson = lesson,
                    now = now,
                    enabled = settings.hasApiKey,
                    onClick = { onOpenLesson(lesson.id) },
                    onRestart = { onRestartLesson(lesson) },
                    onDelete = { onDeleteLesson(lesson) },
                    onOpenReviews = { onOpenReviews(lesson.id) },
                )
            }
        }
    }
}

@Composable
private fun LessonCard(
    lesson: Lesson,
    now: Long,
    enabled: Boolean,
    onClick: () -> Unit,
    onRestart: () -> Unit,
    onDelete: () -> Unit,
    onOpenReviews: () -> Unit,
) {
    val lastOpened = lesson.lastOpened
    ElevatedCard(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LessonTile(lesson)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(lesson.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (lastOpened == null) "New" else "In progress · ${lastPracticed(lastOpened, now)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (lastOpened == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            // Reviews stay available after Restart, including on an otherwise unopened card.
            LessonMenu(
                canRestart = lastOpened != null, canDelete = lesson.custom,
                onRestart = onRestart, onDelete = onDelete, onOpenReviews = onOpenReviews,
            )
        }
    }
}

@Composable
private fun LessonMenu(
    canRestart: Boolean,
    canDelete: Boolean,
    onRestart: () -> Unit,
    onDelete: () -> Unit,
    onOpenReviews: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Lesson options")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Session reviews") },
                onClick = { expanded = false; onOpenReviews() },
            )
            if (canRestart) {
                DropdownMenuItem(
                    text = { Text("Restart") },
                    onClick = {
                        expanded = false
                        onRestart()
                    },
                )
            }
            if (canDelete) {
                DropdownMenuItem(
                    text = { Text("Delete") },
                    onClick = {
                        expanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun ApiKeyMissingCard(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Gemini API key required",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = "Add your key in Settings to start a lesson.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Button(onClick = onOpenSettings) { Text("Open Settings") }
        }
    }
}

/** How long ago a lesson was last practiced, in English (independent of the system locale). */
internal fun lastPracticed(lastOpened: Long, now: Long): String {
    val hours = (now - lastOpened) / 3_600_000
    val days = hours / 24
    return when {
        hours < 1 -> "just now"
        days < 1 -> "$hours h ago"
        days == 1L -> "yesterday"
        else -> "$days days ago"
    }
}
