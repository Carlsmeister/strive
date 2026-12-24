package se.carlsmeister.strive.data

import kotlin.test.Test
import kotlin.test.assertEquals

class PickedFileTest {
    @Test
    fun aLargeFileThatIsNotStrivesIsNotReadWhole() {
        assertEquals(100, readPicked({ ByteArray(it) }, { error("read the rest") }).size)
    }

    @Test
    fun aStriveFileIsReadWhole() {
        val header = "SQLite format 3\u0000".encodeToByteArray().copyOf(100).also { it[63] = 1 }
        assertEquals(103, readPicked({ header.copyOf(it) }, { ByteArray(3) }).size)
    }
}
