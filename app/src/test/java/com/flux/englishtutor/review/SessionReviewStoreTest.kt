/*
 * WHAT: Verifies independent review persistence, non-mutating browsing and damaged-file feedback.
 * HOW: Temporary files stand in for the private review and existing lesson directories.
 */
package com.flux.englishtutor.review

import com.flux.englishtutor.lesson.Lesson
import com.flux.englishtutor.lesson.LessonStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionReviewStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun record(id: String = "review-one", time: Long = 123, lessonId: String = "camp") = SessionReview(
        id, time, ReviewSource(lessonId, "Campsite", listOf(ReviewTurn("Hello", "Hi"))),
        ReviewResult("Practiced greetings", "Ask a question", emptyList()),
    )

    @Test fun absentAndEmptyDirectoriesAreCleanEmptyWithoutWrites() = runBlocking {
        val dir = File(temporary.root, "absent")
        assertEquals(ReviewListing(emptyList()), SessionReviewStore(dir).all("camp"))
        assertFalse(dir.exists())
        assertTrue(dir.mkdir())
        assertEquals(ReviewListing(emptyList()), SessionReviewStore(dir).all("camp"))
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun savesSurviveNewStoreAndSortNewestFirstWithinRequestedLesson() = runBlocking {
        val dir = temporary.newFolder()
        val store = SessionReviewStore(dir)
        store.save(record("review-old", 10))
        store.save(record("review-new", 30))
        store.save(record("review-other", 40, "other"))
        val before = dir.listFiles()!!.associate { it.name to it.readText() }
        val listing = SessionReviewStore(dir).all("camp")
        assertEquals(listOf(record("review-new", 30), record("review-old", 10)), listing.records)
        assertNull(listing.warning)
        assertEquals(before, dir.listFiles()!!.associate { it.name to it.readText() })
        assertFalse(dir.listFiles()!!.any { it.name.endsWith(".tmp") })
    }

    @Test fun retryingSaveWithSameIdentityDoesNotDuplicateRecord() = runBlocking {
        val dir = temporary.newFolder()
        val store = SessionReviewStore(dir)
        store.save(record())
        store.save(record())
        assertEquals(listOf(record()), store.all("camp").records)
        assertEquals(1, dir.listFiles()!!.size)
    }

    @Test fun damagedIncompleteAndUnreadableRecordsArePreservedAndReportedAlongsideValidOnes() = runBlocking {
        val dir = temporary.newFolder()
        val store = SessionReviewStore(dir)
        store.save(record())
        File(dir, "bad.json").writeText("not json")
        File(dir, "missing.json").writeText("{}")
        File(dir, "unreadable.json").mkdir()
        File(dir, "pending.json.tmp").writeText("partial")
        val listing = store.all("camp")
        assertEquals(listOf(record()), listing.records)
        for (name in listOf("bad.json", "missing.json", "unreadable.json")) assertTrue(listing.warning!!.contains(name))
        assertEquals("not json", File(dir, "bad.json").readText())
        assertEquals("{}", File(dir, "missing.json").readText())
        assertTrue(File(dir, "unreadable.json").isDirectory)
        assertEquals("partial", File(dir, "pending.json.tmp").readText())
    }

    @Test fun directoryReadAndWriteFailuresThrowAndCanBeRetried() = runBlocking {
        val dir = temporary.newFile()
        val store = SessionReviewStore(dir)
        try { store.all("camp"); fail("Expected read failure") } catch (expected: IOException) { }
        try { store.save(record()); fail("Expected write failure") } catch (expected: IOException) { }
        assertTrue(dir.delete())
        assertTrue(dir.mkdir())
        store.save(record())
        assertEquals(listOf(record()), store.all("camp").records)
    }

    @Test fun lessonResumeRestartAndDeletionNeverConsumeSeparateReviews() = runBlocking {
        val reviewDir = temporary.newFolder()
        val reviews = SessionReviewStore(reviewDir)
        val lessons = LessonStore(temporary.newFolder()) { emptyList() }
        val lesson = Lesson("camp", "Campsite", "Practice", custom = true, transcript = "Learner: Hello\n")
        lessons.save(lesson)
        reviews.save(record())
        lessons.save(lessons.load("camp").copy(recap = "Greeting practice", transcript = ""))
        assertEquals(listOf(record()), reviews.all("camp").records)
        lessons.save(lessons.load("camp").restarted())
        assertEquals(listOf(record()), reviews.all("camp").records)
        lessons.delete("camp")
        assertEquals(listOf(record()), reviews.all("camp").records)
    }
}
