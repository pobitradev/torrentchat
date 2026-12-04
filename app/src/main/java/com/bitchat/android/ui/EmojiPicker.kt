package com.bitchat.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitchat.android.R
import com.bitchat.android.ui.theme.BitchatFontFamily
import java.io.File
import java.io.FileOutputStream

/**
 * Emoji / sticker / GIF panel for the composer.
 *
 * Opened from the smiley button at the pill's left edge; it takes the keyboard's
 * place above the composer. Three tabs:
 *
 * - **Emoji** — a built-in set of standard Unicode emoji; tapping one inserts it
 *   at the cursor in the text field.
 * - **Stickers** — a starter pack rendered on-device from the same glyph set (see
 *   [renderStickerPng]); tapping one sends it immediately as an image message.
 * - **GIF** — an honest empty state. There is no GIF provider in a serverless
 *   app yet; the tab says so instead of faking content.
 */
internal enum class EmojiPickerTab { Emoji, Stickers, Gif }

/** Panel height: roughly the keyboard's footprint, so opening it does not jolt the layout. */
private val EmojiPanelHeight = 272.dp

@Composable
internal fun EmojiPickerPanel(
    selectedTab: EmojiPickerTab,
    onTabSelected: (EmojiPickerTab) -> Unit,
    onEmojiSelected: (String) -> Unit,
    onStickerSelected: (String) -> Unit,
    onShowKeyboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(EmojiPanelHeight)
            .background(colorScheme.surface)
    ) {
        // Tab row: labels with a green underline on the active tab (our accent,
        // WhatsApp's arrangement), and the keyboard affordance at the end —
        // tapping it hands the space back to the IME.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PickerTab(
                label = stringResource(R.string.bitseed_picker_tab_emoji),
                selected = selectedTab == EmojiPickerTab.Emoji,
                onClick = { onTabSelected(EmojiPickerTab.Emoji) }
            )
            PickerTab(
                label = stringResource(R.string.bitseed_picker_tab_stickers),
                selected = selectedTab == EmojiPickerTab.Stickers,
                onClick = { onTabSelected(EmojiPickerTab.Stickers) }
            )
            PickerTab(
                label = stringResource(R.string.bitseed_picker_tab_gif),
                selected = selectedTab == EmojiPickerTab.Gif,
                onClick = { onTabSelected(EmojiPickerTab.Gif) }
            )
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = Icons.Filled.Keyboard,
                contentDescription = stringResource(R.string.cd_show_keyboard),
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(40.dp)
                    .clickable(onClick = onShowKeyboard)
                    .padding(9.dp)
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                EmojiPickerTab.Emoji -> LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(BITSEED_EMOJI_SET) { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 26.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clickable { onEmojiSelected(emoji) }
                                .padding(vertical = 7.dp)
                        )
                    }
                }

                EmojiPickerTab.Stickers -> LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(BITSEED_STICKER_SET) { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 46.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clickable { onStickerSelected(emoji) }
                                .padding(vertical = 10.dp)
                        )
                    }
                }

                EmojiPickerTab.Gif -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.bitseed_gif_arrives_with_internet),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = BitchatFontFamily
                        ),
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = BitchatFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(2.dp)
                .background(
                    if (selected) colorScheme.primary else Color.Transparent,
                    RoundedCornerShape(1.dp)
                )
        )
    }
}

/**
 * Renders one emoji glyph to a transparent PNG using the device's own colour
 * emoji font, and returns the file path for the normal image-send flow.
 *
 * Rendering on-device is deliberate: the glyph the user tapped in the sticker
 * grid is exactly the glyph that gets sent, in full colour, and the app ships
 * no binary sticker assets. Results are cached per glyph.
 */
internal fun renderStickerPng(context: Context, emoji: String): String? {
    return try {
        val dir = File(context.cacheDir, "stickers").apply { mkdirs() }
        val file = File(dir, "sticker_${emoji.hashCode().toUInt().toString(16)}.png")
        if (file.exists() && file.length() > 0) return file.absolutePath

        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * 0.68f
            textAlign = Paint.Align.CENTER
        }
        val metrics = paint.fontMetrics
        val x = size / 2f
        val y = size / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(emoji, x, y, paint)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        file.absolutePath
    } catch (_: Exception) {
        null
    }
}

/** Built-in emoji set for the Emoji tab: faces, gestures, hearts, animals, food, objects. */
internal val BITSEED_EMOJI_SET: List<String> = listOf(
    "😀", "😁", "😂", "🤣", "😃", "😄", "😅", "😆",
    "😊", "😋", "😎", "😍", "😘", "🥰", "😗", "😙",
    "😚", "🙂", "🙃", "😉", "😌", "😴", "🤤", "🤪",
    "😜", "😝", "🤑", "🤗", "🤭", "🤫", "🤔", "😐",
    "😑", "😶", "😏", "😒", "🙄", "😬", "😮", "😯",
    "😲", "😳", "🥺", "😦", "😧", "😨", "😰", "😥",
    "😢", "😭", "😱", "😖", "😣", "😞", "😓", "😩",
    "😫", "🥱", "😤", "😡", "😠", "🤬", "😈", "💀",
    "☠️", "💩", "🤡", "👻", "👽", "🤖", "👍", "👎",
    "👏", "🙌", "🙏", "🤝", "💪", "✌️", "🤞", "🤟",
    "👌", "🤏", "👈", "👉", "👆", "👇", "👋", "🖐️",
    "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
    "💔", "💯", "💢", "💥", "💫", "⭐", "🌟", "✨",
    "🔥", "🎉", "🎊", "🎁", "🐶", "🐱", "🐭", "🐹",
    "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮",
    "🐷", "🐸", "🐵", "🙈", "🙉", "🙊", "🐔", "🐧",
    "🐦", "🦄", "🐝", "🦋", "🌸", "🌹", "🌻", "🍎",
    "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🍕", "🍔",
    "🍟", "🌭", "🍿", "🍩", "🍪", "🎂", "🍰", "☕",
    "🍺", "🍷", "⚽", "🏀", "🎮", "🎸", "🚗", "✈️",
    "🏠", "📱", "💻", "💡", "📚", "✏️", "✅", "❌"
)

/** Starter sticker pack: big expressive glyphs, rendered to PNG on tap. */
internal val BITSEED_STICKER_SET: List<String> = listOf(
    "😂", "🤣", "😍", "🤩", "😎", "🥳",
    "😜", "😭", "😡", "😴", "🤯", "👍",
    "👎", "🙏", "❤️", "🔥", "💯", "🎉"
)
