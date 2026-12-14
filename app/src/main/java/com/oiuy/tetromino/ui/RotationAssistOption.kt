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
import kotlin.math.roundToInt

/**
 * Options section for the one-hand rotation assist: a switch, and a strength slider with one
 * step per CPU level (so it follows the levels if their number changes).
 */
@Composable
fun RotationAssistOption(settings: Settings) {
    val levels = AiLevel.entries
    var on by remember { mutableStateOf(settings.rotationAssistOn) }
    var index by remember { mutableIntStateOf(levels.indexOf(settings.rotationAssistLevel).coerceAtLeast(0)) }
    val level = levels[index]

    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = on, role = Role.Switch, onValueChange = {
                    on = it
                    settings.rotationAssistOn = it
                }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("One-hand rotation assist", color = Color.White, fontSize = 18.sp)
                Text(
                    "The CPU turns each new piece the way it would play it. You still slide and drop it, and a tap still rotates.",
                    color = Color.Gray, fontSize = 13.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = null)
        }
        if (on) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Strength: CPU level ${index + 1} of ${levels.size} (${level.label})",
                color = Color.White,
            )
            val best = ((1.0 - level.profile.mistakeChance) * 10).roundToInt()
            Text(
                "Turns pieces its best way about $best times in 10. Higher levels slip less.",
                color = Color.Gray, fontSize = 13.sp,
            )
            Slider(
                value = index.toFloat(),
                onValueChange = {
                    index = it.roundToInt().coerceIn(0, levels.size - 1)
                    settings.rotationAssistLevel = levels[index]
                },
                valueRange = 0f..(levels.size - 1).toFloat(),
                steps = (levels.size - 2).coerceAtLeast(0),
            )
        }
    }
}
