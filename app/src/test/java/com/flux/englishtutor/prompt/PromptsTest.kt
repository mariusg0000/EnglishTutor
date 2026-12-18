package com.flux.englishtutor.prompt

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptsTest {

    // Unit tests run with the module directory (app/) as working directory.
    private fun asset(path: String): String = File("src/main/assets/$path").readText()

    @Test
    fun fill_replacesEveryOccurrence() {
        assertEquals("1 and 1, 2", Prompts.fill("{{a}} and {{a}}, {{b}}", mapOf("a" to "1", "b" to "2")))
    }

    @Test
    fun fill_keepsUnknownPlaceholders() {
        assertEquals("{{x}} 1", Prompts.fill("{{x}} {{a}}", mapOf("a" to "1")))
    }

    @Test
    fun tutorBase_assembledInstructionHasLevelLanguageCorrectionsAndTopic() {
        val template = asset(Prompts.TUTOR_BASE)
        listOf("{{level}}", "{{native_language}}", "{{topic_instruction}}", "{{recap}}").forEach {
            assertTrue("missing $it", it in template)
        }
        val filled = Prompts.fill(
            template,
            mapOf(
                "level" to "B2", "native_language" to "Romanian", "topic_instruction" to "TOPIC-MARKER",
                "recap" to "RECAP-MARKER",
            ),
        )
        assertTrue("B2" in filled)
        assertTrue("Romanian" in filled)
        assertTrue("TOPIC-MARKER" in filled)
        assertTrue("correct only that one" in filled)
        listOf(
            "ask the learner to repeat it", "Explanation:", "Check:", "the original mistake is not a try",
            "skip step 4", "Free turn:", "Do not correct or rephrase anything in it", "the correction is finished", "Revisit, only if the point is not mastered",
            "Welcome back:", "Warm-up:", "Only if this level is A1 or A2",
            "the learner's level is B2",
        ).forEach { assertTrue("missing $it", it in filled) }
        listOf(
            "Rephrase steps:", "A more natural way to say it",
            "The learner gets two tries to repeat it; their original sentence is not a try.",
            "unnatural word order or phrasing is never a minor slip", "do not correct or rephrase anything else",
        ).forEach { assertTrue("missing $it", it in filled) }
        assertTrue("two tries" in filled)
        assertTrue("step out of the role briefly" in filled)
        assertTrue("Speak calmly and clearly" in filled)
        assertTrue("RECAP-MARKER" in filled)
        assertTrue("\"Start\"" in filled)
        assertTrue("\"Resume\"" in filled)
        assertFalse("{{" in filled)
    }

    @Test
    fun topicPreparation_hasAllPlaceholders() {
        val template = asset(Prompts.TOPIC_PREPARATION)
        listOf("{{level}}", "{{native_language}}", "{{topic}}").forEach {
            assertTrue("missing $it", it in template)
        }
        val filled = Prompts.fill(
            template,
            mapOf("level" to "B1", "native_language" to "Romanian", "topic" to "camping check-in"),
        )
        assertTrue("Focus points:" in filled)
        assertFalse("{{" in filled)
    }

    @Test
    fun lessonRecap_hasAllPlaceholders() {
        val template = asset(Prompts.LESSON_RECAP)
        listOf("{{level}}", "{{native_language}}", "{{topic_instruction}}", "{{recap}}", "{{transcript}}").forEach {
            assertTrue("missing $it", it in template)
        }
        val filled = Prompts.fill(
            template,
            mapOf(
                "level" to "B1", "native_language" to "Romanian", "topic_instruction" to "T", "recap" to "",
                "transcript" to "Learner: Hi\n",
            ),
        )
        assertFalse("{{" in filled)
    }

    @Test
    fun newLesson_hasPlaceholdersStartAndTool() {
        val template = asset(Prompts.NEW_LESSON)
        listOf("{{level}}", "{{native_language}}").forEach { assertTrue("missing $it", it in template) }
        val filled = Prompts.fill(template, mapOf("level" to "B1", "native_language" to "Romanian"))
        assertTrue("\"Start\"" in filled)
        assertTrue("create_lesson" in filled)
        assertTrue("Do not translate" in filled)
        assertTrue("Speak calmly and clearly" in filled)
        assertFalse("{{" in filled)
    }

    @Test
    fun levelCheck_hasPlaceholdersStartToolAndNoCorrections() {
        val template = asset(Prompts.LEVEL_CHECK)
        listOf("{{level}}", "{{native_language}}").forEach { assertTrue("missing $it", it in template) }
        val filled = Prompts.fill(template, mapOf("level" to "B1", "native_language" to "Romanian"))
        assertTrue("\"Start\"" in filled)
        assertTrue("finish_level_check" in filled)
        assertTrue("Never correct mistakes" in filled)
        assertFalse("{{" in filled)
    }

    @Test
    fun levelCheckEvaluation_hasPlaceholdersAndResultFields() {
        val template = asset(Prompts.LEVEL_CHECK_EVALUATION)
        listOf("{{level}}", "{{native_language}}", "{{transcript}}").forEach {
            assertTrue("missing $it", it in template)
        }
        val filled = Prompts.fill(
            template,
            mapOf("level" to "B1", "native_language" to "Romanian", "transcript" to "Learner: Hi\n"),
        )
        listOf("\"summary\"", "\"strengths\"", "\"weaknesses\"", "\"level\"", "\"focus_title\"", "\"focus_request\"")
            .forEach { assertTrue("missing field $it", it in filled) }
        assertTrue("Focus points:" in filled)
        assertFalse("{{" in filled)
    }

    @Test
    fun sessionReview_selectsOnlyCorrectionsWorthKeeping() {
        val template = asset(Prompts.SESSION_REVIEW)
        listOf("{{level}}", "{{source}}").forEach { assertTrue("missing $it", it in template) }
        assertTrue("worth keeping" in template)
        assertTrue("Skip trivial slips" in template)
        assertTrue("saved automatically" in template)
    }
}
