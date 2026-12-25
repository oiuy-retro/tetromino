package com.oiuy.tetromino.ui

import androidx.compose.ui.graphics.Color
import com.oiuy.tetromino.game.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The surge meter's text and colour, shared by the player's gauge and the CPU's copy beside its
 * board in Versus CPU, so the two always read the same for the same game state.
 */
class SurgeMeterTest {
    private fun surgeGame() = Game(1, Random(3), garbageEnabled = true, garbageRandom = Random(9), surgeEnabled = true)

    @Test fun chargingShowsThePercentageInGreyUntilAQuarter() {
        val g = surgeGame()
        assertEquals("0%", surgeLabel(g))
        g.debugSetSurgeCharge(0.2)
        assertEquals("20%", surgeLabel(g))
        assertEquals(Color(0xFF8A8A98), surgeTint(g))
    }

    @Test fun readyTurnsGoldAndFullSaysGo() {
        val g = surgeGame()
        g.debugSetSurgeCharge(0.5)
        assertEquals("50%", surgeLabel(g))
        assertEquals(SurgeGold, surgeTint(g))
        g.debugSetSurgeCharge(1.0)
        assertEquals("GO", surgeLabel(g))
        assertEquals(SurgeGold, surgeTint(g))
    }

    @Test fun aRunningSurgeShowsSecondsLeftInCyan() {
        val g = surgeGame()
        g.debugSetSurgeCharge(1.0)
        assertTrue(g.activateSurge())
        assertEquals("${Game.SURGE_FULL_SECONDS.toInt()}s", surgeLabel(g))
        assertEquals(SurgeGlow, surgeTint(g))
    }
}
