package com.oiuy.tetromino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oiuy.tetromino.Settings
import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AssistStyle
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.sound.GameSounds
import com.oiuy.tetromino.ui.background.BackgroundScene
import com.oiuy.tetromino.ui.fx.DropRipple
import com.oiuy.tetromino.ui.fx.FieldKick
import com.oiuy.tetromino.ui.fx.HapticScheduler
import com.oiuy.tetromino.ui.fx.Haptics
import com.oiuy.tetromino.ui.fx.ScorePopups
import com.oiuy.tetromino.versus.VersusMatch
import com.oiuy.tetromino.versus.VersusResult
import com.oiuy.tetromino.versus.VersusRules
import kotlinx.coroutines.isActive
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Sizes shared by the versus screen's layout. */
internal object VersusLayout {
    /** Share of the screen width the player's own field, previews and hold get; the CPU board has the rest. */
    const val PLAYER_FRACTION = 0.72f

    /** "1:05" from seconds left, rounded up so the clock reads 0:00 only when time is really up. */
    fun clock(seconds: Double): String {
        val s = ceil(seconds.coerceAtLeast(0.0)).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }
}

/** A match against the computer: the player's board on the left, the CPU's smaller one on the right. */
@Composable
fun VersusScreen(
    rules: VersusRules,
    aiLevel: AiLevel,
    startLevel: Int,
    fixedTileStyle: TileStyle?,
    tapRotatesClockwise: Boolean,
    onExit: () -> Unit,
    sounds: GameSounds? = null,
    /** One-hand rotation assist level, or null when it is off. */
    rotationAssist: AiLevel? = null,
    /** Hype mode level for the player's side, or null when it is off. */
    hype: AiLevel? = null,
    /** What the rotation assist and hype mode aim for. */
    assistStyle: AssistStyle = AssistStyle.BALANCED,
    /** Surge for both sides (Options > Gameplay). */
    surge: Boolean = false,
) {
    var matchId by remember { mutableIntStateOf(0) }
    val match = remember(matchId) { VersusMatch(rules, aiLevel, startLevel, assist = rotationAssist, hype = hype, assistStyle = assistStyle, surge = surge) }
    val game = match.player
    var frame by remember { mutableLongStateOf(0L) }
    var frameClock by remember { mutableIntStateOf(0) }
    val scene = remember { BackgroundScene() }
    val popups = remember(matchId) { ScorePopups() }
    val context = LocalContext.current
    val haptics = remember { Haptics(context.applicationContext) }
    val hapticPlan = remember(matchId) { HapticScheduler() }
    val kick = remember(matchId) { FieldKick() }
    val ripple = remember(matchId) { DropRipple() }
    val styles = remember(matchId) { TileStyleOrder.forNewGame(fixedTileStyle) }

    CrashNotes("Versus CPU level ${aiLevel.ordinal + 1} (${rules.label})", game, styles)

    LaunchedEffect(match, frameClock) {
        var last = -1L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last >= 0) ((now - last) / 1e9).coerceAtMost(0.1) else 0.0
                if (last >= 0) match.tick(dt)
                last = now
                val clock = now / 1e9
                game.events.drain {
                    scene.onEvent(it)
                    popups.onEvent(it)
                    kick.onEvent(it)
                    ripple.onEvent(it)
                    hapticPlan.onEvent(it, clock)
                    sounds?.onEvent(it, clock)
                }
                // The CPU's own clears and drops stay quiet; only its garbage reaches the player.
                match.cpu.events.drain { }
                if (game.state == GameState.PAUSED) {
                    hapticPlan.cancel()
                    sounds?.cancelPending()
                } else {
                    scene.setLevel(game.level, styles.styleFor(game.level).ordinal)
                    scene.advance(dt)
                    popups.advance(dt)
                    kick.advance(dt)
                    ripple.advance(dt)
                    hapticPlan.due(clock) { haptics.play(it) }
                }
                frame++
            }
        }
    }

    DisposableEffect(sounds) { onDispose { sounds?.cancelPending() } }

    GameLifecycleEffect(
        game = game,
        onRestartFrameClock = { frameClock++ },
        onInvalidate = { frame++ },
    )

    val live = { match.result == null && !match.isCountingDown }

    BackHandler {
        if (game.state == GameState.PLAYING && match.result == null) { match.pause(); frame++ } else onExit()
    }

    val f = frame
    GameScaffold(
        game = game,
        frame = f,
        highScore = 0L,
        onPause = { match.pause(); frame++ },
        onResume = { match.resume(); frame++ },
        onRestart = { matchId++ },
        onExit = onExit,
        onTap = { if (live()) { if (tapRotatesClockwise) game.rotateCw() else game.rotateCcw(); frame++ } },
        onMove = { dir -> if (live()) { if (dir < 0) game.moveLeft() else game.moveRight(); frame++ } },
        onSoftDrop = { active -> game.setSoftDrop(active && live()) },
        onHardDrop = { if (live()) { game.hardDrop(); frame++ } },
        onHold = { if (live()) { game.hold(); frame++ } },
        isGrounded = { game.isGrounded() },
        onSkipGameOver = { match.skipToResult(); frame++ },
        scene = scene,
        popups = popups,
        kick = kick,
        ripple = ripple,
        styles = styles,
        versus = match,
        onSkipResult = { match.skipToResult(); frame++ },
    )
}

/**
 * The CPU's side: its name and level, its board (with its own garbage meter), its score and, when
 * Surge is on, its own surge meter: the same gauge as the player's, down by the CPU's floor just
 * right of its garbage meter, with its percentage (or seconds left) beside the score.
 */
@Composable
internal fun VersusPanel(
    match: VersusMatch,
    frame: Long,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    maxCell: Float,
    labelSp: TextUnit,
    valueSp: TextUnit,
    drawCpuBoard: DrawScope.() -> Unit,
) {
    frame
    val density = LocalDensity.current
    val cpu = match.cpu
    val showSurge = cpu.surgeEnabled && cpu.state != GameState.OVER && match.result == null
    val textPx = with(density) {
        (labelSp.value * (if (showSurge) 3.4f else 2.2f) + valueSp.value * 2.4f).sp.toPx()
    }
    val meterW = maxCell * (if (showSurge) 0.3f + CPU_SURGE_COLUMN else 0.3f)
    val cell = minOf(
        maxCell,
        ((width * 0.9f) - meterW) / Game.WIDTH,
        ((height - textPx) * 0.95f) / Game.VISIBLE_HEIGHT,
    ).coerceAtLeast(2f)
    val boardW = cell * Game.WIDTH
    val boardH = cell * Game.VISIBLE_HEIGHT
    val surgeX = boardW + cell * 0.36f
    val surgeW = cell * CPU_SURGE_WIDTH
    val panelW = if (showSurge) surgeX + surgeW + cell * 0.06f else boardW + cell * 0.3f
    Column(
        Modifier
            .offset { IntOffset((left + (width - panelW) / 2f).roundToInt(), top.roundToInt()) }
            .width(with(density) { panelW.toDp() }),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            "CPU",
            color = Color.LightGray, fontSize = labelSp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            "Level ${match.aiLevel.ordinal + 1}",
            color = Color(0xFF80DEEA), fontSize = labelSp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Canvas(Modifier.size(with(density) { panelW.toDp() }, with(density) { boardH.toDp() })) {
            frame
            inset(0f, 0f, size.width - boardW, 0f) { drawCpuBoard() }
            drawRect(
                Color(0xFF606070),
                topLeft = Offset.Zero,
                size = androidx.compose.ui.geometry.Size(boardW, boardH),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f),
            )
            if (cpu.incomingGarbage > 0) {
                drawGarbageMeter(cpu.incomingGarbage, boardW + cell * 0.06f, boardH, cell)
            }
            if (showSurge) {
                val h = cell * 7f
                inset(surgeX, size.height - h, (size.width - surgeX - surgeW).coerceAtLeast(0f), 0f) {
                    drawSurgeMeter(cpu, line = (surgeW / 26f).coerceIn(0.35f, 1f))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("SCORE", color = Color.Gray, fontSize = labelSp, maxLines = 1)
        Text(
            cpu.score.toString(), color = Color.White, fontSize = valueSp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text("LINES", color = Color.Gray, fontSize = labelSp, maxLines = 1)
        Text(cpu.lines.toString(), color = Color.White, fontSize = valueSp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (showSurge) {
            Row {
                Text("SURGE ", color = Color.Gray, fontSize = labelSp, maxLines = 1)
                Text(
                    surgeLabel(cpu), color = surgeTint(cpu), fontSize = labelSp,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
        }
    }
}

/** Width of the CPU's surge gauge, in the CPU board's cells. */
private const val CPU_SURGE_WIDTH = 0.55f
/** Width the CPU's surge gauge adds beside its board, gaps included, in cells. */
private const val CPU_SURGE_COLUMN = 0.06f + CPU_SURGE_WIDTH + 0.06f

/** "3, 2, 1" over both boards before play starts. Touches wait until it ends. */
@Composable
internal fun VersusCountdown(match: VersusMatch, frame: Long, titleSp: TextUnit, clearSp: TextUnit) {
    frame
    Column(
        Modifier.fillMaxSize().background(Color(0x66000000))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(match.rules.label, color = Color.LightGray, fontSize = clearSp)
        Text("vs CPU level ${match.aiLevel.ordinal + 1} (${match.aiLevel.label})", color = Color(0xFF80DEEA), fontSize = clearSp)
        Spacer(Modifier.height(12.dp))
        Text(
            ceil(match.countdown).toInt().coerceAtLeast(1).toString(),
            color = Color.White, fontSize = titleSp * 3, style = displayStyle(),
        )
    }
}

/**
 * Once the match is decided: a short pause (a tap skips it) so the end can be seen, then the
 * result with both scores, Rematch and Menu.
 */
@Composable
internal fun VersusResultLayer(
    match: VersusMatch,
    frame: Long,
    titleSp: TextUnit,
    clearSp: TextUnit,
    onRematch: () -> Unit,
    onExit: () -> Unit,
    onSkip: () -> Unit,
) {
    frame
    if (!match.showResult) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    onSkip()
                }
            },
        )
        return
    }
    val (title, color) = when (match.result) {
        VersusResult.WIN -> "You win!" to Color(0xFF69F0AE)
        VersusResult.LOSS -> "CPU wins" to Color(0xFFFF8A80)
        else -> "Draw" to Color(0xFFFFE57F)
    }
    Overlay {
        Text(title, fontSize = titleSp * 1.4f, color = color, style = displayStyle())
        Text(match.resultReason, color = Color.Gray)
        Spacer(Modifier.height(16.dp))
        Row {
            ResultColumn("You", match.player)
            Spacer(Modifier.width(32.dp))
            ResultColumn("CPU level ${match.aiLevel.ordinal + 1}", match.cpu)
        }
        if (match.rules == VersusRules.BATTLE) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Garbage sent: you ${match.player.garbageSent}, CPU ${match.cpu.garbageSent}",
                color = Color.LightGray, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRematch) { Text("Rematch") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onExit) { Text("Menu") }
    }
}

@Composable
private fun ResultColumn(name: String, game: Game) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, color = Color.LightGray)
        Text(game.score.toString(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("${game.lines} lines", color = Color.Gray, fontSize = 13.sp)
    }
}

/** Pick the rules and the CPU's level, then start the match. Choices are saved for next time. */
@Composable
fun VersusSetupScreen(settings: Settings, onStart: () -> Unit, onBack: () -> Unit) {
    var rules by remember { mutableStateOf(settings.versusRules) }
    var level by remember { mutableStateOf(settings.aiLevel) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Versus CPU", fontSize = 30.sp, color = Color.White, style = displayStyle())
        Spacer(Modifier.height(24.dp))
        Text("Rules", color = Color.White, fontSize = 18.sp)
        for (option in VersusRules.entries) {
            ChoiceRow(option.label, option.description, rules == option) {
                rules = option
                settings.versusRules = option
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("CPU level", color = Color.White, fontSize = 18.sp)
        AiLevel.entries.forEachIndexed { i, option ->
            ChoiceRow("${i + 1}. ${option.label}", option.description, level == option) {
                level = option
                settings.aiLevel = option
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Both sides start at level ${settings.startLevel} (set in Options). Versus games don't change your high score.",
            color = Color.Gray, fontSize = 13.sp,
        )
        Spacer(Modifier.height(24.dp))
        Row {
            Button(onClick = onStart) { Text("Start") }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color.White)
            Text(description, color = Color.Gray, fontSize = 13.sp)
        }
    }
}
