/*
 * WHAT: Verifies current-session review capture and exclusions independently of device audio.
 * HOW: The production End helper receives only the current transcript, never persisted progress.
 */
package com.flux.englishtutor.conversation

import com.flux.englishtutor.lesson.Lesson
import com.flux.englishtutor.review.ReviewTurn
import org.junit.Assert.*
import org.junit.Test

class SessionReviewEndTest {
    private val lesson = Lesson("camp", "Campsite", "Practice", transcript = "Learner: Old session\n", recap = "Old facts")

    @Test fun capturesCurrentEvidenceIncludingVisibleOpenTurnNotEarlierProgress() {
        val current = mutableListOf(TranscriptTurn("I goed home", "Say I went home"), TranscriptTurn("Thank you", ""))
        val source = lessonReviewSource(lesson, false, false, current)!!
        current.clear()
        assertEquals("camp", source.lessonId)
        assertEquals("Campsite", source.lessonTitle)
        assertEquals(listOf(ReviewTurn("I goed home", "Say I went home"), ReviewTurn("Thank you", "")), source.turns)
        assertTrue(source.hasLearnerSpeech)
    }

    @Test fun checksTopicSelectionAndSessionsWithoutALessonAreExcluded() {
        val turns = listOf(TranscriptTurn("Hello", "Hi"))
        assertNull(lessonReviewSource(lesson, true, false, turns))
        assertNull(lessonReviewSource(lesson, false, true, turns))
        assertNull(lessonReviewSource(null, false, false, turns))
    }

    @Test fun emptyAndTutorOnlyEvidenceCannotSubmitAReview() {
        assertFalse(lessonReviewSource(lesson, false, false, emptyList())!!.hasLearnerSpeech)
        assertFalse(lessonReviewSource(lesson, false, false, listOf(TranscriptTurn(" ", "Welcome")))!!.hasLearnerSpeech)
    }
}
