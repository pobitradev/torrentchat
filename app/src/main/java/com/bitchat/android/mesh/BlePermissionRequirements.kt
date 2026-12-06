package com.bitchat.android.mesh

import android.Manifest
import android.os.Build

/**
 * The single source of truth for which runtime permissions the BLE mesh
 * transport needs, by platform version.
 *
 * Android 12 (API 31) introduced the dedicated Bluetooth permissions
 * (BLUETOOTH_SCAN / BLUETOOTH_ADVERTISE / BLUETOOTH_CONNECT). Because the
 * manifest declares BLUETOOTH_SCAN with the `neverForLocation` flag —
 * BitsMsg never derives physical location from BLE scan results — no
 * location permission is required for discovery on API 31+.
 *
 * Before API 31, BLE scan results are gated by the platform on
 * ACCESS_FINE_LOCATION (and Location services being on); the legacy
 * BLUETOOTH / BLUETOOTH_ADMIN permissions are install-time permissions
 * but are listed here so grant checks stay uniform.
 *
 * History: the BLE layer previously demanded ACCESS_COARSE_LOCATION
 * *and* ACCESS_FINE_LOCATION on every API level, on top of the
 * Bluetooth permissions. On Android 12+ a user who picked "Approximate
 * location" in the system dialog (coarse granted, fine denied) — or
 * denied location entirely — silently failed this gate, so the mesh
 * never scanned or advertised even though every Bluetooth permission
 * was granted. Keep this list platform-true; do not re-add location
 * permissions for API 31+.
 */
object BlePermissionRequirements {

    /** Runtime permissions the BLE transport needs at [sdkInt]. */
    fun runtimePermissions(sdkInt: Int): List<String> =
        if (sdkInt >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }

    /**
     * Whether BLE scanning at [sdkInt] also requires Location services
     * to be switched on. True before Android 12; on Android 12+ the
     * `neverForLocation` declaration removes the dependency.
     */
    fun locationServicesRequired(sdkInt: Int): Boolean = sdkInt < Build.VERSION_CODES.S
}
