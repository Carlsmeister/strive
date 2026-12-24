package se.carlsmeister.strive

import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals

class FileExchangeTest {
    /** A stream that hands out one byte a read, as a slow document provider may. */
    private fun trickle(bytes: ByteArray): InputStream = object : ByteArrayInputStream(bytes) {
        override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 1))
    }

    @Test
    fun aStreamThatTricklesIsReadUpToTheCountAndNoFurther() {
        val bytes = ByteArray(150) { it.toByte() }
        val input = trickle(bytes)
        assertContentEquals(bytes.copyOf(100), input.readUpTo(100))
        assertContentEquals(bytes.copyOfRange(100, 150), input.readBytes())
    }

    @Test
    fun aStreamShorterThanTheCountIsReadToItsEnd() {
        assertContentEquals(ByteArray(3), trickle(ByteArray(3)).readUpTo(100))
    }
}
