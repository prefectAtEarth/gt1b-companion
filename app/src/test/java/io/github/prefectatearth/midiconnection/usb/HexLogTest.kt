package io.github.prefectatearth.midiconnection.usb

import org.junit.Assert.assertEquals
import org.junit.Test

class HexLogTest {
    @Test
    fun formatsUppercaseSpaceSeparated() {
        assertEquals("F0 41 00", byteArrayOf(0xF0.toByte(), 0x41, 0x00).toHex())
    }

    @Test
    fun respectsLength() {
        assertEquals("F0 41", byteArrayOf(0xF0.toByte(), 0x41, 0x00).toHex(2))
    }
}
