package com.oiuy.tetromino.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AiPlayer
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.ui.background.BackgroundScene
import com.oiuy.tetromino.ui.background.BackgroundSceneCanvas
import kotlinx.coroutines.isActive
import kotlin.random.Random

/** How long the finished demo game stays on screen before a new one starts. */
private const val DEMO_RESTART_SECONDS = 2.5

/** The demo CPU builds its stack up to about this many rows (of 20) and plays from up there. */
internal const val DEMO_STACK_GOAL = 13

/**
 * Behind the home screen: the level 20 Grandmaster CPU playing a game of its own, dimmed under
 * the menu, keeping its stack most of the way up the field so there is always plenty to see, with the far background reacting to its clears. Surge and the block style follow
 * Options. When the game ends a new one starts.
 */
@Composable
fun HomeDemo(fixedTileStyle: TileStyle?, surge: Boolean, modifier: Modifier = Modifier) {
    var demoId by remember { mutableIntStateOf(0) }
    val game = remember(demoId) { Game(startLevel = 1, random = Random.Default, surgeEnabled = surge) }
    val cpu = remember(demoId) {
        AiPlayer(AiLevel.LEVEL_20.profile, scoreAttack = true, stackGoal = DEMO_STACK_GOAL)
    }
    val styles = remember(demoId) { TileStyleOrder.forNewGame(fixedTileStyle) }
    val scene = remember { BackgroundScene() }
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(game) {
        var last = -1L
        var overFor = 0.0
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last >= 0) ((now - last) / 1e9).coerceAtMost(0.1) else 0.0
                last = now
                if (dt > 0.0) {
                    cpu.update(game, dt)
                    game.tick(dt)
                }
                game.events.drain { scene.onEvent(it) }
                scene.setLevel(game.level, styles.styleFor(game.level).ordinal)
                scene.advance(dt)
                if (game.state == GameState.OVER) overFor += dt
                frame++
            }
            if (overFor >= DEMO_RESTART_SECONDS) {
                demoId++
                return@LaunchedEffect
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        BackgroundSceneCanvas(scene, frame, Modifier.fillMaxSize())
        val density = LocalDensity.current
        // The board fills most of the height, centred, and sits well back behind the menu.
        val cell = minOf(constraints.maxHeight * 0.9f / Game.VISIBLE_HEIGHT, constraints.maxWidth * 0.9f / Game.WIDTH)
        val w = cell * Game.WIDTH
        val h = cell * Game.VISIBLE_HEIGHT
        val x = (constraints.maxWidth - w) / 2f
        val y = (constraints.maxHeight - h) / 2f
        with(density) {
            Canvas(
                Modifier
                    .offset(x.toDp(), y.toDp())
                    .size(w.toDp(), h.toDp())
                    .alpha(0.42f),
            ) {
                frame
                setFrameTileStyle(styles.styleFor(game.level), game.level)
                drawBoard(game, drawLeaving = true)
            }
        }
        // A dark veil so the menu reads clearly over the moving game.
        Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xFF101018).copy(alpha = 0.35f)) }
    }
}
