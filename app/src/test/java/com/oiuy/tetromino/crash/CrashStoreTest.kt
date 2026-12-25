package com.oiuy.tetromino.crash

import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var store: CrashStore
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        store = CrashStore(File(temp.root, "crashes"))
        CrashReporter.playing = null
        CrashReporter.screen = "start screen"
    }

    private fun text(time: Long, error: String = "Oops") =
        CrashReporter.report(time, "Crashed", error, "Marathon, level 3", "0.4.2 (build 41)", "", "the trace")

    @Test fun reportsAreKeptNewestFirstAndOldOnesGo() {
        for (t in 1L..14L) assertTrue(store.save(t, text(t, "Error $t")))
        val all = store.list()
        assertEquals((14L downTo 5L).toList(), all.map { it.time })
        assertEquals("Error 14", all[0].error)
        assertEquals("Crashed", all[0].kind)
        assertEquals("Marathon, level 3", all[0].playing)
        assertTrue(all[0].text().endsWith("the trace"))
    }

    @Test fun thePlayerIsToldOncePerCrash() {
        assertNull(store.takeUnseen())
        store.save(5, text(5))
        assertEquals(5L, store.takeUnseen()?.time)
        assertNull("told at once, so it can't come back start after start", store.takeUnseen())
        store.save(9, text(9))
        assertEquals(9L, store.takeUnseen()?.time)
    }

    @Test fun aBrokenFolderNeverThrows() {
        val notAFolder = temp.newFile("file")
        val broken = CrashStore(notAFolder)
        assertFalse(broken.save(1, "x"))
        assertTrue(broken.list().isEmpty())
        assertNull(broken.takeUnseen())
        broken.setMark(CrashStore.TOLD, 3)
        assertEquals(0L, broken.mark(CrashStore.TOLD))
    }

    @Test fun anErrorIsWrittenDownWithWhatWasGoingOn() {
        val before = System.currentTimeMillis()
        CrashReporter.install(context)
        CrashReporter.playing = { "Classic, level 7, Lucky dice blocks" }
        CrashReporter.write(Thread.currentThread(), IllegalStateException("outer", ArrayIndexOutOfBoundsException("length=40; index=-1")))
        val r = CrashReporter.reports().first()
        assertTrue(r.time >= before)
        assertEquals("java.lang.ArrayIndexOutOfBoundsException: length=40; index=-1", r.error)
        assertEquals("Classic, level 7, Lucky dice blocks", r.playing)
        val text = r.text()
        for (part in listOf("Version: ", "Android: ", "Phone: ", "IllegalStateException: outer", "Caused by: ", "CrashStoreTest")) {
            assertTrue("$part in\n$text", part in text)
        }
        assertTrue("kept out of backups", r.file.path.startsWith(context.noBackupFilesDir.path))
    }

    @Test fun aFaultInTheNotesDoesNotLoseTheReport() {
        CrashReporter.install(context)
        CrashReporter.playing = { error("the notes are broken too") }
        CrashReporter.write(Thread.currentThread(), OutOfMemoryError("big"))
        val r = CrashReporter.reports().first()
        assertEquals("Ran out of memory", r.kind)
        assertEquals("start screen", r.playing)
    }

    @Test fun longTracesKeepBothEnds() {
        val s = CrashReporter.shorten("START" + "x".repeat(10_000) + "END", 300)
        assertTrue(s.startsWith("START") && s.endsWith("END"))
        assertTrue(s.length < 400)
    }

    private fun exit(time: Long, reason: Int, importance: Int = RunningAppProcessInfo.IMPORTANCE_FOREGROUND, note: String = "Marathon, level 2") {
        val info = ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
            .setReason(reason).setTimestamp(time).setImportance(importance).setDescription("from Android")
            .setProcessStateSummary(note.toByteArray()).build()
        shadowOf(context.getSystemService(android.app.ActivityManager::class.java)).addApplicationExitInfo(info)
    }

    @Test fun crashesTheAppCannotSeeAreLookedUp() {
        val now = System.currentTimeMillis()
        exit(now - 90_000, ApplicationExitInfo.REASON_CRASH_NATIVE)
        PastExits.collect(context, store, "v")
        assertTrue("the first look only sets the mark", store.list().isEmpty())

        store.setMark(CrashStore.EXITS, now - 80_000)
        store.save(now - 60_000, text(now - 60_000))
        exit(now - 59_000, ApplicationExitInfo.REASON_CRASH) // the same crash as the saved one
        exit(now - 40_000, ApplicationExitInfo.REASON_CRASH_NATIVE)
        exit(now - 30_000, ApplicationExitInfo.REASON_USER_REQUESTED)
        exit(now - 20_000, ApplicationExitInfo.REASON_ANR)
        exit(now - 10_000, ApplicationExitInfo.REASON_LOW_MEMORY, RunningAppProcessInfo.IMPORTANCE_CACHED)
        PastExits.collect(context, store, "v")
        assertEquals(listOf("Stopped responding", "Crashed in system code", "Crashed"), store.list().map { it.kind })
        assertEquals("Marathon, level 2", store.list()[0].playing)
        assertEquals("Stopped responding", store.list()[0].error)
        assertTrue("Android's note: from Android" in store.list()[0].text())
        PastExits.collect(context, store, "v")
        assertEquals("looked at once", 3, store.list().size)
    }

    @Test fun onlyRealCrashesCount() {
        val fg = RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        assertNotNull(PastExits.kindOf(ApplicationExitInfo.REASON_LOW_MEMORY, 0, fg, true))
        assertNull(PastExits.kindOf(ApplicationExitInfo.REASON_LOW_MEMORY, 0, RunningAppProcessInfo.IMPORTANCE_CACHED, true))
        assertNotNull(PastExits.kindOf(ApplicationExitInfo.REASON_SIGNALED, 9, fg, false))
        assertNull(PastExits.kindOf(ApplicationExitInfo.REASON_SIGNALED, 9, fg, true))
        for (r in listOf(ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED, ApplicationExitInfo.REASON_EXIT_SELF, ApplicationExitInfo.REASON_OTHER)) {
            assertNull(PastExits.kindOf(r, 0, fg, true))
        }
    }

    @Test fun tracesAreCutToTheUsefulPart() {
        assertEquals("\"main\" prio=5\n  at a.b", PastExits.mainThread("header\n\n\"main\" prio=5\n  at a.b\n\n\"other\" prio=5"))
        assertEquals("libhwui.so\nSkCanvas::draw\n", PastExits.readable(byteArrayOf(1, 2) + "libhwui.so".toByteArray() + byteArrayOf(0, 65, 0) + "SkCanvas::draw".toByteArray()))
    }
}
