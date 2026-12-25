package com.oiuy.tetromino.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.io.InputStream
import kotlin.math.abs

/**
 * Crashes the app can't see as they happen, looked up from Android's own record at the next
 * start (Android 11 and up): native crashes, freezes, and being closed for want of memory.
 */
@RequiresApi(Build.VERSION_CODES.R)
internal object PastExits {
    /** A crash report this close to an exit is about that same crash. */
    private const val SAME_CRASH_MS = 15_000L
    private const val MAX_READ = 512 * 1024

    /** Save a report for each crash since the last look that has none yet. */
    fun collect(context: Context, store: CrashStore, version: String) {
        val seen = store.mark(CrashStore.EXITS)
        val now = System.currentTimeMillis()
        // The first look only sets the mark: earlier exits belong to versions without reports.
        if (seen == 0L || seen > now) {
            store.setMark(CrashStore.EXITS, now)
            return
        }
        val manager = context.getSystemService(ActivityManager::class.java) ?: return
        val exits = manager.getHistoricalProcessExitReasons(null, 0, CrashStore.KEEP).filter { it.timestamp > seen }
        val newest = exits.maxOfOrNull { it.timestamp } ?: return
        store.setMark(CrashStore.EXITS, newest)
        val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        for (exit in exits.sortedBy { it.timestamp }) {
            val kind = kindOf(exit.reason, exit.status, exit.importance, ActivityManager.isLowMemoryKillReportSupported()) ?: continue
            if (exit.reason == ApplicationExitInfo.REASON_CRASH && store.list().any { abs(it.time - exit.timestamp) < SAME_CRASH_MS }) continue
            val note = exit.processStateSummary?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() } ?: "unknown"
            val text = CrashReporter.report(
                time = exit.timestamp,
                kind = kind,
                // Android's own wording is long and technical, so it goes further down.
                error = kind,
                playing = note,
                version = if (updated > exit.timestamp) "an earlier build than $version" else version,
                extra = listOfNotNull(
                    exit.pss.takeIf { it > 0 }?.let { "Memory: ${it / 1024} MB" },
                    exit.description?.takeIf { it.isNotBlank() }?.let { "Android's note: $it" },
                ).joinToString("\n"),
                details = CrashReporter.shorten(detailsOf(exit)),
            )
            store.save(exit.timestamp, text)
        }
    }

    /** What to call an exit, or null when it was not a crash (closed by the player, an update, in the background). */
    fun kindOf(reason: Int, status: Int, importance: Int, reportsLowMemory: Boolean): String? {
        val onScreen = importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        return when (reason) {
            ApplicationExitInfo.REASON_CRASH -> "Crashed"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Crashed in system code"
            ApplicationExitInfo.REASON_ANR -> "Stopped responding"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "Could not start"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Closed by Android for using too much"
            // Closing apps in the background to free memory is normal; closing the one on screen is not.
            ApplicationExitInfo.REASON_LOW_MEMORY -> if (onScreen) "Closed by Android, out of memory" else null
            ApplicationExitInfo.REASON_SIGNALED ->
                if (onScreen && !reportsLowMemory && status == OsConstants.SIGKILL) "Closed by Android, probably out of memory" else null
            else -> null
        }
    }

    private fun detailsOf(exit: ApplicationExitInfo): String {
        val bytes = try {
            exit.traceInputStream?.use { it.readUpTo(MAX_READ) }
        } catch (_: Exception) {
            null
        } ?: return "Android kept no trace for this one."
        return if (exit.reason == ApplicationExitInfo.REASON_ANR) mainThread(bytes.toString(Charsets.UTF_8)) else readable(bytes)
    }

    /** The main thread's part of a freeze trace, which says what the game was busy with. */
    fun mainThread(trace: String): String {
        val start = trace.indexOf("\"main\" ")
        if (start < 0) return trace
        val end = trace.indexOf("\n\n", start)
        return if (end < 0) trace.substring(start) else trace.substring(start, end)
    }

    /** The readable words in a native crash record, which is not plain text: function and library names. */
    fun readable(bytes: ByteArray): String {
        val out = StringBuilder()
        val run = StringBuilder()
        fun flush() {
            if (run.length >= 6) out.append(run).append('\n')
            run.setLength(0)
        }
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 0x20..0x7E) run.append(c.toChar()) else flush()
        }
        flush()
        return out.toString()
    }

    private fun InputStream.readUpTo(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
