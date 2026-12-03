package com.bitchat.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitchat.android.R
import com.bitchat.android.ui.theme.BitchatFontFamily
import com.bitchat.android.ui.theme.LocalBitchatPalette
import com.bitchat.android.ui.theme.colorForPeer

/**
 * Two-mode presence — the Chats home's transparency model.
 *
 * For every contact the user sees one of three states: OFFLINE, MESH or
 * INTERNET. The dot is deliberately dumb — green while the contact is
 * reachable on either mode, grey while on neither. The MODE lives in one
 * badge on the avatar's corner (a globe for Internet, a Bluetooth rune for
 * Mesh) and in the row's plain-words status: "via Internet", "via Mesh",
 * "Offline".
 *
 * One badge only, for the most stable active mode: a contact reachable over
 * the internet shows the globe even when the mesh also reaches them; the
 * mesh badge appears only for mesh-only contacts.
 *
 * Torrent is NOT a presence mode. The torrent lane is a sub-route of the
 * Internet mode: a contact the swarm can reach is simply online via
 * Internet. Which sub-route a given message actually took (surfaced as a
 * per-message route label like "Internet · Torrent") is a chat-screen
 * concern, not a chats-list presence state — the seam for it is the
 * resolver below, which is where sub-route reachability would fold in.
 */
internal enum class PeerPresence {
    OFFLINE,
    MESH,
    INTERNET;

    val isOnline: Boolean get() = this != OFFLINE
}

/**
 * The UI-level seam between today's data and the presence model.
 *
 * What the conversation store knows today is a single transport plus a live
 * mesh-connection flag, so the resolver maps that pair onto one mode:
 * connected Nostr conversations read as Internet, connected mesh
 * conversations as Mesh, anything not connected as offline. When richer
 * reachability lands (Nostr presence, torrent-swarm reachability), it
 * folds in here — internet reachability first, since Internet owns the
 * badge — and no composable changes. Callers that already hold a resolved
 * [PeerPresence] (tests, future sources) pass it as an override instead.
 */
internal fun ConversationSummary.peerPresence(): PeerPresence = when {
    !isConnected -> PeerPresence.OFFLINE
    transport == DirectMessageTransport.NOSTR -> PeerPresence.INTERNET
    else -> PeerPresence.MESH
}

/** Mode colours, from the theme's semantic slots: brand green for Internet
 *  (the primary), blue for Mesh (the secondary). */
@Composable
internal fun presenceModeColor(presence: PeerPresence): Color {
    val colorScheme = MaterialTheme.colorScheme
    return when (presence) {
        PeerPresence.INTERNET -> colorScheme.primary
        PeerPresence.MESH -> colorScheme.secondary
        PeerPresence.OFFLINE -> colorScheme.onSurfaceVariant
    }
}

@Composable
internal fun PresenceModeIcon(
    presence: PeerPresence,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(
            when (presence) {
                // The globe for the internet mode, the Bluetooth rune for
                // the mesh mode. Offline has no mode icon.
                PeerPresence.INTERNET -> R.drawable.ic_spec_globe
                else -> R.drawable.ic_spec_bluetooth
            }
        ),
        contentDescription = null,
        tint = tint,
        modifier = modifier
    )
}

/**
 * The online light: a filled dot on a surface ring, so it reads on any
 * avatar colour. Green while online (either mode), grey while offline —
 * the dot never carries the mode; the badge does.
 */
@Composable
internal fun PresenceDot(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    dotSize: Dp = 10.dp
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.size(dotSize + 4.dp),
        shape = CircleShape,
        color = colorScheme.surface
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .background(
                        if (isOnline) colorScheme.primary
                        else colorScheme.onSurfaceVariant,
                        CircleShape
                    )
            )
        }
    }
}

/**
 * The single mode badge for an avatar's corner: the globe while the contact
 * is internet-reachable, the Bluetooth rune while they are mesh-only,
 * nothing while offline.
 */
@Composable
internal fun PresenceModeBadge(
    presence: PeerPresence,
    modifier: Modifier = Modifier
) {
    if (!presence.isOnline) return
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.size(18.dp),
        shape = CircleShape,
        color = colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            PresenceModeIcon(
                presence = presence,
                tint = presenceModeColor(presence),
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

/**
 * The row's status line: the dot and the mode in plain words — "via
 * Internet", "via Mesh", "Offline" — kept muted; the badge on the avatar
 * carries the mode's colour.
 */
@Composable
internal fun PresenceStatusStrip(
    presence: PeerPresence,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PresenceDot(isOnline = presence.isOnline, dotSize = 6.dp)
        Text(
            text = stringResource(
                when (presence) {
                    PeerPresence.INTERNET -> R.string.bitseed_via_internet
                    PeerPresence.MESH -> R.string.bitseed_via_mesh
                    PeerPresence.OFFLINE -> R.string.bitseed_presence_offline
                }
            ),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = BitchatFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            color = colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The presence line for a conversation header, in the same words as the
 * chats list: "Online · via Internet", "Online · via Mesh", or simply
 * "Offline". The header's avatar carries the dot and the mode badge; this
 * is the same fact in plain words under the name.
 */
@Composable
internal fun PresenceStatusText(presence: PeerPresence): String = when (presence) {
    PeerPresence.OFFLINE -> stringResource(R.string.bitseed_presence_offline)
    PeerPresence.MESH -> stringResource(R.string.bitseed_status_online) +
        " · " + stringResource(R.string.bitseed_via_mesh)
    PeerPresence.INTERNET -> stringResource(R.string.bitseed_status_online) +
        " · " + stringResource(R.string.bitseed_via_internet)
}

/**
 * The "Online now" circles row at the top of the Chats home, Messenger-style:
 * every currently reachable contact as a round avatar with the green online
 * dot on its edge and its single mode badge on the corner, first name below.
 * Only online contacts appear here; offline ones live in the list below.
 */
@Composable
internal fun OnlineNowRow(
    conversations: List<ConversationSummary>,
    viewModel: ChatViewModel,
    onOpenConversation: (ConversationSummary) -> Unit,
    modifier: Modifier = Modifier,
    presenceFor: (ConversationSummary) -> PeerPresence = { it.peerPresence() }
) {
    if (conversations.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalBitchatPalette.current
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.bitseed_online_now),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = BitchatFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = conversations,
                key = { conversation -> "online-now:${conversation.conversationID}" }
            ) { conversation ->
                val presence = presenceFor(conversation)
                val peerIdentity = conversation.nostrPubkey
                    ?.let(viewModel::peerIdentityForNostrPubkey)
                    ?: viewModel.peerIdentityForMeshPeer(conversation.conversationID)
                val (baseName, _) = splitSuffix(conversation.displayName)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(60.dp)
                        .clickable { onOpenConversation(conversation) }
                ) {
                    Box {
                        PeerAvatar(
                            name = baseName,
                            color = colorForPeer(peerIdentity, palette),
                            size = 56.dp
                        )
                        PresenceDot(
                            isOnline = true,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                        PresenceModeBadge(
                            presence = presence,
                            modifier = Modifier.align(Alignment.BottomStart)
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = baseName.trim().substringBefore(' '),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = BitchatFontFamily,
                            fontSize = 12.sp
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
