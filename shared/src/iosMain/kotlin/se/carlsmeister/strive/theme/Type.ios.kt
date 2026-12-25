package se.carlsmeister.strive.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.unit.TextUnit

// One family per size: SystemFont has no equals, so a new family would never equal the last and Compose would resolve it again.
private val families = mutableMapOf<Float, FontFamily>()

/**
 * San Francisco at its optical size (`opsz`, which starts at 17) and exact weight. Compose draws the system font at opsz 17 whatever
 * its size, and its semibold at 590. The weights are the four Strive draws.
 */
@OptIn(ExperimentalTextApi::class)
internal actual fun systemFont(size: TextUnit): FontFamily? = families.getOrPut(size.value) {
    FontFamily(listOf(400, 500, 600, 700).map { weight ->
        SystemFont(".AppleSystemUIFont", FontWeight(weight), variationSettings = FontVariation.Settings(
            FontVariation.weight(weight), FontVariation.Setting("opsz", size.value.coerceAtLeast(17f)),
        ))
    })
}
