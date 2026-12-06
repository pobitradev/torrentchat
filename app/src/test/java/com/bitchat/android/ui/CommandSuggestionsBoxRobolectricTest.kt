package com.bitchat.android.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bitchat.android.ui.theme.BitchatTheme
import org.junit.Assert.assertEquals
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
 * BitChat parity: the composer's slash-command suggestion box is a live surface,
 * not a stub — when the view model offers suggestions, the box renders them and
 * a tap delivers the picked suggestion to the caller (which completes the text).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CommandSuggestionsBoxRobolectricTest {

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
    fun `suggestion rows render and a tap reports the picked suggestion`() {
        val suggestion = CommandSuggestion(
            command = "/join",
            aliases = listOf("/j"),
            syntax = "[#channel]",
            description = "join or create a channel"
        )
        var clicked: CommandSuggestion? = null

        compose.setContent {
            BitchatTheme {
                CommandSuggestionsBox(
                    suggestions = listOf(suggestion),
                    onSuggestionClick = { clicked = it }
                )
            }
        }

        compose.onNodeWithText("/join", substring = true).assertIsDisplayed()
        compose.onNodeWithText("join or create a channel", substring = true)
            .assertIsDisplayed()

        compose.onNodeWithText("/join", substring = true).performClick()
        assertEquals(suggestion, clicked)
    }
}
