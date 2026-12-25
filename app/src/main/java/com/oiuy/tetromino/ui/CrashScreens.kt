package com.oiuy.tetromino.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oiuy.tetromino.crash.CrashReport
import com.oiuy.tetromino.crash.CrashReporter
import com.oiuy.tetromino.game.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * After a crash, tells the player before [content] starts, and offers the report. The game waits
 * behind it, so even a crash at start-up can be read here. Shown once per crash.
 */
@Composable
fun CrashGate(find: () -> CrashReport? = CrashReporter::takeUnseen, content: @Composable () -> Unit) {
    var looked by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf<CrashReport?>(null) }
    LaunchedEffect(Unit) {
        crash = withContext(Dispatchers.IO) { find() }
        looked = true
    }
    val c = crash
    when {
        !looked -> Box(Modifier.fillMaxSize().background(Bg))
        c == null -> content()
        else -> CrashNotice(c, onContinue = { crash = null })
    }
}

/** Kept plain (no game drawing, sounds or bundled fonts), so whatever crashed can't crash it too. */
@Composable
internal fun CrashNotice(crash: CrashReport, onContinue: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    BackHandler { if (open) open = false else onContinue() }
    MaterialTheme(colorScheme = darkColorScheme()) {
        Column(
            Modifier.fillMaxSize().background(Bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = if (open) Arrangement.Top else Arrangement.Center,
        ) {
            if (open) {
                CrashReportText(crash)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onContinue) { Text("Continue to the game") }
            } else {
                Text("Tetromino crashed last time", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(crash.error.ifEmpty { crash.kind }, color = Color(0xFFFF8A80), fontSize = 15.sp)
                if (crash.playing.isNotEmpty()) Text(crash.playing, color = Color.LightGray, fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                Text(
                    "The full report is saved on this phone and isn't sent anywhere. You can find it later in Options > Crash reports.",
                    color = Color.Gray, fontSize = 14.sp,
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("See the report") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Continue to the game") }
            }
        }
    }
}

/** Options > Crash reports: the saved reports, newest first; tap one to read, copy or share it. */
@Composable
internal fun CrashReportList() {
    val reports = remember { CrashReporter.reports() }
    var open by remember { mutableStateOf<CrashReport?>(null) }
    val shown = open
    if (shown != null) {
        BackHandler { open = null }
        CrashReportText(shown)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { open = null }) { Text("All crash reports") }
        return
    }
    Text(
        "If the game crashes, the reason is saved here. Reports stay on this phone unless you copy or share one.",
        color = Color.Gray, fontSize = 13.sp,
    )
    Spacer(Modifier.height(12.dp))
    if (reports.isEmpty()) Text("No crashes saved.", color = Color.White)
    for (r in reports) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = r }.padding(vertical = 12.dp)) {
            Text(crashTime(r.time), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(r.error.ifEmpty { r.kind }, color = Color(0xFFFF8A80), fontSize = 13.sp, maxLines = 2)
            if (r.playing.isNotEmpty()) Text(r.playing, color = Color.Gray, fontSize = 13.sp, maxLines = 2)
        }
        HorizontalDivider(color = Color(0xFF26262F))
    }
}

/** One report in full, with Copy and Share. */
@Composable
private fun CrashReportText(report: CrashReport) {
    val context = LocalContext.current
    val text = remember(report) { report.text() }
    var note by remember(report) { mutableStateOf("") }
    Text(crashTime(report.time), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { note = if (copy(context, text)) "Copied" else "Could not copy" }) { Text("Copy") }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(onClick = { note = if (share(context, text)) "" else "No app to share with" }) { Text("Share") }
        Spacer(Modifier.width(12.dp))
        Text(note, color = Color.LightGray, fontSize = 13.sp)
    }
    Spacer(Modifier.height(12.dp))
    Text(text, color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
}

/** What Options shows under Crash reports. */
internal fun crashSummary(): String {
    val reports = CrashReporter.reports()
    return when (reports.size) {
        0 -> "None saved"
        1 -> "1 saved, ${crashTime(reports[0].time)}"
        else -> "${reports.size} saved, last ${crashTime(reports[0].time)}"
    }
}

private fun crashTime(time: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

private fun copy(context: Context, text: String): Boolean = try {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Tetromino crash report", text))
    true
} catch (e: Exception) {
    Log.w("CrashScreens", "Copy failed", e)
    false
}

private fun share(context: Context, text: String): Boolean = try {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Tetromino crash report")
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share crash report"))
    true
} catch (e: Exception) {
    Log.w("CrashScreens", "Share failed", e)
    false
}

/** While a game is on screen, lets a crash report say what was going on in it. */
@Composable
internal fun CrashNotes(mode: String, game: Game, styles: TileStyleOrder) {
    DisposableEffect(mode, game, styles) {
        val describe = { playNotes(mode, game, styles) }
        CrashReporter.playing = describe
        onDispose { if (CrashReporter.playing === describe) CrashReporter.playing = null }
    }
    LaunchedEffect(mode, game.level, styles, game.isSurging) {
        CrashReporter.remember(shortNotes(mode, game, styles))
    }
}

private fun shortNotes(mode: String, game: Game, styles: TileStyleOrder): String =
    "$mode, level ${game.level}, ${styles.styleFor(game.level).label} blocks" + if (game.isSurging) ", during a surge" else ""

/** One line on the state of [game]: mode, level and block style first, then details that help find a fault. */
internal fun playNotes(mode: String, game: Game, styles: TileStyleOrder): String = buildList {
    add(shortNotes(mode, game, styles))
    add("${game.lines} lines")
    add("${game.piecesPlaced} pieces")
    if (game.surgeEnabled && !game.isSurging) add("Surge on at ${(game.surgeCharge * 100).toInt()}%")
    if (game.surgeActive) add("${game.packedRows} lines packed")
    game.lineClearEffect?.let { add(if (it.packed) "packing ${it.rowsCleared}" else "clearing ${it.rowsCleared}") }
    if (game.isHardDropSliding) add("hard drop landing")
    if (game.gameOverEffect != null) add("game over animation")
    if (game.incomingGarbage > 0) add("${game.incomingGarbage} garbage rows waiting")
    add(game.state.name.lowercase())
}.joinToString(", ")
