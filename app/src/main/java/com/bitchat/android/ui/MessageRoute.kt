package com.bitchat.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitchat.android.R
import com.bitchat.android.model.BitchatMessage
import com.bitchat.android.ui.theme.BitchatFontFamily

/**
 * The route one message actually travelled — the per-message half of the
 * transparency doctrine. Presence (see [PeerPresence]) says which mode a
 * contact is reachable on; this says which lane a given message took:
 * "via Mesh", "via Internet", or "via Internet · Torrent" for the torrent
 * sub-route of the internet lane.
 *
 * The label is only ever shown when the route is genuinely known. A
 * message whose transport cannot be evidenced resolves to null and renders
 * no label at all — the UI never guesses a lane.
 */
enum class MessageRoute {
    MESH,
    INTERNET,
    INTERNET_TORRENT;

    /** The presence mode this route belongs to (Torrent folds into Internet). */
    val presenceMode: PeerPresence
        get() = when (this) {
            MESH -> PeerPresence.MESH
            INTERNET, INTERNET_TORRENT -> PeerPresence.INTERNET
        }
}

/**
 * Resolve the route of [this] message from the transport evidence that
 * actually exists, in order of strength:
 *
 * 1. [routeOverride] — the explicit seam. Tests and render fixtures use it
 *    to state a route the data model cannot express yet (today that is the
 *    torrent sub-route: the lane's transport seam exists —
 *    `torrent/TorrentLaneTransport` — but MeshCore does not yet stamp its
 *    evidence onto messages; that wiring is Phase 3 Slice 3).
 * 2. The message's own evidence: a message carrying a sender Nostr pubkey
 *    was supplied by the local Nostr bridge, i.e. it arrived over the
 *    internet lane.
 * 3. [conversationRoute] — the transport of the conversation the caller is
 *    displaying. A private chat is either a mesh chat or a Nostr chat, and
 *    a channel is either a mesh channel or a geohash (Nostr) channel, so
 *    the conversation's lane is the lane its messages travelled. Callers
 *    pass it only when they know it.
 *
 * Anything else returns null: unknown route, no label.
 */
internal fun BitchatMessage.messageRoute(
    conversationRoute: MessageRoute? = null,
    routeOverride: MessageRoute? = null
): MessageRoute? = when {
    routeOverride != null -> routeOverride
    senderNostrPubkey != null -> MessageRoute.INTERNET
    else -> conversationRoute
}

/**
 * The small muted route line under a bubble: the mode glyph in the mode's
 * colour, then the lane in plain words. Kept deliberately quiet — the
 * bubble carries the message; this only carries the transparency.
 */
@Composable
internal fun MessageRouteLabel(
    route: MessageRoute,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            painter = painterResource(
                when (route) {
                    MessageRoute.MESH -> R.drawable.ic_spec_bluetooth
                    MessageRoute.INTERNET, MessageRoute.INTERNET_TORRENT ->
                        R.drawable.ic_spec_globe
                }
            ),
            contentDescription = null,
            tint = presenceModeColor(route.presenceMode),
            modifier = Modifier.size(10.dp)
        )
        Text(
            text = stringResource(
                when (route) {
                    MessageRoute.MESH -> R.string.bitseed_via_mesh
                    MessageRoute.INTERNET -> R.string.bitseed_via_internet
                    MessageRoute.INTERNET_TORRENT -> R.string.bitseed_via_internet_torrent
                }
            ),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = BitchatFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            color = colorScheme.onSurfaceVariant
        )
    }
}
