package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState

/** What kind of game the CPU is playing, as far as its choices go. */
enum class MatchMode {
    /** Playing alone (the home screen, the assists): nothing but its own board matters. */
    SOLO,
    /** Versus battle: clears send garbage, first to top out loses. */
    BATTLE,
    /** Versus score attack: a race against the clock, topping out loses. */
    SCORE_ATTACK,
}

/**
 * Something going on in the match that is not part of the board itself, such as a power-up
 * that is running. Nothing makes these yet; the type is here so a power-up system can tell the
 * CPU what is happening, and a [Consideration] can decide what it means for its play.
 */
data class ActiveEffect(
    /** Which effect, as the power-up system names it. */
    val id: String,
    /** True when it affects the CPU's own side, false when it affects the opponent. */
    val onSelf: Boolean,
    /** True when it helps the side it affects, false when it hinders it. */
    val helpful: Boolean,
    /** Seconds it has left, or null when it lasts until something uses it up. */
    val secondsLeft: Double? = null,
)

/**
 * One side of the match as the CPU sees it: the stack, garbage on its way, the surge meter and
 * the score. Taken from a [Game] at the moment a decision is made.
 */
data class SideView(
    /** Height of the tallest column (rows from the floor). */
    val stackHeight: Int,
    /** Garbage rows waiting to rise into this board. */
    val incoming: Int,
    /** Covered empty cells (each needs digging out). */
    val holes: Int,
    val surgeCharge: Double,
    /** A surge is running: this side's lines pack and garbage sent to it waits. */
    val surging: Boolean,
    val packedRows: Int,
    val score: Long,
    /** Still playing. */
    val alive: Boolean,
) {
    /**
     * Rows left before garbage could push this side out: the stack plus what is waiting, short
     * of the rows a new piece appears in. Small numbers mean one more attack may finish it.
     */
    val room: Int get() = DEATH_HEIGHT - stackHeight - incoming

    companion object {
        /** A stack this high blocks where new pieces appear. */
        const val DEATH_HEIGHT = Game.VISIBLE_HEIGHT

        fun of(game: Game): SideView {
            val board = AiBoard.of(game)
            val h = board.heights()
            var max = 0
            var holes = 0
            for (x in 0 until AiBoard.W) {
                if (h[x] > max) max = h[x]
                for (y in 0 until h[x]) if ((board.rows[y] shr x) and 1 == 0) holes++
            }
            return SideView(
                stackHeight = max,
                incoming = game.incomingGarbage,
                holes = holes,
                surgeCharge = game.surgeCharge,
                surging = game.isSurging,
                packedRows = game.packedRows,
                score = game.score,
                alive = game.state != GameState.OVER,
            )
        }

    }
}

/**
 * Everything the CPU knows about the match when it picks a move: its own side, the opponent's
 * (if there is one), the clock and anything else going on. Built fresh for each piece.
 */
data class Situation(
    val mode: MatchMode,
    val self: SideView,
    val opponent: SideView? = null,
    /** Score attack: seconds left on the clock. */
    val timeLeft: Double? = null,
    /** Running effects such as power-ups (none exist yet). */
    val effects: List<ActiveEffect> = emptyList(),
) {
    companion object {
        /** [game] played on its own, with no opponent and no clock. */
        fun solo(game: Game) = Situation(MatchMode.SOLO, SideView.of(game))
    }
}

/**
 * Where a [Situation] comes from: the match the CPU plays in. A match passes one to
 * [AiPlayer.update] so the CPU can see the other board and the clock.
 */
fun interface MatchContext {
    fun situationFor(game: Game): Situation
}
