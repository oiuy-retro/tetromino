package com.oiuy.tetromino.game

import kotlin.random.Random

enum class GameState { PLAYING, PAUSED, OVER }

/**
 * Pure-Kotlin Tetris Guideline game engine (no Android dependencies, fully unit-testable).
 * Time is advanced by [tick]; player inputs are the public action methods.
 */
class Game(
    val startLevel: Int = 1,
    random: Random = Random.Default,
    /**
     * Versus battle rules: clears send garbage rows (see [Attack]) and incoming rows rise from
     * the bottom. Off in single-player, where nothing here changes.
     */
    val garbageEnabled: Boolean = false,
    /** Picks the gap column of each incoming garbage batch. */
    private val garbageRandom: Random = Random.Default,
    /**
     * Accessibility aid (Options > One-hand rotation assist): when set, asked for the
     * orientation each new piece should appear in, with [current] already holding the piece at
     * its spawn position. Null, or a null answer, keeps the normal spawn orientation. The player
     * still moves and drops the piece, and can rotate it as usual. Skipped when the player has
     * a rotate buffered for the spawn, so their own choice wins.
     */
    private val spawnRotation: ((Game) -> Rotation?)? = null,
    /**
     * Where pieces come from. Null uses the guideline 7-bag drawn from [random]. Classic mode
     * passes [TrueRandom]; the hype assist wraps either one.
     */
    pieceSource: PieceSource? = null,
    /**
     * Surge (Options > Gameplay): clears charge a meter; [activateSurge] then slows gravity, and
     * every line cleared while the surge runs packs down at the bottom of the well instead of
     * vanishing. When the surge runs out, the next lock clears the whole packed pile at once as
     * one big clear. Off by default, where nothing here changes.
     */
    val surgeEnabled: Boolean = false,
) {
    companion object {
        const val WIDTH = 10
        const val VISIBLE_HEIGHT = 20
        /** 20 visible rows plus a 20-row hidden buffer above them. */
        const val HEIGHT = 40
        const val LOCK_DELAY = 0.5
        const val MAX_LOCK_RESETS = 15
        const val PREVIEW = 5
        /** Spawn puts the bounding box top row at y = 21, so pieces appear in rows 21-22 (1-based), just above the visible field. */
        const val SPAWN_TOP = 21
        /** Guideline soft drop: the piece falls at 20x the current gravity while soft drop is held. */
        const val SOFT_DROP_FACTOR = 20.0
        /**
         * Accessibility aid: the first sideways move of each piece lengthens the time spent on
         * its current row to this multiple of the level's normal time per row.
         */
        const val FIRST_SLIDE_DWELL = 2.0
        /** The extra time from [FIRST_SLIDE_DWELL] is never shorter than this, so it stays noticeable at high levels. */
        const val FIRST_SLIDE_GRACE_FLOOR = 0.5
        /** A rotate entered this many seconds before the next piece spawns is applied on spawn (IRS-style). */
        const val IRS_BUFFER = 0.12

        /** Lines cleared (outside a surge) that fill the surge meter from empty. */
        const val SURGE_LINES_TO_FILL = 12
        /** Length of a surge started on a full meter; a part-full meter gives its share. */
        const val SURGE_FULL_SECONDS = 20.0
        /** Least charge a surge can start with (a quarter of the meter). */
        const val SURGE_MIN_CHARGE = 0.25
        /** Gravity is this many times slower while a surge runs. */
        const val SURGE_GRAVITY_SLOWDOWN = 4.0
        /**
         * A surge ends at once when a lock leaves the stack this high (rows from the floor): the
         * packed pile clears there and then, with any new full rows, so the stack drops back down.
         */
        const val SURGE_SAFE_HEIGHT = 18

        /** Points (before the level multiplier) for a surge that clears [lines] packed lines at once. */
        fun surgePoints(lines: Int): Int = 50 * lines * lines

        fun entryDelaySeconds(rowsCleared: Int): Double = LineClearTiming.duration(rowsCleared)

        /** Extra seconds added to the current row after the first successful sideways move. */
        fun firstSlideExtraSeconds(level: Int): Double =
            maxOf(FIRST_SLIDE_GRACE_FLOOR, (FIRST_SLIDE_DWELL - 1.0) * Scoring.secondsPerRow(level))
    }

    private val bag: PieceSource = pieceSource ?: Bag(random)

    /** board[y][x] = piece colour type, or null. y = 0 is the bottom row. */
    val board: Array<Array<PieceType?>> = Array(HEIGHT) { arrayOfNulls<PieceType>(WIDTH) }

    var state = GameState.PLAYING
        private set
    var current: ActivePiece? = null
        private set
    var hold: PieceType? = null
        private set
    var canHold = true
        private set
    var score = 0L
        private set
    var lines = 0
        private set
    var level = startLevel
        private set
    /** -1 means no active combo. */
    var combo = -1
        private set
    var backToBack = false
        private set
    var lastClear: ClearResult? = null
        private set
    /** "block out" or "lock out" once the game is over. */
    var gameOverReason: String? = null
        private set
    var piecesPlaced = 0
        private set

    /** True while the player is holding a soft drop (slow downward drag). Cleared on spawn and pause. */
    var softDropping = false
        private set

    /**
     * Seconds accumulated towards the next gravity step. It is only negative right after the
     * first-slide grace has been applied (see [FIRST_SLIDE_DWELL]).
     */
    private var gravityTimer = 0.0
    private var lockTimer = 0.0
    private var lockResets = 0
    /** Lowest board row any cell of the current piece has reached (lock-reset bookkeeping). */
    private var lowestY = Int.MAX_VALUE
    /** True until the current piece's first successful sideways move. */
    private var firstSlideAvailable = true
    /**
     * Value of [gravityTimer] right after the first-slide grace was applied, while the piece is
     * still on that row; null otherwise. Drives the presentation-only [graceGlide].
     */
    private var graceGlideStart: Double? = null
    private var touchedGround = false
    private var lastMoveWasRotation = false
    private var lastKickIndex = 0
    /** Elapsed playing time, used only to expire the IRS rotate buffer. */
    private var gameTime = 0.0
    /** Clockwise if a rotate is waiting to be applied at the next spawn; null if none. */
    private var bufferedRotateCw: Boolean? = null
    private var bufferedRotateUntil = 0.0
    /** Incoming piece waiting for the line-clear entry delay to finish. */
    private var pendingSpawn: PieceType? = null
    /** Hold pressed during the entry delay (IHS-style): applied when the next piece appears. */
    private var bufferedHold = false
    /** Seconds left of the line-clear entry delay. 0 when none is running. */
    var entryDelayRemaining = 0.0
        private set
    /** Garbage batches waiting to rise, oldest first (rows per batch). Versus only. */
    private val incoming = ArrayDeque<Int>()
    /** Rows waiting to rise from the bottom (shown as a meter beside the field). */
    val incomingGarbage: Int get() = incoming.sum()
    /** Rows this game has sent that the match has not collected yet (see [takeOutgoingGarbage]). */
    private var outgoing = 0
    /** Total rows sent to the opponent this game, after cancelling incoming garbage. */
    var garbageSent = 0
        private set
    /** Total garbage rows that rose into this board. */
    var garbageReceived = 0
        private set
    /** Presentation events (line clears, ...) for reactive visuals. The UI drains these each frame. */
    val events = GameEventQueue()
    /** Set by [hardDrop] so [lock] knows not to report a plain [GameEvent.Locked]. */
    private var lockingFromHardDrop = false
    /** Level reached by the clear being scored; reported with that clear's [GameEvent.LinesCleared]. */
    private var pendingLevelUp: Int? = null

    /** Surge meter charge, 0 to 1, built up by clears while no surge runs. */
    var surgeCharge = 0.0
        private set
    /** True from [activateSurge] until the packed lines are cleared. */
    var surgeActive = false
        private set
    /** Seconds left of the running surge; at 0 the next lock clears the packed pile. */
    var surgeTimeLeft = 0.0
        private set
    /**
     * Lines packed at the bottom of the well by the running surge. They are always the bottom
     * rows of [board] (0 until packedRows), every one of them full.
     */
    var packedRows = 0
        private set

    /** What the surge meter shows: the charge, or while a surge runs, the time it has left. */
    val surgeMeter: Double
        get() = if (surgeActive) (surgeTimeLeft / SURGE_FULL_SECONDS).coerceIn(0.0, 1.0) else surgeCharge

    /** True when [activateSurge] would start a surge now. */
    val canSurge: Boolean
        get() = surgeEnabled && !surgeActive && state == GameState.PLAYING && surgeCharge >= SURGE_MIN_CHARGE - 1e-9

    /** True while a surge is running and has time left (lines pack instead of clearing). */
    val isSurging: Boolean get() = surgeActive && surgeTimeLeft > 0.0

    /**
     * Start a surge with the meter's charge: [SURGE_FULL_SECONDS] for a full meter, its share for
     * less. Returns false if there is not enough charge (see [canSurge]).
     */
    fun activateSurge(): Boolean {
        if (!canSurge) return false
        surgeActive = true
        surgeTimeLeft = surgeCharge.coerceAtMost(1.0) * SURGE_FULL_SECONDS
        surgeCharge = 0.0
        if (!softDropping) gravityTimer = gravityTimer.coerceAtMost(0.0)
        graceGlideStart = null
        events.push(GameEvent.SurgeStarted)
        return true
    }

    /** Seconds for one row of normal gravity at the current level, slower while a surge runs. */
    private fun rowSeconds(): Double =
        Scoring.secondsPerRow(level) * (if (isSurging) SURGE_GRAVITY_SLOWDOWN else 1.0)

    /** Presentation-only animation; null when no line-clear animation is playing. */
    var lineClearEffect: LineClearEffect? = null
        private set
    /** Presentation-only game-over collapse; set when the game ends, even on an empty stack. */
    var gameOverEffect: GameOverEffect? = null
        private set
    /** Presentation-only hard-drop slide and trail; null when none is playing. */
    var hardDropEffect: HardDropEffect? = null
        private set
    /** Line-clear effect waiting until the hard-drop slide finishes. */
    private var pendingLineClear: LineClearEffect? = null
    /** Board snapshot from before the hard drop was written, used while the piece is still sliding. */
    private var hardDropBoard: Array<Array<PieceType?>>? = null

    /** True while the hard-dropped piece is still visually travelling to its landing. */
    val isHardDropSliding: Boolean
        get() = hardDropEffect?.slideFinished == false

    /** True while the game-over collapse is still playing (not finished or skipped). */
    val isGameOverAnimating: Boolean
        get() = state == GameState.OVER && gameOverEffect?.finished == false

    val isAwaitingSpawn: Boolean get() = pendingSpawn != null

    /**
     * Board to draw: during a line-clear animation this is the uncollapsed stack (cleared rows
     * already empty, the stack above still in place). Otherwise it is the live board.
     */
    fun displayBoard(): Array<Array<PieceType?>> =
        lineClearEffect?.frozenBoard ?: hardDropBoard ?: board

    /** Packed surge lines at the bottom of [displayBoard] (during a hard-drop slide, as before the lock). */
    val shownPackedRows: Int
        get() = if (hardDropBoard != null && slidePackedRows >= 0) slidePackedRows else packedRows

    /** [packedRows] when the piece now sliding locked, or -1. */
    private var slidePackedRows = -1

    /**
     * Presentation only: how far (0 to 1 of a row) the active piece is drawn below its logical
     * row while the first-slide grace runs. Instead of sitting still on its row for the extra
     * time, the piece glides down evenly and reaches the next row exactly when gravity moves it
     * there. It is 0 when no grace is running, during soft drop, and whenever the row below is
     * blocked (so a piece is never drawn inside the stack). Collision, locking and scoring always
     * use the logical row.
     */
    val graceGlide: Double
        get() {
            val start = graceGlideStart ?: return 0.0
            val cur = current ?: return 0.0
            if (softDropping || !fits(cur.moved(0, -1))) return 0.0
            val span = rowSeconds() - start
            if (span <= 0.0) return 0.0
            return ((gravityTimer - start) / span).coerceIn(0.0, 1.0)
        }

    init {
        bag.attach(this)
        spawn(bag.next())
    }

    fun nextQueue(count: Int = PREVIEW): List<PieceType> = bag.peek(count)

    // ---------------------------------------------------------------- collision

    fun isOccupied(x: Int, y: Int): Boolean =
        x !in 0 until WIDTH || y < 0 || (y < HEIGHT && board[y][x] != null)

    fun fits(p: ActivePiece): Boolean = p.cells().none { isOccupied(it.x, it.y) }

    fun isGrounded(): Boolean = current?.let { !fits(it.moved(0, -1)) } ?: false

    fun ghost(): ActivePiece? {
        var g = current ?: return null
        while (fits(g.moved(0, -1))) g = g.moved(0, -1)
        return g
    }

    // ---------------------------------------------------------------- spawn / hold

    private fun spawnPosition(type: PieceType): ActivePiece {
        // I and O spawn centred; the 3-wide pieces spawn rounded to the left (columns 4-6, 1-based).
        val x = if (type == PieceType.O) 4 else 3
        return ActivePiece(type, Rotation.SPAWN, x, SPAWN_TOP)
    }

    private fun spawn(type: PieceType) {
        val p = spawnPosition(type)
        if (!fits(p)) {
            // Out of room while a surge has lines packed: the pile clears and play goes on.
            if (surgeActive && packedRows > 0) {
                rescueSurge(type)
                return
            }
            current = p
            endGame("block out")
            return
        }
        current = p
        var start = p
        val irsPending = bufferedRotateCw != null && gameTime <= bufferedRotateUntil
        if (spawnRotation != null && !irsPending) {
            val want = spawnRotation.invoke(this)
            if (want != null && want != p.rotation) {
                val turned = ActivePiece(p.type, want, p.x, p.y)
                if (fits(turned)) start = turned
            }
            current = start
        }
        // Guideline: the piece drops one row immediately on spawn if nothing is in the way.
        if (fits(start.moved(0, -1))) current = start.moved(0, -1)
        gravityTimer = 0.0
        lockTimer = 0.0
        lockResets = 0
        touchedGround = false
        lowestY = bottomOf(current!!)
        lastMoveWasRotation = false
        lastKickIndex = 0
        firstSlideAvailable = true
        graceGlideStart = null
        softDropping = false
        applyBufferedRotate()
    }

    /**
     * Apply a rotate that was entered shortly before this spawn (guideline IRS-style).
     * During a line-clear entry delay the buffer is held until spawn; otherwise it lasts
     * [IRS_BUFFER] seconds.
     */
    private fun applyBufferedRotate() {
        val cw = bufferedRotateCw ?: return
        bufferedRotateCw = null
        if (state == GameState.PLAYING && gameTime <= bufferedRotateUntil) applyRotate(cw)
    }

    private fun bufferRotate(clockwise: Boolean) {
        bufferedRotateCw = clockwise
        // A rotate typed during the entry delay is held until spawn, not subject to the 120 ms window.
        bufferedRotateUntil = if (pendingSpawn != null) Double.POSITIVE_INFINITY else gameTime + IRS_BUFFER
    }

    private fun bottomOf(p: ActivePiece): Int = p.cells().minOf { it.y }

    /** Hold: once per piece. Stores the current piece, or swaps it with the held one. */
    fun hold(): Boolean {
        if (state != GameState.PLAYING || !canHold) return false
        if (pendingSpawn != null) {
            // Initial Hold: remember the press and apply it when the next piece appears.
            bufferedHold = true
            events.push(GameEvent.Held)
            return true
        }
        val cur = current ?: return false
        val previous = hold
        hold = cur.type
        canHold = false
        events.push(GameEvent.Held)
        spawn(previous ?: bag.next())
        return true
    }

    // ---------------------------------------------------------------- movement

    /** Called after any successful move or rotation (extended placement lock-down, 15 resets). */
    private fun onPieceMoved() {
        val cur = current ?: return
        if (isGrounded()) touchedGround = true
        val bottom = bottomOf(cur)
        if (bottom < lowestY) {
            lowestY = bottom
            lockResets = 0
            lockTimer = 0.0
        } else if (touchedGround && lockResets < MAX_LOCK_RESETS) {
            lockResets++
            lockTimer = 0.0
        }
    }

    fun moveLeft(): Boolean = shift(-1)
    fun moveRight(): Boolean = shift(1)

    private fun shift(dx: Int): Boolean {
        if (state != GameState.PLAYING) return false
        val cur = current ?: return false
        val next = cur.moved(dx, 0)
        if (!fits(next)) return false
        current = next
        lastMoveWasRotation = false
        onPieceMoved()
        applyFirstSlideGrace()
        events.push(GameEvent.Moved)
        return true
    }

    /**
     * Hidden accessibility aid. The first successful sideways move of each piece keeps it on its
     * current row for [FIRST_SLIDE_DWELL] times the normal time per row, by pushing the gravity
     * timer back by one extra row-time, or at least [FIRST_SLIDE_GRACE_FLOOR] seconds. It is used
     * up even if it has no effect. While it runs, the piece is drawn gliding down to the next row
     * (see [graceGlide]).
     *
     * It cannot be used to stall a lock: it only changes the gravity timer, which is irrelevant
     * while the piece rests on something (it is skipped then), and it never touches the lock
     * timer or the 15-move reset counter. It does not apply during soft drop.
     */
    private fun applyFirstSlideGrace() {
        if (!firstSlideAvailable) return
        firstSlideAvailable = false
        if (softDropping || isGrounded()) return
        gravityTimer -= firstSlideExtraSeconds(level)
        graceGlideStart = gravityTimer
    }

    fun rotateCw(): Boolean = rotate(true)
    fun rotateCcw(): Boolean = rotate(false)

    fun rotate(clockwise: Boolean): Boolean {
        if (state != GameState.PLAYING) return false
        if (current == null) {
            bufferRotate(clockwise)
            return false
        }
        return applyRotate(clockwise)
    }

    private fun applyRotate(clockwise: Boolean): Boolean {
        val cur = current ?: return false
        val to = if (clockwise) cur.rotation.cw() else cur.rotation.ccw()
        val kicks = Srs.kicks(cur.type, cur.rotation, to)
        for ((i, k) in kicks.withIndex()) {
            val candidate = ActivePiece(cur.type, to, cur.x + k.x, cur.y + k.y)
            if (fits(candidate)) {
                current = candidate
                lastMoveWasRotation = true
                lastKickIndex = i
                onPieceMoved()
                events.push(GameEvent.Rotated)
                return true
            }
        }
        return false
    }

    /** One row of soft drop (1 point). Returns false if the piece is on the ground. */
    fun softDrop(): Boolean {
        if (state != GameState.PLAYING) return false
        if (!stepDown()) return false
        score += 1
        events.push(GameEvent.SoftDropped)
        return true
    }

    /**
     * Start or stop a held soft drop. While on, [tick] drops the piece at [SOFT_DROP_FACTOR] times
     * gravity (never slower than gravity itself), 1 point per row, and the normal lock delay still
     * applies on the ground.
     */
    fun setSoftDrop(active: Boolean) {
        if (state != GameState.PLAYING || current == null) { softDropping = false; return }
        if (active == softDropping) return
        softDropping = active
        if (active) {
            graceGlideStart = null
            // Keep any time already waited (so toggling cannot stall the piece) but do not
            // release a burst of rows: at most one row is due immediately.
            gravityTimer = gravityTimer.coerceIn(0.0, softDropInterval())
        }
    }

    private fun softDropInterval(): Double = Scoring.secondsPerRow(level) / SOFT_DROP_FACTOR

    /** Drop to the ghost position and lock immediately (2 points per row). */
    fun hardDrop() {
        if (state != GameState.PLAYING || current == null || pendingSpawn != null) return
        val start = current!!
        lockingFromHardDrop = true
        var rows = 0
        while (stepDown()) rows++
        score += 2L * rows
        val slide = if (rows > 0) HardDropTiming.create(start, rows) else null
        if (slide == null) events.push(GameEvent.HardDropLanded(0, current!!.cells()))
        lock(slide)
    }

    private fun stepDown(): Boolean {
        val cur = current ?: return false
        val next = cur.moved(0, -1)
        if (!fits(next)) return false
        current = next
        lastMoveWasRotation = false
        graceGlideStart = null
        if (bottomOf(next) < lowestY) {
            lowestY = bottomOf(next)
            lockResets = 0
            lockTimer = 0.0
        }
        return true
    }

    // ---------------------------------------------------------------- time

    /**
     * Pause a playing game. Auto-pause when the app goes to the background uses this too.
     * If the game is already over, the collapse is skipped so the Game Over screen is
     * usable at once. The state stays [GameState.OVER]; auto-pause never applies after
     * the game has ended.
     */
    fun pause() {
        if (state == GameState.PLAYING) {
            state = GameState.PAUSED
            softDropping = false
        } else if (state == GameState.OVER) {
            skipGameOverAnimation()
        }
    }

    fun resume() {
        if (state == GameState.PAUSED) state = GameState.PLAYING
    }

    /** Jump the game-over collapse to the end so the Game Over screen is usable at once. */
    fun skipGameOverAnimation() {
        gameOverEffect?.skip()
    }

    /**
     * The Restart/Menu overlay is derived from state, not from a one-shot UI event:
     * the game is over and the collapse has finished or been skipped.
     */
    val showGameOverMenu: Boolean
        get() = state == GameState.OVER && (gameOverEffect == null || gameOverEffect!!.finished)

    /**
     * Set when a genuine ON_PAUSE or ON_STOP arrives while the game is over
     * and the collapse is still running. A later ON_RESUME then skips only if
     * this is set, so a replayed ON_RESUME from re-adding a lifecycle observer
     * does not cancel a normal-play collapse.
     */
    var leftForegroundDuringGameOver: Boolean = false
        private set

    /**
     * The app is leaving the foreground (ON_PAUSE or ON_STOP).
     * A playing game pauses. An ended game with a collapse still running is
     * skipped so the Game Over menu does not depend on the frame loop resuming.
     */
    fun onLeaveForeground() {
        when (state) {
            GameState.PLAYING -> pause()
            GameState.OVER -> {
                if (gameOverEffect != null && !gameOverEffect!!.finished) {
                    leftForegroundDuringGameOver = true
                    skipGameOverAnimation()
                }
            }
            GameState.PAUSED -> {}
        }
    }

    /**
     * The app has come back (ON_RESUME). A paused game stays paused (the Pause
     * screen handles Resume). The collapse is finished only if we already saw a
     * genuine leave while it was running — not on every resume, and not when a
     * LifecycleEventObserver is added and replays ON_RESUME up to the current state.
     */
    fun onEnterForeground() {
        if (state == GameState.OVER && leftForegroundDuringGameOver) {
            skipGameOverAnimation()
        }
    }

    /** Advance the game by [seconds] of real time: entry delay, gravity, and lock delay. */
    fun tick(seconds: Double) {
        if (state == GameState.OVER) {
            gameOverEffect?.let { it.elapsed += seconds }
            return
        }
        if (state != GameState.PLAYING) return
        gameTime += seconds
        if (surgeActive) surgeTimeLeft = (surgeTimeLeft - seconds).coerceAtLeast(0.0)
        val leftover = advanceHardDrop(seconds)
        if (isHardDropSliding) return
        tickAfterHardDropSlide(leftover ?: seconds)
    }

    /**
     * Advance the hard-drop slide and trail. If the slide just finished, starts the
     * line-clear animation or the next spawn and returns leftover time from this tick
     * to apply to that next phase. Otherwise returns null (the caller should return)
     * or [seconds] when no slide was in progress.
     */
    private fun advanceHardDrop(seconds: Double): Double? {
        val drop = hardDropEffect ?: return seconds
        if (!drop.slideFinished) {
            drop.elapsed += seconds
            if (!drop.slideFinished) return null
            val leftover = (drop.elapsed - drop.duration).coerceAtLeast(0.0)
            onHardDropSlideFinished()
            if (drop.trailFinished) hardDropEffect = null
            return leftover
        }
        drop.elapsed += seconds
        if (drop.trailFinished) hardDropEffect = null
        return seconds
    }

    private fun onHardDropSlideFinished() {
        hardDropBoard = null
        slidePackedRows = -1
        hardDropEffect?.let { h ->
            events.push(GameEvent.HardDropLanded(h.rows, h.startCells.map { Cell(it.x, it.y - h.rows) }))
        }
        val held = pendingLineClear
        if (held != null) {
            pendingLineClear = null
            startLineClear(held)
        } else if (pendingSpawn != null) {
            finishEntryDelay()
        }
    }

    private fun tickAfterHardDropSlide(seconds: Double) {
        if (seconds < 0.0) return
        if (pendingSpawn != null) {
            entryDelayRemaining -= seconds
            lineClearEffect?.let { it.elapsed += seconds }
            if (entryDelayRemaining <= 0.0) finishEntryDelay()
            return
        }
        if (current == null) return
        // Every piece uses the same interval, so every piece falls at the same cells per second.
        val soft = softDropping
        val interval = if (soft) softDropInterval() else rowSeconds()
        if (soft && gravityTimer < 0.0) gravityTimer = 0.0
        gravityTimer += seconds
        var guard = HEIGHT
        while (gravityTimer >= interval && guard-- > 0) {
            if (!stepDown()) { gravityTimer = 0.0; break }
            if (soft) { score += 1; events.push(GameEvent.SoftDropped) }
            gravityTimer -= interval
        }
        if (isGrounded()) {
            touchedGround = true
            lockTimer += seconds
            if (lockTimer >= LOCK_DELAY || lockResets >= MAX_LOCK_RESETS) lock()
        } else {
            lockTimer = 0.0
        }
    }

    // ---------------------------------------------------------------- locking & scoring

    /** 3-corner T-spin check; must run before the piece is written into the board. */
    fun detectTSpin(): TSpin {
        val cur = current ?: return TSpin.NONE
        if (cur.type != PieceType.T || !lastMoveWasRotation) return TSpin.NONE
        // Corners of the 3x3 box as (column, row), row 0 = top.
        fun occ(c: Int, r: Int) = isOccupied(cur.x + c, cur.y - r)
        val corners = listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2)
        val filled = corners.count { (c, r) -> occ(c, r) }
        if (filled < 3) return TSpin.NONE
        val front = when (cur.rotation) {
            Rotation.SPAWN -> listOf(0 to 0, 2 to 0)
            Rotation.RIGHT -> listOf(2 to 0, 2 to 2)
            Rotation.TWO -> listOf(0 to 2, 2 to 2)
            Rotation.LEFT -> listOf(0 to 0, 0 to 2)
        }
        val frontFilled = front.all { (c, r) -> occ(c, r) }
        // The last SRS kick test (e.g. the TST / "fin" kick) upgrades a mini to a full T-spin.
        return if (frontFilled || lastKickIndex == 4) TSpin.FULL else TSpin.MINI
    }

    private fun lock(slide: HardDropEffect? = null) {
        val fromHardDrop = lockingFromHardDrop
        lockingFromHardDrop = false
        val cur = current ?: return
        val tSpin = detectTSpin()
        val snapshot = if (slide != null) Array(HEIGHT) { y -> board[y].copyOf() } else null
        slidePackedRows = if (slide != null) packedRows else -1
        for (c in cur.cells()) board[c.y][c.x] = cur.type
        // A hard drop reports its own landing (HardDropLanded) when the slide ends.
        if (!fromHardDrop) events.push(GameEvent.Locked)
        piecesPlaced++
        current = null
        graceGlideStart = null
        softDropping = false
        // Lock out: the whole piece locked above the visible playfield. During a surge with lines
        // packed, the pile clears instead and play goes on.
        val lockedOut = cur.cells().all { it.y >= VISIBLE_HEIGHT }
        if (lockedOut && !(surgeActive && packedRows > 0)) {
            endGame("lock out")
            return
        }
        val fullRows = (0 until HEIGHT).filter { y -> board[y].all { it != null } }
        if (surgeActive) {
            // Reaching the top ends the surge at once: the pile clears now, not on a later lock.
            // (Packing moves rows without lowering anything, so the height is known already.)
            val newFull = fullRows.filter { it >= packedRows }
            val topped = lockedOut ||
                (stackHeight() >= SURGE_SAFE_HEIGHT && (packedRows > 0 || newFull.isNotEmpty()))
            if (surgeTimeLeft > 0.0 && !topped) {
                lockDuringSurge(newFull, slide, snapshot)
                return
            }
            // The surge has run out or hit the top: this lock clears the packed pile with any
            // new full rows.
            surgeActive = false
            surgeTimeLeft = 0.0
        }
        val surgeRelease = packedRows > 0
        packedRows = 0
        if (fullRows.isNotEmpty()) {
            clearRows(fullRows, if (surgeRelease) TSpin.NONE else tSpin, surgeRelease, slide, snapshot)
        } else {
            applyScore(0, tSpin)
            if (tSpin != TSpin.NONE) {
                val rows = cur.cells().map { it.y }
                lastClear?.let { events.push(GameEvent.TSpinScored(it, (rows.min() + rows.max()) / 2.0 + 0.5)) }
            }
            canHold = true
            // A lock that clears nothing lets waiting garbage rise before the next piece.
            if (incoming.isNotEmpty() && !riseGarbage()) return
            if (slide != null) {
                hardDropEffect = slide
                hardDropBoard = snapshot
                pendingSpawn = bag.next()
            } else {
                spawn(bag.next())
            }
        }
    }

    /** Rows from the floor up to the highest filled cell. */
    private fun stackHeight(): Int =
        ((HEIGHT - 1 downTo 0).firstOrNull { y -> board[y].any { it != null } } ?: -1) + 1

    /**
     * Clear [fullRows] (a normal clear, or with [surgeRelease] the packed pile as one surge
     * clear), score it, send garbage, and line up [next] (or the next from the bag, drawn once
     * the rows are gone) to spawn after the clear.
     */
    private fun clearRows(
        fullRows: List<Int>,
        tSpin: TSpin,
        surgeRelease: Boolean,
        slide: HardDropEffect?,
        snapshot: Array<Array<PieceType?>>?,
        next: PieceType? = null,
    ) {
        val cleared = fullRows.size
        val full = fullRows.toSet()
        val falling = fullRows.flatMap { y ->
            (0 until WIDTH).map { x -> FallingBlock(x, y, board[y][x]!!) }
        }
        val frozen = Array(HEIGHT) { y ->
            Array(WIDTH) { x -> if (y in full) null else board[y][x] }
        }
        collapseFullRows(full)
        applyScore(cleared, tSpin, surgeRelease)
        if (surgeEnabled && !surgeRelease) {
            surgeCharge = (surgeCharge + cleared.toDouble() / SURGE_LINES_TO_FILL).coerceAtMost(1.0)
        }
        lastClear?.let { sendGarbage(Attack.rowsSent(it)) }
        canHold = true
        pendingSpawn = next ?: bag.next()
        val timing = if (surgeRelease) LineClearTiming.surgeDuration(cleared) else null
        val effect = LineClearTiming.create(falling, frozen, cleared, timing).copy(
            result = lastClear,
            centerRow = fullRows.average() + 0.5,
        )
        if (slide != null) {
            hardDropEffect = slide
            hardDropBoard = snapshot
            pendingLineClear = effect
        } else {
            startLineClear(effect)
        }
    }

    /**
     * The next piece [next] has no room to appear while a surge has lines packed: rather than
     * ending the game, the surge ends and its pile clears at once, then [next] spawns after it.
     */
    private fun rescueSurge(next: PieceType) {
        surgeActive = false
        surgeTimeLeft = 0.0
        val fullRows = (0 until HEIGHT).filter { y -> board[y].all { it != null } }
        packedRows = 0
        clearRows(fullRows, TSpin.NONE, true, null, null, next)
    }

    /**
     * A lock while a surge runs. Full rows [newFull] (never the packed ones) do not vanish: they
     * move to the very bottom of the well, under the packed pile, and everything that sat below
     * them rises to make room, so the stack above keeps its place. No points, combo, back-to-back
     * or garbage until the surge ends; waiting garbage holds off too.
     */
    private fun lockDuringSurge(newFull: List<Int>, slide: HardDropEffect?, snapshot: Array<Array<PieceType?>>?) {
        canHold = true
        if (newFull.isEmpty()) {
            if (slide != null) {
                hardDropEffect = slide
                hardDropBoard = snapshot
                pendingSpawn = bag.next()
            } else {
                spawn(bag.next())
            }
            return
        }
        val n = newFull.size
        val full = newFull.toSet()
        val falling = newFull.flatMap { y -> (0 until WIDTH).map { x -> FallingBlock(x, y, board[y][x]!!) } }
        val frozen = Array(HEIGHT) { y -> Array(WIDTH) { x -> if (y in full) null else board[y][x] } }
        // Where each block ends up: a remaining row rises by the number of packed rows above it;
        // the new packed rows come up from under the floor.
        val settling = buildList {
            for (y in 0 until HEIGHT) {
                if (y in full) continue
                val rise = newFull.count { it > y }
                for (x in 0 until WIDTH) board[y][x]?.let { add(SettlingBlock(x, y, -rise, it)) }
            }
            newFull.forEachIndexed { i, y ->
                for (x in 0 until WIDTH) add(SettlingBlock(x, i - n, -n, board[y][x]!!))
            }
        }
        val packed = newFull.map { board[it] }
        val rest = (0 until HEIGHT).filter { it !in full }.map { board[it] }
        for (i in 0 until n) board[i] = packed[i]
        for ((j, row) in rest.withIndex()) board[n + j] = row
        packedRows += n
        pendingSpawn = bag.next()
        val effect = LineClearTiming.create(falling, frozen, n).copy(
            settling = settling,
            centerRow = newFull.average() + 0.5,
            packed = true,
        )
        if (slide != null) {
            hardDropEffect = slide
            hardDropBoard = snapshot
            pendingLineClear = effect
        } else {
            startLineClear(effect)
        }
    }

    // ---------------------------------------------------------------- versus garbage

    /**
     * Garbage from the opponent: [rows] grey rows with one gap, which rise after this game's
     * next lock that clears nothing. Clears made before then cancel it first.
     */
    fun receiveGarbage(rows: Int) {
        if (!garbageEnabled || rows <= 0 || state == GameState.OVER) return
        incoming.addLast(rows)
    }

    /** Rows sent since the last call, for the match to pass to the opponent. */
    fun takeOutgoingGarbage(): Int {
        val rows = outgoing
        outgoing = 0
        return rows
    }

    /** A clear's attack first cancels waiting garbage; whatever is left goes to the opponent. */
    private fun sendGarbage(attack: Int) {
        if (!garbageEnabled || attack <= 0) return
        var left = attack
        while (left > 0 && incoming.isNotEmpty()) {
            val first = incoming.removeFirst()
            if (first > left) { incoming.addFirst(first - left); left = 0 } else left -= first
        }
        if (left > 0) {
            outgoing += left
            garbageSent += left
            events.push(GameEvent.GarbageSent(left))
        }
    }

    /**
     * Push the stack up by up to [Attack.MAX_RISE_PER_LOCK] rows of waiting garbage. Each batch
     * has one gap column. Returns false if the stack was pushed out of the top (game over).
     */
    private fun riseGarbage(): Boolean {
        var budget = Attack.MAX_RISE_PER_LOCK
        var risen = 0
        while (budget > 0 && incoming.isNotEmpty()) {
            val batch = incoming.removeFirst()
            val rows = minOf(batch, budget)
            if (batch > rows) incoming.addFirst(batch - rows)
            budget -= rows
            val gap = garbageRandom.nextInt(WIDTH)
            for (y in HEIGHT - rows until HEIGHT) {
                if (board[y].any { it != null }) {
                    endGame("top out")
                    return false
                }
            }
            for (y in HEIGHT - 1 downTo rows) board[y] = board[y - rows]
            for (y in 0 until rows) board[y] = Array(WIDTH) { x -> if (x == gap) null else PieceType.G }
            risen += rows
        }
        if (risen > 0) {
            garbageReceived += risen
            events.push(GameEvent.GarbageRisen(risen))
        }
        return true
    }

    private fun startLineClear(effect: LineClearEffect) {
        lineClearEffect = effect
        entryDelayRemaining = effect.duration
        if (effect.packed) {
            events.push(GameEvent.SurgePacked(effect.rowsCleared, packedRows, effect.centerRow))
            return
        }
        events.push(GameEvent.LinesCleared(effect.rowsCleared, effect.result, effect.centerRow))
        pendingLevelUp?.let { events.push(GameEvent.LevelUp(it)) }
        pendingLevelUp = null
    }

    private fun finishEntryDelay() {
        entryDelayRemaining = 0.0
        lineClearEffect = null
        val type = pendingSpawn ?: return
        pendingSpawn = null
        if (bufferedHold && canHold) {
            bufferedHold = false
            val previous = hold
            hold = type
            canHold = false
            spawn(previous ?: bag.next())
        } else {
            bufferedHold = false
            spawn(type)
        }
    }

    /** Remove full rows from the logical board. The stack above drops immediately. */
    private fun collapseFullRows(full: Set<Int>) {
        var write = 0
        for (y in 0 until HEIGHT) {
            if (y in full) continue
            if (write != y) board[write] = board[y]
            write++
        }
        for (y in write until HEIGHT) board[y] = arrayOfNulls(WIDTH)
    }

    private fun applyScore(cleared: Int, tSpin: TSpin, surge: Boolean = false) {
        val lvl = level // level before the clear
        var action = if (surge) surgePoints(cleared) else Scoring.baseLineScore(cleared, tSpin)
        var b2bApplied = false
        if (cleared > 0) {
            if (if (surge) cleared >= 4 else Scoring.isDifficult(cleared, tSpin)) {
                if (backToBack) { action = action * 3 / 2; b2bApplied = true }
                backToBack = true
            } else {
                backToBack = false
            }
            combo++
        } else {
            combo = -1
        }
        var points = action * lvl
        if (combo > 0) points += 50 * combo * lvl
        val perfect = cleared > 0 && board.all { row -> row.all { it == null } }
        if (perfect) points += Scoring.perfectClearBonus(cleared.coerceAtMost(4), b2bApplied && cleared >= 4) * lvl
        score += points
        lines += cleared
        level = startLevel + lines / 10
        if (level > lvl) pendingLevelUp = level
        lastClear = if (cleared > 0 || tSpin != TSpin.NONE)
            ClearResult(cleared, tSpin, b2bApplied, combo.coerceAtLeast(0), perfect, points, surge)
        else lastClear
    }

    private fun endGame(reason: String) {
        if (state != GameState.OVER) events.push(GameEvent.GameOver)
        state = GameState.OVER
        gameOverReason = reason
        softDropping = false
        clearHardDropPresentation()
        val extra = current?.cells()?.map { it to current!!.type } ?: emptyList()
        gameOverEffect = GameOverCollapse.create(board, extra)
    }

    /**
     * Versus: this side won. The game stops and the stack leaves out of the top, top row first
     * (see [GameOverCollapse.createVictory]). [state] becomes [GameState.OVER] so the board
     * freezes like a finished game; [won] tells the two endings apart.
     */
    fun endAsWinner() {
        if (state == GameState.OVER) return
        events.push(GameEvent.Won)
        state = GameState.OVER
        gameOverReason = "win"
        won = true
        softDropping = false
        clearHardDropPresentation()
        lineClearEffect = null
        val extra = current?.cells()?.map { it to current!!.type } ?: emptyList()
        gameOverEffect = GameOverCollapse.createVictory(board, extra)
    }

    /** Versus: this side lost without topping out (score attack ran out of time). Plays the usual collapse. */
    fun endAsLoser(reason: String) {
        if (state == GameState.OVER) return
        lineClearEffect = null
        endGame(reason)
    }

    /** True once [endAsWinner] ended this game. */
    var won = false
        private set

    private fun clearHardDropPresentation() {
        hardDropEffect = null
        hardDropBoard = null
        pendingLineClear = null
    }

    // ---------------------------------------------------------------- test helpers

    /** Replace the active piece (tests only). */
    internal fun debugSetCurrent(p: ActivePiece, rotated: Boolean = false, kick: Int = 0) {
        current = p; lastMoveWasRotation = rotated; lastKickIndex = kick; lockResets = 0; lowestY = bottomOf(p); lockTimer = 0.0; touchedGround = false
        firstSlideAvailable = true; gravityTimer = 0.0; graceGlideStart = null
        cancelEntryDelay()
    }
    internal fun debugSetLevel(l: Int) { level = l }
    /** Tests only: set the surge meter's charge. */
    internal fun debugSetSurgeCharge(c: Double) { surgeCharge = c }
    internal fun debugSetSurgeTime(t: Double) { surgeTimeLeft = t }
    private fun cancelEntryDelay() {
        pendingSpawn = null
        pendingLevelUp = null
        bufferedHold = false
        lineClearEffect = null
        entryDelayRemaining = 0.0
        clearHardDropPresentation()
    }
    /** Tests only: drop the active piece without spawning the next, so IRS can be queued. */
    internal fun debugDespawn() { current = null; softDropping = false; cancelEntryDelay() }
    /** Tests only: spawn [type] through the real spawn path (applies a fresh IRS buffer). */
    internal fun debugSpawn(type: PieceType) { spawn(type) }
    /** Tests only: end the game as [reason] without changing the board. */
    internal fun debugEndGame(reason: String = "block out") { endGame(reason) }
}
