package io.github.prefectatearth.midiconnection

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.android.ActivityKey
import io.github.prefectatearth.midiconnection.ui.theme.AppContent
import timber.log.Timber

@ContributesIntoMap(AppScope::class, binding<Activity>())
@ActivityKey
class MainActivity : ComponentActivity() {

    private lateinit var usbManager: UsbManager
    private var usbConnection: UsbDeviceConnection? = null
    private var midiOutEndpoint: UsbEndpoint? = null
    private var midiInEndpoint: UsbEndpoint? = null
    private var midiInterface: UsbInterface? = null

    companion object {
        private const val ACTION_USB_PERMISSION = "io.github.prefectatearth.midiconnection.USB_PERMISSION"
        private const val ROLAND_VENDOR_ID = 0x0582 // 1410 in decimal
    }

    // 1. BroadcastReceiver to handle the user's response to the permission dialog
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    synchronized(this) {
                        val device: UsbDevice? =
                            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)

                        if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                            device?.let { setupDeviceConnection(it) }
                        } else {
                            Timber.e("USB permission denied by user.")
                        }
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    Timber.i("GT-1B disconnected.")
                    closeConnection()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        usbManager = getSystemService(USB_SERVICE) as UsbManager

        // Register the receiver for permission results and disconnects
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        registerReceiver(usbReceiver, filter, RECEIVER_NOT_EXPORTED)

        // Check if the pedal was already plugged in when the app launched
        findAndConnectGt1b()

        setContent { AppContent() }
    }

    // Handle the case where the app is already open and the user plugs in the USB cable
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            findAndConnectGt1b()
        }
    }

    // 2. Scan for Roland/Boss devices and request permission
    private fun findAndConnectGt1b() {
        val deviceList = usbManager.deviceList
        val gt1bDevice = deviceList.values.firstOrNull { it.vendorId == ROLAND_VENDOR_ID }

        if (gt1bDevice == null) {
            Timber.w("No Roland/Boss device found.")
            return
        }

        if (usbManager.hasPermission(gt1bDevice)) {
            setupDeviceConnection(gt1bDevice)
        } else {
            val permissionIntent = PendingIntent.getBroadcast(
                this,
                0,
                Intent(ACTION_USB_PERMISSION),
                PendingIntent.FLAG_IMMUTABLE
            )
            usbManager.requestPermission(gt1bDevice, permissionIntent)
        }
    }

    // 3. Locate the MIDI interface and Bulk Endpoints
    private fun setupDeviceConnection(device: UsbDevice) {
        // Boss devices expose multiple interfaces (Audio, MIDI, etc.).
        // Because the GT-1B uses a vendor-specific class (0xFF), we inspect all interfaces for Bulk endpoints.
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            var outEp: UsbEndpoint? = null
            var inEp: UsbEndpoint? = null

            for (j in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(j)
                if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (endpoint.direction == UsbConstants.USB_DIR_OUT) {
                        outEp = endpoint
                    } else if (endpoint.direction == UsbConstants.USB_DIR_IN) {
                        inEp = endpoint
                    }
                }
            }

            // If we found both IN and OUT bulk endpoints on this interface, it is our MIDI data channel
            if (outEp != null && inEp != null) {
                val connection = usbManager.openDevice(device)
                if (connection != null && connection.claimInterface(usbInterface, true)) {
                    this.usbConnection = connection
                    this.midiInterface = usbInterface
                    this.midiOutEndpoint = outEp
                    this.midiInEndpoint = inEp
                    Timber.i("Connected to GT-1B on Interface $i!")
                    return
                }
            }
        }
        Timber.e("Could not find valid MIDI bulk endpoints on the device.")
    }

    private fun closeConnection() {
        midiInterface?.let { usbConnection?.releaseInterface(it) }
        usbConnection?.close()
        usbConnection = null
        midiInterface = null
        midiOutEndpoint = null
        midiInEndpoint = null
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(usbReceiver)
        closeConnection()
    }
}
