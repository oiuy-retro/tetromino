package com.oiuy.tetromino.ui

import kotlin.random.Random

/**
 * Which [TileStyle] each level uses in one game. Made once when a game starts and kept for
 * the whole game, so the styles never change under you except when the level goes up.
 */
class TileStyleOrder private constructor(private val order: List<TileStyle>) {

    /** Style for [level] (1 and up). Repeats after the last style. */
    fun styleFor(level: Int): TileStyle = order[Math.floorMod(level - 1, order.size)]

    /** Every level uses the same style. */
    val isFixed: Boolean get() = order.size == 1

    companion object {
        /** Every style once, in a random order, then repeating. No style comes twice in a row. */
        fun shuffled(random: Random = Random.Default): TileStyleOrder =
            TileStyleOrder(TileStyle.entries.shuffled(random))

        /** The same style on every level. */
        fun fixed(style: TileStyle): TileStyleOrder = TileStyleOrder(listOf(style))

        /** The styles in their listed order, phosphor first. */
        val inOrder: TileStyleOrder = TileStyleOrder(TileStyle.entries.toList())

        /** The order for a new game: [fixed] when the player picked a style, else [shuffled]. */
        fun forNewGame(chosen: TileStyle?, random: Random = Random.Default): TileStyleOrder =
            if (chosen != null) fixed(chosen) else shuffled(random)
    }
}
