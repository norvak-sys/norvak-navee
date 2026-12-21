package com.ferrumindustries.navee.ble

import android.Manifest

/**
 * Android split Bluetooth permissions in API 31. Older versions need the
 * location permission for a BLE scan. This decision is pure and testable.
 */
object BlePermissions {

    fun required(sdk: Int): List<String> =
        if (sdk >= 31) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun missing(sdk: Int, granted: (String) -> Boolean): List<String> =
        required(sdk).filterNot(granted)

    fun label(permission: String): String = when (permission) {
        Manifest.permission.BLUETOOTH_SCAN -> "Bluetooth-Suche"
        Manifest.permission.BLUETOOTH_CONNECT -> "Bluetooth-Verbindung"
        Manifest.permission.ACCESS_FINE_LOCATION -> "Standort (nur fuer BLE-Suche, Android 11 und aelter)"
        else -> permission
    }
}
