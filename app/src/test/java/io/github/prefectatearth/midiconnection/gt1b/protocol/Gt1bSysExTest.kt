package io.github.prefectatearth.midiconnection.gt1b.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Gt1bSysExTest {
    @Test
    fun editorModeOn() {
        assertArrayEquals(hex("F0 41 00 00 00 00 3E 12 7F 00 00 01 01 7F F7"), Gt1bSysEx.editorMode(true))
    }

    @Test
    fun editorModeOff() {
        assertArrayEquals(hex("F0 41 00 00 00 00 3E 12 7F 00 00 01 00 00 F7"), Gt1bSysEx.editorMode(false))
    }

    @Test
    fun requestPatchNumber() {
        assertArrayEquals(
            hex("F0 41 00 00 00 00 3E 11 00 01 00 00 00 00 00 02 7D F7"),
            Gt1bSysEx.rq1(Gt1bAddresses.PATCH_NUMBER, Gt1bAddresses.PATCH_NUMBER_SIZE),
        )
    }

    @Test
    fun requestPatchName() {
        assertArrayEquals(
            hex("F0 41 00 00 00 00 3E 11 60 00 00 00 00 00 00 10 10 F7"),
            Gt1bSysEx.rq1(Gt1bAddresses.TEMP_PATCH_NAME, Gt1bAddresses.PATCH_NAME_LENGTH),
        )
    }

    @Test
    fun rq1EncodesSizeIn7BitBytes() {
        assertArrayEquals(hex("00 00 01 48"), Gt1bSysEx.rq1(0, 200).copyOfRange(12, 16))
    }

    @Test
    fun parsesPatchChange() {
        assertEquals(
            Dt1(0x00010000, byteArrayOf(0x00, 0x62)),
            Gt1bSysEx.parseDt1(hex("F0 41 00 00 00 00 3E 12 00 01 00 00 00 62 1D F7")),
        )
    }

    @Test
    fun rejectsBadChecksum() {
        assertNull(Gt1bSysEx.parseDt1(hex("F0 41 00 00 00 00 3E 12 00 01 00 00 00 62 1E F7")))
    }

    @Test
    fun rejectsOtherModel() {
        assertNull(Gt1bSysEx.parseDt1(hex("F0 41 00 00 00 00 3D 12 00 01 00 00 00 62 1D F7")))
    }

    @Test
    fun rejectsRq1() {
        assertNull(Gt1bSysEx.parseDt1(Gt1bSysEx.rq1(Gt1bAddresses.PATCH_NUMBER, 2)))
    }

    @Test
    fun rejectsTruncated() {
        assertNull(Gt1bSysEx.parseDt1(hex("F0 41 00 00 F7")))
    }

    @Test
    fun rejectsMessageWithoutData() {
        assertNull(Gt1bSysEx.parseDt1(hex("F0 41 00 00 00 00 3E 12 00 01 00 00 7F F7")))
    }
}
