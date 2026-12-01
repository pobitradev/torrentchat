package com.bitchat.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bitchat.android.R
import com.bitchat.android.core.ui.component.button.BitChatBrandButton
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * BitsMsg v3 signature components.
 *
 * These are the ownable visual marks of the approved design: the dotted seeder arc,
 * the "no server" privacy pill, and the interlocked-rings glyph (two people linked
 * directly, nobody in between). They are pure presentation — no transport, session,
 * or storage code lives here.
 */

/**
 * Two interlocked ring outlines, drawn rather than shipped as an image so the glyph
 * stays crisp at any size and can take any tint (brand button, empty states, cards).
 */
@Composable
fun RingsGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.13f
        val radius = size.minDimension * 0.30f
        val centerY = size.height / 2f
        val offsetX = radius * 0.58f
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(size.width / 2f - offsetX, centerY),
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(size.width / 2f + offsetX, centerY),
            style = Stroke(width = strokeWidth)
        )
    }
}

/**
 * The brand logo tile from the approved chats screen: the interlocked rings in
 * white on a rounded brand-green square — the launcher icon, in miniature.
 *
 * When click handlers are supplied the tile keeps the brand mark's established
 * behaviour exactly: a single tap opens App Info and a triple tap starts the
 * panic wipe confirmation (both handled by [BitChatBrandButton]). With no
 * handlers it renders as a static mark, for headers that are not interactive.
 */
@Composable
fun BrandLogoTile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onTripleClick: (() -> Unit)? = null,
    contentDescription: String? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.size(44.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = RoundedCornerShape(11.dp),
            color = colorScheme.primary,
            shadowElevation = 2.dp
        ) {}
        if (onClick != null && onTripleClick != null) {
            BitChatBrandButton(
                onClick = onClick,
                onTripleClick = onTripleClick,
                contentDescription = contentDescription ?: "",
                tint = Color.White,
                iconSize = 24.dp,
                modifier = Modifier.size(44.dp)
            )
        } else {
            RingsGlyph(
                color = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * The dotted arc from the approved chats-screen card: dots rise along a shallow
 * semicircle, smallest at the ends and largest at the crown — seeds spreading
 * outward from a point. Drawn with the theme primary so it follows the brand green.
 */
@Composable
fun SeederArc(modifier: Modifier = Modifier) {
    val arcColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val dotCount = 15
        val centerX = size.width / 2f
        val baseY = size.height * 0.98f
        val radiusX = size.width * 0.48f
        val radiusY = size.height * 0.92f
        for (i in 0 until dotCount) {
            val t = i / (dotCount - 1).toFloat()
            val angle = Math.PI * (1.0 - t)
            val x = centerX + (radiusX * cos(angle)).toFloat()
            val y = baseY - (radiusY * sin(angle)).toFloat()
            val middle = 1f - abs(t - 0.5f) * 2f
            val radius = (3f + 5f * middle).dp.toPx() / 2f
            drawCircle(color = arcColor, radius = radius, center = Offset(x, y))
        }
    }
}

/**
 * Signature card at the top of the conversations list: the seeder arc over a live
 * status line. Counts are real — nearby peers come from the mesh layer and the chat
 * count is the conversations + joined channels this device can carry for.
 */
@Composable
fun SeederArcCard(
    nearbyCount: Int,
    chatCount: Int,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SeederArc(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(42.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = pluralStringResource(
                    R.plurals.bitseed_friends_nearby, nearbyCount, nearbyCount
                ) + " · " + pluralStringResource(
                    R.plurals.bitseed_seeding_for_chats, chatCount, chatCount
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * The privacy pill from the approved chat screen: a small centred chip under the
 * conversation header stating the product's core promise — no server holds this chat.
 */
@Composable
fun NoServerPill(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        color = colorScheme.surfaceVariant,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.bitseed_no_server_pill),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Brand splash header for onboarding: the launcher tile at hero size over the
 * wordmark and the one-line promise. Replaces the upstream "app name in green"
 * headline that opened every BitChat setup screen.
 */
@Composable
fun BitSeedSplashHeader(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = RoundedCornerShape(22.dp),
            color = colorScheme.primary,
            shadowElevation = 3.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                RingsGlyph(
                    color = Color.White,
                    modifier = Modifier.size(46.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold
            ),
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Top-level destinations of the app shell. The flow follows Keet's pattern:
 * the app opens on [Chats], the public mesh room lives under [Nearby] (opened
 * from the Chats home, not a tab), and identity/settings live under [Profile].
 */
enum class HomeDestination { Chats, Nearby, Profile }

/** Height of [BitsMsgBottomBar]; the shell pads its content by this much. */
val BitsMsgBottomBarHeight = 64.dp

/**
 * The shell's bottom bar: Chats and Profile, Keet-style — two destinations, no
 * clutter. The public mesh room is deliberately not a tab; it is a room you
 * enter from the Chats home, like a conversation. The Chats item carries the
 * total unread count (private chats + channels) as a brand-green badge.
 */
@Composable
fun BitsMsgBottomBar(
    selected: HomeDestination,
    chatsBadgeCount: Int,
    onSelect: (HomeDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Column {
            HorizontalDivider(color = colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BitsMsgBottomBarHeight)
                    .padding(horizontal = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomBarItem(
                    label = stringResource(R.string.bitseed_tab_chats),
                    selected = selected == HomeDestination.Chats,
                    badgeCount = chatsBadgeCount,
                    onClick = { onSelect(HomeDestination.Chats) },
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_spec_chat_bubbles),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = tint
                    )
                }
                BottomBarItem(
                    label = stringResource(R.string.bitseed_tab_profile),
                    selected = selected == HomeDestination.Profile,
                    badgeCount = 0,
                    onClick = { onSelect(HomeDestination.Profile) },
                    modifier = Modifier.weight(1f)
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = tint
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    label: String,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box {
            icon(tint)
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 12.dp, y = (-5).dp)
                        .background(colorScheme.primary, CircleShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

/**
 * The one designed empty state for v3 lists: rings glyph, one line of truth,
 * one optional action. Replaces the bare empty BitChat screens a new user
 * used to stare at.
 */
@Composable
fun BitSeedEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RingsGlyph(
            color = colorScheme.primary,
            modifier = Modifier.size(54.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = onAction) {
                Text(text = actionLabel)
            }
        }
    }
}
