/*
 * WHAT: Prompt templates kept as editable app assets, and their placeholder filling.
 * HOW: Placeholders are written as {{name}}. Prompts are tuned by editing the assets, without
 * code changes.
 */
package com.flux.englishtutor.prompt

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Prompts {
    /** Live system instruction; placeholders: level, native_language, topic_instruction, recap (may be empty). */
    const val TUTOR_BASE = "prompts/tutor_base.md"

    /** Text-model meta-prompt; placeholders: level, native_language, topic. */
    const val TOPIC_PREPARATION = "prompts/topic_preparation.md"

    /**
     * Text-model meta-prompt for a lesson recap; placeholders: level, native_language,
     * topic_instruction, recap (the earlier one, may be empty), transcript.
     */
    const val LESSON_RECAP = "prompts/lesson_recap.md"

    /** Live system instruction of the new-lesson session; placeholders: level, native_language. */
    const val NEW_LESSON = "prompts/new_lesson.md"

    /** Live system instruction of the level-check interview; placeholders: level, native_language. */
    const val LEVEL_CHECK = "prompts/level_check.md"

    /** On-demand review meta-prompt; placeholders: level, source (captured evidence JSON). */
    const val SESSION_REVIEW = "prompts/session_review.md"

    /** Ephemeral Live practice template; placeholders: level, native_language, selected_pairs. */
    const val MISTAKE_PRACTICE = "prompts/mistake_practice.md"

    /** Text-model meta-prompt grading a level check; placeholders: level, native_language, transcript. */
    const val LEVEL_CHECK_EVALUATION = "prompts/level_check_evaluation.md"

    /** Reads an asset template; throws IOException when it is missing. */
    suspend fun load(context: Context, path: String): String = withContext(Dispatchers.IO) {
        context.assets.open(path).bufferedReader().use { it.readText() }
    }

    /** Replaces every `{{key}}` with its value; unknown placeholders stay as they are. */
    fun fill(template: String, values: Map<String, String>): String =
        values.entries.fold(template) { text, (key, value) -> text.replace("{{$key}}", value) }
}
