package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.bitchat.android.onboarding.NicknameSetupScreen
import com.bitchat.android.service.MeshServiceHolder
import com.bitchat.android.ui.theme.BitchatTheme
import java.io.File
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
import org.robolectric.annotation.GraphicsModeConfig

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
@GraphicsMode(GraphicsModeConfig.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h900dp")
class ScreenRenderExportTest {

    private val compose = createComposeRule()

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
            try {
                compose.waitForIdle()
            } catch (_: Throwable) {
                // Infinite animations (connection glow) never idle; the frame
                // on screen is still the frame worth capturing.
            }
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            val file = File(outDir, "$name.png")
            file.outputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            results += "$name.png OK (${bitmap.width}x${bitmap.height})"
        } catch (t: Throwable) {
            results += "$name.png FAILED ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    @Test
    fun exportScreens() {
        outDir.mkdirs()
        val results = mutableListOf<String>()
        results += "BitsMsg screen renders — real production composables, synthetic data only."

        // 1. Welcome / first-run name step (stateless).
        try {
            compose.setContent {
                BitchatTheme {
                    NicknameSetupScreen(
                        modifier = Modifier.fillMaxSize(),
                        currentNickname = "anon1234",
                        onStart = {}
                    )
                }
            }
            capture("01-welcome", results)
        } catch (t: Throwable) {
            results += "01-welcome.png FAILED ${t.javaClass.simpleName}: ${t.message}"
        }

        // 2-4. View-model screens, attempted with the app's real services.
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

        if (viewModel != null) {
            try {
                compose.setContent {
                    BitchatTheme {
                        ChatsHomeScreen(
                            viewModel = viewModel,
                            onOpenNearby = {},
                            onShowAppInfo = {},
                            onPanicClear = {},
                            onShowVerification = {}
                        )
                    }
                }
                capture("02-chats-home", results)
            } catch (t: Throwable) {
                results += "02-chats-home.png FAILED ${t.javaClass.simpleName}: ${t.message}"
            }

            try {
                compose.setContent {
                    BitchatTheme {
                        ProfileScreen(
                            viewModel = viewModel,
                            onShowAppInfo = {},
                            onShowVerification = {},
                            onOpenLocationChannels = {},
                            onOpenNearby = {}
                        )
                    }
                }
                capture("03-profile", results)
            } catch (t: Throwable) {
                results += "03-profile.png FAILED ${t.javaClass.simpleName}: ${t.message}"
            }

            try {
                compose.setContent {
                    BitchatTheme {
                        ChatScreen(viewModel = viewModel)
                    }
                }
                capture("04-app-shell", results)
            } catch (t: Throwable) {
                results += "04-app-shell.png FAILED ${t.javaClass.simpleName}: ${t.message}"
            }
        } else {
            results += "02-chats-home.png SKIPPED (no view model)"
            results += "03-profile.png SKIPPED (no view model)"
            results += "04-app-shell.png SKIPPED (no view model)"
        }

        // 5. Signature components: bottom bar + seeder-arc status card.
        try {
            compose.setContent {
                BitchatTheme {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SeederArcCard(nearbyCount = 3, chatCount = 5)
                        BitsMsgBottomBar(
                            selected = HomeDestination.Chats,
                            chatsBadgeCount = 2,
                            onSelect = {}
                        )
                    }
                }
            }
            capture("05-shell-components", results)
        } catch (t: Throwable) {
            results += "05-shell-components.png FAILED ${t.javaClass.simpleName}: ${t.message}"
        }

        File(outDir, "index.txt").writeText(results.joinToString("\n"))
    }
}
