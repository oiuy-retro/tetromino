package com.oiuy.tetromino.crash

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Saves why the game crashed, on the phone only: nothing is sent anywhere, and the reports are
 * kept out of Android's backups. An error the app can see is written down as it happens; one it
 * can't (a native crash, a freeze, running out of memory) is looked up at the next start, see
 * [PastExits]. The player reads them in the game: once at the next start, and in
 * Options > Crash reports.
 */
object CrashReporter {
    private const val TAG = "CrashReporter"
    /** Longest stack trace kept: the start, and the end, where the first cause is. */
    private const val MAX_TRACE = 48_000
    /** Android keeps at most this much of the note from [remember]. */
    private const val MAX_NOTE_BYTES = 128

    private var store: CrashStore? = null
    private var app: Context? = null
    private var version = "unknown"
    private var startedAt = 0L
    private var handling = false
    private var installed = false
    /** Given back when a crash is handled, so that there is room to write after running out of memory. */
    private var spare: ByteArray? = null

    /** What the player is doing, asked for only when a crash is written down. */
    @Volatile
    var playing: (() -> String)? = null

    /** The screen that is open, for crashes outside a game. */
    @Volatile
    var screen: String = "Starting up"

    /** Call first thing in the app's life. */
    fun install(context: Context) {
        try {
            app = context
            store = CrashStore(File(context.noBackupFilesDir, "crashes"))
            startedAt = SystemClock.elapsedRealtime()
            spare = ByteArray(256 * 1024)
            version = versionOf(context)
        } catch (e: Throwable) {
            Log.w(TAG, "Crash reports are off", e)
        }
        if (installed) return
        installed = true
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(thread, error)
            // Android's own handler closes the app as usual.
            if (system != null) system.uncaughtException(thread, error)
            else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    /** Write down [error]. Never throws, and a second crash while writing is left alone. */
    internal fun write(thread: Thread, error: Throwable) {
        synchronized(this) {
            if (handling) return
            handling = true
        }
        spare = null
        try {
            val now = System.currentTimeMillis()
            val kind = if (error is OutOfMemoryError) "Ran out of memory" else "Crashed"
            val trace = shorten(error.stackTraceToString())
            store?.save(now, report(now, kind, rootOf(error).toString().lineSequence().first(), describe(), version, "Thread: ${thread.name}\n${memory()}", trace))
        } catch (e: Throwable) {
            try { Log.e(TAG, "Could not save the crash report", e) } catch (_: Throwable) {}
        } finally {
            handling = false
        }
    }

    /** Every saved report, newest first. */
    fun reports(): List<CrashReport> = store?.list().orEmpty()

    /** A crash since the last start that the player has not been told about yet. Reads files: call off the main thread. */
    fun takeUnseen(): CrashReport? {
        val s = store ?: return null
        val context = app ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                PastExits.collect(context, s, version)
            } catch (e: Exception) {
                Log.w(TAG, "Could not look up earlier exits", e)
            }
        }
        return s.takeUnseen()
    }

    /**
     * Leave Android a short [note] of what is going on (mode, level, block style), which it hands
     * back at the next start if the app ends in a way it can't see. Call on changes, not every frame.
     */
    fun remember(note: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            var bytes = note.toByteArray()
            if (bytes.size > MAX_NOTE_BYTES) bytes = bytes.copyOf(MAX_NOTE_BYTES)
            app?.getSystemService(ActivityManager::class.java)?.setProcessStateSummary(bytes)
        } catch (e: Exception) {
            Log.w(TAG, "Could not leave a note", e)
        }
    }

    private fun describe(): String = try {
        playing?.invoke() ?: screen
    } catch (_: Throwable) {
        screen
    }

    private fun rootOf(error: Throwable): Throwable {
        var e = error
        var guard = 20
        while (guard-- > 0) e = e.cause ?: return e
        return e
    }

    private fun memory(): String {
        val rt = Runtime.getRuntime()
        val open = (SystemClock.elapsedRealtime() - startedAt) / 1000
        return "App open for: $open s\nMemory: ${(rt.totalMemory() - rt.freeMemory()) shr 20} of ${rt.maxMemory() shr 20} MB, " +
            "native ${android.os.Debug.getNativeHeapAllocatedSize() shr 20} MB"
    }

    /** The report's text. The first lines are read back by [CrashStore.list]. */
    internal fun report(
        time: Long, kind: String, error: String, playing: String, version: String, extra: String, details: String,
    ): String = buildString {
        appendLine("Tetromino crash report")
        appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(time))}")
        appendLine("Version: $version")
        appendLine("${CrashStore.KIND}: $kind")
        appendLine("${CrashStore.ERROR}: $error")
        appendLine("${CrashStore.PLAYING}: $playing")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}")
        if (extra.isNotBlank()) appendLine(extra)
        appendLine()
        append(details)
    }

    /** At most [max] characters of [trace], cut out of the middle. */
    internal fun shorten(trace: String, max: Int = MAX_TRACE): String {
        if (trace.length <= max) return trace
        val head = max * 2 / 3
        return trace.take(head) + "\n... (${trace.length - max} characters left out) ...\n" + trace.takeLast(max - head)
    }

    private fun versionOf(context: Context): String {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return "${info.versionName} (build $code)"
    }
}
