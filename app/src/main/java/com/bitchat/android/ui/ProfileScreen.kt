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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitchat.android.R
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
            if (!isAnonDefault) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "@$nickname",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.primary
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
