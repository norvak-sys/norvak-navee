package com.ferrumindustries.navee.ble

import android.Manifest
import com.ferrumindustries.navee.model.DiscoveredDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BleLogicTest {

    @Test
    fun android12NeedsBluetoothScanAndConnect() {
        val required = BlePermissions.required(31)
        assertEquals(
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT),
            required,
        )
        assertEquals(
            listOf(Manifest.permission.ACCESS_FINE_LOCATION),
            BlePermissions.required(30),
        )
    }

    @Test
    fun missingPermissionsListsOnlyDeniedOnes() {
        val granted = setOf(Manifest.permission.BLUETOOTH_SCAN)
        val missing = BlePermissions.missing(33) { it in granted }
        assertEquals(listOf(Manifest.permission.BLUETOOTH_CONNECT), missing)
    }

    @Test
    fun allGrantedMeansNoRequest() {
        assertTrue(BlePermissions.missing(33) { true }.isEmpty())
        assertFalse(BlePermissions.missing(33) { false }.isEmpty())
    }

    @Test
    fun naveeNamesAreCaseInsensitive() {
        assertTrue(BleScanner.isNaveeName("NAVEE XT5"))
        assertTrue(BleScanner.isNaveeName("navee-1234"))
        assertTrue(BleScanner.isNaveeName("NaveePro XT5"))
        assertFalse(BleScanner.isNaveeName("Other"))
        assertFalse(BleScanner.isNaveeName(null))
    }

    @Test
    fun naveeDevicesComeFirstThenBySignal() {
        val devices = listOf(
            DiscoveredDevice("A", "1", -80, false),
            DiscoveredDevice("NAVEE 2", "2", -70, true),
            DiscoveredDevice("B", "3", -50, false),
            DiscoveredDevice("NAVEE 1", "4", -60, true),
        )
        val sorted = BleScanner.sorted(devices)
        assertEquals(listOf("4", "2", "3", "1"), sorted.map { it.address })
    }
}
