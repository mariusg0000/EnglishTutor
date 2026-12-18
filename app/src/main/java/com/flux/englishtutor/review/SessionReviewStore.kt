/*
 * WHAT: Stores independent session reviews and lists a lesson's saved reviews newest first.
 * HOW: Private JSON under session_reviews/ uses temporary-file/rename writes and shared ordered
 * IO. Browsing never modifies files; damaged records are preserved and reported, not repaired.
 */
package com.flux.englishtutor.review

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ReviewListing(val records: List<SessionReview>, val warning: String? = null)

class SessionReviewStore internal constructor(private val dir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "session_reviews"))

    suspend fun save(record: SessionReview): Unit = lock.withLock {
        withContext(Dispatchers.IO) {
            require(record.id.matches(Regex("[A-Za-z0-9-]+"))) { "Invalid review id" }
            dir.mkdirs()
            val tmp = File(dir, "${record.id}.json.tmp")
            tmp.writeText(ReviewJson.encode(record))
            if (!tmp.renameTo(File(dir, "${record.id}.json"))) throw IOException("Could not save the session review.")
        }
    }

    suspend fun all(lessonId: String): ReviewListing = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!dir.exists()) return@withContext ReviewListing(emptyList())
            val files = dir.listFiles { file -> file.name.endsWith(".json") }
                ?: throw IOException("Could not read the session reviews directory.")
            val records = mutableListOf<SessionReview>()
            val unreadable = mutableListOf<String>()
            for (file in files.sortedBy { it.name }) {
                try {
                    val record = read(file)
                    if (record.source.lessonId == lessonId) records += record
                } catch (e: IOException) {
                    unreadable += file.name
                }
            }
            ReviewListing(
                records.sortedByDescending { it.time },
                unreadable.takeIf { it.isNotEmpty() }?.joinToString(
                    prefix = "Some session reviews could not be read: ",
                    postfix = ". Their files were kept. Try again.",
                ),
            )
        }
    }

    private fun read(file: File): SessionReview = try {
        ReviewJson.decode(file.readText())
    } catch (e: IllegalArgumentException) {
        throw IOException("Invalid session review: ${file.name}", e)
    } catch (e: NoSuchElementException) {
        throw IOException("Incomplete session review: ${file.name}", e)
    }

    private companion object { val lock = Mutex() }
}
