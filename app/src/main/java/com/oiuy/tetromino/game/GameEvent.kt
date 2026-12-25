package com.oiuy.tetromino.game

/**
 * Presentation events the game emits for reactive visuals, haptics and sound (the far
 * background, score popups, vibration, soundscapes). They never affect gameplay.
 */
sealed interface GameEvent {
    /**
     * Rows were cleared, emitted when the line-clear animation starts. [lines] is 1 to 4, or
     * more when a surge clears its packed pile ([ClearResult.surge]).
     * [result] is the scoring of that lock (null only in old call sites and tests), and
     * [centerRow] is the middle of the cleared rows in board rows (y-up, cell centres at n + 0.5).
     */
    data class LinesCleared(
        val lines: Int,
        val result: ClearResult? = null,
        val centerRow: Double = 10.0,
    ) : GameEvent {
        /** How big the clear feels, from [ClearStrength]. */
        val strength: Float get() = result?.let { ClearStrength.of(it) } ?: ClearStrength.forLines(lines)
    }

    /** A surge started (see [Game.activateSurge]). */
    data object SurgeStarted : GameEvent

    /**
     * During a surge, [lines] full rows were packed at the bottom instead of clearing; the pile
     * now holds [total] lines. Emitted when the packing animation starts.
     */
    data class SurgePacked(val lines: Int, val total: Int, val centerRow: Double = 10.0) : GameEvent

    /** The active piece moved one column sideways. */
    data object Moved : GameEvent

    /** The active piece went down one row by soft drop (held or a single step). */
    data object SoftDropped : GameEvent

    /** A piece locked by itself (gravity or soft drop). Hard drops report [HardDropLanded] instead. */
    data object Locked : GameEvent

    /** Hold swapped the active piece. */
    data object Held : GameEvent

    /** A clear raised the level to [level]. Emitted straight after that clear's [LinesCleared]. */
    data class LevelUp(val level: Int) : GameEvent

    /** The game ended (block out or lock out). */
    data object GameOver : GameEvent

    /** Versus: this side won the match; its stack flies out of the top. */
    data object Won : GameEvent

    /** A T-spin that scored without clearing a row. [centerRow] is the piece's middle row. */
    data class TSpinScored(val result: ClearResult, val centerRow: Double) : GameEvent

    /** Versus: a clear sent [rows] garbage rows to the opponent (after cancelling incoming rows). */
    data class GarbageSent(val rows: Int) : GameEvent

    /** Versus: [rows] garbage rows rose from the bottom of this board. */
    data class GarbageRisen(val rows: Int) : GameEvent

    /** The active piece rotated (including a buffered rotate applied at spawn). */
    data object Rotated : GameEvent

    /**
     * A hard-dropped piece reached its landing (end of the slide). [rows] is the distance and
     * [cells] are where the piece's blocks came to rest (board rows, y-up), before any clear.
     */
    data class HardDropLanded(val rows: Int, val cells: List<Cell> = emptyList()) : GameEvent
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
