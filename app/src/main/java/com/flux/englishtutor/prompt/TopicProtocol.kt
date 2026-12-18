/*
 * Gemini REST generateContent wire format for the text model: topic preparation and level-check
 * evaluation (structured JSON output) and lesson recaps (plain text).
 * Pure functions without Android dependencies, so they can be unit-tested on the JVM.
 */
package com.flux.englishtutor.prompt

import com.flux.englishtutor.settings.AppSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** A prepared topic: an English label for the UI and the topic part of the tutor's system instruction. */
data class PreparedTopic(val title: String, val instruction: String)

/**
 * A graded level check: the CEFR [level] (one of [AppSettings.LEVELS]), its justification, the
 * learner's strengths and recurring weaknesses (quoting the learner), and the focus lesson to add:
 * its title and its topic request.
 */
data class LevelCheckResult(
    val level: String,
    val summary: String,
    val strengths: List<String>,
    val weaknesses: List<String>,
    val focusTitle: String,
    val focusRequest: String,
)

object TopicProtocol {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

    fun url(model: String): String = "$BASE_URL/$model:generateContent"

    /** Request whose response must be a JSON object with the string fields `title` and `instruction`. */
    fun requestBody(prompt: String): String =
        buildJsonObject {
            putPrompt(prompt)
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("title") { put("type", "STRING") }
                        putJsonObject("instruction") { put("type", "STRING") }
                    }
                    putJsonArray("required") {
                        add("title")
                        add("instruction")
                    }
                }
            }
        }.toString()

    /**
     * WHAT: Request whose response must be a level-check JSON object: `level` (one of
     * [AppSettings.LEVELS]), `summary`, `strengths`, `weaknesses`, `focus_title`, `focus_request`.
     * HOW: The API orders properties alphabetically unless told otherwise; the evidence comes
     * first, so the model writes its justification before it picks the level.
     */
    fun levelCheckRequestBody(prompt: String): String =
        buildJsonObject {
            putPrompt(prompt)
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("summary") { put("type", "STRING") }
                        putJsonObject("strengths") {
                            put("type", "ARRAY")
                            putJsonObject("items") { put("type", "STRING") }
                        }
                        putJsonObject("weaknesses") {
                            put("type", "ARRAY")
                            putJsonObject("items") { put("type", "STRING") }
                        }
                        putJsonObject("level") {
                            put("type", "STRING")
                            putJsonArray("enum") { AppSettings.LEVELS.forEach { add(it) } }
                        }
                        putJsonObject("focus_title") { put("type", "STRING") }
                        putJsonObject("focus_request") { put("type", "STRING") }
                    }
                    putJsonArray("propertyOrdering") { LEVEL_CHECK_FIELDS.forEach { add(it) } }
                    putJsonArray("required") { LEVEL_CHECK_FIELDS.forEach { add(it) } }
                }
            }
        }.toString()

    /** Request for a plain-text response. */
    fun textRequestBody(prompt: String): String = buildJsonObject { putPrompt(prompt) }.toString()

    /** The trimmed text of the first candidate's first part; null when the body has another shape or the text is blank. */
    fun parseText(body: String): String? =
        try {
            Json.parseToJsonElement(body).jsonObject["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
        } catch (e: IllegalArgumentException) {
            // Not JSON, or an element of an unexpected type (SerializationException is a subclass).
            null
        }

    /** The topic from a successful response body; null when it has another shape or a blank field. */
    fun parseTopic(body: String): PreparedTopic? {
        val text = parseText(body) ?: return null
        try {
            val topic = Json.parseToJsonElement(text).jsonObject
            val title = topic["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val instruction = topic["instruction"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty() || instruction.isEmpty()) return null
            return PreparedTopic(title, instruction)
        } catch (e: IllegalArgumentException) {
            return null
        }
    }

    /**
     * The level check from a successful response body; null when it has another shape, a level
     * outside [AppSettings.LEVELS], a blank text field, or a missing list. Text is trimmed and
     * blank list items are dropped; empty lists are valid.
     */
    fun parseLevelCheck(body: String): LevelCheckResult? {
        val text = parseText(body) ?: return null
        try {
            val check = Json.parseToJsonElement(text).jsonObject
            fun string(key: String) = check[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            fun list(key: String) =
                check[key]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.ifEmpty { null } }
            val level = string("level")
            val summary = string("summary")
            val focusTitle = string("focus_title")
            val focusRequest = string("focus_request")
            val strengths = list("strengths") ?: return null
            val weaknesses = list("weaknesses") ?: return null
            if (level !in AppSettings.LEVELS || summary.isEmpty() || focusTitle.isEmpty() || focusRequest.isEmpty()) {
                return null
            }
            return LevelCheckResult(level, summary, strengths, weaknesses, focusTitle, focusRequest)
        } catch (e: IllegalArgumentException) {
            return null
        }
    }

    /** The server's message from an error response body, if it has one. */
    fun errorMessage(body: String): String? =
        try {
            Json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        } catch (e: IllegalArgumentException) {
            null
        }

    private fun JsonObjectBuilder.putPrompt(prompt: String) {
        putJsonArray("contents") {
            addJsonObject {
                put("role", "user")
                putJsonArray("parts") { addJsonObject { put("text", prompt) } }
            }
        }
    }

    /** The level-check fields in generation order: evidence before the level. */
    private val LEVEL_CHECK_FIELDS = listOf("summary", "strengths", "weaknesses", "level", "focus_title", "focus_request")
}
