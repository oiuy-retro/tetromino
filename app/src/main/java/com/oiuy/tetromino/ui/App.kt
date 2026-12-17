package com.oiuy.tetromino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oiuy.tetromino.Settings
import com.oiuy.tetromino.sound.GameSounds
import com.oiuy.tetromino.sound.Soundscape

private enum class Screen { START, OPTIONS, GAME, CLASSIC, VERSUS_SETUP, VERSUS }

val Bg = Color(0xFF101018)

@Composable
fun TetrominoApp(settings: Settings) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        var screen by remember { mutableStateOf(Screen.START) }
        val sounds = rememberGameSounds(settings)
        Box(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
            when (screen) {
                Screen.START -> StartScreen(
                    highScore = settings.highScore,
                    classicHighScore = settings.classicHighScore,
                    onStart = { screen = Screen.GAME },
                    onClassic = { screen = Screen.CLASSIC },
                    onVersus = { screen = Screen.VERSUS_SETUP },
                    onOptions = { screen = Screen.OPTIONS },
                )
                Screen.OPTIONS -> {
                    BackHandler { screen = Screen.START }
                    OptionsScreen(settings, sounds, onBack = { screen = Screen.START })
                }
                Screen.GAME -> GameScreen(settings, sounds, onExit = { screen = Screen.START })
                Screen.CLASSIC -> GameScreen(settings, sounds, onExit = { screen = Screen.START }, classic = true)
                Screen.VERSUS_SETUP -> {
                    BackHandler { screen = Screen.START }
                    VersusSetupScreen(
                        settings,
                        onStart = { screen = Screen.VERSUS },
                        onBack = { screen = Screen.START },
                    )
                }
                Screen.VERSUS -> VersusScreen(
                    rules = settings.versusRules,
                    aiLevel = settings.aiLevel,
                    startLevel = settings.startLevel,
                    fixedTileStyle = settings.fixedTileStyle,
                    tapRotatesClockwise = settings.tapRotatesClockwise,
                    onExit = { screen = Screen.VERSUS_SETUP },
                    sounds = sounds,
                    rotationAssist = settings.rotationAssist,
                    hype = settings.hype,
                    assistStyle = settings.assistStyle,
                )
            }
        }
    }
}

/** One sound player for the whole app, set to the saved soundscape and silenced in the background. */
@Composable
private fun rememberGameSounds(settings: Settings): GameSounds {
    val context = LocalContext.current
    val sounds = remember { GameSounds(context.applicationContext) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(sounds, lifecycleOwner) {
        sounds.setSoundscape(settings.soundscape)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) sounds.stopAll()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sounds.release()
        }
    }
    return sounds
}

@Composable
private fun StartScreen(
    highScore: Long,
    classicHighScore: Long,
    onStart: () -> Unit,
    onClassic: () -> Unit,
    onVersus: () -> Unit,
    onOptions: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Tetromino", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text("High score: $highScore", color = Color.LightGray)
        if (classicHighScore > 0) Text("Classic best: $classicHighScore", color = Color.Gray, fontSize = 13.sp)
        Spacer(Modifier.height(48.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth(0.6f).height(56.dp)) { Text("Start", fontSize = 20.sp) }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onClassic, modifier = Modifier.fillMaxWidth(0.6f).height(56.dp)) { Text("Classic", fontSize = 20.sp) }
        Text("True random pieces, no bag", color = Color.Gray, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onVersus, modifier = Modifier.fillMaxWidth(0.6f).height(56.dp)) { Text("Versus CPU", fontSize = 20.sp) }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onOptions, modifier = Modifier.fillMaxWidth(0.6f).height(56.dp)) { Text("Options", fontSize = 20.sp) }
        Spacer(Modifier.height(48.dp))
        Text(
            "Tap: rotate  •  Drag left/right: move\nDrag down: soft drop  •  Flick down: hard drop\nSwipe up: hold  •  Second finger: rotate",
            color = Color.Gray, fontSize = 13.sp,
        )
    }
}

@Composable
private fun OptionsScreen(settings: Settings, sounds: GameSounds, onBack: () -> Unit) {
    var cw by remember { mutableStateOf(settings.tapRotatesClockwise) }
    var level by remember { mutableIntStateOf(settings.startLevel) }
    var scape by remember { mutableStateOf(settings.soundscape) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Options", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(24.dp))
        Text("Tap rotates", color = Color.White, fontSize = 18.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = cw, onClick = { cw = true; settings.tapRotatesClockwise = true })
            Text("Clockwise", color = Color.White)
            Spacer(Modifier.width(16.dp))
            RadioButton(selected = !cw, onClick = { cw = false; settings.tapRotatesClockwise = false })
            Text("Counterclockwise", color = Color.White)
        }
        Spacer(Modifier.height(24.dp))
        RotationAssistOption(settings)
        Spacer(Modifier.height(24.dp))
        HypeOption(settings)
        Spacer(Modifier.height(24.dp))
        AssistStyleOption(settings)
        Spacer(Modifier.height(24.dp))
        TileStylePicker(settings)
        Spacer(Modifier.height(24.dp))
        Text("Starting level: $level", color = Color.White, fontSize = 18.sp)
        Slider(
            value = level.toFloat(),
            onValueChange = { level = it.toInt(); settings.startLevel = level },
            valueRange = 1f..15f,
            steps = 13,
        )
        Spacer(Modifier.height(24.dp))
        Text("Sound", color = Color.White, fontSize = 18.sp)
        Text(
            "Plays over your music or podcasts without pausing them, at media volume.",
            color = Color.Gray, fontSize = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        for (option in Soundscape.entries) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = scape == option,
                        role = Role.RadioButton,
                        onClick = {
                            scape = option
                            settings.soundscape = option
                            sounds.setSoundscape(option)
                            sounds.preview()
                        },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = scape == option, onClick = null)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(option.label, color = Color.White)
                    if (option != Soundscape.OFF) Text(option.description, color = Color.Gray, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        Button(onClick = onBack) { Text("Back") }
    }
}
