/*
 * WHAT: Automatic post-End review progress and local read-only saved-review browsing.
 * HOW: Accepted corrections are saved to My mistakes by the review flow, not here; these views
 * reuse the brand theme and never start audio or model work on entry.
 */
package com.flux.englishtutor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flux.englishtutor.review.ReviewEndState
import com.flux.englishtutor.review.ReviewListing
import com.flux.englishtutor.review.SessionReview
import java.text.DateFormat
import java.util.Date

/**
 * WHAT: Shows the automatic review started by End, its result, and retry after failures.
 * HOW: Empty learner evidence makes no call; the button appears only after an error.
 */
@Composable
fun LessonReviewEnd(state: ReviewEndState, onGenerate: () -> Unit, onLeave: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Review your session", style = MaterialTheme.typography.headlineMedium)
        Text(state.source.lessonTitle, style = MaterialTheme.typography.titleLarge)
        Text("Your session is reviewed automatically: corrections worth keeping are saved to My mistakes, with a next practice goal.",
            style = MaterialTheme.typography.bodyLarge)
        if (!state.source.hasLearnerSpeech) {
            Text("No learner speech was captured, so there is nothing to review.")
        }
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.working) {
            CircularProgressIndicator()
            Text("Reviewing your session and saving your mistakes…")
        }
        val record = state.record
        if (record != null) {
            Text("Review saved", style = MaterialTheme.typography.titleMedium)
            val count = record.result.corrections.size
            Text(if (count == 1) "1 correction saved to My mistakes." else "$count corrections saved to My mistakes.")
            SessionReviewContent(record)
        } else if (state.errorMessage != null) {
            Button(
                onClick = onGenerate,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Try again") }
        }
        OutlinedButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) { Text("Back to Home") }
    }
}

/**
 * WHAT: Shows accepted feedback without inferring pronunciation quality from transcriptions.
 * HOW: Evidence pairs stack vertically; original speech-recognition wording is not struck out.
 */
@Composable
internal fun SessionReviewContent(record: SessionReview) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(reviewDate(record.time), style = MaterialTheme.typography.labelLarge)
        Text("Based on the session transcript, not a pronunciation assessment.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(record.result.summary, style = MaterialTheme.typography.bodyLarge)
        Text("Next practice goal", style = MaterialTheme.typography.titleMedium)
        Text(record.result.objective, style = MaterialTheme.typography.bodyLarge)
        if (record.result.corrections.isEmpty()) Text("No supported grammar or vocabulary corrections to show.")
        record.result.corrections.forEach { correction ->
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("You said · Turn ${correction.learnerTurn}", style = MaterialTheme.typography.labelLarge)
                    Text(correction.original, style = MaterialTheme.typography.bodyLarge)
                    Text("Tutor's correction · Turn ${correction.tutorTurn}", style = MaterialTheme.typography.labelLarge)
                    Text(correction.corrected, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/**
 * WHAT: Lists saved reviews without model calls; detail is read-only.
 * HOW: Selection is saved by record identity. Back returns detail -> list -> Home.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedReviewsScreen(
    listing: ReviewListing?,
    errorMessage: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = listing?.records?.firstOrNull { it.id == selectedId }
    val back = { if (selected != null) selectedId = null else onBack() }
    BackHandler(onBack = back)
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (selected == null) "Session reviews" else "Session review") },
            navigationIcon = {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
        )
    }) { padding ->
        if (selected != null) {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(selected.source.lessonTitle, style = MaterialTheme.typography.titleLarge)
                SessionReviewContent(selected)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val feedback = errorMessage ?: listing?.warning
                if (feedback != null) item {
                    Text(feedback, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onRetry) { Text("Retry") }
                }
                if (listing == null && errorMessage == null) item { CircularProgressIndicator() }
                if (listing != null && listing.records.isEmpty() && listing.warning == null) item {
                    Text("No saved reviews yet. A review is created automatically when you choose End in a lesson.")
                }
                items(listing?.records.orEmpty(), key = { it.id }) { record ->
                    ElevatedCard(onClick = { selectedId = record.id }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(reviewDate(record.time), style = MaterialTheme.typography.titleMedium)
                            Text(record.result.summary, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

private fun reviewDate(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))
