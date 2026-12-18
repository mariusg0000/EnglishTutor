/*
 * WHAT: Verifies explicit saves, aggregation, IO retries and source-independent deletion.
 * HOW: Temporary private directories and concurrent store instances exercise real file IO.
 */
package com.flux.englishtutor.review

import com.flux.englishtutor.lesson.Lesson
import com.flux.englishtutor.lesson.LessonStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MistakeStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun review(id: String = "review-one", original: String = "I goed home", corrected: String = "I went home"): SessionReview {
        val correction = ReviewCorrection(original, corrected, 1, 1, "grammar")
        return SessionReview(id, 123, ReviewSource("camp", "Campsite", listOf(ReviewTurn(original, corrected))),
            ReviewResult("Past tense", "Use went", listOf(correction)))
    }
    private suspend fun MistakeStore.select(record: SessionReview): SavedMistake = save(record, record.result.corrections.single())

    @Test fun noSelectionAndBrowsingNeverCreateMistakes() = runBlocking {
        val dir = File(temporary.root, "absent")
        val reviews = SessionReviewStore(temporary.newFolder())
        reviews.save(review())
        assertEquals(MistakeListing(emptyList()), MistakeStore(dir).all())
        assertFalse(dir.exists())
        assertTrue(dir.mkdir())
        assertEquals(MistakeListing(emptyList()), MistakeStore(dir).all())
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun duplicateSaveAndDuplicatePairInOneReviewCountOnlyOnce() = runBlocking {
        val dir = temporary.newFolder()
        val store = MistakeStore(dir)
        val record = review()
        val duplicate = record.result.corrections.single().copy(original = "I goed")
        // Repeated evidence of the identical pair is still the same source, not another occurrence.
        val repeated = record.copy(result = record.result.copy(corrections = record.result.corrections + record.result.corrections.single()))
        val first = store.save(repeated, repeated.result.corrections[0])
        val before = dir.listFiles()!!.associate { it.name to it.readText() }
        assertEquals(first, store.save(repeated, repeated.result.corrections[1]))
        assertEquals(first, MistakeStore(dir).select(record))
        assertEquals(before, dir.listFiles()!!.associate { it.name to it.readText() })
        assertEquals(1, first.recurrence)
        assertEquals(listOf(first), store.all().records)
        try { store.save(record, duplicate); fail("Unaccepted correction") } catch (expected: IllegalArgumentException) { }
    }

    @Test fun equivalentPairsAcrossReviewsAggregateAndKeepFirstWording() = runBlocking {
        val store = MistakeStore(temporary.newFolder())
        val first = store.select(review())
        val other = review("review-two", "  i GOED\thome ", "i WENT\nhome")
        store.select(other)
        store.select(other)
        val saved = store.all().records.single()
        assertEquals(first.original, saved.original)
        assertEquals(first.corrected, saved.corrected)
        assertEquals(listOf("review-one", "review-two"), saved.sourceReviewIds)
        assertEquals(2, saved.recurrence)
        store.select(review("review-three", corrected = "I have gone home"))
        assertEquals(2, store.all().records.size)
        assertEquals(saved, store.all().records.first())
    }

    @Test fun concurrentStoreInstancesDoNotLoseDistinctSources() = runBlocking {
        val dir = temporary.newFolder()
        coroutineScope {
            (1..12).map { n -> async(Dispatchers.Default) { MistakeStore(dir).select(review("review-$n")) } }.awaitAll()
        }
        val saved = MistakeStore(dir).all().records.single()
        assertEquals(12, saved.recurrence)
        assertEquals((1..12).map { "review-$it" }.toSet(), saved.sourceReviewIds.toSet())
        assertEquals(1, dir.listFiles()!!.size)
    }

    @Test fun corruptedRecordsAreReportedAndPreservedAndNeverOverwrittenBySave() = runBlocking {
        val dir = temporary.newFolder()
        val store = MistakeStore(dir)
        store.select(review())
        File(dir, "bad.json").writeText("not json")
        File(dir, "missing.json").writeText("{}")
        File(dir, "unreadable.json").mkdir()
        File(dir, "pending.json.tmp").writeText("partial")
        val before = dir.listFiles()!!.filter { it.isFile }.associate { it.name to it.readText() }
        val listing = store.all()
        assertEquals(1, listing.records.size)
        for (name in listOf("bad.json", "missing.json", "unreadable.json")) assertTrue(listing.warning!!.contains(name))
        assertEquals(before, dir.listFiles()!!.filter { it.isFile }.associate { it.name to it.readText() })
        val target = File(dir, "${mistakeId("I goed home", "I went home")}.json")
        target.writeText("damaged")
        try { store.select(review("review-two")); fail("Expected read failure") } catch (expected: IOException) { }
        assertEquals("damaged", target.readText())
    }

    @Test fun readAndSaveFailuresAreRetryableWithoutLosingSelection() = runBlocking {
        val dir = temporary.newFile()
        val store = MistakeStore(dir)
        val record = review()
        try { store.all(); fail("Expected read failure") } catch (expected: IOException) { }
        try { store.select(record); fail("Expected write failure") } catch (expected: IOException) { }
        assertTrue(dir.delete())
        assertTrue(dir.mkdir())
        assertEquals(listOf("review-one"), store.select(record).sourceReviewIds)
        assertEquals(1, store.all().records.single().recurrence)
    }

    @Test fun deleteFailureIsRetryableAndPathTraversalIsRejected() = runBlocking {
        val dir = temporary.newFolder()
        val store = MistakeStore(dir)
        val id = mistakeId("I goed home", "I went home")
        val blocked = File(dir, "$id.json")
        assertTrue(blocked.mkdir())
        val child = File(blocked, "keep")
        child.writeText("occupied")
        try { store.delete(id); fail("Expected delete failure") } catch (expected: IOException) { }
        assertTrue(child.exists())
        assertTrue(child.delete())
        store.delete(id)
        store.delete(id)
        assertFalse(blocked.exists())
        try { store.delete("../outside"); fail("Expected invalid identity") } catch (expected: IllegalArgumentException) { }
    }

    @Test fun saveAndDeleteLeaveReviewsAndLessonsByteForByteUnchangedAndCanSaveAgain() = runBlocking {
        val reviewDir = temporary.newFolder()
        val lessonDir = temporary.newFolder()
        val reviews = SessionReviewStore(reviewDir)
        val lessons = LessonStore(lessonDir) { emptyList() }
        val mistakes = MistakeStore(temporary.newFolder())
        val record = review()
        reviews.save(record)
        lessons.save(Lesson("camp", "Campsite", "Practice", custom = true))
        val sources = (reviewDir.listFiles()!!.toList() + lessonDir.listFiles()!!.toList()).associateWith { it.readText() }
        val saved = mistakes.select(record)
        mistakes.delete(saved.id)
        assertTrue(mistakes.all().records.isEmpty())
        for ((file, content) in sources) assertEquals(content, file.readText())
        assertEquals(saved, mistakes.select(record))
        assertEquals(record, reviews.all("camp").records.single())
    }

    @Test fun automaticSaveRetryAfterMistakeFailureKeepsIdentityAndCountsOnce() = runBlocking {
        val reviews = SessionReviewStore(temporary.newFolder())
        val mistakes = MistakeStore(temporary.newFolder())
        val work = ReviewGeneration()
        val record = review()
        var generations = 0
        var failNext = true
        val save: suspend (SessionReview) -> Unit = {
            saveReviewWithMistakes(it, reviews::save) { r, c ->
                if (failNext) { failNext = false; throw IOException("disk full") }
                mistakes.save(r, c)
            }
        }
        try { work.run({ generations++; record }, save); fail("Expected storage failure") } catch (expected: IOException) { }
        assertTrue(mistakes.all().records.isEmpty())
        assertEquals(record, work.run({ generations++; record }, save))
        save(record)
        assertEquals(1, generations)
        val saved = mistakes.all().records.single()
        assertEquals(listOf("review-one"), saved.sourceReviewIds)
        assertEquals(1, saved.recurrence)
        assertEquals(listOf(record), reviews.all("camp").records)
    }
}
