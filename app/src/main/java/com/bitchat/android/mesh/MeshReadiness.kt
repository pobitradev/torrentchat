package com.bitchat.android.mesh

/**
 * Why mesh discovery cannot run right now, in the order a user can act
 * on them. The Nearby screen renders exactly one of these as its empty
 * state (with the matching fix action) instead of claiming "Nobody
 * nearby yet" while the transport is down.
 */
enum class MeshBlocker {
    /** The user's own Bluetooth discovery toggle (Profile) is off. */
    DISCOVERY_DISABLED,

    /** One or more runtime permissions from [BlePermissionRequirements] are missing. */
    PERMISSION_MISSING,

    /** Bluetooth is switched off on the device. */
    BLUETOOTH_OFF,

    /**
     * Location services are off. Only a blocker where
     * [BlePermissionRequirements.locationServicesRequired] is true
     * (pre-Android 12); on Android 12+ discovery does not need it.
     */
    LOCATION_OFF
}

/**
 * The evaluated readiness of the BLE mesh transport for discovery.
 * [blocker] is null when discovery can run.
 */
data class MeshReadiness(
    val blocker: MeshBlocker?,
    val missingPermissions: List<String> = emptyList()
) {
    val isReady: Boolean get() = blocker == null

    companion object {
        val READY = MeshReadiness(blocker = null)
    }
}

/**
 * Pure mapping from environment facts to a [MeshReadiness]. Kept free
 * of Android calls so the priority order is unit-testable: the user's
 * own toggle first (nothing else matters while it is off), then
 * permissions (without them the adapter state cannot even be trusted),
 * then Bluetooth power, then Location services where required.
 */
object MeshReadinessEvaluator {

    fun evaluate(
        discoveryEnabled: Boolean,
        missingPermissions: List<String>,
        bluetoothEnabled: Boolean,
        locationEnabled: Boolean,
        locationRequired: Boolean
    ): MeshReadiness = when {
        !discoveryEnabled ->
            MeshReadiness(MeshBlocker.DISCOVERY_DISABLED, missingPermissions)
        missingPermissions.isNotEmpty() ->
            MeshReadiness(MeshBlocker.PERMISSION_MISSING, missingPermissions)
        !bluetoothEnabled ->
            MeshReadiness(MeshBlocker.BLUETOOTH_OFF, missingPermissions)
        locationRequired && !locationEnabled ->
            MeshReadiness(MeshBlocker.LOCATION_OFF, missingPermissions)
        else ->
            MeshReadiness(blocker = null, missingPermissions = missingPermissions)
    }
}
