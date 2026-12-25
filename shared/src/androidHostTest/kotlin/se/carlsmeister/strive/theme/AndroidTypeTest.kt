package se.carlsmeister.strive.theme

import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AndroidTypeTest {
    @Test
    fun sizedLeavesRobotoItsOwnSpacing() {
        val style = StriveTypography.bodySmall.sized(38.sp, 44.sp, (-1).sp)
        assertNull(style.fontFamily)
        assertEquals(listOf(38.sp, 44.sp, (-1).sp), listOf(style.fontSize, style.lineHeight, style.letterSpacing))
        assertEquals(0.sp, StriveTypography.titleMedium.letterSpacing)
    }
}
