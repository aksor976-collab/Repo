package com.usbtools.app.usb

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
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class UsbConnectionState {
    data object Disconnected : UsbConnectionState()
    data class PermissionRequired(val device: UsbDevice) : UsbConnectionState()
    data class Connected(
        val device: UsbDevice,
        val scsiInfo: ScsiDeviceInfo,
        val blockDevice: ScsiBlockDevice
    ) : UsbConnectionState()
    data class Error(val message: String) : UsbConnectionState()
}

/**
 * Manages USB OTG Mass Storage discovery, permissions, attachment/detachment events,
 * and lifecycle of the active ScsiBlockDevice.
 */
class UsbDeviceManager(private val context: Context) {

    companion object {
        const val ACTION_USB_PERMISSION = "com.usbtools.app.USB_PERMISSION"
    }

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    private val _connectionState = MutableStateFlow<UsbConnectionState>(UsbConnectionState.Disconnected)
    val connectionState: StateFlow<UsbConnectionState> = _connectionState.asStateFlow()

    private var activeConnection: UsbDeviceConnection? = null
    private var activeInterface: UsbInterface? = null

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val device = getUsbDeviceExtra(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted && device != null) {
                        openDevice(device)
                    } else {
                        _connectionState.value = UsbConnectionState.Error("USB izni reddedildi.")
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    scanForDevices()
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    eject()
                }
            }
        }
    }

    fun register() {
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(usbReceiver, filter)
        }
        scanForDevices()
    }

    fun unregister() {
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: IllegalArgumentException) {
        }
        eject()
    }

    fun scanForDevices() {
        val massStorageDevice = usbManager.deviceList.values.firstOrNull { isMassStorage(it) }
        if (massStorageDevice == null) {
            _connectionState.value = UsbConnectionState.Disconnected
            return
        }
        if (usbManager.hasPermission(massStorageDevice)) {
            openDevice(massStorageDevice)
        } else {
            _connectionState.value = UsbConnectionState.PermissionRequired(massStorageDevice)
            requestPermission(massStorageDevice)
        }
    }

    fun requestPermission(device: UsbDevice) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION), flags)
        usbManager.requestPermission(device, pi)
    }

    private fun openDevice(device: UsbDevice) {
        eject()
        try {
            val usbInterface = findMassStorageInterface(device)
                ?: throw IllegalStateException("Mass Storage arayüzü bulunamadı.")

            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            for (i in 0 until usbInterface.endpointCount) {
                val ep = usbInterface.getEndpoint(i)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep
                    else outEp = ep
                }
            }
            if (inEp == null || outEp == null) {
                throw IllegalStateException("Bulk IN/OUT endpoint bulunamadı.")
            }

            val conn = usbManager.openDevice(device)
                ?: throw IllegalStateException("USB cihazı açılamadı.")

            if (!conn.claimInterface(usbInterface, true)) {
                conn.close()
                throw IllegalStateException("USB arayüzü kilitlenemedi.")
            }

            activeConnection = conn
            activeInterface = usbInterface

            val scsi = ScsiBlockDevice(conn, inEp, outEp)
            val info = scsi.init()
            _connectionState.value = UsbConnectionState.Connected(device, info, scsi)
        } catch (e: Exception) {
            eject()
            _connectionState.value = UsbConnectionState.Error(e.message ?: "USB bağlantı hatası")
        }
    }

    fun eject() {
        try {
            activeInterface?.let { activeConnection?.releaseInterface(it) }
            activeConnection?.close()
        } catch (_: Exception) {
        }
        activeInterface = null
        activeConnection = null
        _connectionState.value = UsbConnectionState.Disconnected
    }

    private fun isMassStorage(device: UsbDevice): Boolean = findMassStorageInterface(device) != null

    private fun findMassStorageInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE) {
                return iface
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun getUsbDeviceExtra(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }
}
