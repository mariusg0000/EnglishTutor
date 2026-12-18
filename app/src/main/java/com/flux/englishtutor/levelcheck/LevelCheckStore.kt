/*
 * WHAT: Reads and writes private level-check history, one JSON file per evaluated check.
 * HOW: Writes keep the existing temporary-file/rename boundary. Reads sort by the stored
 * evaluation time and preserve/report damaged files separately from usable records.
 * All file IO runs on the IO dispatcher; browsing performs no writes.
 */
package com.flux.englishtutor.levelcheck

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LevelCheckListing(val records: List<LevelCheckRecord>, val warning: String? = null)

class LevelCheckStore internal constructor(private val dir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "level_checks"))

    /**
     * WHAT: Lists valid checks newest first, reporting unreadable records without altering them.
     * HOW: A missing directory means no checks yet; directory failures throw IOException so the
     * screen can distinguish a failed read from an empty history and offer Retry.
     */
    suspend fun all(): LevelCheckListing = withContext(Dispatchers.IO) {
        if (!dir.exists()) return@withContext LevelCheckListing(emptyList())
        val files = dir.listFiles { file -> file.name.endsWith(".json") }
            ?: throw IOException("Could not read the level history directory.")
        val records = mutableListOf<LevelCheckRecord>()
        val unreadable = mutableListOf<String>()
        for (file in files.sortedBy { it.name }) {
            try {
                records += readRecord(file)
            } catch (e: IOException) {
                unreadable += file.name
            }
        }
        val warning = unreadable.takeIf { it.isNotEmpty() }?.joinToString(
            prefix = "Some level checks could not be read: ",
            postfix = ". Their files were kept. Try again.",
        )
        LevelCheckListing(records.sortedByDescending { it.time }, warning)
    }

    /** Throws IOException when the record cannot be written. */
    suspend fun save(record: LevelCheckRecord): Unit = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val tmp = File(dir, "${record.time}.json.tmp")
        tmp.writeText(LevelCheckJson.encode(record))
        if (!tmp.renameTo(File(dir, "${record.time}.json"))) throw IOException("Could not save the level check.")
    }

    private fun readRecord(file: File): LevelCheckRecord = try {
        LevelCheckJson.decode(file.readText())
    } catch (e: IllegalArgumentException) {
        throw IOException("Invalid level check: ${file.name}", e)
    } catch (e: NoSuchElementException) {
        throw IOException("Incomplete level check: ${file.name}", e)
    }
}
