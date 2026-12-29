package io.github.prefectatearth.midiconnection.gt1b.protocol

object RolandChecksum {
    /** Roland checksum over the address and data (or size) bytes of a SysEx message. */
    fun of(bytes: ByteArray): Byte = ((128 - bytes.sum() % 128) and 0x7F).toByte()
}
