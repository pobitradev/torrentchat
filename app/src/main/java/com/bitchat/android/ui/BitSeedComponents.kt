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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.random.Random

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
 * The thread backdrop: a WhatsApp-style doodle wallpaper, but with our own
 * hand-drawn-feel glyphs — paper plane, lock, chat bubble, envelope, globe,
 * bluetooth rune, music note, star, camera, phone handset, heart, smiley —
 * drawn as simple original stroke paths (nothing traced from anyone else's
 * artwork). One tile of doodles is laid out once with a fixed seed, so the
 * pattern looks organic yet never changes, and the tile is then repeated
 * across the viewport. The glyph paths are built once per density and shared
 * by every placement, so the draw loop allocates nothing.
 *
 * Drawn behind a message list only; the header and composer keep the plain
 * background. The ink is the theme's onSurface at 6% alpha — a whisper on the
 * dark background, an equally faint shade on a light one — so the bubbles
 * stay the loudest thing on screen.
 */
@Composable
fun Modifier.bitseedWallpaper(): Modifier {
    val colorScheme = MaterialTheme.colorScheme
    val ink = colorScheme.onSurface.copy(alpha = 0.06f)
    val density = LocalDensity.current
    val glyphBasePx = with(density) { DoodleGlyphSize.toPx() }
    val glyphs = remember(glyphBasePx) { buildDoodleGlyphs(glyphBasePx) }
    val placements = remember { buildDoodlePlacements() }
    return drawBehind {
        val tilePx = DoodleTileSize.toPx()
        val stroke = Stroke(
            width = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        var oy = 0f
        while (oy < size.height) {
            var ox = 0f
            while (ox < size.width) {
                for (p in placements) {
                    withTransform({
                        translate(ox + p.fx * tilePx, oy + p.fy * tilePx)
                        rotate(p.rotation, Offset.Zero)
                        scale(p.scale, p.scale, Offset.Zero)
                        translate(-glyphBasePx / 2f, -glyphBasePx / 2f)
                    }) {
                        drawPath(path = glyphs[p.glyph], color = ink, style = stroke)
                    }
                }
                ox += tilePx
            }
            oy += tilePx
        }
    }
}

/** Edge of the repeated wallpaper tile. */
private val DoodleTileSize = 360.dp

/** Nominal edge of one doodle glyph before its per-placement scale. */
private val DoodleGlyphSize = 30.dp

/** Number of doodle glyphs in [buildDoodleGlyphs]; one tile shows each once. */
private const val DoodleGlyphCount = 12

/** One doodle's spot inside the tile, in tile fractions. */
private class DoodlePlacement(
    val glyph: Int,
    val fx: Float,
    val fy: Float,
    val rotation: Float,
    val scale: Float
)

/**
 * The tile layout: a loose 3×4 grid, each cell holding one glyph (all twelve,
 * shuffled), nudged off its cell centre and tilted a little. The fixed seed
 * keeps the arrangement identical on every frame and every device.
 */
private fun buildDoodlePlacements(): List<DoodlePlacement> {
    val rnd = Random(0xB17D)
    val cols = 3
    val rows = 4
    val order = (0 until DoodleGlyphCount).shuffled(rnd)
    val out = ArrayList<DoodlePlacement>(cols * rows)
    var i = 0
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            out += DoodlePlacement(
                glyph = order[i % order.size],
                fx = (c + 0.5f) / cols + (rnd.nextFloat() - 0.5f) * 0.15f,
                fy = (r + 0.5f) / rows + (rnd.nextFloat() - 0.5f) * 0.11f,
                rotation = (rnd.nextFloat() - 0.5f) * 48f,
                scale = 0.8f + rnd.nextFloat() * 0.45f
            )
            i++
        }
    }
    return out
}

/** Builds a glyph path from coordinates on a 24-unit grid, scaled by [k]. */
private fun doodlePath(block: Path.() -> Unit): Path {
    val path = Path()
    path.block()
    return path
}

private fun Path.line(k: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
    moveTo(x1 * k, y1 * k)
    lineTo(x2 * k, y2 * k)
}

private fun Path.oval(k: Float, l: Float, t: Float, r: Float, b: Float) {
    addOval(Rect(l * k, t * k, r * k, b * k))
}

private fun Path.roundRect(k: Float, l: Float, t: Float, r: Float, b: Float, radius: Float) {
    addRoundRect(
        RoundRect(
            left = l * k, top = t * k, right = r * k, bottom = b * k,
            cornerRadius = CornerRadius(radius * k, radius * k)
        )
    )
}

/**
 * The twelve doodles, each an original stroke drawing on a 24×24 grid,
 * returned as paths of edge [basePx]. Order matches the indices used by
 * [buildDoodlePlacements]: plane, lock, bubble, envelope, globe, bluetooth,
 * music note, star, camera, handset, heart, smiley.
 */
private fun buildDoodleGlyphs(basePx: Float): List<Path> {
    val k = basePx / 24f
    return listOf(
        // Paper plane, with its fold line.
        doodlePath() {
            moveTo(2f * k, 12f * k)
            lineTo(22f * k, 3f * k)
            lineTo(15f * k, 21f * k)
            lineTo(11f * k, 15f * k)
            close()
            line(k, 11f, 15f, 22f, 3f)
        },
        // Padlock: rounded body, arched shackle, keyhole.
        doodlePath() {
            roundRect(k, 5f, 11f, 19f, 21f, 2f)
            moveTo(8f * k, 12f * k)
            lineTo(8f * k, 9.5f * k)
            arcTo(Rect(8f * k, 3.5f * k, 16f * k, 11.5f * k), 180f, 180f, false)
            lineTo(16f * k, 12f * k)
            oval(k, 11f, 14.5f, 13f, 16.5f)
        },
        // Chat bubble with a tail.
        doodlePath() {
            roundRect(k, 3f, 5f, 21f, 17f, 4f)
            moveTo(8f * k, 17f * k)
            lineTo(7f * k, 21f * k)
            lineTo(13f * k, 17f * k)
        },
        // Envelope with its V flap.
        doodlePath() {
            addRect(Rect(3f * k, 7f * k, 21f * k, 18f * k))
            moveTo(3f * k, 7.5f * k)
            lineTo(12f * k, 13.5f * k)
            lineTo(21f * k, 7.5f * k)
        },
        // Globe: outline, meridian ellipse, equator.
        doodlePath() {
            oval(k, 4f, 4f, 20f, 20f)
            oval(k, 8.5f, 4f, 15.5f, 20f)
            line(k, 4f, 12f, 20f, 12f)
        },
        // Bluetooth rune: stem with the two crossed triangles.
        doodlePath() {
            line(k, 12f, 3f, 12f, 21f)
            moveTo(12f * k, 4f * k)
            lineTo(17f * k, 9f * k)
            lineTo(12f * k, 14f * k)
            moveTo(12f * k, 10f * k)
            lineTo(17f * k, 15f * k)
            lineTo(12f * k, 20f * k)
        },
        // Pair of eighth notes: two heads, two stems, a double beam.
        doodlePath() {
            oval(k, 4f, 15.5f, 9f, 19.5f)
            oval(k, 15f, 13.5f, 20f, 17.5f)
            line(k, 9f, 17f, 9f, 6f)
            line(k, 20f, 15f, 20f, 4f)
            line(k, 9f, 6f, 20f, 4f)
            line(k, 9f, 8.5f, 20f, 6.5f)
        },
        // Five-point star.
        doodlePath() {
            val cx = 12f
            val cy = 12f
            val outer = 9f
            val inner = 3.8f
            for (i in 0 until 10) {
                val angle = Math.toRadians(-90.0 + i * 36.0)
                val rad = if (i % 2 == 0) outer else inner
                val x = (cx + rad * cos(angle).toFloat()) * k
                val y = (cy + rad * sin(angle).toFloat()) * k
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        },
        // Camera: body, top bump, lens, flash dot.
        doodlePath() {
            roundRect(k, 3f, 9f, 21f, 19f, 2.5f)
            moveTo(9f * k, 9f * k)
            lineTo(10.5f * k, 6f * k)
            lineTo(13.5f * k, 6f * k)
            lineTo(15f * k, 9f * k)
            oval(k, 9f, 11f, 15f, 17f)
            oval(k, 17.3f, 10.3f, 18.7f, 11.7f)
        },
        // Phone handset: two nested receiver curves.
        doodlePath() {
            moveTo(6f * k, 5f * k)
            quadraticTo(12f * k, 17f * k, 18f * k, 5f * k)
            line(k, 6f, 5f, 4.3f, 8.7f)
            line(k, 18f, 5f, 19.7f, 8.7f)
            moveTo(7.6f * k, 7.6f * k)
            quadraticTo(12f * k, 16.4f * k, 16.4f * k, 7.6f * k)
        },
        // Heart.
        doodlePath() {
            moveTo(12f * k, 20f * k)
            cubicTo(4f * k, 14.5f * k, 3.5f * k, 9f * k, 6.5f * k, 6f * k)
            cubicTo(8.8f * k, 3.8f * k, 11.5f * k, 4.5f * k, 12f * k, 7f * k)
            cubicTo(12.5f * k, 4.5f * k, 15.2f * k, 3.8f * k, 17.5f * k, 6f * k)
            cubicTo(20.5f * k, 9f * k, 20f * k, 14.5f * k, 12f * k, 20f * k)
            close()
        },
        // Smiley: face, two eyes, smile arc.
        doodlePath() {
            oval(k, 4f, 4f, 20f, 20f)
            oval(k, 8.8f, 9.3f, 10.4f, 10.9f)
            oval(k, 13.6f, 9.3f, 15.2f, 10.9f)
            arcTo(Rect(8f * k, 9f * k, 16f * k, 17f * k), 20f, 140f, true)
        }
    )
}

/**
 * What the trust dialog needs to explain a fingerprint change: the
 * pinned handle and the two short fingerprints (pinned vs seen now).
 * Built by the surface that detected the change (see
 * contacts/FingerprintPinning); the dialog only presents it and routes
 * the user's verdict back through its accept callback.
 */
data class FingerprintWarningUi(
    val handle: String,
    val pinnedShort: String,
    val pendingShort: String
)

/**
 * The privacy pill from the approved chat screen: a small centred chip under the
 * conversation header stating the product's core promise — no server, end-to-end
 * encrypted. Tapping it (where a handler is supplied) opens the plain-language
 * trust details; the pill itself changes nothing.
 *
 * In its [warning] state the pill stops making the calm promise and
 * names the problem instead — this conversation's fingerprint changed
 * and has not been accepted — in the theme's error colours, so a
 * changed key can never sit under a reassuring "encrypted" chip.
 */
@Composable
fun NoServerPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    warning: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        shape = RoundedCornerShape(percent = 50),
        color = if (warning) colorScheme.errorContainer else colorScheme.surfaceVariant,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (warning) Icons.Filled.Warning else Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = if (warning) colorScheme.onErrorContainer else colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    if (warning) R.string.bitseed_no_server_pill_warning
                    else R.string.bitseed_no_server_pill
                ),
                style = MaterialTheme.typography.labelMedium,
                color = if (warning) colorScheme.onErrorContainer else colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The trust details behind the pill: plain words for how this chat stays
 * private — no server, end-to-end encrypted, and how a message travels.
 * Shared by every surface that carries the pill (the channel timeline
 * and the private chat sheet), so the explanation is identical wherever
 * the pill is tapped.
 *
 * When [fingerprintWarning] is present the dialog leads with the change
 * instead: what was pinned, what is seen now, and the one decision only
 * the user can make. "Not now" merely closes the dialog — the stored
 * pending change, and therefore the warning, stays exactly as it was
 * until [onAcceptNewFingerprint] runs. Without a warning the dialog is
 * the read-only explanation it has always been.
 */
@Composable
fun TrustDetailsDialog(
    onDismiss: () -> Unit,
    fingerprintWarning: FingerprintWarningUi? = null,
    onAcceptNewFingerprint: (() -> Unit)? = null
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (fingerprintWarning != null) R.string.bitseed_fingerprint_changed_title
                    else R.string.bitseed_trust_dialog_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (fingerprintWarning != null) {
                    Text(
                        stringResource(
                            R.string.bitseed_fingerprint_changed_body,
                            fingerprintWarning.handle,
                            fingerprintWarning.pinnedShort,
                            fingerprintWarning.pendingShort
                        )
                    )
                }
                Text(stringResource(R.string.bitseed_trust_dialog_line1))
                Text(stringResource(R.string.bitseed_trust_dialog_line2))
                Text(stringResource(R.string.bitseed_trust_dialog_line3))
            }
        },
        confirmButton = {
            if (fingerprintWarning != null && onAcceptNewFingerprint != null) {
                androidx.compose.material3.TextButton(
                    onClick = {
                        onAcceptNewFingerprint()
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.bitseed_fingerprint_accept_new))
                }
            } else {
                androidx.compose.material3.TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.bitseed_trust_dialog_got_it))
                }
            }
        },
        dismissButton = {
            if (fingerprintWarning != null) {
                androidx.compose.material3.TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.bitseed_fingerprint_not_now))
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp)
    )
}

/**
 * The hard-to-miss form of the fingerprint warning: a full-width error
 * band naming the change and offering the review that resolves it.
 * Shown by a conversation surface while the change is unacknowledged;
 * it carries no dismiss of its own, because dismissing the band must
 * not pretend the state went away — only the dialog's explicit
 * accept (a re-pin) clears it.
 */
@Composable
fun FingerprintChangedBanner(
    onReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colorScheme.onErrorContainer
            )
            Text(
                text = stringResource(R.string.bitseed_fingerprint_changed_short),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.TextButton(onClick = onReview) {
                Text(
                    text = stringResource(R.string.bitseed_fingerprint_review),
                    color = colorScheme.onErrorContainer
                )
            }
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
