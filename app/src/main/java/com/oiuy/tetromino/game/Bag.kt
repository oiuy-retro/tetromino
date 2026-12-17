package com.oiuy.tetromino.game

import kotlin.random.Random

/**
 * Guideline "Random Generator": deals all seven tetrominoes in a random order, then reshuffles.
 * Keeps a look-ahead queue so the next-piece preview can show any number of upcoming pieces.
 */
class Bag(private val random: Random = Random.Default) : PieceSource {
    private val queue = ArrayDeque<PieceType>()

    private fun refill() {
        val bag = PieceType.PLAYABLE.toMutableList()
        bag.shuffle(random)
        queue.addAll(bag)
    }

    override fun next(): PieceType {
        if (queue.isEmpty()) refill()
        return queue.removeFirst()
    }

    override fun peek(count: Int): List<PieceType> {
        while (queue.size < count) refill()
        return queue.take(count)
    }
}
