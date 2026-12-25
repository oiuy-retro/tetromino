package com.oiuy.tetromino.ui

import android.app.ActivityManager
import android.os.Debug
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import com.oiuy.tetromino.EmptyComposeActivity
import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AiPlayer
import com.oiuy.tetromino.game.*
import com.oiuy.tetromino.sound.GameSounds
import com.oiuy.tetromino.sound.Soundscape
import com.oiuy.tetromino.ui.background.BackgroundScene
import com.oiuy.tetromino.ui.fx.*
import com.oiuy.tetromino.versus.*
import kotlinx.coroutines.isActive
import org.junit.Test
import kotlin.random.Random

/** Scratch: plays the real screens on a device with the computer at the controls. */
class SoakTest {
    private val seconds = 150L

    @Composable
    private fun Play(versus: Boolean, surge: Boolean, sounds: GameSounds) {
        var id by remember { mutableIntStateOf(0) }
        val rules = VersusRules.entries[id % 2]
        val auto = remember(id) { AiPlayer(if (id % 3 == 0) AiLevel.LEVEL_12 else AiLevel.LEVEL_20, true, Random.Default) }
        val match = remember(id) { if (versus) VersusMatch(rules, AiLevel.LEVEL_19, 1 + id % 15, autoPlayer = auto, surge = surge) else null }
        val game = remember(id) { match?.player ?: Game(startLevel = 1 + id % 15, surgeEnabled = surge) }
        var frame by remember { mutableLongStateOf(0L) }
        val scene = remember { BackgroundScene() }
        val popups = remember(id) { ScorePopups() }
        val kick = remember(id) { FieldKick() }
        val ripple = remember(id) { DropRipple() }
        val styles = remember(id) { TileStyleOrder.forNewGame(null) }
        LaunchedEffect(id) {
            var last = -1L
            var over = 0.0
            while (isActive) {
                withFrameNanos { now ->
                    val dt = if (last >= 0) ((now - last) / 1e9).coerceAtMost(0.1) else 0.0
                    last = now
                    repeat(3) {
                        if (match != null) match.tick(dt) else { auto.update(game, dt); game.tick(dt) }
                    }
                    game.events.drain {
                        scene.onEvent(it); popups.onEvent(it); kick.onEvent(it); ripple.onEvent(it)
                        sounds.onEvent(it, now / 1e9)
                    }
                    match?.cpu?.events?.drain { }
                    scene.setLevel(game.level, styles.styleFor(game.level).ordinal)
                    scene.advance(dt); popups.advance(dt); kick.advance(dt); ripple.advance(dt)
                    if (game.state == GameState.OVER) over += dt
                    frame++
                }
                if (over > 5.0 || (id % 4 == 3 && game.lines > 60)) { id++; Log.i("SOAK", "game $id"); return@LaunchedEffect }
            }
        }
        Box(Modifier.fillMaxSize().background(Bg)) {
            GameScaffold(
                game = game, frame = frame, highScore = 0, onPause = {}, onResume = {}, onRestart = {}, onExit = {}, onTap = {}, onMove = {},
                onSoftDrop = {}, onHardDrop = {}, onHold = {}, isGrounded = { false }, onSkipGameOver = {}, scene = scene, popups = popups,
                kick = kick, ripple = ripple, styles = styles, versus = match,
            )
        }
    }

    private fun soak(versus: Boolean, surge: Boolean) {
        ActivityScenario.launch(EmptyComposeActivity::class.java).use { s ->
            var sounds: GameSounds? = null
            s.onActivity { a ->
                val snd = GameSounds(a).also { sounds = it; it.setSoundscape(Soundscape.ARCADE) }
                a.setContent { Play(versus, surge, snd) }
            }
            for (i in 1..(seconds / 10)) {
                Thread.sleep(10_000)
                val m = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
                Log.i("SOAK", "versus=$versus surge=$surge t=${i * 10}s pss=${m.totalPss / 1024}MB native=${Debug.getNativeHeapAllocatedSize() shr 20}MB java=${(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) shr 20}MB")
            }
            s.onActivity { sounds?.release() }
        }
    }

    @Test fun solo() = soak(versus = false, surge = false)
    @Test fun versus() = soak(versus = true, surge = false)
    @Test fun soloSurge() = soak(versus = false, surge = true)
    @Test fun versusSurge() = soak(versus = true, surge = true)
}
