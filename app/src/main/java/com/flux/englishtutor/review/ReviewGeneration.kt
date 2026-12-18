/*
 * WHAT: Retains one successful review generation across storage-only retries.
 * HOW: Cache the original record before saving; reset only on a new/discarded session.
 * The caller serializes runs and owns coroutine cancellation; this helper performs no IO itself.
 */
package com.flux.englishtutor.review

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ReviewGeneration {
    private var record: SessionReview? = null
    val hasGenerated: Boolean get() = record != null

    suspend fun run(
        generate: suspend () -> SessionReview,
        save: suspend (SessionReview) -> Unit,
    ): SessionReview {
        val current = record ?: generate().also {
            currentCoroutineContext().ensureActive()
            record = it
        }
        save(current)
        currentCoroutineContext().ensureActive()
        return current
    }

    fun reset() { record = null }
}

/**
 * WHAT: Persists a finished review, then every accepted correction as a saved mistake.
 * HOW: The review is written first so a mistake never cites an unsaved source. Re-running after
 * any failure is safe: the review file is replaced by identity and a duplicate source does not
 * increase recurrence.
 */
internal suspend fun saveReviewWithMistakes(
    record: SessionReview,
    saveReview: suspend (SessionReview) -> Unit,
    saveMistake: suspend (SessionReview, ReviewCorrection) -> Unit,
) {
    saveReview(record)
    record.result.corrections.forEach { saveMistake(record, it) }
}
