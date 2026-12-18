package com.flux.englishtutor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.flux.englishtutor.conversation.ConversationViewModel
import com.flux.englishtutor.lesson.LessonListing
import com.flux.englishtutor.lesson.LessonStore
import com.flux.englishtutor.lesson.TextLessonCreator
import com.flux.englishtutor.levelcheck.LevelCheckListing
import com.flux.englishtutor.levelcheck.LevelCheckStore
import com.flux.englishtutor.prompt.Prompts
import com.flux.englishtutor.prompt.TopicPreparer
import com.flux.englishtutor.review.MistakeJson
import com.flux.englishtutor.review.MistakePractice
import com.flux.englishtutor.review.ReviewListing
import com.flux.englishtutor.review.SavedMistake
import com.flux.englishtutor.review.SessionReviewStore
import com.flux.englishtutor.settings.SettingsViewModel
import com.flux.englishtutor.ui.ConversationScreen
import com.flux.englishtutor.ui.HomeScreen
import com.flux.englishtutor.ui.LevelHistoryScreen
import com.flux.englishtutor.ui.MistakesScreen
import com.flux.englishtutor.ui.SavedReviewsScreen
import com.flux.englishtutor.ui.SettingsScreen
import com.flux.englishtutor.ui.TextLessonScreen
import com.flux.englishtutor.ui.theme.EnglishTutorTheme
import java.io.IOException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EnglishTutorTheme {
                EnglishTutorApp()
            }
        }
    }
}

private enum class Screen { Home, Settings, Conversation, LevelHistory, TextLesson, SavedReviews, Mistakes }

@Composable
private fun EnglishTutorApp(viewModel: SettingsViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var micDenied by rememberSaveable { mutableStateOf(false) }
    // The lesson to open; null opens the new-lesson session.
    var lessonId by rememberSaveable { mutableStateOf<String?>(null) }
    // The session to open is the level check (lessonId is then unused).
    var levelCheck by rememberSaveable { mutableStateOf(false) }
    // Keep the selected payload through recreation without writing a practice record.
    var practiceMistakes by rememberSaveable(
        stateSaver = listSaver<List<SavedMistake>, String>(
            save = { it.map(MistakeJson::encode) },
            restore = { it.map(MistakeJson::decode) },
        ),
    ) { mutableStateOf(emptyList<SavedMistake>()) }
    var reviewLessonId by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val lessonStore = remember { LessonStore(context) }
    // Bumped after a lesson is restarted or deleted on Home, so the list reloads.
    var lessonsVersion by remember { mutableIntStateOf(0) }
    var lessonLoadError by remember { mutableStateOf<String?>(null) }
    var lessonActionError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        if (granted) screen = Screen.Conversation
    }
    // Draw nothing until DataStore has emitted, so screens never show placeholder values.
    val current = settings ?: return
    fun openSession(id: String?, check: Boolean, mistakes: List<SavedMistake> = emptyList()) {
        viewModel.clearSaveError()
        lessonId = id
        levelCheck = check
        practiceMistakes = mistakes
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) screen = Screen.Conversation else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    when (screen) {
        Screen.Home -> {
            // Reloaded each time Home is shown, so a lesson practiced meanwhile shows its new state.
            val listing by produceState<LessonListing?>(null, lessonsVersion, current.level) {
                value = null
                lessonLoadError = null
                try {
                    value = lessonStore.all(current.level)
                } catch (e: IOException) {
                    lessonLoadError = "Could not load lessons: ${e.message ?: e.javaClass.simpleName}. Try again."
                }
            }
            HomeScreen(
                settings = current,
                lessons = listing?.lessons,
                micPermissionDenied = micDenied,
                errorMessage = lessonActionError ?: lessonLoadError ?: listing?.warning,
                onRetryLessons = {
                    lessonActionError = null
                    lessonsVersion++
                },
                onOpenLesson = { openSession(it, false) },
                onRestartLesson = { lesson ->
                    scope.launch {
                        lessonActionError = null
                        try {
                            lessonStore.save(lesson.restarted())
                            lessonsVersion++
                        } catch (e: IOException) {
                            lessonActionError = "Could not restart the lesson: ${e.message ?: e.javaClass.simpleName}. Try Restart again from lesson options."
                        }
                    }
                },
                onDeleteLesson = { lesson ->
                    scope.launch {
                        lessonActionError = null
                        try {
                            lessonStore.delete(lesson.id)
                            lessonsVersion++
                        } catch (e: IOException) {
                            lessonActionError = "Could not delete the lesson: ${e.message ?: e.javaClass.simpleName}. Try Delete again from lesson options."
                        }
                    }
                },
                onNewLessonByVoice = { openSession(null, false) },
                onNewLessonByText = { screen = Screen.TextLesson },
                onCheckLevel = { openSession(null, true) },
                onOpenLevelHistory = { screen = Screen.LevelHistory },
                onOpenMistakes = { screen = Screen.Mistakes },
                onOpenReviews = { id -> reviewLessonId = id; screen = Screen.SavedReviews },
                onOpenSettings = {
                    viewModel.clearSaveError()
                    screen = Screen.Settings
                },
            )
        }
        Screen.TextLesson -> {
            val creator = remember {
                val preparer = TopicPreparer()
                TextLessonCreator(
                    prepare = { request, selectedSettings ->
                        val prompt = Prompts.fill(
                            Prompts.load(context, Prompts.TOPIC_PREPARATION),
                            mapOf(
                                "level" to selectedSettings.level,
                                "native_language" to selectedSettings.nativeLanguage,
                                "topic" to request,
                            ),
                        )
                        preparer.prepare(selectedSettings.apiKey, selectedSettings.textModel, prompt)
                    },
                    save = { lessonStore.save(it) },
                )
            }
            TextLessonScreen(
                settings = current,
                creator = creator,
                onCreated = { id ->
                    // Home remains visible if the ordinary microphone request is denied.
                    screen = Screen.Home
                    openSession(id, false)
                },
                onBack = { screen = Screen.Home },
            )
        }
        Screen.LevelHistory -> {
            val historyStore = remember { LevelCheckStore(context) }
            var historyVersion by remember { mutableIntStateOf(0) }
            var historyError by remember { mutableStateOf<String?>(null) }
            val history by produceState<LevelCheckListing?>(null, historyVersion) {
                value = null
                historyError = null
                try {
                    value = historyStore.all()
                } catch (e: IOException) {
                    historyError = "Could not load level history: ${e.message ?: e.javaClass.simpleName}. Try again."
                }
            }
            LevelHistoryScreen(
                listing = history,
                errorMessage = historyError,
                onRetry = { historyVersion++ },
                onBack = { screen = Screen.Home },
            )
        }
        Screen.SavedReviews -> {
            val store = remember { SessionReviewStore(context) }
            var version by remember { mutableIntStateOf(0) }
            var error by remember { mutableStateOf<String?>(null) }
            val listing by produceState<ReviewListing?>(null, reviewLessonId, version) {
                value = null
                error = null
                try {
                    value = store.all(reviewLessonId)
                } catch (e: IOException) {
                    error = "Could not load session reviews: ${e.message ?: e.javaClass.simpleName}. Try again."
                }
            }
            SavedReviewsScreen(
                listing = listing, errorMessage = error,
                onRetry = { version++ }, onBack = { screen = Screen.Home },
            )
        }
        Screen.Mistakes -> MistakesScreen(
            onBack = { screen = Screen.Home },
            onPractice = { selected ->
                if (current.apiKey.isNotBlank() && MistakePractice.canStart(selected.size)) {
                    openSession(null, false, selected)
                }
            },
            hasApiKey = current.apiKey.isNotBlank(),
            micPermissionDenied = micDenied,
        )
        Screen.Settings -> {
            BackHandler { if (!saveState.saving) screen = Screen.Home }
            SettingsScreen(
                initial = current,
                saving = saveState.saving,
                errorMessage = saveState.errorMessage,
                onSave = { viewModel.save(it) { screen = Screen.Home } },
                onBack = { if (!saveState.saving) screen = Screen.Home },
            )
        }
        Screen.Conversation -> {
            val conversation: ConversationViewModel = viewModel()
            val leave = {
                conversation.stop()
                screen = Screen.Home
            }
            BackHandler { if (!saveState.saving) leave() }
            ConversationScreen(
                viewModel = conversation,
                settings = current,
                settingsErrorMessage = saveState.errorMessage,
                savingSettings = saveState.saving,
                lessonId = lessonId,
                levelCheck = levelCheck,
                mistakes = practiceMistakes.takeIf { it.isNotEmpty() },
                onLeave = leave,
                onApplyLevel = { level ->
                    viewModel.save(current.copy(level = level), onSaved = leave)
                },
            )
        }
    }
}
