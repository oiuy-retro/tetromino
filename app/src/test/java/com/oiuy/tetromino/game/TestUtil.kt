package com.oiuy.tetromino.game

import kotlin.random.Random

fun newGame(seed: Int = 1, level: Int = 1) = Game(startLevel = level, random = Random(seed))

/** Fill row [y] completely except the given columns. */
fun Game.fillRow(y: Int, vararg gaps: Int) {
    for (x in 0 until Game.WIDTH) board[y][x] = if (x in gaps) null else PieceType.Z
}

fun Game.set(x: Int, y: Int) { board[y][x] = PieceType.Z }

fun Game.clearBoard() { for (y in 0 until Game.HEIGHT) for (x in 0 until Game.WIDTH) board[y][x] = null }

/** Vertical I (state R, column 2 of its box) whose cells sit at column [col], high up. */
fun verticalI(col: Int, top: Int = 18) = ActivePiece(PieceType.I, Rotation.RIGHT, col - 2, top + 1)

/** Advance just past an in-progress hard-drop slide, if any, so spawn or line-clear can start. */
fun Game.flushHardDropSlide() {
    val e = hardDropEffect ?: return
    if (e.slideFinished) return
    tick(e.duration - e.elapsed + 1e-9)
}
