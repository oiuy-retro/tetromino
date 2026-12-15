package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.ActivePiece
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.Rotation
import kotlin.random.Random

/** The opponent's decision for the piece in play. */
data class AiPlan(
    /** Swap with hold first. */
    val hold: Boolean,
    val target: Placement,
    val value: Double,
)

/**
 * Picks where each piece goes. Pure (no timing), so it is unit-tested and used by [AiPlayer].
 */
class AiBrain(
    val level: AiProfile,
    scoreAttack: Boolean,
    private val random: Random = Random.Default,
    /** What to aim for; the CPU opponent plays [AssistStyle.BALANCED]. */
    style: AssistStyle = AssistStyle.BALANCED,
    /**
     * For show (the home screen): pile up a messy stack, holes and all, about this many rows
     * high, without clearing lines (see [messValue]). 0 plays properly.
     */
    private val messGoal: Int = 0,
) {
    constructor(level: AiLevel, scoreAttack: Boolean, random: Random = Random.Default) :
        this(level.profile, scoreAttack, random)

    private val eval = AiEvaluator(level.ambition, scoreAttack, style)

    /** Choose the plan for [game]'s current piece, or null if there is no piece. */
    fun plan(game: Game): AiPlan? {
        val cur = game.current ?: return null
        // A panic surge lasts until its pile clears; while it runs, lines come before anything.
        if (!game.surgeActive) panicSurge = false
        eval.linesFirst = panicSurge && game.isSurging
        val board = AiBoard.of(game)
        val queue = game.nextQueue(2)
        val chain = ChainState(game.backToBack, game.combo)
        val incoming = game.incomingGarbage
        val options = ArrayList<AiPlan>()
        val next = queue.firstOrNull()
        addOptions(options, board, cur, false, chain, incoming, if (level.lookahead) next else null)
        if (level.usesHold && game.canHold) {
            val swapIn = game.hold ?: next
            if (swapIn != null && swapIn != cur.type) {
                val after = if (game.hold == null) queue.getOrNull(1) else next
                addOptions(options, board, spawnOf(swapIn), true, chain, incoming, if (level.lookahead) after else null)
            }
        }
        if (options.isEmpty()) return null
        options.sortByDescending { it.value }
        if (level.mistakeChance > 0 && options.size > 1 && random.nextDouble() < level.mistakeChance) {
            val pool = options.take(level.mistakePool.coerceAtLeast(1))
            // Never "choose" an outright loss by mistake.
            val safe = pool.filter { it.value > options[0].value - 300.0 }
            return safe[random.nextInt(safe.size)]
        }
        return options[0]
    }

    private fun addOptions(
        out: MutableList<AiPlan>,
        board: AiBoard,
        piece: ActivePiece,
        hold: Boolean,
        chain: ChainState,
        incoming: Int,
        next: PieceType?,
    ) {
        val search = PlacementSearch(board)
        val height = board.heights().max()
        for (p in search.search(piece, level.usesSoftDrop)) {
            val out1 = AiSim.lock(board, p)
            if (messGoal > 0) {
                out += AiPlan(hold, p, messValue(out1))
                continue
            }
            val (r1, chain1) = eval.clear(out1, chain, height, incoming)
            // Waiting garbage is counted as extra stack height, cleared or not.
            val value = if (next != null && !out1.lockOut) {
                r1 + bestFollowUp(out1.board, next, chain1, incoming)
            } else {
                r1 + eval.board(out1.board, incoming)
            }
            out += AiPlan(hold, p, value)
        }
    }

    /**
     * Playing for show: how well a lock adds to a messy pile. Any spot will do (a random part
     * picks among them, so holes and overhangs come naturally), but no lines are cleared, the
     * surface stays roughly level so the pile rises evenly, and it stops at [messGoal] rows.
     */
    private fun messValue(out: LockOutcome): Double {
        if (out.lockOut) return -10_000.0
        val h = out.board.heights()
        var maxH = 0
        var bump = 0
        for (x in 0 until AiBoard.W) {
            if (h[x] > maxH) maxH = h[x]
            if (x > 0) bump += kotlin.math.abs(h[x] - h[x - 1])
        }
        var v = 4.0 * random.nextDouble()
        v -= 8.0 * out.lines
        v -= 0.35 * bump
        if (maxH > messGoal) v -= 5.0 * (maxH - messGoal)
        if (out.board.rows[Game.SPAWN_TOP - 1] and 0b0001111000 != 0) v -= 400.0
        return v
    }

    /** Best value of the next piece dropped straight down on [board] (a cheap one-step lookahead). */
    private fun bestFollowUp(board: AiBoard, type: PieceType, chain: ChainState, incoming: Int): Double {
        val height = board.heights().max()
        var best = -1e9
        for (rot in 0 until 4) {
            if (type == PieceType.O && rot > 0) break
            for (x in -2 until AiBoard.W) {
                var y = Game.SPAWN_TOP - 1
                if (!board.fits(type, rot, x, y)) continue
                while (board.fits(type, rot, x, y - 1)) y--
                val out = AiSim.lock(board, Placement(type, rot, x, y, false, com.oiuy.tetromino.game.TSpin.NONE))
                val (r, _) = eval.clear(out, chain, height, incoming)
                val v = r + eval.board(out.board, incoming)
                if (v > best) best = v
            }
        }
        return best
    }

    /**
     * Whether to start a surge now: on a full meter; in a panic when the stack (with garbage on
     * its way) is close to the top, since a surge slows the fall and clears its pile instead of
     * losing; or early when garbage is piling up (a surge holds it off and its big clear cancels
     * it). Never with less than the game's minimum charge.
     */
    fun wantsSurge(game: Game): Boolean {
        if (!game.canSurge) return false
        if (inDanger(game)) {
            panicSurge = true
            return true
        }
        panicSurge = false
        if (game.surgeCharge >= 1.0 - 1e-9) return true
        return game.garbageEnabled && game.incomingGarbage >= 6 && game.surgeCharge >= 0.5
    }

    /**
     * True when the surge running now was started in a panic ([wantsSurge] near the top): until
     * it ends, [plan] goes for as many lines as it can (see [AiEvaluator.linesFirst]).
     */
    var panicSurge = false
        private set

    /** The stack, with any garbage on its way, is [PANIC_HEIGHT] rows or more. */
    fun inDanger(game: Game): Boolean =
        AiBoard.of(game.board).heights().max() + game.incomingGarbage >= PANIC_HEIGHT

    companion object {
        /** Stack height (rows) at which the CPU starts a surge in a panic, if it can. */
        const val PANIC_HEIGHT = 14

        /** Where [type] would appear after a hold, as the game places a fresh piece. */
        fun spawnOf(type: PieceType): ActivePiece {
            val x = if (type == PieceType.O) 4 else 3
            return ActivePiece(type, Rotation.SPAWN, x, Game.SPAWN_TOP - 1)
        }
    }
}

/**
 * Plays a [Game] for the computer side in real time: waits a moment on each new piece, then
 * presses one input at a time at its level's speed (move, turn, soft-drop row, hard drop).
 * The route is worked out again before every input, so gravity pulling the piece down while it
 * lines up never throws it off.
 */
class AiPlayer(
    val level: AiProfile,
    scoreAttack: Boolean,
    private val random: Random = Random.Default,
    /** How it plays to begin with; [brain] can be swapped between pieces (the home screen does). */
    var brain: AiBrain = AiBrain(level, scoreAttack, random),
) {
    constructor(level: AiLevel, scoreAttack: Boolean, random: Random = Random.Default) :
        this(level.profile, scoreAttack, random, AiBrain(level.profile, scoreAttack, random))

    private var plan: AiPlan? = null
    private var pieceKey: Long = -1
    private var timer = 0.0
    /** Inputs used on the current piece, so a stuck plan is dropped rather than repeated forever. */
    private var inputs = 0

    /** Advance by [seconds] of play time and press whatever is due. */
    fun update(game: Game, seconds: Double) {
        if (game.state != GameState.PLAYING) return
        val cur = game.current ?: return
        val key = keyOf(game, cur)
        if (key != pieceKey) {
            pieceKey = key
            plan = null
            inputs = 0
            timer = if (holdJustUsed) level.actionSeconds else level.thinkSeconds * jitter()
            holdJustUsed = false
            if (brain.wantsSurge(game)) game.activateSurge()
        }
        timer -= seconds
        var guard = 8
        while (timer <= 0.0 && guard-- > 0) {
            val piece = game.current ?: return
            if (keyOf(game, piece) != pieceKey) return
            val p = plan ?: brain.plan(game)?.also { plan = it } ?: return
            if (p.hold) {
                plan = null
                holdJustUsed = true
                game.hold()
                return
            }
            if (!step(game, piece, p.target)) {
                plan = null // route lost (gravity moved past it); think again at once
                if (++inputs > 60) { game.hardDrop(); return }
                continue
            }
            inputs++
            timer += level.actionSeconds * jitter()
        }
    }

    private var holdJustUsed = false

    private fun jitter(): Double = 0.8 + 0.4 * random.nextDouble()

    /** Press the next input towards [target]. Returns false if it can no longer be reached. */
    private fun step(game: Game, piece: ActivePiece, target: Placement): Boolean {
        val board = AiBoard.of(game.board)
        val path = PlacementSearch(board).path(piece, target) ?: return false
        if (path.all { it == AiInput.DOWN }) {
            game.hardDrop()
            return true
        }
        return when (path.first()) {
            AiInput.LEFT -> game.moveLeft()
            AiInput.RIGHT -> game.moveRight()
            AiInput.CW -> game.rotateCw()
            AiInput.CCW -> game.rotateCcw()
            AiInput.DOWN -> game.softDrop() || run { game.hardDrop(); true }
        }
    }

    private fun keyOf(game: Game, cur: ActivePiece): Long =
        game.piecesPlaced.toLong() * 64 + cur.type.ordinal * 8 + (if (game.canHold) 1 else 0)
}
