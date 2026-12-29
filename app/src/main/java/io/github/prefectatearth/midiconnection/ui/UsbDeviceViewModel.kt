package io.github.prefectatearth.midiconnection.ui

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Context.RECEIVER_NOT_EXPORTED
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.github.prefectatearth.midiconnection.ACTION_USB_PERMISSION
import io.github.prefectatearth.midiconnection.BOSS_VENDOR_ID
import io.github.prefectatearth.midiconnection.gt1b.Gt1bSession
import io.github.prefectatearth.midiconnection.gt1b.SessionState
import io.github.prefectatearth.midiconnection.gt1b.protocol.Preset
import io.github.prefectatearth.midiconnection.usb.UsbBulkMidiTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

sealed interface DeviceUiState {
    data object NoDevice : DeviceUiState

    data object PermissionDenied : DeviceUiState

    data object Reading : DeviceUiState

    data class Connected(
        val preset: Preset,
    ) : DeviceUiState

    data class Error(
        val reason: String,
    ) : DeviceUiState
}

@ViewModelKey
@ContributesIntoMap(AppScope::class)
class UsbDeviceViewModel : ViewModel() {
    // Not viewModelScope: that one is cancelled before onCleared(), which still has to say goodbye to the board.
    // Connection and session state are only touched on this single-threaded dispatcher.
    private val usbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    // Keeps a connect from starting while a disconnect is suspended, and the other way round.
    private val connectionMutex = Mutex()
    private var gt1b: Gt1bConnection? = null

    private val _uiState = MutableStateFlow<DeviceUiState>(DeviceUiState.NoDevice)
    val uiState: StateFlow<DeviceUiState> = _uiState.asStateFlow()

    fun onStart(context: Context) {
        val filter =
            IntentFilter().apply {
                addAction(ACTION_USB_PERMISSION)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
        context.registerReceiver(usbReceiver, filter, RECEIVER_NOT_EXPORTED)
        launchUsb { connect(context) }
    }

    fun onStop(context: Context) {
        context.unregisterReceiver(usbReceiver)
        launchUsb { disconnect() }
    }

    /** Handles the board being plugged in while the app is in the foreground. */
    fun onDeviceAttachedIntent(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) launchUsb { connect(context) }
    }

    fun retry(context: Context) {
        launchUsb {
            disconnect()
            connect(context)
        }
    }

    fun requestAccess(context: Context) {
        launchUsb { connect(context) }
    }

    override fun onCleared() {
        launchUsb { disconnect() }.invokeOnCompletion { usbScope.cancel() }
    }

    private fun launchUsb(block: suspend () -> Unit): Job = usbScope.launch { connectionMutex.withLock { block() } }

    private fun connect(
        context: Context,
        askForPermission: Boolean = true,
    ) {
        if (gt1b != null) return

        val usbManager = context.getSystemService(UsbManager::class.java)
        val device = usbManager.deviceList.values.firstOrNull { it.vendorId == BOSS_VENDOR_ID }
        when {
            device == null -> {
                Timber.w("No Roland/Boss device found.")
                _uiState.value = DeviceUiState.NoDevice
            }

            usbManager.hasPermission(device) -> {
                openSession(usbManager, device)
            }

            askForPermission -> {
                _uiState.value = DeviceUiState.Reading
                val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
                usbManager.requestPermission(
                    device,
                    PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE),
                )
            }

            else -> {
                Timber.w("USB permission denied by user.")
                _uiState.value = DeviceUiState.PermissionDenied
            }
        }
    }

    private fun openSession(
        usbManager: UsbManager,
        device: UsbDevice,
    ) {
        val connection = claimMidiInterface(usbManager, device)
        if (connection == null) {
            Timber.e("Could not claim a MIDI interface on the device.")
            _uiState.value = DeviceUiState.Error("no MIDI interface")
            return
        }
        gt1b = connection
        connection.session.start()
        connection.stateJob =
            usbScope.launch {
                connection.session.state.collect { state ->
                    _uiState.value =
                        when (state) {
                            SessionState.Reading -> DeviceUiState.Reading
                            is SessionState.Ready -> DeviceUiState.Connected(state.preset)
                            is SessionState.Failed -> DeviceUiState.Error(state.reason)
                        }
                }
            }
    }

    /**
     * The GT-1B exposes several vendor-specific (0xFF) interfaces. The one with bulk endpoints in both directions
     * carries MIDI.
     */
    private fun claimMidiInterface(
        usbManager: UsbManager,
        device: UsbDevice,
    ): Gt1bConnection? {
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            val inEndpoint = usbInterface.bulkEndpoint(UsbConstants.USB_DIR_IN) ?: continue
            val outEndpoint = usbInterface.bulkEndpoint(UsbConstants.USB_DIR_OUT) ?: continue

            val connection = usbManager.openDevice(device) ?: continue
            if (connection.claimInterface(usbInterface, true)) {
                Timber.i("Connected to GT-1B on interface $i.")
                val transport = UsbBulkMidiTransport(connection, inEndpoint, outEndpoint, usbScope)
                return Gt1bConnection(connection, usbInterface, transport, Gt1bSession(transport, usbScope))
            }
            connection.close()
        }
        return null
    }

    private fun UsbInterface.bulkEndpoint(direction: Int): UsbEndpoint? =
        (0 until endpointCount)
            .map { getEndpoint(it) }
            .firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == direction }

    private suspend fun disconnect() {
        val connection = gt1b ?: return
        gt1b = null
        connection.stateJob?.cancelAndJoin()
        connection.session.stop()
        connection.transport.close()
        connection.transport.awaitClosed()
        connection.usb.releaseInterface(connection.usbInterface)
        connection.usb.close()
    }

    private val usbReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                when (intent.action) {
                    // The immutable PendingIntent carries no result extras, so connect() checks the permission itself.
                    ACTION_USB_PERMISSION -> {
                        launchUsb { connect(context, askForPermission = false) }
                    }

                    UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                        val device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                        if (device?.vendorId != BOSS_VENDOR_ID) return
                        Timber.i("GT-1B disconnected.")
                        launchUsb {
                            disconnect()
                            _uiState.value = DeviceUiState.NoDevice
                        }
                    }
                }
            }
        }

    private class Gt1bConnection(
        val usb: UsbDeviceConnection,
        val usbInterface: UsbInterface,
        val transport: UsbBulkMidiTransport,
        val session: Gt1bSession,
    ) {
        var stateJob: Job? = null
    }
}
