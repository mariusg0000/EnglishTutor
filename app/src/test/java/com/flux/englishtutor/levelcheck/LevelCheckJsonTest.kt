package com.flux.englishtutor.levelcheck

import com.flux.englishtutor.prompt.LevelCheckResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class LevelCheckJsonTest {

    @Test
    fun encode_writesTimeLevelsEvaluationAndTranscript() {
        val record = LevelCheckRecord(
            time = 1762128000000L,
            levelBefore = "B1",
            result = LevelCheckResult(
                "B2", "Sustains B2 tasks.", listOf("Wide vocabulary"), listOf("Articles: \"with the friend\""),
                "Focus: Articles", "Practice articles in a travel story.",
            ),
            transcript = "Learner: Hi\nTutor: Hello\n",
        )
        val o = Json.parseToJsonElement(LevelCheckJson.encode(record)).jsonObject
        assertEquals(1762128000000L, o["time"]!!.jsonPrimitive.content.toLong())
        assertEquals("B1", o["levelBefore"]!!.jsonPrimitive.content)
        assertEquals("B2", o["level"]!!.jsonPrimitive.content)
        assertEquals("Sustains B2 tasks.", o["summary"]!!.jsonPrimitive.content)
        assertEquals(listOf("Wide vocabulary"), o["strengths"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("Articles: \"with the friend\""), o["weaknesses"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("Focus: Articles", o["focusTitle"]!!.jsonPrimitive.content)
        assertEquals("Practice articles in a travel story.", o["focusRequest"]!!.jsonPrimitive.content)
        assertEquals("Learner: Hi\nTutor: Hello\n", o["transcript"]!!.jsonPrimitive.content)
    }

    private val historyRecord = LevelCheckRecord(
        1762128000000L, "B1",
        LevelCheckResult("B2", " Summary with quotes: \"hello\". ", listOf("Wide vocabulary"),
            listOf("Articles: \"with the friend\""), "Focus: Articles", "Practice articles."),
        "Learner: Bună!\nTutor: Hello\n",
    )

    @Test fun decode_roundTripsExistingWriterWithoutChangingText() {
        assertEquals(historyRecord, LevelCheckJson.decode(LevelCheckJson.encode(historyRecord)))
    }

    @Test fun decode_readsExistingLiteralFormatWithEmptyEvidenceLists() {
        val text = """{"time":123,"levelBefore":"A2","level":"B1","summary":"Summary",
            "strengths":[],"weaknesses":[],"focusTitle":"Focus","focusRequest":"Practice",
            "transcript":"Learner: Hi\n"}"""
        assertEquals(LevelCheckRecord(123, "A2", LevelCheckResult("B1", "Summary", emptyList(),
            emptyList(), "Focus", "Practice"), "Learner: Hi\n"), LevelCheckJson.decode(text))
    }

    @Test fun decode_rejectsMissingFieldsRatherThanInventingPastData() {
        val record = Json.parseToJsonElement(LevelCheckJson.encode(historyRecord)).jsonObject
        for (key in record.keys) assertInvalid(JsonObject(record - key).toString())
    }

    @Test fun decode_rejectsInvalidJsonAndFieldShapes() {
        for (text in listOf("not json", "[]", "{}", "null")) assertInvalid(text)
        val record = Json.parseToJsonElement(LevelCheckJson.encode(historyRecord)).jsonObject
        val badFields = listOf(
            "time" to JsonPrimitive("yesterday"),
            "time" to JsonPrimitive("123"),
            "time" to JsonPrimitive(1.5),
            "level" to JsonPrimitive("B1+"),
            "levelBefore" to JsonPrimitive("unknown"),
            "summary" to JsonPrimitive(17),
            "summary" to JsonPrimitive(" "),
            "strengths" to JsonPrimitive("not a list"),
            "weaknesses" to Json.parseToJsonElement("[null]"),
            "focusTitle" to JsonPrimitive(""),
            "focusRequest" to JsonPrimitive(""),
            "transcript" to Json.parseToJsonElement("null"),
        )
        for ((key, value) in badFields) assertInvalid(JsonObject(record + (key to value)).toString())
    }

    private fun assertInvalid(text: String) {
        try {
            LevelCheckJson.decode(text)
            fail("Expected invalid history: $text")
        } catch (expected: IllegalArgumentException) {
            // Malformed JSON, types and invalid CEFR values are not valid saved checks.
        } catch (expected: NoSuchElementException) {
            // Existing history requires every encoded field.
        }
    }
}
