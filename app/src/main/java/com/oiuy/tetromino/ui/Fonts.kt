package com.oiuy.tetromino.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import com.oiuy.tetromino.R

/**
 * Bundled fonts, both under the SIL Open Font License 1.1 (licences in assets/licenses):
 * Bungee, a chunky signage face, for titles and the big clear popups; Chakra Petch, a squared
 * techno face, for everything else.
 */
val DisplayFont = FontFamily(Font(R.font.bungee_regular, FontWeight.Normal))

val BodyFont = FontFamily(
    Font(R.font.chakra_petch_regular, FontWeight.Normal),
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
    Font(R.font.chakra_petch_bold, FontWeight.Bold),
)

/** A title in the display face. It has one weight, so it is never thickened artificially. */
fun displayStyle(base: TextStyle = TextStyle.Default): TextStyle =
    base.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Normal, fontSynthesis = FontSynthesis.None)

/** Material's type scale with the bundled faces: display and headline sizes in Bungee, the rest in Chakra Petch. */
fun appTypography(): Typography {
    val t = Typography()
    fun body(s: TextStyle) = s.copy(fontFamily = BodyFont)
    return Typography(
        displayLarge = displayStyle(t.displayLarge),
        displayMedium = displayStyle(t.displayMedium),
        displaySmall = displayStyle(t.displaySmall),
        headlineLarge = displayStyle(t.headlineLarge),
        headlineMedium = displayStyle(t.headlineMedium),
        headlineSmall = displayStyle(t.headlineSmall),
        titleLarge = body(t.titleLarge),
        titleMedium = body(t.titleMedium),
        titleSmall = body(t.titleSmall),
        bodyLarge = body(t.bodyLarge),
        bodyMedium = body(t.bodyMedium),
        bodySmall = body(t.bodySmall),
        labelLarge = body(t.labelLarge),
        labelMedium = body(t.labelMedium),
        labelSmall = body(t.labelSmall),
    )
}
