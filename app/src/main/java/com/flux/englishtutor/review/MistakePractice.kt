/*
 * WHAT: Assembles ephemeral voice practice from only the learner's selected saved pairs.
 * HOW: One to five pairs fill a local Live template as JSON evidence, not instructions.
 * No text-model preparation or persistence participates; source identities/recurrence stay local.
 */
package com.flux.englishtutor.review

import com.flux.englishtutor.prompt.Prompts
import com.flux.englishtutor.settings.AppSettings
import kotlinx.serialization.json.*

internal object MistakePractice {
    fun canStart(count: Int): Boolean = count in 1..5

    /**
     * WHAT: Builds the selected-only instruction with the current level and language help.
     * HOW: Pair JSON is inserted last so placeholder-like learner wording stays unchanged.
     */
    fun instruction(template: String, settings: AppSettings, selected: List<SavedMistake>): String {
        require(canStart(selected.size)) { "Select between one and five mistakes." }
        val pairs = buildJsonArray {
            selected.forEach { mistake ->
                add(buildJsonObject {
                    put("original", mistake.original)
                    put("corrected", mistake.corrected)
                })
            }
        }
        return Prompts.fill(template, mapOf(
            "level" to settings.level,
            "native_language" to settings.nativeLanguage,
            "selected_pairs" to pairs.toString(),
        ))
    }
}
