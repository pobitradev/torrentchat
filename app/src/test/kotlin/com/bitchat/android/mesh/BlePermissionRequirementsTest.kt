package com.bitchat.android.mesh

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the platform-true BLE permission contract. Regression target: the
 * transport previously demanded COARSE + FINE location on every API
 * level, so on Android 12+ an "approximate location only" grant (or a
 * location denial) silently disabled all discovery even with every
 * Bluetooth permission granted.
 */
class BlePermissionRequirementsTest {

    @Test
    fun `android 12 and above need only the three bluetooth permissions`() {
        for (sdk in listOf(31, 32, 33, 34, 35)) {
            assertEquals(
                "sdk $sdk",
                listOf(
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                ),
                BlePermissionRequirements.runtimePermissions(sdk)
            )
        }
    }

    @Test
    fun `android 12 and above never require location for ble`() {
        for (sdk in listOf(31, 33, 35)) {
            val permissions = BlePermissionRequirements.runtimePermissions(sdk)
            assertFalse(permissions.contains(Manifest.permission.ACCESS_FINE_LOCATION))
            assertFalse(permissions.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
            assertFalse(BlePermissionRequirements.locationServicesRequired(sdk))
        }
    }

    @Test
    fun `before android 12 fine location gates scan results`() {
        for (sdk in listOf(26, 29, 30)) {
            val permissions = BlePermissionRequirements.runtimePermissions(sdk)
            assertTrue("sdk $sdk", permissions.contains(Manifest.permission.ACCESS_FINE_LOCATION))
            // COARSE alone never unlocks BLE scan results; requiring it as
            // well only added a second way for the gate to fail.
            assertFalse("sdk $sdk", permissions.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
            assertTrue(BlePermissionRequirements.locationServicesRequired(sdk))
        }
    }
}
