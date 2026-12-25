package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game

/**
 * Extra worth a [Consideration] gives one way of locking a piece, on top of the board and the
 * clear. A power-up sitting in a row, for one, could make clearing that row worth more (or less).
 */
fun interface LockBonus {
    fun value(out: LockOutcome): Double
}

/**
 * How the CPU means to play the next piece, worked out from the [Situation]. Every field has a
 * neutral value, and neutral tactics play exactly as the CPU did before it looked around.
 */
data class Tactics(
    /** Scales the profile's ambition (building wells for four-line clears and T-spins). */
    val ambitionScale: Double = 1.0,
    /** Added to the ambition after scaling, for when big clears are needed to catch up. */
    val ambitionBoost: Double = 0.0,
    /** Scales the worth of the garbage a clear sends (battle). */
    val attackWeight: Double = 1.0,
    /** Scales the fear of a high stack. */
    val safety: Double = 1.0,
    /** Rows the opponent has left before garbage finishes it, or null when that does not apply. */
    val killRoom: Int? = null,
    /** Worth of a clear that sends at least [killRoom] rows past what is waiting for the CPU. */
    val killBonus: Double = 0.0,
    /**
     * Keeps track of waiting garbage the way the game handles it: a clear's garbage cancels it
     * first, and a lock that clears nothing makes it rise. With this on, the CPU sees that a lock
     * which clears nothing can push its stack out of the top, and that a clear now keeps the
     * garbage down. Off, waiting garbage only counts as extra stack height, as before.
     */
    val watchGarbage: Boolean = false,
    /** Extra worth for particular locks, from considerations such as power-ups. */
    val bonuses: List<LockBonus> = emptyList(),
) {
    companion object {
        val NEUTRAL = Tactics()
    }
}

/**
 * Something else the CPU can do besides placing a piece: start a surge now, and later, use a
 * power-up it holds. [worth] says how good doing it now would be (0 or less: not now).
 */
interface SpecialAction {
    val name: String
    fun worth(s: Situation, t: Tactics): Double
    /** Do it. Returns false if it could not be done after all. */
    fun perform(game: Game): Boolean
}

/**
 * One thing the CPU pays attention to. Each consideration reads the [Situation] and adjusts the
 * [Tactics] (how much to attack, how safe to play, whether to cash in), and may offer
 * [SpecialAction]s. A power-up system adds its own: one that knows what each power-up does,
 * shapes the tactics while a power-up runs (play safer under a negative one, push harder under a
 * positive one), adds [LockBonus]es to take or avoid power-ups on the board, and offers using
 * one the CPU holds as a [SpecialAction] whose worth depends on the moment.
 *
 * [awareness] is the CPU's level of attention, 0 to 1 (see [AiProfile.awareness]): at 0 it
 * notices nothing and plays as it always did.
 */
interface Consideration {
    fun shape(s: Situation, t: Tactics, awareness: Double): Tactics = t
    fun actions(s: Situation, game: Game, awareness: Double): List<SpecialAction> = emptyList()
}

/** Puts the considerations together for one piece. */
class Tactician(
    val awareness: Double,
    val considerations: List<Consideration> = DEFAULTS,
) {

    fun tactics(s: Situation): Tactics {
        if (awareness <= 0.0) return Tactics.NEUTRAL
        var t = Tactics.NEUTRAL
        for (c in considerations) t = c.shape(s, t, awareness)
        return t
    }

    /** The best special action worth doing now, or null. */
    fun bestAction(s: Situation, game: Game, t: Tactics): SpecialAction? {
        if (awareness <= 0.0) return null
        var best: SpecialAction? = null
        var bestWorth = 0.0
        for (c in considerations) for (a in c.actions(s, game, awareness)) {
            val w = a.worth(s, t)
            if (w > bestWorth) { best = a; bestWorth = w }
        }
        return best
    }

    companion object {
        val DEFAULTS: List<Consideration> = listOf(GarbageThreat, OpponentPressure, ScoreRace, SurgeTiming)
    }
}

/** Own danger from the garbage waiting under the stack (battle; harmless elsewhere). */
object GarbageThreat : Consideration {
    override fun shape(s: Situation, t: Tactics, awareness: Double): Tactics =
        t.copy(watchGarbage = awareness >= WATCH_AWARENESS)

    /** Levels below this attention let rising garbage surprise them, as before. */
    const val WATCH_AWARENESS = 0.25
}

/**
 * Battle: watch the opponent. The closer its stack is to the top, the more garbage sent now is
 * worth, and a clear that sends enough to finish it is worth most of all. While it surges,
 * garbage sent to it only waits, so there is no rush: build for a bigger clear instead.
 */
object OpponentPressure : Consideration {
    override fun shape(s: Situation, t: Tactics, awareness: Double): Tactics {
        if (s.mode != MatchMode.BATTLE) return t
        val opp = s.opponent ?: return t
        if (!opp.alive) return t
        if (opp.surging) return t.copy(ambitionScale = t.ambitionScale * (1.0 + 0.3 * awareness))
        val danger = ((opp.stackHeight + opp.incoming - 8) / 8.0).coerceIn(0.0, 1.0)
        return t.copy(
            attackWeight = t.attackWeight * (1.0 + PRESSURE * awareness * danger),
            killRoom = opp.room,
            killBonus = KILL_BONUS * awareness,
        )
    }

    /** How much more garbage is worth with the opponent near the top (0.6: up to 60% more). */
    const val PRESSURE = 0.6
    /** Worth of a clear that can finish the opponent, about as much as ten rows sent. */
    const val KILL_BONUS = 40.0
}

/**
 * Score attack: keep an eye on the scores in the last stretch. With a lead, a top-out would
 * throw the match away, so play safer; behind in the last minute, go for bigger clears.
 */
object ScoreRace : Consideration {
    override fun shape(s: Situation, t: Tactics, awareness: Double): Tactics {
        if (s.mode != MatchMode.SCORE_ATTACK) return t
        val opp = s.opponent ?: return t
        val time = s.timeLeft ?: return t
        val lead = s.self.score - opp.score
        val scale = maxOf(2000.0, 0.15 * (s.self.score + opp.score))
        val margin = (lead / scale).coerceIn(-1.0, 1.0)
        return when {
            margin > 0 -> t.copy(safety = t.safety * (1.0 + LEAD_CARE * awareness * margin))
            time < CATCH_UP_SECONDS -> t.copy(ambitionBoost = t.ambitionBoost + CATCH_UP * awareness * -margin)
            else -> t
        }
    }

    /** How much safer a clear lead makes it play (0.5: half as wary again of a high stack). */
    const val LEAD_CARE = 0.5
    /** How much ambition it adds when well behind near the end. */
    const val CATCH_UP = 0.4
    /** Seconds left from which a CPU that is behind starts going for bigger clears. */
    const val CATCH_UP_SECONDS = 60.0
}

/** Offers a surge when one can start (the brain still starts one in a panic on its own). */
object SurgeTiming : Consideration {
    override fun actions(s: Situation, game: Game, awareness: Double): List<SpecialAction> =
        if (game.canSurge) listOf(SurgeAction) else emptyList()
}

/**
 * Starting a surge, chosen for the moment rather than as soon as the meter is full.
 *
 * - Score attack: the packed lines only score when the surge ends, so never start one that would
 *   still be running when the clock runs out. Near the end, use whatever charge is left while
 *   there is time for it, since unused charge is worth nothing.
 * - Battle: with garbage waiting, a surge holds it off and its big clear cancels it. With the
 *   opponent near the top, hold the surge back: a surge sends nothing until it ends, and steady
 *   garbage now is what finishes it. Otherwise use a full meter.
 */
object SurgeAction : SpecialAction {
    override val name = "surge"

    override fun worth(s: Situation, t: Tactics): Double {
        val charge = s.self.surgeCharge
        val full = charge >= 1.0 - 1e-9
        return when (s.mode) {
            MatchMode.SCORE_ATTACK -> {
                val time = s.timeLeft ?: return if (full) 1.0 else 0.0
                when {
                    time < charge * Game.SURGE_FULL_SECONDS + END_MARGIN -> 0.0
                    full -> 1.0
                    time < Game.SURGE_FULL_SECONDS + LAST_CHANCE -> 0.5
                    else -> 0.0
                }
            }
            MatchMode.BATTLE -> {
                val opp = s.opponent
                when {
                    s.self.incoming >= DEFEND_ROWS && charge >= DEFEND_CHARGE -> 1.0
                    opp != null && opp.alive && !opp.surging && opp.room <= HOLD_ROOM -> 0.0
                    full -> 1.0
                    else -> 0.0
                }
            }
            MatchMode.SOLO -> if (full) 1.0 else 0.0
        }
    }

    override fun perform(game: Game): Boolean = game.activateSurge()

    /** Seconds after a surge ends that its pile needs to clear before the clock runs out. */
    const val END_MARGIN = 4.0
    /** Score attack: with less than a full surge plus this many seconds left, use any charge. */
    const val LAST_CHANCE = 10.0
    /** Battle: garbage rows waiting that make a surge worth starting early, to hold them off. */
    const val DEFEND_ROWS = 6
    /** Battle: least charge (as a share of a full meter) for a surge started to hold garbage off. */
    const val DEFEND_CHARGE = 0.5
    /** Battle: opponent rows left at or under which the CPU keeps attacking instead of surging. */
    const val HOLD_ROOM = 6
}
