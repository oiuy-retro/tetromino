package com.oiuy.tetromino.game

/**
 * Presentation events the game emits for reactive visuals (the far background).
 * They never affect gameplay. More kinds can be added later (for example level up,
 * hold, T-spin, game over) without changing how they are delivered.
 */
sealed interface GameEvent {
    /** Rows were cleared, emitted when the line-clear animation starts. [lines] is 1 to 4. */
    data class LinesCleared(val lines: Int) : GameEvent
}

/** Small FIFO the game appends to and the UI drains once per frame. */
class GameEventQueue(private val capacity: Int = 16) {
    private val items = ArrayDeque<GameEvent>(capacity)

    fun push(event: GameEvent) {
        if (items.size >= capacity) items.removeFirst()
        items.addLast(event)
    }

    /** Remove and pass each pending event to [handler], oldest first. Allocation-free when empty. */
    inline fun drain(handler: (GameEvent) -> Unit) {
        while (true) handler(poll() ?: return)
    }

    fun poll(): GameEvent? = items.removeFirstOrNull()

    val size: Int get() = items.size
}
