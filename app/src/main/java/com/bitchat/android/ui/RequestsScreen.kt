package com.bitchat.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitchat.android.R
import com.bitchat.android.contacts.FingerprintTrust
import com.bitchat.android.contacts.Fingerprints
import com.bitchat.android.contacts.FriendGate
import com.bitchat.android.contacts.FriendRelation
import com.bitchat.android.contacts.FriendRequestsModel
import com.bitchat.android.ui.theme.BitchatFontFamily

/**
 * The Requests screen: the friend gate's waiting room, in the same design
 * language as the Chats home — plain words, quiet rows, the brand green
 * reserved for the one action that opens a door (Accept).
 *
 * Two lists, both fed by [FriendRequestsModel] over the app-level
 * [FriendGate]: people waiting for my answer (Accept / Decline), and
 * people I asked who have not answered (shown as waiting — a decline is
 * never signalled in this system, so an unanswered request simply stays
 * here). Decline is the gate's silent kind: the request is removed
 * locally and nothing is sent back, and the note under the list says
 * exactly that — no more, no less.
 *
 * A null [gate] (identity storage unavailable) renders the unavailable
 * state instead of failing, the same degradation the Profile screen
 * uses for a null handle manager.
 */
@Composable
fun RequestsScreen(
    gate: FriendGate?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val model = remember(gate) { gate?.let { FriendRequestsModel(it) } }
    var incoming by remember(model) {
        mutableStateOf(model?.incoming() ?: emptyList())
    }
    var outgoing by remember(model) {
        mutableStateOf(model?.outgoing() ?: emptyList())
    }

    fun refresh() {
        incoming = model?.incoming() ?: emptyList()
        outgoing = model?.outgoing() ?: emptyList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Header: back + title, the plain full-screen shape the shell's
        // other destinations use (Profile renders its own the same way).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.bitseed_back),
                    tint = colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.bitseed_requests_title),
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = BitchatFontFamily,
                color = colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(color = colorScheme.outlineVariant)

        when {
            model == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    BitSeedEmptyState(
                        title = stringResource(
                            R.string.bitseed_requests_unavailable_title
                        ),
                        body = stringResource(
                            R.string.bitseed_requests_unavailable_body
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            incoming.isEmpty() && outgoing.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    BitSeedEmptyState(
                        title = stringResource(R.string.bitseed_requests_empty_title),
                        body = stringResource(R.string.bitseed_requests_empty_body),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp)
                ) {
                    SheetIconSectionHeader(
                        iconRes = R.drawable.ic_spec_people,
                        title = stringResource(R.string.bitseed_requests_incoming_title),
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
                    )
                    if (incoming.isEmpty()) {
                        QuietRequestsLine(
                            text = stringResource(
                                R.string.bitseed_requests_incoming_empty
                            )
                        )
                    } else {
                        incoming.forEach { relation ->
                            IncomingRequestRow(
                                relation = relation,
                                fingerprintChanged = gate?.fingerprintTrust(
                                    relation.handle, relation.lastSeenFingerprint
                                ) == FingerprintTrust.CHANGED,
                                onAccept = {
                                    model?.accept(relation.handle)
                                    refresh()
                                },
                                onDecline = {
                                    model?.decline(relation.handle)
                                    refresh()
                                }
                            )
                        }
                        // The honest fine print, in plain words: declining
                        // removes the request locally; nothing is sent
                        // back to the sender, and this line does not
                        // dress that up as a message they will receive.
                        Text(
                            text = stringResource(
                                R.string.bitseed_requests_decline_note
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 13.sp,
                            fontFamily = BitchatFontFamily,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = 16.dp, end = 16.dp, top = 6.dp
                            )
                        )
                    }

                    SheetIconSectionHeader(
                        iconRes = R.drawable.ic_spec_envelope,
                        title = stringResource(R.string.bitseed_requests_outgoing_title),
                        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
                    )
                    if (outgoing.isEmpty()) {
                        QuietRequestsLine(
                            text = stringResource(
                                R.string.bitseed_requests_outgoing_empty
                            )
                        )
                    } else {
                        outgoing.forEach { relation ->
                            OutgoingRequestRow(
                                relation = relation,
                                fingerprintChanged = gate?.fingerprintTrust(
                                    relation.handle, relation.lastSeenFingerprint
                                ) == FingerprintTrust.CHANGED
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One person waiting for my answer: avatar, @handle, Accept / Decline.
 *
 * Under the handle, the identity line: the fingerprint this handle is
 * presenting, in the Profile screen's short form, so it can be
 * compared out-of-band before any trust is granted — or, when this
 * handle was pinned to a different fingerprint before, the change
 * warning in its place. Accepting a warned request still does not move
 * the pin (the gate holds the difference as a pending change); only
 * the chat's explicit re-pin does.
 */
@Composable
private fun IncomingRequestRow(
    relation: FriendRelation,
    fingerprintChanged: Boolean = false,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PeerAvatar(
            name = relation.handle,
            color = colorScheme.primary,
            size = 52.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "@${relation.handle}",
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = BitchatFontFamily,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FingerprintIdentityLine(
                fingerprint = relation.lastSeenFingerprint,
                fingerprintChanged = fingerprintChanged
            )
        }
        TextButton(onClick = onDecline) {
            Text(
                text = stringResource(R.string.bitseed_requests_decline),
                fontFamily = BitchatFontFamily,
                color = colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Button(onClick = onAccept) {
            Text(
                text = stringResource(R.string.bitseed_requests_accept),
                fontFamily = BitchatFontFamily
            )
        }
    }
}

/** One person I asked: avatar, @handle, and the waiting state. */
@Composable
private fun OutgoingRequestRow(
    relation: FriendRelation,
    fingerprintChanged: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PeerAvatar(
            name = relation.handle,
            color = colorScheme.primary,
            size = 52.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "@${relation.handle}",
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = BitchatFontFamily,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.bitseed_requests_pending),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontFamily = BitchatFontFamily,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FingerprintIdentityLine(
                fingerprint = relation.lastSeenFingerprint,
                fingerprintChanged = fingerprintChanged
            )
        }
    }
}

/**
 * The identity line under a request row's handle: the change warning
 * while a differing fingerprint is unacknowledged, otherwise the
 * fingerprint itself (short form, as on the Profile screen) when one
 * has been seen — the thing a user compares out-of-band at first
 * contact, when nothing is pinned yet and comparison is all there is.
 */
@Composable
private fun FingerprintIdentityLine(
    fingerprint: String?,
    fingerprintChanged: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme
    when {
        fingerprintChanged -> {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.bitseed_fingerprint_changed_short),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontFamily = BitchatFontFamily,
                color = colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        fingerprint != null -> {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.bitseed_profile_fingerprint,
                    Fingerprints.shortForm(fingerprint)
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontFamily = BitchatFontFamily,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The quiet one-liner a list shows when it has nothing in it. */
@Composable
private fun QuietRequestsLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontFamily = BitchatFontFamily,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}
