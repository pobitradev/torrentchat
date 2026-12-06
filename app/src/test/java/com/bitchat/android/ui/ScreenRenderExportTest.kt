package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitchat.android.R
import com.bitchat.android.contacts.FriendGate
import com.bitchat.android.contacts.InMemoryFriendStore
import com.bitchat.android.core.ui.component.button.CloseButton
import com.bitchat.android.model.BitchatMessage
import com.bitchat.android.model.BitchatMessageType
import com.bitchat.android.model.DeliveryStatus
import com.bitchat.android.onboarding.NicknameSetupScreen
import com.bitchat.android.service.MeshServiceHolder
import com.bitchat.android.ui.theme.BitchatTheme
import java.io.File
import java.util.Date
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot proof for design review: renders the REAL BitsMsg screens with
 * the production composables under Robolectric (native graphics) and writes
 * PNGs into `build/reports/tests/bitsmsg-screens/`, a path the existing CI
 * verify job already uploads with its test reports.
 *
 * This is an export, not an assertion suite: every screen renders inside its
 * own try/catch and the outcome is recorded in `index.txt`, so a screen that
 * cannot render in this environment is reported honestly instead of failing
 * the build or being faked. All content is synthetic (project rule: no real
 * names, messages, or identifiers in tests or screenshots).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h900dp")
class ScreenRenderExportTest {

    private val compose = createAndroidComposeRule<ComponentActivity>()

    // Screen selector for the single setContent below: the compose rule sets
    // content on the Activity exactly once per test, so screens switch
    // through state instead of repeated setContent calls (a second
    // setContent throws "ComponentActivity has already set content").
    private var screen by mutableStateOf(0)

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(object : ExternalResource() {
            override fun before() {
                val app = RuntimeEnvironment.getApplication()
                shadowOf(app.packageManager)
                    .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
            }
        })
        .around(compose)

    private val outDir: File
        get() = File(
            System.getProperty("user.dir"),
            "build/reports/tests/bitsmsg-screens"
        )

    // Requests fixtures (Phase 2 slice 4): real FriendGates over the
    // in-memory store, seeded with synthetic handles only — the same
    // gate the production screen reads, never the production store.
    // Two people waiting for an answer, one person asked.
    private val sampleRequestsGate: FriendGate = FriendGate(
        InMemoryFriendStore(),
        ownHandle = { "me42" }
    ).apply {
        receiveRequest("mina7")
        receiveRequest("rafi2")
        sendRequest("kamal4")
    }

    private val sampleEmptyRequestsGate: FriendGate = FriendGate(
        InMemoryFriendStore(),
        ownHandle = { "me42" }
    )

    // Round 11 — condition-gated capture. The fixed 500 ms pump in capture()
    // raced the state-driven recomposition: run 46664778310 drew the PREVIOUS
    // screen for captures 02 and 04 (md5 proved 01==02 and 03==04), even
    // though the whole test took only 4.1 s — waitForIdle() returns while the
    // switch is still in flight, because it can only wait for work that is
    // already scheduled, not for a recomposition whose state-change
    // notification has not been processed yet. So before drawing, wait until
    // the new screen's unique text is present in the COMMITTED semantics
    // tree; that presence proves the new screen composed. Each probe
    // synchronizes (fetchSemanticsNodes -> waitForIdle), which drains the
    // paused main looper and forces a measure/layout pass, so the loop drives
    // the pending recomposition instead of hoping a fixed delay suffices.
    // A probe that throws (e.g. AppNotIdleException from the infinite
    // connection-glow animation) counts as "not yet", never as found.
    // Bounded: 50 rounds x (probe + 100 ms clock + 100 ms looper pump).
    private fun awaitMarker(marker: String): Boolean {
        repeat(50) {
            val found = try {
                compose.onAllNodesWithText(marker, substring = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            } catch (_: Throwable) {
                false
            }
            if (found) return true
            try {
                compose.mainClock.advanceTimeBy(100)
            } catch (_: Throwable) {
                // The looper pump below still makes progress.
            }
            shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)
        }
        return false
    }

    private fun capture(name: String, marker: String, results: MutableList<String>) {
        try {
            // Gate first: draw only after the new screen has actually
            // composed (see awaitMarker). The settle pump below still runs
            // afterwards so the layout traversal finishes before the draw.
            val markerFound = awaitMarker(marker)

            // Advance the frozen test clock so the newly shown screen
            // settles one frame in before capturing.
            compose.mainClock.advanceTimeBy(500)

            // Pump Robolectric's paused main looper so the layout traversal
            // posted by the state change runs before we wait for idle.
            shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)

            try {
                compose.waitForIdle()
            } catch (_: Throwable) {
                // Infinite animations (connection glow) never idle; the frame
                // on screen is still the frame worth capturing.
                shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)
            }

            // Draw the compose root view straight into a bitmap canvas.
            // onRoot().captureToImage() CANNOT work under Robolectric, and
            // no amount of pre-pumping fixes it — proven from the
            // compose-ui-test 1.11.4 sources (round 9 diagnosis): its
            // internal View.forceRedraw posts invalidate() to the paused
            // main looper and then waits 2000 ms in a Thread.sleep loop
            // that never pumps that looper, so the draw never happens and
            // captureToImage always throws "Condition still not satisfied
            // after 2000 ms" (the ONLY waitUntil(2000) in the library; the
            // failing call was never waitForIdle). A direct View.draw
            // needs no Choreographer frame, no PixelCopy and no looper
            // pump: AndroidComposeView.dispatchDraw draws the composition
            // synchronously into whatever canvas it is given, and under
            // @GraphicsMode(NATIVE) that canvas is real Skia, so the
            // bitmap holds real pixels.
            val activity = compose.activity
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val rootView: View = content.getChildAt(0) ?: content
            val width = rootView.width
            val height = rootView.height
            if (width <= 0 || height <= 0) {
                error("compose root not laid out (${width}x${height})")
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            rootView.draw(Canvas(bitmap))
            val file = File(outDir, "$name.png")
            file.outputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            if (markerFound) {
                results += "$name.png OK (${bitmap.width}x${bitmap.height})"
            } else {
                // The PNG is still written as evidence, but it is NOT
                // claimed OK: without the marker the draw may show the
                // previous screen (the round-10 failure mode).
                results += "$name.png FAILED marker missing: '$marker'"
            }
        } catch (t: Throwable) {
            results += "$name.png FAILED ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun showScreen(index: Int, name: String, marker: String, results: MutableList<String>) {
        try {
            screen = index
            capture(name, marker, results)
        } catch (t: Throwable) {
            results += "$name.png FAILED ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    @Test
    fun exportScreens() {
        outDir.mkdirs()
        val results = mutableListOf<String>()
        results += "BitsMsg screen renders — real production composables, synthetic data only."

        // Freeze the test clock: several screens carry infinite animations
        // (connection glow) and waitForIdle would chase them forever, so
        // with the clock auto-advancing it never settles. Frozen, each
        // capture takes the frame at a fixed time.
        // NOTE (round 9): the 2000 ms timeout was never waitForIdle — it
        // was captureToImage's internal forceRedraw (see capture()); the
        // capture now draws the root view straight into a bitmap canvas.
        compose.mainClock.autoAdvance = false

        // View-model screens, attempted with the app's real services.
        val viewModel = try {
            val app = RuntimeEnvironment.getApplication()
            ChatViewModel(
                app,
                MeshServiceHolder.getOrCreate(app),
                MeshServiceHolder.getUnifiedOrCreate(app)
            )
        } catch (t: Throwable) {
            results += "viewmodel UNAVAILABLE ${t.javaClass.simpleName}: ${t.message}"
            null
        }

        // The populated fixtures' contacts are FRIENDS in BitsMsg's model
        // — a private conversation can only exist with an accepted friend
        // at all — so seed the app-level gate the screens read with the
        // same synthetic handles, accepted both ways. Without this, the
        // presence-sharing policy (strangers see online/offline only)
        // would quite correctly mask every mode badge in the fixtures
        // below, and the renders would stop showing the friends' view
        // they exist to review. Synthetic handles only, in the test
        // sandbox's own files directory.
        try {
            val gate = com.bitchat.android.identity.FriendGateProvider.get(
                RuntimeEnvironment.getApplication()
            )
            listOf("rafi", "mina", "tania").forEach { handle ->
                gate.receiveRequest(handle)
                gate.acceptRequest(handle)
            }
        } catch (t: Throwable) {
            results += "friend gate seed UNAVAILABLE ${t.javaClass.simpleName}: ${t.message}"
        }

        // One setContent for the whole test: the rule sets content on the
        // Activity once — a second setContent throws "has already set
        // content". Screens switch through the `screen` state instead.
        compose.setContent {
            // v0.5: the exports are judged as the app's dark face. Robolectric's
            // default uiMode is NOTNIGHT, so the v0.4 exports silently rendered
            // the LIGHT scheme — white cards and dark text on the raw black
            // window background the harness never painted. Force the dark
            // scheme and paint the app background exactly like MainActivity's
            // Scaffold (containerColor = background) so the PNGs show the
            // screens as a user on the dark theme actually sees them.
            BitchatTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (screen) {
                        // 1. Welcome / first-run name step (stateless).
                        0 -> NicknameSetupScreen(
                            modifier = Modifier.fillMaxSize(),
                            currentNickname = "anon1234",
                            onStart = {}
                        )
                        1 -> if (viewModel != null) {
                            ChatsHomeScreen(
                                viewModel = viewModel,
                                onOpenNearby = {},
                                onOpenRequests = {},
                                onShowAppInfo = {},
                                onPanicClear = {},
                                onShowVerification = {}
                            )
                        }
                        2 -> if (viewModel != null) {
                            ProfileScreen(
                                viewModel = viewModel,
                                onShowAppInfo = {},
                                onShowVerification = {},
                                onOpenLocationChannels = {},
                                onOpenNearby = {}
                            )
                        }
                        3 -> if (viewModel != null) {
                            ChatScreen(viewModel = viewModel)
                        }
                        // 5. Shell components: bottom bar + the plain status
                        // line in both of its states.
                        4 -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ConnectionStatusLine(isOnline = true)
                            ConnectionStatusLine(isOnline = false)
                            BitsMsgBottomBar(
                                selected = HomeDestination.Chats,
                                chatsBadgeCount = 2,
                                onSelect = {}
                            )
                        }
                        // 6/7. Populated states (v0.5): the same production
                        // components, fed synthetic sample data that exists
                        // only inside this test — see the builders below.
                        5 -> if (viewModel != null) {
                            // The populated home inside the app shell, so the
                            // review render shows the whole real screen —
                            // bottom bar included (Pobitra, 2026-12-02: the
                            // bare list render hid the menu).
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SampleChatsPopulated(viewModel = viewModel)
                                }
                                BitsMsgBottomBar(
                                    selected = HomeDestination.Chats,
                                    chatsBadgeCount = 7,
                                    onSelect = {}
                                )
                            }
                        }
                        6 -> if (viewModel != null) {
                            SampleChatThread(viewModel = viewModel)
                        }
                        // 8/9. Requests (Phase 2 slice 4): the real
                        // RequestsScreen over the seeded gates above —
                        // populated (waiting + asked) and empty.
                        7 -> RequestsScreen(
                            gate = sampleRequestsGate,
                            onBack = {}
                        )
                        8 -> RequestsScreen(
                            gate = sampleEmptyRequestsGate,
                            onBack = {}
                        )
                        // 10. Group thread (final slice): a channel-style
                        // thread whose incoming messages are NOT private,
                        // so the group anatomy — side avatars at each
                        // sender run, names inside the bubbles — renders.
                        9 -> if (viewModel != null) {
                            SampleGroupThread(viewModel = viewModel)
                        }
                        // 11. Nearby (final slice): the production
                        // sections of the Nearby sheet, composed the
                        // same way SampleChatsPopulated composes the
                        // home — the sheet itself is a modal window the
                        // draw-based harness cannot capture.
                        10 -> if (viewModel != null) {
                            SampleNearby(viewModel = viewModel)
                        }
                        // 12. Presence sharing (final slice): the real
                        // setting card from the Profile screen, composed
                        // on its own so the three-step choice and its
                        // plain-words consequence are reviewable at full
                        // size (on the Profile screen itself it sits
                        // below the fold of a 900dp frame).
                        11 -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                        ) {
                            PresenceVisibilityCard()
                        }
                        else -> Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        // One marker per screen: a plain Text string that exists ONLY on
        // that screen, so its presence in the committed semantics tree proves
        // the switch took effect before the draw. All verified against the
        // production sources (values in bitseed_strings.xml / strings.xml)
        // and checked absent from the previous screen:
        // 01 "What should people call you?" (NicknameSetupScreen title)
        // 02 "No chats yet" (ChatsHomeScreen empty-state title; the home is
        //    rendered in its real default state — fresh view model, no
        //    conversations; "BitsMsg" would NOT work — the welcome splash
        //    header shows it too)
        // 03 "Set your name" (ProfileScreen header, anon-default nickname)
        // 04 "Profile" (the shell bottom bar's Profile tab label — the
        //    app-shell export shows ChatScreen at its Chats destination:
        //    the real home inside the real shell, bottom bar included.
        //    ProfileScreen (03) never renders that literal)
        // 05 "Offline — mesh only" (the status line's offline state, shown
        //    on the components screen; the channel timeline in 04 never
        //    renders that string — its lane line reads "Offline · via Mesh")
        // 06 "The ferry leaves at six" (a sample conversation preview that
        //    exists only in this test's synthetic data)
        // 07 "Signal is back near the river gate" (a sample message body,
        //    likewise test-only)
        // 08 "@mina7" (a seeded incoming request handle, test-only data;
        //    the thread export shows the name "Mina" but never "@mina7")
        // 09 "No friend requests" (the Requests empty-state title; the
        //    populated Requests export never renders it)
        showScreen(0, "01-welcome", "What should people call you?", results)

        if (viewModel != null) {
            showScreen(1, "02-chats-home", "No chats yet", results)
            showScreen(2, "03-profile", "Set your name", results)
            // The app-shell export: ChatScreen at rest — fresh view model,
            // Chats destination, so the export shows the production home
            // inside the production shell WITH the bottom bar (Chats /
            // Profile) that a user actually sees. (Round 13 sent 04 into a
            // channel timeline instead, which hid the bar; the timeline
            // branch is exercised by 07's sample thread.) Unlike run
            // 46676005340's pixel-identical repeat of 02, the shell export
            // now differs from 02 by the bar itself and by the home's new
            // header actions.
            showScreen(3, "04-app-shell", "Profile", results)
        } else {
            results += "02-chats-home.png SKIPPED (no view model)"
            results += "03-profile.png SKIPPED (no view model)"
            results += "04-app-shell.png SKIPPED (no view model)"
        }

        showScreen(4, "05-shell-components", "Offline — mesh only", results)

        if (viewModel != null) {
            showScreen(5, "06-chats-populated", "The ferry leaves at six", results)
            showScreen(6, "07-chat-thread", "Signal is back near the river gate", results)
        } else {
            results += "06-chats-populated.png SKIPPED (no view model)"
            results += "07-chat-thread.png SKIPPED (no view model)"
        }

        // The Requests exports need no view model — the screen reads the
        // gate directly — so they render even when the view model could
        // not be built in this environment.
        showScreen(7, "08-requests-populated", "@mina7", results)
        showScreen(8, "09-requests-empty", "No friend requests", results)

        // Final-slice exports. Markers:
        // 10 "Bring the spare rope from the boathouse" (a sample group
        //    message body, test-only; the 1:1 thread never renders it)
        // 11 "Zoya" (a synthetic nearby peer's nickname, test-only; no
        //    other fixture names her)
        // 12 "Presence sharing" (the setting card's title; the Nearby
        //    sections never render it)
        if (viewModel != null) {
            showScreen(9, "10-group-thread", "Bring the spare rope from the boathouse", results)
            showScreen(10, "11-nearby", "Zoya", results)
        } else {
            results += "10-group-thread.png SKIPPED (no view model)"
            results += "11-nearby.png SKIPPED (no view model)"
        }
        showScreen(11, "12-presence-setting", "Presence sharing", results)

        File(outDir, "index.txt").writeText(results.joinToString("\n"))
    }

    // ------------------------------------------------------------------
    // v0.5 populated renders. The empty states are honest, but a design
    // review also needs the screens as they look in daily use — chat rows
    // with previews, times and unread badges, and a thread with bubbles.
    // The production view model cannot be seeded with conversations from a
    // test (its state is private and store-backed), so these two screens
    // compose the SAME production components ChatsHomeScreen / ChatScreen
    // compose — header, status line, Nearby row, section header,
    // ConversationSwipeItem rows; MessagesList + ChatInputSection —
    // fed with synthetic sample data declared here and nowhere else.
    // ------------------------------------------------------------------

    /** Static mirror of the home's filter chip (the production one is
     *  file-private to ChatsHomeScreen; the sample only needs its face). */
    @Composable
    private fun SampleFilterChip(label: String, selected: Boolean) {
        val colorScheme = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selected) colorScheme.primary else colorScheme.surface,
            border = if (selected) null else BorderStroke(1.dp, colorScheme.outlineVariant)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }

    @Composable
    private fun SampleChatsPopulated(viewModel: ChatViewModel) {
        val colorScheme = MaterialTheme.colorScheme
        val now = System.currentTimeMillis()

        fun summary(
            id: String,
            name: String,
            preview: String,
            unread: Int,
            minutesAgo: Long,
            connected: Boolean,
            outgoing: Boolean = false,
            deliveryStatus: DeliveryStatus? = null,
            transport: DirectMessageTransport = DirectMessageTransport.MESH,
            nostrPubkey: String? = null
        ) = ConversationSummary(
            conversationID = id,
            displayName = name,
            unreadCount = unread,
            latestMessageAt = now - minutesAgo * 60_000L,
            latestActivityOrder = now - minutesAgo * 60_000L,
            latestMessageType = BitchatMessageType.Message,
            latestMessagePreview = preview,
            latestMessageIsOutgoing = outgoing,
            latestDeliveryStatus = deliveryStatus,
            transport = transport,
            nostrPubkey = nostrPubkey,
            identityAliases = setOf(id.lowercase()),
            isConnected = connected,
            connectedPeerID = if (connected) id else null
        )

        val online = listOf(
            summary(
                "c0ffee254a01b301", "Rafi",
                "The ferry leaves at six, don't be late",
                unread = 2, minutesAgo = 5, connected = true
            ),
            summary(
                "c0ffee254a01b302", "Mina",
                "Sent you the list for tomorrow",
                unread = 0, minutesAgo = 47, connected = true, outgoing = true,
                // Outgoing with a real delivered state, so the row draws the
                // production delivery ticks instead of the "You:" fallback.
                deliveryStatus = DeliveryStatus.Delivered(
                    to = "Mina",
                    at = Date(now - 47 * 60_000L)
                ),
                // Internet lane only: a live Nostr conversation resolves to
                // the Internet presence lane on its own (see peerPresence).
                transport = DirectMessageTransport.NOSTR,
                nostrPubkey = "a".repeat(64)
            ),
            summary(
                "c0ffee254a01b303", "Tania",
                "See you at the boathouse",
                unread = 0, minutesAgo = 180, connected = true, outgoing = true,
                // Read state: both ticks render in the accent colour.
                deliveryStatus = DeliveryStatus.Read(
                    by = "Tania",
                    at = Date(now - 180 * 60_000L)
                )
            )
        )
        val offline = listOf(
            summary(
                "c0ffee254a01b304", "Kamal",
                "Network was down all evening",
                unread = 5, minutesAgo = 1_500, connected = false,
                transport = DirectMessageTransport.NOSTR,
                nostrPubkey = "b".repeat(64)
            ),
            summary(
                "c0ffee254a01b305", "Nusrat",
                "Ok, done",
                unread = 0, minutesAgo = 2_880, connected = false
            )
        )

        // Presence fixtures: Rafi resolves to Mesh from his summary alone
        // (mesh transport, live) and Mina to Internet (Nostr transport,
        // live). Tania stands for the contact BOTH modes reach: a summary
        // cannot express that today, so she rides the presenceOverride
        // seam — and per the priority rule the Internet badge wins, since
        // Internet is the most stable mode. Kamal and Nusrat are offline.
        val presenceOverrides = mapOf(
            "c0ffee254a01b303" to PeerPresence.INTERNET
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // The Chats home header row, as ChatsHomeScreen composes it.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandLogoTile()
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {}) {
                    Icon(
                        imageVector = Icons.Outlined.QrCode,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {}) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant
                    )
                }
            }
            // The pill search + filter chips, as ChatsHomeScreen composes
            // them (static mirror — the sample list is not query-driven).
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
                        tint = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.bitseed_search_chats_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SampleFilterChip(
                    label = stringResource(R.string.bitseed_filter_all),
                    selected = true
                )
                SampleFilterChip(
                    label = stringResource(R.string.bitseed_filter_unread),
                    selected = false
                )
                SampleFilterChip(
                    label = stringResource(R.string.bitseed_filter_favorites),
                    selected = false
                )
            }
            ConnectionStatusLine(
                isOnline = true,
                modifier = Modifier.padding(
                    start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp
                )
            )
            OnlineNowRow(
                conversations = online,
                viewModel = viewModel,
                onOpenConversation = {},
                presenceFor = { conversation ->
                    presenceOverrides[conversation.conversationID]
                        ?: conversation.peerPresence()
                },
                modifier = Modifier.padding(bottom = 10.dp)
            )
            NearbyRoomCard(
                onClick = {},
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
            SheetIconSectionHeader(
                iconRes = R.drawable.ic_spec_envelope,
                title = stringResource(R.string.conversations),
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
            )
            // One single list in recency order, mirroring production:
            // no Online/Offline group labels. The online fixtures are
            // the most recent, so online + offline is already the
            // recency order the home list would show.
            (online + offline).forEach { conversation ->
                ConversationSwipeItem(
                    conversation = conversation,
                    directPeerIdentityIDs = emptySet(),
                    wifiAwareIdentityIDs = emptySet(),
                    viewModel = viewModel,
                    onPrivateChatStart = {},
                    onDeleteRequested = {},
                    onReadStateRequested = { _, _ -> },
                    presenceOverride = presenceOverrides[conversation.conversationID]
                )
            }
            Spacer(modifier = Modifier.padding(bottom = 24.dp))
        }
    }

    @Composable
    private fun SampleChatThread(viewModel: ChatViewModel) {
        val colorScheme = MaterialTheme.colorScheme
        val nickname = viewModel.nickname.value
        val now = System.currentTimeMillis()

        fun msg(
            sender: String,
            content: String,
            minutesAgo: Long,
            id: String? = null,
            nostrPubkey: String? = null,
            deliveryStatus: DeliveryStatus? = null
        ) = BitchatMessage(
            id = id ?: java.util.UUID.randomUUID().toString().uppercase(),
            sender = sender,
            content = content,
            timestamp = Date(now - minutesAgo * 60_000L),
            isPrivate = true,
            senderNostrPubkey = nostrPubkey,
            deliveryStatus = deliveryStatus
        )

        // A 1:1 private conversation with Mina, who is online via Internet.
        // Her messages carry her Nostr pubkey — the internet lane's own
        // evidence — and the user's carry real delivery states so the
        // ticks render. The conversation spans two days so the day
        // separator shows. One of her messages rides the route-override
        // seam as "via Internet · Torrent": the torrent lane has no
        // transport behind it yet, so the seam is the only honest way to
        // state that route today.
        val minaPubkey = "a".repeat(64)
        val torrentMessageId = "render-torrent-message"
        val messages = listOf(
            msg("Mina", "Signal is back near the river gate", 1_505, nostrPubkey = minaPubkey),
            msg(
                nickname, "Good — the clinic run is back on then", 1_500,
                deliveryStatus = DeliveryStatus.Delivered(
                    to = "Mina",
                    at = Date(now - 1_500 * 60_000L)
                )
            ),
            msg("Mina", "Morning! Two boats are crossing today", 32, nostrPubkey = minaPubkey),
            msg(
                "Mina", "Sending you the harbour chart for the school run", 30,
                id = torrentMessageId, nostrPubkey = minaPubkey
            ),
            msg(
                nickname, "Perfect — I have three letters for the clinic", 18,
                deliveryStatus = DeliveryStatus.Read(
                    by = "Mina",
                    at = Date(now - 18 * 60_000L)
                )
            ),
            msg(
                nickname, "And one parcel for the school", 17,
                deliveryStatus = DeliveryStatus.Read(
                    by = "Mina",
                    at = Date(now - 17 * 60_000L)
                )
            ),
            msg("Mina", "Leave them with me before noon", 9, nostrPubkey = minaPubkey)
        )

        // The thread as PrivateChatSheet composes it: the presence header
        // over a column of privacy pill, message list and composer.
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.height(ConversationHeaderHeight))
                // No divider here: ConversationHeader now draws its own
                // bottom hairline.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    NoServerPill()
                }
                MessagesList(
                    messages = messages,
                    currentUserNickname = nickname,
                    meshService = viewModel.meshServiceFacade,
                    // The thread backdrop, mirroring the production thread
                    // (ChatScreen.kt and the private chat sheet both carry
                    // .bitseedWallpaper() on this same call). The render
                    // composes this list directly, so without it the
                    // wallpaper never reached the screenshot.
                    modifier = Modifier.weight(1f).bitseedWallpaper(),
                    conversationKey = "render-thread",
                    conversationRoute = MessageRoute.INTERNET,
                    routeOverrides = mapOf(
                        torrentMessageId to MessageRoute.INTERNET_TORRENT
                    )
                )
                ChatInputSection(
                    messageText = TextFieldValue(""),
                    onMessageTextChange = {},
                    onSend = {},
                    onSendVoiceNote = { _, _, _ -> },
                    onSendImageNote = { _, _, _ -> },
                    onSendFileNote = { _, _, _ -> },
                    showCommandSuggestions = false,
                    commandSuggestions = emptyList(),
                    showMentionSuggestions = false,
                    mentionSuggestions = emptyList(),
                    onCommandSuggestionClick = {},
                    onMentionSuggestionClick = {},
                    selectedPrivatePeer = "Mina",
                    currentChannel = null,
                    nickname = nickname,
                    colorScheme = colorScheme,
                    showMediaButtons = true,
                    recorderFactory = viewModel::createVoiceRecorder
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.TopCenter),
                color = colorScheme.background
            ) {
                ConversationHeader(
                    leadingIconRes = R.drawable.ic_spec_globe,
                    leadingIconTint = colorScheme.primary,
                    title = "Mina",
                    avatarText = "M",
                    avatarColor = colorScheme.primary,
                    presence = PeerPresence.INTERNET
                ) {
                    ConversationHeaderAction(
                        onClick = {},
                        contentDescription = null
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_spec_star),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = colorScheme.onSurfaceVariant
                        )
                    }
                    CloseButton(onClick = {})
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Final-slice populated renders: the group thread and the Nearby
    // sheet's sections. Same rule as the v0.5 samples — production
    // components, synthetic data that exists only inside this test.
    // ------------------------------------------------------------------

    /**
     * A channel-style group thread: the messages are NOT private, which
     * is what makes the thread a group in the production anatomy —
     * incoming bubbles carry the speaker's name inside the first bubble
     * of a run and the speaker's avatar beside it. Three speakers, two
     * of them with two-message runs, plus one own message.
     */
    @Composable
    private fun SampleGroupThread(viewModel: ChatViewModel) {
        val colorScheme = MaterialTheme.colorScheme
        val nickname = viewModel.nickname.value
        val now = System.currentTimeMillis()

        fun msg(sender: String, content: String, minutesAgo: Long) = BitchatMessage(
            id = java.util.UUID.randomUUID().toString().uppercase(),
            sender = sender,
            content = content,
            timestamp = Date(now - minutesAgo * 60_000L),
            isPrivate = false
        )

        val messages = listOf(
            msg("Mina", "The harbour bell just rang twice", 42),
            msg("Mina", "Ferry crew is asking for two more hands", 41),
            msg("Rafi", "I can come after the clinic run", 33),
            msg(nickname, "Count me in for the morning boat", 30),
            msg("Tania", "Bring the spare rope from the boathouse", 12)
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.height(ConversationHeaderHeight))
                MessagesList(
                    messages = messages,
                    currentUserNickname = nickname,
                    meshService = viewModel.meshServiceFacade,
                    modifier = Modifier.weight(1f).bitseedWallpaper(),
                    conversationKey = "render-group-thread",
                    conversationRoute = MessageRoute.MESH
                )
                ChatInputSection(
                    messageText = TextFieldValue(""),
                    onMessageTextChange = {},
                    onSend = {},
                    onSendVoiceNote = { _, _, _ -> },
                    onSendImageNote = { _, _, _ -> },
                    onSendFileNote = { _, _, _ -> },
                    showCommandSuggestions = false,
                    commandSuggestions = emptyList(),
                    showMentionSuggestions = false,
                    mentionSuggestions = emptyList(),
                    onCommandSuggestionClick = {},
                    onMentionSuggestionClick = {},
                    selectedPrivatePeer = null,
                    currentChannel = "harbour",
                    nickname = nickname,
                    colorScheme = colorScheme,
                    showMediaButtons = true,
                    recorderFactory = viewModel::createVoiceRecorder
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.TopCenter),
                color = colorScheme.background
            ) {
                ConversationHeader(
                    leadingIconRes = R.drawable.ic_spec_routed,
                    leadingIconTint = colorScheme.primary,
                    title = "harbour",
                    subtitle = stringResource(R.string.bitseed_mesh_channel),
                    subtitleIconRes = R.drawable.ic_spec_bluetooth
                ) {
                    CloseButton(onClick = {})
                }
            }
        }
    }

    /**
     * The Nearby sheet's own sections — the status line and the people
     * list — with two synthetic peers in range. The sheet itself is a
     * modal window (it slides over the app), which the draw-based
     * harness cannot capture; its content sections are production
     * composables and are rendered exactly as the sheet composes them.
     */
    @Composable
    private fun SampleNearby(viewModel: ChatViewModel) {
        val colorScheme = MaterialTheme.colorScheme
        val nickname = viewModel.nickname.value
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandLogoTile()
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            ConnectionStatusLine(
                isOnline = true,
                modifier = Modifier.padding(
                    start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp
                )
            )
            PeopleSection(
                connectedPeers = listOf("peer-zoya", "peer-rafi"),
                peerNicknames = mapOf(
                    "peer-zoya" to "Zoya",
                    "peer-rafi" to "Rafi"
                ),
                peerRSSI = mapOf("peer-zoya" to -52, "peer-rafi" to -71),
                nickname = nickname,
                colorScheme = colorScheme,
                selectedPrivatePeer = null,
                peopleCount = 2,
                viewModel = viewModel,
                onPrivateChatStart = {}
            )
        }
    }
}
