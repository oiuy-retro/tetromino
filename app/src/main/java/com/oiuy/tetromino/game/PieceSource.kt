package com.oiuy.tetromino.game

import kotlin.random.Random

/** Where a game's pieces come from: the 7-bag, true random, or the hype assist wrapped round either. */
interface PieceSource {
    /** Deal the next piece. */
    fun next(): PieceType

    /** The next [count] pieces that [next] will deal, in order, without dealing them. */
    fun peek(count: Int): List<PieceType>

    /**
     * Called once by [Game] before it deals its first piece, for sources that look at the
     * board (the hype assist). Plain sources ignore it.
     */
    fun attach(game: Game) {}
}

/**
 * Classic: every piece is picked at random from the seven, on its own, with no bag. Runs of the
 * same piece and long waits for an I piece can happen, as on the earliest home versions.
 */
class TrueRandom(private val random: Random = Random.Default) : PieceSource {
    private val queue = ArrayDeque<PieceType>()

    private fun draw(): PieceType = PieceType.PLAYABLE[random.nextInt(PieceType.PLAYABLE.size)]

    override fun next(): PieceType = queue.removeFirstOrNull() ?: draw()

    override fun peek(count: Int): List<PieceType> {
        while (queue.size < count) queue.addLast(draw())
        return queue.take(count)
    }
}
