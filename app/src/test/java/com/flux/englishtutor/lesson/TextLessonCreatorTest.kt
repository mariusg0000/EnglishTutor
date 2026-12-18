/*
 * WHAT: Verifies text creation from its contract: validation, preparation/save ordering,
 * duplicate suppression, recoverable failure, cancellation and existing-format persistence.
 * HOW: Deterministic coroutine gates and injected services avoid Android, network and audio.
 */
package com.flux.englishtutor.lesson

import com.flux.englishtutor.prompt.PreparedTopic
import com.flux.englishtutor.settings.AppSettings
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TextLessonCreatorTest {
    @get:Rule val temporary = TemporaryFolder()
    private val settings = AppSettings(apiKey = "test-key", level = "A2", nativeLanguage = "Romanian")
    private val request = "vreau să exersez check-in la camping"
    private val topic = PreparedTopic("Campsite check-in", "Practice checking in at a campsite.")

    @Test fun blankRequestsPerformNoPreparationOrSave() = runBlocking {
        val creator = TextLessonCreator({ _, _ -> fail("prepare"); topic }, { fail("save") })
        for (text in listOf("", " ", "\n\t")) assertNull(creator.create(text, settings))
        assertEquals(TextLessonState(), creator.state.value)
    }

    @Test fun missingKeyPerformsNoPreparationOrSave() = runBlocking {
        val creator = TextLessonCreator({ _, _ -> fail("prepare"); topic }, { fail("save") })
        assertNull(creator.create(request, settings.copy(apiKey = " ")))
        assertEquals(TextLessonState(), creator.state.value)
    }

    @Test fun nativeRequestAndSettingsProduceOneSavedPreparedCustomLessonBeforeSuccess() = runBlocking {
        val events = mutableListOf<String>()
        val saved = mutableListOf<Lesson>()
        val creator = TextLessonCreator(
            { text, selected ->
                assertEquals(request, text)
                assertEquals(settings, selected)
                events += "prepare"
                topic
            },
            { saved += it; events += "save" },
            { 123L },
        )
        val lesson = creator.create("  $request\n", settings)
        events += "returned"
        assertEquals(listOf("prepare", "save", "returned"), events)
        assertEquals(listOf(Lesson("custom-123", topic.title, request, custom = true,
            instruction = topic.instruction, instructionLevel = "A2")), saved)
        assertEquals(saved.single(), lesson)
        assertNull(lesson!!.lastOpened)
        assertEquals("", lesson.transcript)
        assertNull(lesson.recap)
        assertEquals(TextLessonState(), creator.state.value)
    }

    @Test fun duplicateDuringPreparationIsIgnored() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var preparations = 0
        var saves = 0
        val creator = TextLessonCreator({ _, _ -> preparations++; gate.await(); topic }, { saves++ })
        val first = async(start = CoroutineStart.UNDISPATCHED) { creator.create(request, settings) }
        assertTrue(creator.state.value.preparing)
        assertNull(creator.create(request, settings))
        assertEquals(1, preparations)
        assertEquals(0, saves)
        gate.complete(Unit)
        assertNotNull(first.await())
        assertEquals(1, saves)
    }

    @Test fun duplicateDuringSaveIsIgnoredAndSuccessWaitsForSave() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var preparations = 0
        var saves = 0
        val creator = TextLessonCreator({ _, _ -> preparations++; topic }, { saves++; gate.await() })
        val first = async(start = CoroutineStart.UNDISPATCHED) { creator.create(request, settings) }
        assertFalse(first.isCompleted)
        assertTrue(creator.state.value.preparing)
        assertNull(creator.create(request, settings))
        assertEquals(1, preparations)
        assertEquals(1, saves)
        gate.complete(Unit)
        assertNotNull(first.await())
    }

    @Test fun preparationErrorReturnsNoLessonAndRetainedRequestCanBeRetried() = runBlocking {
        var attempts = 0
        var saves = 0
        val creator = TextLessonCreator(
            { text, _ ->
                assertEquals(request, text)
                if (++attempts == 1) throw IOException("offline")
                topic
            },
            { saves++ },
        )
        assertNull(creator.create(request, settings))
        assertFalse(creator.state.value.preparing)
        assertTrue(creator.state.value.errorMessage!!.contains("offline"))
        assertEquals(0, saves)
        assertNotNull(creator.create(request, settings))
        assertEquals(1, saves)
        assertEquals(TextLessonState(), creator.state.value)
    }

    @Test fun saveErrorReturnsNoLessonAndReportsRetry() = runBlocking {
        val creator = TextLessonCreator({ _, _ -> topic }, { throw IOException("disk full") })
        assertNull(creator.create(request, settings))
        assertFalse(creator.state.value.preparing)
        assertTrue(creator.state.value.errorMessage!!.contains("disk full"))
        assertTrue(creator.state.value.errorMessage!!.contains("Try again"))
    }

    @Test fun leavingCancelsSuspendedPreparationWithoutSavingOrReturningSuccess() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var cancelled = false
        var saves = 0
        var opened = false
        val creator = TextLessonCreator(
            { _, _ -> try { gate.await(); topic } finally { cancelled = true } },
            { saves++ },
        )
        val work = async(start = CoroutineStart.UNDISPATCHED) {
            if (creator.create(request, settings) != null) opened = true
        }
        work.cancelAndJoin()
        gate.complete(Unit)
        assertTrue(cancelled)
        assertEquals(0, saves)
        assertFalse(opened)
        assertEquals(TextLessonState(), creator.state.value)
    }

    @Test fun leavingDuringSuspendedSaveCannotNavigate() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var opened = false
        val creator = TextLessonCreator({ _, _ -> topic }, { gate.await() })
        val work = async(start = CoroutineStart.UNDISPATCHED) {
            if (creator.create(request, settings) != null) opened = true
        }
        work.cancelAndJoin()
        gate.complete(Unit)
        assertFalse(opened)
        assertEquals(TextLessonState(), creator.state.value)
    }

    @Test fun savedLessonUsesExistingFormatAndListRestartDeleteContracts() = runBlocking {
        val store = LessonStore(temporary.newFolder()) { emptyList() }
        val creator = TextLessonCreator({ _, _ -> topic }, { store.save(it) }, { 456L })
        val lesson = creator.create(request, settings)!!
        assertEquals(lesson, store.load(lesson.id))
        assertEquals(listOf(lesson), store.all("C1").lessons)
        store.save(lesson.copy(lastOpened = 99L, recap = "Recap", transcript = "Learner: Hi\n").restarted())
        val restarted = store.load(lesson.id)
        assertEquals(lesson, restarted)
        assertEquals(topic.instruction, restarted.instruction)
        store.delete(lesson.id)
        assertTrue(store.all("A1").lessons.isEmpty())
    }
}
