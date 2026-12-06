package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import com.bitchat.android.contacts.FriendGate
import com.bitchat.android.contacts.InMemoryFriendStore
import com.bitchat.android.ui.theme.BitchatTheme
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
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
 * The Requests screens (08/09), as a gate of their own — not a line in
 * the soft screen export.
 *
 * Why this class exists: the Phase 2 slice-4 exports of these two
 * screens never surfaced in the CI artifacts the design review reads,
 * and the soft export (ScreenRenderExportTest) is deliberately built
 * to report a broken screen instead of failing, so a missing Requests
 * render could stay invisible indefinitely. This test instead ASSERTS:
 * the real RequestsScreen, over a real FriendGate seeded with
 * synthetic handles, must put the waiting handles on screen — and the
 * empty gate must put the empty state on screen — and each state must
 * draw to a real, non-trivial PNG in the same reports directory the
 * export uses. If any of that stops being true, CI goes red here,
 * by design.
 *
 * All content is synthetic (project rule: no real names, messages, or
 * identifiers in tests or screenshots).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h900dp")
class RequestsRenderExportTest {

    private val compose = createAndroidComposeRule<ComponentActivity>()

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

    /** Two people waiting for an answer, one person asked. */
    private fun populatedGate(): FriendGate = FriendGate(
        InMemoryFriendStore(),
        ownHandle = { "me42" }
    ).apply {
        receiveRequest("mina7")
        receiveRequest("rafi2")
        sendRequest("kamal4")
    }

    private fun emptyGate(): FriendGate = FriendGate(
        InMemoryFriendStore(),
        ownHandle = { "me42" }
    )

    private val fpOld = "a1".repeat(32)
    private val fpNew = "b2".repeat(32)
    private val fpRafi = "c3".repeat(32)

    /**
     * The fingerprint-warning state: Mina was a pinned friend, was
     * removed, and is asking again under a DIFFERENT key — her row must
     * carry the change warning, not a quiet fingerprint. Rafi is a
     * first contact: his row shows the fingerprint itself, for
     * out-of-band comparison, and no warning.
     */
    private fun warningGate(): FriendGate = FriendGate(
        InMemoryFriendStore(),
        ownHandle = { "me42" }
    ).apply {
        receiveRequest("mina7", fpOld)
        acceptRequest("mina7")
        removeFriend("mina7")
        receiveRequest("mina7", fpNew)
        receiveRequest("rafi2", fpRafi)
        sendRequest("kamal4")
    }

    private fun setRequestsContent(gate: FriendGate) {
        compose.setContent {
            // The app's dark face, like the soft export: force the dark
            // scheme and paint the app background so the PNG shows the
            // screen as a user on the dark theme sees it.
            BitchatTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RequestsScreen(gate = gate, onBack = {})
                }
            }
        }
    }

    /** Wait until [marker] is present in the committed semantics tree. */
    private fun awaitMarker(marker: String) {
        repeat(50) {
            val found = try {
                compose.onAllNodesWithText(marker, substring = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            } catch (_: Throwable) {
                false
            }
            if (found) return
            try {
                compose.mainClock.advanceTimeBy(100)
            } catch (_: Throwable) {
                // The looper pump below still makes progress.
            }
            shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)
        }
        throw AssertionError("marker never appeared: '$marker'")
    }

    /** Draw the compose root into a PNG, the soft export's proven route. */
    private fun capturePng(name: String): File {
        compose.mainClock.advanceTimeBy(500)
        shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)
        try {
            compose.waitForIdle()
        } catch (_: Throwable) {
            shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)
        }
        val activity = compose.activity
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val rootView: View = content.getChildAt(0) ?: content
        assertTrue(
            "compose root not laid out (${rootView.width}x${rootView.height})",
            rootView.width > 0 && rootView.height > 0
        )
        val bitmap = Bitmap.createBitmap(rootView.width, rootView.height, Bitmap.Config.ARGB_8888)
        rootView.draw(Canvas(bitmap))
        outDir.mkdirs()
        val file = File(outDir, "$name.png")
        file.outputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        return file
    }

    @Test
    fun requestsPopulated_rendersWaitingHandlesAndWritesPng() {
        compose.mainClock.autoAdvance = false
        setRequestsContent(populatedGate())

        awaitMarker("@mina7")
        // Both waiting people and the asked person are on screen, with
        // the actions that make this screen a gate and not a list.
        compose.onNodeWithText("@mina7", substring = true).assertIsDisplayed()
        compose.onNodeWithText("@rafi2", substring = true).assertIsDisplayed()
        compose.onNodeWithText("@kamal4", substring = true).assertIsDisplayed()
        // Accept is a per-row action, not a screen singleton: each
        // waiting person gets their own button, so the single-node
        // finder can never be right here. The invariant is one
        // displayed Accept per waiting person — two in this fixture.
        val acceptActions = compose.onAllNodesWithText("Accept", substring = true)
        acceptActions.assertCountEquals(2)
        acceptActions[0].assertIsDisplayed()
        acceptActions[1].assertIsDisplayed()
        compose.onNodeWithText("Waiting for you", substring = true).assertIsDisplayed()
        compose.onNodeWithText("You asked", substring = true).assertIsDisplayed()

        val png = capturePng("08-requests-populated")
        assertTrue("08 PNG missing", png.isFile)
        assertTrue("08 PNG suspiciously small (${png.length()} bytes)", png.length() > 4_000)
    }

    @Test
    fun requestsEmpty_rendersEmptyStateAndWritesPng() {
        compose.mainClock.autoAdvance = false
        setRequestsContent(emptyGate())

        awaitMarker("No friend requests")
        compose.onNodeWithText("No friend requests", substring = true).assertIsDisplayed()

        val png = capturePng("09-requests-empty")
        assertTrue("09 PNG missing", png.isFile)
        assertTrue("09 PNG suspiciously small (${png.length()} bytes)", png.length() > 4_000)
    }

    @Test
    fun requestsFingerprintWarning_rendersWarningAndWritesPng() {
        compose.mainClock.autoAdvance = false
        setRequestsContent(warningGate())

        awaitMarker("@mina7")
        compose.onNodeWithText("@mina7", substring = true).assertIsDisplayed()
        compose.onNodeWithText("@rafi2", substring = true).assertIsDisplayed()

        // Exactly one row warns: Mina's — the handle pinned to one key
        // and now presenting another. The warning is a per-row state,
        // so the count is the invariant, never a single-node lookup.
        val warnings = compose.onAllNodesWithText(
            "Fingerprint changed — verify before trusting", substring = true
        )
        warnings.assertCountEquals(1)
        warnings[0].assertIsDisplayed()

        // And exactly one row shows a plain fingerprint: Rafi's, the
        // first contact, in the Profile screen's short form (16 hex).
        val fingerprints = compose.onAllNodesWithText(
            "Fingerprint · ", substring = true
        )
        fingerprints.assertCountEquals(1)
        compose.onNodeWithText(
            "Fingerprint · ${fpRafi.take(16)}", substring = true
        ).assertIsDisplayed()

        val png = capturePng("13-requests-fingerprint-warning")
        assertTrue("13 PNG missing", png.isFile)
        assertTrue("13 PNG suspiciously small (${png.length()} bytes)", png.length() > 4_000)
    }
}
