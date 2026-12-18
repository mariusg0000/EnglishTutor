/*
 * WHAT: Browses saved CEFR checks and their evidence without changing the learner's level.
 * HOW: The caller supplies local read results and Retry; this screen only selects a record.
 * Detail reuses the result presentation without Apply/Keep or lesson creation, and both views
 * scroll using the existing theme. Selection survives configuration changes by evaluation time.
 */
package com.flux.englishtutor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flux.englishtutor.levelcheck.LevelCheckListing
import java.text.DateFormat
import java.util.Date

/**
 * WHAT: Shows history loading, failure, empty/list and read-only detail states.
 * HOW: Back from a selected record returns to the list; list Back delegates to Home.
 * No API key or microphone permission is needed to browse locally saved results.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelHistoryScreen(
    listing: LevelCheckListing?,
    errorMessage: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    var selectedTime by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = listing?.records?.firstOrNull { it.time == selectedTime }
    val back = { if (selected != null) selectedTime = null else onBack() }
    BackHandler(onBack = back)
    val estimateNote = "Transcript-based estimates, not pronunciation scores or certified assessments."
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selected == null) "Level history" else "Level check result") },
                navigationIcon = {
                    IconButton(onClick = back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (selected != null) {
            LevelCheckResultView(
                result = selected.result,
                currentLevel = selected.levelBefore,
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                currentLevelLabel = "Level before check",
                focusLabel = "Focus lesson",
                introduction = "${levelCheckDate(selected.time)}\n$estimateNote",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Text(estimateNote, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val feedback = errorMessage ?: listing?.warning
                if (feedback != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(feedback, color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
                if (listing == null && errorMessage == null) {
                    item { CircularProgressIndicator() }
                } else if (listing != null && listing.records.isEmpty() && listing.warning == null) {
                    item {
                        Text("No level checks yet. Use Check my level on Home to start a spoken check.",
                            style = MaterialTheme.typography.bodyLarge)
                    }
                }
                items(listing?.records.orEmpty(), key = { it.time }) { record ->
                    ElevatedCard(
                        onClick = { selectedTime = record.time },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(levelCheckDate(record.time), style = MaterialTheme.typography.titleMedium)
                            Text("Assessed ${record.result.level} · Previous ${record.levelBefore}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

private fun levelCheckDate(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))
