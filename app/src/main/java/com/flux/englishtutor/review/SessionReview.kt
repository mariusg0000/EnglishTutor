/*
 * WHAT: Captured session evidence, accepted review feedback and separate private JSON records.
 * HOW: Turn indices are one-based; citations must be nonblank substrings of the named speaker
 * in the captured turn. This verifies textual evidence only, never pronunciation or model intent.
 */
package com.flux.englishtutor.review

import kotlinx.serialization.json.*

data class ReviewTurn(val learner: String, val tutor: String)
data class ReviewSource(val lessonId: String, val lessonTitle: String, val turns: List<ReviewTurn>) {
    val hasLearnerSpeech: Boolean get() = turns.any { it.learner.isNotBlank() }
}
data class ReviewCorrection(
    val original: String,
    val corrected: String,
    val learnerTurn: Int,
    val tutorTurn: Int,
    val kind: String,
)
data class ReviewResult(val summary: String, val objective: String, val corrections: List<ReviewCorrection>)
data class SessionReview(val id: String, val time: Long, val source: ReviewSource, val result: ReviewResult)
data class ReviewEndState(
    val source: ReviewSource,
    val working: Boolean = false,
    val record: SessionReview? = null,
    val errorMessage: String? = null,
)

/**
 * WHAT: Checks both citations against their speaker-specific, one-based source turn.
 * HOW: Exact substring matching avoids turning a plausible paraphrase or wrong-speaker quote
 * into evidence. Only grammar/vocabulary categories belong to this review contract.
 */
internal fun ReviewCorrection.supportedBy(source: ReviewSource): Boolean =
    original.isNotBlank() && corrected.isNotBlank() && kind in setOf("grammar", "vocabulary") &&
        source.turns.getOrNull(learnerTurn - 1)?.learner?.contains(original) == true &&
        source.turns.getOrNull(tutorTurn - 1)?.tutor?.contains(corrected) == true

internal fun JsonObject.requiredText(key: String): String {
    val value = getValue(key).jsonPrimitive
    require(value.isString && value.content.isNotBlank()) { "Invalid review field: $key" }
    return value.content
}

object ReviewJson {
    /** Source JSON doubles as prompt evidence; no transcript text is interpolated as instructions. */
    fun source(source: ReviewSource): JsonObject = buildJsonObject {
        put("lessonId", source.lessonId)
        put("lessonTitle", source.lessonTitle)
        putJsonArray("turns") {
            source.turns.forEachIndexed { index, turn ->
                addJsonObject {
                    put("turn", index + 1)
                    put("learner", turn.learner)
                    put("tutor", turn.tutor)
                }
            }
        }
    }

    fun encode(record: SessionReview): String = buildJsonObject {
        put("id", record.id)
        put("time", record.time)
        put("source", source(record.source))
        putJsonObject("result") {
            put("summary", record.result.summary)
            put("objective", record.result.objective)
            putJsonArray("corrections") {
                record.result.corrections.forEach { correction ->
                    addJsonObject {
                        put("original", correction.original)
                        put("corrected", correction.corrected)
                        put("learnerTurn", correction.learnerTurn)
                        put("tutorTurn", correction.tutorTurn)
                        put("kind", correction.kind)
                    }
                }
            }
        }
    }.toString()

    fun decode(text: String): SessionReview {
        val record = Json.parseToJsonElement(text).jsonObject
        val evidence = record.getValue("source").jsonObject
        val turns = evidence.getValue("turns").jsonArray.mapIndexed { index, element ->
            val turn = element.jsonObject
            require(turn.getValue("turn").jsonPrimitive.int == index + 1)
            fun speech(key: String): String {
                val value = turn.getValue(key).jsonPrimitive
                require(value.isString)
                return value.content
            }
            ReviewTurn(speech("learner"), speech("tutor"))
        }
        val source = ReviewSource(evidence.requiredText("lessonId"), evidence.requiredText("lessonTitle"), turns)
        val result = ReviewProtocol.result(record.getValue("result").jsonObject, source)
        return SessionReview(record.requiredText("id"), record.getValue("time").jsonPrimitive.long, source, result)
    }
}
