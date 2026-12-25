package se.carlsmeister.strive.theme

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypeSitesTest {
    private fun lines(root: String) = File(root).walkTopDown().filter { it.extension == "kt" && it.name != "TypeSitesTest.kt" }
        .flatMap { f -> f.readLines().map { f.name to it.trim() } }.toList()

    @Test
    fun noSourceNamesCssLineBox() {
        assertTrue(lines("src").size > 5_000, "the scan found the sources")
        assertEquals(emptyList(), lines("src").filter { "CssLineBox" in it.second })
    }

    /**
     * San Francisco's cut and tracking follow the size, so a size or spacing set by hand draws text the wrong width. Left out:
     * `sized` itself, Unbounded's `.celebrate`, and the 7 sp space in a set's cell, which is a gap and not text.
     */
    @Test
    fun everySizeGoesThroughSized() {
        val byHand = Regex("""\b(fontSize|letterSpacing)\s*=(?!=)""")
        assertEquals(emptyList(), lines("src/commonMain/kotlin")
            .filter { (file, line) -> byHand.containsMatchIn(line) && file !in listOf("Type.kt", "Celebrate.kt") && "fontSize = 7.sp" !in line })
    }

    /** The boards set these with CSS's `font:` shorthand, which resets `.strive`'s tabular figures; tabular ones draw them wider. */
    @Test
    fun textsSetWithTheFontShorthandDrawProportionalFigures() {
        val texts = mapOf("the rest countdown" to "Text(clock(left", "15 s" to "Text(\"15 s\"", "the Log label" to "Text(log,",
            "the plate keys" to "text, Modifier.weight(1f), style", "the add button's label" to "Text(text, style = MaterialTheme.typography.titleSmall")
        val source = lines("src/commonMain/kotlin").map { it.second }
        assertEquals(emptySet(), texts.filterValues { start -> source.filter { it.startsWith(start) }.map { ".board()" in it } != listOf(true) }.keys)
    }

    /** A size outside the table is drawn without San Francisco's tracking: add it to TRACKING in tokens.py. */
    @Test
    fun everySizeTheAppSetsHasItsTracking() {
        val literal = Regex("""\bsized\((\d+(?:\.\d+)?)\.sp""")
        // The ⋯ pill (ui/Buttons.kt) and the wheel (ui/Wheel.kt) pick theirs on a `val size =` line first.
        val picked = Regex("""(\d+(?:\.\d+)?)\.sp""")
        val sizes = lines("src").flatMap { (_, line) ->
            (if ("val size = " in line) picked else literal).findAll(line).map { it.groupValues[1].toFloat() }
        }.toSet()
        assertEquals(emptySet(), setOf(38f, 14f, 22f) - sizes, "the scan found the sizes")
        assertEquals(emptySet(), sizes - AppleTracking.keys)
        // A size passed any other way would escape the scan. Tokens.kt's roles are checked by tokens.py.
        val variable = Regex("""\.sized\((?!\d)""")
        assertEquals(setOf("Buttons.kt", "Wheel.kt"), lines("src/commonMain/kotlin")
            .filter { (file, line) -> variable.containsMatchIn(line) && file !in listOf("Type.kt", "Tokens.kt") }.map { it.first }.toSet())
    }
}
