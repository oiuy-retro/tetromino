package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Attack
import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.Scoring
import com.oiuy.tetromino.game.TSpin

/** What locking a piece does to a board. */
class LockOutcome(
    val board: AiBoard,
    val lines: Int,
    val tSpin: TSpin,
    val perfectClear: Boolean,
    /** The piece locked entirely above the visible field: an instant loss. */
    val lockOut: Boolean,
    /** Surge: the [lines] full rows were packed at the bottom rather than cleared. */
    val packed: Boolean = false,
    /** Surge over: this lock cleared the packed pile with any new lines, as one surge clear. */
    val release: Boolean = false,
)

object AiSim {
    fun lock(board: AiBoard, p: Placement): LockOutcome {
        val b = board.copy()
        var allHigh = true
        for ((c, r) in Shapes.cells(p.type, p.rot)) {
            val x = p.x + c
            val y = p.y - r
            b.rows[y] = b.rows[y] or (1 shl x)
            if (y < Game.VISIBLE_HEIGHT) allHigh = false
        }
        if (board.surging && !topsOut(b, board.floor, allHigh)) return pack(b, p.tSpin, allHigh)
        var write = 0
        var lines = 0
        for (y in 0 until AiBoard.H) {
            if (b.rows[y] == AiBoard.FULL) { lines++; continue }
            b.rows[write++] = b.rows[y]
        }
        while (write < AiBoard.H) b.rows[write++] = 0
        val perfect = lines > 0 && b.rows.all { it == 0 }
        val release = board.floor > 0
        // With lines packed, reaching the top clears the pile instead of losing (as [Game] does).
        val lockOut = allHigh && !release
        return LockOutcome(AiBoard(b.rows), lines, if (release) TSpin.NONE else p.tSpin, perfect, lockOut, release = release)
    }

    /**
     * As [Game] does during a surge: a lock that leaves the stack [Game.SURGE_SAFE_HEIGHT] high
     * (or locks out) with lines to clear ends the surge there and then.
     */
    private fun topsOut(b: AiBoard, floor: Int, allHigh: Boolean): Boolean {
        var top = AiBoard.H
        while (top > 0 && b.rows[top - 1] == 0) top--
        var newFull = false
        for (y in floor until AiBoard.H) if (b.rows[y] == AiBoard.FULL) { newFull = true; break }
        if (allHigh) return floor > 0
        return top >= Game.SURGE_SAFE_HEIGHT && (floor > 0 || newFull)
    }

    /** As [Game] does during a surge: new full rows move under the packed pile; nothing clears. */
    private fun pack(b: AiBoard, tSpin: TSpin, allHigh: Boolean): LockOutcome {
        var n = 0
        for (y in b.floor until AiBoard.H) if (b.rows[y] == AiBoard.FULL) n++
        if (n == 0) return LockOutcome(b, 0, tSpin, false, allHigh, packed = true)
        val out = IntArray(AiBoard.H)
        for (i in 0 until n) out[i] = AiBoard.FULL
        var write = n
        for (y in 0 until AiBoard.H) {
            if (y >= b.floor && b.rows[y] == AiBoard.FULL) continue
            out[write++] = b.rows[y]
        }
        return LockOutcome(AiBoard(out, b.floor + n, true), n, tSpin, false, allHigh, packed = true)
    }
}

/**
 * Running state that a clear depends on (back-to-back and combo), carried through a lookahead.
 */
data class ChainState(val backToBack: Boolean = false, val combo: Int = -1) {
    fun after(lines: Int, tSpin: TSpin): Pair<ChainState, Boolean> {
        if (lines == 0) return ChainState(backToBack, -1) to false
        val difficult = Scoring.isDifficult(lines, tSpin)
        val b2bApplied = difficult && backToBack
        return ChainState(difficult, combo + 1) to b2bApplied
    }
}

/**
 * The opponent's sense of a good board, original weights tuned by self-play. It looks at holes
 * (and how much is piled on them), the bumpiness of the surface, row and column changes, height,
 * and keeps one deep column open for four-line clears when it feels safe. The clear itself is
 * rewarded by the rules being played: garbage sent in a battle, points in score attack.
 */
class AiEvaluator(
    /** 0 = clear any line it can; 1 = build up for four-line clears and T-spins. */
    ambition: Double,
    private val scoreAttack: Boolean,
    /** What the player's assistance aims for; the opponent always plays [AssistStyle.BALANCED]. */
    private val style: AssistStyle = AssistStyle.BALANCED,
) {
    private val heights = IntArray(AiBoard.W)

    /**
     * Set while a surge started in a panic runs: the goal is as many lines as possible, packed
     * into the pile, over anything else. Each packed line is worth far more than usual, however
     * high the stack, and rows one block short of full count for the lines they are about to
     * give; no well is kept.
     */
    var linesFirst = false

    private val baseAmbition = ambition

    /**
     * How the CPU means to play right now (see [Tactician]); set before each piece. Neutral
     * tactics leave every value below as it was before the CPU looked around.
     */
    var tactics: Tactics = Tactics.NEUTRAL

    /** Garbage rows the last [clear] call's lock sends (before cancelling waiting garbage). */
    var lastAttack = 0
        private set

    /** Tetris style always builds the well when calm; combo style never does. */
    private val ambition: Double
        get() = when (style) {
            AssistStyle.TETRIS -> maxOf(baseAmbition, 1.0)
            AssistStyle.COMBO, AssistStyle.FULL_CLEAR -> 0.0
            else -> {
                val t = tactics
                if (t === Tactics.NEUTRAL) baseAmbition
                else (baseAmbition * t.ambitionScale + t.ambitionBoost).coerceIn(0.0, 1.0)
            }
        }

    companion object {
        /** The column kept open for four-line clears. */
        const val WELL = AiBoard.W - 1
        /** Cost of using up the well for a single, double or triple while calm. */
        private val WASTE = doubleArrayOf(0.0, 4.0, 3.0, 1.5)
        /** Worth of each line packed during a panic surge ([linesFirst]). */
        const val LINES_FIRST_REWARD = 15.0
    }

    /** How good [board] is to keep playing on. Higher is better. */
    fun board(board: AiBoard, incoming: Int = 0): Double {
        val h = board.heights(heights)
        var maxH = 0
        var sumH = 0
        for (x in 0 until AiBoard.W) {
            sumH += h[x]
            if (h[x] > maxH) maxH = h[x]
        }
        // Danger: high stacks, more so with garbage on its way.
        val effMax = maxH + incoming
        val ambition = this.ambition
        val calm = (1.0 - ((effMax - 6).coerceAtLeast(0)) / 8.0).coerceIn(0.0, 1.0)
        // While a surge runs, any line is worth taking, so no well is kept for four-line clears.
        val build = if (board.surging) 0.0 else ambition * calm
        // An ambitious player keeps the right-hand column open for four-line clears.
        val well = if (build > 0.0) WELL else -1
        val wellMask = if (well >= 0) 1 shl well else 0
        // Holes and the blocks resting on them.
        var holes = 0
        var covered = 0
        var holeRows = 0
        for (y in 0 until maxH) {
            val row = board.rows[y]
            var rowHasHole = false
            for (x in 0 until AiBoard.W) {
                if ((row shr x) and 1 == 0 && y < h[x]) {
                    holes++
                    rowHasHole = true
                    covered += minOf(h[x] - 1 - y, 4)
                }
            }
            if (rowHasHole) holeRows++
        }
        // Row and column transitions (filled to empty and back), walls count as filled.
        var rowT = 0
        for (y in 0 until maxH) {
            val row = board.rows[y] or (1 shl AiBoard.W) or wellMask // right wall; the well counts as filled
            var prev = 1 // left wall
            for (x in 0..AiBoard.W) {
                val cur = (row shr x) and 1
                if (cur != prev) rowT++
                prev = cur
            }
        }
        var colT = 0
        for (x in 0 until AiBoard.W) {
            var prev = 1 // floor
            for (y in 0..h[x]) {
                val cur = if (y < AiBoard.H) (board.rows[y] shr x) and 1 else 0
                if (cur != prev) colT++
                prev = cur
            }
        }
        // Surface: bumpiness, ignoring the edges of the chosen well; extra wells need an I piece.
        var bump = 0
        var deepWells = 0
        for (x in 0 until AiBoard.W - 1) {
            if (x == well || x + 1 == well) continue
            val d = h[x] - h[x + 1]
            bump += if (d < 0) -d else d
        }
        for (x in 0 until AiBoard.W) {
            if (x == well) continue
            val left = if (x == 0) 99 else h[x - 1]
            val right = if (x == AiBoard.W - 1) 99 else h[x + 1]
            val depth = minOf(left, right) - h[x]
            if (depth >= 3) deepWells += depth - 2
        }
        var wellDepth = 0
        var wellBlocked = 0
        if (well >= 0) {
            var lowest = 99
            for (x in 0 until AiBoard.W) if (x != well && h[x] < lowest) lowest = h[x]
            wellDepth = (lowest - h[well]).coerceAtLeast(0)
            wellBlocked = (h[well] - lowest).coerceAtLeast(0)
        }

        var v = 0.0
        v -= 7.5 * holes
        v -= 1.1 * covered
        v -= 2.0 * holeRows
        v -= 0.55 * bump
        v -= 0.45 * rowT
        v -= 0.35 * colT
        v -= 0.12 * sumH
        v -= 1.6 * deepWells
        v += build * 1.6 * minOf(wellDepth, 4)
        v -= build * 2.5 * wellBlocked
        if (effMax > 10) v -= 0.9 * tactics.safety * (effMax - 10) * (effMax - 10)
        when (style) {
            // A slot a T can spin into is worth its overhang, more so the fuller its rows are.
            AssistStyle.TSPIN -> {
                val slot = tSlot(board, h)
                if (slot >= 0) v += calm * (9.0 + 0.5 * slot)
            }
            // Rows one block from full line up the next clears of a combo.
            AssistStyle.COMBO -> {
                var ready = 0
                for (y in 0 until maxH) if (Integer.bitCount(board.rows[y]) == AiBoard.W - 1) ready++
                v += calm * 0.9 * minOf(ready, 8)
            }
            // An empty board needs a low, flat stack with no gaps under it.
            AssistStyle.FULL_CLEAR -> {
                if (maxH in 1..4 && holes == 0) v += 6.0 - 0.5 * bump
                if (maxH > 4) v -= 3.0 * (maxH - 4)
                v -= 6.0 * holes
            }
            else -> {}
        }
        // In a panic surge, rows one block short of full are lines about to come.
        if (linesFirst) {
            var ready = 0
            for (y in board.floor until maxH) if (Integer.bitCount(board.rows[y]) == AiBoard.W - 1) ready++
            v += 2.0 * minOf(ready, 6)
        }
        // Never leave the spawn area blocked.
        if (board.rows[Game.SPAWN_TOP - 1] and 0b0001111000 != 0) v -= 400.0
        return v
    }

    /** Reward for the clear made by a lock, under the rules being played. */
    fun clear(out: LockOutcome, chain: ChainState, stackHeight: Int, incoming: Int): Pair<Double, ChainState> {
        lastAttack = 0
        if (out.lockOut) return -10_000.0 to chain
        val t = tactics
        if (t.bonuses.isEmpty()) return clearValue(out, chain, stackHeight, incoming)
        val (r, next) = clearValue(out, chain, stackHeight, incoming)
        var extra = 0.0
        for (b in t.bonuses) extra += b.value(out)
        return r + extra to next
    }

    private fun clearValue(out: LockOutcome, chain: ChainState, stackHeight: Int, incoming: Int): Pair<Double, ChainState> {
        val ambition = this.ambition
        val t = tactics
        if (out.packed) {
            if (linesFirst) return LINES_FIRST_REWARD * out.lines to chain
            return surgeClear(out, stackHeight) to chain
        }
        if (out.release) return surgeRelease(out, chain, incoming)
        val (next, b2b) = chain.after(out.lines, out.tSpin)
        if (out.lines == 0) {
            // A T-spin with no lines still scores points.
            val r = if (scoreAttack && out.tSpin != TSpin.NONE) 1.0 * ambition else 0.0
            return r to next
        }
        val result = ClearResult(out.lines, out.tSpin, b2b, next.combo.coerceAtLeast(0), out.perfectClear, 0)
        val danger = ((stackHeight + incoming - 7) / 6.0).coerceIn(0.0, 1.0)
        var r: Double
        if (scoreAttack) {
            var action = Scoring.baseLineScore(out.lines, out.tSpin).toDouble()
            if (b2b) action *= 1.5
            action += 50.0 * result.combo
            if (out.perfectClear) action += Scoring.perfectClearBonus(out.lines, b2b && out.lines == 4)
            // Points scale with the level for everyone alike, so compare the action itself.
            r = action / 100.0
        } else {
            val rows = Attack.rowsSent(result)
            lastAttack = rows
            r = 4.0 * rows * t.attackWeight
            r += killValue(rows, incoming)
        }
        // Small clears waste a well that was being built, unless the stack is getting high.
        val waste = ambition * (1.0 - danger)
        if (out.tSpin == TSpin.NONE && out.lines in 1..3) r -= waste * WASTE[out.lines]
        // When in danger, any clear is welcome.
        r += danger * 3.0 * out.lines
        when (style) {
            AssistStyle.TSPIN -> if (out.tSpin != TSpin.NONE) r += 4.0 + 4.0 * out.lines
            AssistStyle.TETRIS -> if (out.lines == 4) r += 8.0
            AssistStyle.COMBO -> r += 2.0 * (1 + next.combo.coerceAtMost(8))
            AssistStyle.FULL_CLEAR -> if (out.perfectClear) r += 30.0
            else -> {}
        }
        return r to next
    }

    /** The pile clearing as a surge ends: scored and sent as [Game] does for a surge. */
    private fun surgeRelease(out: LockOutcome, chain: ChainState, incoming: Int): Pair<Double, ChainState> {
        val difficult = out.lines >= 4
        val next = ChainState(difficult, chain.combo + 1)
        val result = ClearResult(out.lines, TSpin.NONE, difficult && chain.backToBack, next.combo, out.perfectClear, 0, surge = true)
        if (scoreAttack) return Game.surgePoints(out.lines) / 100.0 to next
        val rows = Attack.rowsSent(result)
        lastAttack = rows
        return 4.0 * rows * tactics.attackWeight + killValue(rows, incoming) to next
    }

    /**
     * Battle: a clear whose garbage, after cancelling what is waiting for the CPU, is enough to
     * push the opponent out of the top is worth [Tactics.killBonus] on top.
     */
    private fun killValue(rows: Int, incoming: Int): Double {
        val room = tactics.killRoom ?: return 0.0
        val sent = rows - incoming
        return if (sent > 0 && sent >= room) tactics.killBonus else 0.0
    }

    /**
     * Surge running: each packed line adds to one big clear at the end, worth more the bigger the
     * pile already is (points grow with the square of the pile), and chains are not touched.
     */
    private fun surgeClear(out: LockOutcome, stackHeight: Int): Double {
        if (out.lines == 0) return 0.0
        val before = out.board.floor - out.lines
        // Packing lowers nothing, so the higher the stack, the less a packed line is worth.
        val room = (1.0 - (stackHeight - 8) / 8.0).coerceIn(0.0, 1.0)
        return out.lines * (1.0 + 0.25 * before) * room
    }

    /**
     * The best T-spin slot on [board]: a gap a T can spin into, under an overhang on one side
     * with the other side open from above. Returns how many blocks are already in the two rows
     * the spin would fill (up to 16; 16 means a T-spin double), or -1 when there is no slot.
     */
    internal fun tSlot(board: AiBoard, h: IntArray = board.heights(IntArray(AiBoard.W))): Int {
        fun filled(x: Int, y: Int) = x < 0 || x >= AiBoard.W || y < 0 || (board.rows[y] shr x) and 1 == 1
        var best = -1
        for (a in 0..AiBoard.W - 3) {
            val c = a + 1
            val b = a + 2
            for (y in 0 until AiBoard.H - 3) {
                if (filled(c, y) || filled(a, y + 1) || filled(c, y + 1) || filled(b, y + 1) || filled(c, y + 2)) continue
                if (!filled(a, y) || !filled(b, y) || !filled(c, y - 1)) continue
                val overA = filled(a, y + 2)
                val overB = filled(b, y + 2)
                if (overA == overB) continue
                // The centre column is open from above, and so is the side without the overhang.
                if (h[c] > y) continue
                if (h[if (overA) b else a] > y + 1) continue
                val slotBits = (1 shl a) or (1 shl c) or (1 shl b)
                val others = Integer.bitCount(board.rows[y] and (1 shl c).inv()) +
                    Integer.bitCount(board.rows[y + 1] and slotBits.inv())
                if (others > best) best = others
            }
        }
        return best
    }
}
