package com.flux.englishtutor.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptTest {

    @Test
    fun closedTurnStartsNewTurn() {
        val turns = listOf(TranscriptTurn("Hi", "Hello"))
        assertEquals(
            listOf(TranscriptTurn("Hi", "Hello"), TranscriptTurn("I goed", "")),
            withCurrentTurn(turns, turnOpen = false, current = TranscriptTurn("I goed", "")),
        )
    }

    @Test
    fun openTurnIsReplaced() {
        val turns = listOf(TranscriptTurn("Hi", "Hello"), TranscriptTurn("I goed", ""))
        assertEquals(
            listOf(TranscriptTurn("Hi", "Hello"), TranscriptTurn("I goed", "Say: I went")),
            withCurrentTurn(turns, turnOpen = true, current = TranscriptTurn("I goed", "Say: I went")),
        )
    }

    @Test
    fun firstTurnOfEmptyTranscript() {
        assertEquals(
            listOf(TranscriptTurn("", "Welcome")),
            withCurrentTurn(emptyList(), turnOpen = false, current = TranscriptTurn("", "Welcome")),
        )
        assertEquals(
            listOf(TranscriptTurn("", "Welcome")),
            withCurrentTurn(emptyList(), turnOpen = true, current = TranscriptTurn("", "Welcome")),
        )
    }

    @Test
    fun lateLearnerTextStaysInItsTurn() {
        val turns = listOf(TranscriptTurn("", "Sure"))
        assertEquals(
            listOf(TranscriptTurn("Can you help", "Sure")),
            withCurrentTurn(turns, turnOpen = true, current = TranscriptTurn("Can you help", "Sure")),
        )
    }

    @Test
    fun endEvaluatesFromFiveLearnerAnswers() {
        val four = listOf(TranscriptTurn("", "Hi")) + List(4) { TranscriptTurn("answer $it", "next") }
        assertFalse(enoughAnswersToEvaluate(four))
        assertTrue(enoughAnswersToEvaluate(four + TranscriptTurn("answer 5", "")))
    }

    @Test
    fun blankLearnerSidesAreNotAnswers() {
        assertFalse(enoughAnswersToEvaluate(List(6) { TranscriptTurn(" ", "question") }))
    }
}
