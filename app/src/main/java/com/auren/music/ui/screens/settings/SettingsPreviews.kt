package com.auren.music.ui.screens.settings

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.playback.EqualizerBridge
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.viewmodel.SettingsStorageStats

/**
 * Live miniature EQ response curve card used on both the Settings Hub (compact)
 * and the Audio & Sound sub-screen (expanded interactive header).
 */
@Composable
fun SettingsMiniEqCurveCard(
    equalizerEnabled: Boolean,
    presetName: String,
    customBands: List<Float>,
    accent: Color,
    expanded: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeBands = if (!equalizerEnabled) {
        List(5) { 0f }
    } else if (presetName.equals(EqualizerBridge.CUSTOM_PRESET, ignoreCase = true)) {
        EqualizerBridge.clampBands(customBands)
    } else {
        EqualizerBridge.presetBands(presetName)
    }
    val curveColor by animateColorAsState(
        targetValue = if (equalizerEnabled) accent else Color.White.copy(alpha = 0.35f),
        animationSpec = tween(260),
        label = "eq_preview_color",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        curveColor.copy(alpha = if (equalizerEnabled) 0.16f else 0.05f),
                        Color(0xFF131317),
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
                text = if (expanded) "LIVE RESPONSE" else "EQ CURVE",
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
                Text(
                    text = if (equalizerEnabled) "ON" else "OFF",
                    style = AurenEditorialType.tabularMeta.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = if (equalizerEnabled) curveColor else AurenTextMuted,
                )
            }
        }
        Spacer(Modifier.height(if (expanded) 12.dp else 8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (expanded) 92.dp else 54.dp),
        ) {
            val w = size.width
            val h = size.height
            val padX = 8.dp.toPx()
            val padY = 8.dp.toPx()
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)
            val midY = h / 2f

            // Reference dB lines
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(padX, midY),
                end = Offset(w - padX, midY),
                strokeWidth = 1.dp.toPx(),
            )
            if (expanded) {
                drawLine(
                    color = Color.White.copy(alpha = 0.04f),
                    start = Offset(padX, padY),
                    end = Offset(w - padX, padY),
                    strokeWidth = 0.8.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.04f),
                    start = Offset(padX, h - padY),
                    end = Offset(w - padX, h - padY),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }

            val pts = activeBands.mapIndexed { idx, gain ->
                val x = padX + (usableW * idx / (activeBands.size - 1).coerceAtLeast(1))
                val norm = (gain / 15f).coerceIn(-1f, 1f)
                val y = midY - norm * (usableH * 0.48f)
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
                        colors = listOf(curveColor.copy(alpha = 0.32f), Color.Transparent),
                        startY = 0f,
                        endY = h,
                    ),
                )
                drawPath(
                    path = strokePath,
                    color = curveColor,
                    style = Stroke(width = if (expanded) 2.6.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round),
                )
                pts.forEach { p ->
                    drawCircle(color = Color(0xFF0E0E12), radius = if (expanded) 5.dp.toPx() else 3.5.dp.toPx(), center = p)
                    drawCircle(color = curveColor, radius = if (expanded) 3.2.dp.toPx() else 2.2.dp.toPx(), center = p)
                }
            }
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                EqualizerBridge.bandLabels.forEach { label ->
                    Text(
                        text = label,
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 10.sp),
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
 * Live miniature player & canvas preview card reflecting OLED black vs obsidian,
 * adaptive colors, ambient tint strength, and active player artwork style.
 */
@Composable
fun SettingsMiniThemePreviewCard(
    settings: AurenSettings,
    accent: Color,
    expanded: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canvasColor by animateColorAsState(
        targetValue = if (settings.amoledBlack) Color.Black else Color(0xFF15151A),
        animationSpec = tween(240),
        label = "preview_canvas_bg",
    )
    val glowAlpha = if (settings.dynamicArtworkColors) {
        (0.16f + settings.crimsonIntensity * 0.24f).coerceIn(0.12f, 0.42f)
    } else {
        0.08f
    }
    val swatchColor = if (settings.dynamicArtworkColors) accent else Color(0xFFD0D0D6)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(swatchColor.copy(alpha = glowAlpha), canvasColor),
                    center = Offset(120f, 50f),
                    radius = if (expanded) 640f else 340f,
                ),
            )
            .border(0.8.dp, swatchColor.copy(alpha = 0.24f), RoundedCornerShape(22.dp))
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
            MiniArtworkFramePreview(
                style = settings.playerArtworkStyle,
                accent = swatchColor,
                sizeDp = if (expanded) 78f else 52f,
            )
            Spacer(Modifier.width(if (expanded) 16.dp else 10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (expanded) 0.72f else 0.92f)
                        .height(if (expanded) 10.dp else 7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.85f)),
                )
                Spacer(Modifier.height(if (expanded) 7.dp else 5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (expanded) 0.48f else 0.65f)
                        .height(if (expanded) 7.dp else 5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.32f)),
                )
                Spacer(Modifier.height(if (expanded) 14.dp else 9.dp))
                // Mini progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(swatchColor),
                    )
                }
                if (expanded) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = buildString {
                            append(if (settings.amoledBlack) "Pure OLED" else "Obsidian")
                            append(" • ")
                            append(settings.playerArtworkStyle.label)
                            append(" • ")
                            append("${(settings.crimsonIntensity * 100).toInt()}% glow")
                        },
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 11.sp),
                        color = swatchColor,
                    )
                }
            }
        }
        if (!expanded) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (settings.amoledBlack) "OLED • ${settings.playerArtworkStyle.label}" else "Obsidian • ${settings.playerArtworkStyle.label}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = AurenTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniArtworkFramePreview(
    style: PlayerArtworkStyle,
    accent: Color,
    sizeDp: Float,
) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        when (style) {
            PlayerArtworkStyle.FULL -> {
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), Color(0xFF1D1D24))),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                )
            }
            PlayerArtworkStyle.VINYL -> {
                drawCircle(color = Color(0xFF0A0A0D), radius = w * 0.47f, center = c)
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
                    radius = w * 0.36f,
                    center = c,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = w * 0.17f,
                    center = c,
                )
                drawCircle(color = Color(0xFF0E0E12), radius = w * 0.045f, center = c)
                // Mini brushed silver tonearm
                drawLine(
                    color = Color(0xFFD6D8DE),
                    start = Offset(w * 0.86f, h * 0.16f),
                    end = Offset(w * 0.62f, h * 0.54f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            PlayerArtworkStyle.FRAMED -> {
                drawRoundRect(
                    color = Color(0xFF28262E),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
                )
                val inset = w * 0.14f
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), Color(0xFF17171D))),
                    topLeft = Offset(inset, inset),
                    size = Size(w - inset * 2, h - inset * 2),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
            }
            PlayerArtworkStyle.GLASS -> {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.24f), accent.copy(alpha = 0.35f), Color(0xFF16161C)),
                    ),
                    cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.32f),
                    cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            PlayerArtworkStyle.CASSETTE -> {
                val top = h * 0.16f
                val ch = h * 0.68f
                drawRoundRect(
                    color = Color(0xFF23232A),
                    topLeft = Offset(0f, top),
                    size = Size(w, ch),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.7f),
                    topLeft = Offset(w * 0.1f, top + ch * 0.14f),
                    size = Size(w * 0.8f, ch * 0.34f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
                drawCircle(color = Color(0xFF0E0E12), radius = w * 0.09f, center = Offset(w * 0.34f, top + ch * 0.7f))
                drawCircle(color = Color(0xFF0E0E12), radius = w * 0.09f, center = Offset(w * 0.66f, top + ch * 0.7f))
            }
        }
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
            // Stacked horizontal bar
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
