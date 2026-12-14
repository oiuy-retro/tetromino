package com.oiuy.tetromino.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.oiuy.tetromino.ai.AssistStyle

/** Options section: what the rotation assist and hype mode aim for. */
@Composable
fun AssistStyleOption(settings: Settings) {
    var style by remember { mutableStateOf(settings.assistStyle) }
    Column {
        Text("AI assistance style", color = Color.White, fontSize = 18.sp)
        Text(
            "What the rotation assist and hype mode aim for. The CPU opponent is not affected.",
            color = Color.Gray, fontSize = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        for (option in AssistStyle.entries) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = style == option,
                        role = Role.RadioButton,
                        onClick = {
                            style = option
                            settings.assistStyle = option
                        },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = style == option, onClick = null)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(option.label, color = Color.White)
                    Text(option.description, color = Color.Gray, fontSize = 13.sp)
                }
            }
        }
    }
}
