package xyz.smart_kits.dropit

import xyz.smart_kits.dropit.work.contentSum
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** The sum of a file's bytes: every client works it out the same way, so these values are the ones the others are tested against */
class SumTest {
    private fun sumOf(bytes: ByteArray) = contentSum(ByteArrayInputStream(bytes))
    private val nine = ByteArray(9 shl 20) { 7 }

    @Test fun `the same value as the other clients`() {
        assertEquals("lZXJ35AHUUjrBoYDZd8zWA", sumOf("hello".toByteArray()))
        assertEquals("MZiDk_hMibeifl7105qqkw", sumOf(nine))
    }

    @Test fun `how the bytes come in does not matter`() {
        val slow = object : InputStream() {
            private val from = ByteArrayInputStream(nine)
            override fun read() = from.read()
            override fun read(b: ByteArray, off: Int, len: Int) = from.read(b, off, minOf(len, 12_345))
        }
        assertEquals("MZiDk_hMibeifl7105qqkw", contentSum(slow))
    }

    @Test fun `one byte changed is another sum, at a piece's edge too`() {
        for (at in listOf(0, (4 shl 20) - 1, 4 shl 20, nine.size - 1)) assertNotEquals(sumOf(nine), sumOf(nine.copyOf().also { it[at] = 8 }))
        assertNotEquals(sumOf(ByteArray(4 shl 20)), sumOf(ByteArray((4 shl 20) + 1)))
    }

    @Test fun `a file, and one that is not there`() {
        val f = File.createTempFile("sum", null)
        try { f.writeText("hello"); assertEquals("lZXJ35AHUUjrBoYDZd8zWA", contentSum(f)) } finally { f.delete() }
        assertNull(contentSum(f))
    }
}
