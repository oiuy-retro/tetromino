package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.ActivePiece
import com.oiuy.tetromino.game.Attack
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
    /**
     * What it pays attention to. A power-up system adds its own [Consideration] to
     * [Tactician.DEFAULTS].
     */
    considerations: List<Consideration> = Tactician.DEFAULTS,
) {
    constructor(level: AiLevel, scoreAttack: Boolean, random: Random = Random.Default) :
        this(level.profile, scoreAttack, random)

    private val eval = AiEvaluator(level.ambition, scoreAttack, style)

    /** Turns what the CPU sees around it into how it plays (see [AiProfile.awareness]). */
    val tactician = Tactician(if (messGoal > 0) 0.0 else level.awareness, considerations)

    /** The tactics the last [plan] played by. */
    var tactics: Tactics = Tactics.NEUTRAL
        private set

    /**
     * Choose the plan for [game]'s current piece, or null if there is no piece. [situation] is
     * the match around it (the other board, the clock); without one the CPU plays as if alone.
     */
    fun plan(game: Game, situation: Situation? = null): AiPlan? {
        val cur = game.current ?: return null
        // A panic surge lasts until its pile clears; while it runs, lines come before anything.
        if (!game.surgeActive) panicSurge = false
        eval.linesFirst = panicSurge && game.isSurging
        tactics = if (tactician.awareness > 0.0) tactician.tactics(situation ?: Situation.solo(game)) else Tactics.NEUTRAL
        eval.tactics = tactics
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
            out += AiPlan(hold, p, lockValue(out1, board.surging, chain, height, incoming, next))
        }
    }

    /**
     * Worth of the lock [out]: its clear, then the board it leaves (or the best follow-up with
     * [next] on that board). Waiting garbage ([waiting] rows) is counted as extra stack height.
     * With [Tactics.watchGarbage] the CPU also follows what the game will do with it: a lock
     * that clears nothing lets up to [Attack.MAX_RISE_PER_LOCK] rows rise at once (fatal if that
     * leaves no room for the next piece), while a clear holds them down and its garbage cancels
     * them.
     */
    private fun lockValue(
        out: LockOutcome,
        surging: Boolean,
        chain: ChainState,
        height: Int,
        waiting: Int,
        next: PieceType?,
    ): Double {
        val (r, chain1) = eval.clear(out, chain, height, waiting)
        if (out.lockOut) return r + eval.board(out.board, waiting)
        var left = waiting
        if (tactics.watchGarbage && waiting > 0) {
            if (out.lines == 0 && !surging && !out.release) {
                // Nothing cleared, so the waiting garbage rises now. If that leaves no room for
                // the next piece to appear, this lock loses the game.
                if (riseBlocksSpawn(out.board, minOf(waiting, Attack.MAX_RISE_PER_LOCK))) {
                    return r - TOPPED_OUT
                }
            } else if (!out.packed) {
                // The clear's garbage cancels what is waiting first.
                left = (waiting - eval.lastAttack).coerceAtLeast(0)
            }
        }
        return r + if (next != null) {
            bestFollowUp(out.board, next, chain1, left)
        } else {
            eval.board(out.board, left)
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
                val v = lockValue(out, board.surging, chain, height, incoming, null)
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
    fun wantsSurge(game: Game, situation: Situation? = null): Boolean =
        chooseAction(game, situation) === SurgeAction

    /**
     * Anything besides placing the piece to do as a new piece appears: a surge (see
     * [wantsSurge]) and, once they exist, power-ups offered by a [Consideration]. A panic surge
     * comes first at every level. Below [SURGE_AWARENESS] the CPU surges on a full meter, or
     * early with plenty of garbage waiting; above it the [Tactician] judges the moment (see
     * [SurgeAction]).
     */
    fun chooseAction(game: Game, situation: Situation? = null): SpecialAction? {
        if (game.canSurge && inDanger(game)) {
            panicSurge = true
            return SurgeAction
        }
        if (game.canSurge) panicSurge = false
        if (tactician.awareness >= SURGE_AWARENESS) {
            val s = situation ?: Situation.solo(game)
            return tactician.bestAction(s, game, tactician.tactics(s))
        }
        if (!game.canSurge) return null
        if (game.surgeCharge >= 1.0 - 1e-9) return SurgeAction
        val early = game.garbageEnabled && game.incomingGarbage >= 6 && game.surgeCharge >= 0.5
        return if (early) SurgeAction else null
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

        /** Awareness from which the CPU picks its moment to surge (see [SurgeAction]). */
        const val SURGE_AWARENESS = 0.3

        /** Worth of being pushed out of the top: as bad as it gets, short of locking out. */
        const val TOPPED_OUT = 5_000.0

        /** Columns new pieces appear in (all of them span 3 to 6 at most). */
        private const val SPAWN_COLUMNS = 0b0001111000

        /**
         * Whether [rows] rows of garbage rising under [board] would leave new pieces no room to
         * appear. Rising pushes every row up by [rows], so the rows that end up where pieces
         * appear are the ones that many rows lower today.
         */
        fun riseBlocksSpawn(board: AiBoard, rows: Int): Boolean {
            val top = Game.SPAWN_TOP
            val a = if (top - 1 - rows >= 0) board.rows[top - 1 - rows] else 0
            val b = if (top - rows >= 0) board.rows[top - rows] else 0
            return (a or b) and SPAWN_COLUMNS != 0
        }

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

    /**
     * Advance by [seconds] of play time and press whatever is due. [context] is the match being
     * played (the other board, the clock), or null when playing alone.
     */
    fun update(game: Game, seconds: Double, context: MatchContext? = null) {
        if (game.state != GameState.PLAYING) return
        val cur = game.current ?: return
        val key = keyOf(game, cur)
        if (key != pieceKey) {
            pieceKey = key
            plan = null
            inputs = 0
            timer = if (holdJustUsed) level.actionSeconds else level.thinkSeconds * jitter()
            holdJustUsed = false
            brain.chooseAction(game, context?.situationFor(game))?.perform(game)
        }
        timer -= seconds
        var guard = 8
        while (timer <= 0.0 && guard-- > 0) {
            val piece = game.current ?: return
            if (keyOf(game, piece) != pieceKey) return
            val p = plan ?: brain.plan(game, context?.situationFor(game))?.also { plan = it } ?: return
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
