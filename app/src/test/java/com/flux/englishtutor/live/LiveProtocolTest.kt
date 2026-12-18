package com.flux.englishtutor.live

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveProtocolTest {

    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun b64(vararg bytes: Byte): String = Base64.getEncoder().encodeToString(bytes)

    private fun setup(handle: String?): JsonObject =
        obj(LiveProtocol.setupMessage("gemini-3.8-live", "Kore", "Be nice", handle))["setup"]!!.jsonObject

    @Test
    fun setupMessage_containsModelAudioModalityVoiceAndInstruction() {
        val setup = setup(null)
        assertEquals("models/gemini-3.8-live", setup["model"]!!.jsonPrimitive.content)
        val generation = setup["generationConfig"]!!.jsonObject
        assertEquals("AUDIO", generation["responseModalities"]!!.jsonArray.single().jsonPrimitive.content)
        val voice = generation["speechConfig"]!!.jsonObject["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
            .jsonObject["voiceName"]!!.jsonPrimitive.content
        assertEquals("Kore", voice)
        val text = setup["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!
            .jsonPrimitive.content
        assertEquals("Be nice", text)
    }

    @Test
    fun setupMessage_withoutHandle_enablesCompressionAndEmptyResumption() {
        val setup = setup(null)
        assertEquals(JsonObject(emptyMap()), setup["contextWindowCompression"]!!.jsonObject["slidingWindow"])
        assertEquals(JsonObject(emptyMap()), setup["sessionResumption"])
    }

    @Test
    fun setupMessage_withHandle_resumesFromIt() {
        val setup = setup("h1")
        assertEquals("h1", setup["sessionResumption"]!!.jsonObject["handle"]!!.jsonPrimitive.content)
        assertEquals(JsonObject(emptyMap()), setup["contextWindowCompression"]!!.jsonObject["slidingWindow"])
    }

    @Test
    fun audioMessage_encodesPcmAsBase64With16kMimeType() {
        val audio = obj(LiveProtocol.audioMessage(byteArrayOf(1, 2, 3)))["realtimeInput"]!!.jsonObject["audio"]!!.jsonObject
        assertEquals("audio/pcm;rate=16000", audio["mimeType"]!!.jsonPrimitive.content)
        assertArrayEquals(byteArrayOf(1, 2, 3), Base64.getDecoder().decode(audio["data"]!!.jsonPrimitive.content))
    }

    @Test
    fun audioStreamEndMessage_setsFlag() {
        val input = obj(LiveProtocol.audioStreamEndMessage())["realtimeInput"]!!.jsonObject
        assertTrue(input["audioStreamEnd"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun startMessage_sendsStartText() {
        val input = obj(LiveProtocol.startMessage(resume = false))["realtimeInput"]!!.jsonObject
        assertEquals("Start", input["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun startMessage_resume_sendsResumeText() {
        val input = obj(LiveProtocol.startMessage(resume = true))["realtimeInput"]!!.jsonObject
        assertEquals("Resume", input["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun setupMessage_enablesInputAndOutputTranscription() {
        val setup = setup(null)
        assertEquals(JsonObject(emptyMap()), setup["inputAudioTranscription"])
        assertEquals(JsonObject(emptyMap()), setup["outputAudioTranscription"])
    }

    @Test
    fun parse_transcriptions_comeBeforeTurnComplete() {
        val text = """{"serverContent":{"inputTranscription":{"text":" I have"},""" +
            """"outputTranscription":{"text":"Hello"},"turnComplete":true}}"""
        assertEquals(
            listOf(ServerEvent.InputTranscript(" I have"), ServerEvent.OutputTranscript("Hello"), ServerEvent.TurnComplete),
            LiveProtocol.parse(text),
        )
    }

    @Test
    fun parse_emptyTranscription_isIgnored() {
        assertTrue(LiveProtocol.parse("""{"serverContent":{"outputTranscription":{}}}""").isEmpty())
        assertTrue(LiveProtocol.parse("""{"serverContent":{"inputTranscription":{"text":""}}}""").isEmpty())
    }

    @Test
    fun parse_setupComplete() {
        assertEquals(listOf(ServerEvent.SetupComplete), LiveProtocol.parse("""{"setupComplete":{}}"""))
    }

    @Test
    fun parse_modelTurnAudioParts_inOrder() {
        val text = """{"serverContent":{"modelTurn":{"parts":[""" +
            """{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"${b64(1, 2)}"}},""" +
            """{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"${b64(3)}"}}]}}}"""
        val events = LiveProtocol.parse(text)
        assertEquals(2, events.size)
        assertArrayEquals(byteArrayOf(1, 2), (events[0] as ServerEvent.Audio).pcm)
        assertArrayEquals(byteArrayOf(3), (events[1] as ServerEvent.Audio).pcm)
    }

    @Test
    fun parse_interrupted() {
        assertEquals(listOf(ServerEvent.Interrupted), LiveProtocol.parse("""{"serverContent":{"interrupted":true}}"""))
    }

    @Test
    fun parse_turnComplete() {
        assertEquals(listOf(ServerEvent.TurnComplete), LiveProtocol.parse("""{"serverContent":{"turnComplete":true}}"""))
    }

    @Test
    fun parse_audioThenTurnComplete_inSameMessage() {
        val text = """{"serverContent":{"modelTurn":{"parts":[""" +
            """{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"${b64(7)}"}}]},"turnComplete":true}}"""
        val events = LiveProtocol.parse(text)
        assertEquals(2, events.size)
        assertArrayEquals(byteArrayOf(7), (events[0] as ServerEvent.Audio).pcm)
        assertEquals(ServerEvent.TurnComplete, events[1])
    }

    @Test
    fun parse_resumableUpdate_givesHandle() {
        assertEquals(
            listOf(ServerEvent.ResumptionHandle("h")),
            LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"h","resumable":true}}"""),
        )
    }

    @Test
    fun parse_nonResumableOrEmptyUpdate_isIgnored() {
        assertTrue(LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"h","resumable":false}}""").isEmpty())
        assertTrue(LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"","resumable":true}}""").isEmpty())
        assertTrue(LiveProtocol.parse("""{"sessionResumptionUpdate":{}}""").isEmpty())
    }

    @Test
    fun parse_goAway() {
        assertEquals(listOf(ServerEvent.GoAway), LiveProtocol.parse("""{"goAway":{"timeLeft":"10s"}}"""))
    }

    @Test
    fun parse_ignoresOtherMessages() {
        assertTrue(LiveProtocol.parse("""{"usageMetadata":{"totalTokenCount":5}}""").isEmpty())
        assertTrue(LiveProtocol.parse("""{"serverContent":{"generationComplete":true}}""").isEmpty())
    }

    @Test
    fun closeCause_classifiesReasons() {
        assertEquals(CloseCause.QuotaExhausted, LiveProtocol.closeCause("RESOURCE_EXHAUSTED"))
        assertEquals(
            CloseCause.QuotaExhausted,
            LiveProtocol.closeCause("You exceeded your current Quota, please check your plan."),
        )
        assertEquals(
            CloseCause.ResumeRejected,
            LiveProtocol.closeCause("BidiGenerateContent session is already connected to an existing client"),
        )
        assertEquals(
            CloseCause.ResumeRejected,
            LiveProtocol.closeCause("BidiGenerateContent session not found or expired"),
        )
        assertEquals(CloseCause.ResumeRejected, LiveProtocol.closeCause("Requested entity was not found."))
        assertEquals(CloseCause.Other, LiveProtocol.closeCause("Internal error encountered."))
        assertEquals(CloseCause.Other, LiveProtocol.closeCause(""))
    }

    @Test
    fun setupMessage_withoutTool_hasNoTools() {
        assertFalse("tools" in setup(null))
    }

    @Test
    fun setupMessage_withCreateLessonTool_declaresIt() {
        val setup = obj(LiveProtocol.setupMessage("m", "Kore", "x", null, createLessonTool = true))["setup"]!!.jsonObject
        val declaration = setup["tools"]!!.jsonArray.single().jsonObject["functionDeclarations"]!!.jsonArray.single().jsonObject
        assertEquals("create_lesson", declaration["name"]!!.jsonPrimitive.content)
        val parameters = declaration["parameters"]!!.jsonObject
        val properties = parameters["properties"]!!.jsonObject
        assertEquals("STRING", properties["topic"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("STRING", properties["details"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("topic", parameters["required"]!!.jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun parse_createLessonCall_givesTopicAndDetails() {
        val events = LiveProtocol.parse(
            """{"toolCall":{"functionCalls":[{"name":"create_lesson","args":{"topic":" check-in la camping ","details":"cu cortul"},"id":"call_1"}]}}""",
        )
        assertEquals(listOf(ServerEvent.CreateLesson("call_1", "check-in la camping", "cu cortul")), events)
    }

    @Test
    fun parse_createLessonCall_withoutDetails_givesNullDetails() {
        val events = LiveProtocol.parse(
            """{"toolCall":{"functionCalls":[{"name":"create_lesson","args":{"topic":"ordering coffee","details":" "},"id":"c2"}]}}""",
        )
        assertEquals(listOf(ServerEvent.CreateLesson("c2", "ordering coffee", null)), events)
    }

    @Test
    fun parse_otherFunctionOrBlankTopic_isIgnored() {
        assertEquals(
            emptyList<ServerEvent>(),
            LiveProtocol.parse("""{"toolCall":{"functionCalls":[{"name":"other","args":{"topic":"x"},"id":"a"}]}}"""),
        )
        assertEquals(
            emptyList<ServerEvent>(),
            LiveProtocol.parse("""{"toolCall":{"functionCalls":[{"name":"create_lesson","args":{"topic":" "},"id":"b"}]}}"""),
        )
        assertEquals(
            emptyList<ServerEvent>(),
            LiveProtocol.parse("""{"toolCall":{"functionCalls":[{"name":"create_lesson","args":null,"id":"c"}]}}"""),
        )
    }

    @Test
    fun createLessonErrorMessage_answersTheCallWithTheError() {
        val response = obj(LiveProtocol.createLessonErrorMessage("call_1", "boom"))["toolResponse"]!!.jsonObject
        val answer = response["functionResponses"]!!.jsonArray.single().jsonObject
        assertEquals("call_1", answer["id"]!!.jsonPrimitive.content)
        assertEquals("create_lesson", answer["name"]!!.jsonPrimitive.content)
        assertEquals("boom", answer["response"]!!.jsonObject["error"]!!.jsonPrimitive.content)
    }

    @Test
    fun setupMessage_withFinishLevelCheckTool_declaresOnlyIt() {
        val setup = obj(LiveProtocol.setupMessage("m", "Kore", "x", null, finishLevelCheckTool = true))["setup"]!!.jsonObject
        val declaration = setup["tools"]!!.jsonArray.single().jsonObject["functionDeclarations"]!!.jsonArray.single().jsonObject
        assertEquals("finish_level_check", declaration["name"]!!.jsonPrimitive.content)
        assertFalse("parameters" in declaration)
    }

    @Test
    fun parse_finishLevelCheckCall_withOrWithoutArgs() {
        assertEquals(
            listOf<ServerEvent>(ServerEvent.FinishLevelCheck),
            LiveProtocol.parse("""{"toolCall":{"functionCalls":[{"name":"finish_level_check","args":{},"id":"f1"}]}}"""),
        )
        assertEquals(
            listOf<ServerEvent>(ServerEvent.FinishLevelCheck),
            LiveProtocol.parse("""{"toolCall":{"functionCalls":[{"name":"finish_level_check","id":"f2"}]}}"""),
        )
    }
}
