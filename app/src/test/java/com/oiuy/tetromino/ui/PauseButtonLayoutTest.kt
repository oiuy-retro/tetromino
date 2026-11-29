package com.oiuy.tetromino.ui

import org.junit.Assert.*
import org.junit.Test

class PauseButtonLayoutTest {
    private val widths = listOf(240f, 320f, 480f, 720f, 1080f, 1440f, 1768f, 2400f)

    @Test fun pauseButtonFitsInsideTheScoreRowAtEverySize() {
        for (w in widths) {
            val typo = GameLayoutMath.typography(w)
            assertTrue("w=$w button ${typo.pauseButtonPx} row ${typo.scoreRowHeightPx}", typo.pauseButtonPx <= typo.scoreRowHeightPx)
            assertTrue(typo.pauseButtonPx > 0f)
        }
    }

    @Test fun pauseButtonLeavesRoomForTheStats() {
        for (w in widths) {
            val typo = GameLayoutMath.typography(w)
            val pad = 6f * 2 + 6f // row padding + gap, generous dp-as-px lower bound
            assertTrue("w=$w button=${typo.pauseButtonPx}", typo.pauseButtonPx + pad < w * 0.2f + pad)
            assertTrue("w=$w button must not exceed 20% of width", typo.pauseButtonPx <= w * 0.2f)
        }
    }
}
