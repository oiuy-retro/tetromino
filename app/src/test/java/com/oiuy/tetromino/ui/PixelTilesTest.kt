package com.oiuy.tetromino.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.oiuy.tetromino.game.PieceType
import org.junit.Assert.*
import org.junit.Test

class PixelTilesTest {
    private val slots = PieceType.PLAYABLE.map { pieceSlot(Color(it.argb)) }

    /** Average colour of the opaque pixels, for telling pieces apart. */
    private fun mean(px: IntArray): Triple<Double, Double, Double> {
        val o = px.filter { (it ushr 24) > 0x80 }
        return Triple(o.map { it shr 16 and 0xFF }.average(), o.map { it shr 8 and 0xFF }.average(), o.map { it and 0xFF }.average())
    }

    private fun assertAllDifferent(name: String, make: (Int) -> IntArray) {
        val textures = slots.map { make(it).toList() }
        assertEquals("$name: every piece looks different", slots.size, textures.toSet().size)
    }

    @Test fun piecesMapToSevenSlots() {
        assertEquals((0..6).toSet(), slots.toSet())
        assertEquals(-1, pieceSlot(Color(0xFF6A6A74)))
    }

    @Test fun everyTexturedStyleKeepsThePiecesApart() {
        assertAllDifferent("terminal") { TerminalTiles.pixels(it) }
        assertAllDifferent("pocket") { PocketTiles.pixels(it) }
        assertAllDifferent("circuit") { CircuitTiles.pixels(it) }
        assertAllDifferent("knit") { KnitTiles.pixels(it) }
        assertAllDifferent("wood") { WoodTiles.pixels(it) }
        for (level in 1..10) assertAllDifferent("console level $level") { ConsoleTiles.pixels(it, level) }
    }

    @Test fun colourTexturesStayCloseToEachPiecesHue() {
        // Wood, knit and circuit tint toward the piece colour, so the red piece is reddest and so on.
        for (make in listOf<(Int) -> IntArray>({ WoodTiles.pixels(it) }, { KnitTiles.pixels(it) }, { CircuitTiles.pixels(it) })) {
            val red = mean(make(0)); val blue = mean(make(5)); val green = mean(make(3))
            assertTrue(red.first > red.third + 20)
            assertTrue(blue.third > blue.first + 20)
            assertTrue(green.second > green.first + 20)
        }
    }

    @Test fun consolePaletteChangesEveryLevelAndRepeatsAfterTen() {
        for (slot in 0..6) {
            assertFalse(ConsoleTiles.pixels(slot, 1).contentEquals(ConsoleTiles.pixels(slot, 2)))
            assertArrayEquals(ConsoleTiles.pixels(slot, 3), ConsoleTiles.pixels(slot, 13))
        }
        assertEquals(10, ConsoleTiles.Palettes.size)
    }

    @Test fun consoleUsesThreePatternsWithAGapBetweenTiles() {
        val patterns = (0..6).map { ConsoleTiles.look(it, 1).first }.toSet()
        assertEquals(ConsoleTiles.Pattern.entries.toSet(), patterns)
        val px = ConsoleTiles.pixels(4, 1)
        assertTrue((0 until 8).all { px[7 * 8 + it] == 0 && px[it * 8 + 7] == 0 })
    }

    @Test fun pocketUsesOnlyFourGreens() {
        val shades = PocketTiles.Shades.toSet() + 0
        for (slot in -1..6) assertTrue(PocketTiles.pixels(slot).all { it in shades })
    }

    @Test fun whitenessFollowsTheFlashAndGlow() {
        val s = Color(PieceType.S.argb)
        assertEquals(0f, whiteness(s), 0.01f)
        val half = whiteness(lerp(s, Color.White, 0.5f))
        assertTrue(half in 0.3f..0.8f)
        assertTrue(whiteness(lerp(s, Color.White, 0.8f)) > half)
        assertTrue(whiteness(lerp(s, Color.White, 0.2f)) < half)
        assertEquals(0f, whiteness(Color(0xFF6A6A74)), 0.001f)
        assertEquals(3, pieceSlot(lerp(s, Color.White, 0.5f)))
    }
}
