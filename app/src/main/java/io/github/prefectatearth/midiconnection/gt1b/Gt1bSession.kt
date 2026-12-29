package io.github.prefectatearth.midiconnection.gt1b

import io.github.prefectatearth.midiconnection.gt1b.protocol.Dt1
import io.github.prefectatearth.midiconnection.gt1b.protocol.Gt1bAddresses
import io.github.prefectatearth.midiconnection.gt1b.protocol.Gt1bSysEx
import io.github.prefectatearth.midiconnection.gt1b.protocol.PatchName
import io.github.prefectatearth.midiconnection.gt1b.protocol.PatchNumber
import io.github.prefectatearth.midiconnection.gt1b.protocol.Preset
import io.github.prefectatearth.midiconnection.usb.MidiTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed interface SessionState {
    data object Reading : SessionState

    data class Ready(
        val preset: Preset,
    ) : SessionState

    data class Failed(
        val reason: String,
    ) : SessionState
}

private const val NAME_REQUEST_ATTEMPTS = 2

/**
 * Reads the current preset and follows preset changes made on the board.
 *
 * [scope] must not run coroutines in parallel; the session's state is not synchronized.
 */
class Gt1bSession(
    private val transport: MidiTransport,
    private val scope: CoroutineScope,
    private val readTimeout: Duration = 2.seconds,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Reading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private var number: PatchNumber? = null
    private var name: String? = null
    private var job: Job? = null
    private var nameRequestJob: Job? = null

    fun start() {
        job =
            scope.launch {
                // Subscribe before sending, so that no reply is missed.
                launch(start = CoroutineStart.UNDISPATCHED) {
                    transport.incoming.collect { message -> Gt1bSysEx.parseDt1(message)?.let { onDt1(it) } }
                }
                launch {
                    delay(readTimeout)
                    if (_state.value == SessionState.Reading) _state.value = SessionState.Failed("timeout")
                }
                sendOrFail(
                    Gt1bSysEx.editorMode(true),
                    Gt1bSysEx.rq1(Gt1bAddresses.PATCH_NUMBER, Gt1bAddresses.PATCH_NUMBER_SIZE),
                    requestName(),
                )
            }
    }

    suspend fun stop() {
        job?.cancelAndJoin()
        job = null
        nameRequestJob?.cancelAndJoin()
        nameRequestJob = null
        try {
            transport.send(Gt1bSysEx.editorMode(false))
        } catch (_: IOException) {
            // The board may already be unplugged.
        }
    }

    private fun onDt1(message: Dt1) {
        when (message.address) {
            Gt1bAddresses.PATCH_NUMBER -> {
                if (message.data.size < Gt1bAddresses.PATCH_NUMBER_SIZE) return
                number = PatchNumber.fromData(message.data)
                val nameMayBeStale = _state.value != SessionState.Reading
                publishIfComplete()
                if (nameMayBeStale) refreshName()
            }

            Gt1bAddresses.TEMP_PATCH_NAME -> {
                if (message.data.size < Gt1bAddresses.PATCH_NAME_LENGTH) return
                nameRequestJob?.cancel()
                name = PatchName.decode(message.data)
                publishIfComplete()
            }
        }
    }

    /** Until the reply arrives the previous name stays visible, so a missing reply must end in a failure. */
    private fun refreshName() {
        nameRequestJob?.cancel()
        nameRequestJob =
            scope.launch {
                repeat(NAME_REQUEST_ATTEMPTS) {
                    if (!sendOrFail(requestName())) return@launch
                    delay(readTimeout)
                }
                _state.value = SessionState.Failed("timeout")
            }
    }

    private fun publishIfComplete() {
        _state.value = SessionState.Ready(Preset(number ?: return, name ?: return))
    }

    private fun requestName() = Gt1bSysEx.rq1(Gt1bAddresses.TEMP_PATCH_NAME, Gt1bAddresses.PATCH_NAME_LENGTH)

    private suspend fun sendOrFail(vararg messages: ByteArray): Boolean =
        try {
            messages.forEach { transport.send(it) }
            true
        } catch (e: IOException) {
            _state.value = SessionState.Failed(e.message ?: "send failed")
            false
        }
}
