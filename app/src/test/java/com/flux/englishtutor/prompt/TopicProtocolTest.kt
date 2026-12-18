package com.flux.englishtutor.prompt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopicProtocolTest {

    private fun response(text: String): String =
        """{"candidates":[{"content":{"role":"model","parts":[{"text":${JsonPrimitive(text)}}]}}]}"""

    @Test
    fun url_targetsModelGenerateContent() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            TopicProtocol.url("gemini-3.5-flash-lite"),
        )
    }

    @Test
    fun requestBody_sendsPromptAndRequiresTitleAndInstructionJson() {
        val root = Json.parseToJsonElement(TopicProtocol.requestBody("hi")).jsonObject
        val content = root["contents"]!!.jsonArray[0].jsonObject
        assertEquals("user", content["role"]!!.jsonPrimitive.content)
        assertEquals("hi", content["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        val config = root["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        val schema = config["responseSchema"]!!.jsonObject
        assertEquals("OBJECT", schema["type"]!!.jsonPrimitive.content)
        val properties = schema["properties"]!!.jsonObject
        assertEquals("STRING", properties["title"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("STRING", properties["instruction"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(listOf("title", "instruction"), schema["required"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun parseTopic_validResponse_trimsFields() {
        val body = response("""{"title":" Campsite Check-in ","instruction":" You are a receptionist. "}""")
        assertEquals(PreparedTopic("Campsite Check-in", "You are a receptionist."), TopicProtocol.parseTopic(body))
    }

    @Test
    fun parseTopic_blankOrMissingField_isNull() {
        assertNull(TopicProtocol.parseTopic(response("""{"title":"  ","instruction":"You are a host."}""")))
        assertNull(TopicProtocol.parseTopic(response("""{"title":"Travel"}""")))
    }

    @Test
    fun parseTopic_textNotJson_isNull() {
        assertNull(TopicProtocol.parseTopic(response("Sure! Here is your topic.")))
    }

    @Test
    fun parseTopic_noCandidatesOrNonJsonBody_isNull() {
        assertNull(TopicProtocol.parseTopic("{}"))
        assertNull(TopicProtocol.parseTopic("""{"candidates":[]}"""))
        assertNull(TopicProtocol.parseTopic("<html>oops</html>"))
    }

    @Test
    fun errorMessage_extractsServerMessage() {
        assertEquals(
            "API key not valid.",
            TopicProtocol.errorMessage("""{"error":{"code":400,"message":"API key not valid.","status":"INVALID_ARGUMENT"}}"""),
        )
        assertNull(TopicProtocol.errorMessage("<html>Bad Gateway</html>"))
        assertNull(TopicProtocol.errorMessage("{}"))
    }

    @Test
    fun textRequestBody_sendsPromptWithoutSchema() {
        val root = Json.parseToJsonElement(TopicProtocol.textRequestBody("recap")).jsonObject
        val content = root["contents"]!!.jsonArray[0].jsonObject
        assertEquals("user", content["role"]!!.jsonPrimitive.content)
        assertEquals("recap", content["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        assertNull(root["generationConfig"])
    }

    @Test
    fun parseText_trimsText_andRejectsBlankOrOtherShapes() {
        assertEquals("The learner practiced booking.", TopicProtocol.parseText(response("  The learner practiced booking.\n")))
        assertNull(TopicProtocol.parseText(response("   ")))
        assertNull(TopicProtocol.parseText("""{"candidates":[]}"""))
        assertNull(TopicProtocol.parseText("<html>oops</html>"))
    }

    private val validCheck =
        """{"summary":" Sustains B2 tasks. ","strengths":["Wide vocabulary"," "],"weaknesses":["Articles: \"with the friend\""],""" +
            """"level":" B2 ","focus_title":" Focus: Articles ","focus_request":" Practice articles. "}"""

    @Test
    fun levelCheckRequestBody_sendsPromptAndRequiresOrderedLevelCheckJson() {
        val root = Json.parseToJsonElement(TopicProtocol.levelCheckRequestBody("grade")).jsonObject
        val content = root["contents"]!!.jsonArray[0].jsonObject
        assertEquals("grade", content["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        val config = root["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        val schema = config["responseSchema"]!!.jsonObject
        val properties = schema["properties"]!!.jsonObject
        val level = properties["level"]!!.jsonObject
        assertEquals("STRING", level["type"]!!.jsonPrimitive.content)
        assertEquals(listOf("A1", "A2", "B1", "B2", "C1", "C2"), level["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("ARRAY", properties["strengths"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("STRING", properties["weaknesses"]!!.jsonObject["items"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        val fields = listOf("summary", "strengths", "weaknesses", "level", "focus_title", "focus_request")
        assertEquals(fields, schema["propertyOrdering"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(fields, schema["required"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun parseLevelCheck_validResponse_trimsAndDropsBlankItems() {
        assertEquals(
            LevelCheckResult(
                "B2", "Sustains B2 tasks.", listOf("Wide vocabulary"), listOf("Articles: \"with the friend\""),
                "Focus: Articles", "Practice articles.",
            ),
            TopicProtocol.parseLevelCheck(response(validCheck)),
        )
    }

    @Test
    fun parseLevelCheck_emptyLists_areValid() {
        val text = """{"summary":"s","strengths":[],"weaknesses":[],"level":"C2","focus_title":"t","focus_request":"r"}"""
        assertEquals(LevelCheckResult("C2", "s", emptyList(), emptyList(), "t", "r"), TopicProtocol.parseLevelCheck(response(text)))
    }

    @Test
    fun parseLevelCheck_unknownLevel_blankField_missingList_orNotJson_isNull() {
        assertNull(TopicProtocol.parseLevelCheck(response(validCheck.replace(" B2 ", "B3"))))
        assertNull(TopicProtocol.parseLevelCheck(response(validCheck.replace(" B2 ", "b2"))))
        assertNull(TopicProtocol.parseLevelCheck(response(validCheck.replace(" Sustains B2 tasks. ", " "))))
        assertNull(TopicProtocol.parseLevelCheck(response(validCheck.replace(" Focus: Articles ", ""))))
        assertNull(TopicProtocol.parseLevelCheck(response(validCheck.replace(" Practice articles. ", ""))))
        assertNull(
            TopicProtocol.parseLevelCheck(
                response("""{"summary":"s","weaknesses":[],"level":"B1","focus_title":"t","focus_request":"r"}"""),
            ),
        )
        assertNull(
            TopicProtocol.parseLevelCheck(
                response("""{"summary":"s","strengths":"x","weaknesses":[],"level":"B1","focus_title":"t","focus_request":"r"}"""),
            ),
        )
        assertNull(TopicProtocol.parseLevelCheck(response("B2, well done.")))
        assertNull(TopicProtocol.parseLevelCheck("{}"))
    }
}
