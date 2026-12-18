package com.flux.englishtutor.lesson

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LessonRecapTest {
    private val prepared = Lesson("l", "Title", "req", instruction = "Scenario", instructionLevel = "B1")

    @Test
    fun reusableInstruction_sameLevelNotOpened_reused() {
        assertEquals("Scenario", prepared.reusableInstruction("B1"))
    }

    @Test
    fun reusableInstruction_otherLevelNotOpened_null() {
        assertNull(prepared.reusableInstruction("C1"))
    }

    @Test
    fun reusableInstruction_otherLevelInProgress_reused() {
        assertEquals("Scenario", prepared.copy(lastOpened = 5L).reusableInstruction("C1"))
    }

    @Test
    fun reusableInstruction_noInstruction_null() {
        assertNull(prepared.copy(instruction = null, lastOpened = 5L).reusableInstruction("B1"))
    }

    @Test
    fun reusableInstruction_restartedAtOtherLevel_null() {
        assertNull(prepared.copy(lastOpened = 5L).restarted().reusableInstruction("C1"))
    }

    @Test
    fun fold_emptyTranscript_doesNothing() = runBlocking {
        var calls = 0
        foldTranscriptIntoRecap(prepared, { calls++; "r" }, { calls++ })
        assertEquals(0, calls)
    }

    @Test
    fun fold_transcript_savesNewRecapAndClearsTranscript() = runBlocking {
        val lesson = prepared.copy(lastOpened = 9L, recap = "old", transcript = "Learner: Hi\n")
        val recapped = mutableListOf<Lesson>()
        val saved = mutableListOf<Lesson>()
        foldTranscriptIntoRecap(lesson, { recapped += it; "new" }, { saved += it })
        assertEquals(listOf(lesson), recapped)
        assertEquals(listOf(lesson.copy(recap = "new", transcript = "")), saved)
    }

    @Test
    fun fold_recapFails_propagatesWithoutSave() = runBlocking {
        var saves = 0
        try {
            foldTranscriptIntoRecap(prepared.copy(transcript = "Learner: Hi\n"), { throw IOException("x") }, { saves++ })
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message == "x")
        }
        assertEquals(0, saves)
    }
}
