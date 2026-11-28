package com.oiuy.tetromino.ui

import kotlin.math.abs

/** What lifting the finger after a vertical drag should do. */
enum class VerticalRelease { NONE, HARD_DROP, HOLD }

/**
 * Pixel thresholds for the vertical gestures. All values scale with the device: [cellPx] comes
 * from the responsive layout, [slopPx] is the platform touch slop, and [flingPxPerSec] is
 * [SwipeLogic.FLING_DP_PER_SEC] converted with the screen density.
 */
data class SwipeThresholds(
    val slopPx: Float,
    val cellPx: Float,
    val flingPxPerSec: Float,
) {
    /** Downward travel needed before a slow drag starts soft dropping. */
    val softDropStartPx: Float get() = maxOf(slopPx, cellPx * SwipeLogic.SOFT_DROP_START_CELLS)
    /** Minimum downward travel for a fast flick to count as a hard drop. */
    val hardDropMinPx: Float get() = maxOf(slopPx, cellPx * SwipeLogic.HARD_DROP_MIN_CELLS)
    val holdMinPx: Float get() = cellPx * SwipeLogic.HOLD_MIN_CELLS
    val holdFarPx: Float get() = cellPx * SwipeLogic.HOLD_FAR_CELLS
}

/**
 * Pure decision logic for the vertical swipe, kept free of Compose so it can be unit tested.
 *
 * The gesture axis is decided once by the caller (the first movement past touch slop picks
 * horizontal or vertical and never changes), so these rules only run for a vertical gesture:
 *  - slow downward drag: soft drop while the finger stays down
 *  - fast downward flick (speed at lift above the fling speed): hard drop on lift
 *  - upward flick, or a long upward drag: hold on lift
 */
object SwipeLogic {
    /** Flick speed that separates a hard drop from a soft drop, in dp per second. */
    const val FLING_DP_PER_SEC = 1000f
    const val SOFT_DROP_START_CELLS = 0.4f
    const val HARD_DROP_MIN_CELLS = 0.75f
    const val HOLD_MIN_CELLS = 1f
    const val HOLD_FAR_CELLS = 2f

    /**
     * Whether soft drop should be on right now. [dy] is the drag distance from the touch-down
     * point (positive = down) and [vy] the current vertical velocity. A finger moving at flick
     * speed is not soft dropping; it is about to hard drop.
     */
    fun softDropActive(dy: Float, vy: Float, t: SwipeThresholds): Boolean =
        dy >= t.softDropStartPx && vy < t.flingPxPerSec

    fun release(dy: Float, vy: Float, t: SwipeThresholds): VerticalRelease {
        if (dy > 0f) {
            return if (dy >= t.hardDropMinPx && vy >= t.flingPxPerSec) VerticalRelease.HARD_DROP
            else VerticalRelease.NONE
        }
        if (dy < 0f) {
            val far = abs(dy) >= t.holdFarPx
            val flick = abs(dy) >= t.holdMinPx && vy <= -t.flingPxPerSec
            if (far || flick) return VerticalRelease.HOLD
        }
        return VerticalRelease.NONE
    }
}
