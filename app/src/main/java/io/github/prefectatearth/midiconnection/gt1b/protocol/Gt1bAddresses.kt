package io.github.prefectatearth.midiconnection.gt1b.protocol

/** GT-1B memory addresses: the 4 raw SysEx address bytes as a big-endian Int. */
object Gt1bAddresses {
    const val PATCH_NUMBER = 0x00010000
    const val PATCH_NUMBER_SIZE = 2
    const val TEMP_PATCH_NAME = 0x60000000
    const val PATCH_NAME_LENGTH = 16
    const val EDITOR_MODE = 0x7F000001
}
