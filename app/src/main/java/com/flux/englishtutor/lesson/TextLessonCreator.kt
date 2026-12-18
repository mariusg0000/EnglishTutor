/*
 * WHAT: Prepares and saves a text-requested custom lesson before it can be opened.
 * HOW: The form calls this on the main dispatcher; one in-flight submission is allowed.
 * Preparation and persistence are injected integration boundaries using the existing services.
 * Cancellation propagates to those services; errors never return a lesson to navigation.
 */
package com.flux.englishtutor.lesson

import com.flux.englishtutor.prompt.PreparedTopic
import com.flux.englishtutor.settings.AppSettings
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TextLessonState(val preparing: Boolean = false, val errorMessage: String? = null)

class TextLessonCreator(
    private val prepare: suspend (String, AppSettings) -> PreparedTopic,
    private val save: suspend (Lesson) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(TextLessonState())
    val state = _state.asStateFlow()

    /**
     * WHAT: Returns a saved lesson, or null for a rejected/failed submission.
     * HOW: Blank input and overlapping calls perform no IO. The request stays with the caller;
     * successful preparation records the current level so ordinary opening can reuse it.
     */
    suspend fun create(request: String, settings: AppSettings): Lesson? {
        if (_state.value.preparing || request.isBlank() || !settings.hasApiKey) return null
        _state.value = TextLessonState(preparing = true)
        try {
            val trimmed = request.trim()
            val topic = prepare(trimmed, settings)
            currentCoroutineContext().ensureActive()
            val lesson = Lesson(
                id = "custom-${now()}",
                title = topic.title,
                request = trimmed,
                custom = true,
                instruction = topic.instruction,
                instructionLevel = settings.level,
            )
            save(lesson)
            currentCoroutineContext().ensureActive()
            return lesson
        } catch (e: IOException) {
            _state.value = TextLessonState(
                errorMessage = "Could not create the lesson: ${e.message ?: e.javaClass.simpleName}. Try again.",
            )
            return null
        } finally {
            _state.value = _state.value.copy(preparing = false)
        }
    }
}
