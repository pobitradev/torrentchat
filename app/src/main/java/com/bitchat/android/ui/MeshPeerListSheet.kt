package com.bitchat.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import com.bitchat.android.ui.theme.BitchatFontFamily
import com.bitchat.android.R
import android.text.format.DateUtils
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitchat.android.core.ui.component.button.CloseButton
import com.bitchat.android.core.ui.component.sheet.BitchatBottomSheet
import com.bitchat.android.core.ui.component.sheet.BitchatSheetCenterTopBar
import com.bitchat.android.core.ui.component.sheet.LocalSheetDismiss
import com.bitchat.android.core.ui.component.sheet.BitchatSheetTopBar
import com.bitchat.android.contacts.FingerprintTrust
import com.bitchat.android.contacts.Fingerprints
import com.bitchat.android.favorites.FavoriteRelationship
import com.bitchat.android.favorites.FavoritesPersistenceService
import com.bitchat.android.geohash.ChannelID
import com.bitchat.android.identity.SecureIdentityStateManager
import com.bitchat.android.model.BitchatMessageType
import com.bitchat.android.ui.theme.BASE_FONT_SIZE
import com.bitchat.android.ui.theme.BitchatMotion
import com.bitchat.android.ui.theme.LocalBitchatPalette
import com.bitchat.android.ui.theme.colorForPeer
import com.bitchat.android.nostr.GeohashAliasRegistry
import com.bitchat.android.nostr.GeohashConversationRegistry
import com.bitchat.android.services.ContactDirectory
import com.bitchat.android.services.ContactIdentityResolver
import com.bitchat.android.util.hexEncodedString
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay


/**
 * Sheet components for ChatScreen
 * Extracted from ChatScreen.kt for better organization
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeshPeerListSheet(
    isPresented: Boolean,
    viewModel: ChatViewModel,
    onDismiss: () -> Unit,
    onShowVerification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val connectedPeers by viewModel.connectedPeers.collectAsStateWithLifecycle()
    val joinedChannels by viewModel.joinedChannels.collectAsStateWithLifecycle()
    val currentChannel by viewModel.currentChannel.collectAsStateWithLifecycle()
    val selectedPrivatePeer by viewModel.selectedPrivateChatPeer.collectAsStateWithLifecycle()
    val nickname by viewModel.nickname.collectAsStateWithLifecycle()
    val unreadChannelMessages by viewModel.unreadChannelMessages.collectAsStateWithLifecycle()
    val peerNicknames by viewModel.peerNicknames.collectAsStateWithLifecycle()
    val peerRSSI by viewModel.peerRSSI.collectAsStateWithLifecycle()
    val selectedLocationChannel by viewModel.selectedLocationChannel.collectAsStateWithLifecycle()
    val geohashPeople by viewModel.geohashPeople.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val conversationStoreState by viewModel.conversationStoreState.collectAsStateWithLifecycle()
    val peerDirect by viewModel.peerDirect.collectAsStateWithLifecycle()
    val geohashPeopleCount = geohashPeople.size
    val wifiAwareConnected by com.bitchat.android.wifiaware.WifiAwareController.connectedPeers.collectAsStateWithLifecycle()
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
    val conversationIdentityAliases = remember(conversations) {
        conversations
            .flatMapTo(mutableSetOf()) { it.identityAliases }
    }
    val visibleConnectedPeers = connectedPeers.filterNot { peerID ->
        val aliases = runCatching {
            ContactDirectory.aliasesForConversation(peerID)
        }.getOrDefault(setOf(peerID))
        aliases.any { it.lowercase() in conversationIdentityAliases }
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
    val sheetScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val addPeerDescription = stringResource(R.string.bitseed_add_peer)

    // Bottom sheet state
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    // Scroll state for animated top bar
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val topBarAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 0.95f else 0f,
        label = "topBarAlpha"
    )

    if (isPresented) {
        BitchatBottomSheet(
            modifier = modifier,
            onDismissRequest = onDismiss,
            sheetState = sheetState,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 72.dp, bottom = 96.dp)
                ) {
                    val peopleCount = when (selectedLocationChannel) {
                        is ChannelID.Location -> geohashPeopleCount
                        else -> visibleConnectedPeers.count { it != viewModel.myPeerID }
                    }

                    // Status, in plain words — the same slim line the Chats
                    // home carries under its header; no machinery on show.
                    item(key = "status_line") {
                        ConnectionStatusLine(
                            isOnline = connectedPeers.any { it != viewModel.myPeerID },
                            modifier = Modifier.padding(
                                start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp
                            )
                        )
                    }

                    item(key = "private_conversations_header") {
                        SheetIconSectionHeader(
                            iconRes = R.drawable.ic_spec_envelope,
                            title = stringResource(R.string.conversations),
                            modifier = Modifier.padding(top = 8.dp)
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
                                // BitsMsg v3 designed empty state; the action opens
                                // the same share-my-code (QR) flow as the FAB.
                                BitSeedEmptyState(
                                    title = stringResource(R.string.bitseed_empty_chats_title),
                                    body = stringResource(R.string.bitseed_empty_chats_body),
                                    actionLabel = stringResource(R.string.bitseed_empty_chats_action),
                                    onAction = onShowVerification,
                                    modifier = Modifier.padding(vertical = 24.dp)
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
                                    onDismiss()
                                },
                                onDeleteRequested = { pendingConversationDelete = it },
                                onReadStateRequested = { item, isRead ->
                                    sheetScope.launch {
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
                                    onDismiss()
                                },
                                onDeleteRequested = { pendingConversationDelete = it },
                                onReadStateRequested = { item, isRead ->
                                    sheetScope.launch {
                                        viewModel.setConversationRead(item.conversationID, isRead)
                                    }
                                },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    // Channels section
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
                                // BitsMsg v3: channels are free-standing cards
                                // like conversations — no grouped surface behind them.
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
                                                            peerNicknames.entries.firstOrNull { it.value == peerName }?.key
                                                        if (peerID != null) {
                                                            viewModel.showPrivateChatSheet(peerID)
                                                            onDismiss()
                                                        }
                                                    } else {
                                                        viewModel.switchToChannel(channel)
                                                        onDismiss()
                                                    }
                                                },
                                                onLeaveChannel = {
                                                    viewModel.leaveChannel(channel)
                                                },
                                            )
                                        }
                                }
                            }
                        }
                    }

                    // People / geohash participants
                    item(key = "people_section") {
                        when (selectedLocationChannel) {
                            is ChannelID.Location -> {
                                GeohashPeopleList(
                                    viewModel = viewModel,
                                    onTapPerson = onDismiss,
                                    excludedIdentityAliases = conversationIdentityAliases,
                                    modifier = Modifier.padding(
                                        top = if (
                                            joinedChannels.isNotEmpty() ||
                                            conversations.isNotEmpty()
                                        ) 20.dp else 8.dp
                                    )
                                )
                            }

                            else -> {
                                PeopleSection(
                                    modifier = Modifier.padding(
                                        top = if (
                                            joinedChannels.isNotEmpty() ||
                                            conversations.isNotEmpty()
                                        ) 20.dp else 8.dp
                                    ),
                                    connectedPeers = visibleConnectedPeers,
                                    peerNicknames = peerNicknames,
                                    peerRSSI = peerRSSI,
                                    nickname = nickname,
                                    colorScheme = colorScheme,
                                    selectedPrivatePeer = selectedPrivatePeer,
                                    wifiAwarePeerIDs = wifiAwarePeerIDs,
                                    peopleCount = peopleCount,
                                    excludedIdentityAliases = conversationIdentityAliases,
                                    viewModel = viewModel,
                                    onPrivateChatStart = { peerID ->
                                        viewModel.showPrivateChatSheet(peerID)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }

                // TopBar (animated) — BitsMsg v3: the brand tile + wordmark
                // replace the plain "Network" title, matching the main header.
                BitchatSheetTopBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BrandLogoTile()
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(id = R.string.app_name),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    backgroundAlpha = topBarAlpha,
                    actions = {
                        if (selectedLocationChannel !is ChannelID.Location) {
                            IconButton(
                                onClick = onShowVerification,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCode,
                                    contentDescription = stringResource(R.string.verify_title),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(HeaderIconSize)
                                )
                            }
                        }
                    },
                    onClose = onDismiss,
                )

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                )

                // BitsMsg v3 signature FAB: brand-green disc with the rings
                // glyph. It opens the identity sheet — BitChat's add-a-peer flow,
                // where a new contact is added by showing or scanning a QR code.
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
                            sheetScope.launch {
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
}

/** Icon size for trailing actions on peer rows (matches settings glyph scale). */
private val PeerRowIconSize = 22.dp
internal const val CONVERSATION_SEARCH_THRESHOLD = 8

@Composable
internal fun ChannelRow(
    channel: String,
    isSelected: Boolean,
    unreadCount: Int,
    colorScheme: ColorScheme,
    onChannelClick: () -> Unit,
    onLeaveChannel: () -> Unit,
) {

    // BitsMsg v3: channels get the same free-standing card treatment as
    // conversations — own surface, own shadow, a gap from the next card.
    // v0.5: hairline border instead of shadow, and the leading slot becomes a
    // hash avatar disc in the conversation-row family.
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        color = colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChannelClick)
            .padding(horizontal = SheetRowHorizontal, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    if (isSelected) colorScheme.primaryContainer
                    else colorScheme.surfaceVariant,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "#",
                fontFamily = BitchatFontFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = channel,
            fontFamily = BitchatFontFamily,
            fontSize = 16.sp,
            color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (unreadCount > 0) {
            UnreadBadge(count = unreadCount, colorScheme = colorScheme)
            Spacer(modifier = Modifier.width(4.dp))
        }

        CloseButton(onClick = onLeaveChannel)
    }
    }
}



@Composable
fun PeopleSection(
    modifier: Modifier  = Modifier,
    connectedPeers: List<String>,
    peerNicknames: Map<String, String>,
    peerRSSI: Map<String, Int>,
    nickname: String,
    colorScheme: ColorScheme,
    selectedPrivatePeer: String?,
    wifiAwarePeerIDs: Set<String> = emptySet(),
    peopleCount: Int = 0,
    excludedIdentityAliases: Set<String> = emptySet(),
    viewModel: ChatViewModel,
    onPrivateChatStart: (String) -> Unit
) {
    val context = LocalContext.current
    val identityStateManager = remember(context) {
        SecureIdentityStateManager(context.applicationContext)
    }


    Column(modifier = modifier) {
        SheetIconSectionHeader(
            iconRes = R.drawable.ic_spec_people,
            title = stringResource(R.string.people_count_title, peopleCount)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AboutHorizontalPadding)
                .padding(top = 10.dp),
            color = colorScheme.surface,
            shape = AboutCardShape
        ) {
            Column {
                if (connectedPeers.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.no_one_connected),
                        fontFamily = BitchatFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SheetRowHorizontal, vertical = SheetRowVertical)
                    )
                }

        // Observe reactive state for favorites and fingerprints
        val hasUnreadPrivateMessages by viewModel.unreadPrivateMessages.collectAsStateWithLifecycle()
        val privateChats by viewModel.privateChats.collectAsStateWithLifecycle()
        val favoritePeers by viewModel.favoritePeers.collectAsStateWithLifecycle()
        val peerFavoritedUs by viewModel.peerFavoritedUs.collectAsStateWithLifecycle()
        val peerFingerprints by viewModel.peerFingerprints.collectAsStateWithLifecycle()
        val verifiedFingerprints by viewModel.verifiedFingerprints.collectAsStateWithLifecycle()
        // The friend gate, for fingerprint pinning: rows below resolve
        // their handle through it and report their fingerprint as a
        // sighting, so a changed key is marked here as everywhere else.
        val peopleGate = rememberFriendGate()

        // Reactive favorite computation for all peers
        val peerFavoriteStates = remember(favoritePeers, peerFingerprints, connectedPeers) {
            connectedPeers.associateWith { peerID ->
                val fingerprint = peerFingerprints[peerID]
                if (fingerprint != null) favoritePeers.contains(fingerprint) else viewModel.isFavorite(peerID)
            }
        }

        // Same "they favorited us" signal the private-chat header uses for orange outline stars.
        val peerTheyFavoritedUsStates = remember(peerFavoritedUs, peerFingerprints, connectedPeers) {
            connectedPeers.associateWith { peerID ->
                val fingerprint = peerFingerprints[peerID]
                if (fingerprint != null && peerFavoritedUs.contains(fingerprint)) {
                    true
                } else {
                    try {
                        FavoritesPersistenceService.shared.getFavoriteStatus(peerID)?.theyFavoritedUs == true
                    } catch (_: Exception) {
                        false
                    }
                }
            }
        }

        val peerVerifiedStates = remember(verifiedFingerprints, peerFingerprints, connectedPeers) {
            connectedPeers.associateWith { peerID ->
                viewModel.isPeerVerified(peerID, verifiedFingerprints)
            }
        }

        // Build mapping of connected peerID -> Noise key hex to unify with offline favorites.
        val noiseHexByPeerID: Map<String, String> = connectedPeers.associateWith { pid ->
            try {
                viewModel.getMeshPeerInfo(pid)?.noisePublicKey?.hexEncodedString()
                    ?: identityStateManager.getCachedNoiseKey(pid)
            } catch (_: Exception) { null }
        }.filterValues { it != null }.mapValues { it.value!! }

        val nostrHexByPeerID: Map<String, String> = connectedPeers.associateWith { pid ->
            try {
                FavoritesPersistenceService.shared
                    .findNostrPubkeyForPeerID(pid)
                    ?.let { ContactIdentityResolver.nostrPubkeyHex(it) }
            } catch (_: Exception) { null }
        }.filterValues { it != null }.mapValues { it.value!! }

        val connectedNoiseHexes = noiseHexByPeerID.values.map { it.lowercase() }.toSet()
        val connectedNostrHexes = nostrHexByPeerID.values.map { it.lowercase() }.toSet()

        fun isFavoriteMappedToConnected(favorite: FavoriteRelationship): Boolean {
            val noiseHex = ContactIdentityResolver.noiseKeyHex(favorite.peerNoisePublicKey).lowercase()
            if (connectedNoiseHexes.contains(noiseHex)) return true

            val nostrHex = favorite.peerNostrPublicKey
                ?.let { ContactIdentityResolver.nostrPubkeyHex(it) }
                ?.lowercase()
            return nostrHex != null && connectedNostrHexes.contains(nostrHex)
        }

        Log.d("SidebarComponents", "Recomposing with ${favoritePeers.size} favorites, peer states: $peerFavoriteStates")

        // Smart sorting: unread DMs first, then by most recent DM, then favorites, then alphabetical
        val sortedPeers = connectedPeers.sortedWith(
            compareBy<String> { !hasUnreadPrivateMessages.contains(it) } // Unread DM senders first
            .thenByDescending { privateChats[it]?.maxByOrNull { msg -> msg.timestamp }?.timestamp?.time ?: 0L } // Most recent DM (convert Date to Long)
            .thenBy { !(peerFavoriteStates[it] ?: false) } // Favorites first
            .thenBy { (if (it == nickname) "You" else (peerNicknames[it] ?: it)).lowercase() } // Alphabetical
        )
        
        // Build a map of base name counts across all people shown in the list (connected + offline + nostr)
        // Helper to compute display name used for a given key
        fun computeDisplayNameForPeerId(key: String): String {
            return if (key == nickname) "You" else (peerNicknames[key] ?: (privateChats[key]?.lastOrNull()?.sender ?: key.take(12)))
        }

        val baseNameCounts = mutableMapOf<String, Int>()

        // Connected peers
        sortedPeers.forEach { pid ->
            val dn = computeDisplayNameForPeerId(pid)
            val (b, _) = splitSuffix(dn)
            if (b != "You") baseNameCounts[b] = (baseNameCounts[b] ?: 0) + 1
        }

        // Offline favorites (exclude ones mapped to connected)
        val offlineFavorites = FavoritesPersistenceService.shared.getOurFavorites()
        offlineFavorites.forEach { fav ->
            val favPeerID = ContactIdentityResolver.noiseKeyHex(fav.peerNoisePublicKey)
            if (
                favPeerID.lowercase() !in excludedIdentityAliases &&
                !isFavoriteMappedToConnected(fav)
            ) {
                val dn = peerNicknames[favPeerID] ?: fav.peerNickname
                val (b, _) = splitSuffix(dn)
                if (b != "You") baseNameCounts[b] = (baseNameCounts[b] ?: 0) + 1
            }
        }

        // Every row this card will show, in final order, so the animated list can key on identity
        // and animate reordering. Offline favourites are appended after the connected peers.
        // Collected once for the whole card rather than once per row.
        val directMap by viewModel.peerDirect.collectAsStateWithLifecycle()

        val offlineFavoriteRows = offlineFavorites.filterNot { favorite ->
            val favoriteNoiseKey = ContactIdentityResolver.noiseKeyHex(
                favorite.peerNoisePublicKey
            )
            favoriteNoiseKey.lowercase() in excludedIdentityAliases ||
                isFavoriteMappedToConnected(favorite)
        }
        val rowKeys: List<String> = sortedPeers +
            offlineFavoriteRows.map { ContactIdentityResolver.noiseKeyHex(it.peerNoisePublicKey) }

        AnimatedRowColumn(items = rowKeys, key = { it }) { rowIndex, rowKey ->
        Column {
        if (rowIndex > 0) SheetCardDivider()
        val connectedPeerForRow = sortedPeers.firstOrNull { it == rowKey }
        if (connectedPeerForRow != null) {
            val peerID = connectedPeerForRow
            val conversationID = ContactDirectory.canonicalConversationId(peerID)
            val isFavorite = peerFavoriteStates[peerID] ?: false
            val theyFavoritedUs = peerTheyFavoritedUsStates[peerID] ?: false
            val isVerified = peerVerifiedStates[peerID] ?: false
            // fingerprint and favorite relationship resolution not needed here; UI will show Nostr globe for appended offline favorites below

            val noiseHex = noiseHexByPeerID[peerID]
            val meshUnread = hasUnreadPrivateMessages.contains(conversationID) || hasUnreadPrivateMessages.contains(peerID)
            val nostrUnread = if (noiseHex != null) hasUnreadPrivateMessages.contains(noiseHex) else false
            val combinedHasUnread = meshUnread || nostrUnread
            val combinedUnreadCount = (
                privateChats[conversationID]?.count { msg -> msg.sender != nickname && meshUnread } ?: 0
            ) + (
                if (noiseHex != null) privateChats[noiseHex]?.count { msg -> msg.sender != nickname && nostrUnread } ?: 0 else 0
            )

            val displayName = if (peerID == nickname) "You" else (peerNicknames[peerID] ?: (privateChats[peerID]?.lastOrNull()?.sender ?: peerID.take(12)))
            val (bName, _) = splitSuffix(displayName)
            val showHash = (baseNameCounts[bName] ?: 0) > 1

            val rowFingerprint = peerFingerprints[peerID]
            val fingerprintChanged = remember(peerID, rowFingerprint, displayName) {
                val handle = peopleGate.gateHandleFor(
                    listOfNotNull(peerNicknames[peerID], displayName, peerID)
                )
                if (peopleGate == null || handle == null) {
                    false
                } else if (rowFingerprint != null) {
                    peopleGate.observeFingerprint(handle, rowFingerprint) ==
                        FingerprintTrust.CHANGED
                } else {
                    peopleGate.fingerprintTrust(handle) == FingerprintTrust.CHANGED
                }
            }

            val isDirectLive = directMap[peerID] ?: try { viewModel.getMeshPeerInfo(peerID)?.isDirectConnection == true } catch (_: Exception) { false }
            PeerItem(
                peerID = peerID,
                displayName = displayName,
                isDirect = isDirectLive,
                isWifiAware = peerID in wifiAwarePeerIDs,
                isConnected = true,
                isSelected = conversationID == selectedPrivatePeer || peerID == selectedPrivatePeer,
                isFavorite = isFavorite,
                theyFavoritedUs = theyFavoritedUs,
                isVerified = isVerified,
                colorScheme = colorScheme,
                viewModel = viewModel,
                onItemClick = { onPrivateChatStart(peerID) },
                unreadCount = if (combinedUnreadCount > 0) combinedUnreadCount else if (combinedHasUnread) 1 else 0,
                showNostrGlobe = false,
                showHashSuffix = showHash,
                fingerprintChanged = fingerprintChanged
            )
        } else {
            // Offline favourite: still worth showing, reachable over Nostr.
            val fav = offlineFavoriteRows.first {
                ContactIdentityResolver.noiseKeyHex(it.peerNoisePublicKey) == rowKey
            }
            val favPeerID = rowKey

            val nostrConvKey: String? = try {
                FavoritesPersistenceService.shared.findNostrPubkey(fav.peerNoisePublicKey)
                    ?.let { ContactIdentityResolver.nostrAliasForPubkey(it) }
            } catch (_: Exception) { null }

            val conversationID = ContactDirectory.canonicalConversationId(favPeerID)
            val hasUnread = hasUnreadPrivateMessages.contains(conversationID) ||
                hasUnreadPrivateMessages.contains(favPeerID) ||
                (nostrConvKey != null && hasUnreadPrivateMessages.contains(nostrConvKey))

            val mappedConnectedPeerID = noiseHexByPeerID.entries.firstOrNull { it.value.equals(favPeerID, ignoreCase = true) }?.key
            val dn = peerNicknames[favPeerID] ?: fav.peerNickname
            val (bName, _) = splitSuffix(dn)
            val showHash = (baseNameCounts[bName] ?: 0) > 1

            val favFingerprint = remember(fav.peerNoisePublicKey) {
                runCatching {
                    ContactIdentityResolver.fingerprintHex(fav.peerNoisePublicKey)
                }.getOrNull()
            }
            val fingerprintChanged = remember(favPeerID, favFingerprint, dn) {
                val handle = peopleGate.gateHandleFor(listOf(dn, favPeerID))
                if (peopleGate == null || handle == null) {
                    false
                } else if (favFingerprint != null) {
                    peopleGate.observeFingerprint(handle, favFingerprint) ==
                        FingerprintTrust.CHANGED
                } else {
                    peopleGate.fingerprintTrust(handle) == FingerprintTrust.CHANGED
                }
            }

            val isVerified = viewModel.isNoisePublicKeyVerified(fav.peerNoisePublicKey, verifiedFingerprints)

            val unreadCount = (
                privateChats[conversationID]?.count { msg -> msg.sender != nickname && hasUnreadPrivateMessages.contains(conversationID) } ?: 0
            ) + (
                if (nostrConvKey != null) privateChats[nostrConvKey]?.count { msg -> msg.sender != nickname && hasUnreadPrivateMessages.contains(nostrConvKey) } ?: 0 else 0
            )

            PeerItem(
                peerID = favPeerID,
                displayName = dn,
                isDirect = false,
                isConnected = false,
                isSelected = conversationID == selectedPrivatePeer || (mappedConnectedPeerID ?: favPeerID) == selectedPrivatePeer,
                isFavorite = true,
                theyFavoritedUs = fav.theyFavoritedUs,
                isVerified = isVerified,
                colorScheme = colorScheme,
                viewModel = viewModel,
                onItemClick = { onPrivateChatStart(mappedConnectedPeerID ?: favPeerID) },
                unreadCount = if (unreadCount > 0) unreadCount else if (hasUnread) 1 else 0,
                showNostrGlobe = (fav.isMutual && fav.peerNostrPublicKey != null),
                showHashSuffix = showHash,
                fingerprintChanged = fingerprintChanged
            )
        }
        }
        }
            }
        }

    }
}

@Composable
internal fun ConversationSectionStatus(
    icon: @Composable () -> Unit,
    text: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AboutHorizontalPadding)
            .padding(top = 10.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = AboutCardShape,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            icon()
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = BitchatFontFamily
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

    }
}

@Composable
internal fun ConversationGroupLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AboutHorizontalPadding + 4.dp)
            .padding(top = 18.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelMedium.copy(
            fontFamily = BitchatFontFamily,
            fontWeight = FontWeight.SemiBold
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalMaterial3Api::class)
/**
 * The identity facts a conversation carries: its fingerprint, its favourite
 * relationship, and the three booleans the row renders. Resolved in exactly
 * one place — the conversation row and the Chats-home Favourites filter must
 * never disagree about what a favourite is.
 */
internal class ConversationIdentityState(
    val fingerprint: String?,
    val favoriteRelationship: FavoriteRelationship?,
    val isFavorite: Boolean,
    val theyFavoritedUs: Boolean,
    val isVerified: Boolean
)

internal fun ConversationSummary.resolveIdentityState(
    favoritePeers: Set<String>,
    peerFavoritedUs: Set<String>,
    peerFingerprints: Map<String, String>,
    verifiedFingerprints: Set<String>,
    isFavoriteFallback: (String) -> Boolean
): ConversationIdentityState {
    val favoriteTargetID = connectedPeerID ?: conversationID
    val favoriteRelationship = identityAliases
        .asSequence()
        .mapNotNull { alias ->
            runCatching {
                FavoritesPersistenceService.shared.getFavoriteStatus(alias)
            }.getOrNull()
        }
        .firstOrNull()
    val fingerprint = connectedPeerID
        ?.let(peerFingerprints::get)
        ?: identityAliases
            .asSequence()
            .mapNotNull(peerFingerprints::get)
            .firstOrNull()
        ?: ContactIdentityResolver.fingerprintFromContactConversationId(
            conversationID
        )
        ?: favoriteRelationship?.peerNoisePublicKey?.let {
            ContactIdentityResolver.fingerprintHex(it)
        }
    val isFavorite = if (fingerprint != null) {
        fingerprint in favoritePeers
    } else {
        isFavoriteFallback(favoriteTargetID)
    }
    val theyFavoritedUs =
        (fingerprint != null && fingerprint in peerFavoritedUs) ||
            favoriteRelationship?.theyFavoritedUs == true
    val isVerified = fingerprint != null && fingerprint in verifiedFingerprints
    return ConversationIdentityState(
        fingerprint = fingerprint,
        favoriteRelationship = favoriteRelationship,
        isFavorite = isFavorite,
        theyFavoritedUs = theyFavoritedUs,
        isVerified = isVerified
    )
}

@Composable
internal fun ConversationSwipeItem(
    conversation: ConversationSummary,
    directPeerIdentityIDs: Set<String>,
    wifiAwareIdentityIDs: Set<String>,
    viewModel: ChatViewModel,
    onPrivateChatStart: (String) -> Unit,
    onDeleteRequested: (ConversationSummary) -> Unit,
    onReadStateRequested: (ConversationSummary, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    // Presence seam: null derives the presence from the summary
    // (see ConversationSummary.peerPresence); tests and future presence
    // sources pass an explicit value.
    presenceOverride: PeerPresence? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val hapticFeedback = LocalHapticFeedback.current
    val deleteDescription = stringResource(R.string.delete_conversation_action)
    val favoritePeers by viewModel.favoritePeers.collectAsStateWithLifecycle()
    val peerFavoritedUs by viewModel.peerFavoritedUs.collectAsStateWithLifecycle()
    val peerFingerprints by viewModel.peerFingerprints.collectAsStateWithLifecycle()
    val verifiedFingerprints by viewModel.verifiedFingerprints.collectAsStateWithLifecycle()
    val identityState = remember(
        conversation.identityAliases,
        favoritePeers,
        peerFavoritedUs
    ) {
        conversation.resolveIdentityState(
            favoritePeers = favoritePeers,
            peerFavoritedUs = peerFavoritedUs,
            peerFingerprints = peerFingerprints,
            verifiedFingerprints = verifiedFingerprints,
            isFavoriteFallback = viewModel::isFavorite
        )
    }
    val isFavorite = identityState.isFavorite
    val theyFavoritedUs = identityState.theyFavoritedUs
    val isVerified = identityState.isVerified
    // Fingerprint pinning for the row: the conversation's resolved
    // fingerprint is a sighting of its handle, so it goes through the
    // gate's observation point; an unacknowledged difference against
    // the pin marks the row, fail-closed, until the user re-pins from
    // the conversation itself.
    val rowPinGate = rememberFriendGate()
    val fingerprintChanged = remember(
        identityState.fingerprint,
        conversation.identityAliases,
        conversation.displayName,
        conversation.conversationID
    ) {
        val handle = rowPinGate.gateHandleFor(
            conversation.identityAliases + conversation.displayName +
                conversation.conversationID
        )
        if (rowPinGate == null || handle == null) {
            false
        } else if (identityState.fingerprint != null) {
            rowPinGate.observeFingerprint(handle, identityState.fingerprint) ==
                FingerprintTrust.CHANGED
        } else {
            rowPinGate.fingerprintTrust(handle) == FingerprintTrust.CHANGED
        }
    }
    val dismissState = rememberSwipeToDismissBoxState()
    val swipeScope = rememberCoroutineScope()
    val shape = RoundedCornerShape(18.dp)

    // Act only once the swipe has settled at a dismissed anchor (finger lifted, fling done),
    // then spring the row back. Keying an effect on `currentValue` instead fires mid-drag as
    // soon as the row passes the halfway point; the reset animation then loses to the still
    // active drag and the row stays stuck in the dismissed position.
    val onSwipeDismissed: (SwipeToDismissBoxValue) -> Unit = { direction ->
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                onReadStateRequested(conversation, conversation.unreadCount > 0)
            }

            SwipeToDismissBoxValue.EndToStart -> {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                onDeleteRequested(conversation)
            }

            SwipeToDismissBoxValue.Settled -> Unit
        }
        swipeScope.launch { dismissState.reset() }
    }

    // BitsMsg v3: every conversation is its own free-standing card with a
    // visible gap from its neighbours — not a row inside one grouped card.
    // v0.5: hairline border instead of shadow, matching the home card family.
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        color = colorScheme.surface,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        SwipeToDismissBox(
            modifier = Modifier.clip(shape),
            state = dismissState,
                enableDismissFromStartToEnd = true,
                enableDismissFromEndToStart = true,
                onDismiss = onSwipeDismissed,
                backgroundContent = restGatedBackground@{
                    // Rest state: draw nothing. The foreground row is
                    // transparent (the card shell is this Surface), so an
                    // always-drawn background would show through at rest —
                    // the red delete wash over every resting row. The
                    // background only exists while a swipe is in flight.
                    if (dismissState.dismissDirection == SwipeToDismissBoxValue.Settled) {
                        return@restGatedBackground
                    }
                    val markRead = conversation.unreadCount > 0
                    val startToEnd =
                        dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (startToEnd) {
                                    colorScheme.secondaryContainer
                                } else {
                                    colorScheme.errorContainer
                                }
                            )
                            .padding(horizontal = SheetRowHorizontal),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (startToEnd) {
                            Arrangement.Start
                        } else {
                            Arrangement.End
                        }
                    ) {
                        Icon(
                            imageVector = if (startToEnd) {
                                if (markRead) Icons.Outlined.MarkEmailRead
                                else Icons.Outlined.MarkEmailUnread
                            } else {
                                Icons.Outlined.Delete
                            },
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (startToEnd) {
                                stringResource(
                                    if (markRead) R.string.mark_read else R.string.mark_unread
                                )
                            } else {
                                stringResource(R.string.delete)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = BitchatFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            ) {
                ConversationRow(
                    conversation = conversation,
                    directPeerIdentityIDs = directPeerIdentityIDs,
                    wifiAwareIdentityIDs = wifiAwareIdentityIDs,
                    viewModel = viewModel,
                    isFavorite = isFavorite,
                    theyFavoritedUs = theyFavoritedUs,
                    isVerified = isVerified,
                    fingerprintChanged = fingerprintChanged,
                    deleteDescription = deleteDescription,
                    presenceOverride = presenceOverride,
                    onClick = { onPrivateChatStart(conversation.conversationID) },
                    onTogglePinned = {
                        viewModel.toggleConversationPinned(conversation.conversationID)
                    },
                    onToggleMuted = {
                        viewModel.toggleConversationMuted(conversation.conversationID)
                    },
                    onReadStateRequested = {
                        onReadStateRequested(conversation, conversation.unreadCount > 0)
                    },
                    onDeleteRequested = { onDeleteRequested(conversation) }
                )
            }
    }
}

@Composable
private fun ConversationRow(
    conversation: ConversationSummary,
    directPeerIdentityIDs: Set<String>,
    wifiAwareIdentityIDs: Set<String>,
    viewModel: ChatViewModel,
    isFavorite: Boolean,
    theyFavoritedUs: Boolean,
    isVerified: Boolean,
    deleteDescription: String,
    fingerprintChanged: Boolean = false,
    presenceOverride: PeerPresence? = null,
    onClick: () -> Unit,
    onTogglePinned: () -> Unit,
    onToggleMuted: () -> Unit,
    onReadStateRequested: () -> Unit,
    onDeleteRequested: () -> Unit
) {
    val palette = LocalBitchatPalette.current
    val colorScheme = MaterialTheme.colorScheme
    var showActions by remember { mutableStateOf(false) }
    val liveIdentityIDs = conversation.identityAliases +
        listOfNotNull(conversation.connectedPeerID?.lowercase())
    val isWifiAware = liveIdentityIDs.any(wifiAwareIdentityIDs::contains)
    val isDirect = liveIdentityIDs.any(directPeerIdentityIDs::contains) ||
        conversation.connectedPeerID?.let { peerID ->
            runCatching {
                viewModel.getMeshPeerInfo(peerID)?.isDirectConnection == true
            }.getOrDefault(false)
        } == true
    val connectionDescription = meshConnectionDescription(
        isWifiAware = isWifiAware,
        isDirect = isDirect
    )
    val basePreview = when {
        !conversation.draft.isNullOrBlank() -> stringResource(
            R.string.conversation_draft_preview,
            conversation.draft
        )
        conversation.latestMessageType == BitchatMessageType.Image ->
            stringResource(R.string.notification_sent_image)
        conversation.latestMessageType == BitchatMessageType.Audio ->
            stringResource(R.string.notification_sent_voice)
        conversation.latestMessageType == BitchatMessageType.File ->
            conversation.latestMessagePreview
                .takeIf(String::isNotBlank)
                ?.let { "📎 $it" }
                ?: stringResource(R.string.notification_sent_file)
        else -> conversation.latestMessagePreview.ifBlank { "…" }
    }
    val messagePreview = if (
        conversation.latestMessageIsOutgoing && conversation.draft.isNullOrBlank()
    ) {
        stringResource(R.string.conversation_you_preview, basePreview)
    } else {
        basePreview
    }
    val presenceDescription = when {
        conversation.isConnected -> connectionDescription
        conversation.transport == DirectMessageTransport.NOSTR ->
            stringResource(R.string.offline_reachable_via_nostr)
        else -> stringResource(R.string.offline_not_in_mesh)
    }
    val peerIdentity = conversation.nostrPubkey
        ?.let(viewModel::peerIdentityForNostrPubkey)
        ?: viewModel.peerIdentityForMeshPeer(conversation.conversationID)
    // Two-mode presence (PeerPresence.kt): drives the avatar's online dot,
    // its mode badge and the status strip under the preview.
    val rawPresence = presenceOverride ?: conversation.peerPresence()
    // Presence sharing (contacts/PresenceSharing): the gate's friendship
    // verdict plus the owner's own sharing choice decide how much of
    // this presence the row may show — a friend's mode is named and
    // badged, a stranger keeps only the online light, and the owner's
    // reciprocal choice can mask the mode for everyone. An explicit
    // presenceOverride (render fixtures, future sources) resolves the
    // presence, never the allowance: it passes through the same policy.
    val rowGate = rememberFriendGate()
    val isRowFriend = rowGate.isGateFriend(
        conversation.identityAliases + conversation.displayName +
            conversation.conversationID
    )
    val presenceView = presenceViewFor(rawPresence, isRowFriend)
    val presence = presenceView.presence
    // Offline peers lose their identity colour so they read as inactive at a glance.
    val isOffline = !presence.isOnline
    val assignedColor = if (isOffline) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        colorForPeer(peerIdentity, palette)
    }
    val (baseNameRaw, suffix) = splitSuffix(conversation.displayName)
    val relativeTime by produceState(
        initialValue = conversationRelativeTime(conversation.latestMessageAt),
        conversation.latestMessageAt
    ) {
        while (true) {
            value = conversationRelativeTime(conversation.latestMessageAt)
            delay(DateUtils.MINUTE_IN_MILLIS)
        }
    }
    val unreadDescription = if (conversation.unreadCount > 0) {
        stringResource(R.string.conversation_unread_count, conversation.unreadCount)
    } else {
        stringResource(R.string.conversation_read)
    }
    val pinDescription = stringResource(
        if (conversation.isPinned) R.string.unpin_conversation else R.string.pin_conversation
    )
    val muteDescription = stringResource(
        if (conversation.isMuted) R.string.unmute_conversation else R.string.mute_conversation
    )
    val readActionDescription = stringResource(
        if (conversation.unreadCount > 0) R.string.mark_read else R.string.mark_unread
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The free-standing card shell (surface, shape, shadow) is drawn by
            // ConversationSwipeItem; this row is only the card's content.
            .semantics(mergeDescendants = true) {
                contentDescription = listOf(
                    conversation.displayName,
                    unreadDescription,
                    messagePreview,
                    relativeTime,
                    presenceDescription
                ).joinToString(", ")
                stateDescription = presenceDescription
                customActions = listOf(
                    CustomAccessibilityAction(readActionDescription) {
                        onReadStateRequested()
                        true
                    },
                    CustomAccessibilityAction(pinDescription) {
                        onTogglePinned()
                        true
                    },
                    CustomAccessibilityAction(muteDescription) {
                        onToggleMuted()
                        true
                    },
                    CustomAccessibilityAction(deleteDescription) {
                        onDeleteRequested()
                        true
                    }
                )
            }
            .clickable(onClick = onClick)
            .padding(
                horizontal = SheetRowHorizontal,
                vertical = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The avatar cluster: the plain avatar, the online dot on its
        // bottom-end edge (green while either mode reaches this peer, grey
        // while neither does) and the single mode badge on the bottom-start
        // corner. The dot never carries the mode — the badge does.
        Box {
            PeerAvatar(
                name = baseNameRaw,
                color = assignedColor,
                isFavorite = isFavorite,
                theyFavoritedUs = theyFavoritedUs,
                isVerified = isVerified,
                isOffline = isOffline,
                // WhatsApp chat-row anatomy: the avatar carries the row at
                // ~52dp, level with the two text lines beside it.
                size = 52.dp
            )
            PresenceDot(
                isOnline = presence.isOnline,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
            if (presenceView.modeVisible) {
                PresenceModeBadge(
                    presence = presence,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            // v0.5 messenger layout: the name row carries the time at its end
            // (brand green while unread), the preview row below is one quiet
            // line. The name itself goes neutral — the per-contact tint lives
            // on the avatar now, not on the text, so a list of chats reads as
            // one calm column instead of a rainbow.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = truncateNickname(baseNameRaw),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = BitchatFontFamily,
                        fontWeight = if (conversation.unreadCount > 0) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Medium
                        }
                    ),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (suffix.isNotEmpty()) {
                    Text(
                        text = suffix,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = BitchatFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colorScheme.onSurfaceVariant
                    )
                }
                if (conversation.isPinned) {
                    Icon(
                        Icons.Filled.PushPin,
                        contentDescription = pinDescription,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (conversation.isMuted) {
                    Icon(
                        Icons.Outlined.NotificationsOff,
                        contentDescription = muteDescription,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = BitchatFontFamily,
                        fontWeight = if (conversation.unreadCount > 0) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        }
                    ),
                    color = if (conversation.unreadCount > 0) {
                        colorScheme.primary
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            // WhatsApp anatomy: an outgoing latest message carries its
            // delivery ticks in the preview line (the same DeliveryStatusIcon
            // the bubbles use, driven by the summary's real delivery state)
            // instead of a "You:" prefix. The prefix stays as the fallback
            // when no delivery state exists yet; drafts and incoming
            // previews are unchanged. The semantics description above keeps
            // the "You:" wording either way.
            val previewStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = BitchatFontFamily,
                fontSize = 14.sp,
                fontWeight = if (
                    !conversation.draft.isNullOrBlank() ||
                    conversation.unreadCount > 0
                ) {
                    FontWeight.Medium
                } else {
                    FontWeight.Normal
                }
            )
            val previewColor = when {
                !conversation.draft.isNullOrBlank() ->
                    MaterialTheme.colorScheme.tertiary
                conversation.unreadCount > 0 -> colorScheme.onSurface
                else -> colorScheme.onSurfaceVariant
            }
            val deliveryStatus = conversation.latestDeliveryStatus
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (
                    conversation.latestMessageIsOutgoing &&
                    conversation.draft.isNullOrBlank() &&
                    deliveryStatus != null
                ) {
                    DeliveryStatusIcon(status = deliveryStatus)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = basePreview,
                        style = previewStyle,
                        color = previewColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = messagePreview,
                        style = previewStyle,
                        color = previewColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            // The transparency strip: the dot and the mode in plain words
            // — "via Internet", "via Mesh", "Offline" — or, with the mode
            // masked by the sharing policy, simply "Online".
            Spacer(modifier = Modifier.height(4.dp))
            PresenceStatusStrip(
                presence = presence,
                modeVisible = presenceView.modeVisible
            )
            // The trust strip: while this conversation's fingerprint
            // change is unacknowledged, the row says so in the error
            // colour — the warning follows the conversation into the
            // list, not only into the open chat.
            if (fingerprintChanged) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = colorScheme.error
                    )
                    Text(
                        text = stringResource(
                            R.string.bitseed_fingerprint_changed_short
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = BitchatFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        UnreadBadge(
            count = conversation.unreadCount,
            colorScheme = colorScheme,
            modifier = Modifier.padding(start = 4.dp)
        )

        Box {
            IconButton(
                onClick = { showActions = true },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.conversation_actions),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = showActions,
                onDismissRequest = { showActions = false }
            ) {
                DropdownMenuItem(
                    text = { Text(pinDescription) },
                    leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                    onClick = {
                        showActions = false
                        onTogglePinned()
                    }
                )
                DropdownMenuItem(
                    text = { Text(muteDescription) },
                    leadingIcon = {
                        Icon(Icons.Outlined.NotificationsOff, contentDescription = null)
                    },
                    onClick = {
                        showActions = false
                        onToggleMuted()
                    }
                )
                DropdownMenuItem(
                    text = { Text(readActionDescription) },
                    leadingIcon = {
                        Icon(
                            if (conversation.unreadCount > 0) {
                                Icons.Outlined.MarkEmailRead
                            } else {
                                Icons.Outlined.MarkEmailUnread
                            },
                            contentDescription = null
                        )
                    },
                    onClick = {
                        showActions = false
                        onReadStateRequested()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.delete),
                            color = colorScheme.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = colorScheme.error
                        )
                    },
                    onClick = {
                        showActions = false
                        onDeleteRequested()
                    }
                )
            }
        }
    }
}

private fun conversationRelativeTime(timestamp: Long): String =
    DateUtils.getRelativeTimeSpanString(
        timestamp,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString()

@Composable
private fun PeerItem(
    peerID: String,
    displayName: String,
    isDirect: Boolean,
    isWifiAware: Boolean = false,
    isConnected: Boolean = true,
    isSelected: Boolean,
    isFavorite: Boolean,
    theyFavoritedUs: Boolean = false,
    isVerified: Boolean,
    colorScheme: ColorScheme,
    viewModel: ChatViewModel,
    onItemClick: () -> Unit,
    unreadCount: Int = 0,
    showNostrGlobe: Boolean = false,
    showHashSuffix: Boolean = true,
    fingerprintChanged: Boolean = false
) {
    val currentNickname by viewModel.nickname.collectAsStateWithLifecycle()
    val connectionDescription = meshConnectionDescription(
        isWifiAware = isWifiAware,
        isDirect = isDirect
    )
    // Split display name for hashtag suffix support (iOS-compatible)
    val (baseNameRaw, suffixRaw) = splitSuffix(displayName)
    val baseName = truncateNickname(baseNameRaw)
    val suffix = if (showHashSuffix) suffixRaw else ""
    val isMe = displayName == "You" || peerID == currentNickname

    // Get consistent peer color (iOS-compatible)
    val palette = LocalBitchatPalette.current
    val assignedColor = colorForPeer(
        viewModel.peerIdentityForMeshPeer(peerID),
        palette
    )
    // Offline peers lose their identity colour so they read as inactive at a glance.
    val isOffline = !isConnected && !isMe
    val baseColor = when {
        isMe -> MaterialTheme.colorScheme.tertiary
        isOffline -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> assignedColor
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onItemClick)
            .padding(horizontal = SheetRowHorizontal, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PeerAvatar(
            name = baseNameRaw,
            color = baseColor,
            isFavorite = isFavorite,
            theyFavoritedUs = theyFavoritedUs,
            isVerified = isVerified,
            isOffline = isOffline,
            badge = {
                when {
                    isConnected -> Icon(
                        painter = painterResource(
                            conversationTransportIcon(
                                isReachedOverInternet = false,
                                isWifiAware = isWifiAware,
                                isDirect = isDirect
                            )
                        ),
                        contentDescription = connectionDescription,
                        modifier = Modifier.size(13.dp),
                        tint = colorScheme.primary
                    )

                    showNostrGlobe -> Icon(
                        painter = painterResource(R.drawable.ic_spec_globe),
                        contentDescription = stringResource(R.string.cd_reachable_via_nostr),
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    else -> Icon(
                        imageVector = Icons.Outlined.Circle,
                        contentDescription = stringResource(R.string.cd_offline_favorite),
                        modifier = Modifier.size(11.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = baseName,
                fontFamily = BitchatFontFamily,
                fontSize = 14.sp,
                fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                color = baseColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (suffix.isNotEmpty()) {
                Text(
                    text = suffix,
                    fontFamily = BitchatFontFamily,
                    fontSize = 14.sp,
                    fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                    color = baseColor.copy(alpha = SUFFIX_ALPHA)
                )
            }
        }

        // An unacknowledged fingerprint change follows the peer into
        // the people list too: a warning mark beside the name, in the
        // error colour, until the user re-pins from the conversation.
        if (fingerprintChanged) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = stringResource(
                    R.string.bitseed_fingerprint_changed_short
                ),
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(16.dp),
                tint = colorScheme.error
            )
        }

        UnreadBadge(
            count = unreadCount,
            colorScheme = colorScheme,
            modifier = Modifier.padding(start = 4.dp)
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(SheetRowSelectedDot)
                    .background(colorScheme.primary, CircleShape)
            )
        }
    }
}

@Composable
private fun meshConnectionDescription(
    isWifiAware: Boolean,
    isDirect: Boolean
): String = stringResource(
    when {
        isWifiAware -> R.string.cd_direct_wifi_aware
        isDirect -> R.string.cd_direct_bluetooth
        else -> R.string.cd_routed_mesh
    }
)

/**
 * Reusable unread badge component for both channels and private messages
 */
@Composable
private fun UnreadBadge(
    count: Int,
    colorScheme: ColorScheme,
    modifier: Modifier = Modifier
) {
    // Scale/fade in and out so a badge appearing while the sheet is open is noticed, and one
    // clearing does not just blink away.
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn(tween(BitchatMotion.STANDARD_MS)) +
            scaleIn(
                initialScale = 0.5f,
                animationSpec = tween(BitchatMotion.STANDARD_MS, easing = FastOutSlowInEasing)
            ),
        exit = fadeOut(tween(BitchatMotion.QUICK_MS)) +
            scaleOut(
                targetScale = 0.5f,
                animationSpec = tween(BitchatMotion.QUICK_MS, easing = FastOutSlowInEasing)
            ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .background(
                    // BitsMsg v3: unread counts wear the brand green, not orange.
                    color = colorScheme.primary,
                    shape = RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedCountLabel(
                count = count,
                text = if (count > 99) "99+" else count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = BitchatFontFamily,
                color = Color.White
            )
        }
    }
}

/**
 * Convert RSSI value (dBm) to signal strength percentage (0-100)
 * RSSI typically ranges from -30 (excellent) to -100 (very poor)
 * Maps to 0-100 scale where:
 * - 0-32: No signal (0 bars)
 * - 33-65: Weak (1 bar) 
 * - 66-98: Good (2 bars)
 * - 99-100: Excellent (3 bars)
 */
private fun convertRSSIToSignalStrength(rssi: Int?): Int {
    if (rssi == null) return 0
    
    return when {
        rssi >= -40 -> 100  // Excellent signal
        rssi >= -55 -> 85   // Very good signal  
        rssi >= -70 -> 70   // Good signal
        rssi >= -85 -> 50   // Fair signal
        rssi >= -100 -> 25  // Poor signal
        else -> 0           // Very poor or no signal
    }
}

/**
 * Nested Private Chat Sheet - iOS-style nested bottom sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatSheet(
    isPresented: Boolean,
    peerID: String,
    viewModel: ChatViewModel,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val privateChats by viewModel.privateChats.collectAsStateWithLifecycle()
    val peerNicknames by viewModel.peerNicknames.collectAsStateWithLifecycle()
    val nickname by viewModel.nickname.collectAsStateWithLifecycle()
    val connectedPeers by viewModel.connectedPeers.collectAsStateWithLifecycle()
    val peerDirectMap by viewModel.peerDirect.collectAsStateWithLifecycle()
    val peerSessionStates by viewModel.peerSessionStates.collectAsStateWithLifecycle()
    val favoritePeers by viewModel.favoritePeers.collectAsStateWithLifecycle()
    val peerFavoritedUs by viewModel.peerFavoritedUs.collectAsStateWithLifecycle()
    val peerFingerprints by viewModel.peerFingerprints.collectAsStateWithLifecycle()

    val verifiedFingerprints by viewModel.verifiedFingerprints.collectAsStateWithLifecycle()
    val wifiAwareConnected by com.bitchat.android.wifiaware.WifiAwareController.connectedPeers.collectAsStateWithLifecycle()
    val contactResolution = remember(peerID, connectedPeers, favoritePeers) {
        ContactDirectory.resolve(peerID)
    }
    val activeMeshPeerID = contactResolution.meshPeerID
    val isWifiAware = activeMeshPeerID in wifiAwareConnected.keys || peerID in wifiAwareConnected.keys

    // Start private chat when screen opens
    LaunchedEffect(peerID) {
        viewModel.startPrivateChat(peerID)
    }

    val isNostrPeer = peerID.startsWith("nostr_") || peerID.startsWith("nostr:")
    val favoriteRelationship = remember(peerID, favoritePeers, peerFavoritedUs) {
        try {
            FavoritesPersistenceService.shared.getFavoriteStatus(peerID)
        } catch (_: Exception) {
            null
        }
    }
    val isDirect = activeMeshPeerID?.let { peerDirectMap[it] } == true || peerDirectMap[peerID] == true
    val isConnected = activeMeshPeerID?.let { connectedPeers.contains(it) } == true || connectedPeers.contains(peerID) || isDirect
    val isNostrReachableFavorite =
        !isConnected && favoriteRelationship?.isMutual == true && favoriteRelationship.peerNostrPublicKey != null

    // Two-mode presence for the header, in the chats list's model: the
    // internet lane (a Nostr peer, or a mutual favorite reachable over
    // Nostr) owns the badge over the local lane, and a peer on neither
    // lane is simply offline. Wi-Fi Direct and direct links are local
    // lanes, so they read as Mesh here; the transport glyph in the
    // people list keeps the finer detail.
    val headerPresence = when {
        !(isConnected || isNostrReachableFavorite) -> PeerPresence.OFFLINE
        isNostrPeer || isNostrReachableFavorite -> PeerPresence.INTERNET
        else -> PeerPresence.MESH
    }
    // The lane this conversation's messages travel, for the per-message
    // route labels. Independent of reachability: a queued message to an
    // offline mesh peer still travels via Mesh when it goes.
    val conversationRoute = if (isNostrPeer || isNostrReachableFavorite) {
        MessageRoute.INTERNET
    } else {
        MessageRoute.MESH
    }

    // Compute display name and title text reactively
    val displayName = remember(peerID, peerNicknames, favoriteRelationship) {
        peerNicknames[peerID]
            ?: activeMeshPeerID?.let { peerNicknames[it] }
            ?: contactResolution.displayName
            ?: favoriteRelationship?.peerNickname?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
            ?: viewModel.resolvePeerDisplayNameForFingerprint(peerID)
    }
    val titleText = remember(peerID, peerNicknames, favoriteRelationship) {
        if (isNostrPeer) {
            val gh = GeohashConversationRegistry.get(peerID) ?: "geohash"
            val fullPubkey = GeohashAliasRegistry.get(peerID) ?: ""
            val name = if (fullPubkey.isNotEmpty()) {
                viewModel.geohashViewModel.displayNameForGeohashConversation(fullPubkey, gh)
            } else {
                peerNicknames[peerID] ?: "Unknown"
            }
            "#$gh/@$name"
        } else {
            displayName
        }
    }

    val conversationID = contactResolution.conversationID
    val messages = privateChats[conversationID] ?: privateChats[peerID] ?: emptyList()
    val sessionState = resolveConversationSessionState(
        conversationID = peerID,
        activeMeshPeerID = activeMeshPeerID,
        peerSessionStates = peerSessionStates
    )
    val fingerprint = activeMeshPeerID?.let { peerFingerprints[it] }
        ?: peerFingerprints[peerID]
        ?: ContactIdentityResolver.fingerprintFromContactConversationId(peerID)
    val isFavorite = remember(favoritePeers, fingerprint, peerID, favoriteRelationship) {
        if (fingerprint != null) favoritePeers.contains(fingerprint) else viewModel.isFavorite(peerID)
    }
    val theyFavoritedUs = remember(peerFavoritedUs, fingerprint, favoriteRelationship) {
        (fingerprint != null && peerFavoritedUs.contains(fingerprint)) ||
            favoriteRelationship?.theyFavoritedUs == true
    }

    // Celebrate being favorited: a springy wobble of the header star. Springs rather than
    // keyframed tweens, matching the app's press feedback, so the settle overshoots slightly.
    val starWobbleRotation = remember { Animatable(0f) }
    val starWobbleScale = remember { Animatable(1f) }
    var previousTheyFavoritedUs by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(theyFavoritedUs) {
        val wasFavoritedUs = previousTheyFavoritedUs
        previousTheyFavoritedUs = theyFavoritedUs
        if (theyFavoritedUs && wasFavoritedUs == false) {
            starWobbleRotation.snapTo(-16f)
            starWobbleScale.snapTo(1.35f)
            launch {
                starWobbleRotation.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMedium)
                )
            }
            launch {
                starWobbleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessHigh
                    )
                )
            }
        }
    }

    val isVerified = remember(peerID, verifiedFingerprints) {
        viewModel.isPeerVerified(peerID, verifiedFingerprints)
    }

    // Three-state star: grey outline (no relation), orange outline (they favorited us),
    // filled orange (we favorited them, mutual or not).
    val favoriteStarTint by animateColorAsState(
        targetValue = when {
            isFavorite || theyFavoritedUs -> MaterialTheme.colorScheme.tertiary
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = tween(BitchatMotion.STANDARD_MS, easing = FastOutSlowInEasing),
        label = "favoriteStarTint"
    )
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    // Tapping the privacy pill opens the shared trust details, exactly as
    // on the channel timeline — the pill is a promise, and it explains
    // itself the same way on every surface that carries it.
    var showTrustDetails by remember { mutableStateOf(false) }

    // Presence sharing, applied to this header: the gate decides whether
    // this peer is a friend, the owner's own sharing choice does the
    // rest (reciprocity included — see PresenceSharing). A stranger, or
    // any peer while the owner shares less, keeps the green dot and the
    // word "Online" but never the mode.
    val friendGate = rememberFriendGate()
    val isGateFriend = friendGate.isGateFriend(
        listOfNotNull(displayName, titleText, peerID, activeMeshPeerID)
    )
    val headerView = presenceViewFor(headerPresence, isGateFriend)

    // Fingerprint pinning, applied to this conversation: the sheet is
    // looking at the peer, so the fingerprint it resolves is a real
    // sighting and goes through the gate's observation point — a friend
    // with no pin is pinned to it (first use), and a difference against
    // an existing pin is held as a pending change, never a silent
    // re-pin. While the change is unacknowledged the pill below carries
    // its warning state, the banner names the problem, and the trust
    // dialog offers the one verdict only the user can give.
    var pinStateVersion by remember { mutableStateOf(0) }
    val gateHandle = remember(
        friendGate, displayName, titleText, peerID, activeMeshPeerID
    ) {
        friendGate.gateHandleFor(
            listOfNotNull(displayName, titleText, peerID, activeMeshPeerID)
        )
    }
    val pinTrust = remember(gateHandle, fingerprint, pinStateVersion) {
        if (friendGate == null || gateHandle == null) {
            FingerprintTrust.UNKNOWN
        } else if (fingerprint != null) {
            friendGate.observeFingerprint(gateHandle, fingerprint)
        } else {
            friendGate.fingerprintTrust(gateHandle)
        }
    }
    val fingerprintChanged = pinTrust == FingerprintTrust.CHANGED
    val fingerprintWarning = if (fingerprintChanged && gateHandle != null) {
        val pinned = friendGate?.pinnedFingerprint(gateHandle)
        val pending = friendGate?.pendingFingerprint(gateHandle)
        if (pinned != null && pending != null) {
            FingerprintWarningUi(
                handle = gateHandle,
                pinnedShort = Fingerprints.shortForm(pinned),
                pendingShort = Fingerprints.shortForm(pending)
            )
        } else {
            null
        }
    } else {
        null
    }

    if (isPresented) {
        BitchatBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Spacer(modifier = Modifier.height(ConversationHeaderHeight))

                    HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)

                    // BitsMsg v3 signature element: no-server privacy pill.
                    // While a fingerprint change is unacknowledged the pill
                    // carries its warning state instead of the calm promise,
                    // and the banner under it names the problem outright.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        NoServerPill(
                            onClick = { showTrustDetails = true },
                            warning = fingerprintChanged
                        )
                    }

                    if (fingerprintChanged) {
                        FingerprintChangedBanner(
                            onReview = { showTrustDetails = true },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    // Messages list
                    var forceScrollToBottom by remember { mutableStateOf(false) }
                    var isScrolledUp by remember { mutableStateOf(false) }

                    MessagesList(
                        messages = messages,
                        currentUserNickname = nickname,
                        meshService = viewModel.meshServiceFacade,
                        // Same doodle wallpaper as the main chat thread, so the
                        // two chat surfaces share one background design.
                        modifier = Modifier.weight(1f).bitseedWallpaper(),
                        conversationKey = "dm:$peerID",
                        conversationRoute = conversationRoute,
                        forceScrollToBottom = forceScrollToBottom,
                        onScrolledUpChanged = { isUp -> isScrolledUp = isUp },
                        onNicknameClick = { /* handle mention */ },
                        onMessageLongPress = { /* handle long press */ },
                        onCancelTransfer = { msg -> viewModel.cancelMediaSend(msg.id) },
                        onImageClick = { _, _, _ -> /* handle image click */ }
                    )

                    // Input section. No divider here: ChatInputSection draws its own fade and
                    // hairline.
                    var messageText by remember(peerID) {
                        mutableStateOf(
                            androidx.compose.ui.text.input.TextFieldValue(
                                viewModel.conversationDraft(peerID)
                            )
                        )
                    }

                    ChatInputSection(
                        messageText = messageText,
                        onMessageTextChange = { newText ->
                            messageText = newText
                            viewModel.setConversationDraft(peerID, newText.text)
                            // Do not update the shared suggestion state here: this sheet
                            // renders its own popups as hidden, so an update only leaves
                            // a stale popup behind for the main composer.
                        },
                        onSend = {
                            if (messageText.text.trim().isNotEmpty()) {
                                viewModel.sendPrivateChatSheetMessage(peerID, messageText.text.trim()) { accepted ->
                                    if (accepted) {
                                        messageText =
                                            androidx.compose.ui.text.input.TextFieldValue("")
                                        viewModel.setConversationDraft(peerID, "")
                                        forceScrollToBottom = !forceScrollToBottom
                                    }
                                }
                            }
                        },
                        onSendVoiceNote = { peer, channel, path ->
                            viewModel.sendVoiceNote(peer, channel, path)
                        },
                        onSendImageNote = { peer, channel, path ->
                            viewModel.sendImageNote(peer, channel, path)
                        },
                        onSendFileNote = { peer, channel, path ->
                            viewModel.sendFileNote(peer, channel, path)
                        },
                        recorderFactory = viewModel::createVoiceRecorder,
                        showCommandSuggestions = false,
                        commandSuggestions = emptyList(),
                        showMentionSuggestions = false,
                        mentionSuggestions = emptyList(),
                        onCommandSuggestionClick = { },
                        onMentionSuggestionClick = { },
                        selectedPrivatePeer = peerID,
                        currentChannel = null,
                        nickname = nickname,
                        colorScheme = colorScheme,
                        showMediaButtons = true
                    )
                }

                // Header. Built from the same tokens as the main chat header rather than a
                // TopAppBar, so moving between the timeline and a conversation does not shift the
                // bar's height, insets or type.
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = colorScheme.background
                ) {
                    ConversationHeader(
                        leadingIconRes = conversationTransportIcon(
                            isReachedOverInternet = isNostrPeer || isNostrReachableFavorite,
                            isWifiAware = isWifiAware,
                            isDirect = isDirect
                        ),
                        leadingIconTint = colorScheme.primary,
                        leadingContentDescription = when {
                            isNostrPeer || isNostrReachableFavorite ->
                                stringResource(R.string.cd_nostr_reachable)
                            else -> null
                        },
                        title = titleText,
                        // BitsMsg v3 messenger header: avatar initial plus a
                        // plain status line under the name.
                        avatarText = (displayName ?: titleText)
                            .trim()
                            .trimStart('#', '@')
                            .firstOrNull()
                            ?.uppercase()
                            ?: "#",
                        avatarColor = colorScheme.primary,
                        // Presence under the name, in the chats list's
                        // two-mode language: "Online · via Internet",
                        // "Online · via Mesh", or "Offline" — the Nostr
                        // lane reads as Internet, per the presence model.
                        // Masked by the sharing policy (headerView): the
                        // mode badge and words appear only when this peer
                        // may see — and be seen with — the mode at all.
                        presence = headerView.presence,
                        presenceModeVisible = headerView.modeVisible
                    ) {
                        ConversationHeaderAction(
                            onClick = { viewModel.toggleFavorite(peerID) },
                            contentDescription = if (isFavorite) {
                                stringResource(R.string.cd_remove_favorite)
                            } else {
                                stringResource(R.string.cd_add_favorite)
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isFavorite) {
                                        R.drawable.ic_spec_star_filled
                                    } else {
                                        R.drawable.ic_spec_star
                                    }
                                ),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(HeaderIconSize)
                                    .graphicsLayer {
                                        rotationZ = starWobbleRotation.value
                                        scaleX = starWobbleScale.value
                                        scaleY = starWobbleScale.value
                                    },
                                tint = favoriteStarTint
                            )
                        }

                        if (isVerified) {
                            ConversationHeaderStatus {
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = stringResource(
                                        R.string.fingerprint_verified_label
                                    ),
                                    modifier = Modifier.size(HeaderIconSize),
                                    tint = colorScheme.primary
                                )
                            }
                        }

                        // Keep the lock nearest the close action: from right to left the security
                        // cluster reads close, encryption, verification, then favorite.
                        if (!isNostrPeer && !isNostrReachableFavorite) {
                            ConversationHeaderAction(
                                onClick = { viewModel.showSecurityVerificationSheet() },
                                contentDescription = stringResource(R.string.verify_title)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    NoiseSessionIcon(
                                        sessionState = sessionState,
                                        modifier = Modifier.size(HeaderIconSize)
                                    )
                                }
                            }
                        }

                        val dismiss = LocalSheetDismiss.current
                        CloseButton(onClick = { dismiss?.invoke() ?: onDismiss() })
                    }
                }
            }
        }

        if (showTrustDetails) {
            TrustDetailsDialog(
                onDismiss = { showTrustDetails = false },
                fingerprintWarning = fingerprintWarning,
                onAcceptNewFingerprint = {
                    if (gateHandle != null) {
                        friendGate?.acceptChangedFingerprint(gateHandle)
                        pinStateVersion++
                    }
                }
            )
        }
    }
}
