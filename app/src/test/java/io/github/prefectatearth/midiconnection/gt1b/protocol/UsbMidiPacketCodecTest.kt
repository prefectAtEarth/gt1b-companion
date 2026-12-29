package io.github.prefectatearth.midiconnection.gt1b.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class UsbMidiPacketCodecTest {
    private val message = Gt1bSysEx.editorMode(true)
    private val encoded = hex("04 F0 41 00 04 00 00 00 04 3E 12 7F 04 00 00 01 07 01 7F F7")
    private val decoder = UsbMidiSysExDecoder()

    private fun assertMessages(
        actual: List<ByteArray>,
        vararg expected: ByteArray,
    ) = assertEquals(expected.map { it.toList() }, actual.map { it.toList() })

    @Test
    fun encodesEditorMode() {
        assertArrayEquals(encoded, UsbMidiPacketCodec.encodeSysEx(message))
    }

    @Test
    fun encodesPatchNumberRequest() {
        val result = UsbMidiPacketCodec.encodeSysEx(Gt1bSysEx.rq1(Gt1bAddresses.PATCH_NUMBER, 2))
        assertEquals(24, result.size)
        assertArrayEquals(hex("07 02 7D F7"), result.copyOfRange(20, 24))
    }

    @Test
    fun encodesTwoByteTail() {
        val result = UsbMidiPacketCodec.encodeSysEx(hex("F0") + ByteArray(14) + hex("7D F7"))
        assertEquals(24, result.size)
        assertArrayEquals(hex("06 7D F7 00"), result.copyOfRange(20, 24))
    }

    @Test
    fun encodesOneByteTail() {
        val result = UsbMidiPacketCodec.encodeSysEx(hex("F0") + ByteArray(14) + hex("F7"))
        assertEquals(24, result.size)
        assertArrayEquals(hex("05 F7 00 00"), result.copyOfRange(20, 24))
    }

    @Test
    fun decodesRoundTrip() {
        assertMessages(decoder.feed(UsbMidiPacketCodec.encodeSysEx(message)), message)
    }

    @Test
    fun decodesEveryTailLength() {
        val messages = (13..15).map { hex("F0") + ByteArray(it) { 0x01 } + hex("F7") }
        messages.forEach { assertMessages(decoder.feed(UsbMidiPacketCodec.encodeSysEx(it)), it) }
    }

    @Test
    fun decodesAcrossReadsSplitMidPacket() {
        assertMessages(decoder.feed(encoded.copyOfRange(0, 5)))
        assertMessages(decoder.feed(encoded.copyOfRange(5, encoded.size)), message)
    }

    @Test
    fun decodesTwoMessagesInOneRead() {
        val off = Gt1bSysEx.editorMode(false)
        assertMessages(decoder.feed(encoded + UsbMidiPacketCodec.encodeSysEx(off)), message, off)
    }

    @Test
    fun ignoresProgramChangeAndPadding() {
        assertMessages(decoder.feed(hex("0C C0 05 00") + encoded + hex("00 00 00 00")), message)
    }

    @Test
    fun respectsLengthArgument() {
        val buffer = encoded + ByteArray(44) { 0x04 }
        assertMessages(decoder.feed(buffer, 20), message)
        assertMessages(decoder.feed(encoded), message)
    }

    @Test
    fun newStartDropsUnfinishedMessage() {
        assertMessages(decoder.feed(encoded.copyOfRange(0, 8) + encoded), message)
    }

    @Test
    fun dropsMessageWithoutStart() {
        assertMessages(decoder.feed(encoded.copyOfRange(4, encoded.size)))
    }
}
