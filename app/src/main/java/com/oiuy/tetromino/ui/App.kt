package com.oiuy.tetromino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.oiuy.tetromino.crash.CrashReporter
import com.oiuy.tetromino.sound.GameSounds
import com.oiuy.tetromino.sound.Soundscape

private enum class Screen { START, OPTIONS, GAME, CLASSIC, VERSUS_SETUP, VERSUS }

val Bg = Color(0xFF101018)

@Composable
fun TetrominoApp(settings: Settings) {
    MaterialTheme(colorScheme = darkColorScheme(), typography = appTypography()) {
        var screen by remember { mutableStateOf(Screen.START) }
        val sounds = rememberGameSounds(settings)
        LaunchedEffect(screen) {
            CrashReporter.screen = "${screen.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }} screen"
            CrashReporter.remember(CrashReporter.screen)
        }
        Box(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
            when (screen) {
                Screen.START -> StartScreen(
                    highScore = settings.highScore,
                    classicHighScore = settings.classicHighScore,
                    fixedTileStyle = settings.fixedTileStyle,
                    surge = settings.surgeOn,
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
                    surge = settings.surgeOn,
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
    fixedTileStyle: TileStyle?,
    surge: Boolean,
    onStart: () -> Unit,
    onClassic: () -> Unit,
    onVersus: () -> Unit,
    onOptions: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        // The Grandmaster CPU plays behind the menu.
        HomeDemo(fixedTileStyle)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Tetromino", fontSize = 40.sp, color = Color.White, style = displayStyle())
            Spacer(Modifier.height(6.dp))
            Text(
                if (classicHighScore > 0) "Best $highScore  •  Classic best $classicHighScore" else "Best $highScore",
                color = Color.LightGray, fontSize = 15.sp,
            )
            Spacer(Modifier.height(36.dp))
            MenuGroup("Play") {
                MenuButton("Marathon", "Endless, faster every level", primary = true, onClick = onStart)
                MenuButton("Classic", "True random pieces, no bag", onClick = onClassic)
                MenuButton("Versus CPU", "Battle or score race, 20 CPU levels", onClick = onVersus)
            }
            if (surge) {
                Spacer(Modifier.height(10.dp))
                Text("Surge is on", color = SurgeGold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(24.dp))
            MenuButton("Options", "Controls, gameplay, assists, look and sound", onClick = onOptions)
        }
    }
}

/** A labelled block of menu buttons on a translucent panel, so the game behind stays visible. */
@Composable
private fun MenuGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth(0.8f)
            .background(Color(0xCC181822), RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title.uppercase(), color = Color.Gray, fontSize = 13.sp, letterSpacing = 2.sp, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** One menu choice: a name and a short line on what it is. */
@Composable
private fun MenuButton(label: String, hint: String, primary: Boolean = false, onClick: () -> Unit) {
    val body: @Composable ColumnScope.() -> Unit = {
        Text(label, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(hint, fontSize = 12.sp, color = if (primary) Color(0xFF2A2A38) else Color.Gray)
    }
    val m = Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 58.dp)
    if (primary) {
        Button(onClick = onClick, modifier = m) { Column(horizontalAlignment = Alignment.CenterHorizontally, content = body) }
    } else {
        OutlinedButton(onClick = onClick, modifier = m.background(Color(0x99101018), ButtonDefaults.outlinedShape)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = body)
        }
    }
}

/** The groups Options is sorted into; each opens its own page. */
private enum class OptionsSection(val title: String) {
    CONTROLS("Controls"),
    GAMEPLAY("Gameplay"),
    ASSISTS("Assists"),
    LOOK("Look"),
    SOUND("Sound"),
    CRASHES("Crash reports"),
}

@Composable
private fun OptionsScreen(settings: Settings, sounds: GameSounds, onBack: () -> Unit) {
    var section by remember { mutableStateOf<OptionsSection?>(null) }
    val open = section
    if (open != null) {
        // Back from a section returns to the list, not to the home screen.
        BackHandler { section = null }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text(open.title, fontSize = 28.sp, color = Color.White, style = displayStyle())
            Spacer(Modifier.height(20.dp))
            when (open) {
                OptionsSection.CONTROLS -> ControlsOptions(settings)
                OptionsSection.GAMEPLAY -> GameplayOptions(settings)
                OptionsSection.ASSISTS -> {
                    RotationAssistOption(settings)
                    Spacer(Modifier.height(24.dp))
                    HypeOption(settings)
                    Spacer(Modifier.height(24.dp))
                    AssistStyleOption(settings)
                }
                OptionsSection.LOOK -> TileStylePicker(settings)
                OptionsSection.SOUND -> SoundOptions(settings, sounds)
                OptionsSection.CRASHES -> CrashReportList()
            }
            Spacer(Modifier.height(32.dp))
            Button(onClick = { section = null }) { Text("Back") }
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Options", fontSize = 30.sp, color = Color.White, style = displayStyle())
        Spacer(Modifier.height(20.dp))
        for (s in OptionsSection.entries) {
            SectionRow(s.title, summary(s, settings)) { section = s }
            HorizontalDivider(color = Color(0xFF26262F))
        }
        Spacer(Modifier.height(32.dp))
        Button(onClick = onBack) { Text("Back") }
    }
}

/** What each section is set to now, in one line under its name. */
private fun summary(section: OptionsSection, settings: Settings): String = when (section) {
    OptionsSection.CONTROLS ->
        "Tap rotates ${if (settings.tapRotatesClockwise) "clockwise" else "counterclockwise"}  •  gesture guide"
    OptionsSection.GAMEPLAY ->
        "Start at level ${settings.startLevel}  •  Surge ${if (settings.surgeOn) "on" else "off"}"
    OptionsSection.ASSISTS -> listOf(
        "Rotation assist ${if (settings.rotationAssistOn) "on" else "off"}",
        "Hype ${if (settings.hypeOn) "on" else "off"}",
        settings.assistStyle.label,
    ).joinToString("  •  ")
    OptionsSection.LOOK -> "Blocks: ${settings.fixedTileStyle?.label ?: "shuffle each game"}"
    OptionsSection.SOUND -> settings.soundscape.label
    OptionsSection.CRASHES -> crashSummary()
}

@Composable
private fun SectionRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(summary, color = Color.Gray, fontSize = 13.sp)
        }
        Text("›", color = Color.Gray, fontSize = 26.sp)
    }
}

@Composable
private fun ControlsOptions(settings: Settings) {
    var cw by remember { mutableStateOf(settings.tapRotatesClockwise) }
    Text("Tap rotates", color = Color.White, fontSize = 18.sp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = cw, onClick = { cw = true; settings.tapRotatesClockwise = true })
        Text("Clockwise", color = Color.White)
        Spacer(Modifier.width(16.dp))
        RadioButton(selected = !cw, onClick = { cw = false; settings.tapRotatesClockwise = false })
        Text("Counterclockwise", color = Color.White)
    }
    Spacer(Modifier.height(24.dp))
    Text("Gestures", color = Color.White, fontSize = 18.sp)
    Spacer(Modifier.height(4.dp))
    for ((gesture, action) in listOf(
        "Tap" to "Rotate",
        "Drag left or right" to "Move",
        "Drag down" to "Soft drop",
        "Flick down" to "Hard drop",
        "Swipe up" to "Hold",
        "Second finger" to "Rotate",
    )) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(gesture, color = Color.LightGray, modifier = Modifier.weight(1f))
            Text(action, color = Color.White)
        }
    }
}

@Composable
private fun GameplayOptions(settings: Settings) {
    var level by remember { mutableIntStateOf(settings.startLevel) }
    var surge by remember { mutableStateOf(settings.surgeOn) }
    Text("Starting level: $level", color = Color.White, fontSize = 18.sp)
    Slider(
        value = level.toFloat(),
        onValueChange = { level = it.toInt(); settings.startLevel = level },
        valueRange = 1f..15f,
        steps = 13,
    )
    Spacer(Modifier.height(24.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = surge, role = Role.Switch, onValueChange = { surge = it; settings.surgeOn = it }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Surge", color = Color.White, fontSize = 18.sp)
            Text(
                "Clearing lines fills a meter. Tap the meter beside Pause to start a surge: for a while, " +
                    "lines you complete sink to the bottom instead of clearing, and gravity slows. " +
                    "When time runs out the whole pile clears at once as one huge combo. " +
                    "Works in Marathon, Classic and Versus, and the CPU uses it too.",
                color = Color.Gray, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = surge, onCheckedChange = null)
    }
}

@Composable
private fun SoundOptions(settings: Settings, sounds: GameSounds) {
    var scape by remember { mutableStateOf(settings.soundscape) }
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
}
