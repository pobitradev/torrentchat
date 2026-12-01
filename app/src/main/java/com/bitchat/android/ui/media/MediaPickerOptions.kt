package com.bitchat.android.ui.media

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Photo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.stringResource
import com.bitchat.android.R

/**
 * Media picker that offers image and file options.
 * Clicking opens a BitSeedChat v3 card-row menu (Photo · File); the callbacks — and the
 * system pickers behind them — are unchanged.
 */
@Composable
fun MediaPickerOptions(
    modifier: Modifier = Modifier,
    onImagePick: (() -> Unit)? = null,
    onFilePick: (() -> Unit)? = null
) {
    var showOptions by remember { mutableStateOf(false) }
    val colorScheme = MaterialTheme.colorScheme

    Box(modifier = modifier) {
        // Main button
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(color = colorScheme.surfaceVariant)
                .clickable {
                    showOptions = true
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.cd_pick_media),
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }

        // Options menu (shown when clicked) — v3 card with card rows
        if (showOptions) {
            Surface(
                modifier = Modifier
                    .zIndex(1f)
                    .width(220.dp)
                    .graphicsLayer {
                        translationY = -190f // Position above the button, as before
                    },
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surface,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .clickable { showOptions = false }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.bitseed_media_attach_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    // Photo option
                    onImagePick?.let { imagePick ->
                        MediaPickerRow(
                            icon = Icons.Filled.Photo,
                            label = stringResource(R.string.bitseed_media_photo),
                            onClick = {
                                showOptions = false
                                imagePick()
                            }
                        )
                    }

                    // File option
                    onFilePick?.let { filePick ->
                        MediaPickerRow(
                            icon = Icons.Filled.Description,
                            label = stringResource(R.string.bitseed_media_file),
                            onClick = {
                                showOptions = false
                                filePick()
                            }
                        )
                    }
                }
            }
        }

        // Clickable overlay to dismiss options
        if (showOptions) {
            Box(
                modifier = Modifier
                    .size(400.dp)
                    .clickable {
                        showOptions = false
                    }
            )
        }
    }
}

@Composable
private fun MediaPickerRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surfaceVariant,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurface
            )
        }
    }
}
