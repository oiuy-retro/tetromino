package com.oiuy.tetromino.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oiuy.tetromino.Settings
import com.oiuy.tetromino.game.PieceType

/** Shown in the preview for "Shuffle each game": one block in each of a few styles. */
private val ShufflePreview = listOf(
    TileStyle.PHOSPHOR, TileStyle.VOXEL, TileStyle.CONSOLE_89, TileStyle.STAINED_GLASS,
    TileStyle.ARCADE_SHINE, TileStyle.KNIT, TileStyle.HOLO,
)

/**
 * Options row for the block style: "Shuffle each game" (the default) or one style for every
 * level. Arrows step through the choices and a row of blocks previews the pick.
 */
@Composable
fun TileStylePicker(settings: Settings) {
    val choices: List<TileStyle?> = listOf<TileStyle?>(null) + TileStyle.entries
    var index by remember { mutableIntStateOf(choices.indexOf(settings.fixedTileStyle).coerceAtLeast(0)) }
    fun pick(i: Int) {
        index = Math.floorMod(i, choices.size)
        settings.fixedTileStyle = choices[index]
    }
    val chosen = choices[index]
    Text("Block style", color = Color.White, fontSize = 18.sp)
    Text(
        if (chosen == null) "A new random order every game. Each level keeps its style for the whole game."
        else "Every level uses this style, with its own background.",
        color = Color.Gray, fontSize = 13.sp,
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { pick(index - 1) }, modifier = Modifier.semantics { contentDescription = "Previous block style" }) {
            Text("‹", fontSize = 28.sp, color = Color.White)
        }
        Text(
            chosen?.label ?: "Shuffle each game",
            Modifier.weight(1f),
            color = Color.White,
            fontSize = 17.sp,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = { pick(index + 1) }, modifier = Modifier.semantics { contentDescription = "Next block style" }) {
            Text("›", fontSize = 28.sp, color = Color.White)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
        val pieces = PieceType.PLAYABLE
        val cell = minOf(size.height, size.width / pieces.size)
        val x0 = (size.width - cell * pieces.size) / 2f
        pieces.forEachIndexed { i, p ->
            val style = chosen ?: ShufflePreview[i % ShufflePreview.size]
            drawTile(style, Offset(x0 + i * cell, (size.height - cell) / 2f), cell, Color(p.argb))
        }
    }
}
