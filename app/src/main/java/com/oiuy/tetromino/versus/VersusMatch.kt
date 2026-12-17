package com.oiuy.tetromino.versus

import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AssistStyle
import com.oiuy.tetromino.ai.AiPlayer
import com.oiuy.tetromino.ai.AiProfile
import com.oiuy.tetromino.ai.RotationAssist
import com.oiuy.tetromino.ai.HypeDealer
import com.oiuy.tetromino.ai.MatchContext
import com.oiuy.tetromino.ai.MatchMode
import com.oiuy.tetromino.ai.SideView
import com.oiuy.tetromino.ai.Situation
import com.oiuy.tetromino.game.Bag
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import kotlin.random.Random

/** The two ways to play against the computer. */
enum class VersusRules(val label: String, val description: String) {
    BATTLE(
        "Classic battle",
        "Clear lines to send grey garbage rows to the other side. First to top out loses.",
    ),
    SCORE_ATTACK(
        "Score attack",
        "Two minutes, same pieces for both. Higher score wins, and topping out loses.",
    );

    companion object {
        fun fromName(name: String?): VersusRules = entries.firstOrNull { it.name == name } ?: BATTLE
    }
}

enum class VersusResult { WIN, LOSS, DRAW }

/**
 * One match of the player against the computer. Both sides get the same piece order. The
 * match runs a short countdown, then ticks both games, lets the computer press its inputs,
 * passes garbage between the boards (battle) and keeps the clock (score attack), and decides
 * the winner. Pure Kotlin, so a whole match can be played in a unit test.
 */
class VersusMatch(
    val rules: VersusRules,
    val aiLevel: AiLevel,
    startLevel: Int = 1,
    seed: Long = Random.Default.nextLong(),
    /** Plays the player's side too, for tests (null in a real match). */
    private val autoPlayer: AiPlayer? = null,
    /** How the CPU plays; tests can pass a stronger profile than the levels offer. */
    cpuProfile: AiProfile = aiLevel.profile,
    /** One-hand rotation assist for the player's side, or null when it is off. */
    assist: AiLevel? = null,
    /**
     * Hype mode for the player's side, or null when it is off. It reorders the player's pieces
     * only, so in score attack the two sides no longer get exactly the same order.
     */
    hype: AiLevel? = null,
    /** What the player's rotation assist and hype mode aim for; the CPU itself is unchanged. */
    assistStyle: AssistStyle = AssistStyle.BALANCED,
    /** Surge (Options > Gameplay) for both sides; the CPU starts its own surges. */
    surge: Boolean = false,
) {
    private val battle = rules == VersusRules.BATTLE
    private val rotationAssist = assist?.let { RotationAssist(it, rules == VersusRules.SCORE_ATTACK, style = assistStyle) }
    val player = Game(
        startLevel, Random(seed), battle, Random(seed xor 0x5A5A5A5AL),
        spawnRotation = rotationAssist?.let { a -> { g: Game -> a.rotationFor(g) } },
        pieceSource = hype?.let { HypeDealer(Bag(Random(seed)), it, rules == VersusRules.SCORE_ATTACK, Random(seed + 11), assistStyle) },
        surgeEnabled = surge,
    )
    val cpu = Game(startLevel, Random(seed), battle, Random(seed xor 0x3C3C3C3CL), surgeEnabled = surge)
    private val ai = AiPlayer(cpuProfile, rules == VersusRules.SCORE_ATTACK, Random(seed + 7))

    /** What either computer side sees of the match: both boards, and the clock in score attack. */
    private val context = MatchContext { g ->
        val other = if (g === cpu) player else cpu
        Situation(
            if (battle) MatchMode.BATTLE else MatchMode.SCORE_ATTACK,
            SideView.of(g),
            SideView.of(other),
            if (battle) null else timeLeft,
        )
    }

    /** Seconds of "3, 2, 1" left before play starts. */
    var countdown = COUNTDOWN_SECONDS
        private set
    /** Score attack: seconds left on the clock. */
    var timeLeft = SCORE_ATTACK_SECONDS
        private set
    var result: VersusResult? = null
        private set
    /** Why the match ended, for the result screen. */
    var resultReason = ""
        private set
    private var sinceResult = 0.0

    val isCountingDown: Boolean get() = countdown > 0.0
    val isPaused: Boolean get() = player.state == GameState.PAUSED

    /**
     * The result screen shows once the match is decided and both boards' end animations (the
     * loser's collapse, the winner's stack flying out of the top) have had a moment to play (a
     * tap skips them, see [skipToResult]).
     */
    val showResult: Boolean
        get() {
            if (result == null) return false
            if (skipped) return true
            if (sinceResult >= MAX_RESULT_WAIT) return true
            // Both animations play out, then the boards stay on screen a moment before the result.
            val remaining = maxOf(remainingAnimation(player), remainingAnimation(cpu))
            return sinceResult >= RESULT_DELAY && remaining <= -END_HOLD
        }

    /** Seconds until [game]'s end animation finishes (negative once it has). */
    private fun remainingAnimation(game: Game): Double {
        val e = game.gameOverEffect ?: return -END_HOLD
        return e.duration - e.elapsed
    }

    private var skipped = false

    /** True once a tap may skip the ending: not at first, since the finger is often still busy playing. */
    val canSkipEnding: Boolean get() = result != null && sinceResult >= SKIP_LOCKOUT

    fun pause() = player.pause()
    fun resume() = player.resume()

    /** Jump to the result screen. Ignored just after the match is decided, see [canSkipEnding]. */
    fun skipToResult() {
        if (!canSkipEnding) return
        player.skipGameOverAnimation()
        cpu.skipGameOverAnimation()
        skipped = true
    }

    fun tick(seconds: Double) {
        if (player.state == GameState.PAUSED) return
        var dt = seconds
        if (result != null) {
            sinceResult += dt
            // Only the game-over collapses still move; everything else is frozen.
            if (player.state == GameState.OVER) player.tick(dt)
            if (cpu.state == GameState.OVER) cpu.tick(dt)
            return
        }
        if (countdown > 0.0) {
            countdown -= dt
            if (countdown > 0.0) return
            dt = -countdown
            countdown = 0.0
        }
        if (rules == VersusRules.SCORE_ATTACK) {
            dt = minOf(dt, timeLeft)
            timeLeft -= dt
        }
        autoPlayer?.update(player, dt, context)
        player.tick(dt)
        ai.update(cpu, dt, context)
        cpu.tick(dt)
        if (battle) {
            cpu.receiveGarbage(player.takeOutgoingGarbage())
            player.receiveGarbage(cpu.takeOutgoingGarbage())
        }
        decide()
    }

    private fun decide() {
        val playerOut = player.state == GameState.OVER
        val cpuOut = cpu.state == GameState.OVER
        when {
            playerOut && cpuOut -> finish(VersusResult.DRAW, "Both topped out")
            playerOut -> finish(VersusResult.LOSS, "You topped out")
            cpuOut -> finish(VersusResult.WIN, "The CPU topped out")
            rules == VersusRules.SCORE_ATTACK && timeLeft <= 0.0 -> when {
                player.score > cpu.score -> finish(VersusResult.WIN, "Time's up")
                player.score < cpu.score -> finish(VersusResult.LOSS, "Time's up")
                else -> finish(VersusResult.DRAW, "Time's up, same score")
            }
        }
    }

    private fun finish(r: VersusResult, reason: String) {
        result = r
        resultReason = reason
        sinceResult = 0.0
        player.setSoftDrop(false)
        // The winner's stack flies out of the top; the loser's falls out of the bottom (a side
        // that topped out is already collapsing). A draw collapses both.
        val timeUp = rules == VersusRules.SCORE_ATTACK && timeLeft <= 0.0
        val loserReason = if (timeUp) "time up" else "match lost"
        when (r) {
            VersusResult.WIN -> { player.endAsWinner(); cpu.endAsLoser(loserReason) }
            VersusResult.LOSS -> { cpu.endAsWinner(); player.endAsLoser(loserReason) }
            VersusResult.DRAW -> { player.endAsLoser(loserReason); cpu.endAsLoser(loserReason) }
        }
    }

    companion object {
        const val COUNTDOWN_SECONDS = 3.0
        const val SCORE_ATTACK_SECONDS = 120.0
        /** Shortest time after the match is decided before the result screen, so the end can be seen. */
        const val RESULT_DELAY = 1.5
        /** How long the finished boards stay on screen after both end animations. */
        const val END_HOLD = 0.6
        /** Taps are ignored this long after the match is decided, so play taps don't skip the ending. */
        const val SKIP_LOCKOUT = 1.2
        /** Longest wait for the end animations before the result screen shows anyway. */
        const val MAX_RESULT_WAIT = 5.0
    }
}
