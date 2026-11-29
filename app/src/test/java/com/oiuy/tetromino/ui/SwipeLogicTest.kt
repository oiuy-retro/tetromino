package com.oiuy.tetromino.ui

import org.junit.Assert.*
import org.junit.Test

class SwipeLogicTest {
    // 3x-density phone: slop 24 px, cell 100 px, fling 1000 dp/s = 3000 px/s.
    private val t = SwipeThresholds(slopPx = 24f, cellPx = 100f, flingPxPerSec = 3000f)
    private val releasePx = t.softDropReleasePx // 25 px = 0.25 cell

    private fun drag(vararg steps: Pair<Float, Float>, start: SoftDropTracker = SoftDropTracker()): SoftDropTracker {
        var s = start
        for ((dy, vy) in steps) s = s.update(dy, vy, t)
        return s
    }

    @Test fun slowDragSoftDropsOnceFarEnough() {
        assertFalse(drag(10f to 200f).active)
        assertFalse(drag(39f to 200f).active)
        assertTrue(drag(40f to 200f).active)
        assertTrue(drag(40f to 200f, 600f to 1500f).active)
    }

    @Test fun upwardDragNeverSoftDrops() {
        assertFalse(drag((-80f) to -200f).active)
    }

    @Test fun flickSpeedIsNotSoftDrop() {
        assertFalse(drag(200f to 3000f).active)
        assertFalse(drag(200f to 8000f).active)
        // A downward flick while already soft dropping also ends it (about to hard drop).
        assertFalse(drag(200f to 200f, 240f to 3500f).active)
    }

    @Test fun smallUpwardMoveEndsSoftDrop() {
        val on = drag(200f to 200f)
        assertTrue(on.active)
        assertEquals(200f, on.peakDy, 0f)
        // Just under the hysteresis: still on.
        assertTrue(drag(200f - releasePx + 1f to -50f, start = on).active)
        // A quarter-cell lift from the lowest point ends it, even slowly.
        val off = drag(200f - releasePx to -50f, start = on)
        assertFalse(off.active)
        assertTrue(off.everActive)
        assertEquals(200f, off.peakDy, 0f)
    }

    @Test fun jitterUnderHysteresisDoesNotEndSoftDrop() {
        var s = drag(200f to 100f)
        s = s.update(195f, -20f, t)
        s = s.update(200f, 20f, t)
        s = s.update(190f, -20f, t)
        assertTrue(s.active)
    }

    @Test fun slowUpwardAfterSoftDropNeverHolds() {
        val s = drag(600f to 200f, 500f to -200f, 0f to -200f, (-250f) to -200f)
        assertFalse(s.active)
        assertTrue(s.everActive)
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = -250f, vy = -200f, t = t, tracker = s))
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 100f, vy = -200f, t = t, tracker = s))
    }

    @Test fun fastFlickUpFromSoftDropHoldsEvenIfStillBelowStart() {
        val s = drag(600f to 200f, 400f to -3500f)
        assertFalse(s.active)
        assertTrue(s.everActive)
        // Still 4 cells below the original touch, but 2 cells up from the peak, at flick speed.
        assertEquals(VerticalRelease.HOLD, SwipeLogic.release(dy = 400f, vy = -3500f, t = t, tracker = s))
    }

    @Test fun shortUpwardFlickFromSoftDropIsIgnored() {
        val s = drag(600f to 200f, 550f to -5000f)
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 550f, vy = -5000f, t = t, tracker = s))
    }

    @Test fun fastFlickDownHardDropsOnLift() {
        assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(dy = 120f, vy = 3500f, t = t))
        assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(dy = 400f, vy = 3000f, t = t))
        val s = drag(200f to 200f, 300f to 4000f)
        assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(dy = 300f, vy = 4000f, t = t, tracker = s))
    }

    @Test fun slowDragDownDoesNotHardDropEvenWhenLong() {
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 900f, vy = 600f, t = t))
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 300f, vy = 0f, t = t))
    }

    @Test fun tinyFlickIsIgnored() {
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 30f, vy = 5000f, t = t))
    }

    @Test fun swipeUpHoldsWhenThereWasNoSoftDrop() {
        assertEquals(VerticalRelease.HOLD, SwipeLogic.release(dy = -120f, vy = -3500f, t = t)) // flick
        assertEquals(VerticalRelease.HOLD, SwipeLogic.release(dy = -220f, vy = -300f, t = t))  // long slow
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = -120f, vy = -300f, t = t))  // short slow
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = -30f, vy = -5000f, t = t))
    }

    @Test fun tapIgnoresDurationAndOnlyLooksAtSlop() {
        assertTrue(SwipeLogic.isTap(0f, 0f, t.slopPx))
        assertTrue(SwipeLogic.isTap(24f, 0f, t.slopPx))
        assertTrue(SwipeLogic.isTap(0f, -24f, t.slopPx))
        assertFalse(SwipeLogic.isTap(25f, 0f, t.slopPx))
        assertFalse(SwipeLogic.isTap(0f, 25f, t.slopPx))
        assertFalse(SwipeLogic.isTap(20f, 25f, t.slopPx))
    }

    @Test fun thresholdsScaleWithDeviceCellSizeAndDensity() {
        for (density in listOf(1f, 2f, 2.625f, 3f, 3.5f)) {
            val cell = 30f * density
            val th = SwipeThresholds(slopPx = 8f * density, cellPx = cell, flingPxPerSec = SwipeLogic.FLING_DP_PER_SEC * density)
            assertTrue(th.softDropStartPx >= th.slopPx)
            assertTrue("soft start under one cell", th.softDropStartPx < cell)
            assertTrue(th.hardDropMinPx > th.softDropStartPx)
            assertTrue("hysteresis is a fraction of a cell", th.softDropReleasePx < cell)
            assertTrue(th.softDropReleasePx >= cell * SwipeLogic.SOFT_DROP_RELEASE_CELLS - 0.01f)
            var s = SoftDropTracker().update(cell, 600f * density, th)
            assertTrue(s.active)
            s = s.update(cell - th.softDropReleasePx, -100f * density, th)
            assertFalse(s.active)
            // A 600 dp/s drag (brisk but deliberate) is a soft drop; a 2500 dp/s flick is a hard drop.
            assertEquals(VerticalRelease.NONE, SwipeLogic.release(cell * 3, 600f * density, th, s))
            assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(cell * 2, 2500f * density, th, s))
            // Flick up from inside the soft drop: hold.
            val peak = SoftDropTracker().update(cell * 4, 200f * density, th)
            val flicked = peak.update(cell * 2, -2500f * density, th)
            assertEquals(VerticalRelease.HOLD, SwipeLogic.release(cell * 2, -2500f * density, th, flicked))
        }
    }

    @Test fun softDropStartIsAlwaysAtLeastTouchSlop() {
        val tiny = SwipeThresholds(slopPx = 30f, cellPx = 20f, flingPxPerSec = 3000f)
        assertEquals(30f, tiny.softDropStartPx, 0f)
    }

    @Test fun midAirSoftDropDoesNotSwitchToASlide() {
        assertFalse(SwipeLogic.shouldSwitchToSlide(dxFromLanding = 200f, grounded = false, t = t))
    }

    @Test fun afterLandingAHalfCellSidewaysSwitchStartsASlide() {
        assertEquals(50f, t.slideSwitchPx, 0f) // 0.5 cell at 100 px
        assertFalse(SwipeLogic.shouldSwitchToSlide(dxFromLanding = 49f, grounded = true, t = t))
        assertTrue(SwipeLogic.shouldSwitchToSlide(dxFromLanding = 50f, grounded = true, t = t))
        assertTrue(SwipeLogic.shouldSwitchToSlide(dxFromLanding = -50f, grounded = true, t = t))
    }

    @Test fun flickUpHoldStillWorksAfterLandingIfTheFingerDoesNotSlide() {
        val s = drag(600f to 200f)
        assertTrue(s.active)
        // Still below the start, flick up from the peak: hold. No switch involved.
        val flicked = s.update(400f, -3500f, t)
        assertEquals(VerticalRelease.HOLD, SwipeLogic.release(dy = 400f, vy = -3500f, t = t, tracker = flicked))
        assertFalse(SwipeLogic.shouldSwitchToSlide(dxFromLanding = 20f, grounded = true, t = t))
    }

    @Test fun slideSwitchThresholdScalesWithCellAndIsAtLeastSlop() {
        val small = SwipeThresholds(slopPx = 30f, cellPx = 20f, flingPxPerSec = 3000f)
        assertEquals(30f, small.slideSwitchPx, 0f)
        val large = SwipeThresholds(slopPx = 8f, cellPx = 80f, flingPxPerSec = 3000f)
        assertEquals(40f, large.slideSwitchPx, 0f)
    }
}
