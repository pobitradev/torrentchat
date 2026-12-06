package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bitchat.android.mesh.MeshBlocker
import com.bitchat.android.mesh.MeshReadiness
import com.bitchat.android.ui.theme.BitchatTheme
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

/**
 * The MeshReadiness pattern, as reused on Chats home: a blocked
 * transport renders one plain reason and the one action that fixes it,
 * and the action reaches the matching remedy callback — never a generic
 * "nothing here yet" while discovery cannot run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MeshBlockerEmptyStateRobolectricTest {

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

    private fun state(
        blocker: MeshBlocker,
        onRequestPermissions: () -> Unit = {},
        onRequestEnableBluetooth: () -> Unit = {},
        onOpenLocationSettings: () -> Unit = {},
        onEnableDiscovery: () -> Unit = {}
    ) = MeshDiscoveryState(
        readiness = MeshReadiness(blocker = blocker),
        refreshCount = 0,
        onRequestPermissions = onRequestPermissions,
        onRequestEnableBluetooth = onRequestEnableBluetooth,
        onOpenLocationSettings = onOpenLocationSettings,
        onEnableDiscovery = onEnableDiscovery
    )

    @Test
    fun `bluetooth off shows its reason and the turn-on action fires the bluetooth remedy`() {
        val remedy = AtomicBoolean(false)
        compose.setContent {
            BitchatTheme {
                MeshBlockerEmptyState(
                    state(
                        MeshBlocker.BLUETOOTH_OFF,
                        onRequestEnableBluetooth = { remedy.set(true) }
                    )
                )
            }
        }

        compose.onNodeWithText("Bluetooth is off").assertIsDisplayed()
        compose.onNodeWithText("Turn on Bluetooth").assertIsDisplayed().performClick()
        assertTrue(remedy.get())
    }

    @Test
    fun `missing permission shows its reason and the allow action fires the permission remedy`() {
        val remedy = AtomicBoolean(false)
        compose.setContent {
            BitchatTheme {
                MeshBlockerEmptyState(
                    state(
                        MeshBlocker.PERMISSION_MISSING,
                        onRequestPermissions = { remedy.set(true) }
                    )
                )
            }
        }

        compose.onNodeWithText("Bluetooth permission needed").assertIsDisplayed()
        compose.onNodeWithText("Allow Bluetooth").assertIsDisplayed().performClick()
        assertTrue(remedy.get())
    }
}
