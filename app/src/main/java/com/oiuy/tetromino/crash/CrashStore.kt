package com.oiuy.tetromino.crash

import java.io.File

/** One saved crash report. [kind], [error] and [playing] are read back from the report's own lines. */
data class CrashReport(val time: Long, val kind: String, val error: String, val playing: String, val file: File) {
    fun text(): String = try {
        file.readText()
    } catch (_: Exception) {
        "This report could not be read."
    }
}

/**
 * Crash reports as plain text files in [dir], one per crash, newest [KEEP] kept. Nothing here
 * throws: a full or broken disk must never turn into a crash of its own.
 */
class CrashStore(private val dir: File) {
    /** Save [text] as the report of a crash at [time] (epoch milliseconds). */
    fun save(time: Long, text: String): Boolean = try {
        dir.mkdirs()
        // Written beside its final name first, so a report is either whole or not there.
        val tmp = File(dir, "$time.tmp")
        tmp.writeText(text)
        val saved = tmp.renameTo(File(dir, "$PREFIX$time$SUFFIX"))
        for (old in files().drop(KEEP)) old.delete()
        saved
    } catch (_: Throwable) {
        false
    }

    /** Every saved report, newest first. */
    fun list(): List<CrashReport> = files().map { f ->
        val lines = try {
            f.useLines { it.take(HEADER_LINES).toList() }
        } catch (_: Exception) {
            emptyList()
        }
        fun value(name: String) = lines.firstOrNull { it.startsWith("$name: ") }?.substringAfter(": ").orEmpty()
        CrashReport(timeOf(f), value(KIND), value(ERROR), value(PLAYING), f)
    }

    /**
     * The newest report the player has not been told about, or null. It is marked as told at
     * once, so even a crash while showing it can't make the next start show it again.
     */
    fun takeUnseen(): CrashReport? {
        val newest = list().firstOrNull() ?: return null
        if (newest.time <= mark(TOLD)) return null
        setMark(TOLD, newest.time)
        return newest
    }

    /** A remembered time, or 0 when it was never set. */
    fun mark(name: String): Long = try {
        File(dir, name).takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
        0L
    }

    fun setMark(name: String, time: Long) {
        try {
            dir.mkdirs()
            File(dir, name).writeText(time.toString())
        } catch (_: Exception) {
        }
    }

    private fun files(): List<File> = dir.listFiles().orEmpty()
        .filter { it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) && timeOf(it) > 0 }
        .sortedByDescending { timeOf(it) }

    private fun timeOf(f: File): Long = f.name.removePrefix(PREFIX).removeSuffix(SUFFIX).toLongOrNull() ?: 0L

    companion object {
        const val KEEP = 10
        const val KIND = "What happened"
        const val ERROR = "Error"
        const val PLAYING = "Playing"
        /** Mark: the newest crash the player has been told about. */
        const val TOLD = "told"
        /** Mark: the newest app exit already looked at (see [PastExits]). */
        const val EXITS = "exits"
        private const val PREFIX = "crash-"
        private const val SUFFIX = ".txt"
        private const val HEADER_LINES = 12
    }
}
