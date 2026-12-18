/*
 * WHAT: Verifies structured review shape and speaker-specific citation acceptance.
 * HOW: Synthetic REST envelopes exercise evidence checks without a real model.
 */
package com.flux.englishtutor.review

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ReviewProtocolTest {
    private val source = ReviewSource("camp", "Campsite", listOf(
        ReviewTurn("Yesterday I goed home.", "Say: I went home."),
        ReviewTurn("I went home.", "Good. Tell me more."),
    ))
    private val correction = ReviewCorrection("I goed home", "I went home", 1, 1, "grammar")
    private fun result(items: List<ReviewCorrection> = listOf(correction)) = ReviewResult("Travel practice.", "Use past tense.", items)
    private fun payload(value: ReviewResult): JsonObject = Json.parseToJsonElement(
        ReviewJson.encode(SessionReview("review-test", 123, source, value)),
    ).jsonObject.getValue("result").jsonObject
    private fun response(value: JsonElement): String = buildJsonObject {
        putJsonArray("candidates") { addJsonObject {
            putJsonObject("content") { putJsonArray("parts") { addJsonObject { put("text", value.toString()) } } }
        } }
    }.toString()

    @Test fun schemaRequiresSummaryObjectiveAndSpeakerIndices() {
        val body = Json.parseToJsonElement(ReviewProtocol.requestBody("Review evidence")).jsonObject
        assertEquals("Review evidence", body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        val schema = body["generationConfig"]!!.jsonObject["responseSchema"]!!.jsonObject
        assertEquals(listOf("summary", "objective", "corrections"), schema["required"]!!.jsonArray.map { it.jsonPrimitive.content })
        val item = schema["properties"]!!.jsonObject["corrections"]!!.jsonObject["items"]!!.jsonObject
        assertEquals(setOf("original", "corrected", "learnerTurn", "tutorTurn", "kind"), item["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet())
    }

    @Test fun actualSpeakerSubstringsAreAccepted() {
        assertEquals(result(), ReviewProtocol.parseResponse(response(payload(result())), source))
    }

    @Test fun inventedWrongSpeakerBlankAndOutOfRangeCitationsAreDroppedIndividually() {
        val bad = listOf(
            correction.copy(original = "I had gone home"),
            correction.copy(original = "Say: I went home", learnerTurn = 1),
            correction.copy(corrected = "Yesterday I goed home"),
            correction.copy(original = " "),
            correction.copy(corrected = ""),
            correction.copy(learnerTurn = 0),
            correction.copy(tutorTurn = 8),
            correction.copy(learnerTurn = 2),
            correction.copy(kind = "pronunciation"),
        )
        val parsed = ReviewProtocol.parseResponse(response(payload(result(bad + correction))), source)
        assertEquals(result(), parsed)
    }

    @Test fun validNoCorrectionsAndAllRejectedCorrectionsAreNormalSuccesses() {
        assertEquals(result(emptyList()), ReviewProtocol.parseResponse(response(payload(result(emptyList()))), source))
        assertEquals(result(emptyList()), ReviewProtocol.parseResponse(response(payload(result(listOf(correction.copy(tutorTurn = -1))))), source))
    }

    @Test fun incompleteAndWronglyTypedCorrectionDoesNotDiscardValidFeedback() {
        val value = payload(result())
        val mixed = JsonArray(listOf(JsonObject(emptyMap()), JsonPrimitive("bad"),
            JsonObject(mapOf("original" to JsonPrimitive(4))), value["corrections"]!!.jsonArray[0]))
        assertEquals(result(), ReviewProtocol.parseResponse(response(JsonObject(value + ("corrections" to mixed))), source))
    }

    @Test fun missingOrInvalidTopLevelFeedbackRejectsResponse() {
        val value = payload(result())
        for (key in listOf("summary", "objective", "corrections")) {
            assertNull(ReviewProtocol.parseResponse(response(JsonObject(value - key)), source))
        }
        assertNull(ReviewProtocol.parseResponse(response(JsonObject(value + ("summary" to JsonPrimitive(" ")))), source))
        assertNull(ReviewProtocol.parseResponse(response(JsonObject(value + ("objective" to JsonPrimitive(4)))), source))
        for (text in listOf("not json", "[]", "{}")) assertNull(ReviewProtocol.parseResponse(text, source))
    }

    @Test fun recordRoundTripPreservesSourceIdentityTimeAndEvidence() {
        val record = SessionReview("review-test", 123, source.copy(lessonTitle = "Camping: \"Bună\""), result())
        assertEquals(record, ReviewJson.decode(ReviewJson.encode(record)))
        assertFalse(ReviewJson.encode(record).contains("apiKey"))
    }
}
