/*
 * WHAT: Tests retry identity and remaining-write behavior of one level-check result.
 * HOW: Fake grade/history/focus operations inject only the failures named by the contract.
 */
package com.flux.englishtutor.levelcheck

import com.flux.englishtutor.prompt.LevelCheckResult
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LevelCheckEvaluationTest {
    private val result = LevelCheckResult("B1", "Summary", emptyList(), emptyList(), "Focus", "Request")
    private val record = LevelCheckRecord(123, "A2", result, "Learner: Hello\n")

    @Test fun successfulRunSavesTheSameRecordBeforeItsFocus() {
        runBlocking {
            val events = mutableListOf<String>()
            val actual = LevelCheckEvaluation().run(
                grade = { events += "grade"; record },
                saveHistory = { assertEquals(record, it); events += "history" },
                saveFocus = { assertEquals(record, it); events += "focus" },
            )
            assertEquals(result, actual)
            assertEquals(listOf("grade", "history", "focus"), events)
        }
    }

    @Test fun focusFailureRetriesOnlyFocusWithTheOriginalIdentity() {
        runBlocking {
            val evaluation = LevelCheckEvaluation()
            var grades = 0
            var histories = 0
            var focuses = 0
            val seen = mutableListOf<Long>()
            suspend fun run(): LevelCheckResult = evaluation.run(
                grade = { grades++; record },
                saveHistory = { histories++ },
                saveFocus = { seen += it.time; focuses++; if (focuses == 1) throw IOException("disk full") },
            )
            try { run(); fail("Expected storage failure") } catch (expected: IOException) { }
            assertEquals(result, run())
            assertEquals(1, grades)
            assertEquals(1, histories)
            assertEquals(2, focuses)
            assertEquals(listOf(123L, 123L), seen)
        }
    }

    @Test fun historyFailureKeepsTheGradeAndDoesNotSaveFocusEarly() {
        runBlocking {
            val evaluation = LevelCheckEvaluation()
            var grades = 0
            var histories = 0
            var focuses = 0
            suspend fun run() = evaluation.run(
                grade = { grades++; record },
                saveHistory = { histories++; if (histories == 1) throw IOException("disk full") },
                saveFocus = { focuses++ },
            )
            try { run(); fail("Expected storage failure") } catch (expected: IOException) { }
            assertEquals(0, focuses)
            assertEquals(result, run())
            assertEquals(1, grades)
            assertEquals(2, histories)
            assertEquals(1, focuses)
        }
    }

    @Test fun failedGradeCanBeRequestedAgain() {
        runBlocking {
            val evaluation = LevelCheckEvaluation()
            var grades = 0
            var histories = 0
            suspend fun run() = evaluation.run(
                grade = { grades++; if (grades == 1) throw IOException("offline"); record },
                saveHistory = { histories++ }, saveFocus = {},
            )
            try { run(); fail("Expected API failure") } catch (expected: IOException) { }
            assertEquals(result, run())
            assertEquals(2, grades)
            assertEquals(1, histories)
        }
    }

    @Test fun resetStartsAnIndependentCheck() {
        runBlocking {
            val evaluation = LevelCheckEvaluation()
            var grades = 0
            val savedTimes = mutableListOf<Long>()
            suspend fun run() = evaluation.run(
                grade = { grades++; record.copy(time = grades.toLong()) },
                saveHistory = { savedTimes += it.time }, saveFocus = {},
            )
            run()
            evaluation.reset()
            run()
            assertEquals(2, grades)
            assertEquals(listOf(1L, 2L), savedTimes)
        }
    }
}
