package com.oiuy.tetromino.game

/** A board cell coordinate. x grows rightwards, y grows upwards (SRS convention); y = 0 is the bottom row. */
data class Cell(val x: Int, val y: Int)

/** Rotation states as named by SRS: 0 = spawn, R = one clockwise turn, 2 = two turns, L = one counterclockwise turn. */
enum class Rotation {
    SPAWN, RIGHT, TWO, LEFT;

    fun cw(): Rotation = entries[(ordinal + 1) % 4]
    fun ccw(): Rotation = entries[(ordinal + 3) % 4]
}

/**
 * The seven tetrominoes with Tetris Guideline colours.
 * [spawnRows] is the spawn (0) state drawn in its SRS bounding box, top row first.
 */
enum class PieceType(val argb: Long, spawnRows: List<String>) {
    I(0xFF00F0F0, listOf("....", "####", "....", "....")),
    O(0xFFF0F000, listOf("##", "##")),
    T(0xFFA000F0, listOf(".#.", "###", "...")),
    S(0xFF00F000, listOf(".##", "##.", "...")),
    Z(0xFFF00000, listOf("##.", ".##", "...")),
    J(0xFF0000F0, listOf("#..", "###", "...")),
    L(0xFFF0A000, listOf("..#", "###", "...")),

    /**
     * Not a playable piece: the grey blocks that rise from the bottom in a versus battle.
     * It is only ever written into the board, never dealt by the bag or moved. Its grey is the
     * same one the dimmed held piece uses, so every block style already has a look for it.
     */
    G(0xFF6A6A74, listOf("#"));

    companion object {
        /** The seven tetrominoes the bag deals (every type except [G]). */
        val PLAYABLE: List<PieceType> = entries.filter { it != G }
    }

    /** Bounding box side length. */
    val size: Int = spawnRows.size

    /**
     * Cells of each rotation state as (column, row) inside the bounding box, row 0 at the top.
     * States come from pure clockwise rotation of the box, which is exactly SRS "basic rotation".
     */
    val states: List<List<Pair<Int, Int>>> = run {
        var grid = spawnRows.map { it.toCharArray() }
        val out = ArrayList<List<Pair<Int, Int>>>()
        repeat(4) {
            val cells = ArrayList<Pair<Int, Int>>()
            for (r in grid.indices) for (c in grid[r].indices) if (grid[r][c] == '#') cells += c to r
            out += cells
            val n = grid.size
            val next = Array(n) { CharArray(n) { '.' } }
            for (r in 0 until n) for (c in 0 until n) next[c][n - 1 - r] = grid[r][c]
            grid = next.toList()
        }
        out
    }
}

/**
 * A piece in play. ([x], [y]) is the board position of the bounding box's top-left cell
 * (y is the row index of the box's top row, y-up coordinates).
 */
data class ActivePiece(val type: PieceType, val rotation: Rotation, val x: Int, val y: Int) {
    fun cells(): List<Cell> = type.states[rotation.ordinal].map { (c, r) -> Cell(x + c, y - r) }
    fun moved(dx: Int, dy: Int) = copy(x = x + dx, y = y + dy)
}
