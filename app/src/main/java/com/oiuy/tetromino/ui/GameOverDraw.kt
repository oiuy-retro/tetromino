package com.oiuy.tetromino.ui

import com.oiuy.tetromino.game.Game

/**
 * Presentation helpers for the game-over collapse. The falling sections are drawn
 * on a full-screen canvas so they can leave the playfield at the bottom; these
 * functions keep that draw from crossing the playfield's top edge into the HUD.
 */
object GameOverDraw {
    /**
     * Clip rectangle in canvas coordinates. [fieldX] and [fieldY] are the playfield's
     * top-left. The top and sides match the playfield; the bottom is open to
     * [canvasHeight] so blocks can fall off the screen.
     */
    fun fallClip(fieldX: Float, fieldY: Float, cell: Float, canvasHeight: Float): LayoutRect {
        val width = Game.WIDTH * cell
        val height = (canvasHeight - fieldY).coerceAtLeast(0f)
        return LayoutRect(fieldX, fieldY, width, height)
    }

    /**
     * Clip rectangle for the versus victory, where blocks leave through the top: the sides and
     * bottom match the playfield, and the top is open to the top of the screen.
     */
    fun riseClip(fieldX: Float, fieldY: Float, cell: Float): LayoutRect {
        val width = Game.WIDTH * cell
        return LayoutRect(fieldX, 0f, width, fieldY + Game.VISIBLE_HEIGHT * cell)
    }

    /**
     * Canvas Y of the top edge of a falling cell whose bottom is at board row
     * [visualY] (y-up, y = 0 is the bottom row).
     */
    fun cellTopY(fieldY: Float, cell: Float, visualY: Float): Float =
        fieldY + (Game.VISIBLE_HEIGHT - 1 - visualY) * cell

    fun cellRect(fieldX: Float, fieldY: Float, cell: Float, x: Int, visualY: Float): LayoutRect =
        LayoutRect(fieldX + x * cell, cellTopY(fieldY, cell, visualY), cell, cell)
}
