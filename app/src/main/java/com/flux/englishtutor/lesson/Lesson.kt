/*
 * Lesson model, its JSON form (catalog asset and saved lesson files), and the transcript format.
 * Pure functions without Android dependencies, so they can be unit-tested on the JVM.
 */
package com.flux.englishtutor.lesson

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * WHAT: A lesson: a topic or role-play that the user opens and resumes.
 * HOW: [id] is also the saved file name, so it must be filename-safe. [instruction] is prepared
 * by the text model and reused while [instructionLevel], the English level it was prepared for,
 * matches the level in Settings or the lesson is in progress ([reusableInstruction]); [lastOpened] is epoch milliseconds.
 * [recap] is the text model's summary of the earlier sessions, and [transcript] holds the turns
 * since that recap ([transcriptTurn]); End folds the transcript into a new recap in the background, and the next opening folds whatever remains.
 * [levels] are the CEFR levels a catalog lesson suits, [category] and [icon] its category and icon key
 * (ui/LessonVisuals.kt); these come from the catalog only and are never saved, and lessons created by
 * voice have none.
 */
data class Lesson(
    val id: String,
    val title: String,
    val request: String,
    val custom: Boolean = false,
    val instruction: String? = null,
    val instructionLevel: String? = null,
    val lastOpened: Long? = null,
    val recap: String? = null,
    val transcript: String = "",
    val levels: List<String> = emptyList(),
    val category: String? = null,
    val icon: String? = null,
) {
    /** The lesson as never practiced: its progress is dropped, its prepared instruction is kept. */
    fun restarted(): Lesson = copy(lastOpened = null, recap = null, transcript = "")

    /**
     * WHAT: The saved [instruction] to reuse at [level], or null when it must be prepared.
     * HOW: Reused when it exists and was prepared for [level] or the lesson is in progress
     * ([lastOpened] set): the recap describes progress in that scenario, so a level change must not
     * replace it. Restart clears [lastOpened], so a restarted lesson is prepared again for a new level.
     */
    fun reusableInstruction(level: String): String? =
        instruction?.takeIf { instructionLevel == level || lastOpened != null }
}

/**
 * WHAT: Folds the lesson's transcript into its recap and saves the lesson with an empty transcript.
 * HOW: Does nothing for an empty transcript. Failures of [recap] or [save] propagate; the transcript
 * then stays saved and the next opening recaps it.
 */
suspend fun foldTranscriptIntoRecap(
    lesson: Lesson,
    recap: suspend (Lesson) -> String,
    save: suspend (Lesson) -> Unit,
) {
    if (lesson.transcript.isEmpty()) return
    save(lesson.copy(recap = recap(lesson), transcript = ""))
}

/** One finished turn as transcript lines, "Learner: …" then "Tutor: …"; blank sides are left out. */
fun transcriptTurn(learner: String, tutor: String): String =
    buildString {
        if (learner.isNotBlank()) append("Learner: ").append(learner.trim()).append('\n')
        if (tutor.isNotBlank()) append("Tutor: ").append(tutor.trim()).append('\n')
    }

/** The topic request of a lesson created by voice: the topic, then the optional details on their own line. */
fun lessonRequest(topic: String, details: String?): String =
    if (details.isNullOrBlank()) topic.trim() else "${topic.trim()}\n${details.trim()}"

object LessonJson {
    fun encode(lesson: Lesson): String =
        buildJsonObject {
            put("id", lesson.id)
            put("title", lesson.title)
            put("request", lesson.request)
            put("custom", lesson.custom)
            lesson.instruction?.let { put("instruction", it) }
            lesson.instructionLevel?.let { put("instructionLevel", it) }
            lesson.lastOpened?.let { put("lastOpened", it) }
            lesson.recap?.let { put("recap", it) }
            if (lesson.transcript.isNotEmpty()) put("transcript", lesson.transcript)
        }.toString()

    fun decode(text: String): Lesson = lessonOf(Json.parseToJsonElement(text).jsonObject)

    /** The catalog asset: a JSON array of lessons with id, title, request, levels, category and icon. */
    fun decodeCatalog(text: String): List<Lesson> =
        Json.parseToJsonElement(text).jsonArray.map { lessonOf(it.jsonObject) }

    /**
     * The lesson list at [level]: catalog lessons in catalog order, each replaced by its saved state
     * when there is one, then the saved lessons created by voice, in id order (ids sort by creation).
     * A catalog lesson whose levels do not include [level] is left out unless it is opened (in
     * progress), so a level change never hides progress; a restarted lesson is filtered again.
     * A saved state takes its entry's category and icon, which are not saved.
     */
    fun merge(catalog: List<Lesson>, saved: List<Lesson>, level: String): List<Lesson> {
        val savedById = saved.associateBy { it.id }
        val shown = catalog.mapNotNull { entry ->
            val state = savedById[entry.id]?.copy(category = entry.category, icon = entry.icon)
            when {
                state?.lastOpened != null -> state
                level in entry.levels -> state ?: entry
                else -> null
            }
        }
        return shown + saved.filter { it.custom }.sortedBy { it.id }
    }

    private fun lessonOf(o: JsonObject) = Lesson(
        id = o.getValue("id").jsonPrimitive.content,
        title = o.getValue("title").jsonPrimitive.content,
        request = o.getValue("request").jsonPrimitive.content,
        custom = o["custom"]?.jsonPrimitive?.booleanOrNull ?: false,
        instruction = o["instruction"]?.jsonPrimitive?.contentOrNull,
        instructionLevel = o["instructionLevel"]?.jsonPrimitive?.contentOrNull,
        lastOpened = o["lastOpened"]?.jsonPrimitive?.longOrNull,
        recap = o["recap"]?.jsonPrimitive?.contentOrNull,
        transcript = o["transcript"]?.jsonPrimitive?.contentOrNull ?: "",
        levels = o["levels"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
        category = o["category"]?.jsonPrimitive?.contentOrNull,
        icon = o["icon"]?.jsonPrimitive?.contentOrNull,
    )
}
