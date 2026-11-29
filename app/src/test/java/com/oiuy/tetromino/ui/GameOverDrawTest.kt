package com.oiuy.tetromino.ui

import com.oiuy.tetromino.game.Game
import org.junit.Assert.*
import org.junit.Test

class GameOverDrawTest {
    private val typo = GameLayoutMath.typography(1080f)
    private val layout = GameLayoutMath.compute(1080f, 2000f, marginPx = 6f)
    private val fieldX = layout.field.x
    private val fieldY = typo.hudHeightPx + layout.field.y
    private val cell = layout.cell
    // Screen taller than the play area, so there is room below the field for blocks to fall off.
    private val canvasH = typo.hudHeightPx + layout.field.bottom + 8f * cell
    private val clip = GameOverDraw.fallClip(fieldX, fieldY, cell, canvasH)

    private fun screenRect(local: LayoutRect) =
        LayoutRect(local.x, typo.hudHeightPx + local.y, local.width, local.height)

    @Test fun clipMatchesThePlayfieldTopAndSidesAndOpensAtTheBottom() {
        assertEquals(fieldX, clip.x, 0.01f)
        assertEquals(fieldY, clip.y, 0.01f)
        assertEquals(Game.WIDTH * cell, clip.width, 0.01f)
        assertEquals(canvasH, clip.bottom, 0.01f)
        assertTrue("bottom is open past the field", clip.bottom > typo.hudHeightPx + layout.field.bottom)
    }

    @Test fun clipDoesNotOverlapTheUpperUi() {
        val hud = LayoutRect(0f, 0f, 1080f, typo.hudHeightPx)
        val next = screenRect(layout.nextCircle)
        val hold = screenRect(layout.holdCircle)
        layout.previews.forEachIndexed { i, r ->
            assertFalse("preview $i", screenRect(r).overlaps(clip))
        }
        assertFalse("score/clear HUD", hud.overlaps(clip))
        assertFalse("next circle", next.overlaps(clip))
        assertFalse("hold circle", hold.overlaps(clip))
        assertFalse("next label", screenRect(layout.nextLabel).overlaps(clip))
        assertFalse("hold label", screenRect(layout.holdLabel).overlaps(clip))
        assertTrue("field top is below the next row", clip.y >= next.bottom - 0.5f)
        assertTrue("field top is below the hold row", clip.y >= hold.bottom - 0.5f)
    }

    @Test fun theTopVisibleRowSitsOnTheFieldTopInsideTheClip() {
        val topRow = GameOverDraw.cellRect(fieldX, fieldY, cell, 4, Game.VISIBLE_HEIGHT - 1f)
        assertEquals(fieldY, topRow.y, 0.01f)
        assertTrue(topRow.isInside(clip))
    }

    @Test fun aHiddenBufferCellSitsOverTheUpperUiAndIsOutsideTheClip() {
        // Row 20 is the first hidden row; its bottom edge is flush with the field top.
        val hidden = GameOverDraw.cellRect(fieldX, fieldY, cell, 4, Game.VISIBLE_HEIGHT.toFloat())
        assertEquals(fieldY, hidden.bottom, 0.01f)
        assertTrue("sits over the next/hold strip", hidden.y < screenRect(layout.nextCircle).bottom)
        assertTrue("sits above the playfield", hidden.bottom <= clip.y + 0.01f)
        assertFalse("must not be drawn in the clip (would cover the HUD)", hidden.overlaps(clip, epsilon = 0.01f))
    }

    @Test fun aHiddenCellAppearsFromTheTopEdgeAsItFallsIntoTheField() {
        val entering = GameOverDraw.cellRect(fieldX, fieldY, cell, 4, Game.VISIBLE_HEIGHT - 0.5f)
        assertTrue("upper half is still above the field", entering.y < clip.y)
        assertTrue("lower half has entered the field", entering.bottom > clip.y)
        assertTrue(entering.overlaps(clip, epsilon = 0.01f))
        // After clipping to the field top, nothing remains above the playfield.
        val visible = LayoutRect(entering.x, clip.y, entering.width, entering.bottom - clip.y)
        assertTrue(visible.isInside(clip))
        assertTrue(visible.y >= typo.hudHeightPx + layout.nextCircle.bottom - 0.5f)
    }

    @Test fun aCellThatHasFallenPastTheFieldIsStillInsideTheOpenBottom() {
        val below = GameOverDraw.cellRect(fieldX, fieldY, cell, 4, -2f)
        assertTrue("has left the playfield bottom", below.y > typo.hudHeightPx + layout.field.bottom)
        assertTrue("still in the open-bottom clip", below.isInside(clip))
    }
}
