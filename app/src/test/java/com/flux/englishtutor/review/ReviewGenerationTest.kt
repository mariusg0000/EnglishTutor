/*
 * WHAT: Verifies generation-versus-storage retry and cancellation contracts.
 * HOW: Coroutine gates and fake IO keep model calls, identity and saves observable.
 */
package com.flux.englishtutor.review

import java.io.IOException
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ReviewGenerationTest {
    private val record = SessionReview("review-one", 123,
        ReviewSource("lesson", "Lesson", listOf(ReviewTurn("Hello", "Hi"))),
        ReviewResult("Practiced greetings", "Ask a question", emptyList()))

    @Test fun storageRetryReusesOriginalResultIdentityAndOneGeneration() = runBlocking {
        val work = ReviewGeneration()
        var calls = 0
        var saves = 0
        val identities = mutableListOf<SessionReview>()
        val generate: suspend () -> SessionReview = { calls++; record }
        val save: suspend (SessionReview) -> Unit = {
            identities += it
            if (++saves == 1) throw IOException("disk full")
        }
        try { work.run(generate, save); fail("Expected storage failure") } catch (expected: IOException) { }
        assertTrue(work.hasGenerated)
        assertEquals(record, work.run(generate, save))
        assertEquals(1, calls)
        assertEquals(listOf(record, record), identities)
    }

    @Test fun generationFailureRetriesGenerationButDoesNotSaveAnythingFirst() = runBlocking {
        val work = ReviewGeneration()
        var calls = 0
        var saves = 0
        val generate: suspend () -> SessionReview = { if (++calls == 1) throw IOException("offline"); record }
        try { work.run(generate, { saves++ }); fail("Expected generation failure") } catch (expected: IOException) { }
        assertFalse(work.hasGenerated)
        assertEquals(0, saves)
        assertEquals(record, work.run(generate, { saves++ }))
        assertEquals(2, calls)
        assertEquals(1, saves)
    }

    @Test fun leavingCancelsGenerationAndNeverSavesOrReturnsAReview() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val work = ReviewGeneration()
        var cancelled = false
        var saves = 0
        var completed = false
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            work.run({ try { gate.await(); record } finally { cancelled = true } }, { saves++ })
            completed = true
        }
        job.cancelAndJoin()
        assertTrue(cancelled)
        assertEquals(0, saves)
        assertFalse(completed)
        assertFalse(work.hasGenerated)
    }

    @Test fun resetDiscardsCachedIdentityForANewSession() = runBlocking {
        val work = ReviewGeneration()
        try { work.run({ record }, { throw IOException("full") }); fail("Expected save failure") } catch (expected: IOException) { }
        work.reset()
        assertFalse(work.hasGenerated)
        val next = record.copy(id = "review-two", time = 456)
        assertEquals(next, work.run({ next }, {}))
    }

    @Test fun automaticSaveWritesReviewBeforeEveryAcceptedCorrection() = runBlocking {
        val first = ReviewCorrection("I goed", "I went", 1, 1, "grammar")
        val second = ReviewCorrection("more better", "better", 1, 1, "grammar")
        val withCorrections = record.copy(result = record.result.copy(corrections = listOf(first, second)))
        val events = mutableListOf<String>()
        saveReviewWithMistakes(withCorrections, { events += "review:${it.id}" }) { review, correction ->
            events += "mistake:${review.id}:${correction.original}"
        }
        assertEquals(listOf("review:review-one", "mistake:review-one:I goed", "mistake:review-one:more better"), events)
    }

    @Test fun automaticSaveOfReviewWithoutCorrectionsSavesNoMistake() = runBlocking {
        val events = mutableListOf<String>()
        saveReviewWithMistakes(record, { events += "review" }) { _, _ -> events += "mistake" }
        assertEquals(listOf("review"), events)
    }
}
