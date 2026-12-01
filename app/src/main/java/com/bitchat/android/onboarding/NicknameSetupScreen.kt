package com.bitchat.android.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bitchat.android.R
import com.bitchat.android.ui.BitSeedSplashHeader

/**
 * BitSeedChat v3 welcome step: the front door BitChat never had. First-run users
 * used to land directly in the public timeline as "@anon####"; now they pick the
 * name people will see, in our design, before permissions are explained.
 *
 * Pure presentation: [onStart] hands the chosen name to the existing
 * ChatViewModel.setNickname path in MainActivity and the onboarding flow
 * continues exactly as before.
 */
@Composable
fun NicknameSetupScreen(
    modifier: Modifier,
    currentNickname: String,
    onStart: (String) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var name by remember {
        mutableStateOf(
            if (currentNickname.startsWith("anon")) "" else currentNickname
        )
    }
    val canStart = name.trim().isNotEmpty()

    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BitSeedSplashHeader(modifier = Modifier.fillMaxWidth())

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.bitseed_nickname_title),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = stringResource(R.string.bitseed_nickname_note),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(text = stringResource(R.string.bitseed_nickname_hint)) },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (canStart) onStart(name.trim()) }
            )
        )

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = { onStart(name.trim()) },
            enabled = canStart,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.bitseed_start),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
