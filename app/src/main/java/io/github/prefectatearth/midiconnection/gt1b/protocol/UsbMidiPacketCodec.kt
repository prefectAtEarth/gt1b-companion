package io.github.prefectatearth.midiconnection.gt1b.protocol

import java.io.ByteArrayOutputStream

private const val PACKET_SIZE = 4
private const val MIDI_BYTES_PER_PACKET = 3

// USB-MIDI 1.0 code index numbers for SysEx. CIN_SYSEX_END_1 + n ends a message with n + 1 bytes.
private const val CIN_SYSEX_CONTINUE = 0x4
private const val CIN_SYSEX_END_1 = 0x5
private const val CIN_SYSEX_END_3 = 0x7

private const val SYSEX_START = 0xF0.toByte()
private const val SYSEX_END = 0xF7.toByte()

object UsbMidiPacketCodec {
    /** Splits one complete SysEx message into 4-byte USB-MIDI event packets on cable 0. */
    fun encodeSysEx(message: ByteArray): ByteArray {
        val packetCount = (message.size + MIDI_BYTES_PER_PACKET - 1) / MIDI_BYTES_PER_PACKET
        val packets = ByteArray(packetCount * PACKET_SIZE)
        for (i in 0 until packetCount) {
            val from = i * MIDI_BYTES_PER_PACKET
            val to = minOf(from + MIDI_BYTES_PER_PACKET, message.size)
            val isLast = i == packetCount - 1
            val cin = if (isLast) CIN_SYSEX_END_1 + (to - from - 1) else CIN_SYSEX_CONTINUE
            packets[i * PACKET_SIZE] = cin.toByte()
            message.copyInto(packets, destinationOffset = i * PACKET_SIZE + 1, startIndex = from, endIndex = to)
        }
        return packets
    }
}

/** Reassembles SysEx messages from bulk reads. Packets and messages may span several reads. */
class UsbMidiSysExDecoder {
    private val packet = ByteArray(PACKET_SIZE)
    private var packetFill = 0
    private val message = ByteArrayOutputStream()

    /** Consumes the first [length] bytes and returns the SysEx messages completed by them. */
    fun feed(
        bytes: ByteArray,
        length: Int = bytes.size,
    ): List<ByteArray> {
        val completed = mutableListOf<ByteArray>()
        for (i in 0 until length) {
            packet[packetFill++] = bytes[i]
            if (packetFill == PACKET_SIZE) {
                packetFill = 0
                handlePacket()?.let(completed::add)
            }
        }
        return completed
    }

    private fun handlePacket(): ByteArray? {
        val cin = packet[0].toInt() and 0x0F
        val byteCount =
            when (cin) {
                CIN_SYSEX_CONTINUE -> MIDI_BYTES_PER_PACKET
                in CIN_SYSEX_END_1..CIN_SYSEX_END_3 -> cin - CIN_SYSEX_END_1 + 1
                else -> return null
            }
        for (i in 1..byteCount) {
            if (packet[i] == SYSEX_START) message.reset()
            message.write(packet[i].toInt())
        }
        if (cin == CIN_SYSEX_CONTINUE) return null

        val result = message.toByteArray()
        message.reset()
        return result.takeIf { it.first() == SYSEX_START && it.last() == SYSEX_END }
    }
}
