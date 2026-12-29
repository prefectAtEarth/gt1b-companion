package io.github.prefectatearth.midiconnection.gt1b

import io.github.prefectatearth.midiconnection.gt1b.protocol.Gt1bAddresses.PATCH_NUMBER
import io.github.prefectatearth.midiconnection.gt1b.protocol.Gt1bAddresses.TEMP_PATCH_NAME
import io.github.prefectatearth.midiconnection.gt1b.protocol.Gt1bSysEx
import io.github.prefectatearth.midiconnection.gt1b.protocol.PatchNumber
import io.github.prefectatearth.midiconnection.gt1b.protocol.Preset
import io.github.prefectatearth.midiconnection.gt1b.protocol.hex
import io.github.prefectatearth.midiconnection.usb.MidiTransport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private class FakeMidiTransport : MidiTransport {
    override val incoming = MutableSharedFlow<ByteArray>()
    val sent = mutableListOf<ByteArray>()
    var failSends = false

    override suspend fun send(sysEx: ByteArray) {
        if (failSends) throw IOException("device gone")
        sent += sysEx
    }

    override fun close() = Unit

    suspend fun reply(bytes: ByteArray) = incoming.emit(bytes)
}

@OptIn(ExperimentalCoroutinesApi::class)
class Gt1bSessionTest {
    private val transport = FakeMidiTransport()
    private val requestName = Gt1bSysEx.rq1(TEMP_PATCH_NAME, 16)

    private fun TestScope.startSession(): Gt1bSession =
        Gt1bSession(transport, backgroundScope).also {
            it.start()
            runCurrent()
        }

    private suspend fun TestScope.replyNumber(index: Int) {
        transport.reply(Gt1bSysEx.dt1(PATCH_NUMBER, byteArrayOf((index / 128).toByte(), (index % 128).toByte())))
        runCurrent()
    }

    private suspend fun TestScope.replyName(
        name: String,
        size: Int = 16,
    ) {
        transport.reply(Gt1bSysEx.dt1(TEMP_PATCH_NAME, name.padEnd(16).toByteArray().copyOf(size)))
        runCurrent()
    }

    private fun ready(
        index: Int,
        name: String,
    ) = SessionState.Ready(Preset(PatchNumber(index), name))

    @Test
    fun startSendsEditorModeThenRequests() =
        runTest {
            val session = startSession()
            val expected = listOf(Gt1bSysEx.editorMode(true), Gt1bSysEx.rq1(PATCH_NUMBER, 2), requestName)
            assertEquals(expected.map { it.toList() }, transport.sent.map { it.toList() })
            assertEquals(SessionState.Reading, session.state.value)
        }

    @Test
    fun readyAfterNumberAndName() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            assertEquals(ready(6, "Funky Slap"), session.state.value)
            assertEquals("U07", (session.state.value as SessionState.Ready).preset.number.label)
        }

    @Test
    fun nameBeforeNumberAlsoWorks() =
        runTest {
            val session = startSession()
            replyName("Funky Slap")
            replyNumber(6)
            assertEquals(ready(6, "Funky Slap"), session.state.value)
        }

    @Test
    fun staysReadingWithOnlyNumber() =
        runTest {
            val session = startSession()
            replyNumber(6)
            assertEquals(SessionState.Reading, session.state.value)
        }

    @Test
    fun patchChangeUpdatesNumberAndRequestsName() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            transport.sent.clear()

            replyNumber(7)
            assertEquals(ready(7, "Funky Slap"), session.state.value)
            assertEquals(listOf(requestName.toList()), transport.sent.map { it.toList() })

            replyName("Octave Fuzz")
            assertEquals(ready(7, "Octave Fuzz"), session.state.value)
        }

    @Test
    fun acceptsLongTempPatchDump() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap", size = 64)
            assertEquals(ready(6, "Funky Slap"), session.state.value)
        }

    @Test
    fun ignoresGarbageAndOtherAddresses() =
        runTest {
            val session = startSession()
            transport.reply(hex("F0 7E 7F 06 02 F7"))
            transport.reply(Gt1bSysEx.dt1(0x60000100, ByteArray(16)))
            transport.reply(Gt1bSysEx.dt1(PATCH_NUMBER, ByteArray(1)))
            transport.reply(Gt1bSysEx.dt1(TEMP_PATCH_NAME, ByteArray(4)))
            runCurrent()
            assertEquals(SessionState.Reading, session.state.value)
        }

    @Test
    fun timesOutWithoutReply() =
        runTest {
            val session = startSession()
            advanceTimeBy(2.seconds + 1.milliseconds)
            assertEquals(SessionState.Failed("timeout"), session.state.value)
        }

    @Test
    fun noTimeoutOnceReady() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            advanceTimeBy(5.seconds)
            assertEquals(ready(6, "Funky Slap"), session.state.value)
        }

    @Test
    fun failsWhenInitialSendFails() =
        runTest {
            transport.failSends = true
            val session = startSession()
            assertEquals(SessionState.Failed("device gone"), session.state.value)
        }

    @Test
    fun failsWhenNameRequestFails() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            transport.failSends = true
            replyNumber(7)
            assertEquals(SessionState.Failed("device gone"), session.state.value)
        }

    @Test
    fun patchChangeAfterFailureRequestsName() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            transport.failSends = true
            replyNumber(7)
            transport.failSends = false
            transport.sent.clear()

            replyNumber(8)
            assertEquals(ready(8, "Funky Slap"), session.state.value)
            assertEquals(listOf(requestName.toList()), transport.sent.map { it.toList() })
        }

    @Test
    fun missingNameAfterPatchChangeIsRequestedAgainThenFails() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            transport.sent.clear()

            replyNumber(7)
            advanceTimeBy(2.seconds + 1.milliseconds)
            assertEquals(List(2) { requestName.toList() }, transport.sent.map { it.toList() })
            assertEquals(ready(7, "Funky Slap"), session.state.value)

            advanceTimeBy(2.seconds)
            assertEquals(SessionState.Failed("timeout"), session.state.value)
        }

    @Test
    fun everyPatchChangeRestartsTheNameTimeout() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            replyNumber(7)
            advanceTimeBy(3.seconds)
            replyNumber(8)
            advanceTimeBy(3.seconds)
            assertEquals(ready(8, "Funky Slap"), session.state.value)

            replyName("Octave Fuzz")
            advanceTimeBy(10.seconds)
            assertEquals(ready(8, "Octave Fuzz"), session.state.value)
        }

    @Test
    fun stopCancelsPendingNameRequest() =
        runTest {
            val session = startSession()
            replyNumber(6)
            replyName("Funky Slap")
            replyNumber(7)
            session.stop()
            advanceTimeBy(10.seconds)
            assertEquals(Gt1bSysEx.editorMode(false).toList(), transport.sent.last().toList())
            assertEquals(ready(7, "Funky Slap"), session.state.value)
        }

    @Test
    fun stopSendsEditorModeOff() =
        runTest {
            val session = startSession()
            session.stop()
            assertEquals(Gt1bSysEx.editorMode(false).toList(), transport.sent.last().toList())

            replyNumber(6)
            replyName("Funky Slap")
            advanceTimeBy(5.seconds)
            assertEquals(SessionState.Reading, session.state.value)
        }

    @Test
    fun stopSwallowsSendFailure() =
        runTest {
            val session = startSession()
            transport.failSends = true
            session.stop()
        }
}
