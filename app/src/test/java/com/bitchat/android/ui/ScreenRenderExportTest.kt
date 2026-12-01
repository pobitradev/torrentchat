package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.bitchat.android.onboarding.NicknameSetupScreen
import com.bitchat.android.service.MeshServiceHolder
import com.bitchat.android.ui.theme.BitchatTheme
import java.io.File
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

    private fun capture(name: String, results: MutableList<String>) {
        try {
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
            results += "$name.png OK (${bitmap.width}x${bitmap.height})"
        } catch (t: Throwable) {
            results += "$name.png FAILED ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun showScreen(index: Int, name: String, results: MutableList<String>) {
        try {
            screen = index
            capture(name, results)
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
            BitchatTheme {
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
                    else -> Column(modifier = Modifier.fillMaxWidth()) {
                        SeederArcCard(nearbyCount = 3, chatCount = 5)
                        BitsMsgBottomBar(
                            selected = HomeDestination.Chats,
                            chatsBadgeCount = 2,
                            onSelect = {}
                        )
                    }
                }
            }
        }

        showScreen(0, "01-welcome", results)

        if (viewModel != null) {
            showScreen(1, "02-chats-home", results)
            showScreen(2, "03-profile", results)
            showScreen(3, "04-app-shell", results)
        } else {
            results += "02-chats-home.png SKIPPED (no view model)"
            results += "03-profile.png SKIPPED (no view model)"
            results += "04-app-shell.png SKIPPED (no view model)"
        }

        showScreen(4, "05-shell-components", results)

        File(outDir, "index.txt").writeText(results.joinToString("\n"))
    }
}
