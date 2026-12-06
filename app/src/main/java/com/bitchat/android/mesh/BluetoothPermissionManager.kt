package com.bitchat.android.mesh

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat

/**
 * Handles all Bluetooth permission checking logic.
 *
 * The required set lives in [BlePermissionRequirements] so this gate,
 * the onboarding permission flow, and the in-context Nearby permission
 * request can never disagree about what the transport needs.
 */
class BluetoothPermissionManager(private val context: Context) {

    /**
     * Check if all required Bluetooth permissions are granted
     */
    fun hasBluetoothPermissions(): Boolean {
        return BlePermissionRequirements.runtimePermissions(android.os.Build.VERSION.SDK_INT)
            .all {
                ActivityCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
    }

    /** The required permissions that are not currently granted. */
    fun missingBluetoothPermissions(): List<String> {
        return BlePermissionRequirements.runtimePermissions(android.os.Build.VERSION.SDK_INT)
            .filter {
                ActivityCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
    }
}
