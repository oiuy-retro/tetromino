package com.oiuy.tetromino.game

/** Super Rotation System wall-kick data (tetris.wiki/Super_Rotation_System), (x, y) with +y = up. */
object Srs {
    private fun k(vararg p: Int): List<Cell> = p.toList().chunked(2).map { Cell(it[0], it[1]) }

    private val JLSTZ: Map<Pair<Rotation, Rotation>, List<Cell>> = mapOf(
        (Rotation.SPAWN to Rotation.RIGHT) to k(0, 0, -1, 0, -1, 1, 0, -2, -1, -2),
        (Rotation.RIGHT to Rotation.SPAWN) to k(0, 0, 1, 0, 1, -1, 0, 2, 1, 2),
        (Rotation.RIGHT to Rotation.TWO) to k(0, 0, 1, 0, 1, -1, 0, 2, 1, 2),
        (Rotation.TWO to Rotation.RIGHT) to k(0, 0, -1, 0, -1, 1, 0, -2, -1, -2),
        (Rotation.TWO to Rotation.LEFT) to k(0, 0, 1, 0, 1, 1, 0, -2, 1, -2),
        (Rotation.LEFT to Rotation.TWO) to k(0, 0, -1, 0, -1, -1, 0, 2, -1, 2),
        (Rotation.LEFT to Rotation.SPAWN) to k(0, 0, -1, 0, -1, -1, 0, 2, -1, 2),
        (Rotation.SPAWN to Rotation.LEFT) to k(0, 0, 1, 0, 1, 1, 0, -2, 1, -2),
    )

    private val I: Map<Pair<Rotation, Rotation>, List<Cell>> = mapOf(
        (Rotation.SPAWN to Rotation.RIGHT) to k(0, 0, -2, 0, 1, 0, -2, -1, 1, 2),
        (Rotation.RIGHT to Rotation.SPAWN) to k(0, 0, 2, 0, -1, 0, 2, 1, -1, -2),
        (Rotation.RIGHT to Rotation.TWO) to k(0, 0, -1, 0, 2, 0, -1, 2, 2, -1),
        (Rotation.TWO to Rotation.RIGHT) to k(0, 0, 1, 0, -2, 0, 1, -2, -2, 1),
        (Rotation.TWO to Rotation.LEFT) to k(0, 0, 2, 0, -1, 0, 2, 1, -1, -2),
        (Rotation.LEFT to Rotation.TWO) to k(0, 0, -2, 0, 1, 0, -2, -1, 1, 2),
        (Rotation.LEFT to Rotation.SPAWN) to k(0, 0, 1, 0, -2, 0, 1, -2, -2, 1),
        (Rotation.SPAWN to Rotation.LEFT) to k(0, 0, -1, 0, 2, 0, -1, 2, 2, -1),
    )

    private val NONE = k(0, 0)

    /** The ordered kick tests for rotating [type] from [from] to [to]. */
    fun kicks(type: PieceType, from: Rotation, to: Rotation): List<Cell> = when (type) {
        PieceType.O -> NONE
        PieceType.I -> I.getValue(from to to)
        else -> JLSTZ.getValue(from to to)
    }
}
