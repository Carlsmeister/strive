package se.carlsmeister.strive.plan

import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a dragged block of the editor lands (#61, PL-05). */
class ReorderTest {
    private fun drops(gap: Int, from: Int, vararg offsets: Int) = offsets.map { dropIndex(listOf(300, 100, 200), gap, from, it.toFloat()) }

    @Test
    fun aBlockLandsWhereItsEdgePassesTheNextOnesMiddle() {
        assertEquals(listOf(0, 0, 1, 1, 2, 2), drops(gap = 0, from = 0, 0, 49, 51, 199, 201, 900))
        assertEquals(listOf(2, 1, 1, 0, 0), drops(gap = 0, from = 2, -49, -51, -249, -251, -900))
    }

    @Test
    fun theGapCounts() {
        assertEquals(listOf(0, 1), drops(gap = 16, from = 0, 51, 67))
        assertEquals(listOf(2, 1), drops(gap = 16, from = 2, -51, -67))
    }
}
