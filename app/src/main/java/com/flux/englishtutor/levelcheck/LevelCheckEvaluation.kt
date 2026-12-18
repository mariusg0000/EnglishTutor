/*
 * WHAT: Completes one level-check evaluation and its history/focus saves across retries.
 * HOW: A successful grade keeps its record identity; a completed history save is not repeated
 * when only the focus save failed. Reset only when a check is discarded or a new one starts.
 */
package com.flux.englishtutor.levelcheck

import com.flux.englishtutor.prompt.LevelCheckResult

internal class LevelCheckEvaluation {
    private var record: LevelCheckRecord? = null
    private var historySaved = false

    suspend fun run(
        grade: suspend () -> LevelCheckRecord,
        saveHistory: suspend (LevelCheckRecord) -> Unit,
        saveFocus: suspend (LevelCheckRecord) -> Unit,
    ): LevelCheckResult {
        val current = record ?: grade().also { record = it }
        if (!historySaved) {
            saveHistory(current)
            historySaved = true
        }
        saveFocus(current)
        return current.result
    }

    fun reset() {
        record = null
        historySaved = false
    }
}
