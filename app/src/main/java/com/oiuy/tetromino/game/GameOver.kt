package com.oiuy.tetromino.game

import kotlin.math.min
import kotlin.math.sqrt

/**
 * A group of cells that leaves the board together at game over. It starts as a 4-connected
 * group of same-colour cells. When sections lock each other in place, they are merged into
 * one section that keeps each cell's own colour ([cellTypes]) and falls as a unit.
 */
data class GameOverSection(
    val id: Int,
    val type: PieceType,
    val cells: List<Cell>,
    /** Per-cell colours of a merged section. Empty for a plain single-colour section. */
    val cellTypes: Map<Cell, PieceType> = emptyMap(),
    /** How many original colour sections were merged into this one (1 = not merged). */
    val mergedCount: Int = 1,
) {
    val merged: Boolean get() = mergedCount > 1

    /** [cells] for quick look-ups, such as whether a neighbour is in the section too. */
    val cellSet: Set<Cell> by lazy(LazyThreadSafetyMode.NONE) { cells.toHashSet() }

    /** Colour of [cell]: its own colour in a merged section, otherwise [type]. */
    fun typeAt(cell: Cell): PieceType = cellTypes[cell] ?: type

    val leftmost: Int get() = cells.minOf { it.x }
    val bottom: Int get() = cells.minOf { it.y }
    val top: Int get() = cells.maxOf { it.y }
}

enum class GameOverDropKind {
    /** A single colour section falling on its own. */
    FALL,
    /** Sections that were stuck on each other, merged and falling together. */
    MERGED,
}

/** One section scheduled to leave the board, starting at [startTime] seconds. */
data class GameOverDrop(
    val section: GameOverSection,
    val startTime: Double,
    val kind: GameOverDropKind = GameOverDropKind.FALL,
)

/**
 * One step of the collapse: the one section that falls next. [merged] is true when it was
 * built by merging sections that were stuck on each other.
 */
data class GameOverStep(
    val sections: List<GameOverSection>,
    val merged: Boolean,
)

/**
 * Presentation-only game-over animation. The floor is gone; sections fall off the
 * bottom with gravity-like acceleration, one at a time from left to right, waiting
 * when another remaining section blocks the path under them. Sections that are stuck
 * on each other are merged, flash briefly, and then fall together.
 *
 * [elapsed] is advanced by [Game.tick] while the game is over and not frozen
 * (pause or background), and a tap can jump it to [duration].
 */
data class GameOverEffect(
    val sections: List<GameOverSection>,
    val drops: List<GameOverDrop>,
    val stagger: Double,
    val duration: Double,
    val accel: Double,
    var elapsed: Double = 0.0,
    /**
     * Null for the game-over collapse (sections fall out of the bottom). For the versus victory
     * animation it is the board row the plan was mirrored about: sections hold mirrored cells,
     * so the same planning sends them out of the top, top row first. Use [boardY] and
     * [displayY] to turn a section cell back into the real board.
     */
    val mirror: Int? = null,
) {
    val finished: Boolean get() = elapsed >= duration - 1e-12

    /** True for the victory animation, where the blocks leave through the top. */
    val upward: Boolean get() = mirror != null

    /** The real board row of a section cell. */
    fun boardY(cell: Cell): Int = mirror?.let { it - cell.y } ?: cell.y

    /** Real visual row of the bottom of [cell] while [drop] moves (y-up, y = 0 is the bottom row). */
    fun displayY(cell: Cell, drop: GameOverDrop): Double =
        mirror?.let { it - visualY(cell, drop) } ?: visualY(cell, drop)

    fun hasStarted(drop: GameOverDrop): Boolean = elapsed >= drop.startTime - 1e-12

    fun timeFalling(drop: GameOverDrop): Double = (elapsed - drop.startTime).coerceAtLeast(0.0)

    /** Downward travel in cells after [drop] has started. */
    fun dropDistance(drop: GameOverDrop): Double {
        val t = timeFalling(drop)
        if (t <= 0.0) return 0.0
        return 0.5 * accel * t * t
    }

    /** Visual row of the bottom of [cell] (board coordinates, y-up). */
    fun visualY(cell: Cell, drop: GameOverDrop): Double = cell.y - dropDistance(drop)

    /**
     * 0 until the overlay starts fading in, 1 when the animation is finished
     * (or skipped). Buttons should wait until this is 1.
     */
    fun overlayAlpha(): Float {
        if (finished) return 1f
        val fade = GameOverTiming.OVERLAY_FADE.coerceAtMost(duration)
        if (fade <= 0.0) return 0f
        val start = (duration - fade).coerceAtLeast(0.0)
        if (elapsed <= start) return 0f
        return ((elapsed - start) / fade).coerceIn(0.0, 1.0).toFloat()
    }

    /**
     * 0..1 flash on a merged section during the short beat before it falls, so the
     * player can see the stuck colours join. 0 for plain sections and outside the beat.
     */
    fun mergeFlash(drop: GameOverDrop): Float {
        if (drop.kind != GameOverDropKind.MERGED) return 0f
        val beat = GameOverTiming.MERGE_BEAT
        if (beat <= 0.0) return 0f
        val into = elapsed - (drop.startTime - beat)
        if (into <= 0.0 || elapsed >= drop.startTime) return 0f
        val p = (into / beat).coerceIn(0.0, 1.0)
        // Rise quickly, hold, then ease off just as the section lets go.
        return (if (p < 0.3) p / 0.3 else 1.0 - 0.5 * ((p - 0.3) / 0.7)).toFloat()
    }

    fun skip() { elapsed = duration }
}

object GameOverTiming {
    /** Brief beat after the floor opens, before the first section starts. */
    const val FLOOR_DELAY = 0.12
    /** Preferred delay between successive sections, in seconds (60–120 ms range). */
    const val TARGET_STAGGER = 0.08
    /** A full board should finish in at most this long, including the last fall. */
    const val MAX_TOTAL = 2.8
    /** Downward acceleration in cells per second squared. */
    const val ACCEL = 85.0
    /** A cell is treated as off-screen once its bottom edge reaches this row. */
    const val OFFSCREEN_Y = -10.0
    /** Short pause (with a flash) before a merged section falls, so the join is visible. */
    const val MERGE_BEAT = 0.14
    /** The game-over overlay fades in over this window at the end. */
    const val OVERLAY_FADE = 0.40

    /** Seconds for a cell whose bottom starts at row [startY] to reach [OFFSCREEN_Y]. */
    fun fallTime(startY: Int): Double {
        val distance = (startY - OFFSCREEN_Y).toDouble()
        if (distance <= 0.0) return 0.0
        return sqrt(2.0 * distance / ACCEL)
    }
}

/**
 * Builds the game-over collapse: 4-connected same-colour sections and the
 * left-to-right, blocking-aware drop schedule.
 *
 * The board stores only a colour ([PieceType]) per cell, not a locked-piece id,
 * so sections are same-colour 4-connected regions. Two touching pieces of the
 * same type therefore fall as one section.
 *
 * When no section can fall because they hold each other up (for example a T hooked
 * under a J that is hooked under the T), exactly the sections in that ring are merged
 * and fall together. A section that merely rests on the ring is not pulled in; it falls
 * on its own afterwards. So the board never drops all at once.
 */
object GameOverCollapse {
    private val ORTHO = arrayOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)

    /**
     * 4-connected same-colour groups on [board], after optionally stamping
     * [extra] (the active piece on a block-out) on top.
     */
    fun sections(
        board: Array<Array<PieceType?>>,
        extra: List<Pair<Cell, PieceType>> = emptyList(),
    ): List<GameOverSection> {
        val grid = Array(board.size) { y -> board[y].copyOf() }
        for ((cell, type) in extra) {
            if (cell.y in grid.indices && cell.x in 0 until Game.WIDTH) {
                grid[cell.y][cell.x] = type
            }
        }
        val seen = Array(grid.size) { BooleanArray(Game.WIDTH) }
        val out = ArrayList<GameOverSection>()
        for (y in 0 until grid.size) for (x in 0 until Game.WIDTH) {
            val type = grid[y][x] ?: continue
            if (seen[y][x]) continue
            val cells = ArrayList<Cell>()
            val stack = ArrayDeque<Cell>()
            stack.add(Cell(x, y))
            seen[y][x] = true
            while (stack.isNotEmpty()) {
                val c = stack.removeLast()
                cells.add(c)
                for ((dx, dy) in ORTHO) {
                    val nx = c.x + dx
                    val ny = c.y + dy
                    if (ny in grid.indices && nx in 0 until Game.WIDTH &&
                        !seen[ny][nx] && grid[ny][nx] == type
                    ) {
                        seen[ny][nx] = true
                        stack.add(Cell(nx, ny))
                    }
                }
            }
            cells.sortWith(compareBy({ it.x }, { it.y }))
            out += GameOverSection(out.size, type, cells)
        }
        return out
    }

    /**
     * A section may fall when every cell's path straight down to the (gone) floor
     * is free of any *other* remaining section.
     */
    fun canFall(section: GameOverSection, remaining: Collection<GameOverSection>): Boolean {
        val mine = section.cells.toHashSet()
        val occupied = HashSet<Cell>(remaining.sumOf { it.cells.size })
        for (s in remaining) occupied.addAll(s.cells)
        for (c in section.cells) {
            for (y in 0 until c.y) {
                val below = Cell(c.x, y)
                if (below in occupied && below !in mine) return false
            }
        }
        return true
    }

    /** Leftmost remaining section that can fall; ties break bottom-first. */
    fun nextToFall(remaining: Collection<GameOverSection>): GameOverSection? =
        remaining.filter { canFall(it, remaining) }.minWithOrNull(dropOrder)

    private val dropOrder: Comparator<GameOverSection> =
        compareBy<GameOverSection> { it.leftmost }.thenBy { it.bottom }

    /**
     * Indexes of the sections in [remaining] that section [i] rests on: any other section
     * with a cell somewhere straight below one of its cells.
     */
    fun restsOn(remaining: List<GameOverSection>): List<Set<Int>> {
        val owner = HashMap<Cell, Int>()
        for ((i, s) in remaining.withIndex()) for (c in s.cells) owner[c] = i
        return remaining.mapIndexed { i, s ->
            val under = HashSet<Int>()
            for (c in s.cells) for (y in 0 until c.y) {
                val j = owner[Cell(c.x, y)] ?: continue
                if (j != i) under += j
            }
            under
        }
    }

    /**
     * When nothing can fall: the smallest group of sections that hold each other up and
     * rest on nothing outside the group (a ring in the "rests on" graph with no way out).
     * Merged, that group can fall. Ties go to the leftmost group.
     */
    fun lockedRing(remaining: List<GameOverSection>): List<GameOverSection> {
        val edges = restsOn(remaining)
        val comp = stronglyConnected(edges)
        val compCount = (comp.maxOrNull() ?: -1) + 1
        val isSink = BooleanArray(compCount) { true }
        for (i in edges.indices) for (j in edges[i]) if (comp[i] != comp[j]) isSink[comp[i]] = false
        val groups = (0 until compCount).filter { isSink[it] }.map { k ->
            remaining.filterIndexed { i, _ -> comp[i] == k }
        }
        return groups.minWithOrNull(
            compareBy<List<GameOverSection>> { g -> g.minOf { it.leftmost } }.thenBy { g -> g.minOf { it.bottom } },
        ) ?: remaining
    }

    /** Tarjan's strongly connected components; returns the component index of each node. */
    private fun stronglyConnected(edges: List<Set<Int>>): IntArray {
        val n = edges.size
        val index = IntArray(n) { -1 }
        val low = IntArray(n)
        val onStack = BooleanArray(n)
        val comp = IntArray(n) { -1 }
        val stack = ArrayDeque<Int>()
        var counter = 0
        var compCount = 0
        fun visit(v: Int) {
            index[v] = counter; low[v] = counter; counter++
            stack.addLast(v); onStack[v] = true
            for (w in edges[v]) {
                if (index[w] < 0) { visit(w); low[v] = minOf(low[v], low[w]) }
                else if (onStack[w]) low[v] = minOf(low[v], index[w])
            }
            if (low[v] == index[v]) {
                while (true) {
                    val w = stack.removeLast()
                    onStack[w] = false
                    comp[w] = compCount
                    if (w == v) break
                }
                compCount++
            }
        }
        for (v in 0 until n) if (index[v] < 0) visit(v)
        return comp
    }

    /** Join [a] and [b] into one section that keeps every cell's own colour. */
    fun merge(a: GameOverSection, b: GameOverSection): GameOverSection {
        val types = LinkedHashMap<Cell, PieceType>()
        for (s in listOf(a, b)) for (c in s.cells) types[c] = s.typeAt(c)
        val cells = types.keys.sortedWith(compareBy({ it.x }, { it.y }))
        return GameOverSection(
            id = minOf(a.id, b.id),
            type = a.type,
            cells = cells,
            cellTypes = types,
            mergedCount = a.mergedCount + b.mergedCount,
        )
    }

    /**
     * The collapse order, one section per step. If at some point nothing can fall, the
     * sections that hold each other up are merged into one (see [lockedRing]) and the
     * check is retried, so the rest still falls one section at a time.
     */
    fun dropSequence(sections: List<GameOverSection>): List<GameOverStep> {
        val remaining = sections.toMutableList()
        val sequence = ArrayList<GameOverStep>()
        var guard = sections.size * 2 + 4
        while (remaining.isNotEmpty() && guard-- > 0) {
            val next = nextToFall(remaining)
            if (next != null) {
                sequence += GameOverStep(listOf(next), merged = next.merged)
                remaining.remove(next)
                continue
            }
            val ring = lockedRing(remaining)
            remaining.removeAll { s -> ring.any { it === s } }
            remaining += ring.reduce { acc, s -> merge(acc, s) }
        }
        return sequence
    }

    fun create(
        board: Array<Array<PieceType?>>,
        extra: List<Pair<Cell, PieceType>> = emptyList(),
    ): GameOverEffect = plan(sections(board, extra))

    /**
     * Versus victory: the ceiling opens and the stack leaves out of the top, top row first, the
     * mirror image of the game-over collapse. Built by mirroring the board about the top visible
     * row, planning the usual collapse on that, and drawing it mirrored back (see
     * [GameOverEffect.displayY]).
     */
    fun createVictory(
        board: Array<Array<PieceType?>>,
        extra: List<Pair<Cell, PieceType>> = emptyList(),
    ): GameOverEffect {
        val m = VICTORY_MIRROR
        val mirrored = sections(board, extra).map { s ->
            GameOverSection(
                id = s.id,
                type = s.type,
                cells = s.cells.map { Cell(it.x, m - it.y) }.sortedWith(compareBy({ it.x }, { it.y })),
                cellTypes = s.cellTypes.mapKeys { (c, _) -> Cell(c.x, m - c.y) },
                mergedCount = s.mergedCount,
            )
        }
        return plan(mirrored).copy(mirror = m)
    }

    /** Victory mirrors the board about the top visible row, so that row becomes the "bottom". */
    const val VICTORY_MIRROR = Game.VISIBLE_HEIGHT - 1

    fun plan(sections: List<GameOverSection>): GameOverEffect {
        val sequence = dropSequence(sections)
        val maxFall = sections.maxOfOrNull { GameOverTiming.fallTime(it.top) } ?: 0.0
        val beats = sequence.count { it.merged } * GameOverTiming.MERGE_BEAT
        val stagger = staggerFor(sequence.size, maxFall + beats)

        val drops = ArrayList<GameOverDrop>()
        var t = GameOverTiming.FLOOR_DELAY
        for ((i, step) in sequence.withIndex()) {
            if (i > 0) t += stagger
            val section = step.sections.single()
            if (step.merged) {
                t += GameOverTiming.MERGE_BEAT
                drops += GameOverDrop(section, t, GameOverDropKind.MERGED)
            } else {
                drops += GameOverDrop(section, t, GameOverDropKind.FALL)
            }
        }
        val lastEnd = drops.maxOfOrNull { it.startTime + GameOverTiming.fallTime(it.section.top) }
            ?: GameOverTiming.FLOOR_DELAY
        val duration = lastEnd.coerceAtLeast(GameOverTiming.OVERLAY_FADE)
        return GameOverEffect(
            sections = sections,
            drops = drops,
            stagger = stagger,
            duration = duration,
            accel = GameOverTiming.ACCEL,
        )
    }

    private fun staggerFor(normalCount: Int, tailSeconds: Double): Double {
        if (normalCount <= 1) return 0.0
        val gaps = normalCount - 1
        val budget = (GameOverTiming.MAX_TOTAL - GameOverTiming.FLOOR_DELAY - tailSeconds)
            .coerceAtLeast(0.0)
        return min(GameOverTiming.TARGET_STAGGER, budget / gaps).coerceAtLeast(0.0)
    }
}
