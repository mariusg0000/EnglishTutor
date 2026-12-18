/*
 * WHAT: An automatically saved correction pair with its distinct source-review identities.
 * HOW: Case/Unicode-whitespace normalization defines equivalence, not punctuation or meaning.
 * Stable pair-derived filenames allow serialized saves to aggregate without a separate index.
 */
package com.flux.englishtutor.review

import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.json.*

data class SavedMistake(val original: String, val corrected: String, val sourceReviewIds: List<String>) {
    val id: String get() = mistakeId(original, corrected)
    val recurrence: Int get() = sourceReviewIds.size
}

internal fun normalizedMistakeText(text: String): String =
    text.replace(Regex("[\\s\\p{Z}\\u0085]+"), " ").trim().lowercase(Locale.ROOT)

internal fun mistakeId(original: String, corrected: String): String {
    val pair = buildJsonArray { add(normalizedMistakeText(original)); add(normalizedMistakeText(corrected)) }
    return MessageDigest.getInstance("SHA-256").digest(pair.toString().toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

internal object MistakeJson {
    fun encode(record: SavedMistake): String = buildJsonObject {
        put("original", record.original)
        put("corrected", record.corrected)
        putJsonArray("sourceReviewIds") { record.sourceReviewIds.forEach { add(it) } }
    }.toString()

    fun decode(text: String): SavedMistake {
        val value = Json.parseToJsonElement(text).jsonObject
        val ids = value.getValue("sourceReviewIds").jsonArray.map {
            val id = it.jsonPrimitive
            require(id.isString && id.content.isNotBlank()) { "Invalid source review identity" }
            id.content
        }
        require(ids.isNotEmpty() && ids.distinct().size == ids.size) { "Invalid source review identities" }
        return SavedMistake(value.requiredText("original"), value.requiredText("corrected"), ids)
    }
}
