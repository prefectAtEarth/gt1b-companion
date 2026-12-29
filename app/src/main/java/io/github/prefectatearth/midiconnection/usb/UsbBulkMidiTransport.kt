package io.github.prefectatearth.midiconnection.usb

import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import io.github.prefectatearth.midiconnection.gt1b.protocol.UsbMidiPacketCodec
import io.github.prefectatearth.midiconnection.gt1b.protocol.UsbMidiSysExDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException

private const val READ_TIMEOUT_MS = 100
private const val WRITE_TIMEOUT_MS = 1000
private const val READ_RETRY_DELAY_MS = 10L

/**
 * Talks USB-MIDI over the bulk endpoints of an already claimed interface.
 *
 * The caller owns [connection] and must call [awaitClosed] before closing it, because a read may still be running.
 */
class UsbBulkMidiTransport(
    private val connection: UsbDeviceConnection,
    private val inEndpoint: UsbEndpoint,
    private val outEndpoint: UsbEndpoint,
    scope: CoroutineScope,
) : MidiTransport {
    private val messages = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val incoming: Flow<ByteArray> = messages.asSharedFlow()

    private val reader =
        scope.launch(Dispatchers.IO) {
            val decoder = UsbMidiSysExDecoder()
            val buffer = ByteArray(inEndpoint.maxPacketSize)
            while (isActive) {
                val count = connection.bulkTransfer(inEndpoint, buffer, buffer.size, READ_TIMEOUT_MS)
                if (count > 0) {
                    Timber.d("USB IN  %s", buffer.toHex(count))
                    decoder.feed(buffer, count).forEach { messages.emit(it) }
                } else {
                    // Usually a timeout. After unplugging, reads fail at once, so don't spin until the detach broadcast.
                    delay(READ_RETRY_DELAY_MS)
                }
            }
        }

    override suspend fun send(sysEx: ByteArray) =
        withContext(Dispatchers.IO) {
            val packets = UsbMidiPacketCodec.encodeSysEx(sysEx)
            Timber.d("USB OUT %s", packets.toHex())
            if (connection.bulkTransfer(outEndpoint, packets, packets.size, WRITE_TIMEOUT_MS) < 0) {
                throw IOException("bulk write failed")
            }
        }

    override fun close() = reader.cancel()

    suspend fun awaitClosed() = reader.join()
}
