package com.bitchat.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
 * design and Keet's flow. Brand header, the seeder-arc status card, a doorway
 * into the public Nearby room, then the conversation cards (private chats,
 * then joined channels) — the same rows, swipe actions and states the network
 * sheet has always carried, promoted from a sheet to the app's face.
 *
 * Pure presentation: every action lands on the same ChatViewModel calls the
 * sheet used. The public mesh timeline is no longer here; it lives behind
 * [onOpenNearby] as a room you enter, not the room you live in.
 */
@Composable
fun ChatsHomeScreen(
    viewModel: ChatViewModel,
    onOpenNearby: () -> Unit,
    onShowAppInfo: () -> Unit,
    onPanicClear: () -> Unit,
    onShowVerification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val connectedPeers by viewModel.connectedPeers.collectAsStateWithLifecycle()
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
    var conversationQuery by rememberSaveable { mutableStateOf("") }
    val filteredConversations = remember(conversations, conversationQuery) {
        val query = conversationQuery.trim()
        if (query.isEmpty()) conversations else conversations.filter { conversation ->
            conversation.displayName.contains(query, ignoreCase = true) ||
                conversation.latestMessagePreview.contains(query, ignoreCase = true) ||
                conversation.draft?.contains(query, ignoreCase = true) == true
        }
    }
    val onlineConversations = remember(filteredConversations) {
        filteredConversations.filter(ConversationSummary::isConnected)
    }
    val offlineConversations = remember(filteredConversations) {
        filteredConversations.filterNot(ConversationSummary::isConnected)
    }
    val homeScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val addPeerDescription = stringResource(R.string.bitseed_add_peer)
    val nearbyCount = connectedPeers.count { it != viewModel.myPeerID }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Brand header: logo tile (single tap = App Info, triple tap =
            // panic wipe — the brand mark's established behaviour), wordmark,
            // and search, which opens the network sheet where conversation
            // search lives.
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
                IconButton(onClick = { viewModel.showMeshPeerList() }) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.search_conversations),
                        tint = colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                // Signature card: dotted seeder arc + live counts — nearby mesh
                // peers, and the chats this device can carry for.
                item(key = "seeder_arc_card") {
                    SeederArcCard(
                        nearbyCount = nearbyCount,
                        chatCount = conversations.size + joinedChannels.size,
                        modifier = Modifier.padding(
                            start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp
                        )
                    )
                }

                // The public mesh room, demoted from home screen to a doorway:
                // one card, real nearby count, the lane it travels on.
                item(key = "nearby_room") {
                    NearbyRoomCard(
                        nearbyCount = nearbyCount,
                        onClick = onOpenNearby,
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

                if (conversations.size >= CONVERSATION_SEARCH_THRESHOLD) {
                    item(key = "private_conversations_search") {
                        OutlinedTextField(
                            value = conversationQuery,
                            onValueChange = { conversationQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AboutHorizontalPadding)
                                .padding(top = 10.dp),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = BitchatFontFamily
                            ),
                            placeholder = {
                                Text(
                                    stringResource(R.string.search_conversations),
                                    fontFamily = BitchatFontFamily
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            trailingIcon = if (conversationQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { conversationQuery = "" }) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.clear)
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }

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

                    conversations.isEmpty() -> {
                        item(key = "private_conversations_empty") {
                            BitSeedEmptyState(
                                title = stringResource(R.string.bitseed_empty_chats_title),
                                body = stringResource(R.string.bitseed_empty_chats_body),
                                actionLabel = stringResource(R.string.bitseed_empty_chats_action),
                                onAction = onShowVerification,
                                modifier = Modifier.padding(top = 36.dp, bottom = 24.dp)
                            )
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
                }

                if (onlineConversations.isNotEmpty()) {
                    item(key = "private_conversations_online_label") {
                        ConversationGroupLabel(
                            text = stringResource(R.string.online_conversations)
                        )
                    }
                    items(
                        items = onlineConversations,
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

                if (offlineConversations.isNotEmpty()) {
                    item(key = "private_conversations_offline_label") {
                        ConversationGroupLabel(
                            text = stringResource(R.string.offline_conversations)
                        )
                    }
                    items(
                        items = offlineConversations,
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

        // Signature FAB: brand-green disc with the rings glyph. Opens the
        // identity sheet — the add-a-peer flow, where a new contact is added
        // by showing or scanning a QR code.
        FloatingActionButton(
            onClick = onShowVerification,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 24.dp),
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White
        ) {
            RingsGlyph(
                color = Color.White,
                modifier = Modifier
                    .size(26.dp)
                    .semantics { contentDescription = addPeerDescription }
            )
        }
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
 * The doorway into the public mesh room from the Chats home: a free-standing
 * card in the same family as the conversation cards, carrying the room's name,
 * its lane badge (transparency: this room travels over the local mesh) and the
 * real count of people in it right now.
 */
@Composable
internal fun NearbyRoomCard(
    nearbyCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    // v0.5: same flat premium card family as the seeder card — hairline border,
    // no shadow; the lane glyph sits in a soft disc instead of floating bare.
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_spec_routed),
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.bitseed_via_mesh) + " · " +
                            pluralStringResource(
                                R.plurals.bitseed_friends_nearby, nearbyCount, nearbyCount
                            ),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 12.sp,
                        color = colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.bitseed_nearby_card_body),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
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
