package com.oiuy.tetromino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import com.oiuy.tetromino.ui.fx.DropRipple
import com.oiuy.tetromino.ui.fx.FieldKick
import com.oiuy.tetromino.ui.fx.HapticScheduler
import com.oiuy.tetromino.ui.fx.Haptics
import com.oiuy.tetromino.ui.fx.ScorePopups
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import com.oiuy.tetromino.game.Cell
import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameOverEffect
import com.oiuy.tetromino.game.GameOverSection
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.game.HardDropEffect
import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.RotationAssist
import com.oiuy.tetromino.ai.AssistStyle
import com.oiuy.tetromino.ai.HypeDealer
import com.oiuy.tetromino.game.Bag
import com.oiuy.tetromino.game.PieceSource
import com.oiuy.tetromino.game.TrueRandom
import com.oiuy.tetromino.game.LineClearEffect
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.TSpin
import com.oiuy.tetromino.sound.GameSounds
import com.oiuy.tetromino.ui.background.BackgroundScene
import com.oiuy.tetromino.ui.background.BackgroundSceneCanvas
import com.oiuy.tetromino.versus.VersusMatch
import com.oiuy.tetromino.versus.VersusRules
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private fun PieceType.color() = Color(argb)

@Composable
fun GameScreen(
    startLevel: Int,
    /** Block style picked in Options for every level, or null to shuffle the styles each game. */
    fixedTileStyle: TileStyle? = null,
    tapRotatesClockwise: Boolean,
    highScore: Long,
    onHighScore: (Long) -> Unit,
    onExit: () -> Unit,
    sounds: GameSounds? = null,
    /** One-hand rotation assist level, or null when it is off. */
    rotationAssist: AiLevel? = null,
    /** Hype mode level, or null when it is off. */
    hype: AiLevel? = null,
    /** Classic: every piece picked at random on its own, with no 7-bag. */
    trueRandom: Boolean = false,
    /** What the rotation assist and hype mode aim for. */
    assistStyle: AssistStyle = AssistStyle.BALANCED,
    /** Surge: a button starts a spell where cleared lines pack at the bottom into one big clear. */
    surge: Boolean = false,
) {
    var gameId by remember { mutableIntStateOf(0) }
    val game = remember(gameId) {
        val assist = rotationAssist?.let { RotationAssist(it, style = assistStyle) }
        val base: PieceSource = if (trueRandom) TrueRandom() else Bag()
        Game(
            startLevel = startLevel,
            spawnRotation = assist?.let { a -> { g: Game -> a.rotationFor(g) } },
            pieceSource = hype?.let { HypeDealer(base, it, style = assistStyle) } ?: base,
            surgeEnabled = surge,
        )
    }
    var frame by remember { mutableLongStateOf(0L) }
    var best by remember(highScore) { mutableLongStateOf(highScore) }
    // Bumped on ON_RESUME so withFrameNanos is restarted if the previous clock hung.
    var frameClock by remember { mutableIntStateOf(0) }
    // Far-background scene. Kept across restarts; only advanced while the game is not paused.
    val scene = remember { BackgroundScene() }
    val popups = remember(gameId) { ScorePopups() }
    val context = LocalContext.current
    val haptics = remember { Haptics(context.applicationContext) }
    val hapticPlan = remember(gameId) { HapticScheduler() }
    val kick = remember(gameId) { FieldKick() }
    val ripple = remember(gameId) { DropRipple() }
    // Which block style each level uses, picked once per game and kept until the next game.
    val styles = remember(gameId) { TileStyleOrder.forNewGame(fixedTileStyle) }

    CrashNotes(if (trueRandom) "Classic" else "Marathon", game, styles)

    LaunchedEffect(game, frameClock) {
        var last = -1L
        var savedOver = false
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last >= 0) ((now - last) / 1e9).coerceAtMost(0.1) else 0.0
                if (last >= 0) game.tick(dt)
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
                if (game.state == GameState.PAUSED) {
                    hapticPlan.cancel()
                    sounds?.cancelPending()
                } else {
                    scene.setLevel(game.level, styles.styleFor(game.level).ordinal)
                    scene.setParallaxTarget(parallaxFor(game))
                    scene.advance(dt)
                    popups.advance(dt)
                    kick.advance(dt)
                    ripple.advance(dt)
                    hapticPlan.due(clock) { haptics.play(it) }
                }
                frame++
            }
            if (game.state == GameState.OVER && !savedOver) {
                savedOver = true
                if (game.score > best) { best = game.score; onHighScore(game.score) }
            }
        }
    }

    // Sounds still waiting to start (a level-up chime, a combo note) never outlive the game screen.
    DisposableEffect(sounds) { onDispose { sounds?.cancelPending() } }

    GameLifecycleEffect(
        game = game,
        onRestartFrameClock = { frameClock++ },
        onInvalidate = { frame++ },
    )

    BackHandler {
        if (game.state == GameState.PLAYING) { game.pause(); frame++ } else onExit()
    }

    val f = frame
    GameScaffold(
        game = game,
        frame = f,
        highScore = best,
        onPause = { game.pause(); frame++ },
        onResume = { game.resume(); frame++ },
        onRestart = { gameId++ },
        onExit = onExit,
        onTap = { if (tapRotatesClockwise) game.rotateCw() else game.rotateCcw(); frame++ },
        onMove = { dir -> if (dir < 0) game.moveLeft() else game.moveRight(); frame++ },
        onSoftDrop = { active -> game.setSoftDrop(active) },
        onHardDrop = { game.hardDrop(); frame++ },
        onHold = { game.hold(); frame++ },
        isGrounded = { game.isGrounded() },
        onSkipGameOver = { game.skipGameOverAnimation(); frame++ },
        scene = scene,
        popups = popups,
        kick = kick,
        ripple = ripple,
        styles = styles,
    )
}

/** -1..1 from the active piece's middle column, for the background's sideways parallax. */
private fun parallaxFor(game: Game): Float {
    val cur = game.current ?: return 0f
    val cells = cur.cells()
    val mid = (cells.minOf { it.x } + cells.maxOf { it.x } + 1) / 2f
    return (mid / Game.WIDTH) * 2f - 1f
}

/**
 * Kept so existing call sites that pass [com.oiuy.tetromino.Settings] still compile.
 */
@Composable
fun GameScreen(
    settings: com.oiuy.tetromino.Settings,
    sounds: GameSounds? = null,
    onExit: () -> Unit,
    /** Classic: true random pieces, with its own high score. */
    classic: Boolean = false,
) {
    GameScreen(
        startLevel = settings.startLevel,
        fixedTileStyle = settings.fixedTileStyle,
        tapRotatesClockwise = settings.tapRotatesClockwise,
        highScore = if (classic) settings.classicHighScore else settings.highScore,
        onHighScore = { if (classic) settings.classicHighScore = it else settings.highScore = it },
        onExit = onExit,
        sounds = sounds,
        rotationAssist = settings.rotationAssist,
        hype = settings.hype,
        trueRandom = classic,
        assistStyle = settings.assistStyle,
        surge = settings.surgeOn,
    )
}

@Composable
internal fun GameScaffold(
    game: Game,
    frame: Long,
    highScore: Long,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    onTap: () -> Unit,
    onMove: (Int) -> Unit,
    onSoftDrop: (Boolean) -> Unit,
    onHardDrop: () -> Unit,
    onHold: () -> Unit,
    isGrounded: () -> Boolean,
    onSkipGameOver: () -> Unit,
    scene: BackgroundScene? = null,
    popups: ScorePopups? = null,
    kick: FieldKick? = null,
    ripple: DropRipple? = null,
    styles: TileStyleOrder = TileStyleOrder.inOrder,
    /** A match against the computer: its board is shown beside this one. Null in single-player. */
    versus: VersusMatch? = null,
    onSkipResult: () -> Unit = {},
) {
    // Every block drawn this frame uses this game's style for the current level.
    tileStyle = styles.styleFor(game.level)
    tileLevel = game.level
    nextTileStyle = styles.styleFor(game.level + 1)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Far background first, so the playfield, previews and HUD draw over it.
        if (scene != null) BackgroundSceneCanvas(scene, frame, Modifier.fillMaxSize())
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = LocalDensity.current
        val fontScale = density.fontScale.coerceAtLeast(0.5f)
        val typo = GameLayoutMath.typography(screenW)
        val titleSp = pxToUnscaledSp(typo.valuePx, density.density, fontScale)
        val captionSp = pxToUnscaledSp(typo.captionPx, density.density, fontScale)
        val clearSp = pxToUnscaledSp(typo.clearPx, density.density, fontScale)
        val marginPx = with(density) { 6.dp.toPx() }
        val playH = (constraints.maxHeight - typo.hudHeightPx).coerceAtLeast(1f)
        // In a versus match the player's board takes the left part; the CPU's sits on the right.
        val playW = if (versus != null) screenW * VersusLayout.PLAYER_FRACTION else screenW
        val layout = GameLayoutMath.compute(playW, playH, marginPx)
        val fieldOriginY = typo.hudHeightPx + layout.field.y
        // Big clears jolt the playfield and flash it white; a single does neither.
        val kickX = (kick?.offsetX() ?: 0f) * layout.cell
        val kickY = (kick?.offsetY() ?: 0f) * layout.cell
        val kickFlash = kick?.flashAlpha() ?: 0f
        val kickLayer = Modifier.graphicsLayer(translationX = kickX, translationY = kickY)

        // The playfield floats above the far plane: a soft shadow falls on the background
        // around and below it (never under the see-through field itself).
        Canvas(Modifier.fillMaxSize()) {
            frame
            if (game.gameOverEffect == null) {
                drawFieldShadow(layout.field.x, fieldOriginY, layout.field.width, layout.field.height, layout.cell)
            }
        }

        Column(Modifier.fillMaxSize()) {
            // The HUD band is opaque so the background (and its rainbow wave) never sits behind the numbers.
            Row(
                Modifier.fillMaxWidth()
                    .background(Bg)
                    .height(with(density) { typo.scoreRowHeightPx.toDp() })
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Stat("SCORE", game.score.toString(), Modifier.weight(1.4f), captionSp, titleSp)
                if (versus?.rules == VersusRules.SCORE_ATTACK) {
                    Stat("LINES", game.lines.toString(), Modifier.weight(1f), captionSp, titleSp)
                    Stat("TIME", VersusLayout.clock(versus.timeLeft), Modifier.weight(1f), captionSp, titleSp)
                } else {
                    Stat("LEVEL", game.level.toString(), Modifier.weight(1f), captionSp, titleSp)
                    Stat("LINES", game.lines.toString(), Modifier.weight(1f), captionSp, titleSp)
                }
                if (game.state != GameState.OVER && versus?.result == null) {
                    PauseButton(
                        sizePx = typo.pauseButtonPx,
                        onClick = onPause,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            Text(
                if (game.isSurging) surgeText(game) else clearText(game.lastClear),
                color = if (game.isSurging) SurgeGlow else Color(0xFFFFD54F),
                fontSize = clearSp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = tightTextStyle(clearSp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Bg)
                    .height(with(density) { typo.clearBandHeightPx.toDp() })
                    .padding(horizontal = 6.dp),
            )

            Box(Modifier.fillMaxWidth().weight(1f).then(kickLayer)) {
                PlayArea(
                    game = game,
                    frame = frame,
                    layout = layout,
                    ripple = ripple,
                    onTap = onTap,
                    onMove = onMove,
                    onSoftDrop = onSoftDrop,
                    onHardDrop = onHardDrop,
                    onHold = onHold,
                    isGrounded = isGrounded,
                )
                if (game.surgeEnabled && game.state != GameState.OVER && versus?.result == null) {
                    SurgeGauge(game, frame, layout)
                }
            }
        }
        // Line-clear blocks are drawn over the playfield and HUD so they can grow
        // toward the player. Game-over falls are clipped to the playfield's top
        // edge, with the bottom left open. Overlays sit above this canvas.
        Canvas(Modifier.fillMaxSize().then(kickLayer)) {
            frame
            if (kickFlash > 0.004f) {
                drawRect(
                    Color.White.copy(alpha = kickFlash),
                    topLeft = Offset(layout.field.x, fieldOriginY),
                    size = Size(layout.field.width, layout.field.height),
                )
            }
            if (ripple != null && ripple.isActive && game.lineClearEffect == null && game.gameOverEffect == null) {
                drawRippleLift(game, ripple, Offset(layout.field.x, fieldOriginY), layout.cell)
            }
            game.lineClearEffect?.let { drawFlyingBlocks(it, Offset(layout.field.x, fieldOriginY), layout.cell) }
            game.gameOverEffect?.let { drawFallingGameOver(it, Offset(layout.field.x, fieldOriginY), layout.cell) }
            if (versus != null) {
                drawGarbageMeter(game.incomingGarbage, layout.field.right + layout.cell * 0.06f, fieldOriginY + layout.field.height, layout.cell)
            }
        }
        if (versus != null) {
            val panelX = layout.group.right
            VersusPanel(
                match = versus,
                frame = frame,
                left = panelX,
                top = fieldOriginY,
                width = (screenW - panelX).coerceAtLeast(1f),
                height = (screenH - fieldOriginY).coerceAtLeast(1f),
                maxCell = layout.cell * 0.62f,
                labelSp = captionSp,
                valueSp = clearSp,
            ) { drawBoard(versus.cpu, drawLeaving = true) }
        }
        if (popups != null && popups.items.isNotEmpty()) {
            // In a match the popups sit over the player's own field, clear of the CPU's board.
            val popupX = if (versus != null) layout.field.x + layout.field.width / 2f else screenW / 2f
            ScorePopupLayer(popups, frame, popupX, screenH / 2f, layout.cell)
        }
        if (versus != null && game.state != GameState.PAUSED) {
            when {
                versus.result != null -> VersusResultLayer(versus, frame, titleSp, clearSp, onRestart, onExit, onSkipResult)
                versus.isCountingDown -> VersusCountdown(versus, frame, titleSp, clearSp)
            }
        }
        when (game.state) {
            GameState.PAUSED -> Overlay {
                Text("Paused", fontSize = titleSp, color = Color.White, style = displayStyle())
                Spacer(Modifier.height(24.dp))
                Button(onClick = onResume) { Text("Resume") }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onRestart) { Text("Restart") }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onExit) { Text("Quit to menu") }
            }
            GameState.OVER -> if (versus == null) GameOverLayer(
                game = game,
                frame = frame,
                // Menu visibility is state only: over + (collapse done or skipped).
                // Do not use a foreground flag here — a false or replayed value
                // would hide the collapse during normal play.
                showMenu = game.showGameOverMenu,
                highScore = highScore,
                titleSp = titleSp,
                clearSp = clearSp,
                onRestart = onRestart,
                onExit = onExit,
                onSkip = onSkipGameOver,
            )
            else -> {}
        }
    }
}

/** Rows of garbage waiting to rise, as a red bar beside the field growing up from its floor. */
internal fun DrawScope.drawGarbageMeter(rows: Int, x: Float, floorY: Float, cell: Float) {
    if (rows <= 0) return
    val shown = rows.coerceAtMost(Game.VISIBLE_HEIGHT)
    val w = cell * 0.22f
    // Warmer and brighter as more rows wait.
    val color = lerp(Color(0xFFFF8A65), Color(0xFFFF1744), (rows / 8f).coerceAtMost(1f))
    drawRect(color, Offset(x, floorY - shown * cell), Size(w, shown * cell))
    for (i in 1 until shown) {
        drawLine(Color(0x66000000), Offset(x, floorY - i * cell), Offset(x + w, floorY - i * cell), 1f)
    }
}

/** Pause button for the top-right corner: a ring with two bars, sized from the score row so it never clips. */
@Composable
private fun PauseButton(sizePx: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val size = with(density) { sizePx.toDp() }
    Canvas(
        modifier
            .requiredSize(size)
            .semantics { contentDescription = "Pause"; role = Role.Button }
            .clickable(onClick = onClick),
    ) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(Color(0xFF181822), r, c)
        drawCircle(Color(0xFF9090A0), r - 1.5f, c, style = Stroke(3f))
        val barW = r * 0.22f
        val barH = r * 0.9f
        val gap = r * 0.2f
        for (sign in listOf(-1f, 1f)) {
            val left = c.x + sign * (gap / 2f + barW / 2f) - barW / 2f
            drawRect(Color.White, Offset(left, c.y - barH / 2f), Size(barW, barH))
        }
    }
}

/** Gold of the surge meter and of lines packed during a surge. */
internal val SurgeGold = Color(0xFFFFC94A)
/** Cyan of a surge while it runs. */
internal val SurgeGlow = Color(0xFF7FF3FF)

/**
 * Surge meter: a tall gauge in the gap left of the field, down by the floor, that fills from the
 * bottom as lines are cleared, with its percentage on top. A notch marks the quarter a surge
 * needs. It turns gold once a surge can start, ripples with the rainbow when full, and drains in
 * cyan while a surge runs. Tap it (or the gap around it) to start a surge.
 */
@Composable
private fun SurgeGauge(game: Game, frame: Long, layout: GameLayout) {
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceAtLeast(0.5f)
    val cell = layout.cell
    val gutter = layout.field.x
    val w = (gutter * 0.62f).coerceIn(cell * 0.42f, cell * 0.85f)
    val h = cell * 7f
    val x = ((gutter - w) / 2f).coerceAtLeast(2f)
    val bottom = layout.field.bottom
    val top = bottom - h
    val labelH = cell * 1.05f
    val ready = game.canSurge
    val running = game.isSurging
    val label = surgeLabel(game)
    val tint = surgeTint(game)
    // Whole gutter strip around the gauge is the tap target.
    val hitX = 0f
    val hitW = maxOf(gutter, x + w + 2f)
    val hitTop = top - labelH * 1.2f
    Box(
        Modifier
            .pxBounds(LayoutRect(hitX, hitTop, hitW, bottom - hitTop))
            .semantics {
                contentDescription = when {
                    running -> "Surge running, $label left"
                    ready -> "Start surge, meter $label"
                    else -> "Surge meter $label"
                }
                role = Role.Button
            }
            .clickable(enabled = ready) { game.activateSurge() },
    )
    val numPx = (w * 0.42f).coerceAtLeast(10f)
    val capPx = (w * 0.27f).coerceAtLeast(8f)
    Column(
        Modifier.pxBounds(LayoutRect(x - w * 0.4f, top - labelH, w * 1.8f, labelH)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            "SURGE", color = Color.Gray, maxLines = 1, softWrap = false,
            fontSize = pxToUnscaledSp(capPx, density.density, fontScale),
            style = tightTextStyle(pxToUnscaledSp(capPx, density.density, fontScale)),
        )
        Text(
            label, color = tint, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold,
            fontSize = pxToUnscaledSp(numPx, density.density, fontScale),
            style = tightTextStyle(pxToUnscaledSp(numPx, density.density, fontScale)),
        )
    }
    Canvas(Modifier.pxBounds(LayoutRect(x, top, w, h))) {
        frame
        drawSurgeMeter(game)
    }
}

/** The surge meter's text: seconds left while a surge runs, GO when full, else its percentage. */
internal fun surgeLabel(game: Game): String {
    val meter = game.surgeMeter.toFloat()
    return when {
        game.isSurging -> "${kotlin.math.ceil(game.surgeTimeLeft).toInt()}s"
        meter >= 1f - 1e-6f -> "GO"
        else -> "${(meter * 100f).toInt()}%"
    }
}

/** Cyan while a surge runs, gold once one can start, grey before that. */
internal fun surgeTint(game: Game): Color = when {
    game.isSurging -> SurgeGlow
    game.canSurge -> SurgeGold
    else -> Color(0xFF8A8A98)
}

/**
 * The surge meter's gauge for [game], filling this draw area from the bottom. [line] scales its
 * outline and padding, so the CPU's smaller copy in Versus CPU keeps the same proportions.
 */
internal fun DrawScope.drawSurgeMeter(game: Game, line: Float = 1f) {
    val running = game.isSurging
    val ready = game.canSurge
    val meter = game.surgeMeter.toFloat()
    val full = !running && meter >= 1f - 1e-6f
    val tint = surgeTint(game)
    val t = surgeClock()
    val r = CornerRadius(size.width * 0.3f, size.width * 0.3f)
    val pad = 3f * line
    drawRoundRect(Color(0xE0101018), cornerRadius = r)
    val innerH = size.height - 2 * pad
    val fillH = innerH * meter.coerceIn(0f, 1f)
    val fillTop = pad + innerH - fillH
    if (fillH > 0.5f) {
        val brush = if (full) {
            // Full: the background's rainbow climbs through the gauge.
            val shift = ((t * 0.6) % 1.0).toFloat()
            Brush.verticalGradient(
                List(9) { i -> surgeRainbowAt(i / 8f + shift) },
                startY = pad, endY = pad + innerH,
            )
        } else {
            Brush.verticalGradient(listOf(tint.copy(alpha = 0.95f), lerp(tint, Color.White, 0.25f)), startY = fillTop, endY = pad + innerH)
        }
        drawRoundRect(
            brush,
            topLeft = Offset(pad, fillTop),
            size = Size(size.width - 2 * pad, fillH),
            cornerRadius = CornerRadius(r.x * 0.8f, r.y * 0.8f),
        )
        // A bright line on the surface of the fill.
        drawLine(Color.White.copy(alpha = 0.7f), Offset(pad + 2f * line, fillTop), Offset(size.width - pad - 2f * line, fillTop), 2f * line)
    }
    // Ticks at each quarter; the first, the least a surge needs, is longer and brighter.
    for (q in 1..3) {
        val y = pad + innerH * (1f - q / 4f)
        val reach = if (q == 1) size.width * 0.42f else size.width * 0.22f
        val c = if (q == 1) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f)
        val width = (if (q == 1) 2.5f else 1.5f) * line
        drawLine(c, Offset(0f, y), Offset(reach, y), width)
        drawLine(c, Offset(size.width - reach, y), Offset(size.width, y), width)
    }
    // Outline: pulses when a full meter is waiting to be used.
    val pulse = if (full) 0.5f + 0.5f * kotlin.math.sin(t * 6.0).toFloat() else 0f
    val edge = when {
        full -> lerp(SurgeGold, Color.White, pulse)
        ready || running -> tint
        else -> Color(0xFF4A4A58)
    }
    drawRoundRect(edge, cornerRadius = r, style = Stroke((if (full) 3f + 2f * pulse else 2.5f) * line))
}

/** Rainbow of the background's clear wave, as a loop: [phase] 0..1 goes once round it. */
private val SurgeRainbow = listOf(
    Color(0xFFFF2DF0), Color(0xFF8A3BFF), Color(0xFF2D7BFF), Color(0xFF00E5FF),
    Color(0xFF2DFF7A), Color(0xFFFFF02D), Color(0xFFFF9A2D), Color(0xFFFF3B3B),
)

internal fun surgeRainbowAt(phase: Float): Color {
    val p = ((phase % 1f) + 1f) % 1f * SurgeRainbow.size
    val i = p.toInt() % SurgeRainbow.size
    return lerp(SurgeRainbow[i], SurgeRainbow[(i + 1) % SurgeRainbow.size], p - p.toInt())
}

/** Seconds on a steady clock, for animations drawn without a game timer. */
private fun surgeClock(): Double = System.nanoTime() / 1e9

private fun surgeText(game: Game): String {
    val secs = kotlin.math.ceil(game.surgeTimeLeft).toInt()
    val n = game.packedRows
    return "SURGE  $n ${if (n == 1) "LINE" else "LINES"}  ${secs}s"
}

/** Convert a target pixel size to sp that will render at that size even when font scale is not 1. */
private fun pxToUnscaledSp(px: Float, density: Float, fontScale: Float): TextUnit =
    TextUnit(px / density / fontScale, TextUnitType.Sp)

private fun tightTextStyle(size: TextUnit) = TextStyle(
    fontFamily = BodyFont,
    fontSize = size,
    lineHeight = size,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
)

@Composable
private fun Modifier.pxBounds(rect: LayoutRect): Modifier {
    val density = LocalDensity.current
    return this
        .offset { IntOffset(rect.x.roundToInt(), rect.y.roundToInt()) }
        .requiredSize(
            with(density) { rect.width.coerceAtLeast(1f).toDp() },
            with(density) { rect.height.coerceAtLeast(1f).toDp() },
        )
}

@Composable
private fun PlayArea(
    game: Game,
    frame: Long,
    layout: GameLayout,
    onTap: () -> Unit,
    onMove: (Int) -> Unit,
    onSoftDrop: (Boolean) -> Unit,
    onHardDrop: () -> Unit,
    onHold: () -> Unit,
    isGrounded: () -> Boolean,
    ripple: DropRipple? = null,
) {
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceAtLeast(0.5f)
    val labelSp = pxToUnscaledSp(layout.labelTextPx, density.density, fontScale)
    val nextPieces = game.nextQueue(layout.previewCount)

    BoxWithConstraints(
        Modifier.fillMaxSize().gestures(
            key = game,
            cellPx = { layout.cell },
            onTap = onTap,
            onMove = onMove,
            onSoftDrop = onSoftDrop,
            onHardDrop = onHardDrop,
            onHold = onHold,
            isGrounded = isGrounded,
        ),
    ) {
        Label("NEXT", layout.nextLabel, labelSp)
        PieceCircle(nextPieces.firstOrNull(), layout.nextCircle, frame, dim = false, fill = true)
        layout.previews.forEachIndexed { i, rect ->
            PieceCircle(nextPieces.getOrNull(i + 1), rect, frame, dim = false, strokeScale = 0.8f, fill = true)
        }
        layout.divider?.let { div ->
            Box(Modifier.pxBounds(div).background(Color(0xFF4A4A58)))
        }
        Label("HOLD", layout.holdLabel, labelSp)
        PieceCircle(game.hold, layout.holdCircle, frame, dim = !game.canHold)
        val openFloor = game.gameOverEffect != null
        Canvas(
            Modifier.pxBounds(layout.field).then(
                if (openFloor) Modifier else Modifier.border(1.dp, Color(0xFF606070)),
            ),
        ) {
            frame
            drawBoard(game, ripple)
        }
    }
}

@Composable
private fun Label(text: String, rect: LayoutRect, size: TextUnit) {
    Box(Modifier.pxBounds(rect), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = Color.LightGray,
            fontSize = size,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            style = tightTextStyle(size),
        )
    }
}

@Composable
private fun PieceCircle(
    type: PieceType?,
    rect: LayoutRect,
    frame: Long,
    dim: Boolean,
    strokeScale: Float = 1f,
    /** Draw the piece as large as the ring allows (the Up next circles). */
    fill: Boolean = false,
) {
    Canvas(Modifier.pxBounds(rect)) {
        frame
        val radius = size.minDimension / 2f - 1f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0xFF181822), radius, center)
        val stroke = (size.minDimension * 0.045f * strokeScale).coerceAtLeast(1.5f)
        val ring = if (dim) Color(0xFF3A3A46) else Color(0xFF808090)
        drawCircle(ring, radius - stroke / 2f, center, style = Stroke(stroke))
        if (type == null) return@Canvas
        val cells = type.states[0]
        val minC = cells.minOf { it.first }; val maxC = cells.maxOf { it.first }
        val minR = cells.minOf { it.second }; val maxR = cells.maxOf { it.second }
        val w = maxC - minC + 1; val h = maxR - minR + 1
        val cell: Float
        val ox: Float
        val oy: Float
        if (fill) {
            // Up next: as big as the ring allows, the outermost block corners touching its inside edge.
            val fit = PieceFit.of(type)
            cell = PieceFit.cellSize(type, radius - stroke)
            ox = center.x - fit.centerX.toFloat() * cell
            oy = center.y - fit.centerY.toFloat() * cell
        } else {
            val inner = radius * 1.15f
            cell = minOf(inner / 4.2f, inner / maxOf(w, h).coerceAtLeast(1))
            ox = center.x - w * cell / 2f
            oy = center.y - h * cell / 2f
        }
        val color = if (dim) Color(0xFF6A6A74) else type.color()
        val blocks = cells.map { (c, r) -> Cell(c, -r) }
        for ((c, r) in cells) {
            drawCell(Offset(ox + (c - minC) * cell, oy + (r - minR) * cell), cell, color, joins = pieceJoins(blocks, Cell(c, -r)))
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
    val lines = when {
        c.surge -> "${c.lines}-LINE SURGE"
        c.lines <= 4 -> arrayOf("", "SINGLE", "DOUBLE", "TRIPLE", "TETRIS")[c.lines]
        else -> "${c.lines} LINES"
    }
    parts += listOf(name, lines).filter { it.isNotEmpty() }.joinToString(" ")
    if (c.combo > 0) parts += "COMBO ${c.combo}"
    if (c.perfectClear) parts += "PERFECT CLEAR"
    return parts.joinToString("  ") + "  +${c.points}"
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, caption: TextUnit, title: TextUnit) {
    Column(modifier) {
        Text(label, color = Color.Gray, fontSize = caption, maxLines = 1, overflow = TextOverflow.Ellipsis, style = tightTextStyle(caption))
        Text(value, color = Color.White, fontSize = title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = tightTextStyle(title))
    }
}

@Composable
internal fun Overlay(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
private fun GameOverLayer(
    game: Game,
    frame: Long,
    showMenu: Boolean,
    highScore: Long,
    titleSp: TextUnit,
    clearSp: TextUnit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    onSkip: () -> Unit,
) {
    frame
    if (showMenu) {
        Overlay {
            Text("Game Over", fontSize = titleSp, color = Color.White, style = displayStyle())
            Text("(${game.gameOverReason})", color = Color.Gray)
            Spacer(Modifier.height(12.dp))
            Text("Score ${game.score}", color = Color.White, fontSize = clearSp)
            Text("Lines ${game.lines}  •  Level ${game.level}", color = Color.LightGray)
            Text("High score $highScore", color = Color.LightGray)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRestart) { Text("Restart") }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onExit) { Text("Menu") }
        }
        return
    }
    val fade = game.gameOverEffect?.overlayAlpha() ?: 0f
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                onSkip()
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        if (fade > 0.01f) {
            Column(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0xCC / 255f * fade)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Game Over", fontSize = titleSp, color = Color.White.copy(alpha = fade), style = displayStyle())
                Text("(${game.gameOverReason})", color = Color.Gray.copy(alpha = fade))
            }
        }
    }
}

/** Playfield tint: dark enough to read the pieces, light enough to see the background. */
private val FieldTint = Color(0x59181822)
private val GridLine = Color(0x1FFFFFFF)

/** Soft shadow the playfield casts down onto the far background, drawn outside the field only. */
private fun DrawScope.drawFieldShadow(x: Float, y: Float, w: Float, h: Float, cell: Float) {
    val drop = cell * 0.55f
    clipRect(x, y, x + w, y + h, clipOp = ClipOp.Difference) {
        for (k in 1..6) {
            val spread = cell * 0.18f * k
            drawRoundRect(
                Color.Black.copy(alpha = 0.075f),
                topLeft = Offset(x - spread + drop * 0.25f, y - spread + drop),
                size = Size(w + spread * 2f, h + spread * 2f),
                cornerRadius = CornerRadius(spread, spread),
            )
        }
    }
}

/** Score and clear-name popups, centred on the screen. */
@Composable
private fun ScorePopupLayer(popups: ScorePopups, frame: Long, centerX: Float, centerY: Float, cell: Float) {
    frame
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceAtLeast(0.5f)
    fun sp(px: Float) = pxToUnscaledSp(px, density.density, fontScale)
    val shadow = Shadow(Color(0xCC000000), Offset(0f, cell * 0.06f), blurRadius = cell * 0.18f)
    Box(Modifier.fillMaxSize()) {
        for (p in popups.items) {
            val pose = ScorePopups.pose(p)
            if (pose.alpha <= 0.01f || pose.scale <= 0.01f) continue
            // Centred on the screen; the popup still drifts up as it fades.
            val rise = pose.centerRow - p.row.toFloat()
            val cx = centerX + pose.shakeX * cell
            val cy = centerY - (rise + pose.shakeY) * cell
            val titleColor = popupHeatColor(ScorePopups.heat(p.strength))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(
                                (cx - placeable.width / 2f).roundToInt(),
                                (cy - placeable.height / 2f).roundToInt(),
                            )
                        }
                    }
                    .graphicsLayer {
                        scaleX = pose.scale
                        scaleY = pose.scale
                        rotationZ = pose.rotationDeg
                        alpha = pose.alpha
                    },
            ) {
                if (p.title.isNotEmpty()) {
                    // The display face runs wide, so its titles sit a little smaller.
                    PopupText(p.title, titleColor, sp(cell * 0.72f), FontWeight.Normal, shadow, display = true)
                }
                for (extra in p.extras) {
                    if (p.combo > 0 && extra.endsWith("COMBO")) {
                        // The deeper the chain, the bigger and hotter the combo line.
                        val heat = ScorePopups.comboHeat(p.combo)
                        PopupText(
                            extra,
                            lerp(Color(0xFF80DEEA), Color(0xFFEA80FC), heat),
                            sp(cell * ScorePopups.comboTextSize(p.combo)),
                            if (heat > 0.4f) FontWeight.ExtraBold else FontWeight.Bold,
                            shadow,
                        )
                    } else {
                        PopupText(extra, Color(0xFF80DEEA), sp(cell * 0.52f), FontWeight.Bold, shadow)
                    }
                }
                PopupText(p.points, Color.White, sp(cell * 0.72f), FontWeight.Bold, shadow)
            }
        }
    }
}

/** Title colour by clear size: white single, yellow double, orange triple, hot red-pink Tetris. */
private fun popupHeatColor(heat: Float): Color {
    val stops = arrayOf(Color(0xFFF5F5F5), Color(0xFFFFE57F), Color(0xFFFF9E40), Color(0xFFFF4D6D))
    val t = heat.coerceIn(0f, 1f) * (stops.size - 1)
    val i = t.toInt().coerceAtMost(stops.size - 2)
    return lerp(stops[i], stops[i + 1], t - i)
}

@Composable
private fun PopupText(text: String, color: Color, size: TextUnit, weight: FontWeight, shadow: Shadow, display: Boolean = false) {
    val base = tightTextStyle(size).copy(shadow = shadow)
    Text(
        text,
        color = color,
        fontSize = size,
        fontWeight = if (display) FontWeight.Normal else weight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
        style = if (display) displayStyle(base) else base,
    )
}

/**
 * Tile style for this frame, set from the level when the game screen composes. All drawing
 * runs on the main thread right after composition, so every block in a frame shares it.
 */
private var tileStyle = TileStyle.MODERN

/** Level for this frame, for styles whose palette changes with the level. */
private var tileLevel = 1

/** Set the style and level the next frame's blocks are drawn in (for boards drawn outside a game screen). */
internal fun setFrameTileStyle(style: TileStyle, level: Int) {
    tileStyle = style
    tileLevel = level
}

/** The next level's style, whose block pictures [warmUp] gets ready ahead of time. */
private var nextTileStyle = TileStyle.MODERN
private val warmUp = StyleWarmUp()

private fun DrawScope.drawCell(topLeft: Offset, cell: Float, color: Color, ghost: Boolean = false, joins: Int = 0) {
    drawTile(tileStyle, topLeft, cell, color, ghost, tileLevel, joins)
}

/** The [Joins] of a block for the sides where [same] finds the same piece. y grows upward. */
private inline fun joinsWhere(x: Int, y: Int, same: (x: Int, y: Int) -> Boolean): Int =
    (if (same(x - 1, y)) Joins.LEFT else 0) or (if (same(x + 1, y)) Joins.RIGHT else 0) or
        (if (same(x, y + 1)) Joins.UP else 0) or (if (same(x, y - 1)) Joins.DOWN else 0)

/**
 * The [Joins] of the block at [x], [y] on [board] to blocks of the same type. None for a block
 * that is not on the board: lines packed in a surge come up from under the floor, below row 0.
 */
internal fun boardJoins(board: Array<Array<PieceType?>>, x: Int, y: Int): Int {
    val type = board.getOrNull(y)?.getOrNull(x) ?: return 0
    return joinsWhere(x, y) { ox, oy -> board.getOrNull(oy)?.getOrNull(ox) == type }
}

/** The [Joins] of [cell] to the other blocks of its piece, [cells]. */
internal fun pieceJoins(cells: List<Cell>, cell: Cell): Int =
    joinsWhere(cell.x, cell.y) { ox, oy -> cells.any { it.x == ox && it.y == oy } }

/**
 * The [Joins] of [cell] to blocks of the same type in its game-over section. [flipped] is for
 * the win animation, whose sections are stored upside down.
 */
internal fun sectionJoins(section: GameOverSection, cell: Cell, flipped: Boolean = false): Int {
    val type = section.typeAt(cell)
    return joinsWhere(cell.x, cell.y) { ox, oy ->
        val o = Cell(ox, if (flipped) 2 * cell.y - oy else oy)
        o in section.cellSet && section.typeAt(o) == type
    }
}

/** A block lit by the hard-drop ring: brighter as the ring passes. */
private fun litColor(color: Color, glow: Float): Color =
    if (glow <= 0.01f) color else lerp(color, Color.White, 0.6f * glow)

/**
 * The hard-drop ring lifting blocks toward the player: a larger, fading copy of each block
 * the ring is passing, drawn over the playfield.
 */
private fun DrawScope.drawRippleLift(game: Game, ripple: DropRipple, fieldOrigin: Offset, cell: Float) {
    val shown = game.displayBoard()
    val now = surgeClock()
    for (y in 0 until Game.VISIBLE_HEIGHT) for (x in 0 until Game.WIDTH) {
        val type = shown[y][x] ?: continue
        val g = ripple.glow(x + 0.5, y + 0.5)
        if (g <= 0.05f) continue
        val center = Offset(
            fieldOrigin.x + (x + 0.5f) * cell,
            fieldOrigin.y + (Game.VISIBLE_HEIGHT - y - 0.5f) * cell,
        )
        scale(1f + 0.5f * g, pivot = center) {
            val at = Offset(center.x - cell / 2f, center.y - cell / 2f)
            if (y < game.shownPackedRows) {
                // Packed lines lift as a glow only, so the block under it never changes texture.
                drawRect(lerp(surgeRainbowAt(x * 0.05f + y * 0.12f - (now * 0.45).toFloat()), Color.White, 0.3f).copy(alpha = 0.6f * g), at, Size(cell, cell))
            } else {
                drawCell(at, cell, lerp(type.color(), Color.White, 0.35f * g).copy(alpha = 0.45f * g))
            }
        }
    }
}

/**
 * A line packed during a surge is covered in the background's rainbow, climbing up through the
 * pile, so it can never pass for an ordinary row, even in the light, bright block styles: the
 * cover is nearly opaque, each block brightens and dims in turn, a white sheen sweeps across the
 * pile and every block keeps a darker rainbow rim so the cells still read. It is laid over the
 * block as it is drawn, so the block underneath keeps its own style and texture (tinting the
 * block itself made textured styles pick the wrong texture, and flicker as the hard-drop ring
 * passed).
 */
private fun DrawScope.drawPackedGlow(topLeft: Offset, cell: Float, x: Float, y: Float, t: Double) {
    val phase = (x * 0.05f + y * 0.12f - (t * 0.45).toFloat())
    val pulse = 0.5f + 0.5f * kotlin.math.sin(t * 4.0 - y * 0.8 - x * 0.3).toFloat()
    val hue = surgeRainbowAt(phase)
    drawRect(lerp(hue, Color.White, 0.28f * pulse).copy(alpha = 0.9f), topLeft, Size(cell, cell))
    // A white sheen sweeping diagonally across the pile.
    val sweep = (((x + y) * 0.09f - (t * 0.7).toFloat()) % 1f + 1f) % 1f
    val sheen = (1f - kotlin.math.abs(sweep - 0.5f) * 8f).coerceIn(0f, 1f)
    if (sheen > 0f) drawRect(Color.White.copy(alpha = 0.55f * sheen), topLeft, Size(cell, cell))
    // A darker rim of the next colour round, so neighbouring blocks stay apart.
    val rim = cell * 0.09f
    drawRect(
        lerp(surgeRainbowAt(phase + 0.35f), Color.Black, 0.3f).copy(alpha = 0.95f),
        Offset(topLeft.x + rim / 2f, topLeft.y + rim / 2f), Size(cell - rim, cell - rim),
        style = androidx.compose.ui.graphics.drawscope.Stroke(rim),
    )
}

/** A bright edge along the top of the packed pile, shimmering through the rainbow. */
private fun DrawScope.drawPackedTop(rows: Int, cell: Float, t: Double) {
    if (rows <= 0 || rows >= Game.VISIBLE_HEIGHT) return
    val y = (Game.VISIBLE_HEIGHT - rows) * cell
    val shift = ((t * 0.45) % 1.0).toFloat()
    drawLine(
        Brush.horizontalGradient(List(9) { surgeRainbowAt(it / 8f - shift) }),
        Offset(0f, y), Offset(size.width, y), cell * 0.22f,
    )
    drawLine(Color.White.copy(alpha = 0.9f), Offset(0f, y), Offset(size.width, y), cell * 0.07f)
}

internal fun DrawScope.drawBoard(
    game: Game,
    ripple: DropRipple? = null,
    /** Also draw end-of-game sections that are already leaving, clipped to this board (the CPU's board). */
    drawLeaving: Boolean = false,
) {
    val cell = size.width / Game.WIDTH
    warmUp.step(this, nextTileStyle, tileLevel + 1, cell)
    // See-through, so the far background shows under the stack.
    drawRect(FieldTint)
    for (x in 1 until Game.WIDTH) drawLine(GridLine, Offset(x * cell, 0f), Offset(x * cell, size.height))
    for (y in 1 until Game.VISIBLE_HEIGHT) drawLine(GridLine, Offset(0f, y * cell), Offset(size.width, y * cell))
    fun pos(x: Float, y: Float) = Offset(x * cell, (Game.VISIBLE_HEIGHT - 1 - y) * cell)
    fun pos(x: Int, y: Int) = pos(x.toFloat(), y.toFloat())
    val over = game.gameOverEffect
    if (over != null) {
        // Game over: the floor has fallen out, so keep the top and sides and leave the bottom
        // open. Versus win: the ceiling has opened instead.
        val border = Color(0xFF606070)
        val sw = 2f
        val edgeY = if (over.upward) size.height - sw / 2f else sw / 2f
        drawLine(border, Offset(0f, edgeY), Offset(size.width, edgeY), sw)
        drawLine(border, Offset(sw / 2f, 0f), Offset(sw / 2f, size.height), sw)
        drawLine(border, Offset(size.width - sw / 2f, 0f), Offset(size.width - sw / 2f, size.height), sw)
    }
    if (over != null) {
        for (drop in over.drops) {
            val started = over.hasStarted(drop)
            // Sections already leaving are drawn by the caller in full-screen coordinates,
            // except on the CPU's small board, which draws them here inside its own frame.
            if (started && !drawLeaving) continue
            val flash = over.mergeFlash(drop)
            clipRect(0f, 0f, size.width, size.height) {
                for (c in drop.section.cells) {
                    val y = if (started) over.displayY(c, drop).toFloat() else over.boardY(c).toFloat()
                    if (y < Game.VISIBLE_HEIGHT && y + 1f > 0f) {
                        val color = drop.section.typeAt(c).color()
                        drawCell(pos(c.x.toFloat(), y), cell, if (flash > 0f) lerp(color, Color.White, 0.55f * flash) else color, joins = sectionJoins(drop.section, c, over.upward))
                    }
                }
            }
        }
        return
    }
    val hard = game.hardDropEffect
    val sliding = hard != null && !hard.slideFinished
    val effect = game.lineClearEffect
    if (sliding) {
        val shown = game.displayBoard()
        val now = surgeClock()
        val packed = game.shownPackedRows
        for (y in 0 until Game.VISIBLE_HEIGHT) for (x in 0 until Game.WIDTH) {
            shown[y][x]?.let {
                drawCell(pos(x, y), cell, it.color(), joins = boardJoins(shown, x, y))
                if (y < packed) drawPackedGlow(pos(x, y), cell, x.toFloat(), y.toFloat(), now)
            }
        }
        drawPackedTop(packed, cell, now)
        drawHardDropTrail(hard!!, cell, ::pos)
        for (c in hard.startCells) {
            val y = hard.visualY(c.y)
            if (y < Game.VISIBLE_HEIGHT && y + 1f > 0f) {
                drawCell(pos(c.x.toFloat(), y.toFloat()), cell, hard.type.color(), joins = pieceJoins(hard.startCells, c))
            }
        }
        return
    }
    if (effect != null) {
        val now = surgeClock()
        // Clipped: lines packed in a surge rise into place from under the floor.
        clipRect(0f, 0f, size.width, size.height) {
            for (block in effect.settling) {
                val y = effect.visualY(block)
                if (y < Game.VISIBLE_HEIGHT && y + 1f > 0f) {
                    val g = ripple?.glow(block.x + 0.5, y + 0.5) ?: 0f
                    val at = pos(block.x.toFloat(), y.toFloat())
                    drawCell(at, cell, litColor(block.type.color(), g), joins = boardJoins(effect.frozenBoard, block.x, block.startY))
                    if (block.startY - block.drop < game.packedRows) drawPackedGlow(at, cell, block.x.toFloat(), y.toFloat(), now)
                }
            }
        }
        if (hard != null) drawHardDropTrail(hard, cell, ::pos)
        return
    }
    val shown = game.displayBoard()
    val now = surgeClock()
    for (y in 0 until Game.VISIBLE_HEIGHT) for (x in 0 until Game.WIDTH) {
        shown[y][x]?.let {
            val g = ripple?.glow(x + 0.5, y + 0.5) ?: 0f
            drawCell(pos(x, y), cell, litColor(it.color(), g), joins = boardJoins(shown, x, y))
            if (y < game.packedRows) drawPackedGlow(pos(x, y), cell, x.toFloat(), y.toFloat(), now)
        }
    }
    drawPackedTop(game.packedRows, cell, now)
    if (hard != null) drawHardDropTrail(hard, cell, ::pos)
    val cur = game.current ?: return
    if (game.state != GameState.OVER) {
        game.ghost()?.let { g -> for (c in g.cells()) if (c.y < Game.VISIBLE_HEIGHT) drawCell(pos(c.x, c.y), cell, cur.type.color(), ghost = true) }
    }
    // During the first-slide grace the piece glides down toward the next row (presentation only).
    // Clip to the field so a cell easing out of the hidden rows does not draw above the board.
    val glide = game.graceGlide.toFloat()
    clipRect(0f, 0f, size.width, size.height) {
        val cells = cur.cells()
        for (c in cells) {
            val y = c.y - glide
            if (y < Game.VISIBLE_HEIGHT) drawCell(pos(c.x.toFloat(), y), cell, cur.type.color(), joins = pieceJoins(cells, c))
        }
    }
}

/** Faint vertical smear of a hard-dropped piece, clipped to the visible field. */
private fun DrawScope.drawHardDropTrail(
    effect: HardDropEffect,
    cell: Float,
    pos: (Float, Float) -> Offset,
) {
    val fade = effect.trailAlpha()
    if (fade <= 0.01f) return
    val color = effect.type.color()
    for (trail in effect.trails) {
        val bottom = effect.trailBottom(trail)
        val top = trail.startTop + 1.0
        if (bottom >= Game.VISIBLE_HEIGHT || top <= 0.0) continue
        val visTop = minOf(top, Game.VISIBLE_HEIGHT.toDouble())
        val visBottom = maxOf(bottom, 0.0)
        if (visTop <= visBottom) continue
        val heightCells = (visTop - visBottom).toFloat()
        val topLeft = pos(trail.x.toFloat(), (visTop - 1.0).toFloat())
        val startY = topLeft.y
        val endY = topLeft.y + heightCells * cell
        val brush = Brush.verticalGradient(
            colors = listOf(
                color.copy(alpha = 0.06f * fade),
                color.copy(alpha = fade),
            ),
            startY = startY,
            endY = endY,
        )
        drawRect(brush, topLeft + Offset(1f, 1f), Size(cell - 2f, (heightCells * cell - 2f).coerceAtLeast(0f)))
    }
}

/** Game-over sections that have started falling, drawn in full-screen coordinates so they can leave the field. */
private fun DrawScope.drawFallingGameOver(effect: GameOverEffect, fieldOrigin: Offset, cell: Float) {
    val clip = if (effect.upward) {
        GameOverDraw.riseClip(fieldOrigin.x, fieldOrigin.y, cell)
    } else {
        GameOverDraw.fallClip(fieldOrigin.x, fieldOrigin.y, cell, size.height)
    }
    clipRect(clip.x, clip.y, clip.right, clip.bottom) {
        for (drop in effect.drops) {
            if (!effect.hasStarted(drop)) continue
            for (c in drop.section.cells) {
                val color = drop.section.typeAt(c).color()
                val y = effect.displayY(c, drop).toFloat()
                val topLeft = Offset(
                    fieldOrigin.x + c.x * cell,
                    GameOverDraw.cellTopY(fieldOrigin.y, cell, y),
                )
                // Fully above the playfield (still in the hidden buffer) or off the canvas.
                if (topLeft.y + cell <= clip.y || topLeft.y > size.height) continue
                if (topLeft.x + cell < clip.x || topLeft.x > clip.right) continue
                drawCell(topLeft, cell, color, joins = sectionJoins(drop.section, c, effect.upward))
            }
        }
    }
}

/** Flying line-clear blocks, drawn in full-screen coordinates so they can pass over the other UI. */
private fun DrawScope.drawFlyingBlocks(effect: LineClearEffect, fieldOrigin: Offset, cell: Float) {
    for (block in effect.falling) {
        val pose = effect.pose(block)
        if (pose.alpha <= 0.01f) continue
        val center = Offset(
            fieldOrigin.x + pose.x.toFloat() * cell,
            fieldOrigin.y + (Game.VISIBLE_HEIGHT - pose.y.toFloat()) * cell,
        )
        rotate(pose.rotationDeg, pivot = center) {
            scale(pose.scale, pivot = center) {
                val topLeft = Offset(center.x - cell / 2f, center.y - cell / 2f)
                drawCell(topLeft, cell, block.type.color().copy(alpha = pose.alpha))
            }
        }
    }
}

/**
 * Touch controls:
 *  - tap (finger never moves past touch slop; decided on lift, no duration cap): rotate
 *  - horizontal drag: one cell of movement per ~0.9 cell-width of finger travel
 *  - slow downward drag: soft drop while the finger stays down
 *  - a small upward movement (about a quarter of a cell) ends soft drop
 *  - fast downward flick (decided on release): hard drop
 *  - fast upward flick (decided on release): hold, including from a soft drop
 *  - a second finger that taps (never past slop) rotates, and does not disturb the first
 * The first time the primary finger moves past the touch slop, the gesture locks to the
 * dominant axis. After a soft drop has landed, a sideways move of about half a cell from
 * the landing position switches the same finger to sliding, so the piece can be tucked
 * during lock delay. Mid-air soft drops stay vertical, so a flick up still holds.
 * Thresholds live in [SwipeLogic].
 *
 * Rotate is applied on lift, not on touch-down. Doing it on down would be slightly faster,
 * but then a slide would have to undo the rotation. An undo is unsafe: an SRS kick can
 * shift the piece, lock-delay resets would be consumed, and a reverse rotation may not
 * land on the original cell. The only delay is the time the finger is down. A second
 * finger can rotate while the first is still dragging.
 */
private fun Modifier.gestures(
    key: Any,
    cellPx: () -> Float,
    onTap: () -> Unit,
    onMove: (Int) -> Unit,
    onSoftDrop: (Boolean) -> Unit,
    onHardDrop: () -> Unit,
    onHold: () -> Unit,
    isGrounded: () -> Boolean,
): Modifier = pointerInput(key) {
    val slop = viewConfiguration.touchSlop
    val flingPx = SwipeLogic.FLING_DP_PER_SEC.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val primaryId = down.id
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var mode = 0
        var anchorX = down.position.x
        var soft = SoftDropTracker()
        var softOn = false
        var landingAnchorX: Float? = null
        var primaryDone = false
        val extras = mutableMapOf<Any, androidx.compose.ui.geometry.Offset>()
        val extraMoved = mutableSetOf<Any>()
        try {
            while (true) {
                val event = awaitPointerEvent()
                val cell = cellPx()
                val th = SwipeThresholds(slop, cell, flingPx)
                var primaryUp = false
                for (change in event.changes) {
                    if (change.id == primaryId) {
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (mode == 0 && (abs(dx) > slop || abs(dy) > slop)) {
                            mode = if (abs(dx) >= abs(dy)) 1 else 2
                            anchorX = down.position.x
                        }
                        if (mode == 2 && change.pressed) {
                            soft = soft.update(dy, tracker.calculateVelocity().y, th)
                            if (soft.active != softOn) { softOn = soft.active; onSoftDrop(softOn) }
                            if (isGrounded()) {
                                val origin = landingAnchorX ?: change.position.x.also { landingAnchorX = it }
                                if (SwipeLogic.shouldSwitchToSlide(change.position.x - origin, true, th)) {
                                    mode = 1
                                    anchorX = origin
                                    if (softOn) { softOn = false; onSoftDrop(false) }
                                }
                            } else {
                                landingAnchorX = null
                            }
                        }
                        if (mode == 1) {
                            val step = cell * 0.9f
                            while (change.position.x - anchorX >= step) { onMove(1); anchorX += step }
                            while (change.position.x - anchorX <= -step) { onMove(-1); anchorX -= step }
                        }
                        change.consume()
                        if (!change.pressed) primaryUp = true
                    } else if (!change.pressed && change.id !in extras && change.id !in extraMoved) {
                        // Primary already ended; ignore leftover up events we never tracked.
                    } else {
                        // A second pointer may only rotate (a tap). It never moves the
                        // primary finger's anchor, axis, velocity, or soft-drop state.
                        val id = change.id
                        if (id !in extras) extras[id] = change.position
                        val start = extras[id]!!
                        if (!SwipeLogic.isTap(change.position.x - start.x, change.position.y - start.y, slop)) {
                            extraMoved.add(id)
                        }
                        change.consume()
                        if (!change.pressed) {
                            if (id !in extraMoved) onTap()
                            extras.remove(id)
                            extraMoved.remove(id)
                        }
                    }
                }
                if (primaryUp && !primaryDone) {
                    primaryDone = true
                    if (softOn) { softOn = false; onSoftDrop(false) }
                    val primary = event.changes.first { it.id == primaryId }
                    val dy = primary.position.y - down.position.y
                    when (mode) {
                        0 -> onTap()
                        2 -> when (SwipeLogic.release(dy, tracker.calculateVelocity().y, th, soft)) {
                            VerticalRelease.HARD_DROP -> onHardDrop()
                            VerticalRelease.HOLD -> onHold()
                            VerticalRelease.NONE -> {}
                        }
                    }
                }
                if (primaryDone && extras.isEmpty()) break
            }
        } finally {
            if (softOn) onSoftDrop(false)
        }
    }
}

@Preview(name = "720x1280", widthDp = 360, heightDp = 640, showBackground = true, backgroundColor = 0xFF101018)
@Preview(name = "tall 411x891", widthDp = 411, heightDp = 891, showBackground = true, backgroundColor = 0xFF101018)
@Preview(name = "16by9 360x640", widthDp = 360, heightDp = 640, showBackground = true, backgroundColor = 0xFF101018)
@Preview(name = "landscape", widthDp = 640, heightDp = 360, showBackground = true, backgroundColor = 0xFF101018)
@Preview(name = "tablet", widthDp = 800, heightDp = 1280, showBackground = true, backgroundColor = 0xFF101018)
@Preview(name = "small 240x400", widthDp = 240, heightDp = 400, showBackground = true, backgroundColor = 0xFF101018)
@Preview(name = "foldable inner", widthDp = 590, heightDp = 736, showBackground = true, backgroundColor = 0xFF101018)
@Composable
private fun GameLayoutPreview() {
    val game = remember { Game(random = Random(1)) }
    Box(Modifier.fillMaxSize().background(Bg)) {
        GameScaffold(
            game = game,
            frame = 0L,
            highScore = 0L,
            onPause = {},
            onResume = {},
            onRestart = {},
            onExit = {},
            onTap = {},
            onMove = {},
            onSoftDrop = {},
            onHardDrop = {},
            onHold = {},
            isGrounded = { false },
            onSkipGameOver = {},
            scene = remember { BackgroundScene(Random(2)) },
        )
    }
}
