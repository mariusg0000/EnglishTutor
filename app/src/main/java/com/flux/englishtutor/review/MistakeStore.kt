/*
 * WHAT: Persists accepted corrections saved automatically from session reviews, independently of reviews and lessons.
 * HOW: One normalized pair per private mistakes/ JSON file. Shared ordered read/merge/write
 * prevents lost recurrence updates across store instances; each source review counts once.
 * Damaged files are preserved and reported, never overwritten as a new empty entry.
 */
package com.flux.englishtutor.review

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MistakeListing(val records: List<SavedMistake>, val warning: String? = null)

class MistakeStore internal constructor(private val dir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "mistakes"))

    /**
     * WHAT: Adds an accepted correction saved automatically from a completed session review.
     * HOW: Retains the first saved wording and unions source review identities. A duplicate
     * source is a read-only success, including retries after an interrupted successful write.
     */
    suspend fun save(review: SessionReview, correction: ReviewCorrection): SavedMistake = lock.withLock {
        require(review.id.isNotBlank() && correction in review.result.corrections && correction.supportedBy(review.source))
        withContext(Dispatchers.IO) {
            val id = mistakeId(correction.original, correction.corrected)
            val file = File(dir, "$id.json")
            val existing = if (file.exists()) read(file) else null
            if (existing != null && review.id in existing.sourceReviewIds) return@withContext existing
            val record = existing?.copy(sourceReviewIds = existing.sourceReviewIds + review.id)
                ?: SavedMistake(correction.original, correction.corrected, listOf(review.id))
            dir.mkdirs()
            val tmp = File(dir, "$id.json.tmp")
            tmp.writeText(MistakeJson.encode(record))
            if (!tmp.renameTo(file)) throw IOException("Could not save the mistake.")
            record
        }
    }

    suspend fun all(): MistakeListing = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!dir.exists()) return@withContext MistakeListing(emptyList())
            val files = dir.listFiles { file -> file.name.endsWith(".json") }
                ?: throw IOException("Could not read the mistakes directory.")
            val records = mutableListOf<SavedMistake>()
            val unreadable = mutableListOf<String>()
            for (file in files.sortedBy { it.name }) {
                try { records += read(file) } catch (e: IOException) { unreadable += file.name }
            }
            MistakeListing(
                records.sortedWith(compareByDescending<SavedMistake> { it.recurrence }.thenBy { it.id }),
                unreadable.takeIf { it.isNotEmpty() }?.joinToString(
                    prefix = "Some saved mistakes could not be read: ",
                    postfix = ". Their files were kept. Try again.",
                ),
            )
        }
    }

    /** WHAT: Deletes only this saved pair. HOW: Source review and lesson stores are never touched. */
    suspend fun delete(id: String): Unit = lock.withLock {
        require(id.matches(Regex("[a-f0-9]{64}"))) { "Invalid mistake identity" }
        withContext(Dispatchers.IO) {
            val file = File(dir, "$id.json")
            if (file.exists() && !file.delete()) throw IOException("Could not delete the saved mistake.")
        }
    }

    private fun read(file: File): SavedMistake = try {
        MistakeJson.decode(file.readText()).also { require(file.name == "${it.id}.json") }
    } catch (e: IllegalArgumentException) {
        throw IOException("Invalid saved mistake: ${file.name}", e)
    } catch (e: NoSuchElementException) {
        throw IOException("Incomplete saved mistake: ${file.name}", e)
    }

    private companion object { val lock = Mutex() }
}
