package com.oiuy.tetromino.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oiuy.tetromino.Settings
import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.HypeDealer
import kotlin.math.roundToInt

/** Options section for hype mode: a switch, and a strength slider with one step per CPU level. */
@Composable
fun HypeOption(settings: Settings) {
    val levels = AiLevel.entries
    var on by remember { mutableStateOf(settings.hypeOn) }
    var index by remember { mutableIntStateOf(levels.indexOf(settings.hypeLevel).coerceAtLeast(0)) }
    val level = levels[index]

    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = on, role = Role.Switch, onValueChange = {
                    on = it
                    settings.hypeOn = it
                }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Hype mode", color = Color.White, fontSize = 18.sp)
                Text(
                    "The CPU deals your pieces in the order it thinks helps you most. The first Up next piece is always the one you get.",
                    color = Color.Gray, fontSize = 13.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = null)
        }
        if (on) {
            Spacer(Modifier.height(8.dp))
            Text("Strength: CPU level ${index + 1} of ${levels.size} (${level.label})", color = Color.White)
            Text(describe(level), color = Color.Gray, fontSize = 13.sp)
            Slider(
                value = index.toFloat(),
                onValueChange = {
                    index = it.roundToInt().coerceIn(0, levels.size - 1)
                    settings.hypeLevel = levels[index]
                },
                valueRange = 0f..(levels.size - 1).toFloat(),
                steps = (levels.size - 2).coerceAtLeast(0),
            )
        }
    }
}

private fun describe(level: AiLevel): String {
    val dealer = HypeDealer(com.oiuy.tetromino.game.Bag(), level)
    val best = (dealer.bestChance * 10).roundToInt()
    val free = (dealer.freeChance * 10).roundToInt()
    return when {
        dealer.freeChance >= 1.0 -> "Ignores the bag: every piece is whichever of the seven fits best."
        free > 0 -> "Reorders each bag, and for about $free in 10 pieces ignores the bag and deals the best of all seven."
        best >= 10 -> "Reorders each bag of seven into its best order."
        else -> "Moves the best piece of the bag to the front for about $best in 10 pieces."
    }
}
