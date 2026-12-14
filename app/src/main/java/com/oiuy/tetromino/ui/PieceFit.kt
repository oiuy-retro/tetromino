package com.oiuy.tetromino.ui

import com.oiuy.tetromino.game.PieceType
import kotlin.math.hypot

/**
 * How to draw a piece as large as possible inside a round preview: the smallest circle around
 * all of the piece's block corners, so the outermost corners touch the inside of the ring.
 * Pure geometry, cached per piece type.
 */
object PieceFit {
    /**
     * In units of one block, measured from the top-left of the piece's tight bounding box
     * (x right, y down): the centre of the smallest circle around every block corner, and its
     * radius.
     */
    data class Fit(val centerX: Double, val centerY: Double, val radius: Double)

    private val cache = HashMap<PieceType, Fit>()

    fun of(type: PieceType): Fit = cache.getOrPut(type) { compute(type) }

    /** Block size, in pixels, that makes [type]'s outermost corners touch a circle of [innerRadius]. */
    fun cellSize(type: PieceType, innerRadius: Float): Float = (innerRadius / of(type).radius).toFloat()

    private fun compute(type: PieceType): Fit {
        val cells = type.states[0]
        val minC = cells.minOf { it.first }
        val minR = cells.minOf { it.second }
        val points = LinkedHashSet<Pair<Double, Double>>()
        for ((c, r) in cells) {
            val x = (c - minC).toDouble()
            val y = (r - minR).toDouble()
            points += x to y; points += x + 1 to y; points += x to y + 1; points += x + 1 to y + 1
        }
        return smallestCircle(points.toList())
    }

    /** Smallest enclosing circle by trying every pair and triple of points (a piece has at most 16 corners). */
    internal fun smallestCircle(points: List<Pair<Double, Double>>): Fit {
        var best: Fit? = null
        fun consider(f: Fit?) {
            if (f == null) return
            if (best != null && f.radius >= best!!.radius) return
            if (points.all { (x, y) -> hypot(x - f.centerX, y - f.centerY) <= f.radius + 1e-9 }) best = f
        }
        for (i in points.indices) for (j in i + 1 until points.size) {
            val (ax, ay) = points[i]; val (bx, by) = points[j]
            consider(Fit((ax + bx) / 2, (ay + by) / 2, hypot(ax - bx, ay - by) / 2))
            for (k in j + 1 until points.size) consider(circumcircle(points[i], points[j], points[k]))
        }
        return best ?: points.firstOrNull()?.let { Fit(it.first, it.second, 0.5) } ?: Fit(0.0, 0.0, 0.5)
    }

    private fun circumcircle(a: Pair<Double, Double>, b: Pair<Double, Double>, c: Pair<Double, Double>): Fit? {
        val (ax, ay) = a; val (bx, by) = b; val (cx, cy) = c
        val d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
        if (kotlin.math.abs(d) < 1e-12) return null
        val a2 = ax * ax + ay * ay; val b2 = bx * bx + by * by; val c2 = cx * cx + cy * cy
        val ux = (a2 * (by - cy) + b2 * (cy - ay) + c2 * (ay - by)) / d
        val uy = (a2 * (cx - bx) + b2 * (ax - cx) + c2 * (bx - ax)) / d
        return Fit(ux, uy, hypot(ax - ux, ay - uy))
    }
}
