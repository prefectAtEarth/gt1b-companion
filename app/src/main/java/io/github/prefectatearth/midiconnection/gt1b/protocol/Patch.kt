package io.github.prefectatearth.midiconnection.gt1b.protocol

private const val PATCHES_PER_BANK = 99

/** Position of a patch on the board: 99 user patches followed by 99 preset patches. */
@JvmInline
value class PatchNumber(
    val index: Int,
) {
    val label: String
        get() =
            when (index) {
                in 0 until PATCHES_PER_BANK -> label("U", index + 1)
                in PATCHES_PER_BANK until 2 * PATCHES_PER_BANK -> label("P", index - PATCHES_PER_BANK + 1)
                else -> "#$index"
            }

    private fun label(
        bank: String,
        number: Int,
    ) = bank + number.toString().padStart(2, '0') // not String.format, which uses locale-specific digits

    companion object {
        /** Decodes the 2 data bytes (7 bits each, high byte first) of a patch number message. */
        fun fromData(data: ByteArray): PatchNumber = PatchNumber(data[0] * 128 + data[1])
    }
}

object PatchName {
    private val PRINTABLE = 0x20..0x7E

    fun decode(data: ByteArray): String =
        data
            .take(Gt1bAddresses.PATCH_NAME_LENGTH)
            .map { if (it in PRINTABLE) it.toInt().toChar() else ' ' }
            .joinToString("")
            .trimEnd()
}

data class Preset(
    val number: PatchNumber,
    val name: String,
)
