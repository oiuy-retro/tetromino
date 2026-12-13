package com.oiuy.tetromino.ui.background

import com.oiuy.tetromino.game.GameEvent
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class BackgroundSceneTest {
    @Test fun moreLinesGiveABiggerTurn() {
        assertEquals(0.0, RotationImpulse.totalDegrees(0), 0.0)
        for (n in 1..3) assertTrue("n=$n", RotationImpulse.totalDegrees(n + 1) > RotationImpulse.totalDegrees(n))
        assertEquals(360.0, RotationImpulse.totalDegrees(4), 0.0)
        assertEquals(360.0, RotationImpulse.totalDegrees(9), 0.0)
        // Each clear size turns at least twice as far as the one below it.
        for (n in 1..3) assertTrue(RotationImpulse.totalDegrees(n + 1) >= 2 * RotationImpulse.totalDegrees(n))
    }

    @Test fun directionSetsTheSignAndVariationStaysWithin20Percent() {
        assertTrue(RotationImpulse.initialVelocity(2, clockwise = true, variation = 0.5) > 0)
        assertTrue(RotationImpulse.initialVelocity(2, clockwise = false, variation = 0.5) < 0)
        val lo = RotationImpulse.initialVelocity(1, true, 0.0) / RotationImpulse.DECAY
        val hi = RotationImpulse.initialVelocity(1, true, 1.0) / RotationImpulse.DECAY
        assertEquals(30.0 * 0.8, lo, 1e-9)
        assertEquals(30.0 * 1.2, hi, 1e-9)
    }

    @Test fun theSpinEasesOutAndTurnsTheTotalWhateverTheFrameRate() {
        val v0 = RotationImpulse.initialVelocity(4, true, 0.5)
        for (dt in listOf(1.0 / 120, 1.0 / 60, 1.0 / 30, 0.1)) {
            var v = v0; var turned = 0.0; var t = 0.0
            var firstHalf = 0.0
            while (t < 5.0) {
                turned += RotationImpulse.turned(v, dt); v = RotationImpulse.decayed(v, dt); t += dt
                if (t <= 0.5 + 1e-9) firstHalf = turned
            }
            assertEquals("dt=$dt", 360.0, turned, 1.0)
            assertTrue("ease-out: most of the turn happens early (dt=$dt)", firstHalf > 0.7 * 360.0)
        }
    }

    @Test fun waveLastsAboutASecondAndSweepsBottomToTop() {
        for (n in 1..4) {
            val d = WaveTiming.duration(n)
            assertTrue("n=$n d=$d", d in 0.8..1.2)
            val h = 2000f
            assertTrue("starts below the screen", WaveTiming.bandCenterY(0.0, d, h) > h)
            assertTrue("ends above the screen", WaveTiming.bandCenterY(d, d, h) < 0f)
            var prev = Float.MAX_VALUE
            for (k in 0..20) {
                val y = WaveTiming.bandCenterY(d * k / 20, d, h)
                assertTrue("moves up monotonically", y <= prev)
                prev = y
            }
            assertEquals(0f, WaveTiming.alpha(0.0, d), 1e-6f)
            assertEquals(1f, WaveTiming.alpha(d * 0.5, d), 1e-6f)
            assertEquals(0f, WaveTiming.alpha(d, d), 1e-6f)
            assertTrue(WaveTiming.intensity(n) in 0.85f..1f)
        }
        assertTrue(WaveTiming.duration(4) > WaveTiming.duration(1))
    }

    @Test fun aLineClearSpinsEveryShapeInRandomDirectionsAndStartsAWave() {
        val s = BackgroundScene(Random(7), count = 12)
        s.onEvent(GameEvent.LinesCleared(3))
        assertEquals(1, s.activeWaves)
        assertTrue("every shape spins", (0 until s.count).all { s.spin[it] != 0.0 })
        assertTrue("some clockwise", (0 until s.count).any { s.spin[it] > 0 })
        assertTrue("some counter-clockwise", (0 until s.count).any { s.spin[it] < 0 })
        val before = s.rotation.copyOf()
        repeat(300) { s.advance(1.0 / 60) }
        assertEquals("wave is over after ~1 s", 0, s.activeWaves)
        assertTrue("spin has died down", (0 until s.count).all { abs(s.spin[it]) < 1.0 })
        for (i in 0 until s.count) {
            var d = abs(s.rotation[i] - before[i]) % 360.0
            if (d > 180.0) d = 360.0 - d
            assertTrue("shape $i turned ($d)", d > 1.0)
        }
    }

    @Test fun notAdvancingFreezesEverything() {
        val s = BackgroundScene(Random(3), count = 10)
        s.onEvent(GameEvent.LinesCleared(1))
        s.advance(0.2)
        val t = s.time; val rot = s.rotation.copyOf(); val e = s.waveElapsed.copyOf()
        val scale = s.pulseScale(0)
        s.advance(0.0) // paused frames pass 0 or are skipped
        assertEquals(t, s.time, 0.0)
        assertArrayEquals(rot, s.rotation, 0.0)
        assertArrayEquals(e, s.waveElapsed, 0.0)
        assertEquals(scale, s.pulseScale(0), 0f)
        assertEquals(1, s.activeWaves)
    }

    @Test fun shapesPulseAroundTheirSizeAndAreDimDepthSorted() {
        val s = BackgroundScene(Random(11))
        assertTrue(s.count in BackgroundScene.MIN_SHAPES..BackgroundScene.MAX_SHAPES)
        for (i in 1 until s.count) assertTrue("far to near", s.depth[i] >= s.depth[i - 1])
        var min = Float.MAX_VALUE; var max = 0f
        repeat(600) { s.advance(1.0 / 30); min = minOf(min, s.pulseScale(0)); max = maxOf(max, s.pulseScale(0)) }
        assertTrue("grows ($max)", max > 1.05f)
        assertTrue("shrinks ($min)", min < 0.95f)
        assertTrue(min > 0.7f && max < 1.3f)
    }

    @Test fun manyQuickClearsReuseAFixedNumberOfWaves() {
        val s = BackgroundScene(Random(5), count = 9)
        repeat(10) { s.onEvent(GameEvent.LinesCleared(2)); s.advance(0.05) }
        assertEquals(BackgroundScene.MAX_WAVES, s.activeWaves)
    }

    @Test fun shapesAreSpreadEvenlyOverTheScreen() {
        for (seed in 1..20) {
            val s = BackgroundScene(Random(seed), count = 12)
            var minGap = Float.MAX_VALUE
            for (i in 0 until s.count) for (j in i + 1 until s.count) {
                minGap = minOf(minGap, Placement.distance(s.x[i], s.y[i], s.x[j], s.y[j]))
            }
            assertTrue("seed $seed: closest pair $minGap", minGap > 0.15f)
            // Every quarter of the screen (top/bottom, left/right) gets at least one shape.
            for (qx in 0..1) for (qy in 0..1) {
                assertTrue("seed $seed quarter $qx,$qy", (0 until s.count).any {
                    (s.x[it] >= 0.5f) == (qx == 1) && (s.y[it] >= 0.5f) == (qy == 1)
                })
            }
        }
    }

    private fun comboClear(lines: Int, combo: Int, b2b: Boolean = false) = GameEvent.LinesCleared(
        lines, com.oiuy.tetromino.game.ClearResult(lines, com.oiuy.tetromino.game.TSpin.NONE, b2b, combo, false, 0),
    )

    private fun totalTurn(event: GameEvent): Pair<Double, Double> {
        val s = BackgroundScene(Random(4), count = 10)
        val before = s.rotation.copyOf()
        s.onEvent(event)
        var t = 0.0
        var spinningUntil = 0.0
        val turned = DoubleArray(s.count)
        while (t < 8.0) {
            val r0 = s.rotation.copyOf()
            s.advance(1.0 / 60); t += 1.0 / 60
            for (i in 0 until s.count) {
                var d = s.rotation[i] - r0[i]
                if (d > 180) d -= 360; if (d < -180) d += 360
                turned[i] += abs(d)
            }
            if ((0 until s.count).any { abs(s.spin[it]) > 5.0 }) spinningUntil = t
        }
        return turned.average() to spinningUntil
    }

    @Test fun combosSpinTheBackgroundFurtherAndLonger() {
        val (plainTurn, plainTime) = totalTurn(comboClear(2, 0))
        val (comboTurn, comboTime) = totalTurn(comboClear(2, 5))
        assertTrue("turns further ($comboTurn vs $plainTurn)", comboTurn > plainTurn * 1.3)
        assertTrue("spins longer ($comboTime vs $plainTime)", comboTime > plainTime)
    }

    @Test fun eachClearSizeGetsAClearlyBiggerWave() {
        val strengths = (1..4).map { com.oiuy.tetromino.game.ClearStrength.forLines(it) }
        for (i in 1 until 4) {
            val a = strengths[i - 1]; val b = strengths[i]
            assertTrue(WaveTiming.durationFor(b) > WaveTiming.durationFor(a) + 0.15)
            assertTrue(WaveTiming.bandFractionFor(b) > WaveTiming.bandFractionFor(a) + 0.07f)
            assertTrue(WaveTiming.intensityFor(b) > WaveTiming.intensityFor(a))
            assertTrue(BackgroundScene.pushKickFor(b) > BackgroundScene.pushKickFor(a) * 1.5)
        }
        assertEquals(0, WaveTiming.echoes(strengths[2]))
        assertEquals(1, WaveTiming.echoes(strengths[3]))
    }

    @Test fun deeperCombosGetMoreEchoesAndAStrongerPush() {
        val shallow = comboClear(1, 1).strength
        val deep = comboClear(1, 6).strength
        assertTrue(WaveTiming.echoes(deep) > WaveTiming.echoes(shallow))
        assertTrue(WaveTiming.durationFor(deep) > WaveTiming.durationFor(shallow))
        assertTrue(BackgroundScene.pushKickFor(deep) > BackgroundScene.pushKickFor(shallow))
        assertTrue(RotationImpulse.boost(1, deep) > RotationImpulse.boost(1, shallow))
    }

    @Test fun combosMakeTheRainbowLongerTallerAndAddEchoes() {
        assertTrue(WaveTiming.durationFor(4f) > WaveTiming.durationFor(1f))
        assertTrue(WaveTiming.bandFractionFor(4f) > WaveTiming.bandFractionFor(1f))
        assertTrue(WaveTiming.glowFor(4f) > WaveTiming.glowFor(1f))
        assertEquals(0, WaveTiming.echoes(1f))
        val s = BackgroundScene(Random(9), count = 10)
        s.onEvent(comboClear(4, 4, b2b = true))
        assertTrue("main wave plus echoes", s.activeWaves >= 2)
        assertTrue("echo starts later", (0 until BackgroundScene.MAX_WAVES).any { s.waveActive[it] && s.waveElapsed[it] < 0.0 })
    }

    @Test fun aClearPushesTheFarPlaneAndItSettlesBack() {
        val s = BackgroundScene(Random(2), count = 9)
        s.onEvent(GameEvent.LinesCleared(4))
        var peak = 0f
        var nearAtPeak = 0f
        var farAtPeak = 0f
        repeat(30) {
            s.advance(1.0 / 60)
            val near = s.pushScale(s.count - 1)
            if (near > peak) { peak = near; nearAtPeak = near; farAtPeak = s.pushScale(0) }
        }
        assertTrue("zooms in ($peak)", peak > 1.01f)
        assertTrue("near shapes zoom more", nearAtPeak >= farAtPeak)
        repeat(300) { s.advance(1.0 / 60) }
        assertEquals(1f, s.pushScale(0), 1e-3f)
    }

    @Test fun theFarPlaneSlidesAgainstThePiece() {
        val s = BackgroundScene(Random(2), count = 9)
        val x0 = s.driftX(s.count - 1)
        s.setParallaxTarget(1f)
        repeat(120) { s.advance(1.0 / 60) }
        assertTrue(s.parallax > 0.9f)
        // Drift itself changes over 2 s, but parallax dominates for the nearest shape.
        assertTrue(s.driftX(s.count - 1) < x0)
    }

    @Test fun eachLevelBringsItsOwnShapesWithACrossFade() {
        val s = BackgroundScene(Random(3), count = 12)
        s.setLevel(1)
        assertEquals(1f, s.themeFade, 0f)
        val first = BackgroundThemes.forLevel(1).kinds
        assertTrue(s.kinds.all { it in first })
        s.setLevel(7)
        assertTrue("fading in", s.themeFade < 0.01f)
        assertTrue(s.previousKinds.all { it in first })
        val blocks = BackgroundThemes.forLevel(7).kinds
        assertTrue(s.kinds.all { it in blocks })
        repeat(120) { s.advance(1.0 / 60) }
        assertEquals(1f, s.themeFade, 1e-6f)
    }

    @Test fun theBackgroundFollowsTheBlockStyleNotTheLevelNumber() {
        val s = BackgroundScene(Random(3), count = 12)
        val voxel = BackgroundThemes.forStyle(com.oiuy.tetromino.ui.TileStyle.VOXEL)
        s.setLevel(1, com.oiuy.tetromino.ui.TileStyle.VOXEL.ordinal)
        assertTrue(s.kinds.all { it in voxel.kinds })
        // Same level, new game with another style: the theme still changes.
        val candy = BackgroundThemes.forStyle(com.oiuy.tetromino.ui.TileStyle.CANDY)
        s.setLevel(1, com.oiuy.tetromino.ui.TileStyle.CANDY.ordinal)
        assertTrue(s.kinds.all { it in candy.kinds })
        repeat(120) { s.advance(1.0 / 60) }
        // A picked style keeps its theme when the level goes up; only the motion changes.
        val kinds = s.kinds.copyOf()
        s.setLevel(2, com.oiuy.tetromino.ui.TileStyle.CANDY.ordinal)
        assertArrayEquals(kinds, s.kinds)
        assertEquals(1f, s.themeFade, 0f)
    }

    @Test fun higherLevelsMoveTheBackgroundFaster() {
        assertEquals(1.0, BackgroundScene.motionFor(1), 1e-9)
        for (l in 1 until 13) assertTrue(BackgroundScene.motionFor(l + 1) > BackgroundScene.motionFor(l))
        assertEquals(4.0, BackgroundScene.motionFor(30), 1e-9)

        fun idleTurn(level: Int): Double {
            val s = BackgroundScene(Random(6), count = 10)
            s.setLevel(level)
            val before = s.rotation.copyOf()
            repeat(60) { s.advance(1.0 / 60) }
            return (0 until s.count).sumOf {
                var d = s.rotation[it] - before[it]
                while (d > 180) d -= 360
                while (d < -180) d += 360
                abs(d)
            }
        }
        assertEquals("level 1 only turns on clears", 0.0, idleTurn(1), 1e-9)
        assertTrue(idleTurn(10) > idleTurn(3))
        assertTrue(idleTurn(3) > 0.0)
    }

    @Test fun motionEasesUpWhenTheLevelRises() {
        val s = BackgroundScene(Random(6), count = 10)
        s.setLevel(1)
        s.setLevel(9)
        assertEquals(1.0, s.motion, 1e-9)
        repeat(180) { s.advance(1.0 / 60) }
        assertEquals(BackgroundScene.motionFor(9), s.motion, 0.05)
    }

    @Test fun blockShapesHaveClosedOutlines() {
        for (k in listOf(ShapeKind.TEE, ShapeKind.ELL, ShapeKind.ZIG, ShapeKind.CROSS, ShapeKind.BAR)) {
            val o = k.outline!!
            assertTrue(o.size >= 8 && o.size % 2 == 0)
            assertTrue(o.all { it in -1f..1f })
        }
    }
}
