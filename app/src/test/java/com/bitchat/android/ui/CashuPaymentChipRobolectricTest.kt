package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.bitchat.android.ui.theme.BitchatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * BitChat parity: a message carrying a Cashu token renders a payment chip, not
 * bare token text. An undecodable (synthetic) token falls back to the generic
 * "pay via Cashu" label, which keeps this test free of real payment material.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CashuPaymentChipRobolectricTest {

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
    fun `chip renders with the payment label and description`() {
        compose.setContent {
            BitchatTheme {
                CashuPaymentChip(token = "cashuA" + "AAAA")
            }
        }

        compose.onNodeWithText("pay via Cashu", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Cashu payment", substring = true)
            .assertIsDisplayed()
    }
}
