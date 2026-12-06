package com.bitchat.android.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bitchat.android.R
import com.bitchat.android.ui.BitSeedSplashHeader

/**
 * BitsMsg v3 welcome step: the front door BitChat never had. First-run users
 * used to land directly in the public timeline as "@anon####"; now they pick the
 * name people will see, in our design, before permissions are explained.
 *
 * Pure presentation: [onStart] hands the chosen name to the existing
 * ChatViewModel.setNickname path in MainActivity and the onboarding flow
 * continues exactly as before. [onSkip] keeps the engine's automatic name
 * and continues the same way — the prompt is a question, not a gate.
 */
@Composable
fun NicknameSetupScreen(
    modifier: Modifier,
    currentNickname: String,
    onStart: (String) -> Unit,
    onSkip: () -> Unit = {}
) {
    val colorScheme = MaterialTheme.colorScheme
    var name by remember {
        mutableStateOf(
            if (currentNickname.startsWith("anon")) "" else currentNickname
        )
    }
    val canStart = name.trim().isNotEmpty()

    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        BitSeedSplashHeader(modifier = Modifier.fillMaxWidth())

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.bitseed_nickname_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = stringResource(R.string.bitseed_nickname_note),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        // v0.5: a filled, softly rounded field — the messenger treatment —
        // instead of the bare outlined box. No indicator line; the fill and
        // the floating label carry the state.
        TextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(text = stringResource(R.string.bitseed_nickname_hint)) },
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colorScheme.surfaceVariant,
                unfocusedContainerColor = colorScheme.surfaceVariant,
                disabledContainerColor = colorScheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedLabelColor = colorScheme.primary,
                unfocusedLabelColor = colorScheme.onSurfaceVariant,
                cursorColor = colorScheme.primary
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (canStart) onStart(name.trim()) }
            )
        )

        Spacer(modifier = Modifier.weight(1f))

        // Full-width pill CTA pinned to the bottom with a proper inset; dark
        // green-ink text on the brand green (white on #5BCE81 fails contrast).
        Button(
            onClick = { onStart(name.trim()) },
            enabled = canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(27.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = Color(0xFF0E2A1A),
                disabledContainerColor = colorScheme.surfaceVariant,
                disabledContentColor = colorScheme.onSurfaceVariant
            )
        ) {
            Text(
                text = stringResource(R.string.bitseed_start),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold
                )
            )
        }

        // Skippable (WhatsApp-seamless rule): the name prompt is the one
        // first-run question, never a wall. Skipping keeps the engine's
        // automatic name; Profile keeps offering "Set your name" until
        // the user picks one.
        androidx.compose.material3.TextButton(
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.bitseed_nickname_skip),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}
