package io.github.prefectatearth.midiconnection.gt1b.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class PatchTest {
    @Test
    fun labels() {
        val expected = mapOf(0 to "U01", 98 to "U99", 99 to "P01", 197 to "P99", 198 to "#198", -1 to "#-1")
        assertEquals(expected, expected.mapValues { (index, _) -> PatchNumber(index).label })
    }

    @Test
    fun fromDataSevenBit() {
        assertEquals(98, PatchNumber.fromData(byteArrayOf(0x00, 0x62)).index)
        assertEquals(133, PatchNumber.fromData(byteArrayOf(0x01, 0x05)).index)
    }

    @Test
    fun decodesAndTrims() {
        assertEquals("Funky Slap", PatchName.decode("Funky Slap      ".toByteArray()))
    }

    @Test
    fun replacesNonPrintable() {
        assertEquals("AB C", PatchName.decode("AB".toByteArray() + 0x00 + "C".toByteArray() + ByteArray(12)))
    }

    @Test
    fun ignoresBytesBeyond16() {
        assertEquals("ABCDEFGHIJKLMNOP", PatchName.decode("ABCDEFGHIJKLMNOPQRST".toByteArray()))
    }
}
