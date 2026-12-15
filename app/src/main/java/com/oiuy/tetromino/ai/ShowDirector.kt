package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.GameState
import kotlin.random.Random

/**
 * The home screen's CPU show, played over and over: pile up a messy stack of garbage, holes
 * and all, most of the way up the field; dig it back down; then go for an all clear, an empty
 * board. After the all clear (or if the stack gets out of hand on the way) it starts again.
 * It plays through an [AiPlayer] whose brain it swaps between pieces.
 */
class ShowDirector(
    level: AiProfile,
    random: Random = Random.Default,
    /** Rows of garbage to pile up before digging. */
    val pileHeight: Int = PILE_HEIGHT,
) {
    enum class Phase { PILE, DIG, ALL_CLEAR }

    var phase = Phase.PILE
        private set

    /** All clears made so far. */
    var allClears = 0
        private set

    private val pileBrain = AiBrain(level, scoreAttack = true, random = random, messGoal = pileHeight)
    private val digBrain = AiBrain(level, scoreAttack = true, random = random)
    private val clearBrain = AiBrain(level, scoreAttack = true, random = random, style = AssistStyle.FULL_CLEAR)

    val player = AiPlayer(level, scoreAttack = true, random = random, brain = pileBrain)

    /** Advance by [seconds]: pick the phase for the board as it stands, then play. */
    fun update(game: Game, seconds: Double) {
        if (game.state == GameState.PLAYING) choosePhase(game)
        player.update(game, seconds)
    }

    /** Feed every event of the game here, so an all clear is noticed. */
    fun onEvent(event: GameEvent) {
        if (event is GameEvent.LinesCleared && event.result?.perfectClear == true) {
            allClears++
            phase = Phase.PILE
            player.brain = pileBrain
        }
    }

    private fun choosePhase(game: Game) {
        val board = AiBoard.of(game.board)
        val h = board.heights()
        val maxH = h.max()
        var holes = 0
        for (x in 0 until AiBoard.W) for (y in 0 until h[x]) if ((board.rows[y] shr x) and 1 == 0) holes++
        phase = when (phase) {
            Phase.PILE -> if (maxH >= pileHeight) Phase.DIG else Phase.PILE
            Phase.DIG -> if (maxH <= ALL_CLEAR_FROM && holes == 0) Phase.ALL_CLEAR else Phase.DIG
            // An empty board without an all clear seen (say, a missed event) starts the pile again;
            // a stack that grows too far while chasing the all clear goes back to digging.
            Phase.ALL_CLEAR -> when {
                maxH == 0 -> Phase.PILE
                maxH > ALL_CLEAR_FROM + 4 || holes > 0 -> Phase.DIG
                else -> Phase.ALL_CLEAR
            }
        }
        player.brain = when (phase) {
            Phase.PILE -> pileBrain
            Phase.DIG -> digBrain
            Phase.ALL_CLEAR -> clearBrain
        }
    }

    companion object {
        /** Garbage is piled this many rows high (of 20) before digging starts. */
        const val PILE_HEIGHT = 14
        /** Digging hands over to the all-clear hunt once the stack is this low with no holes. */
        const val ALL_CLEAR_FROM = 4
    }
}
