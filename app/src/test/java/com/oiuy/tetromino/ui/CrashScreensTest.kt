package com.oiuy.tetromino.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.oiuy.tetromino.EmptyComposeActivity
import com.oiuy.tetromino.crash.CrashReport
import com.oiuy.tetromino.crash.CrashReporter
import com.oiuy.tetromino.crash.CrashStore
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.clearBoard
import com.oiuy.tetromino.game.fillRow
import com.oiuy.tetromino.game.verticalI
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashScreensTest {
    @get:Rule val compose = createAndroidComposeRule<EmptyComposeActivity>()
    @get:Rule val temp = TemporaryFolder()

    private fun saved(): CrashReport {
        val store = CrashStore(temp.root)
        store.save(1000, CrashReporter.report(1000, "Crashed", "BadThing: index=-1", "Marathon, level 3", "0.4.2 (build 41)", "", "at the.trace"))
        return store.list().single()
    }

    @Test fun withNoCrashTheGameStartsAtOnce() {
        compose.setContent { CrashGate(find = { null }) { Text("the game") } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("the game").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tetromino crashed last time").assertDoesNotExist()
    }

    @Test fun afterACrashTheReportCanBeReadAndCopiedBeforeTheGameStarts() {
        val r = saved()
        compose.setContent { CrashGate(find = { r }) { Text("the game") } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Tetromino crashed last time").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("the game").assertDoesNotExist()
        compose.onNodeWithText("BadThing: index=-1").assertExists()
        compose.onNodeWithText("See the report").performClick()
        compose.onNodeWithText("at the.trace", substring = true).assertExists()
        compose.onNodeWithText("Copy").performClick()
        compose.onNodeWithText("Copied").assertExists()
        val clip = compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(r.text(), clip.primaryClip!!.getItemAt(0).text.toString())
        compose.onNodeWithText("Continue to the game").performScrollTo().performClick()
        compose.onNodeWithText("the game").assertExists()
    }

    @Test fun theNotesSayWhatWasGoingOn() {
        val g = Game(3, Random(3), surgeEnabled = true)
        g.clearBoard()
        for (y in 0 until 2) g.fillRow(y, 0)
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        g.debugSetCurrent(verticalI(0))
        g.hardDrop()
        g.tick(0.1)
        val notes = playNotes("Marathon", g, TileStyleOrder.fixed(TileStyle.DICE))
        assertTrue(notes, notes.startsWith("Marathon, level 3, Lucky dice blocks, during a surge"))
        assertTrue(notes, "packing 2" in notes)
    }
}
