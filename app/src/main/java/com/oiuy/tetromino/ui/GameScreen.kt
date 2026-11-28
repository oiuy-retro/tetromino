package com.oiuy.tetromino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oiuy.tetromino.Settings
import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.TSpin
import kotlinx.coroutines.isActive
import kotlin.math.abs

private fun PieceType.color() = Color(argb)

@Composable
fun GameScreen(settings: Settings, onExit: () -> Unit) {
    var gameId by remember { mutableIntStateOf(0) }
    val game = remember(gameId) { Game(startLevel = settings.startLevel) }
    val tapCw = remember { settings.tapRotatesClockwise }
    var frame by remember { mutableLongStateOf(0L) }
    var highScore by remember { mutableLongStateOf(settings.highScore) }
    var cellPx by remember { mutableFloatStateOf(40f) }

    // Game loop: advance gravity / lock delay once per display frame.
    LaunchedEffect(game) {
        var last = -1L
        var savedOver = false
        while (isActive) {
            withFrameNanos { now ->
                if (last >= 0) game.tick(((now - last) / 1e9).coerceAtMost(0.1))
                last = now
                frame++
            }
            if (game.state == GameState.OVER && !savedOver) {
                savedOver = true
                if (game.score > settings.highScore) { settings.highScore = game.score; highScore = game.score }
            }
        }
    }

    // Pause whenever the app leaves the foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, game) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) { game.pause(); frame++ }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (game.state == GameState.PLAYING) { game.pause(); frame++ } else onExit()
    }

    val f = frame // read so the screen redraws each frame

    Column(Modifier.fillMaxSize().padding(8.dp)) {
        // Stats bar
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Stat("SCORE", game.score.toString(), Modifier.weight(1.4f))
            Stat("LEVEL", game.level.toString(), Modifier.weight(1f))
            Stat("LINES", game.lines.toString(), Modifier.weight(1f))
            TextButton(onClick = { game.pause(); frame++ }) { Text("II", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
        Text(clearText(game.lastClear), color = Color(0xFFFFD54F), fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().height(20.dp))

        Box(Modifier.fillMaxWidth().weight(1f)) {
            Row(
                Modifier.fillMaxSize().gestures(
                    key = game,
                    cellPx = { cellPx },
                    onTap = { if (tapCw) game.rotateCw() else game.rotateCcw(); frame++ },
                    onMove = { dir -> if (dir < 0) game.moveLeft() else game.moveRight(); frame++ },
                    onHardDrop = { game.hardDrop(); frame++ },
                    onHold = { game.hold(); frame++ },
                ),
                horizontalArrangement = Arrangement.Center,
            ) {
                Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("HOLD", color = Color.LightGray, fontSize = 12.sp)
                    MiniPiece(game.hold, dim = !game.canHold, f)
                }
                Spacer(Modifier.width(6.dp))
                Canvas(
                    Modifier.fillMaxHeight().aspectRatio(0.5f, matchHeightConstraintsFirst = true)
                        .border(2.dp, Color(0xFF606070))
                        .onSizeChanged { cellPx = it.width / Game.WIDTH.toFloat() }
                ) { f; drawBoard(game) }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NEXT", color = Color.LightGray, fontSize = 12.sp)
                    game.nextQueue(Game.PREVIEW).forEachIndexed { i, t ->
                        MiniPiece(t, dim = false, f, scale = if (i == 0) 1f else 0.8f)
                    }
                }
            }

            when (game.state) {
                GameState.PAUSED -> Overlay {
                    Text("Paused", fontSize = 32.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { game.resume(); frame++ }) { Text("Resume") }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { gameId++ }) { Text("Restart") }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onExit) { Text("Quit to menu") }
                }
                GameState.OVER -> Overlay {
                    Text("Game Over", fontSize = 32.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("(${game.gameOverReason})", color = Color.Gray)
                    Spacer(Modifier.height(12.dp))
                    Text("Score ${game.score}", color = Color.White, fontSize = 20.sp)
                    Text("Lines ${game.lines}  •  Level ${game.level}", color = Color.LightGray)
                    Text("High score $highScore", color = Color.LightGray)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { gameId++ }) { Text("Restart") }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onExit) { Text("Menu") }
                }
                else -> {}
            }
        }
    }
}

private fun clearText(c: ClearResult?): String {
    if (c == null) return ""
    val parts = ArrayList<String>()
    if (c.backToBack) parts += "B2B"
    val name = when (c.tSpin) {
        TSpin.FULL -> "T-SPIN"
        TSpin.MINI -> "MINI T-SPIN"
        TSpin.NONE -> ""
    }
    val lines = arrayOf("", "SINGLE", "DOUBLE", "TRIPLE", "TETRIS")[c.lines]
    parts += listOf(name, lines).filter { it.isNotEmpty() }.joinToString(" ")
    if (c.combo > 0) parts += "COMBO ${c.combo}"
    if (c.perfectClear) parts += "PERFECT CLEAR"
    return parts.joinToString("  ") + "  +${c.points}"
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Color.Gray, fontSize = 11.sp)
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Overlay(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
private fun MiniPiece(type: PieceType?, dim: Boolean, frame: Long, scale: Float = 1f) {
    Canvas(Modifier.size((56 * scale).dp, (40 * scale).dp)) {
        frame
        if (type == null) return@Canvas
        val cells = type.states[0]
        val minC = cells.minOf { it.first }; val maxC = cells.maxOf { it.first }
        val minR = cells.minOf { it.second }; val maxR = cells.maxOf { it.second }
        val w = maxC - minC + 1; val h = maxR - minR + 1
        val cell = minOf(size.width / 4.4f, size.height / 2.4f)
        val ox = (size.width - w * cell) / 2; val oy = (size.height - h * cell) / 2
        val color = if (dim) Color.Gray else type.color()
        for ((c, r) in cells) drawCell(Offset(ox + (c - minC) * cell, oy + (r - minR) * cell), cell, color)
    }
}

private fun DrawScope.drawCell(topLeft: Offset, cell: Float, color: Color, ghost: Boolean = false) {
    if (ghost) {
        drawRect(color.copy(alpha = 0.25f), topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f))
        drawRect(color.copy(alpha = 0.7f), topLeft + Offset(2f, 2f), Size(cell - 4f, cell - 4f), style = Stroke(2f))
    } else {
        drawRect(color, topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f))
        drawRect(Color.White.copy(alpha = 0.25f), topLeft + Offset(1f, 1f), Size(cell - 2f, cell * 0.18f))
    }
}

private fun DrawScope.drawBoard(game: Game) {
    val cell = size.width / Game.WIDTH
    drawRect(Color(0xFF181822))
    for (x in 1 until Game.WIDTH) drawLine(Color(0xFF24242E), Offset(x * cell, 0f), Offset(x * cell, size.height))
    for (y in 1 until Game.VISIBLE_HEIGHT) drawLine(Color(0xFF24242E), Offset(0f, y * cell), Offset(size.width, y * cell))
    fun pos(x: Int, y: Int) = Offset(x * cell, (Game.VISIBLE_HEIGHT - 1 - y) * cell)
    for (y in 0 until Game.VISIBLE_HEIGHT) for (x in 0 until Game.WIDTH) {
        game.board[y][x]?.let { drawCell(pos(x, y), cell, it.color()) }
    }
    val cur = game.current ?: return
    if (game.state != GameState.OVER) {
        game.ghost()?.let { g -> for (c in g.cells()) if (c.y < Game.VISIBLE_HEIGHT) drawCell(pos(c.x, c.y), cell, cur.type.color(), ghost = true) }
    }
    for (c in cur.cells()) if (c.y < Game.VISIBLE_HEIGHT) drawCell(pos(c.x, c.y), cell, cur.type.color())
}

/**
 * Touch controls:
 *  - tap (finger barely moves, released quickly): rotate
 *  - horizontal drag: one cell of movement per ~0.9 cell-width of finger travel (stays in sync with the finger)
 *  - swipe down (decided on release): hard drop
 *  - swipe up (decided on release): hold
 * The first time the finger moves past the touch slop, the gesture locks to the dominant axis,
 * so a sideways drag can never become a drop/hold and a vertical swipe never shifts the piece.
 */
private fun Modifier.gestures(
    key: Any,
    cellPx: () -> Float,
    onTap: () -> Unit,
    onMove: (Int) -> Unit,
    onHardDrop: () -> Unit,
    onHold: () -> Unit,
): Modifier = pointerInput(key) {
    val slop = viewConfiguration.touchSlop
    val flingVelocity = 900.dp.toPx() // px per second
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var mode = 0 // 0 undecided, 1 horizontal, 2 vertical
        var anchorX = down.position.x
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(change.uptimeMillis, change.position)
            val dx = change.position.x - down.position.x
            val dy = change.position.y - down.position.y
            val cell = cellPx()
            if (mode == 0 && (abs(dx) > slop || abs(dy) > slop)) {
                mode = if (abs(dx) >= abs(dy)) 1 else 2
                anchorX = down.position.x
            }
            if (mode == 1) {
                val step = cell * 0.9f
                while (change.position.x - anchorX >= step) { onMove(1); anchorX += step }
                while (change.position.x - anchorX <= -step) { onMove(-1); anchorX -= step }
            }
            change.consume()
            if (!change.pressed) {
                val duration = change.uptimeMillis - down.uptimeMillis
                when (mode) {
                    0 -> if (duration < 350) onTap()
                    2 -> {
                        val vy = tracker.calculateVelocity().y
                        // Needs either a long swipe (2 cells) or a fast flick of at least one cell.
                        val far = abs(dy) >= cell * 2
                        val flick = abs(dy) >= cell && abs(vy) >= flingVelocity && vy * dy > 0
                        if (far || flick) { if (dy > 0) onHardDrop() else onHold() }
                    }
                }
                break
            }
        }
    }
}
