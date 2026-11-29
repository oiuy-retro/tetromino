package com.oiuy.tetromino.ui

import kotlin.math.abs
import kotlin.math.max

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
    /**
     * How far the finger must move back up from its lowest point before an active soft drop
     * ends. A fraction of a cell, so a small or slow lift stops the drop without travelling
     * all the way back to the touch-down point.
     */
    val softDropReleasePx: Float get() = maxOf(4f, cellPx * SwipeLogic.SOFT_DROP_RELEASE_CELLS)
    /** Minimum downward travel for a fast flick to count as a hard drop. */
    val hardDropMinPx: Float get() = maxOf(slopPx, cellPx * SwipeLogic.HARD_DROP_MIN_CELLS)
    val holdMinPx: Float get() = cellPx * SwipeLogic.HOLD_MIN_CELLS
    val holdFarPx: Float get() = cellPx * SwipeLogic.HOLD_FAR_CELLS
    /**
     * Horizontal travel, from the position at landing, needed to switch a vertical soft-drop
     * gesture into sideways sliding after the piece has touched down.
     */
    val slideSwitchPx: Float get() = maxOf(slopPx, cellPx * SwipeLogic.SLIDE_SWITCH_CELLS)
}

/**
 * Running state for a single vertical drag. [peakDy] is the most downward position reached
 * (positive = down), used both for the release hysteresis and for measuring an upward flick
 * that started from a soft drop.
 */
data class SoftDropTracker(
    val active: Boolean = false,
    val peakDy: Float = 0f,
    val everActive: Boolean = false,
) {
    fun update(dy: Float, vy: Float, t: SwipeThresholds): SoftDropTracker {
        val peak = if (everActive || active) max(peakDy, dy) else dy
        val flickingDown = vy >= t.flingPxPerSec
        val flickingUp = vy <= -t.flingPxPerSec
        if (flickingDown || flickingUp) {
            return SoftDropTracker(active = false, peakDy = if (everActive) peak else peakDy, everActive = everActive)
        }
        if (active) {
            if (dy <= peak - t.softDropReleasePx) {
                return SoftDropTracker(active = false, peakDy = peak, everActive = true)
            }
            return SoftDropTracker(active = true, peakDy = peak, everActive = true)
        }
        val reenter = everActive && dy >= t.softDropStartPx && dy >= peak - t.softDropReleasePx
        val start = !everActive && dy >= t.softDropStartPx
        return if (reenter || start) SoftDropTracker(active = true, peakDy = peak, everActive = true)
        else SoftDropTracker(active = false, peakDy = if (everActive) peak else 0f, everActive = everActive)
    }
}

/**
 * Pure decision logic for the vertical swipe, kept free of Compose so it can be unit tested.
 *
 * The gesture axis is decided once by the caller (the first movement past touch slop picks
 * horizontal or vertical and never changes), so these rules only run for a vertical gesture:
 *  - slow downward drag: soft drop while the finger stays down
 *  - a small upward movement of [SwipeThresholds.softDropReleasePx] ends soft drop
 *  - fast downward flick (speed at lift above the fling speed): hard drop on lift
 *  - fast upward flick: hold on lift, including from inside a soft-drop gesture
 *  - a slow upward movement after a soft drop never holds
 *  - after the piece has landed, a horizontal move past [SwipeThresholds.slideSwitchPx]
 *    switches the same finger to sliding
 */
object SwipeLogic {
    /** Flick speed that separates a hard drop from a soft drop, in dp per second. */
    const val FLING_DP_PER_SEC = 1000f
    const val SOFT_DROP_START_CELLS = 0.4f
    /** Hysteresis for ending a soft drop by moving back up, as a fraction of a cell. */
    const val SOFT_DROP_RELEASE_CELLS = 0.25f
    const val HARD_DROP_MIN_CELLS = 0.75f
    const val HOLD_MIN_CELLS = 1f
    const val HOLD_FAR_CELLS = 2f
    /** Horizontal travel, in cells, that turns a landed soft drop into a slide. */
    const val SLIDE_SWITCH_CELLS = 0.5f

    /** A pointer that never travelled past [slopPx] is a tap, regardless of how long it was held. */
    fun isTap(dx: Float, dy: Float, slopPx: Float): Boolean = abs(dx) <= slopPx && abs(dy) <= slopPx

    /**
     * After a vertical soft drop, the same finger can start sliding once the piece has landed
     * and the finger has moved sideways by [SwipeThresholds.slideSwitchPx] from the landing
     * position. Mid-air soft drops stay locked to the vertical axis so a flick up still holds.
     */
    fun shouldSwitchToSlide(dxFromLanding: Float, grounded: Boolean, t: SwipeThresholds): Boolean =
        grounded && abs(dxFromLanding) >= t.slideSwitchPx

    fun release(
        dy: Float,
        vy: Float,
        t: SwipeThresholds,
        tracker: SoftDropTracker = SoftDropTracker(),
    ): VerticalRelease {
        val hadSoftDrop = tracker.everActive
        val peak = if (hadSoftDrop) max(tracker.peakDy, dy) else 0f
        if (dy >= t.hardDropMinPx && vy >= t.flingPxPerSec) return VerticalRelease.HARD_DROP
        if (hadSoftDrop) {
            // Measure the upward flick from the lowest point of the soft drop, not from
            // the original touch-down, so the player can flick up to hold without
            // travelling all the way back to the start. A slow move up never holds.
            val upward = peak - dy
            return if (upward >= t.holdMinPx && vy <= -t.flingPxPerSec) VerticalRelease.HOLD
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
