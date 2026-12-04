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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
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
 * The one status readout, in plain words — the same line on the Chats home,
 * in the network sheet, everywhere a status is shown. "Online" leads; the
 * lane that carries you sits under it in small type. Offline says the whole
 * thing in one line ("Offline — mesh only") because there is no live lane
 * to name. No counts, no machinery: the chat list below is the content.
 */
@Composable
fun ConnectionStatusLine(
    isOnline: Boolean,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    if (isOnline) colorScheme.primary else colorScheme.onSurfaceVariant,
                    CircleShape
                )
        )
        if (isOnline) {
            Column {
                Text(
                    text = stringResource(R.string.bitseed_status_online),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.bitseed_via_mesh),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(
                text = stringResource(R.string.bitseed_status_offline),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The thread backdrop: Keet's doodle wallpaper translated into the brand's
 * own mark — a staggered grid of faint rings, each with its centre dot, at
 * whisper alpha. Drawn behind a message list only; the header and composer
 * keep the plain background, and at 5% the bubbles stay the loudest thing
 * on screen.
 */
@Composable
fun Modifier.bitseedWallpaper(): Modifier {
    val colorScheme = MaterialTheme.colorScheme
    val ink = colorScheme.onSurface.copy(alpha = 0.05f)
    return drawBehind {
        val step = 92.dp.toPx()
        val radius = 13.dp.toPx()
        val dot = 2.2.dp.toPx()
        val stroke = 1.4.dp.toPx()
        var row = 0
        var y = step / 2
        while (y < size.height + step) {
            var x = if (row % 2 == 0) step / 2 else step
            while (x < size.width + step) {
                drawCircle(
                    color = ink,
                    radius = radius,
                    center = Offset(x, y),
                    style = Stroke(width = stroke)
                )
                drawCircle(color = ink, radius = dot, center = Offset(x, y))
                x += step
            }
            y += step
            row++
        }
    }
}

/**
 * The privacy pill from the approved chat screen: a small centred chip under the
 * conversation header stating the product's core promise — no server, end-to-end
 * encrypted. Tapping it (where a handler is supplied) opens the plain-language
 * trust details; the pill itself changes nothing.
 */
@Composable
fun NoServerPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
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
        // v0.5: the tile sits in a soft brand-tinted ring, so the mark reads as a
        // composed logo lockup instead of a lone floating square.
        Box(
            modifier = Modifier
                .size(104.dp)
                .background(colorScheme.primary.copy(alpha = 0.13f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.size(78.dp),
                shape = RoundedCornerShape(24.dp),
                color = colorScheme.primary,
                shadowElevation = 3.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    RingsGlyph(
                        color = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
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
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // v0.5: the active destination wears the Material 3 pill indicator —
        // a soft brand-tinted lozenge behind the glyph — so the current tab is
        // unmistakable at a glance, not just a greener icon.
        Box(
            modifier = Modifier
                .background(
                    color = if (selected) {
                        colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 18.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            // The badge anchors to the glyph, not the pill: an inner box hugs
            // the icon so the count sits at its shoulder in both states.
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
        modifier = modifier.padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // v0.5: a designed empty state, not a void with a button — the rings
        // mark at proper size inside its soft brand ring, a headline that
        // reads at a glance, and one clear pill CTA.
        Box(
            modifier = Modifier
                .size(92.dp)
                .background(colorScheme.primary.copy(alpha = 0.13f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            RingsGlyph(
                color = colorScheme.primary,
                modifier = Modifier.size(52.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            androidx.compose.material3.Button(
                onClick = onAction,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = Color(0xFF0E2A1A)
                )
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}
