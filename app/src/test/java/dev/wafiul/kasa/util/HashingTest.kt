package dev.wafiul.kasa.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HashingTest {

    @Test
    fun `sha256 matches standard test vectors`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashing.sha256Hex("")
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256Hex("abc")
        )
    }

    @Test
    fun `sha256 is deterministic and encodes utf8`() {
        val value = Hashing.sha256Hex("kopi kita • Rp 25.000")
        assertEquals(64, value.length)
        assertTrue(value.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(value, Hashing.sha256Hex("kopi kita • Rp 25.000"))
    }
}
