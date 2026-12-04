package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.example.domain.model.NotificationType
import com.example.notifications.NotificationFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.AppThemeMode
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FrostCyanGlow
import com.example.ui.theme.IcyBlueGlow
import com.example.ui.theme.NeuDarkHighlight
import com.example.ui.theme.NeuDarkShadow
import com.example.ui.theme.NeuLightHighlight
import com.example.ui.theme.NeuLightShadow
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SecondarySky
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import com.example.ui.theme.adaptiveBlueAccent
import java.io.File
import java.text.NumberFormat
import java.util.Locale

fun formatSoum(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("uz-UZ"))
    return "${nf.format(amount.toLong())} so'm"
}

fun shareFileWithProvider(context: Context, file: File, mimeType: String): Boolean {
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Faylni ulashish").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Exception) {
        false
    }
}

fun sharePlainTextSafely(
    context: Context,
    subject: String,
    chooserTitle: String,
    text: String
): Boolean {
    return try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Exception) {
        false
    }
}

fun safeDialPhone(context: Context, rawPhone: String): Boolean {
    val clean = rawPhone.trim().filter { it.isDigit() || it == '+' }
    if (clean.isBlank()) return false
    return try {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

/**
 * Lightweight hardware-accelerated Soft UI (Neumorphism) 3D pillow surface.
 * Uses dual-offset soft shadows and top-left icy highlight with zero heavy blur passes,
 * keeping scrolling and animations smooth at 60fps across all Android devices.
 */
@Composable
fun Modifier.softNeumorphic(
    cornerRadius: Dp = 22.dp,
    pressed: Boolean = false,
    accentGlow: Color? = null
): Modifier {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val surfaceColor = MaterialTheme.colorScheme.surface
    val highlightColor = if (isDark) NeuDarkHighlight else NeuLightHighlight
    val shadowColor = if (isDark) NeuDarkShadow else NeuLightShadow
    val glowColor = accentGlow ?: if (isDark) FrostCyanGlow else IcyBlueGlow

    return this.drawBehind {
        val radiusPx = cornerRadius.toPx()
        val cr = CornerRadius(radiusPx, radiusPx)
        val offset = if (pressed) 1.5.dp.toPx() else 4.dp.toPx()
        val outerSpread = if (pressed) 1.dp.toPx() else 2.5.dp.toPx()

        // Outer ambient cool shadow (bottom-right)
        drawRoundRect(
            color = shadowColor.copy(alpha = if (isDark) 0.55f else 0.42f),
            topLeft = Offset(offset * 0.9f, offset * 1.1f),
            size = Size(size.width, size.height),
            cornerRadius = cr
        )
        // Soft icy-blue outer glow halo
        drawRoundRect(
            color = glowColor.copy(alpha = if (isDark) 0.12f else 0.10f),
            topLeft = Offset(offset * 0.35f, offset * 0.5f),
            size = Size(size.width + outerSpread, size.height + outerSpread),
            cornerRadius = CornerRadius(radiusPx + outerSpread, radiusPx + outerSpread)
        )
        // Top-left soft luminous highlight (Neumorphic light source)
        drawRoundRect(
            color = highlightColor.copy(alpha = if (isDark) 0.48f else 0.92f),
            topLeft = Offset(-offset * 0.65f, -offset * 0.65f),
            size = Size(size.width, size.height),
            cornerRadius = cr
        )
        // Plush pillow surface gradient
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    surfaceColor,
                    surfaceColor.copy(alpha = 0.96f),
                    if (isDark) Color(0xFF101B2E) else Color(0xFFF0F6FE)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cr
        )
        // Delicate frosted 1dp specular rim
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    highlightColor.copy(alpha = if (isDark) 0.55f else 0.95f),
                    shadowColor.copy(alpha = if (isDark) 0.35f else 0.45f)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cr,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

private data class SnowFlakeSeed(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val alpha: Float
)

private val SNOW_SEEDS = listOf(
    SnowFlakeSeed(0.08f, 0.05f, 2.2f, 1.0f, 0.32f),
    SnowFlakeSeed(0.16f, 0.38f, 1.6f, 0.7f, 0.24f),
    SnowFlakeSeed(0.24f, 0.72f, 2.6f, 1.2f, 0.36f),
    SnowFlakeSeed(0.33f, 0.19f, 1.8f, 0.85f, 0.28f),
    SnowFlakeSeed(0.41f, 0.55f, 2.4f, 1.1f, 0.30f),
    SnowFlakeSeed(0.49f, 0.88f, 1.5f, 0.75f, 0.22f),
    SnowFlakeSeed(0.58f, 0.12f, 2.8f, 1.25f, 0.34f),
    SnowFlakeSeed(0.66f, 0.46f, 1.9f, 0.9f, 0.26f),
    SnowFlakeSeed(0.75f, 0.79f, 2.1f, 1.05f, 0.30f),
    SnowFlakeSeed(0.83f, 0.29f, 1.7f, 0.8f, 0.24f),
    SnowFlakeSeed(0.91f, 0.62f, 2.5f, 1.15f, 0.32f),
    SnowFlakeSeed(0.12f, 0.84f, 1.6f, 0.95f, 0.22f),
    SnowFlakeSeed(0.46f, 0.31f, 2.0f, 1.0f, 0.26f),
    SnowFlakeSeed(0.79f, 0.09f, 2.3f, 0.88f, 0.28f)
)

/**
 * Winter snowy atmosphere backdrop with subtle icy-blue radial glow and
 * ultra-lightweight GPU Canvas drifting snowflakes.
 */
@Composable
fun WinterFrostBackdrop(
    modifier: Modifier = Modifier,
    showSnow: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = MaterialTheme.colorScheme.background
    val topGlow = if (isDark) Color(0xFF1D4ED8).copy(alpha = 0.26f) else Color(0xFF60A5FA).copy(alpha = 0.18f)
    val sideGlow = if (isDark) Color(0xFF0284C7).copy(alpha = 0.20f) else Color(0xFF38BDF8).copy(alpha = 0.14f)
    val flakeColor = if (isDark) Color(0xFFE0F2FE) else Color(0xFFFFFFFF)

    val infiniteTransition = rememberInfiniteTransition(label = "winter_snow")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_phase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .drawBehind {
                // Top-right icy blue aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.12f),
                        radius = size.width * 0.72f
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.12f),
                    radius = size.width * 0.72f
                )
                // Bottom-left soft frost glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(sideGlow, Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.78f),
                        radius = size.width * 0.65f
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.78f),
                    radius = size.width * 0.65f
                )
            }
    ) {
        if (showSnow) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                SNOW_SEEDS.forEach { flake ->
                    val yFrac = (flake.yOffset + progress * flake.speedFactor) % 1f
                    val sway = kotlin.math.sin((yFrac * 6.283f + flake.xFraction * 10f).toDouble()).toFloat() * 10.dp.toPx()
                    val cx = (flake.xFraction * size.width + sway).coerceIn(0f, size.width)
                    val cy = yFrac * size.height
                    drawCircle(
                        color = flakeColor.copy(alpha = flake.alpha),
                        radius = flake.radiusDp.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

@Composable
fun ThemeSwitcherButton(
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    compactPill: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val currentIcon = when (themeMode) {
        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
        AppThemeMode.LIGHT -> Icons.Default.LightMode
        AppThemeMode.DARK -> Icons.Default.DarkMode
    }
    val shortLabel = when (themeMode) {
        AppThemeMode.SYSTEM -> "Avto"
        AppThemeMode.LIGHT -> "Yorug'"
        AppThemeMode.DARK -> "Tungi"
    }

    Box(modifier = modifier) {
        if (compactPill) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { menuExpanded = true }
                    .testTag("topbar_theme_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = currentIcon,
                        contentDescription = "Mavzu: $shortLabel",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("topbar_theme_button")
            ) {
                Icon(
                    imageVector = currentIcon,
                    contentDescription = "Mavzu ($shortLabel)",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            AppThemeMode.entries.forEach { mode ->
                val modeIcon = when (mode) {
                    AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                    AppThemeMode.LIGHT -> Icons.Default.LightMode
                    AppThemeMode.DARK -> Icons.Default.DarkMode
                }
                val selected = mode == themeMode
                DropdownMenuItem(
                    text = {
                        Text(
                            text = mode.labelUz,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Tanlangan",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        menuExpanded = false
                        onSelectThemeMode(mode)
                    },
                    modifier = Modifier.testTag("theme_${mode.name}")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TalimTopBar(
    title: String,
    isOnline: Boolean,
    onBack: (() -> Unit)? = null,
    onSyncClick: (() -> Unit)? = null,
    isSyncing: Boolean = false,
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onSelectThemeMode: ((AppThemeMode) -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    val pulseTransition = rememberInfiniteTransition(label = "top_bar_network_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isOnline) 1500 else 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (isOnline) SuccessContainer else ErrorContainer,
        animationSpec = tween(250),
        label = "badge_bg"
    )
    val badgeFg by animateColorAsState(
        targetValue = if (isOnline) SuccessGreen else ErrorRed,
        animationSpec = tween(250),
        label = "badge_fg"
    )

    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Orqaga"
                    )
                }
            }
        },
        actions = {
            if (onSelectThemeMode != null) {
                ThemeSwitcherButton(
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode
                )
            }
            if (onSyncClick != null && isOnline) {
                IconButton(
                    onClick = onSyncClick,
                    enabled = !isSyncing,
                    modifier = Modifier.testTag("top_sync_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Bulut bilan yangilash",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .testTag("top_network_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeFg.copy(alpha = pulseAlpha))
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.WifiOff,
                        contentDescription = if (isOnline) "Onlayn" else "Aloqa yo'q",
                        tint = badgeFg,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isOnline) "Onlayn" else "Aloqa yo'q",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg
                    )
                }
            }
            actions()
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground
        )
    )
}

@Composable
fun AnimatedOfflineBlockerOverlay(
    visible: Boolean,
    onRetryConnection: () -> Unit,
    isRetrying: Boolean = false,
    retryFeedback: String? = null
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.94f, animationSpec = tween(260)),
        exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.95f, animationSpec = tween(220))
    ) {
        val transition = rememberInfiniteTransition(label = "offline_radar")
        val wave1 by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "offline_wave_1"
        )
        val wave2 by transition.animateFloat(
            initialValue = 0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "offline_wave_2"
        )
        val bobOffsetY by transition.animateFloat(
            initialValue = -5f,
            targetValue = 5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offline_icon_bob"
        )
        val tiltAngle by transition.animateFloat(
            initialValue = -6f,
            targetValue = 6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offline_icon_tilt"
        )
        val badgeDotAlpha by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offline_dot_alpha"
        )

        val ringColor = ErrorRed
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.66f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .safeDrawingPadding()
                .padding(24.dp)
                .testTag("offline_blocker_overlay"),
            contentAlignment = Alignment.Center
        ) {
            CleanCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                accentGlow = WarningAmber
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(124.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val maxRadius = size.minDimension / 2f
                            val p1 = wave1 % 1f
                            val p2 = wave2 % 1f
                            drawCircle(
                                color = ringColor.copy(alpha = (1f - p1) * 0.35f),
                                radius = maxRadius * (0.45f + p1 * 0.55f),
                                style = Stroke(width = 3.dp.toPx())
                            )
                            drawCircle(
                                color = WarningAmber.copy(alpha = (1f - p2) * 0.30f),
                                radius = maxRadius * (0.45f + p2 * 0.55f),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = ErrorContainer,
                            modifier = Modifier
                                .size(72.dp)
                                .graphicsLayer {
                                    translationY = bobOffsetY
                                    rotationZ = tiltAngle
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.WifiOff,
                                    contentDescription = "Internet aloqasi yo'q",
                                    tint = ErrorRed,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = WarningContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(WarningAmber.copy(alpha = badgeDotAlpha))
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Onlayn aloqa kutilmoqda...",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "Internet aloqasi uzilgan",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "TA'LIM NAZORATI faqat onlayn (Neon bulut) rejimida ishlaydi. Davom etish uchun Wi-Fi yoki mobil internetni yoqing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!retryFeedback.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = retryFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRed,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Button(
                        onClick = onRetryConnection,
                        enabled = !isRetrying,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("offline_retry_button")
                    ) {
                        if (isRetrying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Qayta ulanish", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CleanCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentGlow: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "soft_card_scale"
    )

    val shape = RoundedCornerShape(22.dp)
    val baseModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .softNeumorphic(
            cornerRadius = 22.dp,
            pressed = onClick != null && isPressed,
            accentGlow = accentGlow
        )
        .clip(shape)

    val finalModifier = if (onClick != null) {
        baseModifier.clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick
        )
    } else baseModifier

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = finalModifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun SoftQuickActionTile(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resolvedAccent = adaptiveBlueAccent(accentColor)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "quick_action_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .softNeumorphic(cornerRadius = 20.dp, pressed = isPressed, accentGlow = resolvedAccent)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(resolvedAccent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = resolvedAccent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun KpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color = PrimaryBlue,
    modifier: Modifier = Modifier
) {
    val resolvedAccent = adaptiveBlueAccent(accentColor)
    Column(
        modifier = modifier
            .softNeumorphic(cornerRadius = 20.dp, accentGlow = resolvedAccent)
            .clip(RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(resolvedAccent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = resolvedAccent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.merge(TabularNumberStyle).copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    CleanCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_state),
                contentDescription = title,
                modifier = Modifier
                    .size(130.dp)
                    .clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ProgressSparklineChart(
    values: List<Double>,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(110.dp)
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val pointCenterColor = MaterialTheme.colorScheme.surface
    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas
        val pts = if (values.size == 1) listOf(values.first(), values.first()) else values
        val minVal = 0.0
        val maxVal = 100.0
        val stepX = size.width / (pts.size - 1).coerceAtLeast(1)

        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = size.height * frac
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5f
            )
        }

        val linePath = Path()
        val fillPath = Path()
        pts.forEachIndexed { idx, v ->
            val norm = ((v - minVal) / (maxVal - minVal)).coerceIn(0.0, 1.0).toFloat()
            val x = idx * stepX
            val y = size.height - norm * (size.height - 16f) - 8f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (idx == pts.lastIndex) {
                fillPath.lineTo(x, size.height)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.26f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )
        pts.forEachIndexed { idx, v ->
            val norm = ((v - minVal) / (maxVal - minVal)).coerceIn(0.0, 1.0).toFloat()
            val x = idx * stepX
            val y = size.height - norm * (size.height - 16f) - 8f
            drawCircle(color = pointCenterColor, radius = 7f, center = Offset(x, y))
            drawCircle(color = SecondarySky, radius = 4.5f, center = Offset(x, y))
        }
    }
}

@Composable
fun CircularGoalGauge(
    progress: Float,
    valueText: String,
    label: String,
    accentColor: Color = PrimaryBlue,
    modifier: Modifier = Modifier.size(86.dp)
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = clamped * 360f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "goal_gauge_sweep"
    )
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val resolvedAccent = adaptiveBlueAccent(accentColor)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 8.dp.toPx()
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = resolvedAccent,
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HelperTipBanner(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Yig'ish" else "Ochish",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

data class InAppNotificationData(
    val id: String = System.currentTimeMillis().toString(),
    val type: NotificationType = NotificationType.TEST,
    val title: String,
    val message: String,
    val emoji: String = NotificationFormatter.emojiForType(type, title, message)
)

@Composable
fun InAppNotificationBanner(
    banner: InAppNotificationData?,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(240)),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
        modifier = modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        val current = banner ?: return@AnimatedVisibility
        val accentColor = when (current.type) {
            NotificationType.TEST -> Color(0xFF10B981)
            NotificationType.TOLOV_MUDDAT -> PrimaryBlue
            NotificationType.QARZDORLIK -> Color(0xFFDC2626)
            NotificationType.VAZIFA -> Color(0xFF7C3AED)
            NotificationType.DAVOMAT -> Color(0xFFD97706)
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onOpen)
                .testTag("in_app_notification_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = current.emoji,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = current.type.labelUz,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = NotificationFormatter.decorateTitle(current.type, current.title, current.message),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = current.message.replace("\n", " • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                TextButton(
                    onClick = onOpen,
                    modifier = Modifier.testTag("in_app_banner_open_btn")
                ) {
                    Text("Ko'rish", fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp).testTag("in_app_banner_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Yopish",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

