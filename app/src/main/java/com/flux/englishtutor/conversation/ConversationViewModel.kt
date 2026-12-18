/*
 * WHAT: Runs one live voice session for a lesson (lesson preparation, Live connections,
 * microphone, playback, audio focus and routing) and exposes its UI state: status, lesson title,
 * mute, elapsed time, error message.
 * HOW: Activity-scoped, so the session survives configuration changes; the screen calls start()
 * on entry and stop() on exit. Server callbacks are moved to the main thread, and callbacks from
 * a replaced connection are dropped, so session fields are touched only there; the capture
 * thread reads only the volatile readyClient. Audio runs in communication mode so the platform
 * echo canceler gets the playback reference; the speaker replaces the earpiece unless a headset
 * is connected. Audio focus loss (for example a phone call) pauses the session until focus
 * returns.
 * Lessons: before connecting, the lesson is loaded; on its first opening only, the text model
 * prepares its instruction, which is saved with the lesson. End folds the session transcript into
 * the recap in the background; when the lesson still has a transcript at opening (End failed or was
 * skipped), the text model first turns it and the earlier recap into a new recap, which is
 * saved while the transcript is cleared. The instruction and the recap fill the base template
 * asset into the system instruction; a failure ends the session with an error before any audio
 * starts. Each fresh connection (without a resumption handle) gets a start message: "Resume" when
 * the lesson has a recap, so the tutor welcomes the learner back, otherwise "Start", so the tutor
 * opens the scenario; a resumed connection continues where it was. The input and output
 * transcriptions of each finished turn are appended to the lesson's transcript and saved.
 * New lesson: without a lesson id, the session uses the new-lesson template and offers the
 * create_lesson tool. On a call, the microphone is held and the text model prepares the requested
 * topic; the lesson is saved as created by voice, and the session switches to it (a fresh session
 * of that lesson, whose instruction is now saved). If preparation fails, the error is shown and
 * returned to the tutor, and the new-lesson session goes on.
 * Explicit End captures the current lesson session and starts its separate review, saving
 * accepted corrections to My mistakes; Back/background discard it without generation.
 * Mistake practice: selected pairs fill a local template and reuse Live/audio without tools,
 * REST preparation or persistence. No lesson is attached, so turns and End create no records.
 * Level check: the session uses the level-check template, plays the tutor at speed 1.0 and offers
 * the finish_level_check tool; its transcript is kept in memory only. On the call, or on End once
 * the learner answered at least MIN_LEVEL_CHECK_ANSWERS times, the microphone is held, the tutor's
 * remaining audio plays out, the session closes, and the text model grades the transcript. A graded
 * check is saved in the history and adds its focus lesson (created by voice, without an
 * instruction, so it is prepared on its first opening); a failed grading can be retried.
 * Long sessions: the server limits each connection (about 10 minutes) and announces its end with
 * goAway. The session then swaps to a new connection that resumes from the latest resumption
 * handle, after the tutor's current turn has been generated. An unexpected drop after the first
 * successful setup is retried with backoff; if the server rejects the handle (the session expired
 * or a dead connection still holds it), the session restarts without it. Playback and capture
 * keep running during a swap, so tutor audio already received is not cut off. Quota exhaustion
 * ends the session.
 */
package com.flux.englishtutor.conversation

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flux.englishtutor.audio.AudioCapture
import com.flux.englishtutor.audio.AudioPlayer
import com.flux.englishtutor.lesson.Lesson
import com.flux.englishtutor.lesson.LessonStore
import com.flux.englishtutor.lesson.foldTranscriptIntoRecap
import com.flux.englishtutor.lesson.lessonRequest
import com.flux.englishtutor.lesson.transcriptTurn
import com.flux.englishtutor.levelcheck.LevelCheckRecord
import com.flux.englishtutor.levelcheck.LevelCheckEvaluation
import com.flux.englishtutor.levelcheck.LevelCheckStore
import com.flux.englishtutor.live.CloseCause
import com.flux.englishtutor.live.LiveClient
import com.flux.englishtutor.live.LiveProtocol
import com.flux.englishtutor.live.ServerEvent
import com.flux.englishtutor.prompt.LevelCheckResult
import com.flux.englishtutor.prompt.Prompts
import com.flux.englishtutor.prompt.TopicPreparer
import com.flux.englishtutor.review.MistakePractice
import com.flux.englishtutor.review.MistakeStore
import com.flux.englishtutor.review.SavedMistake
import com.flux.englishtutor.review.ReviewEndState
import com.flux.englishtutor.review.ReviewGeneration
import com.flux.englishtutor.review.ReviewJson
import com.flux.englishtutor.review.ReviewSource
import com.flux.englishtutor.review.ReviewTurn
import com.flux.englishtutor.review.saveReviewWithMistakes
import com.flux.englishtutor.review.SessionReview
import com.flux.englishtutor.review.SessionReviewStore
import com.flux.englishtutor.settings.AppSettings
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SessionStatus { Idle, Preparing, Connecting, Listening, Speaking, Paused, Reconnecting, Evaluating, Evaluated, Error, Ended }

/** One turn of the on-screen transcript; a side is empty until its transcription arrives. */
data class TranscriptTurn(val learner: String = "", val tutor: String = "")

/**
 * WHAT: The transcript with [current] as its last turn.
 * HOW:  While the turn is open, [current] replaces the last turn; otherwise it starts a new one.
 */
internal fun withCurrentTurn(transcript: List<TranscriptTurn>, turnOpen: Boolean, current: TranscriptTurn): List<TranscriptTurn> =
    if (turnOpen && transcript.isNotEmpty()) transcript.dropLast(1) + current else transcript + current

/** The fewest learner answers for which End evaluates a level check; fewer cannot support a level. */
internal const val MIN_LEVEL_CHECK_ANSWERS = 5

/** The learner answered often enough for End to evaluate the level check. */
internal fun enoughAnswersToEvaluate(transcript: List<TranscriptTurn>): Boolean =
    transcript.count { it.learner.isNotBlank() } >= MIN_LEVEL_CHECK_ANSWERS

/**
 * WHAT: Captures only a regular lesson's current-session transcript for an explicit End.
 * HOW: No recap/history is included; null excludes checks and topic-selection sessions.
 * The independent snapshot remains usable after audio release clears the active lesson.
 */
internal fun lessonReviewSource(
    lesson: Lesson?,
    levelCheck: Boolean,
    newLesson: Boolean,
    transcript: List<TranscriptTurn>,
): ReviewSource? = if (lesson == null || levelCheck || newLesson) null else ReviewSource(
    lesson.id, lesson.title, transcript.map { ReviewTurn(it.learner, it.tutor) },
)

/**
 * WHAT: Applies a focus change to the displayed session status.
 * HOW: Connecting and work states remain visible; the independent paused flag governs audio
 * until setup completes. Regaining focus must not hide an ongoing reconnect or preparation.
 */
internal fun statusAfterFocusChange(status: SessionStatus, focused: Boolean): SessionStatus = when {
    focused && status == SessionStatus.Paused -> SessionStatus.Listening
    !focused && (status == SessionStatus.Listening || status == SessionStatus.Speaking) -> SessionStatus.Paused
    else -> status
}

data class ConversationUiState(
    val status: SessionStatus = SessionStatus.Idle,
    val lessonTitle: String? = null,
    val muted: Boolean = false,
    val elapsedSeconds: Long = 0,
    val errorMessage: String? = null,
    /** A recoverable turn-save failure; audio continues and the next successful save clears it. */
    val progressSaveError: String? = null,
    /** The current session's turns, oldest first; the last one may still be in progress. */
    val transcript: List<TranscriptTurn> = emptyList(),
    /** The graded level check, shown while the status is Evaluated. */
    val levelCheckResult: LevelCheckResult? = null,
    /** The level check's grading failed; it can be graded again on the same transcript. */
    val canRetryEvaluation: Boolean = false,
    /** Automatic post-End review; null on Back/background and non-lesson sessions. */
    val reviewEnd: ReviewEndState? = null,
)

class ConversationViewModel(application: Application) : AndroidViewModel(application) {

    private val audioManager = application.getSystemService(AudioManager::class.java)
    private val _state = MutableStateFlow(ConversationUiState())
    val state: StateFlow<ConversationUiState> = _state.asStateFlow()

    private val topicPreparer = TopicPreparer()
    private val lessonStore = LessonStore(application)
    private val levelCheckStore = LevelCheckStore(application)
    private val evaluation = LevelCheckEvaluation()
    private val reviewStore = SessionReviewStore(application)
    private val mistakeStore = MistakeStore(application)
    private val reviewGeneration = ReviewGeneration()
    private var settings: AppSettings? = null
    private var systemInstruction = ""
    /** The open lesson as last saved; null when no session runs. */
    private var lesson: Lesson? = null
    /** The lesson has a recap, so fresh connections resume it instead of starting it. */
    private var resumeLesson = false
    /** The session is the new-lesson session: the tutor asks what to practice and calls create_lesson. */
    private var newLessonSession = false
    /** Prepares the lesson the tutor asked for; non-null while it runs. */
    private var createJob: Job? = null
    /** The session is a level check: no lesson; the transcript is kept in memory and graded at the end. */
    private var levelCheckSession = false
    /** The level check's transcript lines ([transcriptTurn]), graded at the end. */
    private val checkTranscript = StringBuilder()
    /** Waits for the tutor's last audio, then closes the level check; non-null while it runs. */
    private var finishJob: Job? = null
    /** Transcription chunks of the current turn. */
    private val learnerText = StringBuilder()
    private val tutorText = StringBuilder()
    /** The last transcript turn in the UI state is the current, unfinished turn. */
    private var transcriptTurnOpen = false
    private var prepareJob: Job? = null
    /** Folds the ended lesson's transcript into its recap; separate from prepareJob, which the review uses. */
    private var recapJob: Job? = null
    private var client: LiveClient? = null
    /** The current connection once its setup completed; null while connecting or reconnecting. */
    @Volatile private var readyClient: LiveClient? = null
    private var capture: AudioCapture? = null
    private var player: AudioPlayer? = null
    private var ticker: Job? = null
    private var reconnectJob: Job? = null
    private var startedAt = 0L
    @Volatile private var paused = false

    private var resumptionHandle: String? = null
    private var connectedOnce = false
    private var retryAttempt = 0
    private var turnInProgress = false
    private var reconnectAfterTurn = false
    /** The current connection is fresh, so the tutor must be told to open the scenario. */
    private var startPending = false

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener(::onAudioFocusChange)
        .build()

    /**
     * WHAT: Opens selected mistake practice, a level check, a lesson, or new-lesson discovery.
     * HOW: Modes are exclusive. Selected practice has no lesson/tools/REST preparation; ordinary
     * session startup is unchanged. A running session or its end state survives configuration changes.
     */
    fun start(settings: AppSettings, lessonId: String?, levelCheck: Boolean, mistakes: List<SavedMistake>? = null) {
        if (_state.value.status != SessionStatus.Idle) return
        require(mistakes == null || (MistakePractice.canStart(mistakes.size) && lessonId == null && !levelCheck))
        val title = when {
            mistakes != null -> MISTAKE_PRACTICE_TITLE
            levelCheck -> LEVEL_CHECK_TITLE
            lessonId == null -> NEW_LESSON_TITLE
            else -> null
        }
        _state.value = ConversationUiState(SessionStatus.Preparing, lessonTitle = title)
        this.settings = settings
        levelCheckSession = levelCheck
        newLessonSession = lessonId == null && !levelCheck && mistakes == null
        checkTranscript.clear()
        evaluation.reset()
        reviewGeneration.reset()
        prepareJob = viewModelScope.launch {
            when {
                mistakes != null -> prepareTemplateSession(settings, Prompts.MISTAKE_PRACTICE, mistakes)
                levelCheck -> prepareTemplateSession(settings, Prompts.LEVEL_CHECK)
                lessonId == null -> prepareTemplateSession(settings, Prompts.NEW_LESSON)
                else -> prepare(settings, lessonId)
            }
        }
    }

    /**
     * WHAT: Builds a session without a stored lesson from a local template, then starts audio.
     * HOW: Selected practice inserts only its pairs; neither template path uses REST or persistence.
     */
    private suspend fun prepareTemplateSession(settings: AppSettings, path: String, mistakes: List<SavedMistake>? = null) {
        try {
            val template = Prompts.load(getApplication<Application>(), path)
            systemInstruction = if (mistakes != null) {
                MistakePractice.instruction(template, settings, mistakes)
            } else {
                Prompts.fill(template, mapOf("level" to settings.level, "native_language" to settings.nativeLanguage))
            }
        } catch (e: IOException) {
            fail("Could not prepare the session: ${e.message ?: e.javaClass.simpleName}")
            return
        }
        resumeLesson = false
        beginAudio()
    }

    /**
     * Builds the system instruction for the lesson, saving its preparation and its new recap, then
     * starts the audio. The saved instruction is reused at another level while the lesson is in
     * progress ([Lesson.reusableInstruction]); otherwise it is prepared again.
     */
    private suspend fun prepare(settings: AppSettings, lessonId: String) {
        val app = getApplication<Application>()
        val values = mapOf("level" to settings.level, "native_language" to settings.nativeLanguage)
        try {
            val loaded = lessonStore.load(lessonId)
            _state.update { it.copy(lessonTitle = loaded.title) }
            val reused = loaded.reusableInstruction(settings.level)
            val instruction = reused ?: run {
                val metaPrompt =
                    Prompts.fill(Prompts.load(app, Prompts.TOPIC_PREPARATION), values + ("topic" to loaded.request))
                topicPreparer.prepare(settings.apiKey, settings.textModel, metaPrompt).instruction
            }
            val topicValues = values + ("topic_instruction" to instruction)
            val recap = if (loaded.transcript.isEmpty()) {
                loaded.recap
            } else {
                recapOf(settings, loaded, instruction)
            }
            val opened = loaded.copy(
                instruction = instruction,
                instructionLevel = if (reused != null) loaded.instructionLevel else settings.level,
                recap = recap,
                transcript = "",
                lastOpened = System.currentTimeMillis(),
            )
            lessonStore.save(opened)
            lesson = opened
            resumeLesson = recap != null
            val base = Prompts.load(app, Prompts.TUTOR_BASE)
            systemInstruction = Prompts.fill(base, topicValues + ("recap" to recap.orEmpty()))
        } catch (e: IOException) {
            fail("Could not prepare the lesson: ${e.message ?: e.javaClass.simpleName}")
            return
        }
        beginAudio()
    }

    /** The text model's new recap of the lesson's earlier recap and transcript, for [instruction]. */
    private suspend fun recapOf(settings: AppSettings, lesson: Lesson, instruction: String): String {
        val metaPrompt = Prompts.fill(
            Prompts.load(getApplication<Application>(), Prompts.LESSON_RECAP),
            mapOf(
                "level" to settings.level,
                "native_language" to settings.nativeLanguage,
                "topic_instruction" to instruction,
                "recap" to lesson.recap.orEmpty(),
                "transcript" to lesson.transcript,
            ),
        )
        return topicPreparer.recap(settings.apiKey, settings.textModel, metaPrompt)
    }

    private fun beginAudio() {
        if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            fail("Audio is in use by another app.")
            return
        }
        _state.update { it.copy(status = SessionStatus.Connecting) }
        paused = false
        resumptionHandle = null
        connectedOnce = false
        retryAttempt = 0
        turnInProgress = false
        reconnectAfterTurn = false
        learnerText.clear()
        tutorText.clear()
        transcriptTurnOpen = false
        routeToCommunication()
        // The level check measures understanding of natural speech, so it ignores the speed setting.
        val speed = if (levelCheckSession) LEVEL_CHECK_SPEED else checkNotNull(settings).speakingSpeed
        player = AudioPlayer(speed).also { it.start() }
        connect()
    }

    fun toggleMute() {
        val muted = !_state.value.muted
        _state.update { it.copy(muted = muted) }
        if (muted) readyClient?.send(LiveProtocol.audioStreamEndMessage())
    }

    /** Ends the session and returns to the idle state. */
    fun stop() {
        release()
        evaluation.reset()
        reviewGeneration.reset()
        _state.value = ConversationUiState()
    }

    /**
     * WHAT: Stops regular-lesson audio and immediately starts the session review.
     * HOW: Snapshot the current session before release clears its lesson; blank learner evidence
     * still gets an explanatory End screen and makes no text-model call.
     */
    fun endLessonForReview(): Boolean {
        val source = lessonReviewSource(lesson, levelCheckSession, newLessonSession, _state.value.transcript)
            ?: return false
        val ended = lesson
        release()
        val current = settings
        val instruction = ended?.instruction
        if (ended != null && instruction != null && current != null) {
            // A failure leaves the transcript saved; the next opening recaps it.
            recapJob = viewModelScope.launch {
                try {
                    foldTranscriptIntoRecap(ended, { recapOf(current, it, instruction) }, lessonStore::save)
                } catch (_: IOException) {
                }
            }
        }
        reviewGeneration.reset()
        _state.update { it.copy(status = SessionStatus.Ended, reviewEnd = ReviewEndState(source)) }
        requestSessionReview()
        return true
    }

    /**
     * WHAT: Generates the review, then saves it and its accepted corrections; failures stay retryable.
     * HOW: A successful model result and identity survive a storage failure. stop()/background
     * cancels prepareJob through release(), exactly as with other pending REST work.
     */
    fun requestSessionReview() {
        val settings = settings ?: return
        val end = _state.value.reviewEnd ?: return
        if (end.working || end.record != null || !end.source.hasLearnerSpeech) return
        _state.update { it.copy(reviewEnd = end.copy(working = true, errorMessage = null)) }
        prepareJob = viewModelScope.launch {
            try {
                val record = reviewGeneration.run(
                    generate = {
                        val prompt = Prompts.fill(
                            Prompts.load(getApplication<Application>(), Prompts.SESSION_REVIEW),
                            mapOf("level" to settings.level, "source" to ReviewJson.source(end.source).toString()),
                        )
                        val result = topicPreparer.review(settings.apiKey, settings.textModel, prompt, end.source)
                        SessionReview("review-${UUID.randomUUID()}", System.currentTimeMillis(), end.source, result)
                    },
                    save = { record ->
                        saveReviewWithMistakes(record, reviewStore::save) { review, correction ->
                            mistakeStore.save(review, correction)
                        }
                    },
                )
                _state.update { it.copy(reviewEnd = end.copy(record = record)) }
            } catch (e: IOException) {
                val action = if (reviewGeneration.hasGenerated) "save the session review and mistakes" else "review this session"
                _state.update {
                    it.copy(reviewEnd = end.copy(errorMessage = "Could not $action: ${e.message ?: e.javaClass.simpleName}. Try again."))
                }
            }
        }
    }

    /**
     * WHAT: The End button of a level check: evaluates it when the interview is running and the
     *       learner answered at least [MIN_LEVEL_CHECK_ANSWERS] times.
     * HOW:  Returns false when the caller must leave instead (not a level check, too few answers, or
     *       the interview is not running), which cancels the check.
     */
    fun endLevelCheck(): Boolean {
        val state = _state.value
        if (!levelCheckSession || state.status !in INTERVIEW_STATUSES || !enoughAnswersToEvaluate(state.transcript)) {
            return false
        }
        // The learner ended it: the tutor's current sentence is cut and nothing more is received.
        readyClient = null
        client?.close()
        client = null
        player?.interrupt()
        finishLevelCheck()
        return true
    }

    /** Grades the level check's transcript again after a failed grading. */
    fun retryEvaluation() {
        val settings = settings ?: return
        if (!_state.value.canRetryEvaluation) return
        _state.update { it.copy(status = SessionStatus.Evaluating, errorMessage = null, canRetryEvaluation = false) }
        prepareJob = viewModelScope.launch { evaluate(settings) }
    }

    override fun onCleared() = release()

    /** Opens a connection that resumes from the latest handle, or starts fresh without one. */
    private fun connect() {
        val settings = settings ?: return
        lateinit var connection: LiveClient
        connection = LiveClient(object : LiveClient.Listener {
            override fun onEvent(event: ServerEvent) {
                viewModelScope.launch { if (client === connection) onServerEvent(event) }
            }

            override fun onClosed(message: String, cause: CloseCause) {
                viewModelScope.launch { if (client === connection) onConnectionLost(message, cause) }
            }
        })
        client = connection
        startPending = resumptionHandle == null
        val setup = LiveProtocol.setupMessage(
            settings.liveModel, settings.voice, systemInstruction, resumptionHandle,
            createLessonTool = newLessonSession, finishLevelCheckTool = levelCheckSession,
        )
        connection.connect(settings.apiKey, setup)
    }

    private fun onServerEvent(event: ServerEvent) {
        when (event) {
            ServerEvent.SetupComplete -> onReady()
            ServerEvent.Interrupted -> {
                turnInProgress = false
                player?.interrupt()
            }
            is ServerEvent.Audio -> {
                turnInProgress = true
                if (!paused) player?.enqueue(event.pcm)
            }
            ServerEvent.TurnComplete -> {
                turnInProgress = false
                saveTurn()
                if (reconnectAfterTurn) reconnect(0)
            }
            is ServerEvent.InputTranscript -> {
                learnerText.append(event.text)
                showCurrentTurn()
            }
            is ServerEvent.OutputTranscript -> {
                tutorText.append(event.text)
                showCurrentTurn()
            }
            is ServerEvent.CreateLesson -> if (newLessonSession) createLesson(event)
            ServerEvent.FinishLevelCheck -> if (levelCheckSession) finishLevelCheck()
            is ServerEvent.ResumptionHandle -> resumptionHandle = event.handle
            // Swapping mid-turn would lose the rest of the tutor's reply; wait for its end.
            ServerEvent.GoAway -> if (turnInProgress) reconnectAfterTurn = true else reconnect(0)
        }
    }

    private fun onConnectionLost(message: String, cause: CloseCause) {
        if (cause == CloseCause.QuotaExhausted) {
            fail(QUOTA_MESSAGE)
            return
        }
        // A first connection that never completed setup points to a configuration problem.
        if (!connectedOnce) {
            fail(message)
            return
        }
        // The server rejects the handle while a dead connection still holds the session (after a
        // network loss) or once the session expired (about 8 minutes without audio input, e.g.
        // muted); a fresh conversation without the earlier context beats retrying or failing.
        if (cause == CloseCause.ResumeRejected && resumptionHandle != null) {
            resumptionHandle = null
            reconnect(0)
            return
        }
        if (retryAttempt >= RETRY_DELAYS_MS.size) {
            fail(message)
            return
        }
        reconnect(RETRY_DELAYS_MS[retryAttempt++])
    }

    /** Replaces the connection; playback and capture keep running. */
    private fun reconnect(delayMs: Long) {
        readyClient = null
        turnInProgress = false
        reconnectAfterTurn = false
        client?.close()
        client = null
        _state.update { it.copy(status = SessionStatus.Reconnecting) }
        reconnectJob = viewModelScope.launch {
            delay(delayMs)
            connect()
        }
    }

    /** A fresh session must not speak its opening while audio focus is held by another app. */
    private fun sendStartIfReady() {
        if (!startPending || paused) return
        val ready = readyClient ?: return
        startPending = false
        ready.send(LiveProtocol.startMessage(resumeLesson))
    }

    private fun onReady() {
        readyClient = client
        retryAttempt = 0
        sendStartIfReady()
        val status = when {
            finishJob != null -> SessionStatus.Evaluating
            createJob != null -> SessionStatus.Preparing
            paused -> SessionStatus.Paused
            else -> SessionStatus.Listening
        }
        _state.update { it.copy(status = status) }
        if (connectedOnce) return
        connectedOnce = true
        startedAt = SystemClock.elapsedRealtime()
        capture = AudioCapture { pcm ->
            // While a requested lesson is being prepared, or a level check is closing, the learner is not heard.
            val state = _state.value
            if (!state.muted && !paused && state.status != SessionStatus.Preparing && state.status != SessionStatus.Evaluating) {
                readyClient?.send(LiveProtocol.audioMessage(pcm))
            }
        }.also { it.start() }
        ticker = viewModelScope.launch {
            while (isActive) {
                tick()
                delay(TICK_MS)
            }
        }
    }

    /**
     * Prepares and saves the lesson the tutor asked for, then switches the session to it. On failure
     * the error is shown and returned to the tutor, and the new-lesson session goes on.
     */
    private fun createLesson(call: ServerEvent.CreateLesson) {
        val settings = settings ?: return
        if (createJob != null) return
        _state.update { it.copy(status = SessionStatus.Preparing, errorMessage = null) }
        createJob = viewModelScope.launch {
            val request = lessonRequest(call.topic, call.details)
            val created = try {
                val metaPrompt = Prompts.fill(
                    Prompts.load(getApplication<Application>(), Prompts.TOPIC_PREPARATION),
                    mapOf("level" to settings.level, "native_language" to settings.nativeLanguage, "topic" to request),
                )
                val topic = topicPreparer.prepare(settings.apiKey, settings.textModel, metaPrompt)
                // Ids sort by creation, which orders the lessons created by voice on Home.
                Lesson(
                    id = "custom-${System.currentTimeMillis()}",
                    title = topic.title,
                    request = request,
                    custom = true,
                    instruction = topic.instruction,
                    instructionLevel = settings.level,
                ).also { lessonStore.save(it) }
            } catch (e: IOException) {
                createJob = null
                val message = e.message ?: e.javaClass.simpleName
                readyClient?.send(LiveProtocol.createLessonErrorMessage(call.callId, message))
                _state.update {
                    it.copy(
                        status = if (paused) SessionStatus.Paused else SessionStatus.Listening,
                        errorMessage = "Could not create the lesson: $message",
                    )
                }
                return@launch
            }
            // Cleared first, so release() does not cancel this coroutine.
            createJob = null
            release()
            newLessonSession = false
            _state.value = ConversationUiState(SessionStatus.Preparing, lessonTitle = created.title)
            prepareJob = viewModelScope.launch { prepare(settings, created.id) }
        }
    }

    /**
     * Closes the level check once the tutor's remaining audio has played, with the microphone held
     * meanwhile, then grades the transcript.
     */
    private fun finishLevelCheck() {
        val settings = settings ?: return
        if (finishJob != null) return
        _state.update { it.copy(status = SessionStatus.Evaluating, errorMessage = null) }
        finishJob = viewModelScope.launch {
            while (player?.isSpeaking() == true) delay(TICK_MS)
            // The call can come before the turn's end, so the last answer may still be in the open turn.
            saveTurn()
            // Cleared first, so release() does not cancel this coroutine.
            finishJob = null
            release()
            // A reconnection while the audio played out (goAway or a drop) may have changed the status.
            _state.update { it.copy(status = SessionStatus.Evaluating) }
            prepareJob = viewModelScope.launch { evaluate(settings) }
        }
    }

    /**
     * Grades the level check's transcript; on success saves the history record, adds the focus
     * lesson and shows the result, otherwise shows the error with a retry.
     */
    private suspend fun evaluate(settings: AppSettings) {
        val transcript = checkTranscript.toString()
        try {
            val result = evaluation.run(
                grade = {
                    val prompt = Prompts.fill(
                        Prompts.load(getApplication<Application>(), Prompts.LEVEL_CHECK_EVALUATION),
                        mapOf("level" to settings.level, "native_language" to settings.nativeLanguage, "transcript" to transcript),
                    )
                    val assessed = topicPreparer.assess(settings.apiKey, settings.textModel, prompt)
                    LevelCheckRecord(System.currentTimeMillis(), settings.level, assessed, transcript)
                },
                saveHistory = levelCheckStore::save,
                saveFocus = { record ->
                    lessonStore.save(
                        Lesson(
                            id = "custom-${record.time}", title = record.result.focusTitle,
                            request = record.result.focusRequest, custom = true,
                        ),
                    )
                },
            )
            _state.update { it.copy(status = SessionStatus.Evaluated, levelCheckResult = result) }
        } catch (e: IOException) {
            _state.update {
                it.copy(
                    status = SessionStatus.Error,
                    errorMessage = "Could not check your level: ${e.message ?: e.javaClass.simpleName}",
                    canRetryEvaluation = true,
                )
            }
        }
    }

    /** Shows the current turn's transcription so far as the transcript's last turn. */
    private fun showCurrentTurn() {
        val current = TranscriptTurn(learnerText.toString(), tutorText.toString())
        val open = transcriptTurnOpen
        transcriptTurnOpen = true
        _state.update { it.copy(transcript = withCurrentTurn(it.transcript, open, current)) }
    }

    /** Appends the finished turn to the lesson's transcript and saves it; the next opening recaps it. */
    private fun saveTurn() {
        val turn = transcriptTurn(learnerText.toString(), tutorText.toString())
        learnerText.clear()
        tutorText.clear()
        transcriptTurnOpen = false
        if (levelCheckSession) {
            checkTranscript.append(turn)
            return
        }
        val current = lesson ?: return
        if (turn.isEmpty()) return
        val updated = current.copy(transcript = current.transcript + turn)
        lesson = updated
        viewModelScope.launch {
            try {
                lessonStore.save(updated)
                if (lesson?.id == updated.id) _state.update { it.copy(progressSaveError = null) }
            } catch (e: IOException) {
                if (lesson?.id == updated.id) {
                    _state.update {
                        it.copy(progressSaveError = "Could not save progress: ${e.message ?: e.javaClass.simpleName}. Keep practicing to retry.")
                    }
                }
            }
        }
    }

    private fun tick() {
        val speaking = player?.isSpeaking() == true
        _state.update { s ->
            val status = when (s.status) {
                SessionStatus.Listening, SessionStatus.Speaking ->
                    if (speaking) SessionStatus.Speaking else SessionStatus.Listening
                else -> s.status
            }
            s.copy(status = status, elapsedSeconds = (SystemClock.elapsedRealtime() - startedAt) / 1000)
        }
    }

    private fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
            AudioManager.AUDIOFOCUS_GAIN -> resume()
        }
    }

    private fun pause() {
        if (player == null && client == null) return
        paused = true
        player?.interrupt()
        readyClient?.send(LiveProtocol.audioStreamEndMessage())
        _state.update { it.copy(status = statusAfterFocusChange(it.status, focused = false)) }
    }

    private fun resume() {
        if (player == null && client == null) return
        paused = false
        sendStartIfReady()
        _state.update { it.copy(status = statusAfterFocusChange(it.status, focused = true)) }
    }

    private fun fail(message: String) {
        val title = _state.value.lessonTitle
        // The transcript stays readable on the error screen.
        val transcript = _state.value.transcript
        release()
        _state.value = ConversationUiState(SessionStatus.Error, lessonTitle = title, errorMessage = message, transcript = transcript)
    }

    private fun release() {
        prepareJob?.cancel()
        prepareJob = null
        recapJob?.cancel()
        recapJob = null
        createJob?.cancel()
        createJob = null
        finishJob?.cancel()
        finishJob = null
        lesson = null
        ticker?.cancel()
        ticker = null
        reconnectJob?.cancel()
        reconnectJob = null
        readyClient = null
        client?.close()
        client = null
        capture?.stop()
        capture = null
        player?.release()
        player = null
        audioManager.abandonAudioFocusRequest(focusRequest)
        restoreRouting()
    }

    private fun routeToCommunication() {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Communication mode defaults to the earpiece and does not activate Bluetooth SCO/BLE by itself:
            // select a connected headset explicitly, otherwise the speaker.
            val devices = audioManager.availableCommunicationDevices
            val target = devices.firstOrNull { it.type in HEADSET_TYPES }
                ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            target?.let { audioManager.setCommunicationDevice(it) }
        } else {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            @Suppress("DEPRECATION")
            if (outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }) {
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
                audioManager.isSpeakerphoneOn = false
            } else {
                audioManager.isSpeakerphoneOn = outputs.none { it.type in HEADSET_TYPES }
            }
        }
    }

    private fun restoreRouting() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            run {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = false
            }
        }
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    private companion object {
        const val TICK_MS = 200L

        /** Delay before each consecutive retry of a dropped connection; the first is immediate. */
        val RETRY_DELAYS_MS = listOf(0L, 1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L)

        const val QUOTA_MESSAGE = "The Gemini API quota is exhausted. Try again later."

        const val NEW_LESSON_TITLE = "New lesson"

        const val LEVEL_CHECK_TITLE = "Level check"
        const val MISTAKE_PRACTICE_TITLE = "Review my mistakes"

        /** The level check plays the tutor at normal speed. */
        const val LEVEL_CHECK_SPEED = 1f

        /** The level-check interview is running, so End can evaluate it. */
        val INTERVIEW_STATUSES = setOf(SessionStatus.Listening, SessionStatus.Speaking, SessionStatus.Paused, SessionStatus.Reconnecting)

        val HEADSET_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
    }
}
