package com.auren.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.playback.EqualizerBridge
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import kotlin.math.roundToInt

/**
 * Studio-grade vertical Equalizer sheet with live cubic frequency response curve,
 * precision vertical drag/tap faders (60 Hz - 14 kHz), tabular dB readouts, and preset strip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerEqualizerSheet(
    equalizerEnabled: Boolean,
    selectedPreset: String,
    customBands: List<Float>,
    accentColor: Color,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onChangeCustomBands: (List<Float>) -> Unit,
    onDismiss: () -> Unit,
) {
    val resolvedPresetBands = remember(selectedPreset, customBands) {
        if (selectedPreset.equals(EqualizerBridge.CUSTOM_PRESET, ignoreCase = true)) {
            EqualizerBridge.clampBands(customBands)
        } else {
            EqualizerBridge.presetBands(selectedPreset)
        }
    }
    var liveBands by remember { mutableStateOf(resolvedPresetBands) }
    var isDragging by remember { mutableStateOf(false) }
    val latestLiveBands by rememberUpdatedState(liveBands)

    LaunchedEffect(resolvedPresetBands, isDragging) {
        if (!isDragging) {
            liveBands = resolvedPresetBands
        }
    }

    val activeTint by animateColorAsState(
        targetValue = if (equalizerEnabled) accentColor else Color(0xFF6B6B74),
        animationSpec = tween(220),
        label = "eq_tint",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF0E0E12),
        contentColor = AurenTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .testTag("eq_sheet_root"),
        ) {
            // Studio header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(activeTint.copy(alpha = 0.14f))
                            .border(0.75.dp, activeTint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = activeTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text("Equalizer", style = AurenEditorialType.serifSection, color = AurenTextPrimary)
                        Text(
                            if (equalizerEnabled) "$selectedPreset • 5-band console" else "Bypassed",
                            style = MaterialTheme.typography.bodySmall,
                            color = AurenTextSecondary,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                val flat = listOf(0f, 0f, 0f, 0f, 0f)
                                liveBands = flat
                                isDragging = false
                                onSelectPreset("Flat")
                                EqualizerBridge.setPreset("Flat")
                            }
                            .testTag("eq_reset_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = "Reset equalizer",
                            tint = AurenTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Switch(
                        checked = equalizerEnabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0A0A0B),
                            checkedTrackColor = accentColor,
                            uncheckedThumbColor = AurenTextSecondary,
                            uncheckedTrackColor = Color(0xFF23232A),
                        ),
                        modifier = Modifier.testTag("eq_enable_switch"),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Live smooth frequency response curve display
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF141419))
                    .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("+15", style = AurenEditorialType.tabularMeta.copy(fontSize = 9.sp), color = AurenTextMuted)
                    Spacer(Modifier.weight(1f))
                    Text("0", style = AurenEditorialType.tabularMeta.copy(fontSize = 9.sp), color = AurenTextMuted)
                    Spacer(Modifier.weight(1f))
                    Text("-15", style = AurenEditorialType.tabularMeta.copy(fontSize = 9.sp), color = AurenTextMuted)
                }
                StudioCurveCanvas(
                    bands = liveBands,
                    tint = activeTint,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 26.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            // Horizontal preset pill strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val allPresets = remember { EqualizerBridge.availablePresets + EqualizerBridge.CUSTOM_PRESET }
                allPresets.forEach { preset ->
                    val isSelected = selectedPreset.equals(preset, ignoreCase = true)
                    GlassControlPill(
                        selected = isSelected && equalizerEnabled,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable {
                                if (!equalizerEnabled) onToggleEnabled(true)
                                onSelectPreset(preset)
                                liveBands = if (preset == EqualizerBridge.CUSTOM_PRESET) {
                                    EqualizerBridge.clampBands(customBands)
                                } else {
                                    EqualizerBridge.presetBands(preset)
                                }
                            }
                            .testTag("eq_preset_${preset.lowercase().replace(" ", "_")}"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (isSelected && equalizerEnabled) AurenTextPrimary else AurenTextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Studio 5-band vertical fader console
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF141419))
                    .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 10.dp, vertical = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    val labels = EqualizerBridge.bandLabels
                    liveBands.forEachIndexed { idx, bandVal ->
                        StudioVerticalFader(
                            label = labels.getOrElse(idx) { "B${idx + 1}" },
                            value = bandVal,
                            enabled = equalizerEnabled,
                            accentColor = activeTint,
                            onDragStateChange = { dragging -> isDragging = dragging },
                            onValueChange = { updated ->
                                val next = EqualizerBridge.updateBand(latestLiveBands, idx, updated)
                                liveBands = next
                                if (!equalizerEnabled) onToggleEnabled(true)
                                EqualizerBridge.setCustomBands(next)
                            },
                            onValueChangeFinished = {
                                isDragging = false
                                onChangeCustomBands(latestLiveBands)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_slider_$idx"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioCurveCanvas(
    bands: List<Float>,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // Subtle horizontal reference grid lines (+15, 0, -15 dB)
        listOf(0.08f, 0.5f, 0.92f).forEachIndexed { i, frac ->
            val y = h * frac
            drawLine(
                color = Color.White.copy(alpha = if (i == 1) 0.16f else 0.06f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (i == 1) 1.5f else 1f,
            )
        }

        if (bands.isEmpty()) return@Canvas
        val stepX = if (bands.size > 1) w / (bands.size - 1) else w
        val pts = bands.mapIndexed { idx, v ->
            val clamped = v.coerceIn(-1f, 1f)
            val y = midY - clamped * (h * 0.42f)
            Offset(idx * stepX, y)
        }

        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val ctrlX = (p0.x + p1.x) / 2f
                cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(pts.last().x, h)
            lineTo(pts.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.02f)),
            ),
        )
        drawPath(
            path = linePath,
            color = tint,
            style = Stroke(width = 4f, cap = StrokeCap.Round),
        )
        pts.forEach { p ->
            drawCircle(color = tint.copy(alpha = 0.26f), radius = 10f, center = p)
            drawCircle(color = Color(0xFF0E0E12), radius = 5.5f, center = p)
            drawCircle(color = AurenTextPrimary, radius = 3.2f, center = p)
        }
    }
}

@Composable
private fun StudioVerticalFader(
    label: String,
    value: Float,
    enabled: Boolean,
    accentColor: Color,
    onDragStateChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var heightPx by remember { mutableStateOf(1f) }
    val clamped = value.coerceIn(-1f, 1f)
    val currentValue by rememberUpdatedState(clamped)
    val latestOnDragStateChange by rememberUpdatedState(onDragStateChange)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val latestHaptic by rememberUpdatedState(haptic)

    val dbText = remember(clamped) {
        val db = (clamped * 15f).roundToInt()
        when {
            db > 0 -> "+$db"
            else -> "$db"
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "${dbText} dB",
            style = AurenEditorialType.tabularMeta.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (enabled && clamped != 0f) accentColor else AurenTextMuted,
            maxLines = 1,
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(176.dp)
                .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentValue != 0f) {
                                latestHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnDragStateChange(true)
                            latestOnValueChange(0f)
                            latestOnValueChangeFinished()
                        },
                        onTap = { offset ->
                            val raw = ((1f - (offset.y / heightPx).coerceIn(0f, 1f)) * 2f - 1f).coerceIn(-1f, 1f)
                            val snapped = EqualizerBridge.snapCenterDetent(raw)
                            if (snapped == 0f || snapped == 1f || snapped == -1f) {
                                latestHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnDragStateChange(true)
                            latestOnValueChange(snapped)
                            latestOnValueChangeFinished()
                        },
                    )
                }
                .pointerInput(enabled) {
                    var lastDetent = Int.MIN_VALUE
                    detectVerticalDragGestures(
                        onDragStart = {
                            lastDetent = when (currentValue) {
                                0f -> 0
                                1f -> 1
                                -1f -> -1
                                else -> Int.MIN_VALUE
                            }
                            latestOnDragStateChange(true)
                        },
                        onDragEnd = {
                            lastDetent = Int.MIN_VALUE
                            latestOnValueChangeFinished()
                        },
                        onDragCancel = {
                            lastDetent = Int.MIN_VALUE
                            latestOnValueChangeFinished()
                        },
                    ) { change, _ ->
                        change.consume()
                        val raw = ((1f - (change.position.y / heightPx).coerceIn(0f, 1f)) * 2f - 1f).coerceIn(-1f, 1f)
                        val snapped = EqualizerBridge.snapCenterDetent(raw)
                        val detentNow = when (snapped) {
                            0f -> 0
                            1f -> 1
                            -1f -> -1
                            else -> Int.MIN_VALUE
                        }
                        if (detentNow != Int.MIN_VALUE && detentNow != lastDetent) {
                            latestHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        lastDetent = detentNow
                        latestOnValueChange(snapped)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val pad = 12.dp.toPx()
                val usableH = (size.height - pad * 2f).coerceAtLeast(1f)
                val midY = pad + usableH / 2f
                val thumbY = midY - clamped * (usableH / 2f)

                // Subtle studio tick marks
                for (i in 0..8) {
                    val ty = pad + usableH * (i / 8f)
                    val tickW = if (i == 4) 14.dp.toPx() else 7.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = if (i == 4) 0.22f else 0.08f),
                        start = Offset(cx - tickW, ty),
                        end = Offset(cx - 5.dp.toPx(), ty),
                        strokeWidth = 1.5f,
                    )
                    drawLine(
                        color = Color.White.copy(alpha = if (i == 4) 0.22f else 0.08f),
                        start = Offset(cx + 5.dp.toPx(), ty),
                        end = Offset(cx + tickW, ty),
                        strokeWidth = 1.5f,
                    )
                }

                // Track groove
                drawRoundRect(
                    color = Color(0xFF23232B),
                    topLeft = Offset(cx - 2.5.dp.toPx(), pad),
                    size = Size(5.dp.toPx(), usableH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )

                // Active bipolar gain bar anchored at 0 dB center line
                val topBar = minOf(midY, thumbY)
                val barH = kotlin.math.abs(midY - thumbY)
                if (barH > 1f) {
                    drawRoundRect(
                        color = accentColor.copy(alpha = if (enabled) 0.92f else 0.35f),
                        topLeft = Offset(cx - 2.5.dp.toPx(), topBar),
                        size = Size(5.dp.toPx(), barH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }

                // Hardware metallic fader cap
                drawRoundRect(
                    color = Color(0xFF1A1A20),
                    topLeft = Offset(cx - 12.dp.toPx(), thumbY - 7.dp.toPx()),
                    size = Size(24.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = if (enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.35f),
                    topLeft = Offset(cx - 12.dp.toPx(), thumbY - 7.dp.toPx()),
                    size = Size(24.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
                drawLine(
                    color = accentColor,
                    start = Offset(cx - 6.dp.toPx(), thumbY),
                    end = Offset(cx + 6.dp.toPx(), thumbY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
            ),
            color = AurenTextSecondary,
            maxLines = 1,
        )
    }
}
