package io.github.prefectatearth.midiconnection.gt1b.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class RolandChecksumTest {
    @Test
    fun editorModeOn() {
        assertEquals(0x7F.toByte(), RolandChecksum.of(byteArrayOf(0x7F, 0, 0, 0x01, 0x01)))
    }

    @Test
    fun patchChangeU99() {
        assertEquals(0x1D.toByte(), RolandChecksum.of(byteArrayOf(0, 1, 0, 0, 0, 0x62)))
    }

    @Test
    fun requestPatchName() {
        assertEquals(0x10.toByte(), RolandChecksum.of(byteArrayOf(0x60, 0, 0, 0, 0, 0, 0, 0x10)))
    }

    @Test
    fun sumMultipleOf128() {
        assertEquals(0x00.toByte(), RolandChecksum.of(byteArrayOf(0x40, 0x40)))
    }
}
