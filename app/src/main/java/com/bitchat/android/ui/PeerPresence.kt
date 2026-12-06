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
import androidx.compose.runtime.remember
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
import com.bitchat.android.contacts.FriendGate
import com.bitchat.android.contacts.FriendRelation
import com.bitchat.android.contacts.PresenceDetail
import com.bitchat.android.contacts.PresenceSharing
import com.bitchat.android.identity.FriendGateProvider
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
enum class PeerPresence {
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

/**
 * What of a peer's presence may actually be shown, after the sharing
 * policy (contacts/PresenceSharing) has had its say: the presence
 * itself, and whether its mode may be named and badged.
 *
 * A masked view keeps the honest part — the green dot still says
 * "reachable" — and drops only the mode: no badge, and the words say
 * "Online", never "via Mesh" / "via Internet". A view at
 * [PresenceDetail.NONE] collapses to plain offline: the dot goes grey
 * and no mode survives anywhere.
 */
internal data class PresenceView(
    val presence: PeerPresence,
    val modeVisible: Boolean
)

/** Apply a [PresenceDetail] allowance to a resolved presence. */
internal fun PeerPresence.viewFor(detail: PresenceDetail): PresenceView = when (detail) {
    PresenceDetail.FULL -> PresenceView(this, modeVisible = isOnline)
    PresenceDetail.ONLINE_ONLY -> PresenceView(this, modeVisible = false)
    PresenceDetail.NONE -> PresenceView(PeerPresence.OFFLINE, modeVisible = false)
}

/**
 * The presence view for one peer, under the owner's own sharing choice
 * (Profile → Presence sharing, mirrored in [PresenceVisibilityState]).
 * The same policy table decides both directions — what this device
 * shares about its owner and what it may show of a peer — because
 * hiding is reciprocal: past [PresenceVisibility.ONLY_ONLINE] nobody's
 * mode is shown here either, and at HIDDEN nobody's presence is.
 *
 * [isFriend] must be the gate's verdict for this peer (see
 * [isGateFriend]); anything unknown is a stranger, fail-closed.
 */
@Composable
internal fun presenceViewFor(presence: PeerPresence, isFriend: Boolean): PresenceView {
    val visibility = PresenceVisibilityState.current
    return presence.viewFor(PresenceSharing.detailFor(isFriend, visibility))
}

/** The app-level friend gate, or null when identity storage is unavailable. */
@Composable
internal fun rememberFriendGate(): FriendGate? {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) {
        runCatching { FriendGateProvider.get(context) }.getOrNull()
    }
}

/**
 * The gate's friendship verdict for a peer, from any of the identifiers
 * the UI knows them by (display name, conversation id, identity
 * aliases). The gate normalizes each candidate as a handle; only an
 * exact accepted-friend match counts — everything else, including a
 * null gate, is a stranger. Fail-closed by construction.
 */
internal fun FriendGate?.isGateFriend(candidates: Collection<String>): Boolean {
    val gate = this ?: return false
    return candidates.any { candidate ->
        candidate.isNotBlank() &&
            gate.stateFor(candidate) == FriendRelation.State.FRIENDS
    }
}

/**
 * The recorded handle among [candidates], for the fingerprint-pinning
 * surfaces: the first candidate the gate actually has a record for,
 * returned normalized, or null when none of them is a known handle.
 * Unlike [isGateFriend] this is not about friendship — a pin (and a
 * pending change) can exist for a handle in any state, and the warning
 * must find it either way. Anything unknown resolves to null,
 * fail-closed: no record, no pin, nothing to warn about.
 */
internal fun FriendGate?.gateHandleFor(candidates: Collection<String>): String? {
    val gate = this ?: return null
    return candidates.firstOrNull { candidate ->
        candidate.isNotBlank() && gate.hasRecord(candidate)
    }?.let { com.bitchat.android.identity.HandleRules.normalize(it) }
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
 * carries the mode's colour. With the mode masked ([modeVisible] false —
 * a stranger's allowance, or the owner's own reciprocal choice) an
 * online peer reads simply "Online": the dot still tells the truth,
 * the mode is just never named.
 */
@Composable
internal fun PresenceStatusStrip(
    presence: PeerPresence,
    modifier: Modifier = Modifier,
    modeVisible: Boolean = true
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
                when {
                    !presence.isOnline -> R.string.bitseed_presence_offline
                    !modeVisible -> R.string.bitseed_status_online
                    presence == PeerPresence.INTERNET -> R.string.bitseed_via_internet
                    else -> R.string.bitseed_via_mesh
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
 * is the same fact in plain words under the name. With the mode masked
 * ([modeVisible] false) an online peer reads simply "Online".
 */
@Composable
internal fun PresenceStatusText(
    presence: PeerPresence,
    modeVisible: Boolean = true
): String = when {
    presence == PeerPresence.OFFLINE -> stringResource(R.string.bitseed_presence_offline)
    !modeVisible -> stringResource(R.string.bitseed_status_online)
    presence == PeerPresence.MESH -> stringResource(R.string.bitseed_status_online) +
        " · " + stringResource(R.string.bitseed_via_mesh)
    else -> stringResource(R.string.bitseed_status_online) +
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
    val gate = rememberFriendGate()
    // The sharing policy applies in the row too: a peer whose presence
    // may not be shown at all (detail NONE — the owner's Hidden choice,
    // applied reciprocally) does not appear here, and a masked peer
    // keeps the honest green dot but loses the mode badge.
    val entries = conversations.mapNotNull { conversation ->
        val view = presenceViewFor(
            presenceFor(conversation),
            gate.isGateFriend(
                conversation.identityAliases + conversation.displayName +
                    conversation.conversationID
            )
        )
        if (view.presence.isOnline) conversation to view else null
    }
    if (entries.isEmpty()) return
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
                items = entries,
                key = { entry -> "online-now:${entry.first.conversationID}" }
            ) { (conversation, view) ->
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
                        if (view.modeVisible) {
                            PresenceModeBadge(
                                presence = view.presence,
                                modifier = Modifier.align(Alignment.BottomStart)
                            )
                        }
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
