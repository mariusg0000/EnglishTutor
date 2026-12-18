/*
 * WHAT: Loads the lesson catalog and private per-lesson JSON, and saves or deletes progress.
 * HOW: All instances share one process-wide ordering boundary, including reads, so pending
 * turn saves precede a later Home action. Damaged saved files are reported and preserved,
 * never replaced by catalog defaults. Writes use a temporary file and rename.
 */
package com.flux.englishtutor.lesson

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LessonListing(val lessons: List<Lesson>, val warning: String? = null)

class LessonStore internal constructor(
    private val dir: File,
    private val readCatalog: () -> List<Lesson>,
) {
    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, "lessons"),
        {
            LessonJson.decodeCatalog(
                context.applicationContext.assets.open(CATALOG).bufferedReader().use { it.readText() },
            )
        },
    )

    /** Returns usable lessons and any preserved unreadable files; catalog/directory failures throw IOException. */
    suspend fun all(level: String): LessonListing = writeLock.withLock {
        withContext(Dispatchers.IO) {
            val entries = catalog()
            val files = if (dir.exists()) {
                dir.listFiles { file -> file.name.endsWith(".json") }
                    ?: throw IOException("Could not read the lessons directory.")
            } else {
                emptyArray()
            }
            val saved = mutableListOf<Lesson>()
            val unreadable = mutableListOf<String>()
            for (file in files.sortedBy { it.name }) {
                try {
                    saved += readLesson(file)
                } catch (e: IOException) {
                    unreadable += file.name
                }
            }
            val blockedIds = unreadable.map { it.removeSuffix(".json") }.toSet()
            val warning = unreadable.takeIf { it.isNotEmpty() }?.joinToString(
                prefix = "Some saved lessons could not be read: ",
                postfix = ". Their files were kept. Try again.",
            )
            LessonListing(LessonJson.merge(entries.filterNot { it.id in blockedIds }, saved, level), warning)
        }
    }

    /** Loads saved progress or an unopened catalog lesson; damaged saved progress is never overwritten. */
    suspend fun load(id: String): Lesson = writeLock.withLock {
        withContext(Dispatchers.IO) {
            val file = fileOf(id)
            if (file.exists()) readLesson(file)
            else catalog().firstOrNull { it.id == id } ?: throw IOException("Lesson not found: $id")
        }
    }

    suspend fun save(lesson: Lesson): Unit = writeLock.withLock {
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val tmp = File(dir, "${lesson.id}.json.tmp")
            tmp.writeText(LessonJson.encode(lesson))
            if (!tmp.renameTo(fileOf(lesson.id))) throw IOException("Could not save the lesson.")
        }
    }

    suspend fun delete(id: String): Unit = writeLock.withLock {
        withContext(Dispatchers.IO) {
            if (!fileOf(id).delete()) throw IOException("Could not delete the lesson.")
        }
    }

    private fun catalog(): List<Lesson> = try {
        readCatalog()
    } catch (e: IllegalArgumentException) {
        throw IOException("The lesson catalog is invalid.", e)
    } catch (e: NoSuchElementException) {
        throw IOException("The lesson catalog is incomplete.", e)
    }

    private fun readLesson(file: File): Lesson = try {
        LessonJson.decode(file.readText())
    } catch (e: IllegalArgumentException) {
        throw IOException("Invalid lesson file: ${file.name}", e)
    } catch (e: NoSuchElementException) {
        throw IOException("Incomplete lesson file: ${file.name}", e)
    }

    private fun fileOf(id: String) = File(dir, "$id.json")

    companion object {
        private const val CATALOG = "lessons.json"
        internal val writeLock = Mutex()
    }
}
