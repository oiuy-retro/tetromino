package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.ActivePiece
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.Rotation
import com.oiuy.tetromino.game.Srs
import com.oiuy.tetromino.game.TSpin

/**
 * A compact copy of a playfield for the computer opponent to think with: one Int per row,
 * bit x set when column x is filled. Row 0 is the bottom, as in [Game.board].
 */
class AiBoard(
    val rows: IntArray,
    /** Surge: lines packed at the bottom (rows 0 until floor, all full); they never clear here. */
    val floor: Int = 0,
    /** Surge running: full rows pack at the bottom instead of clearing (see [AiSim.lock]). */
    val surging: Boolean = false,
) {
    init { require(rows.size == H) }

    fun copy() = AiBoard(rows.copyOf(), floor, surging)

    fun filled(x: Int, y: Int): Boolean =
        x !in 0 until W || y < 0 || (y < H && (rows[y] shr x) and 1 == 1)

    fun fits(type: PieceType, rot: Int, x: Int, y: Int): Boolean {
        for (c in Shapes.cells(type, rot)) if (filled(x + c.first, y - c.second)) return false
        return true
    }

    /** Height of each column (1 + the highest filled row, 0 when empty). */
    fun heights(out: IntArray = IntArray(W)): IntArray {
        for (x in 0 until W) {
            var h = 0
            for (y in H - 1 downTo 0) if ((rows[y] shr x) and 1 == 1) { h = y + 1; break }
            out[x] = h
        }
        return out
    }

    companion object {
        const val W = Game.WIDTH
        const val H = Game.HEIGHT
        const val FULL = (1 shl W) - 1

        fun of(board: Array<Array<PieceType?>>, floor: Int = 0, surging: Boolean = false): AiBoard = AiBoard(IntArray(H) { y ->
            var bits = 0
            for (x in 0 until W) if (board[y][x] != null) bits = bits or (1 shl x)
            bits
        }, floor, surging)

        /** [game]'s board, with its surge state (packed lines, and whether lines pack now). */
        fun of(game: Game): AiBoard = of(game.board, game.packedRows, game.isSurging)
    }
}

/** Piece cells per rotation as (column, row-from-top) inside the SRS box, taken from [PieceType.states]. */
object Shapes {
    private val table: Map<PieceType, List<List<Pair<Int, Int>>>> = PieceType.PLAYABLE.associateWith { it.states }
    fun cells(type: PieceType, rot: Int): List<Pair<Int, Int>> = table.getValue(type)[rot]
}

/** One way a piece can come to rest, with what locking it there would do. */
data class Placement(
    val type: PieceType,
    val rot: Int,
    val x: Int,
    val y: Int,
    /** The last input that put it there was a rotation (needed for T-spins). */
    val lastWasRotation: Boolean,
    val tSpin: TSpin,
)

/** Inputs the opponent can press, one per action. */
enum class AiInput { LEFT, RIGHT, CW, CCW, DOWN }

/**
 * Finds every resting place a piece can reach from where it is, by a breadth-first search over
 * single inputs (shift, rotate with SRS kicks, one row down), so tucks under overhangs and
 * T-spins are found as well as plain drops. With [allowSoftDrop] false the piece is only moved
 * and turned where it is, then dropped straight down, like a beginner.
 */
class PlacementSearch(private val board: AiBoard) {
    // State index: ((rot * XS + (x + X0)) * YS + y) * 2 + lastWasRotation.
    private val parent = IntArray(STATES)
    private val via = ByteArray(STATES)
    private val kick = ByteArray(STATES)
    private val seen = BooleanArray(STATES)
    private val queue = IntArray(STATES)

    private fun index(rot: Int, x: Int, y: Int, rotFlag: Int) = ((rot * XS + (x + X0)) * YS + y) * 2 + rotFlag
    private fun rotOf(i: Int) = i / 2 / YS / XS
    private fun xOf(i: Int) = (i / 2 / YS) % XS - X0
    private fun yOf(i: Int) = (i / 2) % YS
    private fun flagOf(i: Int) = i % 2

    private var type: PieceType = PieceType.T
    private var start = -1

    /** Run the search for [piece]. Returns the resting places, each once. */
    fun search(piece: ActivePiece, allowSoftDrop: Boolean): List<Placement> {
        explore(piece, allowSoftDrop)
        val out = ArrayList<Placement>()
        val done = HashSet<Long>()
        for (i in 0 until STATES) {
            if (!seen[i]) continue
            val rot = rotOf(i); val x = xOf(i); var y = yOf(i)
            val dropped: Boolean
            if (allowSoftDrop) {
                if (board.fits(type, rot, x, y - 1)) continue
                dropped = false
            } else {
                val top = y
                while (board.fits(type, rot, x, y - 1)) y--
                dropped = y != top
            }
            val lastRot = !dropped && flagOf(i) == 1
            // The same cells reached in another rotation (an O, or S/Z/I turned twice) count once.
            var key = if (lastRot) 1L else 0L
            for ((c, r) in Shapes.cells(type, rot).map { (c, r) -> (y - r) * AiBoard.W + x + c }.sorted().map { it to 0 }) {
                key = key * 512 + c
            }
            if (!done.add(key)) continue
            val spin = if (type == PieceType.T && lastRot) tSpinAt(rot, x, y, kick[i].toInt()) else TSpin.NONE
            out += Placement(type, rot, x, y, lastRot, spin)
        }
        return out
    }

    /**
     * Shortest list of inputs from [piece] to [target], or null if it cannot be reached.
     * Moves at the current height come first where possible, so the piece is lined up before
     * it falls (then a hard drop finishes the job).
     */
    fun path(piece: ActivePiece, target: Placement): List<AiInput>? {
        // Already there (a spin target is reached by its last turn): only the drop is left.
        if (piece.type == target.type && piece.rotation.ordinal == target.rot && piece.x == target.x && piece.y == target.y) {
            return emptyList()
        }
        explore(piece, true)
        val want = index(target.rot, target.x, target.y, if (target.lastWasRotation) 1 else 0)
        if (!target.lastWasRotation) {
            // A plain landing: aim for any state straight above it with a clear fall, fewest moves.
            var best = -1
            var bestLen = Int.MAX_VALUE
            for (y in target.y until YS) for (f in 0..1) {
                val i = index(target.rot, target.x, y, f)
                if (!seen[i] || !clearFall(target, y)) continue
                val len = depth(i)
                if (len < bestLen) { best = i; bestLen = len }
            }
            if (best >= 0) return trace(best)
            return null
        }
        if (!seen[want]) return null
        return trace(want)
    }

    private fun clearFall(t: Placement, fromY: Int): Boolean {
        for (y in fromY downTo t.y + 1) if (!board.fits(t.type, t.rot, t.x, y - 1)) return false
        return board.fits(t.type, t.rot, t.x, t.y)
    }

    private fun depth(i: Int): Int {
        var n = 0
        var k = i
        while (k != start) { k = parent[k]; n++ }
        return n
    }

    private fun trace(i: Int): List<AiInput> {
        val out = ArrayList<AiInput>()
        var k = i
        while (k != start) { out += AiInput.entries[via[k].toInt()]; k = parent[k] }
        out.reverse()
        return out
    }

    private fun explore(piece: ActivePiece, allowSoftDrop: Boolean) {
        type = piece.type
        seen.fill(false)
        var head = 0
        var tail = 0
        start = index(piece.rotation.ordinal, piece.x, piece.y.coerceIn(0, YS - 1), 0)
        seen[start] = true
        queue[tail++] = start
        while (head < tail) {
            val i = queue[head++]
            val rot = rotOf(i); val x = xOf(i); val y = yOf(i)
            fun push(r: Int, nx: Int, ny: Int, flag: Int, input: AiInput, k: Int) {
                if (nx + X0 !in 0 until XS || ny !in 0 until YS) return
                if (!board.fits(type, r, nx, ny)) return
                val j = index(r, nx, ny, flag)
                if (seen[j]) return
                seen[j] = true
                parent[j] = i
                via[j] = input.ordinal.toByte()
                kick[j] = k.toByte()
                queue[tail++] = j
            }
            push(rot, x - 1, y, 0, AiInput.LEFT, 0)
            push(rot, x + 1, y, 0, AiInput.RIGHT, 0)
            for (cw in booleanArrayOf(true, false)) {
                val from = Rotation.entries[rot]
                val to = if (cw) from.cw() else from.ccw()
                val kicks = Srs.kicks(type, from, to)
                for ((n, k) in kicks.withIndex()) {
                    if (board.fits(type, to.ordinal, x + k.x, y + k.y)) {
                        push(to.ordinal, x + k.x, y + k.y, 1, if (cw) AiInput.CW else AiInput.CCW, n)
                        break
                    }
                }
            }
            if (allowSoftDrop) push(rot, x, y - 1, 0, AiInput.DOWN, 0)
        }
    }

    /** The game's own 3-corner rule (see [Game.detectTSpin]), for a T resting at this spot. */
    private fun tSpinAt(rot: Int, x: Int, y: Int, kickIndex: Int): TSpin {
        fun occ(c: Int, r: Int) = board.filled(x + c, y - r)
        val corners = listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2)
        if (corners.count { (c, r) -> occ(c, r) } < 3) return TSpin.NONE
        val front = when (Rotation.entries[rot]) {
            Rotation.SPAWN -> listOf(0 to 0, 2 to 0)
            Rotation.RIGHT -> listOf(2 to 0, 2 to 2)
            Rotation.TWO -> listOf(0 to 2, 2 to 2)
            Rotation.LEFT -> listOf(0 to 0, 0 to 2)
        }
        return if (front.all { (c, r) -> occ(c, r) } || kickIndex == 4) TSpin.FULL else TSpin.MINI
    }

    companion object {
        private const val X0 = 3
        private const val XS = AiBoard.W + 6
        private const val YS = AiBoard.H + 3
        private const val STATES = 4 * XS * YS * 2
    }
}
