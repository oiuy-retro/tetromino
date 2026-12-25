package com.oiuy.tetromino.ui

import com.oiuy.tetromino.ui.background.BackgroundThemes
import org.junit.Assert.*
import org.junit.Test

class TileStyleTest {
    @Test fun everyLevelGetsTheNextStyleAndTheyRepeat() {
        val n = TileStyle.entries.size
        assertEquals(TileStyle.PHOSPHOR, TileStyle.forLevel(1))
        for (level in 1 until n) assertNotEquals(TileStyle.forLevel(level), TileStyle.forLevel(level + 1))
        assertEquals(n, (1..n).map { TileStyle.forLevel(it) }.toSet().size)
        assertEquals(TileStyle.forLevel(1), TileStyle.forLevel(1 + n))
        assertEquals(TileStyle.forLevel(3), TileStyle.forLevel(3 + 2 * n))
    }

    @Test fun backgroundThemesChangeWithTheTiles() {
        assertEquals(TileStyle.entries.size, BackgroundThemes.all.size)
        for (level in 1..TileStyle.entries.size) {
            assertNotEquals(BackgroundThemes.forLevel(level), BackgroundThemes.forLevel(level + 1))
        }
    }

    @Test fun thereAreManyStylesThatEndOnTheModernLook() {
        assertTrue(TileStyle.entries.size >= 12)
        assertEquals(TileStyle.MODERN, TileStyle.entries.last())
        assertEquals(TileStyle.entries.size, TileStyle.entries.map { it.label }.toSet().size)
    }

    @Test fun solidStylesIncludingVoxelCanBePickedAsAStartingLevel() {
        // The settings let you start on levels 1 to 15.
        val reachable = (1..15).map { TileStyle.forLevel(it) }.toSet()
        for (st in listOf(TileStyle.VOXEL, TileStyle.TOY_BRICK, TileStyle.CONSOLE_89, TileStyle.POCKET)) {
            assertTrue("$st", st in reachable)
        }
        assertEquals(35, TileStyle.entries.size)
    }

    @Test fun labelsUseNoGameOrCompanyNames() {
        val banned = listOf("minecraft", "mojang", "tetris", "nintendo", "nes", "game boy", "gameboy", "sega", "atari", "tengen", "lego", "tgm", "ds ", "bejeweled", "smw", "mario")
        for (st in TileStyle.entries) {
            val words = st.label.lowercase()
            for (b in banned) assertFalse("${st.label} mentions $b", Regex("\\b" + Regex.escape(b.trim()) + "\\b").containsMatchIn(words))
        }
    }
}
