package io.github.prefectatearth.midiconnection.usb

import kotlinx.coroutines.flow.Flow

/** Exchanges complete SysEx messages with a device. Framing is up to the implementation. */
interface MidiTransport {
    val incoming: Flow<ByteArray>

    /** Sends one complete SysEx message. Throws [java.io.IOException] if the device does not take it. */
    suspend fun send(sysEx: ByteArray)

    fun close()
}
