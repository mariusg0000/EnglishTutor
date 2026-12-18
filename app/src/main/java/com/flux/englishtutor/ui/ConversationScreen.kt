/*
 * WHAT: Shows the session title, voice orb, status/timer, live transcript and shared Mute/End controls.
 * HOW: Starts the requested lesson, new-lesson session, level check or selected mistake practice.
 * Level-check End evaluates sufficient evidence; regular-lesson End offers an optional review.
 * Mistake-practice End leaves without review generation or lesson-progress writes. Back/background
 * stops any session without generating a review. Configuration changes retain the activity-owned
 * session. The screen stays on while shown. Transcript following pauses when the user scrolls
 * away from the end and resumes when they return.
 */
package com.flux.englishtutor.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flux.englishtutor.conversation.ConversationUiState
import com.flux.englishtutor.conversation.ConversationViewModel
import com.flux.englishtutor.conversation.SessionStatus
import com.flux.englishtutor.conversation.TranscriptTurn
import com.flux.englishtutor.lesson.Lesson
import com.flux.englishtutor.prompt.LevelCheckResult
import com.flux.englishtutor.review.SavedMistake
import com.flux.englishtutor.settings.AppSettings
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    viewModel: ConversationViewModel,
    settings: AppSettings,
    lessonId: String?,
    levelCheck: Boolean,
    onLeave: () -> Unit,
    onApplyLevel: (level: String) -> Unit,
    settingsErrorMessage: String? = null,
    savingSettings: Boolean = false,
    mistakes: List<SavedMistake>? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.start(settings, lessonId, levelCheck, mistakes) }

    // Sessions run only in the foreground; a configuration change keeps the session.
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) onLeave()
    }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val reviewEnd = state.reviewEnd
    if (reviewEnd != null) {
        Scaffold(topBar = { TopAppBar(title = { Text(reviewEnd.source.lessonTitle) }) }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                LessonReviewEnd(reviewEnd, viewModel::requestSessionReview, onLeave)
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(state.lessonTitle.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val result = state.levelCheckResult
            if (state.status != SessionStatus.Evaluated || result == null) {
                VoiceOrb(state.status, state.muted)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                text = "${statusLabel(state)} · ${formatElapsed(state.elapsedSeconds)}",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            listOfNotNull(state.errorMessage, state.progressSaveError, settingsErrorMessage).forEach {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
            if (state.status == SessionStatus.Evaluated && result != null) {
                LevelCheckResultView(result, currentLevel = settings.level, modifier = Modifier.weight(1f).fillMaxWidth())
            } else {
                Transcript(state.transcript, Modifier.weight(1f).fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))
            if (state.status == SessionStatus.Evaluated && result != null) {
                LevelChoice(
                    assessed = result.level, current = settings.level, onApplyLevel = onApplyLevel,
                    onLeave = onLeave, enabled = !savingSettings,
                )
            } else if (state.status == SessionStatus.Error && state.canRetryEvaluation) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onLeave, modifier = Modifier.weight(1f).height(56.dp)) { Text("Back to Home") }
                    Button(onClick = viewModel::retryEvaluation, modifier = Modifier.weight(1f).height(56.dp)) { Text("Try again") }
                }
            } else if (state.status == SessionStatus.Error) {
                Button(
                    onClick = onLeave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) { Text("Back to Home") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    FilledTonalIconButton(
                        onClick = viewModel::toggleMute,
                        enabled = state.status !in setOf(
                            SessionStatus.Idle, SessionStatus.Preparing, SessionStatus.Connecting, SessionStatus.Evaluating,
                        ),
                        modifier = Modifier.size(72.dp),
                    ) {
                        Icon(
                            imageVector = if (state.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = if (state.muted) "Unmute" else "Mute",
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    FilledIconButton(
                        onClick = { if (!viewModel.endLevelCheck() && !viewModel.endLessonForReview()) onLeave() },
                        modifier = Modifier.size(72.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End session", modifier = Modifier.size(32.dp))
                    }
                }
            }
        }
    }
}

/**
 * WHAT: Displays a graded check's CEFR scale, evidence and informational focus title.
 * HOW: This presentation has no actions or persistence; historical callers supply the stored
 * previous level and neutral labels rather than implying current Settings or a new lesson.
 */
@Composable
internal fun LevelCheckResultView(
    result: LevelCheckResult,
    currentLevel: String,
    modifier: Modifier,
    currentLevelLabel: String = "Level in Settings",
    focusLabel: String = "Added to Home",
    introduction: String? = null,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (introduction != null) Text(introduction, style = MaterialTheme.typography.bodyLarge)
        Text("Your level: ${result.level}", style = MaterialTheme.typography.headlineMedium)
        CefrScale(assessed = result.level, current = currentLevel)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .size(14.dp)
                    .border(2.dp, MaterialTheme.colorScheme.tertiary, RoundedCornerShape(4.dp)),
            )
            Text(
                text = "$currentLevelLabel: $currentLevel",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(result.summary, style = MaterialTheme.typography.bodyLarge)
        ResultPoints(
            title = "Strengths",
            points = result.strengths,
            icon = Icons.Rounded.CheckCircle,
            container = MaterialTheme.colorScheme.primaryContainer,
            content = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        ResultPoints(
            title = "To work on",
            points = result.weaknesses,
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            container = MaterialTheme.colorScheme.tertiaryContainer,
            content = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        FocusLessonCard(result.focusTitle, focusLabel)
    }
}

/**
 * WHAT: The six CEFR levels as segments: filled up to the assessed level, which is emphasized, with
 *       the current level outlined in the tertiary color.
 */
@Composable
private fun CefrScale(assessed: String, current: String) {
    val assessedIndex = AppSettings.LEVELS.indexOf(assessed)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AppSettings.LEVELS.forEachIndexed { index, level ->
            val container = when {
                index == assessedIndex -> MaterialTheme.colorScheme.primary
                index < assessedIndex -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHighest
            }
            val content = when {
                index == assessedIndex -> MaterialTheme.colorScheme.onPrimary
                index < assessedIndex -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val shape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .background(container, shape)
                    .then(if (level == current) Modifier.border(2.dp, MaterialTheme.colorScheme.tertiary, shape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = level,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (index == assessedIndex) FontWeight.Bold else FontWeight.Medium,
                    color = content,
                )
            }
        }
    }
}

/** A tinted card with a title and one row per point, each led by [icon]; nothing when there are no points. */
@Composable
private fun ResultPoints(title: String, points: List<String>, icon: ImageVector, container: Color, content: Color) {
    if (points.isEmpty()) return
    Surface(
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            points.forEach { point ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp),
                    )
                    Text(point, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/**
 * WHAT: Shows the associated focus title without an action or a claim that the lesson still exists.
 * HOW: Live results label the newly added lesson; history supplies a neutral informational label.
 */
@Composable
private fun FocusLessonCard(title: String, label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LessonTile(Lesson(id = "", title = title, request = "", custom = true))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Apply or keep the assessed level when it differs from the current one; otherwise only back to Home. */
@Composable
private fun LevelChoice(assessed: String, current: String, onApplyLevel: (String) -> Unit, onLeave: () -> Unit, enabled: Boolean) {
    if (assessed == current) {
        Button(
            onClick = onLeave,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) { Text("Back to Home") }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onLeave, enabled = enabled, modifier = Modifier.weight(1f).height(56.dp)) { Text("Keep $current") }
            Button(onClick = { onApplyLevel(assessed) }, enabled = enabled, modifier = Modifier.weight(1f).height(56.dp)) { Text("Apply $assessed") }
        }
    }
}

/**
 * WHAT: The session's messages, learner on the right and tutor on the left, with a button that
 *       returns to the latest message while the list is not following it.
 * HOW:  Following is decided when a scroll ends: it follows when the scroll stopped at the end.
 *       The trailing spacer item makes scrolling to the last index show the bottom of a long last
 *       message.
 */
@Composable
private fun Transcript(transcript: List<TranscriptTurn>, modifier: Modifier) {
    val listState = rememberLazyListState()
    var following by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) following = !listState.canScrollForward
        }
    }
    // The end spacer's index, from the transcript itself: the layout may not include new messages yet.
    val endIndex = transcript.sumOf { (if (it.learner.isNotBlank()) 1 else 0) + (if (it.tutor.isNotBlank()) 1 else 0) }
    LaunchedEffect(transcript, following) {
        if (following && transcript.isNotEmpty()) listState.scrollToItem(endIndex)
    }

    Box(modifier) {
        if (transcript.isEmpty()) {
            Text(
                text = "The conversation will appear here.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            transcript.forEachIndexed { index, turn ->
                if (turn.learner.isNotBlank()) {
                    item(key = "learner-$index") { Message(turn.learner, fromLearner = true) }
                }
                if (turn.tutor.isNotBlank()) {
                    item(key = "tutor-$index") { Message(turn.tutor, fromLearner = false) }
                }
            }
            item(key = "end") { Spacer(Modifier.height(1.dp)) }
        }
        if (!following) {
            SmallFloatingActionButton(
                onClick = {
                    following = true
                    scope.launch { listState.animateScrollToItem(endIndex) }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Scroll to latest")
            }
        }
    }
}

/** One message: the tutor's on the left after its avatar, the learner's on the right in the primary color. */
@Composable
private fun Message(text: String, fromLearner: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (fromLearner) 48.dp else 0.dp, end = if (fromLearner) 0.dp else 48.dp),
        horizontalArrangement = if (fromLearner) Arrangement.End else Arrangement.spacedBy(8.dp),
    ) {
        if (!fromLearner) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(colors.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.RecordVoiceOver,
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        // The corner next to the speaker stays sharp, as in chat apps.
        Surface(
            shape = if (fromLearner) {
                RoundedCornerShape(topStart = 20.dp, topEnd = 4.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
            } else {
                RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
            },
            color = if (fromLearner) colors.primary else colors.surfaceContainerHigh,
        ) {
            Text(
                text = text.trim(),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/**
 * WHAT: The voice orb: a 120dp circle that shows the session state at a glance.
 * HOW: Speaking pulses the gradient core and sends out rings; listening breathes slowly; muted,
 * paused and finished states are neutral and still; preparing, connecting, reconnecting and
 * evaluating spin an arc around the core; an error uses the error colors. The motion is
 * decorative, not driven by the audio level.
 */
@Composable
private fun VoiceOrb(status: SessionStatus, muted: Boolean) {
    val colors = MaterialTheme.colorScheme
    val speaking = status == SessionStatus.Speaking
    val listening = status == SessionStatus.Listening && !muted
    val busy = status in setOf(
        SessionStatus.Idle, SessionStatus.Preparing, SessionStatus.Connecting, SessionStatus.Reconnecting, SessionStatus.Evaluating,
    )
    val (gradient, content) = when {
        speaking -> listOf(colors.primary, colors.secondary) to colors.onPrimary
        listening -> listOf(colors.primaryContainer, colors.secondaryContainer) to colors.onPrimaryContainer
        status == SessionStatus.Error -> listOf(colors.errorContainer, colors.errorContainer) to colors.onErrorContainer
        else -> listOf(colors.surfaceContainerHighest, colors.surfaceVariant) to colors.onSurfaceVariant
    }
    val transition = rememberInfiniteTransition(label = "orb")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (speaking) 1.08f else if (listening) 1.05f else 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = if (speaking) 700 else 1600), RepeatMode.Reverse),
        label = "scale",
    )
    // Ring progress: 0 at the core's edge, 1 at the orb's edge.
    val ring by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400, easing = LinearEasing)),
        label = "ring",
    )
    val ringColor = colors.primary
    Box(
        modifier = Modifier
            .size(120.dp)
            .drawBehind {
                if (speaking) {
                    val core = 44.dp.toPx()
                    val spread = size.minDimension / 2 - core
                    listOf(ring, (ring + 0.5f) % 1f).forEach { p ->
                        drawCircle(
                            color = ringColor.copy(alpha = 0.5f * (1f - p)),
                            radius = core + spread * p,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(color = colors.primary, strokeWidth = 3.dp, modifier = Modifier.size(104.dp))
        }
        Box(
            modifier = Modifier
                .size(88.dp)
                .scale(scale)
                .background(Brush.linearGradient(gradient), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val icon = when (status) {
                SessionStatus.Speaking -> Icons.Filled.GraphicEq
                SessionStatus.Listening -> if (muted) Icons.Filled.MicOff else Icons.Filled.Mic
                SessionStatus.Paused -> Icons.Filled.Pause
                SessionStatus.Error -> Icons.Filled.ErrorOutline
                SessionStatus.Evaluated -> Icons.Filled.Check
                SessionStatus.Idle, SessionStatus.Preparing, SessionStatus.Connecting, SessionStatus.Reconnecting,
                SessionStatus.Evaluating, SessionStatus.Ended -> null
            }
            if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(36.dp))
        }
    }
}

private fun statusLabel(state: ConversationUiState): String = when (state.status) {
    SessionStatus.Idle, SessionStatus.Preparing -> "Preparing lesson…"
    SessionStatus.Connecting -> "Connecting…"
    SessionStatus.Listening -> if (state.muted) "Muted" else "Listening…"
    SessionStatus.Speaking -> "Tutor is speaking"
    SessionStatus.Paused -> "Paused — audio interrupted"
    SessionStatus.Reconnecting -> "Reconnecting…"
    SessionStatus.Evaluating -> "Checking your level…"
    SessionStatus.Evaluated -> "Level check complete"
    SessionStatus.Error -> "Session ended"
    SessionStatus.Ended -> "Session ended"
}

/** Session timer text: `mm:ss`, or `h:mm:ss` from one hour on. */
internal fun formatElapsed(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    val secs = seconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, secs)
    }
}
