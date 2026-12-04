package com.bitchat.android.ui.media

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Attachment
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.bitchat.android.R
import com.bitchat.android.features.file.FileUtils
import com.bitchat.android.ui.ComposerActionSurface
import com.bitchat.android.ui.ComposerIconSize
import com.bitchat.android.ui.ComposerInlineButton
import com.bitchat.android.ui.ComposerInlineIconSize

@Composable
fun FilePickerButton(
    modifier: Modifier = Modifier,
    /** Bare in-pill treatment (plain glyph, no disc) — the composer's WhatsApp arrangement. */
    bare: Boolean = false,
    onFileReady: (String) -> Unit
) {
    val context = LocalContext.current

    // Use SAF - supports all file types
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            // Persist temporary read permission so we can copy
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val path = FileUtils.copyFileForSending(context, uri)
            if (!path.isNullOrBlank()) onFileReady(path)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val clickModifier = modifier.clickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = {
            // Allow any MIME type; the picked file is copied and sent as a file note.
            filePicker.launch(arrayOf("*/*"))
        }
    )

    if (bare) {
        ComposerInlineButton(
            isPressed = isPressed,
            modifier = clickModifier
        ) { tint ->
            Icon(
                imageVector = Icons.Filled.Attachment,
                contentDescription = stringResource(R.string.cd_pick_file),
                tint = tint,
                modifier = Modifier.size(ComposerInlineIconSize).rotate(90f)
            )
        }
    } else {
        // Shares the composer's disc treatment so paperclip, camera and microphone
        // read as one set.
        ComposerActionSurface(
            isActive = false,
            isPressed = isPressed,
            modifier = clickModifier
        ) { tint ->
            Icon(
                imageVector = Icons.Filled.Attachment,
                contentDescription = stringResource(R.string.cd_pick_file),
                tint = tint,
                modifier = Modifier.size(ComposerIconSize).rotate(90f)
            )
        }
    }
}
