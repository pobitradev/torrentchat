package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitchat.android.R
import com.bitchat.android.model.BitchatMessage
import com.bitchat.android.model.BitchatMessageType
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
                        // 5. Signature components: bottom bar + seeder-arc status card.
                        4 -> Column(modifier = Modifier.fillMaxWidth()) {
                            SeederArcCard(nearbyCount = 3, chatCount = 5)
                            BitsMsgBottomBar(
                                selected = HomeDestination.Chats,
                                chatsBadgeCount = 2,
                                onSelect = {}
                            )
                        }
                        else -> Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        // One marker per screen: a plain Text string that exists ONLY on
        // that screen, so its presence in the committed semantics tree proves
        // the switch took effect before the draw. All verified in the
        // production sources at 4f713824 (values in bitseed_strings.xml /
        // strings.xml) and checked absent from the previous screen:
        // 01 "What should people call you?" (NicknameSetupScreen title)
        // 02 "Open room" (ChatsHomeScreen nearby-card body; "BitsMsg" would
        //    NOT work — the welcome splash header shows it too)
        // 03 "Set your name" (ProfileScreen header, anon-default nickname)
        // 04 "Nobody nearby yet" (ChatScreen empty-timeline title; fresh
        //    view model has no messages)
        // 05 "Seeding for 5 chats" (SeederArcCard with the passed counts,
        //    capital S since the v0.5 card shows it as its own status line;
        //    "Chats"/"Profile" would NOT work — ChatScreen renders the
        //    bottom bar too)
        showScreen(0, "01-welcome", "What should people call you?", results)

        if (viewModel != null) {
            showScreen(1, "02-chats-home", "Open room", results)
            showScreen(2, "03-profile", "Set your name", results)
            // Round 13 — ChatScreen is the app shell, not an open chat: with
            // a fresh view model currentChannel is null, so its showTimeline
            // is false and it renders the Chats home list instead (run
            // 46676005340 drew 04 as a pixel-identical repeat of 02, and the
            // "Nobody nearby yet" marker could never appear). Entering a
            // channel is the only test-reachable path into its timeline
            // branch: switchToChannel sets currentChannel (synchronous
            // state only; LocationChannelManager.select(Mesh) just sets
            // flows and writes prefs), and the empty channel then shows the
            // empty-timeline title plus the composer. "general" without '#':
            // ChannelHeader prepends '#' itself, so "#general" would render
            // "##general". Called after 02/03 so their renders stay
            // byte-identical to run 46676005340.
            viewModel.switchToChannel("general")
            showScreen(3, "04-app-shell", "Nobody nearby yet", results)
        } else {
            results += "02-chats-home.png SKIPPED (no view model)"
            results += "03-profile.png SKIPPED (no view model)"
            results += "04-app-shell.png SKIPPED (no view model)"
        }

        showScreen(4, "05-shell-components", "Seeding for 5 chats", results)

        File(outDir, "index.txt").writeText(results.joinToString("\n"))
    }
}
