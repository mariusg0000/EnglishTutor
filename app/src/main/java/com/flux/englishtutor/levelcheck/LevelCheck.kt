/*
 * WHAT: One evaluated level check and its existing private history JSON representation.
 * HOW: Encoding and decoding are pure; decoding rejects incomplete or malformed records so
 * the history store can preserve and report damaged files without hiding valid checks.
 */
package com.flux.englishtutor.levelcheck

import com.flux.englishtutor.prompt.LevelCheckResult
import com.flux.englishtutor.settings.AppSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * One evaluated level check: when it was evaluated ([time], epoch milliseconds, also its file
 * name), the level in Settings before it, the evaluation, and the session transcript.
 */
data class LevelCheckRecord(
    val time: Long,
    val levelBefore: String,
    val result: LevelCheckResult,
    val transcript: String,
)

object LevelCheckJson {
    /**
     * WHAT: Reads the existing history format, preserving the stored text and transcript.
     * HOW: All fields are required; invalid shapes, types or CEFR levels throw rather than
     * supplying defaults that could misrepresent a past assessment.
     */
    fun decode(text: String): LevelCheckRecord {
        val record = Json.parseToJsonElement(text).jsonObject
        fun string(key: String): String {
            val value = record.getValue(key).jsonPrimitive
            require(value.isString) { "Invalid history field: $key" }
            return value.content
        }
        fun list(key: String): List<String> = record.getValue(key).jsonArray.map {
            val value = it.jsonPrimitive
            require(value.isString) { "Invalid history list: $key" }
            value.content
        }
        val time = record.getValue("time").jsonPrimitive
        require(!time.isString) { "Invalid history time" }
        val levelBefore = string("levelBefore")
        val result = LevelCheckResult(
            level = string("level"),
            summary = string("summary"),
            strengths = list("strengths"),
            weaknesses = list("weaknesses"),
            focusTitle = string("focusTitle"),
            focusRequest = string("focusRequest"),
        )
        require(levelBefore in AppSettings.LEVELS && result.level in AppSettings.LEVELS) {
            "Invalid history CEFR level"
        }
        require(result.summary.isNotBlank() && result.focusTitle.isNotBlank() && result.focusRequest.isNotBlank()) {
            "Incomplete history evaluation"
        }
        return LevelCheckRecord(time.long, levelBefore, result, string("transcript"))
    }

    fun encode(record: LevelCheckRecord): String =
        buildJsonObject {
            put("time", record.time)
            put("levelBefore", record.levelBefore)
            put("level", record.result.level)
            put("summary", record.result.summary)
            putJsonArray("strengths") { record.result.strengths.forEach { add(it) } }
            putJsonArray("weaknesses") { record.result.weaknesses.forEach { add(it) } }
            put("focusTitle", record.result.focusTitle)
            put("focusRequest", record.result.focusRequest)
            put("transcript", record.transcript)
        }.toString()
}
