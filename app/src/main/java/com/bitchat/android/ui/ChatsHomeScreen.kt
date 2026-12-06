package com.bitchat.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitchat.android.R
import com.bitchat.android.ui.theme.BitchatFontFamily
import kotlinx.coroutines.launch

/**
 * The Chats home: the first screen after launch, in the approved BitsMsg v3
 * design and Keet's flow. Brand header, one slim plain-words status line, a
 * doorway into the public Nearby room, then the conversation cards (private
 * chats, then joined channels) — the same rows, swipe actions and states the
 * network sheet has always carried, promoted from a sheet to the app's face.
 *
 * Pure presentation: every action lands on the same ChatViewModel calls the
 * sheet used. The public mesh timeline is no longer here; it lives behind
 * [onOpenNearby] as a room you enter, not the room you live in.
 */
@Composable
fun ChatsHomeScreen(
    viewModel: ChatViewModel,
    onOpenNearby: () -> Unit,
    onOpenRequests: () -> Unit,
    onShowAppInfo: () -> Unit,
    onPanicClear: () -> Unit,
    onShowVerification: () -> Unit,
    modifier: Modifier = Modifier,
    // Discovery readiness from the shell (ChatScreen owns the single
    // evaluation). When discovery itself is blocked, the empty home
    // shows the blocker with its one-tap fix instead of a generic
    // "No chats yet" that hides why nobody can be reached.
    discoveryState: MeshDiscoveryState? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val connectedPeers by viewModel.connectedPeers.collectAsStateWithLifecycle()
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val joinedChannels by viewModel.joinedChannels.collectAsStateWithLifecycle()
    val currentChannel by viewModel.currentChannel.collectAsStateWithLifecycle()
    val unreadChannelMessages by viewModel.unreadChannelMessages.collectAsStateWithLifecycle()
    val peerNicknames by viewModel.peerNicknames.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val conversationStoreState by viewModel.conversationStoreState.collectAsStateWithLifecycle()
    val peerDirect by viewModel.peerDirect.collectAsStateWithLifecycle()
    val wifiAwareConnected by com.bitchat.android.wifiaware.WifiAwareController.connectedPeers
        .collectAsStateWithLifecycle()
    val wifiAwarePeerIDs = remember(wifiAwareConnected) { wifiAwareConnected.keys.toSet() }
    val directPeerIdentityIDs = remember(peerDirect) {
        peerDirect
            .asSequence()
            .filter { (_, isDirect) -> isDirect }
            .mapTo(mutableSetOf()) { (peerID, _) -> peerID.lowercase() }
    }
    val wifiAwareIdentityIDs = remember(wifiAwarePeerIDs) {
        wifiAwarePeerIDs.mapTo(mutableSetOf()) { it.lowercase() }
    }
    var pendingConversationDelete by remember {
        mutableStateOf<ConversationSummary?>(null)
    }
    // The friend gate's waiting count, for the Requests doorway card
    // below. Read from the app-level gate (identity layer) during
    // composition — the store is in-memory here, so this is cheap, and
    // returning from the Requests screen recomposes the home, so the
    // count is fresh after every accept/decline. Null when identity
    // storage is unavailable: the card then simply shows no count.
    val context = LocalContext.current
    // The owner's presence-sharing choice, loaded before any presence
    // surface on this screen reads it (see PresenceVisibilityState).
    remember { PresenceVisibilityState.load(context) }
    val friendRequestsModel = remember {
        try {
            com.bitchat.android.contacts.FriendRequestsModel(
                com.bitchat.android.identity.FriendGateProvider.get(context)
            )
        } catch (_: Exception) {
            null
        }
    }
    val incomingRequestCount = friendRequestsModel?.incomingCount() ?: 0
    var conversationQuery by rememberSaveable { mutableStateOf("") }
    val filteredConversations = remember(conversations, conversationQuery) {
        val query = conversationQuery.trim()
        if (query.isEmpty()) conversations else conversations.filter { conversation ->
            conversation.displayName.contains(query, ignoreCase = true) ||
                conversation.latestMessagePreview.contains(query, ignoreCase = true) ||
                conversation.draft?.contains(query, ignoreCase = true) == true
        }
    }
    // Keet's filter chips: All / Unread / Favourites. The favourite test is
    // the row's own resolver, so the chip and the star can never disagree.
    var homeFilter by rememberSaveable { mutableStateOf(HomeFilter.All) }
    val favoritePeers by viewModel.favoritePeers.collectAsStateWithLifecycle()
    val peerFavoritedUs by viewModel.peerFavoritedUs.collectAsStateWithLifecycle()
    val peerFingerprints by viewModel.peerFingerprints.collectAsStateWithLifecycle()
    val verifiedFingerprints by viewModel.verifiedFingerprints.collectAsStateWithLifecycle()
    val visibleConversations = remember(
        filteredConversations, homeFilter, favoritePeers, peerFavoritedUs,
        peerFingerprints, verifiedFingerprints
    ) {
        when (homeFilter) {
            HomeFilter.All -> filteredConversations
            HomeFilter.Unread -> filteredConversations.filter { it.unreadCount > 0 }
            HomeFilter.Favorites -> filteredConversations.filter { conversation ->
                conversation.resolveIdentityState(
                    favoritePeers = favoritePeers,
                    peerFavoritedUs = peerFavoritedUs,
                    peerFingerprints = peerFingerprints,
                    verifiedFingerprints = verifiedFingerprints,
                    isFavoriteFallback = viewModel::isFavorite
                ).isFavorite
            }
        }
    }
    val onlineConversations = remember(visibleConversations) {
        visibleConversations.filter(ConversationSummary::isConnected)
    }
    val homeScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val addPeerDescription = stringResource(R.string.bitseed_add_peer)
    val nearbyCount = connectedPeers.count { it != viewModel.myPeerID }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Brand header: logo tile (single tap = App Info, triple tap =
            // panic wipe — the brand mark's established behaviour), wordmark,
            // and Keet's two top-right actions: my code (the identity sheet —
            // show or scan a QR to add a peer) and compose (a new chat,
            // started from the peer list). No floating button: a real
            // messenger's home carries its actions in the header. The old
            // header search icon is gone — the pill below IS the search;
            // its destination (the peer list) moved to compose.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandLogoTile(
                    onClick = onShowAppInfo,
                    onTripleClick = onPanicClear,
                    contentDescription = stringResource(R.string.cd_open_about)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onShowVerification) {
                    Icon(
                        imageVector = Icons.Outlined.QrCode,
                        contentDescription = addPeerDescription,
                        tint = colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { viewModel.showMeshPeerList() }) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.bitseed_new_chat),
                        tint = colorScheme.onSurfaceVariant
                    )
                }
            }

            // Keet's pill search: always visible under the header, filtering
            // the list below as you type (the same query state the old
            // threshold-gated field used).
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                color = colorScheme.surfaceVariant,
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    BasicTextField(
                        value = conversationQuery,
                        onValueChange = { conversationQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = BitchatFontFamily,
                            color = colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            if (conversationQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.bitseed_search_chats_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontFamily = BitchatFontFamily,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            innerTextField()
                        }
                    )
                    if (conversationQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { conversationQuery = "" },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.clear),
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Filter chips: the selected one is the filled brand pill, the
            // rest are quiet outlined pills (logical colour rule).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HomeFilterChip(
                    label = stringResource(R.string.bitseed_filter_all),
                    selected = homeFilter == HomeFilter.All,
                    onClick = { homeFilter = HomeFilter.All }
                )
                HomeFilterChip(
                    label = stringResource(R.string.bitseed_filter_unread),
                    selected = homeFilter == HomeFilter.Unread,
                    onClick = { homeFilter = HomeFilter.Unread }
                )
                HomeFilterChip(
                    label = stringResource(R.string.bitseed_filter_favorites),
                    selected = homeFilter == HomeFilter.Favorites,
                    onClick = { homeFilter = HomeFilter.Favorites }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                // No FAB to clear any more (the header carries the actions),
                // so the list only needs breathing room at the end.
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                // Status, in plain words: reachable or not, and the lane —
                // one slim line under the header. The chat list is the
                // content; no machinery sits above it.
                item(key = "status_line") {
                    ConnectionStatusLine(
                        isOnline = isConnected || nearbyCount > 0,
                        modifier = Modifier.padding(
                            start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp
                        )
                    )
                }

                // Online now: Messenger-style circles for everyone a mode
                // currently reaches — round avatars with the green dot and
                // their mode badge, above the conversation cards.
                if (onlineConversations.isNotEmpty()) {
                    item(key = "online_now_row") {
                        OnlineNowRow(
                            conversations = onlineConversations,
                            viewModel = viewModel,
                            onOpenConversation = { conversation ->
                                viewModel.showPrivateChatSheet(conversation.conversationID)
                            },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }

                // The public mesh room, demoted from home screen to a doorway:
                // one plain row, like a chat row.
                item(key = "nearby_room") {
                    NearbyRoomCard(
                        onClick = onOpenNearby,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                // The friend gate's doorway, in the same card family as
                // the Nearby room: who asked to be your friend, and how
                // many are still waiting for an answer.
                item(key = "friend_requests_room") {
                    FriendRequestsCard(
                        incomingCount = incomingRequestCount,
                        onClick = onOpenRequests,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                item(key = "private_conversations_header") {
                    SheetIconSectionHeader(
                        iconRes = R.drawable.ic_spec_envelope,
                        title = stringResource(R.string.conversations),
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
                    )
                }

                // Non-null only while discovery is actually blocked; the
                // empty-home branch below keys off this so the blocker
                // state (with its one-tap fix) replaces the generic
                // empty state exactly when the transport cannot run.
                val discoveryBlockerState =
                    discoveryState?.takeIf { it.readiness.blocker != null }

                when {
                    conversationStoreState is
                        com.bitchat.android.services.ConversationStoreState.Loading &&
                        conversations.isEmpty() -> {
                        item(key = "private_conversations_loading") {
                            ConversationSectionStatus(
                                icon = { CircularProgressIndicator(Modifier.size(20.dp)) },
                                text = stringResource(R.string.loading_conversations)
                            )
                        }
                    }

                    conversationStoreState is
                        com.bitchat.android.services.ConversationStoreState.Error &&
                        conversations.isEmpty() -> {
                        item(key = "private_conversations_error") {
                            ConversationSectionStatus(
                                icon = {
                                    Icon(
                                        Icons.Outlined.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                text = stringResource(R.string.conversation_storage_error)
                            )
                        }
                    }

                    discoveryBlockerState != null && conversations.isEmpty() -> {
                        // Discovery itself is blocked (permission,
                        // Bluetooth, Location, or the user's own toggle):
                        // the same plain reason + one-tap fix the Nearby
                        // room shows, instead of a "No chats yet" that
                        // would leave the user waiting for people the
                        // transport cannot see.
                        item(key = "private_conversations_blocked") {
                            MeshBlockerEmptyState(discoveryBlockerState)
                        }
                    }

                    conversations.isEmpty() -> {
                        item(key = "private_conversations_empty") {
                            if (joinedChannels.isEmpty()) {
                                // First-run balance: with nothing else on the
                                // home, centre the empty state in the space
                                // below the section header (Signal-style
                                // restraint — one calm cluster in the middle
                                // of the screen) instead of jamming it at the
                                // top over a void.
                                Box(
                                    modifier = Modifier.fillParentMaxHeight(0.7f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BitSeedEmptyState(
                                        title = stringResource(
                                            R.string.bitseed_empty_chats_title
                                        ),
                                        body = stringResource(
                                            R.string.bitseed_empty_chats_body
                                        ),
                                        actionLabel = stringResource(
                                            R.string.bitseed_empty_chats_action
                                        ),
                                        onAction = onShowVerification,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                BitSeedEmptyState(
                                    title = stringResource(
                                        R.string.bitseed_empty_chats_title
                                    ),
                                    body = stringResource(
                                        R.string.bitseed_empty_chats_body
                                    ),
                                    actionLabel = stringResource(
                                        R.string.bitseed_empty_chats_action
                                    ),
                                    onAction = onShowVerification,
                                    modifier = Modifier.padding(
                                        top = 36.dp, bottom = 24.dp
                                    )
                                )
                            }
                        }
                    }

                    filteredConversations.isEmpty() -> {
                        item(key = "private_conversations_no_results") {
                            ConversationSectionStatus(
                                icon = {
                                    Icon(Icons.Outlined.SearchOff, contentDescription = null)
                                },
                                text = stringResource(R.string.no_conversation_results)
                            )
                        }
                    }

                    visibleConversations.isEmpty() -> {
                        item(key = "private_conversations_filter_empty") {
                            ConversationSectionStatus(
                                icon = {
                                    Icon(Icons.Outlined.SearchOff, contentDescription = null)
                                },
                                text = stringResource(
                                    if (homeFilter == HomeFilter.Unread) {
                                        R.string.bitseed_filter_empty_unread
                                    } else {
                                        R.string.bitseed_filter_empty_favorites
                                    }
                                )
                            )
                        }
                    }
                }

                // One single conversation list in the order the
                // conversations arrive (recency), like WhatsApp and
                // Messenger — no Online/Offline grouping. Presence is
                // carried by each row's mode badge and status strip,
                // and by the Online now row above.
                if (visibleConversations.isNotEmpty()) {
                    items(
                        items = visibleConversations,
                        key = { conversation ->
                            "conversation:${conversation.conversationID}"
                        }
                    ) { conversation ->
                        ConversationSwipeItem(
                            conversation = conversation,
                            directPeerIdentityIDs = directPeerIdentityIDs,
                            wifiAwareIdentityIDs = wifiAwareIdentityIDs,
                            viewModel = viewModel,
                            onPrivateChatStart = { conversationID ->
                                viewModel.showPrivateChatSheet(conversationID)
                            },
                            onDeleteRequested = { pendingConversationDelete = it },
                            onReadStateRequested = { item, isRead ->
                                homeScope.launch {
                                    viewModel.setConversationRead(item.conversationID, isRead)
                                }
                            },
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                // Channels section: free-standing cards, as in the sheet.
                if (joinedChannels.isNotEmpty()) {
                    item(key = "channels_section") {
                        Column {
                            SheetIconSectionHeader(
                                iconRes = R.drawable.ic_spec_chat_bubbles,
                                title = stringResource(R.string.channels),
                                modifier = Modifier.padding(
                                    top = if (conversations.isNotEmpty()) 20.dp else 8.dp
                                )
                            )
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                joinedChannels.toList().forEach { channel ->
                                    val isSelected = channel == currentChannel
                                    val unreadCount = unreadChannelMessages[channel] ?: 0
                                    ChannelRow(
                                        channel = channel,
                                        isSelected = isSelected,
                                        unreadCount = unreadCount,
                                        colorScheme = colorScheme,
                                        onChannelClick = {
                                            if (channel.startsWith("@")) {
                                                val peerName = channel.removePrefix("@")
                                                val peerID =
                                                    peerNicknames.entries.firstOrNull {
                                                        it.value == peerName
                                                    }?.key
                                                if (peerID != null) {
                                                    viewModel.showPrivateChatSheet(peerID)
                                                }
                                            } else {
                                                viewModel.switchToChannel(channel)
                                            }
                                        },
                                        onLeaveChannel = {
                                            viewModel.leaveChannel(channel)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    pendingConversationDelete?.let { conversation ->
        val deleteFailedMessage = stringResource(R.string.conversation_delete_failed)
        val deletedMessage = stringResource(
            R.string.conversation_deleted,
            conversation.displayName
        )
        val undoLabel = stringResource(R.string.undo)
        val restoreFailedMessage =
            stringResource(R.string.conversation_restore_failed)
        AlertDialog(
            onDismissRequest = { pendingConversationDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.delete_conversation_title),
                    fontFamily = BitchatFontFamily
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.delete_conversation_message,
                        conversation.displayName
                    ),
                    fontFamily = BitchatFontFamily
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConversationDelete = null
                        homeScope.launch {
                            val deletion = viewModel.deletePrivateConversation(
                                conversation.conversationID
                            )
                            if (deletion == null) {
                                snackbarHostState.showSnackbar(
                                    message = deleteFailedMessage
                                )
                                return@launch
                            }
                            val result = snackbarHostState.showSnackbar(
                                message = deletedMessage,
                                actionLabel = undoLabel,
                                withDismissAction = true,
                                duration = SnackbarDuration.Long
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                if (!viewModel.restoreDeletedConversation(deletion)) {
                                    snackbarHostState.showSnackbar(
                                        restoreFailedMessage
                                    )
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                        fontFamily = BitchatFontFamily
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConversationDelete = null }) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        fontFamily = BitchatFontFamily
                    )
                }
            }
        )
    }
}

/**
 * The doorway into the public mesh room from the Chats home: a plain row in
 * the same family as the chat rows — the room's name and one plain line
 * saying what it is. No lane badge, no counts; the status line above the
 * list already says how you are connected.
 */
@Composable
internal fun NearbyRoomCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    // v0.5: same flat premium card family as the conversation cards —
    // hairline border, no shadow; the glyph sits in a soft disc.
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(colorScheme.surfaceVariant, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_spec_routed),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bitseed_nearby_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.bitseed_nearby_card_body),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
}

/**
 * The doorway into the Requests screen from the Chats home: the same
 * flat card family as [NearbyRoomCard] — glyph in a soft disc, a title,
 * one plain line, a chevron. The line carries the waiting count when
 * anyone is waiting, so the door itself says whether it needs you.
 */
@Composable
internal fun FriendRequestsCard(
    incomingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(colorScheme.surfaceVariant, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_spec_people),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bitseed_requests_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (incomingCount > 0) {
                        stringResource(
                            R.string.bitseed_requests_card_waiting,
                            incomingCount
                        )
                    } else {
                        stringResource(R.string.bitseed_requests_card_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (incomingCount > 0) {
                Box(
                    modifier = Modifier
                        .background(colorScheme.primary, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (incomingCount > 99) {
                            "99+"
                        } else {
                            incomingCount.toString()
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The Chats-home list filters, Keet's chip row. */
private enum class HomeFilter { All, Unread, Favorites }

@Composable
private fun HomeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colorScheme.primary else colorScheme.surface,
        border = if (selected) null else BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = BitchatFontFamily,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}
