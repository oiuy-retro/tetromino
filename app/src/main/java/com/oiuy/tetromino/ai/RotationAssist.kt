package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.Rotation
import kotlin.random.Random

/**
 * One-hand rotation assist: the CPU player at the chosen level picks the orientation each new
 * piece appears in, so a player using one hand only has to slide and drop it.
 *
 * It thinks like that CPU level (the same board sense and the same rate of slips, so a weaker
 * level gives weaker help) but only plans what a one-handed player can do with the piece: no
 * hold, and straight drops rather than tucks or spins. It only turns the piece; where the piece
 * goes is still up to the player, and a tap still rotates it as usual.
 */
class RotationAssist(
    profile: AiProfile,
    /** Judge clears by points (single player, score attack) rather than garbage sent (battle). */
    scoreAttack: Boolean = true,
    random: Random = Random.Default,
    /** What the assist aims for: T-spins, four-line clears, combos, or a balance (the default). */
    style: AssistStyle = AssistStyle.BALANCED,
) {
    constructor(
        level: AiLevel,
        scoreAttack: Boolean = true,
        random: Random = Random.Default,
        style: AssistStyle = AssistStyle.BALANCED,
    ) : this(level.profile, scoreAttack, random, style)

    // The assist judges the player's own board only, as it always has (no awareness of the match).
    private val brain = AiBrain(
        profile.copy(usesHold = false, usesSoftDrop = false, awareness = 0.0),
        scoreAttack,
        random,
        style,
    )

    /** The orientation for [game]'s piece that has just appeared, or null to leave it as it is. */
    fun rotationFor(game: Game): Rotation? {
        val cur = game.current ?: return null
        if (cur.type == PieceType.O) return null
        val plan = brain.plan(game) ?: return null
        return simplest(cur.type, Rotation.entries[plan.target.rot])
    }

    companion object {
        /**
         * I, S and Z look the same turned half way round, so use the first of each pair: the
         * piece then only ever appears flat or upright, never shifted by a row inside its box.
         */
        fun simplest(type: PieceType, rot: Rotation): Rotation = when (type) {
            PieceType.I, PieceType.S, PieceType.Z -> Rotation.entries[rot.ordinal % 2]
            else -> rot
        }
    }
}
