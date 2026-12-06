package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.bitchat.android.onboarding.NicknameSetupScreen
import com.bitchat.android.ui.theme.BitchatTheme
import org.junit.Assert.assertEquals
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * WhatsApp-seamless start: the one first-run name prompt is a question,
 * not a gate. It can be skipped with no name typed (the engine's
 * automatic name stays), and Start stays disabled until a name exists.
 *
 * The window is pinned to the same phone size as the repo's other
 * full-screen tests (ScreenRenderExportTest): the prompt is a
 * full-screen step whose actions sit at the bottom, and at
 * Robolectric's default 320x470 window they fall off-screen, so the
 * display/click assertions fail even though the screen is correct.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h900dp")
class NicknameSetupSkipRobolectricTest {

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

    @Test
    fun `skip is offered with an empty name and fires onSkip`() {
        val skipped = AtomicBoolean(false)
        compose.setContent {
            BitchatTheme {
                NicknameSetupScreen(
                    modifier = androidx.compose.ui.Modifier,
                    currentNickname = "anon1234",
                    onStart = {},
                    onSkip = { skipped.set(true) }
                )
            }
        }

        compose.onNodeWithText("Start chatting").assertIsNotEnabled()
        compose.onNodeWithText("Skip for now").assertIsDisplayed().performClick()
        assertTrue(skipped.get())
    }

    @Test
    fun `typing a name enables start and hands the name over`() {
        val started = AtomicReference<String?>(null)
        compose.setContent {
            BitchatTheme {
                NicknameSetupScreen(
                    modifier = androidx.compose.ui.Modifier,
                    currentNickname = "anon1234",
                    onStart = { started.set(it) },
                    onSkip = {}
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("Asha")
        compose.onNodeWithText("Start chatting").assertIsEnabled().performClick()
        assertEquals("Asha", started.get())
    }
}
