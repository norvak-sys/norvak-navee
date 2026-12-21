package com.ferrumindustries.navee.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import java.util.UUID

class BleFailure(message: String) : Exception(message)

/**
 * One connection, one operation at a time.
 *
 * The only value this class ever writes to the scooter is a frame handed in by
 * [com.ferrumindustries.navee.ble.DiagnosisEngine]. That frame comes from the
 * Rust allowlist. The notification descriptor is enabled once; that is BLE
 * configuration, not a vehicle command.
 */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class GattLink(
    private val context: Context,
    private val device: BluetoothDevice,
) {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("0000d0ff-3c17-d293-8e48-14fe2e4da212")
        val WRITE_UUID: UUID = UUID.fromString("0000b002-0000-1000-8000-00805f9b34fb")
        val NOTIFY_UUID: UUID = UUID.fromString("0000b003-0000-1000-8000-00805f9b34fb")
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val DISCOVER_TIMEOUT_MS = 10_000L
        private const val CCCD_TIMEOUT_MS = 5_000L
        private const val MTU_TIMEOUT_MS = 5_000L
        private const val WRITE_TIMEOUT_MS = 5_000L
        private const val REQUESTED_MTU = 185
    }

    val notifications = Channel<ByteArray>(Channel.UNLIMITED)

    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null

    // Written on the main thread, completed on a binder thread.
    @Volatile
    private var connectResult: CompletableDeferred<Unit>? = null
    @Volatile
    private var servicesResult: CompletableDeferred<Int>? = null
    @Volatile
    private var writeResult: CompletableDeferred<Int>? = null
    @Volatile
    private var mtuResult: CompletableDeferred<Int>? = null
    @Volatile
    private var cccdResult: CompletableDeferred<Int>? = null
    @Volatile
    private var closed = false

    /** True when the scooter dropped the link, not when we closed it. */
    @Volatile
    var peerClosed = false
        private set

    fun isConnected(): Boolean = !closed && !peerClosed && gatt != null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    connectResult?.complete(Unit)
                } else {
                    failAll(BleFailure("Verbindung abgelehnt (Status $status)."))
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (!closed) peerClosed = true
                failAll(BleFailure("Verbindung getrennt (Status $status)."))
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            servicesResult?.complete(status)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            writeResult?.complete(status)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            cccdResult?.complete(status)
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            mtuResult?.complete(status)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            deliver(characteristic.uuid, value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            val value = characteristic.value ?: return
            deliver(characteristic.uuid, value)
        }
    }

    private fun deliver(uuid: UUID, value: ByteArray) {
        if (uuid == NOTIFY_UUID && !closed) {
            notifications.trySend(value.copyOf())
        }
    }

    suspend fun connect() {
        if (closed) throw BleFailure("Verbindung ist bereits geschlossen.")
        if (gatt != null) throw BleFailure("Es besteht bereits eine Verbindung.")
        val ready = CompletableDeferred<Unit>()
        connectResult = ready
        val created = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (created == null) {
            connectResult = null
            throw BleFailure("Verbindungsaufbau nicht moeglich.")
        }
        gatt = created
        try {
            withTimeout(CONNECT_TIMEOUT_MS) { ready.await() }
        } catch (e: TimeoutCancellationException) {
            close()
            throw BleFailure("Zeitueberschreitung beim Verbinden.")
        } catch (e: BleFailure) {
            close()
            throw e
        }
    }

    /** MTU is an optimisation. A failure is ignored; the assembler joins splits. */
    suspend fun requestMtu() {
        val g = gatt ?: return
        val ready = CompletableDeferred<Int>()
        mtuResult = ready
        if (!g.requestMtu(REQUESTED_MTU)) {
            mtuResult = null
            return
        }
        try {
            withTimeout(MTU_TIMEOUT_MS) { ready.await() }
        } catch (_: TimeoutCancellationException) {
            mtuResult = null
        }
    }

    suspend fun discover() {
        val g = gatt ?: throw BleFailure("Nicht verbunden.")
        val ready = CompletableDeferred<Int>()
        servicesResult = ready
        if (!g.discoverServices()) {
            servicesResult = null
            throw BleFailure("Dienstsuche konnte nicht gestartet werden.")
        }
        val status = await(ready, DISCOVER_TIMEOUT_MS, "Dienstsuche")
        if (status != BluetoothGatt.GATT_SUCCESS) {
            throw BleFailure("Dienstsuche fehlgeschlagen (Status $status).")
        }
        // Abort on a device that does not expose the NAVEE service. This is the
        // second gate after the name check, and it never guesses.
        val service = g.getService(SERVICE_UUID)
            ?: throw BleFailure("NAVEE-Dienst d0ff nicht gefunden.")
        val chars = service.characteristics
        writeCharacteristic = chars.firstOrNull { it.uuid == WRITE_UUID }
            ?: throw BleFailure("Schreibmerkmal b002 nicht gefunden.")
        notifyCharacteristic = chars.firstOrNull { it.uuid == NOTIFY_UUID }
            ?: throw BleFailure("Melde-Merkmal b003 nicht gefunden.")
    }

    suspend fun enableNotifications() {
        val g = gatt ?: throw BleFailure("Nicht verbunden.")
        val characteristic = notifyCharacteristic
            ?: throw BleFailure("Melde-Merkmal fehlt.")
        if (!g.setCharacteristicNotification(characteristic, true)) {
            throw BleFailure("Benachrichtigungen konnten nicht aktiviert werden.")
        }
        val descriptor = characteristic.getDescriptor(CCCD_UUID)
            ?: throw BleFailure("Benachrichtigungs-Deskriptor fehlt.")
        val ready = CompletableDeferred<Int>()
        cccdResult = ready
        // API 33 returns a BluetoothStatusCodes value; older APIs return Boolean.
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(descriptor)
        }
        if (!started) {
            cccdResult = null
            throw BleFailure("Benachrichtigungen konnten nicht eingeschaltet werden.")
        }
        val status = await(ready, CCCD_TIMEOUT_MS, "Benachrichtigungen")
        if (status != BluetoothGatt.GATT_SUCCESS) {
            throw BleFailure("Benachrichtigungen abgelehnt (Status $status).")
        }
    }

    /** Sends one frame. The caller must have built it through the Rust allowlist. */
    suspend fun write(frame: ByteArray): Boolean {
        if (!isConnected()) return false
        val g = gatt ?: return false
        val characteristic = writeCharacteristic ?: return false
        val ready = CompletableDeferred<Int>()
        writeResult = ready
        // API 33 returns a BluetoothStatusCodes value; older APIs return Boolean.
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(
                characteristic,
                frame,
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
            ) == BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            characteristic.value = frame
            g.writeCharacteristic(characteristic)
        }
        if (!started) {
            writeResult = null
            return false
        }
        return try {
            withTimeout(WRITE_TIMEOUT_MS) { ready.await() } == BluetoothGatt.GATT_SUCCESS
        } catch (_: TimeoutCancellationException) {
            // The GATT queue is in an unknown state. Close instead of risking a
            // late callback that would complete the next write.
            writeResult = null
            close()
            false
        }
    }

    fun close() {
        if (closed) return
        closed = true
        failAll(BleFailure("Verbindung geschlossen."))
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        writeCharacteristic = null
        notifyCharacteristic = null
        notifications.close()
    }

    private suspend fun await(ready: CompletableDeferred<Int>, timeoutMs: Long, what: String): Int =
        try {
            withTimeout(timeoutMs) { ready.await() }
        } catch (_: TimeoutCancellationException) {
            throw BleFailure("Zeitueberschreitung: $what.")
        }

    private fun failAll(error: BleFailure) {
        connectResult?.completeExceptionally(error)
        servicesResult?.completeExceptionally(error)
        writeResult?.completeExceptionally(error)
        mtuResult?.completeExceptionally(error)
        cccdResult?.completeExceptionally(error)
        notifications.close()
    }
}
