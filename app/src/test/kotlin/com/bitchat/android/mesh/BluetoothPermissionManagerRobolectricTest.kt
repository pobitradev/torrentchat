package com.bitchat.android.mesh

import android.Manifest
import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * End-to-end check of the BLE permission gate against a shadowed
 * permission store. The Android 12+ case is the field regression: all
 * Bluetooth permissions granted, location denied entirely — discovery
 * must be allowed (the manifest declares BLUETOOTH_SCAN
 * neverForLocation), where the old gate demanded COARSE + FINE too.
 */
@RunWith(RobolectricTestRunner::class)
class BluetoothPermissionManagerRobolectricTest {

    private lateinit var application: Application
    private lateinit var manager: BluetoothPermissionManager

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        manager = BluetoothPermissionManager(application)
    }

    @Test
    @Config(sdk = [33])
    fun `android 13 bluetooth permissions alone open the gate`() {
        shadowOf(application).grantPermissions(
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
        )
        shadowOf(application).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        assertTrue(manager.hasBluetoothPermissions())
        assertTrue(manager.missingBluetoothPermissions().isEmpty())
    }

    @Test
    @Config(sdk = [33])
    fun `android 13 missing scan permission closes the gate and is reported`() {
        shadowOf(application).grantPermissions(
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT
        )
        shadowOf(application).denyPermissions(Manifest.permission.BLUETOOTH_SCAN)

        assertFalse(manager.hasBluetoothPermissions())
        assertEquals(
            listOf(Manifest.permission.BLUETOOTH_SCAN),
            manager.missingBluetoothPermissions()
        )
    }

    @Test
    @Config(sdk = [29])
    fun `android 10 fine location opens the gate without coarse`() {
        // BLUETOOTH / BLUETOOTH_ADMIN are install-time permissions, granted
        // on any real install; grant them explicitly so the shadow matches.
        shadowOf(application).grantPermissions(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

        assertTrue(manager.hasBluetoothPermissions())
    }

    @Test
    @Config(sdk = [29])
    fun `android 10 missing fine location closes the gate`() {
        shadowOf(application).grantPermissions(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN
        )
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        assertFalse(manager.hasBluetoothPermissions())
        assertEquals(
            listOf(Manifest.permission.ACCESS_FINE_LOCATION),
            manager.missingBluetoothPermissions()
        )
    }
}
