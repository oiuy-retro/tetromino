package com.oiuy.tetromino.game

import kotlin.random.Random

enum class GameState { PLAYING, PAUSED, OVER }

/**
 * Pure-Kotlin Tetris Guideline game engine (no Android dependencies, fully unit-testable).
 * Time is advanced by [tick]; player inputs are the public action methods.
 */
class Game(
    val startLevel: Int = 1,
    random: Random = Random.Default,
) {
    companion object {
        const val WIDTH = 10
        const val VISIBLE_HEIGHT = 20
        /** 20 visible rows plus a 20-row hidden buffer above them. */
        const val HEIGHT = 40
        const val LOCK_DELAY = 0.5
        const val MAX_LOCK_RESETS = 15
        const val PREVIEW = 5
        /** Spawn puts the bounding box top row at y = 21, so pieces appear in rows 21-22 (1-based), just above the visible field. */
        const val SPAWN_TOP = 21
    }

    private val bag = Bag(random)

    /** board[y][x] = piece colour type, or null. y = 0 is the bottom row. */
    val board: Array<Array<PieceType?>> = Array(HEIGHT) { arrayOfNulls<PieceType>(WIDTH) }

    var state = GameState.PLAYING
        private set
    var current: ActivePiece? = null
        private set
    var hold: PieceType? = null
        private set
    var canHold = true
        private set
    var score = 0L
        private set
    var lines = 0
        private set
    var level = startLevel
        private set
    /** -1 means no active combo. */
    var combo = -1
        private set
    var backToBack = false
        private set
    var lastClear: ClearResult? = null
        private set
    /** "block out" or "lock out" once the game is over. */
    var gameOverReason: String? = null
        private set
    var piecesPlaced = 0
        private set

    private var gravityTimer = 0.0
    private var lockTimer = 0.0
    private var lockResets = 0
    private var lowestY = Int.MAX_VALUE
    private var touchedGround = false
    private var lastMoveWasRotation = false
    private var lastKickIndex = 0

    init {
        spawn(bag.next())
    }

    fun nextQueue(count: Int = PREVIEW): List<PieceType> = bag.peek(count)

    // ---------------------------------------------------------------- collision

    fun isOccupied(x: Int, y: Int): Boolean =
        x !in 0 until WIDTH || y < 0 || (y < HEIGHT && board[y][x] != null)

    fun fits(p: ActivePiece): Boolean = p.cells().none { isOccupied(it.x, it.y) }

    fun isGrounded(): Boolean = current?.let { !fits(it.moved(0, -1)) } ?: false

    fun ghost(): ActivePiece? {
        var g = current ?: return null
        while (fits(g.moved(0, -1))) g = g.moved(0, -1)
        return g
    }

    // ---------------------------------------------------------------- spawn / hold

    private fun spawnPosition(type: PieceType): ActivePiece {
        // I and O spawn centred; the 3-wide pieces spawn rounded to the left (columns 4-6, 1-based).
        val x = if (type == PieceType.O) 4 else 3
        return ActivePiece(type, Rotation.SPAWN, x, SPAWN_TOP)
    }

    private fun spawn(type: PieceType) {
        val p = spawnPosition(type)
        if (!fits(p)) {
            current = p
            endGame("block out")
            return
        }
        current = p
        // Guideline: the piece drops one row immediately on spawn if nothing is in the way.
        if (fits(p.moved(0, -1))) current = p.moved(0, -1)
        gravityTimer = 0.0
        lockTimer = 0.0
        lockResets = 0
        touchedGround = false
        lowestY = current!!.y
        lastMoveWasRotation = false
        lastKickIndex = 0
    }

    /** Hold: once per piece. Stores the current piece, or swaps it with the held one. */
    fun hold(): Boolean {
        if (state != GameState.PLAYING || !canHold) return false
        val cur = current ?: return false
        val previous = hold
        hold = cur.type
        canHold = false
        spawn(previous ?: bag.next())
        return true
    }

    // ---------------------------------------------------------------- movement

    /** Called after any successful move or rotation (extended placement lock-down, 15 resets). */
    private fun onPieceMoved() {
        val cur = current ?: return
        if (isGrounded()) touchedGround = true
        if (cur.y < lowestY) {
            lowestY = cur.y
            lockResets = 0
            lockTimer = 0.0
        } else if (touchedGround && lockResets < MAX_LOCK_RESETS) {
            lockResets++
            lockTimer = 0.0
        }
    }

    fun moveLeft(): Boolean = shift(-1)
    fun moveRight(): Boolean = shift(1)

    private fun shift(dx: Int): Boolean {
        if (state != GameState.PLAYING) return false
        val cur = current ?: return false
        val next = cur.moved(dx, 0)
        if (!fits(next)) return false
        current = next
        lastMoveWasRotation = false
        onPieceMoved()
        return true
    }

    fun rotateCw(): Boolean = rotate(true)
    fun rotateCcw(): Boolean = rotate(false)

    fun rotate(clockwise: Boolean): Boolean {
        if (state != GameState.PLAYING) return false
        val cur = current ?: return false
        val to = if (clockwise) cur.rotation.cw() else cur.rotation.ccw()
        val kicks = Srs.kicks(cur.type, cur.rotation, to)
        for ((i, k) in kicks.withIndex()) {
            val candidate = ActivePiece(cur.type, to, cur.x + k.x, cur.y + k.y)
            if (fits(candidate)) {
                current = candidate
                lastMoveWasRotation = true
                lastKickIndex = i
                onPieceMoved()
                return true
            }
        }
        return false
    }

    /** One row of soft drop (1 point). Returns false if the piece is on the ground. */
    fun softDrop(): Boolean {
        if (state != GameState.PLAYING) return false
        if (!stepDown()) return false
        score += 1
        gravityTimer = 0.0
        return true
    }

    /** Drop to the ghost position and lock immediately (2 points per row). */
    fun hardDrop() {
        if (state != GameState.PLAYING) return
        var rows = 0
        while (stepDown()) rows++
        score += 2L * rows
        lock()
    }

    private fun stepDown(): Boolean {
        val cur = current ?: return false
        val next = cur.moved(0, -1)
        if (!fits(next)) return false
        current = next
        lastMoveWasRotation = false
        if (next.y < lowestY) {
            lowestY = next.y
            lockResets = 0
            lockTimer = 0.0
        }
        return true
    }

    // ---------------------------------------------------------------- time

    fun pause() { if (state == GameState.PLAYING) state = GameState.PAUSED }
    fun resume() { if (state == GameState.PAUSED) state = GameState.PLAYING }

    /** Advance the game by [seconds] of real time: gravity and lock delay. */
    fun tick(seconds: Double) {
        if (state != GameState.PLAYING || current == null) return
        val spr = Scoring.secondsPerRow(level)
        gravityTimer += seconds
        var guard = HEIGHT
        while (gravityTimer >= spr && guard-- > 0) {
            if (!stepDown()) { gravityTimer = 0.0; break }
            gravityTimer -= spr
        }
        if (isGrounded()) {
            touchedGround = true
            lockTimer += seconds
            if (lockTimer >= LOCK_DELAY || lockResets >= MAX_LOCK_RESETS) lock()
        } else {
            lockTimer = 0.0
        }
    }

    // ---------------------------------------------------------------- locking & scoring

    /** 3-corner T-spin check; must run before the piece is written into the board. */
    fun detectTSpin(): TSpin {
        val cur = current ?: return TSpin.NONE
        if (cur.type != PieceType.T || !lastMoveWasRotation) return TSpin.NONE
        // Corners of the 3x3 box as (column, row), row 0 = top.
        fun occ(c: Int, r: Int) = isOccupied(cur.x + c, cur.y - r)
        val corners = listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2)
        val filled = corners.count { (c, r) -> occ(c, r) }
        if (filled < 3) return TSpin.NONE
        val front = when (cur.rotation) {
            Rotation.SPAWN -> listOf(0 to 0, 2 to 0)
            Rotation.RIGHT -> listOf(2 to 0, 2 to 2)
            Rotation.TWO -> listOf(0 to 2, 2 to 2)
            Rotation.LEFT -> listOf(0 to 0, 0 to 2)
        }
        val frontFilled = front.all { (c, r) -> occ(c, r) }
        // The last SRS kick test (e.g. the TST / "fin" kick) upgrades a mini to a full T-spin.
        return if (frontFilled || lastKickIndex == 4) TSpin.FULL else TSpin.MINI
    }

    private fun lock() {
        val cur = current ?: return
        val tSpin = detectTSpin()
        for (c in cur.cells()) board[c.y][c.x] = cur.type
        piecesPlaced++
        current = null
        // Lock out: the whole piece locked above the visible playfield.
        if (cur.cells().all { it.y >= VISIBLE_HEIGHT }) {
            endGame("lock out")
            return
        }
        val cleared = clearLines()
        applyScore(cleared, tSpin)
        canHold = true
        spawn(bag.next())
    }

    private fun clearLines(): Int {
        var write = 0
        var cleared = 0
        for (y in 0 until HEIGHT) {
            if (board[y].all { it != null }) { cleared++; continue }
            if (write != y) board[write] = board[y]
            write++
        }
        for (y in write until HEIGHT) board[y] = arrayOfNulls(WIDTH)
        return cleared
    }

    private fun applyScore(cleared: Int, tSpin: TSpin) {
        val lvl = level // level before the clear
        var action = Scoring.baseLineScore(cleared, tSpin)
        var b2bApplied = false
        if (cleared > 0) {
            if (Scoring.isDifficult(cleared, tSpin)) {
                if (backToBack) { action = action * 3 / 2; b2bApplied = true }
                backToBack = true
            } else {
                backToBack = false
            }
            combo++
        } else {
            combo = -1
        }
        var points = action * lvl
        if (combo > 0) points += 50 * combo * lvl
        val perfect = cleared > 0 && board.all { row -> row.all { it == null } }
        if (perfect) points += Scoring.perfectClearBonus(cleared, b2bApplied && cleared == 4) * lvl
        score += points
        lines += cleared
        level = startLevel + lines / 10
        lastClear = if (cleared > 0 || tSpin != TSpin.NONE)
            ClearResult(cleared, tSpin, b2bApplied, combo.coerceAtLeast(0), perfect, points)
        else lastClear
    }

    private fun endGame(reason: String) {
        state = GameState.OVER
        gameOverReason = reason
    }

    // ---------------------------------------------------------------- test helpers

    /** Replace the active piece (tests only). */
    internal fun debugSetCurrent(p: ActivePiece, rotated: Boolean = false, kick: Int = 0) {
        current = p; lastMoveWasRotation = rotated; lastKickIndex = kick; lockResets = 0; lowestY = p.y; lockTimer = 0.0; touchedGround = false
    }
    internal fun debugSetLevel(l: Int) { level = l }
}
