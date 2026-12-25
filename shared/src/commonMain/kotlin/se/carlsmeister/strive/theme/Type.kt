package se.carlsmeister.strive.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The platform's system font cut for text of [size], or null where the default font is drawn as it is. */
internal expect fun systemFont(size: TextUnit): FontFamily?

/**
 * San Francisco's own tracking at [size] plus a board's `letter-spacing` [spacing], in em so it scales with the text. Compose does
 * not apply the font's table; Chrome does. A size missing from [AppleTracking] gets [spacing] alone: add it in tokens.py.
 */
internal fun appleTracking(size: TextUnit, spacing: TextUnit = 0.sp): TextUnit =
    ((AppleTracking[size.value] ?: 0) / 2048f + spacing.value / size.value).em

/** This style at another size, as CSS's `font-size`, `line-height` and `letter-spacing`: the font's cut and tracking follow the size. */
internal fun TextStyle.sized(size: TextUnit, line: TextUnit, spacing: TextUnit = 0.sp): TextStyle {
    val font = systemFont(size)
    return copy(fontSize = size, lineHeight = line, fontFamily = font, letterSpacing = if (font == null) spacing else appleTracking(size, spacing))
}
