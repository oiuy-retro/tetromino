package com.oiuy.tetromino.ui

import org.junit.Assert.*
import org.junit.Test

class SwipeLogicTest {
    // 3x-density phone: slop 24 px, cell 100 px, fling 1000 dp/s = 3000 px/s.
    private val t = SwipeThresholds(slopPx = 24f, cellPx = 100f, flingPxPerSec = 3000f)

    @Test fun slowDragSoftDropsOnceFarEnough() {
        assertFalse(SwipeLogic.softDropActive(dy = 10f, vy = 200f, t = t))
        assertFalse(SwipeLogic.softDropActive(dy = 39f, vy = 200f, t = t))
        assertTrue(SwipeLogic.softDropActive(dy = 40f, vy = 200f, t = t))
        assertTrue(SwipeLogic.softDropActive(dy = 600f, vy = 1500f, t = t))
    }

    @Test fun upwardDragNeverSoftDrops() {
        assertFalse(SwipeLogic.softDropActive(dy = -80f, vy = -200f, t = t))
    }

    @Test fun flickSpeedIsNotSoftDrop() {
        assertFalse(SwipeLogic.softDropActive(dy = 200f, vy = 3000f, t = t))
        assertFalse(SwipeLogic.softDropActive(dy = 200f, vy = 8000f, t = t))
    }

    @Test fun fastFlickDownHardDropsOnLift() {
        assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(dy = 120f, vy = 3500f, t = t))
        assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(dy = 400f, vy = 3000f, t = t))
    }

    @Test fun slowDragDownDoesNotHardDropEvenWhenLong() {
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 900f, vy = 600f, t = t))
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 300f, vy = 0f, t = t))
    }

    @Test fun tinyFlickIsIgnored() {
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = 30f, vy = 5000f, t = t))
    }

    @Test fun swipeUpHolds() {
        assertEquals(VerticalRelease.HOLD, SwipeLogic.release(dy = -120f, vy = -3500f, t = t)) // flick
        assertEquals(VerticalRelease.HOLD, SwipeLogic.release(dy = -220f, vy = -300f, t = t))  // long slow
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = -120f, vy = -300f, t = t))  // short slow
        assertEquals(VerticalRelease.NONE, SwipeLogic.release(dy = -30f, vy = -5000f, t = t))
    }

    @Test fun thresholdsScaleWithDeviceCellSizeAndDensity() {
        for (density in listOf(1f, 2f, 2.625f, 3f, 3.5f)) {
            val cell = 30f * density
            val th = SwipeThresholds(slopPx = 8f * density, cellPx = cell, flingPxPerSec = SwipeLogic.FLING_DP_PER_SEC * density)
            assertTrue(th.softDropStartPx >= th.slopPx)
            assertTrue("soft start under one cell", th.softDropStartPx < cell)
            assertTrue(th.hardDropMinPx > th.softDropStartPx)
            // A 600 dp/s drag (brisk but deliberate) is a soft drop; a 2500 dp/s flick is a hard drop.
            assertTrue(SwipeLogic.softDropActive(cell, 600f * density, th))
            assertEquals(VerticalRelease.NONE, SwipeLogic.release(cell * 3, 600f * density, th))
            assertEquals(VerticalRelease.HARD_DROP, SwipeLogic.release(cell * 2, 2500f * density, th))
        }
    }

    @Test fun softDropStartIsAlwaysAtLeastTouchSlop() {
        val tiny = SwipeThresholds(slopPx = 30f, cellPx = 20f, flingPxPerSec = 3000f)
        assertEquals(30f, tiny.softDropStartPx, 0f)
    }
}
