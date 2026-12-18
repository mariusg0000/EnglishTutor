/*
 * Gemini Live API wire format (BidiGenerateContent over WebSocket, camelCase JSON).
 * Pure functions without Android dependencies, so they can be unit-tested on the JVM.
 */
package com.flux.englishtutor.live

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Server events the session reacts to; all other server messages are ignored for now. */
sealed interface ServerEvent {
    data object SetupComplete : ServerEvent

    /** The user started speaking over the tutor: queued playback must be dropped. */
    data object Interrupted : ServerEvent

    /** Tutor audio: PCM 16-bit mono 24 kHz. */
    class Audio(val pcm: ByteArray) : ServerEvent

    /** The server finished generating the current turn (its audio may still be playing). */
    data object TurnComplete : ServerEvent

    /** A chunk of the transcription of the learner's speech; chunks are concatenated as they are. */
    data class InputTranscript(val text: String) : ServerEvent

    /** A chunk of the transcription of the tutor's speech; chunks are concatenated as they are. */
    data class OutputTranscript(val text: String) : ServerEvent

    /**
     * The tutor asks to create a lesson ([LiveProtocol.CREATE_LESSON]): [topic] and [details] are the
     * learner's request in their own words, untranslated; [callId] identifies the call in a reply.
     */
    data class CreateLesson(val callId: String, val topic: String, val details: String?) : ServerEvent

    /** The level-check tutor ended the interview ([LiveProtocol.FINISH_LEVEL_CHECK]). */
    data object FinishLevelCheck : ServerEvent

    /** A handle that resumes the conversation on a new connection (sent only when resumable). */
    data class ResumptionHandle(val handle: String) : ServerEvent

    /** The server will soon terminate this connection. */
    data object GoAway : ServerEvent
}

/** Why the server ended a connection, as far as the session needs to know. */
enum class CloseCause {
    /** HTTP 429 / RESOURCE_EXHAUSTED: retrying cannot help. */
    QuotaExhausted,

    /** The server refused the session: a dead connection still holds it, or it expired. */
    ResumeRejected,

    Other,
}

object LiveProtocol {
    const val ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    /** The function the new-lesson session's tutor calls to create a lesson. */
    const val CREATE_LESSON = "create_lesson"

    /** The function the level-check session's tutor calls when the interview is over. */
    const val FINISH_LEVEL_CHECK = "finish_level_check"

    /**
     * WHAT: Setup for a new connection; with [resumptionHandle] it continues an earlier one.
     * HOW: Sliding-window compression removes the session length limit; resumption is always
     * enabled so the server keeps sending handles. Both speech directions are transcribed, for
     * the lesson transcript. With [createLessonTool], the tutor can call [CREATE_LESSON]; with
     * [finishLevelCheckTool], [FINISH_LEVEL_CHECK].
     */
    fun setupMessage(
        model: String,
        voice: String,
        systemInstruction: String,
        resumptionHandle: String?,
        createLessonTool: Boolean = false,
        finishLevelCheckTool: Boolean = false,
    ): String =
        buildJsonObject {
            putJsonObject("setup") {
                put("model", "models/$model")
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") { add("AUDIO") }
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") { put("voiceName", voice) }
                        }
                    }
                }
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") { addJsonObject { put("text", systemInstruction) } }
                }
                if (createLessonTool || finishLevelCheckTool) {
                    putJsonArray("tools") {
                        addJsonObject {
                            putJsonArray("functionDeclarations") {
                                if (createLessonTool) {
                                    addJsonObject {
                                        put("name", CREATE_LESSON)
                                        put("description", "Creates a new practice lesson from the learner's request and opens it.")
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("topic") {
                                                    put("type", "STRING")
                                                    put("description", "The learner's request, in their own words and language, untranslated.")
                                                }
                                                putJsonObject("details") {
                                                    put("type", "STRING")
                                                    put("description", "Optional extra wishes of the learner, untranslated.")
                                                }
                                            }
                                            putJsonArray("required") { add("topic") }
                                        }
                                    }
                                }
                                if (finishLevelCheckTool) {
                                    addJsonObject {
                                        put("name", FINISH_LEVEL_CHECK)
                                        put("description", "Ends the level check after the interview, so the learner's answers are evaluated.")
                                    }
                                }
                            }
                        }
                    }
                }
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
                putJsonObject("contextWindowCompression") { putJsonObject("slidingWindow") {} }
                putJsonObject("sessionResumption") {
                    if (resumptionHandle != null) put("handle", resumptionHandle)
                }
            }
        }.toString()

    /** One microphone chunk: PCM 16-bit mono 16 kHz. */
    fun audioMessage(pcm: ByteArray): String =
        buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("audio") {
                    put("data", Base64.getEncoder().encodeToString(pcm))
                    put("mimeType", "audio/pcm;rate=16000")
                }
            }
        }.toString()

    /** Tells the server the microphone stream paused, so it does not wait for more speech. */
    fun audioStreamEndMessage(): String =
        buildJsonObject { putJsonObject("realtimeInput") { put("audioStreamEnd", true) } }.toString()

    /**
     * Text that opens a fresh connection: "Resume" for a lesson with a recap (the tutor welcomes
     * the learner back), otherwise "Start" (the tutor begins the scenario), per the base template.
     */
    fun startMessage(resume: Boolean): String =
        buildJsonObject { putJsonObject("realtimeInput") { put("text", if (resume) "Resume" else "Start") } }.toString()

    /** Answers a [CREATE_LESSON] call that failed, so the tutor tells the learner and asks again. */
    fun createLessonErrorMessage(callId: String, error: String): String =
        buildJsonObject {
            putJsonObject("toolResponse") {
                putJsonArray("functionResponses") {
                    addJsonObject {
                        put("id", callId)
                        put("name", CREATE_LESSON)
                        putJsonObject("response") { put("error", error) }
                    }
                }
            }
        }.toString()

    fun closeCause(reason: String): CloseCause = when {
        "RESOURCE_EXHAUSTED" in reason || reason.contains("quota", ignoreCase = true) -> CloseCause.QuotaExhausted
        reason.contains("already connected", ignoreCase = true) ||
            reason.contains("not found", ignoreCase = true) ||
            reason.contains("expired", ignoreCase = true) -> CloseCause.ResumeRejected
        else -> CloseCause.Other
    }

    fun parse(text: String): List<ServerEvent> {
        val root = Json.parseToJsonElement(text).jsonObject
        val events = mutableListOf<ServerEvent>()
        if ("setupComplete" in root) events += ServerEvent.SetupComplete
        root["serverContent"]?.jsonObject?.let { content ->
            if (content["interrupted"]?.jsonPrimitive?.booleanOrNull == true) events += ServerEvent.Interrupted
            content["modelTurn"]?.jsonObject?.get("parts")?.jsonArray?.forEach { part ->
                val data = part.jsonObject["inlineData"]?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
                if (data != null) events += ServerEvent.Audio(Base64.getDecoder().decode(data))
            }
            val input = content["inputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            if (!input.isNullOrEmpty()) events += ServerEvent.InputTranscript(input)
            val output = content["outputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            if (!output.isNullOrEmpty()) events += ServerEvent.OutputTranscript(output)
            if (content["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) events += ServerEvent.TurnComplete
        }
        root["sessionResumptionUpdate"]?.jsonObject?.let { update ->
            val handle = update["newHandle"]?.jsonPrimitive?.contentOrNull
            val resumable = update["resumable"]?.jsonPrimitive?.booleanOrNull == true
            if (resumable && !handle.isNullOrEmpty()) events += ServerEvent.ResumptionHandle(handle)
        }
        root["toolCall"]?.jsonObject?.get("functionCalls")?.jsonArray?.forEach { element ->
            val call = element as? JsonObject ?: return@forEach
            val name = (call["name"] as? JsonPrimitive)?.contentOrNull
            if (name == FINISH_LEVEL_CHECK) {
                events += ServerEvent.FinishLevelCheck
                return@forEach
            }
            if (name != CREATE_LESSON) return@forEach
            val id = (call["id"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val args = call["args"] as? JsonObject
            val topic = (args?.get("topic") as? JsonPrimitive)?.contentOrNull?.trim()
            if (topic.isNullOrEmpty()) return@forEach
            val details = (args?.get("details") as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
            events += ServerEvent.CreateLesson(id, topic, details)
        }
        if ("goAway" in root) events += ServerEvent.GoAway
        return events
    }
}
