package com.flux.englishtutor.lesson

import com.flux.englishtutor.settings.AppSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonJsonTest {

    @Test
    fun encodeDecode_roundTripsAllFields() {
        val lesson = Lesson(
            "custom-1", "Campsite", "check-in la camping", custom = true, instruction = "You are...", instructionLevel = "B1",
            lastOpened = 1_700_000_000_000, recap = "Practiced booking.", transcript = "Learner: Hi\nTutor: Hello\n",
        )
        assertEquals(lesson, LessonJson.decode(LessonJson.encode(lesson)))
    }

    @Test
    fun decode_minimalLesson_usesDefaults() {
        assertEquals(Lesson("hotel", "Hotel Check-in", "Checking in at a hotel"), LessonJson.decode("""{"id":"hotel","title":"Hotel Check-in","request":"Checking in at a hotel"}"""))
    }

    @Test
    fun catalogAsset_hasValidLessonsWithLevels() {
        // Unit tests run with the module directory (app/) as working directory.
        val catalog = LessonJson.decodeCatalog(File("src/main/assets/lessons.json").readText())
        assertEquals(28, catalog.size)
        assertEquals(catalog.size, catalog.map { it.id }.toSet().size)
        val existing = listOf("free-talk", "job-interview", "client-call", "project-presentation", "campsite", "hotel", "restaurant", "shopping", "doctor", "airport")
        assertTrue(catalog.map { it.id }.containsAll(existing))
        catalog.forEach {
            assertTrue(it.id.matches(Regex("[a-z0-9-]+")))
            assertTrue(it.title.isNotBlank())
            assertTrue(it.request.isNotBlank())
            assertFalse(it.custom)
            assertTrue(it.id, it.levels.isNotEmpty())
            assertTrue(it.id, AppSettings.LEVELS.containsAll(it.levels))
            assertEquals(it.id, it.levels.size, it.levels.toSet().size)
        }
        AppSettings.LEVELS.forEach { level ->
            assertTrue(level, catalog.count { level in it.levels } >= 8)
        }
    }

    @Test
    fun decodeCatalog_readsLevels_andEncodeOmitsThem() {
        val catalog = LessonJson.decodeCatalog("""[{"id":"a","title":"A","request":"r","levels":["A1","A2"]}]""")
        assertEquals(listOf(Lesson("a", "A", "r", levels = listOf("A1", "A2"))), catalog)
        assertFalse("levels" in LessonJson.encode(catalog.single()))
    }

    @Test
    fun decodeCatalog_readsCategoryAndIcon_andEncodeOmitsThem() {
        val catalog = LessonJson.decodeCatalog("""[{"id":"a","title":"A","request":"r","levels":["A1"],"category":"travel","icon":"train"}]""")
        assertEquals(listOf(Lesson("a", "A", "r", levels = listOf("A1"), category = "travel", icon = "train")), catalog)
        val encoded = LessonJson.encode(catalog.single())
        assertFalse("category" in encoded)
        assertFalse("icon" in encoded)
    }

    @Test
    fun merge_carriesCategoryAndIconOntoSavedState() {
        val a = Lesson("a", "A", "ra", levels = listOf("B1"), category = "travel", icon = "train")
        val openedA = Lesson("a", "A", "ra", instruction = "I", lastOpened = 5)
        val restartedA = Lesson("a", "A", "ra", instruction = "I")
        assertEquals(listOf(openedA.copy(category = "travel", icon = "train")), LessonJson.merge(listOf(a), listOf(openedA), "C1"))
        assertEquals(listOf(restartedA.copy(category = "travel", icon = "train")), LessonJson.merge(listOf(a), listOf(restartedA), "B1"))
    }

    @Test
    fun merge_savedStateReplacesCatalogEntryInPlace() {
        val a = Lesson("a", "A", "ra", levels = listOf("B1"))
        val b = Lesson("b", "B", "rb", levels = listOf("B1"))
        val savedB = Lesson("b", "B", "rb", instruction = "I", lastOpened = 5)
        assertEquals(listOf(a, savedB), LessonJson.merge(listOf(a, b), listOf(savedB), "B1"))
    }

    @Test
    fun merge_appendsCustomLessonsInIdOrder_andDropsStaleCatalogState() {
        val a = Lesson("a", "A", "ra", levels = listOf("B1"))
        val custom2 = Lesson("custom-2", "C2", "r2", custom = true)
        val custom1 = Lesson("custom-1", "C1", "r1", custom = true)
        val removedFromCatalog = Lesson("old", "Old", "ro", lastOpened = 1)
        assertEquals(
            listOf(a, custom1, custom2),
            LessonJson.merge(listOf(a), listOf(custom2, removedFromCatalog, custom1), "B1"),
        )
    }

    @Test
    fun merge_hidesCatalogLessonsOutsideLevel_butKeepsCustomLessons() {
        val a = Lesson("a", "A", "ra", levels = listOf("A1"))
        val b = Lesson("b", "B", "rb", levels = listOf("B1", "B2"))
        val custom = Lesson("custom-1", "C1", "r1", custom = true)
        assertEquals(listOf(b, custom), LessonJson.merge(listOf(a, b), listOf(custom), "B2"))
        assertEquals(listOf(a, custom), LessonJson.merge(listOf(a, b), listOf(custom), "A1"))
    }

    @Test
    fun merge_keepsOpenedLessonOutsideLevel() {
        val a = Lesson("a", "A", "ra", levels = listOf("A1"))
        val savedA = Lesson("a", "A", "ra", instruction = "I", instructionLevel = "A1", lastOpened = 5, recap = "R")
        assertEquals(listOf(savedA), LessonJson.merge(listOf(a), listOf(savedA), "C1"))
    }

    @Test
    fun merge_filtersRestartedLessonByLevel() {
        val a = Lesson("a", "A", "ra", levels = listOf("A1"))
        val restartedA = Lesson("a", "A", "ra", instruction = "I", instructionLevel = "A1")
        assertEquals(emptyList<Lesson>(), LessonJson.merge(listOf(a), listOf(restartedA), "C1"))
        assertEquals(listOf(restartedA), LessonJson.merge(listOf(a), listOf(restartedA), "A1"))
    }

    @Test
    fun encode_omitsAbsentRecapAndEmptyTranscript() {
        val encoded = LessonJson.encode(Lesson("a", "A", "r"))
        assertFalse("recap" in encoded)
        assertFalse("transcript" in encoded)
    }

    @Test
    fun restarted_clearsProgressAndKeepsInstruction() {
        val lesson = Lesson("c", "C", "r", custom = true, instruction = "I", instructionLevel = "B1", lastOpened = 5, recap = "R", transcript = "T")
        assertEquals(Lesson("c", "C", "r", custom = true, instruction = "I", instructionLevel = "B1"), lesson.restarted())
    }

    @Test
    fun transcriptTurn_trimsAndSkipsBlankSides() {
        assertEquals("Learner: I has a tent\nTutor: Great!\n", transcriptTurn("  I has a tent ", " Great! "))
        assertEquals("Tutor: Welcome!\n", transcriptTurn("", "Welcome!"))
        assertEquals("", transcriptTurn(" ", ""))
    }

    @Test
    fun lessonRequest_joinsTopicAndDetails() {
        assertEquals("check-in la camping", lessonRequest(" check-in la camping ", null))
        assertEquals("check-in la camping", lessonRequest("check-in la camping", "  "))
        assertEquals("ordering coffee\nI am the customer", lessonRequest("ordering coffee ", " I am the customer"))
    }
}
