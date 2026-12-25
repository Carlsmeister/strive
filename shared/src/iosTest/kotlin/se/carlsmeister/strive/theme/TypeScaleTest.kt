package se.carlsmeister.strive.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TEXT = "Bench Press BB 82.5 × 8"

// Chrome's width of TEXT, in pt, per style: the 15 roles, then sizes and weights the workout sets itself. Measured on 2026-12-24
// with system-ui at device scale 3 (#81).
private val widths = with(StriveTypography) {
    listOf(
        Triple("display-large", displayLarge, 616.401f), Triple("display-medium", displayMedium, 487.281f),
        Triple("display-small", displaySmall, 379.021f), Triple("headline-large", headlineLarge, 387.302f),
        Triple("headline-medium", headlineMedium, 300.047f), Triple("headline-small", headlineSmall, 236.099f),
        Triple("title-large", titleLarge, 217.057f), Triple("title-medium", titleMedium, 195.734f),
        Triple("title-small", titleSmall, 176.078f), Triple("body-large", bodyLarge, 188.464f),
        Triple("body-medium", bodyMedium, 169.661f), Triple("body-small", bodySmall, 149.958f),
        Triple("label-large", labelLarge, 195.734f), Triple("label-medium", labelMedium, 140.042f),
        Triple("label-small", labelSmall, 129.854f),
        Triple("28/700", headlineMedium.copy(fontWeight = FontWeight(700)), 320.370f),
        Triple("38/700, -1 px", displaySmall.copy(fontWeight = FontWeight(700)).sized(38.sp, 44.sp, (-1).sp), 408.370f),
        Triple("26/400", headlineMedium.sized(26.sp, 32.sp), 278.406f),
        Triple("16/600", titleSmall.sized(16.sp, 21.sp), 186.375f),
        Triple("13/600, .3 px", bodySmall.copy(fontWeight = FontWeight(600)).sized(13.sp, 18.sp, .3.sp), 162.422f),
    )
}

@OptIn(ExperimentalTestApi::class)
class TypeScaleTest {
    private fun measuring(test: (TextMeasurer) -> Unit) = runSkikoComposeUiTest(Size(1170f, 2532f), Density(3f)) {
        lateinit var measurer: TextMeasurer
        setContent { measurer = rememberTextMeasurer() }
        test(measurer)
    }

    /** Within 1 px per 10 glyphs, in the proportional figures the boards were drawn with. */
    @Test
    fun everyRoleIsAsWideAsOnTheBoards() = measuring { measurer ->
        val misses = widths.mapNotNull { (name, style, expected) ->
            val line = measurer.measure(TEXT, style.copy(fontFeatureSettings = null))
            val width = (line.getLineRight(0) - line.getLineLeft(0)) / 3
            "$name: $width against $expected".takeIf { abs(width - expected) > TEXT.length / 10f / 3f }
        }
        assertEquals(emptyList(), misses)
    }

    @Test
    fun oneLineIsAsTallAsItsLineHeight() = measuring { assertEquals(emptyList(), heightMisses(it, "Food", lines = 1)) }

    @Test
    fun twoLinesAreTwiceTheLineHeight() = measuring { assertEquals(emptyList(), heightMisses(it, "Food\nFood", lines = 2)) }

    /** The 15 roles in which [text] is more than 1 px from [lines] line heights tall. */
    private fun heightMisses(measurer: TextMeasurer, text: String, lines: Int) = widths.take(15).mapNotNull { (name, style, _) ->
        val height = measurer.measure(text, style).size.height
        val expected = style.lineHeight.value * 3 * lines
        "$name: $height against $expected".takeIf { abs(height - expected) > 1f }
    }

    @Test
    fun foodsBodyBreaksAsTheBoardDoes() = measuring { measurer ->
        val text = "Calories and protein against a daily target, logged from what you eat. It lands here, and nothing else moves."
        val body = measurer.measure(text, StriveTypography.bodyMedium.copy(fontFeatureSettings = null), constraints = Constraints(maxWidth = 283 * 3))
        val lines = List(body.lineCount) { text.substring(body.getLineStart(it), body.getLineEnd(it)).trim() }
        assertTrue(lines.zipWithNext().any { (line, next) -> line.endsWith("It lands") && next.startsWith("here,") }, "$lines")
    }
}
