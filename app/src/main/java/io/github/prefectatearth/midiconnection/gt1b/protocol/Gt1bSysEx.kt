package io.github.prefectatearth.midiconnection.gt1b.protocol

/** A Roland "data set" message: [data] stored at [address]. */
class Dt1(
    val address: Int,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is Dt1 && address == other.address && data.contentEquals(other.data)

    override fun hashCode(): Int = 31 * address + data.contentHashCode()

    override fun toString(): String = "Dt1(address=0x${address.toUInt().toString(16)}, data=${data.contentToString()})"
}

/** Builds and parses Roland SysEx messages for the GT-1B. */
object Gt1bSysEx {
    private const val SYSEX_END = 0xF7.toByte()
    private const val COMMAND_RQ1: Byte = 0x11
    private const val COMMAND_DT1: Byte = 0x12
    private const val ADDRESS_LENGTH = 4

    // SysEx start, Roland, device ID, model ID
    private val HEADER = byteArrayOf(0xF0.toByte(), 0x41, 0x00, 0x00, 0x00, 0x00, 0x3E)
    private val DT1_HEADER = HEADER + COMMAND_DT1

    /** Requests [size] bytes starting at [address]. */
    fun rq1(
        address: Int,
        size: Int,
    ): ByteArray = message(COMMAND_RQ1, addressBytes(address) + sizeBytes(size))

    /** Sets [data] at [address]. */
    fun dt1(
        address: Int,
        data: ByteArray,
    ): ByteArray = message(COMMAND_DT1, addressBytes(address) + data)

    /** While editor mode is on, the board reports changes such as patch switches on its own. */
    fun editorMode(on: Boolean): ByteArray = dt1(Gt1bAddresses.EDITOR_MODE, byteArrayOf(if (on) 1 else 0))

    /** Returns null for anything that is not a valid GT-1B DT1 message. */
    fun parseDt1(message: ByteArray): Dt1? {
        val minLength = DT1_HEADER.size + ADDRESS_LENGTH + 1 + 2 // one data byte, checksum, end
        if (message.size < minLength || message.last() != SYSEX_END) return null
        if (!message.copyOf(DT1_HEADER.size).contentEquals(DT1_HEADER)) return null

        val body = message.copyOfRange(DT1_HEADER.size, message.size - 2)
        if (message[message.size - 2] != RolandChecksum.of(body)) return null

        val address = body.take(ADDRESS_LENGTH).fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
        return Dt1(address, body.copyOfRange(ADDRESS_LENGTH, body.size))
    }

    private fun message(
        command: Byte,
        body: ByteArray,
    ): ByteArray = HEADER + command + body + RolandChecksum.of(body) + SYSEX_END

    private fun addressBytes(address: Int) = bigEndian(address, bitsPerByte = 8)

    private fun sizeBytes(size: Int) = bigEndian(size, bitsPerByte = 7)

    private fun bigEndian(
        value: Int,
        bitsPerByte: Int,
    ): ByteArray {
        val mask = (1 shl bitsPerByte) - 1
        return ByteArray(4) { i -> ((value ushr (bitsPerByte * (3 - i))) and mask).toByte() }
    }
}
