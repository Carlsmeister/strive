package se.carlsmeister.strive.theme

import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypeTest {
    private val roles = with(StriveTypography) {
        listOf(displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall, titleLarge, titleMedium,
            titleSmall, bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall)
    }

    @Test
    fun everyRoleHasCssLeading() {
        val css = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
        assertEquals(roles.map { css }, roles.map { it.lineHeightStyle })
    }

    @Test
    fun everyRolesSizeHasItsTracking() =
        assertEquals(emptyList(), roles.map { it.fontSize.value }.filter { it !in AppleTracking })

    /** SF's table is in 1/2048 em; a board's own `letter-spacing` comes on top, and both scale with the text. */
    @Test
    fun aTextIsSpacedAsSanFranciscoIsAtItsSize() {
        for ((size, spacing, em) in listOf(
            Triple(17, 0f, -52 / 2048f), Triple(12, 0f, 0f), Triple(28, 0f, 28 / 2048f),
            Triple(13, .3f, -12 / 2048f + .3f / 13), Triple(38, -1f, 20 / 2048f - 1f / 38),
        )) {
            val tracking = appleTracking(size.sp, spacing.sp)
            assertTrue(tracking.isEm, "$size")
            assertEquals(em, tracking.value, 1e-5f, "$size")
        }
    }

    @Test
    fun aSizeOutsideTheTableGetsNoTracking() = assertEquals(listOf(0f, 0f), listOf(19.sp, 17.5.sp).map { appleTracking(it).value })
}
