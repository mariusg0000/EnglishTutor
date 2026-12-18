/*
 * WHAT: Verifies browsing of the existing private CEFR history without changing saved data.
 * HOW: JUnit temporary files exercise sorting, empty/failed reads and partial corruption.
 */
package com.flux.englishtutor.levelcheck

import com.flux.englishtutor.prompt.LevelCheckResult
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LevelCheckStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun record(time: Long) = LevelCheckRecord(
        time, "A2", LevelCheckResult("B1", "Summary", listOf("Strength"), listOf("Weakness"),
            "Focus", "Practice"), "Learner: Hello\nTutor: Hi\n",
    )

    @Test fun missingDirectoryIsEmptyAndIsNotCreatedByBrowsing() {
        runBlocking {
            val dir = File(temporary.root, "missing")
            val listing = LevelCheckStore(dir).all()
            assertTrue(listing.records.isEmpty())
            assertNull(listing.warning)
            assertFalse(dir.exists())
        }
    }

    @Test fun emptyDirectoryIsEmptyWithoutWarning() {
        runBlocking {
            val dir = temporary.newFolder()
            assertEquals(LevelCheckListing(emptyList()), LevelCheckStore(dir).all())
            assertTrue(dir.listFiles()!!.isEmpty())
        }
    }

    @Test fun existingRecordsAreNewestFirstByStoredTimeNotFilename() {
        runBlocking {
            val dir = temporary.newFolder()
            File(dir, "z.json").writeText(LevelCheckJson.encode(record(10)))
            File(dir, "a.json").writeText(LevelCheckJson.encode(record(30)))
            File(dir, "m.json").writeText(LevelCheckJson.encode(record(20)))
            val before = dir.listFiles()!!.associate { it.name to it.readText() }
            val listing = LevelCheckStore(dir).all()
            assertEquals(listOf(record(30), record(20), record(10)), listing.records)
            assertNull(listing.warning)
            assertEquals(before, dir.listFiles()!!.associate { it.name to it.readText() })
        }
    }

    @Test fun saveKeepsExistingFormatAndCanBeReadBack() {
        runBlocking {
            val dir = temporary.newFolder()
            val store = LevelCheckStore(dir)
            store.save(record(123))
            assertEquals(LevelCheckJson.encode(record(123)), File(dir, "123.json").readText())
            assertEquals(listOf(record(123)), store.all().records)
            assertFalse(File(dir, "123.json.tmp").exists())
        }
    }

    @Test fun damagedAndIncompleteFilesArePreservedWithoutHidingValidRecords() {
        runBlocking {
            val dir = temporary.newFolder()
            File(dir, "good.json").writeText(LevelCheckJson.encode(record(123)))
            val damaged = File(dir, "damaged.json").apply { writeText("not json") }
            val incomplete = File(dir, "incomplete.json").apply { writeText("{}") }
            val listing = LevelCheckStore(dir).all()
            assertEquals(listOf(record(123)), listing.records)
            assertTrue(listing.warning!!.contains("damaged.json"))
            assertTrue(listing.warning.contains("incomplete.json"))
            assertEquals("not json", damaged.readText())
            assertEquals("{}", incomplete.readText())
        }
    }

    @Test fun failedFileReadIsReportedAndDoesNotHideValidRecords() {
        runBlocking {
            val dir = temporary.newFolder()
            File(dir, "good.json").writeText(LevelCheckJson.encode(record(123)))
            val unreadable = File(dir, "unreadable.json").apply { mkdir() }
            val listing = LevelCheckStore(dir).all()
            assertEquals(listOf(record(123)), listing.records)
            assertTrue(listing.warning!!.contains("unreadable.json"))
            assertTrue(unreadable.isDirectory)
        }
    }

    @Test fun allDamagedRecordsAreReportedInsteadOfPretendingHistoryIsNew() {
        runBlocking {
            val dir = temporary.newFolder()
            File(dir, "bad.json").writeText("[]")
            val listing = LevelCheckStore(dir).all()
            assertTrue(listing.records.isEmpty())
            assertTrue(listing.warning!!.contains("bad.json"))
        }
    }

    @Test fun temporaryFilesAreIgnoredAndPreserved() {
        runBlocking {
            val dir = temporary.newFolder()
            val tmp = File(dir, "123.json.tmp").apply { writeText("partial") }
            assertEquals(LevelCheckListing(emptyList()), LevelCheckStore(dir).all())
            assertEquals("partial", tmp.readText())
        }
    }

    @Test fun directoryReadFailureThrowsInsteadOfReturningAnEmptyHistory() {
        val dir = temporary.newFile()
        try {
            runBlocking { LevelCheckStore(dir).all() }
            fail("Expected IOException")
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("directory"))
        }
    }

    @Test fun retryReadsRecordsAfterTheDirectoryProblemIsFixed() {
        runBlocking {
            val dir = temporary.newFile()
            val store = LevelCheckStore(dir)
            try { store.all(); fail("Expected IOException") } catch (expected: IOException) { }
            assertTrue(dir.delete())
            assertTrue(dir.mkdir())
            File(dir, "123.json").writeText(LevelCheckJson.encode(record(123)))
            assertEquals(LevelCheckListing(listOf(record(123))), store.all())
        }
    }
}
