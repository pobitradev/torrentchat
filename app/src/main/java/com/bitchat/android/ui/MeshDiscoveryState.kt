package com.bitchat.android.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bitchat.android.mesh.BlePermissionRequirements
import com.bitchat.android.mesh.BluetoothPermissionManager
import com.bitchat.android.mesh.MeshReadiness
import com.bitchat.android.mesh.MeshReadinessEvaluator

/**
 * In-context discovery state for the Nearby room.
 *
 * Why this exists: mesh startup used to be reachable only by completing
 * the onboarding gauntlet, while the app shell renders regardless — so a
 * user who stalled anywhere in onboarding (or revoked a permission, or
 * keeps Location off) got a normal-looking app whose transport had
 * never started, and the Nearby room lied about it with "Nobody nearby
 * yet". This holder evaluates the real environment on the surface where
 * discovery is used, exposes the blocker, and offers the matching fix
 * (request the permission here, turn Bluetooth on, open Location
 * settings, re-enable the discovery toggle). When the state becomes
 * ready, ChatScreen starts the transport from here — onboarding
 * completion is no longer a precondition for discovery.
 */
class MeshDiscoveryState internal constructor(
    val readiness: MeshReadiness,
    /** Bumped on every re-evaluation so effects can re-run on resume. */
    val refreshCount: Int,
    private val onRequestPermissions: () -> Unit,
    private val onRequestEnableBluetooth: () -> Unit,
    private val onOpenLocationSettings: () -> Unit,
    private val onEnableDiscovery: () -> Unit
) {
    fun requestPermissions() = onRequestPermissions()
    fun requestEnableBluetooth() = onRequestEnableBluetooth()
    fun openLocationSettings() = onOpenLocationSettings()
    fun enableDiscovery() = onEnableDiscovery()
}

@Composable
fun rememberMeshDiscoveryState(): MeshDiscoveryState {
    val activityContext = androidx.compose.ui.platform.LocalContext.current
    val appContext = activityContext.applicationContext

    var refreshCount by remember { mutableIntStateOf(0) }
    var readiness by remember {
        mutableStateOf(evaluateMeshReadiness(appContext))
    }
    val recompute: () -> Unit = remember {
        {
            readiness = evaluateMeshReadiness(appContext)
            refreshCount += 1
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { recompute() }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { recompute() }

    // Re-evaluate whenever the surface returns to the foreground (the
    // user may have changed a system setting while we were paused).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) recompute()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Bluetooth power changes arrive as a system broadcast; react at once
    // instead of waiting for the next resume.
    DisposableEffect(appContext) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                recompute()
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { appContext.unregisterReceiver(receiver) }
    }

    return remember(readiness, refreshCount) {
        MeshDiscoveryState(
            readiness = readiness,
            refreshCount = refreshCount,
            onRequestPermissions = {
                val missing = BluetoothPermissionManager(appContext)
                    .missingBluetoothPermissions()
                if (missing.isNotEmpty()) {
                    permissionLauncher.launch(missing.toTypedArray())
                } else {
                    recompute()
                }
            },
            onRequestEnableBluetooth = {
                @Suppress("DEPRECATION")
                enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            },
            onOpenLocationSettings = {
                activityContext.startActivity(
                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                )
            },
            onEnableDiscovery = {
                try {
                    com.bitchat.android.ui.debug.DebugSettingsManager.getInstance()
                        .setBleEnabled(true)
                } catch (_: Exception) { }
                recompute()
            }
        )
    }
}

/**
 * The Nearby room's empty state for a blocked transport: the plain
 * reason discovery cannot run, plus the one action that fixes it.
 * Rendered instead of "Nobody nearby yet" whenever
 * [MeshReadiness.blocker] is non-null.
 */
@Composable
fun MeshBlockerEmptyState(state: MeshDiscoveryState) {
    val blocker = state.readiness.blocker ?: return
    val title = when (blocker) {
        com.bitchat.android.mesh.MeshBlocker.PERMISSION_MISSING ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_permission_title
        com.bitchat.android.mesh.MeshBlocker.BLUETOOTH_OFF ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_bluetooth_title
        com.bitchat.android.mesh.MeshBlocker.LOCATION_OFF ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_location_title
        com.bitchat.android.mesh.MeshBlocker.DISCOVERY_DISABLED ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_discovery_title
    }
    val body = when (blocker) {
        com.bitchat.android.mesh.MeshBlocker.PERMISSION_MISSING ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_permission_body
        com.bitchat.android.mesh.MeshBlocker.BLUETOOTH_OFF ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_bluetooth_body
        com.bitchat.android.mesh.MeshBlocker.LOCATION_OFF ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_location_body
        com.bitchat.android.mesh.MeshBlocker.DISCOVERY_DISABLED ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_discovery_body
    }
    val actionLabel = when (blocker) {
        com.bitchat.android.mesh.MeshBlocker.PERMISSION_MISSING ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_permission_action
        com.bitchat.android.mesh.MeshBlocker.BLUETOOTH_OFF ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_bluetooth_action
        com.bitchat.android.mesh.MeshBlocker.LOCATION_OFF ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_location_action
        com.bitchat.android.mesh.MeshBlocker.DISCOVERY_DISABLED ->
            com.bitchat.android.R.string.bitseed_nearby_blocked_discovery_action
    }
    BitSeedEmptyState(
        title = androidx.compose.ui.res.stringResource(title),
        body = androidx.compose.ui.res.stringResource(body),
        actionLabel = androidx.compose.ui.res.stringResource(actionLabel),
        onAction = {
            when (blocker) {
                com.bitchat.android.mesh.MeshBlocker.PERMISSION_MISSING ->
                    state.requestPermissions()
                com.bitchat.android.mesh.MeshBlocker.BLUETOOTH_OFF ->
                    state.requestEnableBluetooth()
                com.bitchat.android.mesh.MeshBlocker.LOCATION_OFF ->
                    state.openLocationSettings()
                com.bitchat.android.mesh.MeshBlocker.DISCOVERY_DISABLED ->
                    state.enableDiscovery()
            }
        }
    )
}

/** Reads the live environment and maps it through [MeshReadinessEvaluator]. */
internal fun evaluateMeshReadiness(appContext: Context): MeshReadiness {
    val discoveryEnabled = try {
        com.bitchat.android.ui.debug.DebugPreferenceManager.getBleEnabled(true)
    } catch (_: Exception) {
        true
    }
    val missing = try {
        BluetoothPermissionManager(appContext).missingBluetoothPermissions()
    } catch (_: Exception) {
        emptyList()
    }
    val bluetoothEnabled = try {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter?.isEnabled == true
    } catch (_: Exception) {
        false
    }
    val locationEnabled = try {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        when {
            lm == null -> false
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> lm.isLocationEnabled
            else -> lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    } catch (_: Exception) {
        false
    }
    return MeshReadinessEvaluator.evaluate(
        discoveryEnabled = discoveryEnabled,
        missingPermissions = missing,
        bluetoothEnabled = bluetoothEnabled,
        locationEnabled = locationEnabled,
        locationRequired = BlePermissionRequirements
            .locationServicesRequired(Build.VERSION.SDK_INT)
    )
}
