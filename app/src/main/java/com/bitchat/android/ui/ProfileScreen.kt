package com.bitchat.android.ui

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitchat.android.R
import com.bitchat.android.identity.HandleClaim
import com.bitchat.android.identity.HandleClaimManager
import com.bitchat.android.identity.HandleRules
import com.bitchat.android.identity.SecureIdentityStateManager
import com.bitchat.android.ui.debug.DebugPreferenceManager

/**
 * BitsMsg Profile preferences. Kept apart from the engine's own stores: this
 * file is the only place the Private Mode flag lives.
 */
private const val PROFILE_PREFS = "bitseed_profile"
private const val KEY_PRIVATE_MODE = "private_mode"

internal fun isPrivateModeEnabled(context: Context): Boolean =
    context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_PRIVATE_MODE, false)

internal fun setPrivateModeEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_PRIVATE_MODE, enabled)
        .apply()
}

/**
 * The Profile screen: Keet's pattern, BitsMsg's face. Big avatar with
 * initials, the display name, the @handle underneath, then plain-language
 * cards — a one-line network status from real mesh state, Private Mode
 * (screenshot/app-switcher protection), and Bluetooth discovery wired to the
 * real BLE transport switch — and the doorway rows to My code, Settings and
 * Nearby places. Every row lands on an existing flow; nothing here is a
 * second implementation of anything.
 *
 * The automatic "@anon####" identity is never shown as the user's face: until
 * a name is chosen, the screen asks for one instead.
 */
@Composable
fun ProfileScreen(
    viewModel: ChatViewModel,
    onShowAppInfo: () -> Unit,
    onShowVerification: () -> Unit,
    onOpenLocationChannels: () -> Unit,
    onOpenNearby: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val nickname by viewModel.nickname.collectAsStateWithLifecycle()
    val connectedPeers by viewModel.connectedPeers.collectAsStateWithLifecycle()
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()

    // The account identity: the @handle claim bound to this device's keys.
    // Null manager when identity storage is unavailable — the screen then
    // simply behaves as unclaimed instead of failing.
    val handleClaimManager = remember {
        try {
            HandleClaimManager(SecureIdentityStateManager(context))
        } catch (_: Exception) {
            null
        }
    }
    var handleClaim by remember {
        mutableStateOf(handleClaimManager?.currentClaim())
    }
    val myFingerprint = remember(handleClaim) {
        handleClaimManager?.myFingerprint()
    }

    val isAnonDefault = nickname.startsWith("anon", ignoreCase = true)
    var editingName by remember(isAnonDefault) {
        mutableStateOf(if (isAnonDefault) "" else nickname)
    }
    var privateMode by remember { mutableStateOf(isPrivateModeEnabled(context)) }
    var bleEnabled by remember {
        mutableStateOf(
            try { DebugPreferenceManager.getBleEnabled(true) } catch (_: Exception) { true }
        )
    }

    val peerCount = connectedPeers.count { it != viewModel.myPeerID }
    // The same plain status language as the Chats home: Online, or the
    // whole story in one line when offline.
    val statusOnline = isConnected || peerCount > 0
    val statusTitle = if (statusOnline) {
        stringResource(R.string.bitseed_status_online)
    } else {
        stringResource(R.string.bitseed_status_offline)
    }
    val statusBody = if (statusOnline) {
        stringResource(R.string.bitseed_via_mesh)
    } else {
        stringResource(R.string.bitseed_nearby_card_body)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Identity block: avatar, name, @handle — the Keet profile shape.
        // v0.5: the avatar grows and gains the soft brand ring, the name steps
        // up to headline size, and the live network status becomes a pill
        // under the handle — readable at a glance, before any card.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(102.dp)
                    .background(colorScheme.primary.copy(alpha = 0.13f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .background(colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isAnonDefault) {
                        RingsGlyph(color = Color.White, modifier = Modifier.size(44.dp))
                    } else {
                        Text(
                            text = nickname.trim().firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isAnonDefault) {
                    stringResource(R.string.bitseed_profile_set_name)
                } else {
                    nickname
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onBackground
            )
            // Under the name: the claimed @handle (the real account name,
            // signed to this device's key) — never a nickname dressed up
            // with an "@". Unclaimed, the line says so plainly, and a
            // claimed handle carries the short verification fingerprint.
            Spacer(modifier = Modifier.height(3.dp))
            val claimSnapshot = handleClaim
            if (claimSnapshot != null) {
                Text(
                    text = "@${claimSnapshot.handle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.primary
                )
                if (myFingerprint != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(
                            R.string.bitseed_profile_fingerprint,
                            myFingerprint.take(16)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.bitseed_profile_no_handle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }

        // Name card: the same nickname editor the header always carried, now
        // at home on the Profile screen.
        ProfileCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = stringResource(R.string.bitseed_profile_your_name),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                NicknameEditor(
                    value = editingName,
                    onValueChange = { newValue ->
                        editingName = newValue
                        viewModel.setNickname(newValue)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (isAnonDefault) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.bitseed_profile_name_unset_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // The handle card: claim the account @handle, or see the one this
        // device already holds. The display name above is what people see
        // nearby; the handle is the account — signed to the identity key.
        if (handleClaimManager != null) {
            HandleClaimCard(
                claimManager = handleClaimManager,
                claim = handleClaim,
                onClaimChanged = { handleClaim = it }
            )
        }

        // The status card, Keet's shape: a green accent bar, the plain
        // status word on top, the lane (or the room's promise, offline) in
        // small type under it, and a chevron — the card is also the door
        // into the Nearby room, so status and room stay one thing.
        ProfileCard(onClick = onOpenNearby) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(38.dp)
                        .background(colorScheme.primary, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colorScheme.onSurfaceVariant
                )
            }
        }

        // Private Mode: FLAG_SECURE on this window — screenshots blocked,
        // content hidden in the app switcher. Applied immediately and
        // re-applied by MainActivity on launch while the flag is on.
        // Keet's toggle shape: icon + title + switch in the card, the
        // one-line explanation UNDER the card.
        ProfileToggleBlock(
            icon = Icons.Filled.VisibilityOff,
            title = stringResource(R.string.bitseed_profile_private_mode),
            body = stringResource(R.string.bitseed_profile_private_mode_body),
            checked = privateMode,
            onCheckedChange = { enabled ->
                privateMode = enabled
                setPrivateModeEnabled(context, enabled)
                (context as? Activity)?.window?.let { window ->
                    if (enabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        )

        // Bluetooth discovery: the real BLE transport switch — the same
        // preference + live transport call the debug sheet has always used,
        // in plain language on the Profile screen.
        ProfileToggleBlock(
            icon = Icons.Filled.Bluetooth,
            title = stringResource(R.string.bitseed_profile_bt_discovery),
            body = stringResource(R.string.bitseed_profile_bt_discovery_body),
            checked = bleEnabled,
            onCheckedChange = { enabled ->
                bleEnabled = enabled
                try { DebugPreferenceManager.setBleEnabled(enabled) } catch (_: Exception) { }
                try {
                    com.bitchat.android.service.MeshServiceHolder.meshService
                        ?.setBleTransportEnabled(enabled)
                } catch (_: Exception) { }
            }
        )

        // Doorways: every existing function stays one tap away.
        ProfileCard {
            Column {
                ProfileLinkRow(
                    title = stringResource(R.string.bitseed_profile_my_code),
                    onClick = onShowVerification
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QrCode,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colorScheme.primary
                    )
                }
                HorizontalDivider(
                    color = colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                ProfileLinkRow(
                    title = stringResource(R.string.bitseed_settings),
                    onClick = onShowAppInfo
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colorScheme.primary
                    )
                }
                HorizontalDivider(
                    color = colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                ProfileLinkRow(
                    title = stringResource(R.string.bitseed_profile_places),
                    onClick = onOpenLocationChannels
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_spec_globe),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/**
 * The @handle card. Unclaimed, it is a small claim form: a filled field in
 * the same treatment as the welcome screen's, live rule feedback in plain
 * words, Keet-style variant ideas (digits appended directly), and the
 * brand pill button. Claimed, it shows the handle, what binds it, and the
 * way back ("use a different handle" releases the local claim).
 */
@Composable
private fun HandleClaimCard(
    claimManager: HandleClaimManager,
    claim: HandleClaim?,
    onClaimChanged: (HandleClaim?) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var input by remember { mutableStateOf("") }
    var notReady by remember { mutableStateOf(false) }

    val normalized = HandleRules.normalize(input)
    val inputError = if (input.isBlank()) null else HandleRules.errorFor(normalized)
    val suggestions = if (input.isBlank() || claim != null) {
        emptyList()
    } else {
        HandleRules.suggestVariants(normalized, taken = emptySet(), count = 3)
    }
    val canClaim = claim == null && input.isNotBlank() && inputError == null

    fun attemptClaim() {
        when (val result = claimManager.claim(input)) {
            is HandleClaimManager.ClaimResult.Success -> {
                notReady = false
                input = ""
                onClaimChanged(result.claim)
            }
            is HandleClaimManager.ClaimResult.Invalid -> {
                // The live rule feedback under the field already says why.
                notReady = false
            }
            HandleClaimManager.ClaimResult.IdentityNotReady -> notReady = true
        }
    }

    ProfileCard {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = stringResource(R.string.bitseed_profile_handle_title),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (claim != null) {
                Text(
                    text = "@${claim.handle}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.bitseed_profile_handle_bound),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.bitseed_profile_handle_change),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.primary,
                    modifier = Modifier.clickable {
                        claimManager.clearClaim()
                        onClaimChanged(null)
                    }
                )
            } else {
                TextField(
                    value = input,
                    onValueChange = {
                        input = it
                        notReady = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.bitseed_profile_handle_hint)) },
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colorScheme.surfaceVariant,
                        unfocusedContainerColor = colorScheme.surfaceVariant,
                        disabledContainerColor = colorScheme.surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedLabelColor = colorScheme.primary,
                        unfocusedLabelColor = colorScheme.onSurfaceVariant,
                        cursorColor = colorScheme.primary
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (canClaim) attemptClaim() }
                    )
                )
                val errorText = when {
                    notReady -> stringResource(R.string.bitseed_handle_error_not_ready)
                    inputError == HandleRules.Error.TOO_SHORT ->
                        stringResource(R.string.bitseed_handle_error_short)
                    inputError == HandleRules.Error.TOO_LONG ->
                        stringResource(R.string.bitseed_handle_error_long)
                    inputError == HandleRules.Error.INVALID_CHARACTERS ->
                        stringResource(R.string.bitseed_handle_error_chars)
                    inputError == HandleRules.Error.NO_LETTER ->
                        stringResource(R.string.bitseed_handle_error_no_letter)
                    inputError == HandleRules.Error.NO_NUMBER ->
                        stringResource(R.string.bitseed_handle_error_no_number)
                    else -> null
                }
                if (errorText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.error
                    )
                }
                if (suggestions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.bitseed_profile_handle_ideas),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        suggestions.forEach { suggestion ->
                            Text(
                                text = "@$suggestion",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.primary,
                                modifier = Modifier.clickable { input = suggestion }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { attemptClaim() },
                    enabled = canClaim,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = Color(0xFF0E2A1A),
                        disabledContainerColor = colorScheme.surfaceVariant,
                        disabledContentColor = colorScheme.onSurfaceVariant
                    )
                ) {
                    Text(
                        text = stringResource(R.string.bitseed_profile_handle_claim),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

/** A free-standing v3 card, the same family as the chats-home cards. */
@Composable
private fun ProfileCard(
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    // v0.5: hairline border instead of shadow, matching the home card family.
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        color = colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant),
        content = content
    )
}

/**
 * Keet's toggle block: the card itself carries only icon, title and the
 * switch; the one-line explanation sits UNDER the card in quiet type, so
 * the card stays a single scannable line.
 */
@Composable
private fun ProfileToggleBlock(
    icon: ImageVector,
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column {
        ProfileCard {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colorScheme.primary
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
        )
    }
}

@Composable
private fun ProfileLinkRow(
    title: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colorScheme.onSurfaceVariant
        )
    }
}
