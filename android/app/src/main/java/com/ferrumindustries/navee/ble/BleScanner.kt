package com.ferrumindustries.navee.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import com.ferrumindustries.navee.model.DiscoveredDevice

/**
 * Foreground-only BLE scan. It never connects, never restarts and stops when
 * the caller stops it or when the 12 s window in the ViewModel ends.
 */
class BleScanner(private val context: Context) {

    private val manager: BluetoothManager? =
        context.getSystemService(BluetoothManager::class.java)

    @Volatile
    private var callback: ScanCallback? = null

    private val adapter: BluetoothAdapter?
        get() = manager?.adapter

    fun supported(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            adapter != null

    fun enabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun start(
        onUpdate: (List<DiscoveredDevice>) -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        if (callback != null) return true
        val adapter = adapter ?: run {
            onError("Dieses Geraet hat keinen Bluetooth-Adapter.")
            return false
        }
        if (!adapter.isEnabled) {
            onError("Bluetooth ist aus. Bitte einschalten.")
            return false
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            onError("Bluetooth-Suche ist nicht verfuegbar.")
            return false
        }
        val found = LinkedHashMap<String, DiscoveredDevice>()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = result.scanRecord?.deviceName ?: device.name ?: return
                if (name.isBlank()) return
                val address = device.address ?: return
                found[address] = DiscoveredDevice(
                    name = name,
                    address = address,
                    rssi = result.rssi,
                    isNavee = isNaveeName(name),
                )
                onUpdate(sorted(found.values))
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                // Not used; the scan runs in the default callback mode.
            }

            override fun onScanFailed(errorCode: Int) {
                stop()
                onError("Bluetooth-Suche fehlgeschlagen (Code $errorCode).")
            }
        }
        callback = cb
        return try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(emptyList(), settings, cb)
            true
        } catch (e: SecurityException) {
            callback = null
            onError("Bluetooth-Berechtigung fehlt.")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val cb = callback ?: return
        callback = null
        runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
    }

    @SuppressLint("MissingPermission")
    fun remoteDevice(address: String): BluetoothDevice? =
        runCatching { adapter?.getRemoteDevice(address) }.getOrNull()

    companion object {
        private const val PREFIX = "NAVEE"

        fun isNaveeName(name: String?): Boolean =
            name?.trim()?.uppercase()?.startsWith(PREFIX) == true

        fun sorted(devices: Collection<DiscoveredDevice>): List<DiscoveredDevice> =
            devices.sortedWith(
                compareByDescending<DiscoveredDevice> { it.isNavee }
                    .thenByDescending { it.rssi },
            )
    }
}
