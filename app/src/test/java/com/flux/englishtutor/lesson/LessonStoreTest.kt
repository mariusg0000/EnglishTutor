/*
 * WHAT: Tests ordering and damaged-file handling at the real lesson-file boundary.
 * HOW: Separate stores share the production lock; all files are new JUnit temporary resources.
 */
package com.flux.englishtutor.lesson

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LessonStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val catalog = listOf(
        Lesson("a", "A", "request a", levels = listOf("B1")),
        Lesson("b", "B", "request b", levels = listOf("B1")),
    )
    private val progress = Lesson("a", "A", "request a", instruction = "Scenario", instructionLevel = "B1",
        lastOpened = 1, transcript = "Learner: Hi\n")
    private fun store(dir: File) = LessonStore(dir) { catalog }

    @Test fun storesSerializePendingProgressBeforeRestart() {
        runBlocking {
            val dir = temporary.newFolder()
            val first = store(dir)
            val second = store(dir)
            LessonStore.writeLock.lock()
            val save = launch(start = CoroutineStart.UNDISPATCHED) { first.save(progress) }
            val restart = launch(start = CoroutineStart.UNDISPATCHED) { second.save(progress.restarted()) }
            try {
                assertTrue(save.isActive)
                assertTrue(restart.isActive)
                assertFalse(File(dir, "a.json").exists())
            } finally {
                LessonStore.writeLock.unlock()
            }
            joinAll(save, restart)
            assertEquals(progress.restarted(), first.load("a"))
        }
    }

    @Test fun deleteRunsAfterTheEarlierSaveFromAnotherStore() {
        runBlocking {
            val dir = temporary.newFolder()
            val first = store(dir)
            val second = store(dir)
            val custom = progress.copy(id = "custom-1", custom = true)
            LessonStore.writeLock.lock()
            val save = launch(start = CoroutineStart.UNDISPATCHED) { first.save(custom) }
            val delete = launch(start = CoroutineStart.UNDISPATCHED) { second.delete(custom.id) }
            try {
                assertTrue(save.isActive)
                assertTrue(delete.isActive)
            } finally {
                LessonStore.writeLock.unlock()
            }
            joinAll(save, delete)
            assertFalse(File(dir, "custom-1.json").exists())
            assertFalse(first.all("B1").lessons.any { it.custom })
        }
    }

    @Test fun invalidSavedLessonIsPreservedAndDoesNotHideOtherLessons() {
        runBlocking {
            val dir = temporary.newFolder()
            val damaged = File(dir, "a.json").apply { writeText("not json") }
            val listing = store(dir).all("B1")
            assertEquals(listOf("b"), listing.lessons.map { it.id })
            assertTrue(listing.warning!!.contains("a.json"))
            assertEquals("not json", damaged.readText())
        }
    }

    @Test fun incompleteSavedFileIsAnIoErrorNotACatalogFallback() {
        val dir = temporary.newFolder()
        File(dir, "a.json").writeText("{}")
        assertIo { store(dir).load("a") }
        assertEquals("{}", File(dir, "a.json").readText())
    }

    @Test fun directoryFailureIsAnIoError() {
        val path = temporary.newFile()
        assertIo { store(path).all("B1") }
    }

    @Test fun invalidCatalogIsAnIoError() {
        val dir = temporary.newFolder()
        assertIo { LessonStore(dir) { throw IllegalArgumentException("bad catalog") }.all("B1") }
    }

    @Test fun savedProgressAndUnopenedCatalogKeepTheirExistingFormats() {
        runBlocking {
            val dir = temporary.newFolder()
            val store = store(dir)
            assertEquals(catalog.first(), store.load("a"))
            store.save(progress)
            assertEquals(progress, store.load("a"))
            assertEquals(LessonJson.encode(progress), File(dir, "a.json").readText())
            assertNull(store.all("B1").warning)
        }
    }

    private fun assertIo(block: suspend () -> Unit) {
        try {
            runBlocking { block() }
            fail("Expected IOException")
        } catch (expected: IOException) {
            // The store's advertised IO boundary includes malformed persisted JSON.
        }
    }
}
