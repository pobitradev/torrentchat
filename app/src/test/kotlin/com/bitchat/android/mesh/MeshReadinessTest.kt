package com.bitchat.android.mesh

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The permission-state → UI-state mapping the Nearby room renders.
 * Each case is one real device situation; the blocker decides whether
 * the room shows a fix-it state or the honest "Nobody nearby yet".
 */
class MeshReadinessTest {

    private fun evaluate(
        discoveryEnabled: Boolean = true,
        missingPermissions: List<String> = emptyList(),
        bluetoothEnabled: Boolean = true,
        locationEnabled: Boolean = true,
        locationRequired: Boolean = false
    ): MeshReadiness = MeshReadinessEvaluator.evaluate(
        discoveryEnabled = discoveryEnabled,
        missingPermissions = missingPermissions,
        bluetoothEnabled = bluetoothEnabled,
        locationEnabled = locationEnabled,
        locationRequired = locationRequired
    )

    @Test
    fun `everything in place is ready`() {
        val readiness = evaluate()
        assertTrue(readiness.isReady)
        assertNull(readiness.blocker)
    }

    @Test
    fun `android 12 plus with location off is still ready`() {
        // neverForLocation: Location services are irrelevant to BLE
        // discovery on API 31+, so this must NOT block.
        val readiness = evaluate(locationEnabled = false, locationRequired = false)
        assertTrue(readiness.isReady)
    }

    @Test
    fun `missing bluetooth permission blocks with the missing set attached`() {
        val missing = listOf(Manifest.permission.BLUETOOTH_SCAN)
        val readiness = evaluate(missingPermissions = missing)
        assertEquals(MeshBlocker.PERMISSION_MISSING, readiness.blocker)
        assertEquals(missing, readiness.missingPermissions)
    }

    @Test
    fun `bluetooth off blocks`() {
        val readiness = evaluate(bluetoothEnabled = false)
        assertEquals(MeshBlocker.BLUETOOTH_OFF, readiness.blocker)
    }

    @Test
    fun `location off blocks only where the platform requires it`() {
        val readiness = evaluate(locationEnabled = false, locationRequired = true)
        assertEquals(MeshBlocker.LOCATION_OFF, readiness.blocker)
    }

    @Test
    fun `discovery toggle off wins over every other blocker`() {
        // The user switched discovery off themselves; no other reason is
        // actionable until it is back on.
        val readiness = evaluate(
            discoveryEnabled = false,
            missingPermissions = listOf(Manifest.permission.BLUETOOTH_SCAN),
            bluetoothEnabled = false,
            locationEnabled = false,
            locationRequired = true
        )
        assertEquals(MeshBlocker.DISCOVERY_DISABLED, readiness.blocker)
    }

    @Test
    fun `permission missing wins over bluetooth off`() {
        // Without BLUETOOTH_CONNECT the adapter state cannot even be
        // trusted on Android 12+; ask for the permission first.
        val readiness = evaluate(
            missingPermissions = listOf(Manifest.permission.BLUETOOTH_CONNECT),
            bluetoothEnabled = false
        )
        assertEquals(MeshBlocker.PERMISSION_MISSING, readiness.blocker)
    }

    @Test
    fun `bluetooth off wins over location off`() {
        val readiness = evaluate(
            bluetoothEnabled = false,
            locationEnabled = false,
            locationRequired = true
        )
        assertEquals(MeshBlocker.BLUETOOTH_OFF, readiness.blocker)
    }
}
