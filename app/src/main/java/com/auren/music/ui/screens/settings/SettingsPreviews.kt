package com.auren.music.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.MiniPlayerStyle
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.domain.model.Track
import com.auren.music.playback.EqualizerBridge
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.AurenMiniPlayerBar
import com.auren.music.ui.components.formatDuration
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalReducedMotion
import com.auren.music.ui.viewmodel.SettingsStorageStats
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/**
 * Live 5-band Equalizer curve + vertical dB level bars card used on the Settings Hub
 * (compact) and the Audio & Sound sub-screen (expanded interactive header).
 *
 * Uses the exact active dB gains from EqualizerBridge/AurenSettings and adds gentle
 * playback-synced animation while audio is actively playing (paused calmly when idle).
 */
@Composable
fun SettingsMiniEqCurveCard(
    equalizerEnabled: Boolean,
    presetName: String,
    customBands: List<Float>,
    isPlaying: Boolean,
    accent: Color,
    expanded: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val baseBands = if (!equalizerEnabled) {
        List(5) { 0f }
    } else if (presetName.equals(EqualizerBridge.CUSTOM_PRESET, ignoreCase = true)) {
        EqualizerBridge.clampBands(customBands)
    } else {
        EqualizerBridge.presetBands(presetName)
    }

    val animateLive = isPlaying && equalizerEnabled && !reducedMotion
    val phase = if (animateLive) {
        val transition = rememberInfiniteTransition(label = "eq_live_phase")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "eq_wave_angle",
        )
        p
    } else {
        0f
    }

    val curveColor by animateColorAsState(
        targetValue = if (equalizerEnabled) accent else Color.White.copy(alpha = 0.36f),
        animationSpec = tween(260),
        label = "eq_preview_color",
    )

    val liveLabel = when {
        !equalizerEnabled -> "OFF"
        isPlaying -> "LIVE"
        else -> "ON"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        curveColor.copy(alpha = if (equalizerEnabled) 0.17f else 0.05f),
                        Color(0xFF121216),
                    ),
                    center = Offset(220f, 30f),
                    radius = if (expanded) 580f else 360f,
                ),
            )
            .border(
                0.8.dp,
                if (equalizerEnabled) curveColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(22.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(if (expanded) "settings_audio_eq_preview" else "settings_hub_eq_preview"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (expanded) "LIVE EQ RESPONSE" else "EQ CURVE",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AurenTextMuted,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (equalizerEnabled) curveColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (animateLive) {
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(curveColor),
                        )
                    }
                    Text(
                        text = liveLabel,
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = if (equalizerEnabled) curveColor else AurenTextMuted,
                    )
                }
            }
        }
        Spacer(Modifier.height(if (expanded) 12.dp else 8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (expanded) 98.dp else 56.dp),
        ) {
            val w = size.width
            val h = size.height
            val padX = 12.dp.toPx()
            val padY = 9.dp.toPx()
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)
            val midY = h / 2f

            // Reference dB lines
            drawLine(
                color = Color.White.copy(alpha = 0.10f),
                start = Offset(padX, midY),
                end = Offset(w - padX, midY),
                strokeWidth = 1.dp.toPx(),
            )
            if (expanded) {
                drawLine(
                    color = Color.White.copy(alpha = 0.045f),
                    start = Offset(padX, padY),
                    end = Offset(w - padX, padY),
                    strokeWidth = 0.8.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.045f),
                    start = Offset(padX, h - padY),
                    end = Offset(w - padX, h - padY),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }

            val barW = if (expanded) 18.dp.toPx() else 9.dp.toPx()
            val pts = baseBands.mapIndexed { idx, gain ->
                val x = padX + (usableW * idx / (baseBands.size - 1).coerceAtLeast(1))
                // Gentle playback breathing strictly proportional to active state; settles cleanly at 0 when paused
                val pulse = if (animateLive) {
                    (sin(phase + idx * 1.15f) * 0.9f + sin(phase * 2f + idx * 0.7f) * 0.45f)
                } else {
                    0f
                }
                val norm = ((gain + pulse) / 15f).coerceIn(-1f, 1f)
                val y = midY - norm * (usableH * 0.46f)

                // Live vertical dB level bar anchored from bottom edge for studio meter feel
                val barLevel = ((norm + 1f) * 0.5f).coerceIn(0.08f, 0.96f)
                val barH = (h - padY) * barLevel
                val barTop = h - barH
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            curveColor.copy(alpha = if (equalizerEnabled) 0.34f else 0.12f),
                            curveColor.copy(alpha = 0.04f),
                        ),
                        startY = barTop,
                        endY = h,
                    ),
                    topLeft = Offset(x - barW / 2f, barTop),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW * 0.35f, barW * 0.35f),
                )
                Offset(x, y)
            }

            if (pts.size >= 2) {
                val strokePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.size - 1) {
                        val p0 = pts[i]
                        val p1 = pts[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(strokePath)
                    lineTo(pts.last().x, h)
                    lineTo(pts.first().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(curveColor.copy(alpha = 0.24f), Color.Transparent),
                        startY = 0f,
                        endY = h,
                    ),
                )
                drawPath(
                    path = strokePath,
                    color = curveColor,
                    style = Stroke(width = if (expanded) 2.5.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round),
                )
                pts.forEach { p ->
                    drawCircle(color = Color(0xFF0E0E12), radius = if (expanded) 5.dp.toPx() else 3.4.dp.toPx(), center = p)
                    drawCircle(color = curveColor, radius = if (expanded) 3.1.dp.toPx() else 2.1.dp.toPx(), center = p)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (expanded) 2.dp else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            EqualizerBridge.bandLabels.forEachIndexed { idx, label ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (expanded) {
                        val dbVal = baseBands.getOrElse(idx) { 0f }
                        val dbText = if (dbVal >= 0f) {
                            String.format(Locale.US, "+%.1f", dbVal)
                        } else {
                            String.format(Locale.US, "%.1f", dbVal)
                        }
                        Text(
                            text = if (equalizerEnabled) "$dbText dB" else "0.0 dB",
                            style = AurenEditorialType.tabularMeta.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (equalizerEnabled && dbVal != 0f) curveColor else AurenTextMuted,
                        )
                    }
                    Text(
                        text = label,
                        style = AurenEditorialType.tabularMeta.copy(fontSize = if (expanded) 10.sp else 8.5.sp),
                        color = AurenTextMuted,
                    )
                }
            }
        }
        Spacer(Modifier.height(if (expanded) 10.dp else 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (equalizerEnabled) presetName else "Bypassed",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AurenTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (expanded) {
                    Text(
                        text = "Tap to open 5-band studio faders",
                        style = MaterialTheme.typography.bodySmall,
                        color = AurenTextSecondary,
                    )
                }
            }
            if (expanded) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(curveColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Open equalizer",
                        tint = curveColor,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/**
 * Live Canvas & Player preview card showing the real currently playing track
 * (artwork, title, artist, leaf-collected live progress bar, and animated artwork frame
 * including spinning vinyl disc with brushed-silver S-arm tonearm).
 */
@Composable
fun SettingsMiniThemePreviewCard(
    settings: AurenSettings,
    currentTrack: Track?,
    isPlaying: Boolean,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    accent: Color,
    expanded: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val canvasColor by animateColorAsState(
        targetValue = if (settings.amoledBlack) Color.Black else Color(0xFF15151A),
        animationSpec = tween(240),
        label = "preview_canvas_bg",
    )
    val glowAlpha = if (settings.dynamicArtworkColors) {
        (0.16f + settings.crimsonIntensity * 0.28f).coerceIn(0.12f, 0.46f)
    } else {
        0.08f
    }
    val swatchColor = if (settings.dynamicArtworkColors) accent else Color(0xFFD0D0D6)

    val titleText = currentTrack?.title ?: "Nothing playing"
    val artistText = currentTrack?.artist ?: "Play a track to preview live"
    val resolvedArt = currentTrack?.artworkUrl ?: currentTrack?.localUri
    val totalDuration = if (durationMs > 0L) durationMs else (currentTrack?.durationMs ?: 0L)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(swatchColor.copy(alpha = glowAlpha), canvasColor),
                    center = Offset(110f, 55f),
                    radius = if (expanded) 680f else 360f,
                ),
            )
            .border(0.8.dp, swatchColor.copy(alpha = 0.26f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(if (expanded) "settings_appearance_preview" else "settings_hub_theme_preview"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (expanded) "LIVE CANVAS PREVIEW" else "LOOK & FEEL",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AurenTextMuted,
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (settings.amoledBlack) Color.Black else Color(0xFF282830))
                        .border(0.6.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                )
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(swatchColor),
                )
            }
        }
        Spacer(Modifier.height(if (expanded) 14.dp else 10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveMiniArtworkDeck(
                artworkUrl = resolvedArt,
                style = settings.playerArtworkStyle,
                isPlaying = isPlaying && currentTrack != null,
                reducedMotion = reducedMotion,
                accent = swatchColor,
                sizeDp = if (expanded) 88f else 56f,
            )
            Spacer(Modifier.width(if (expanded) 16.dp else 10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = if (expanded) {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    },
                    color = AurenTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = artistText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = if (expanded) 12.5.sp else 11.sp),
                    color = AurenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(if (expanded) 12.dp else 8.dp))
                LiveProgressReadout(
                    positionMsFlow = positionMsFlow,
                    durationMs = totalDuration,
                    hasTrack = currentTrack != null,
                    accent = swatchColor,
                    showTimestamps = expanded,
                )
                if (expanded) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = buildString {
                            append(if (settings.amoledBlack) "Pure OLED" else "Obsidian")
                            append(" • ")
                            append(settings.playerArtworkStyle.label)
                            append(" • ")
                            append("${(settings.crimsonIntensity * 100).toInt()}% glow")
                            if (currentTrack != null) {
                                append(" • ")
                                append(if (isPlaying) "Playing" else "Paused")
                            }
                        },
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 10.5.sp),
                        color = swatchColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (!expanded) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (settings.amoledBlack) "OLED • ${settings.playerArtworkStyle.label}" else "Obsidian • ${settings.playerArtworkStyle.label}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = AurenTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Leaf composable collecting positionMs so parent Settings rows never recompose per tick. */
@Composable
private fun LiveProgressReadout(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    hasTrack: Boolean,
    accent: Color,
    showTimestamps: Boolean,
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val progress = if (hasTrack && durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
        if (showTimestamps && hasTrack) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(positionMs),
                    style = AurenEditorialType.tabularMeta.copy(fontSize = 10.sp),
                    color = AurenTextMuted,
                )
                Text(
                    text = if (durationMs > 0L) formatDuration(durationMs) else "--:--",
                    style = AurenEditorialType.tabularMeta.copy(fontSize = 10.sp),
                    color = AurenTextMuted,
                )
            }
        }
    }
}

@Composable
private fun LiveMiniArtworkDeck(
    artworkUrl: String?,
    style: PlayerArtworkStyle,
    isPlaying: Boolean,
    reducedMotion: Boolean,
    accent: Color,
    sizeDp: Float,
) {
    val shouldSpin = isPlaying && !reducedMotion && (style == PlayerArtworkStyle.VINYL || style == PlayerArtworkStyle.CASSETTE)
    val spinAngle = if (shouldSpin) {
        val transition = rememberInfiniteTransition(label = "mini_deck_spin")
        val a by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "vinyl_spin_angle",
        )
        a
    } else {
        0f
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 24f else -4f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 220f),
        label = "mini_tonearm_angle",
    )

    Box(
        modifier = Modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (style) {
            PlayerArtworkStyle.FULL -> {
                AurenArtwork(
                    url = artworkUrl,
                    contentDescription = null,
                    cornerRadius = (sizeDp * 0.16f).dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape((sizeDp * 0.16f).dp)),
                )
            }
            PlayerArtworkStyle.VINYL -> {
                // Overhead turntable platter with real rotating artwork center label + S-arm tonearm
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(spinAngle),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.48f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF19191E), Color(0xFF070709)),
                                center = c,
                                radius = r,
                            ),
                            radius = r,
                            center = c,
                        )
                        // Subtle concentric vinyl grooves
                        listOf(0.42f, 0.36f, 0.30f).forEach { factor ->
                            drawCircle(
                                color = Color.White.copy(alpha = 0.085f),
                                radius = size.minDimension * factor,
                                center = c,
                                style = Stroke(width = 0.7.dp.toPx()),
                            )
                        }
                    }
                    AurenArtwork(
                        url = artworkUrl,
                        contentDescription = null,
                        isCircular = true,
                        modifier = Modifier
                            .size((sizeDp * 0.46f).dp)
                            .border(0.8.dp, accent.copy(alpha = 0.45f), CircleShape),
                    )
                    Box(
                        Modifier
                            .size((sizeDp * 0.09f).dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B0B0F))
                            .border(0.6.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    )
                }
                // Brushed-silver S-arm tonearm overlay that swings onto record when playing
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pivot = Offset(size.width * 0.87f, size.height * 0.14f)
                    rotate(degrees = tonearmAngle, pivot = pivot) {
                        val armPath = Path().apply {
                            moveTo(pivot.x, pivot.y)
                            cubicTo(
                                pivot.x + size.width * 0.03f,
                                size.height * 0.34f,
                                size.width * 0.74f,
                                size.height * 0.44f,
                                size.width * 0.68f,
                                size.height * 0.64f,
                            )
                        }
                        drawPath(
                            path = armPath,
                            color = Color(0xFFDADCE2),
                            style = Stroke(width = (sizeDp * 0.032f).dp.toPx(), cap = StrokeCap.Round),
                        )
                        // Headshell cartridge
                        drawRoundRect(
                            color = Color(0xFF2B2B32),
                            topLeft = Offset(size.width * 0.61f, size.height * 0.60f),
                            size = Size(size.width * 0.13f, size.height * 0.08f),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )
                    }
                    // Pivot bearing mount
                    drawCircle(
                        color = Color(0xFF2F3038),
                        radius = size.minDimension * 0.085f,
                        center = pivot,
                    )
                    drawCircle(
                        color = Color(0xFFD6D8DE),
                        radius = size.minDimension * 0.045f,
                        center = pivot,
                    )
                }
            }
            PlayerArtworkStyle.FRAMED -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape((sizeDp * 0.10f).dp))
                        .background(Color(0xFF28262E))
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape((sizeDp * 0.10f).dp))
                        .padding((sizeDp * 0.11f).dp),
                ) {
                    AurenArtwork(
                        url = artworkUrl,
                        contentDescription = null,
                        cornerRadius = (sizeDp * 0.05f).dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            PlayerArtworkStyle.GLASS -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape((sizeDp * 0.24f).dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.18f), accent.copy(alpha = 0.24f), Color(0xFF141419)),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape((sizeDp * 0.24f).dp))
                        .padding((sizeDp * 0.06f).dp),
                ) {
                    AurenArtwork(
                        url = artworkUrl,
                        contentDescription = null,
                        cornerRadius = (sizeDp * 0.18f).dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            PlayerArtworkStyle.CASSETTE -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((sizeDp * 0.70f).dp)
                        .clip(RoundedCornerShape((sizeDp * 0.10f).dp))
                        .background(Color(0xFF212128))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape((sizeDp * 0.10f).dp))
                        .padding((sizeDp * 0.07f).dp),
                ) {
                    AurenArtwork(
                        url = artworkUrl,
                        contentDescription = null,
                        cornerRadius = (sizeDp * 0.05f).dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((sizeDp * 0.30f).dp)
                            .align(Alignment.TopCenter),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = (sizeDp * 0.10f).dp, vertical = (sizeDp * 0.03f).dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        repeat(2) {
                            Box(
                                Modifier
                                    .size((sizeDp * 0.18f).dp)
                                    .rotate(spinAngle)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0C0C10))
                                    .border(1.dp, accent.copy(alpha = 0.65f), CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live Mini-Player preview card rendered inside Appearance Settings using the exact
 * AurenMiniPlayerBar composable so users see the selected silhouette (Flat, Modern,
 * Floating, Rounded) with real artwork, track metadata, and live playback progress.
 */
@Composable
fun SettingsMiniPlayerPreviewCard(
    style: MiniPlayerStyle,
    currentTrack: Track?,
    isPlaying: Boolean,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val titleText = currentTrack?.title ?: "Midnight Echoes"
    val artistText = currentTrack?.artist ?: "Preview • Play any track to sync live"
    val artworkUrl = currentTrack?.artworkUrl ?: currentTrack?.localUri
    val effectiveDuration = if (durationMs > 0L) durationMs else (currentTrack?.durationMs ?: 0L)
    val horizontalPreviewPad = when (style) {
        MiniPlayerStyle.FLAT -> 0.dp
        MiniPlayerStyle.FLOATING -> 14.dp
        MiniPlayerStyle.MODERN, MiniPlayerStyle.ROUNDED -> 8.dp
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF14141A), Color(0xFF0A0A0E)),
                ),
            )
            .border(0.8.dp, accent.copy(alpha = 0.24f), RoundedCornerShape(22.dp))
            .padding(vertical = 14.dp)
            .testTag("settings_mini_player_preview"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "MINI-PLAYER PREVIEW",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AurenTextMuted,
            )
            Text(
                text = style.label.uppercase(Locale.US),
                style = AurenEditorialType.tabularMeta.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
            )
        }
        Spacer(Modifier.height(14.dp))
        AurenMiniPlayerBar(
            style = style,
            title = titleText,
            subtitle = artistText,
            artworkUrl = artworkUrl,
            isPlaying = isPlaying && currentTrack != null,
            durationMs = effectiveDuration,
            positionMsFlow = positionMsFlow,
            accentColor = accent,
            onOpenPlayer = {},
            onTogglePlayPause = {},
            onOpenQueue = {},
            enableBlur = false,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPreviewPad),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = style.description,
            style = MaterialTheme.typography.bodySmall,
            color = AurenTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

/** Real disk storage breakdown bar for the Storage & Data sub-screen. */
@Composable
fun SettingsStorageBreakdownCard(
    stats: SettingsStorageStats,
    accent: Color,
    onClearAllCaches: () -> Unit,
) {
    val total = stats.totalDiskCacheBytes.coerceAtLeast(1L)
    val imageColor = accent
    val feedColor = lerp(accent, Color(0xFF56B8FF), 0.65f)
    val localColor = Color(0xFF9E9EA8)

    SettingsGlassCard(borderTint = accent.copy(alpha = 0.22f)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "TEMPORARY CACHES",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = AurenTextMuted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (stats.isLoading) "Calculating…" else SettingsStorageStats.formatBytes(stats.totalDiskCacheBytes),
                        style = AurenEditorialType.serifHeadline.copy(fontSize = 30.sp),
                        color = AurenTextPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(0.75.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onClearAllCaches)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CleaningServices,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Clear all",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = accent,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (stats.totalDiskCacheBytes > 0L) {
                    val imgWeight = (stats.imageCacheBytes.toFloat() / total.toFloat()).coerceAtLeast(0f)
                    val feedWeight = (stats.homeFeedCacheBytes.toFloat() / total.toFloat()).coerceAtLeast(0f)
                    val localWeight = (stats.localArtworkBytes.toFloat() / total.toFloat()).coerceAtLeast(0f)
                    if (imgWeight > 0.005f) {
                        Box(Modifier.weight(imgWeight).fillMaxSize().background(imageColor))
                    }
                    if (feedWeight > 0.005f) {
                        Box(Modifier.weight(feedWeight).fillMaxSize().background(feedColor))
                    }
                    if (localWeight > 0.005f) {
                        Box(Modifier.weight(localWeight).fillMaxSize().background(localColor))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StorageLegendDot(
                    color = imageColor,
                    label = "Artwork",
                    value = SettingsStorageStats.formatBytes(stats.imageCacheBytes),
                    modifier = Modifier.weight(1f),
                )
                StorageLegendDot(
                    color = feedColor,
                    label = "Home feed",
                    value = SettingsStorageStats.formatBytes(stats.homeFeedCacheBytes),
                    modifier = Modifier.weight(1f),
                )
                StorageLegendDot(
                    color = localColor,
                    label = "Local art",
                    value = SettingsStorageStats.formatBytes(stats.localArtworkBytes),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StorageLegendDot(
    color: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = AurenTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = AurenEditorialType.tabularMeta.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = AurenTextPrimary,
                maxLines = 1,
            )
        }
    }
}
