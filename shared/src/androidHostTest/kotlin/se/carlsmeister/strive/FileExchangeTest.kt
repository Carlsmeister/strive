package se.carlsmeister.strive

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FileExchangeTest {
    private val cache = createTempDirectory("strive").toFile()

    /** The phone's own clock, since a share's age is read from the file system. */
    private val now = System.currentTimeMillis()
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    @AfterTest
    fun clear() {
        cache.deleteRecursively()
    }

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

    @Test
    fun aSecondShareOfANameLeavesTheFirstOnesFile() {
        val first = fileToShare(cache, "strive.json", byteArrayOf(1), now)
        val second = fileToShare(cache, "strive.json", byteArrayOf(2), now)
        assertContentEquals(byteArrayOf(1), first.readBytes())
        assertContentEquals(byteArrayOf(2), second.readBytes())
        assertEquals("strive.json", second.name)
    }

    @Test
    fun aShareOlderThanADayIsCleared() {
        fileToShare(cache, "strive.db", byteArrayOf(1), now)
        val second = fileToShare(cache, "strive.json", byteArrayOf(2), now + day + minute)
        assertEquals(listOf(second.parentFile), File(cache, "backup").listFiles()!!.toList())
    }

    @Test
    fun aShareYoungerThanADayStays() {
        val first = fileToShare(cache, "strive.db", byteArrayOf(1), now)
        fileToShare(cache, "strive.json", byteArrayOf(2), now + day - minute)
        assertTrue(first.exists())
    }
}
