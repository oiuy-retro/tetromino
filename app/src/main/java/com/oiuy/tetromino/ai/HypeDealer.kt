package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.PieceSource
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.TSpin
import kotlin.random.Random

/**
 * Hype assist (Options > Hype mode): the CPU at the chosen level deals the player's pieces in
 * the order it thinks helps most.
 *
 * Pieces still come from the game's own source (the 7-bag, or true random in Classic), taken
 * seven at a time as a "bag". Each time a piece is dealt, the CPU imagines that piece placed
 * where it would put it, then picks the piece from the rest of the current bag that fits the
 * resulting board best and moves it to the front of Up next. So the first Up next piece is
 * always the one the player gets; the ones behind it can swap as the CPU plans again.
 *
 * The level sets how hard it tries:
 * - Low levels only sometimes pick the best piece of the bag, and otherwise leave the order alone.
 * - From level 12 it always deals each bag in its best order.
 * - From level 13 it sometimes ignores the bag and deals whichever of the seven pieces fits best,
 *   more often at each level, until level 20 ignores the bag entirely.
 */
class HypeDealer(
    private val inner: PieceSource,
    val level: AiLevel,
    /** Judge clears by points (single player, score attack) rather than garbage sent (battle). */
    scoreAttack: Boolean = true,
    private val random: Random = Random.Default,
    /** What the dealing aims for: T-spins, four-line clears, combos, or a balance (the default). */
    private val style: AssistStyle = AssistStyle.BALANCED,
) : PieceSource {
    private class Slot(val type: PieceType, val group: Int)

    private val queue = ArrayDeque<Slot>()
    private var nextGroup = 0
    private var game: Game? = null
    private val eval = AiEvaluator(level.profile.ambition, scoreAttack, style)

    /** Chance of moving the best piece of the bag to the front (the rest of the time, plain order). */
    val bestChance: Double = 0.3 + 0.7 * (level.ordinal / 11.0).coerceAtMost(1.0)

    /** Chance of ignoring the bag and dealing whichever of the seven pieces fits best. */
    val freeChance: Double = if (level.ordinal < 12) 0.0 else (level.ordinal - 11) / 8.0

    override fun attach(game: Game) {
        this.game = game
    }

    private fun fill(count: Int) {
        while (queue.size < count) {
            val group = nextGroup++
            repeat(GROUP) { queue.addLast(Slot(inner.next(), group)) }
        }
    }

    override fun peek(count: Int): List<PieceType> {
        fill(count + 1)
        return queue.take(count).map { it.type }
    }

    override fun next(): PieceType {
        fill(GROUP + 1)
        val dealt = queue.removeFirst().type
        replan(dealt)
        return dealt
    }

    /** Choose the piece that follows [dealt] and put it at the front of the queue. */
    private fun replan(dealt: PieceType) {
        val g = game ?: return
        fill(GROUP + 1)
        val chain = ChainState(g.backToBack, g.combo)
        val incoming = g.incomingGarbage
        // The board as it should look once the piece just dealt is in its best spot.
        val after = bestDrop(AiBoard.of(g.board), dealt, chain, incoming)?.second ?: return
        val free = freeChance > 0.0 && random.nextDouble() < freeChance
        if (free) {
            val best = bestOfAll(after, chain, incoming)
            // Take it out of the current bag if it is there, so the bag's other pieces still come.
            val group = queue.first { it.group != EXTRA }.group
            val i = queue.indexOfFirst { it.group == group && it.type == best }
            if (i >= 0) queue.addFirst(queue.removeAt(i)) else queue.addFirst(Slot(best, EXTRA))
            return
        }
        if (random.nextDouble() >= bestChance) return
        // The rest of the current bag: every queued piece in the same group as the front one.
        val group = queue.first { it.group != EXTRA }.group
        var bestIndex = -1
        var bestValue = Double.NEGATIVE_INFINITY
        val seen = HashSet<PieceType>()
        for ((i, slot) in queue.withIndex()) {
            if (slot.group != group && slot.group != EXTRA) continue
            if (!seen.add(slot.type)) continue
            val v = bestDrop(after, slot.type, chain, incoming)?.first ?: continue
            if (v > bestValue) { bestValue = v; bestIndex = i }
        }
        if (bestIndex > 0) queue.addFirst(queue.removeAt(bestIndex))
    }

    /** Whichever of the seven pieces does most for [board]. */
    internal fun bestOfAll(board: AiBoard, chain: ChainState = ChainState(), incoming: Int = 0): PieceType =
        PieceType.PLAYABLE.maxBy { bestDrop(board, it, chain, incoming)?.first ?: -1e9 }

    /** Best value of dropping [type] straight down anywhere on [board], and the board it leaves. */
    private fun bestDrop(board: AiBoard, type: PieceType, chain: ChainState, incoming: Int): Pair<Double, AiBoard>? {
        val height = board.heights().max()
        var best: Pair<Double, AiBoard>? = null
        for (rot in 0 until 4) {
            if (type == PieceType.O && rot > 0) break
            for (x in -2 until AiBoard.W) {
                var y = Game.SPAWN_TOP - 1
                if (!board.fits(type, rot, x, y)) continue
                while (board.fits(type, rot, x, y - 1)) y--
                val out = AiSim.lock(board, Placement(type, rot, x, y, false, TSpin.NONE))
                val (r, _) = eval.clear(out, chain, height, incoming)
                val v = r + eval.board(out.board, incoming)
                if (best == null || v > best.first) best = v to out.board
            }
        }
        // Straight drops never spin, so in T-spin style also try the T-spins a player could make.
        if (style == AssistStyle.TSPIN && type == PieceType.T) {
            for (p in PlacementSearch(board).search(AiBrain.spawnOf(type), true)) {
                if (p.tSpin == TSpin.NONE) continue
                val out = AiSim.lock(board, p)
                val (r, _) = eval.clear(out, chain, height, incoming)
                val v = r + eval.board(out.board, incoming)
                if (best == null || v > best.first) best = v to out.board
            }
        }
        return best
    }

    companion object {
        /** Pieces per bag. */
        const val GROUP = 7
        /** Group id of a piece dealt from outside the bag. */
        private const val EXTRA = -1
    }
}
