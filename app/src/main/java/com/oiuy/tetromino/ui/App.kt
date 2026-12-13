package com.oiuy.tetromino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oiuy.tetromino.Settings

private enum class Screen { START, OPTIONS, GAME }

val Bg = Color(0xFF101018)

@Composable
fun TetrominoApp(settings: Settings) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        var screen by remember { mutableStateOf(Screen.START) }
        Box(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
            when (screen) {
                Screen.START -> StartScreen(
                    highScore = settings.highScore,
                    onStart = { screen = Screen.GAME },
                    onOptions = { screen = Screen.OPTIONS },
                )
                Screen.OPTIONS -> {
                    BackHandler { screen = Screen.START }
                    OptionsScreen(settings, onBack = { screen = Screen.START })
                }
                Screen.GAME -> GameScreen(settings, onExit = { screen = Screen.START })
            }
        }
    }
}

@Composable
private fun StartScreen(highScore: Long, onStart: () -> Unit, onOptions: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Tetromino", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text("High score: $highScore", color = Color.LightGray)
        Spacer(Modifier.height(48.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth(0.6f).height(56.dp)) { Text("Start", fontSize = 20.sp) }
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
private fun OptionsScreen(settings: Settings, onBack: () -> Unit) {
    var cw by remember { mutableStateOf(settings.tapRotatesClockwise) }
    var level by remember { mutableIntStateOf(settings.startLevel) }
    Column(Modifier.fillMaxSize().padding(24.dp)) {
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
        TileStylePicker(settings)
        Spacer(Modifier.height(24.dp))
        Text("Starting level: $level", color = Color.White, fontSize = 18.sp)
        Slider(
            value = level.toFloat(),
            onValueChange = { level = it.toInt(); settings.startLevel = level },
            valueRange = 1f..15f,
            steps = 13,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onBack) { Text("Back") }
    }
}
