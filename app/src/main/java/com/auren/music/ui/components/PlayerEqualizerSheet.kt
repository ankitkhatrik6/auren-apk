package com.auren.music.ui.components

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
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.playback.EqualizerBridge
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary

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
    // Track live dragged slider positions smoothly without waiting on DataStore round-trips
    val resolvedPresetBands = remember(selectedPreset, customBands) {
        if (selectedPreset.equals(EqualizerBridge.CUSTOM_PRESET, ignoreCase = true)) {
            EqualizerBridge.clampBands(customBands)
        } else {
            EqualizerBridge.presetBands(selectedPreset)
        }
    }
    var liveBands by remember(selectedPreset, customBands) { mutableStateOf(resolvedPresetBands) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121216),
        contentColor = AurenTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
        ) {
            // Header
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
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text("Equalizer", style = AurenEditorialType.serifSection, color = AurenTextPrimary)
                        Text(
                            if (equalizerEnabled) "$selectedPreset profile active" else "Bypassed • Flat response",
                            style = MaterialTheme.typography.bodySmall,
                            color = AurenTextSecondary,
                        )
                    }
                }
                Switch(
                    checked = equalizerEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF0A0A0B),
                        checkedTrackColor = accentColor,
                        uncheckedTrackColor = Color(0xFF26262C),
                        uncheckedThumbColor = AurenTextSecondary,
                    ),
                    modifier = Modifier.testTag("eq_sheet_toggle"),
                )
            }

            Spacer(Modifier.height(16.dp))

            // Live 5-band frequency response preview
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                shape = RoundedCornerShape(18.dp),
                tintAlpha = if (equalizerEnabled) 0.10f else 0.02f,
                baseAlpha = 0.80f,
                enableBlur = false,
            ) {
                EqualizerContourPreview(
                    bands = if (equalizerEnabled) liveBands else listOf(0f, 0f, 0f, 0f, 0f),
                    accentColor = if (equalizerEnabled) accentColor else Color.White.copy(alpha = 0.28f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            // Presets
            Text(
                "Presets",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
                color = AurenTextSecondary,
            )
            Spacer(Modifier.height(10.dp))

            val presets = EqualizerBridge.availablePresets + EqualizerBridge.CUSTOM_PRESET
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { preset ->
                            val isSelected = equalizerEnabled && (
                                selectedPreset.equals(preset, ignoreCase = true) ||
                                    (preset == "Warmth" && selectedPreset.equals("Crimson Warmth", ignoreCase = true))
                                )
                            val bg by animateColorAsState(
                                targetValue = if (isSelected) accentColor.copy(alpha = 0.20f) else Color(0xFF1A1A20),
                                animationSpec = tween(160),
                                label = "eq_preset_bg",
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (isSelected) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.09f),
                                animationSpec = tween(160),
                                label = "eq_preset_border",
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bg)
                                    .border(0.75.dp, borderColor, RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (!equalizerEnabled) onToggleEnabled(true)
                                        if (preset == EqualizerBridge.CUSTOM_PRESET) {
                                            liveBands = EqualizerBridge.clampBands(customBands)
                                            onChangeCustomBands(liveBands)
                                        } else {
                                            liveBands = EqualizerBridge.presetBands(preset)
                                            onSelectPreset(preset)
                                        }
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("eq_preset_${preset.lowercase().replace(" ", "_")}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                    ),
                                    color = if (isSelected) AurenTextPrimary else AurenTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Manual 5-band sliders
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Manual 5-band EQ",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
                    color = AurenTextSecondary,
                )
                GlassControlPill(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable {
                            val flat = listOf(0f, 0f, 0f, 0f, 0f)
                            liveBands = flat
                            onSelectPreset("Flat")
                        }
                        .testTag("eq_reset_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.Filled.RestartAlt,
                            contentDescription = "Reset equalizer to flat",
                            tint = AurenTextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            "Reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = AurenTextSecondary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF17171C))
                    .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                EqualizerBridge.bandLabels.forEachIndexed { idx, freq ->
                    val bandVal = liveBands.getOrElse(idx) { 0f }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = freq,
                            style = AurenEditorialType.tabularMeta.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = AurenTextSecondary,
                            modifier = Modifier.width(56.dp),
                        )
                        Slider(
                            value = bandVal,
                            onValueChange = { next ->
                                val updated = liveBands.toMutableList()
                                while (updated.size < 5) updated.add(0f)
                                updated[idx] = next.coerceIn(-1f, 1f)
                                liveBands = updated
                                if (!equalizerEnabled) onToggleEnabled(true)
                                EqualizerBridge.setCustomBands(updated)
                            },
                            onValueChangeFinished = {
                                if (!equalizerEnabled) onToggleEnabled(true)
                                onChangeCustomBands(liveBands)
                            },
                            valueRange = -1f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = if (equalizerEnabled) AurenTextPrimary else AurenTextMuted,
                                activeTrackColor = if (equalizerEnabled) accentColor else Color.White.copy(alpha = 0.25f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.10f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_slider_$idx"),
                        )
                        Text(
                            text = EqualizerBridge.formatDb(bandVal),
                            style = AurenEditorialType.tabularMeta.copy(fontSize = 11.sp),
                            color = if (equalizerEnabled) accentColor else AurenTextMuted,
                            modifier = Modifier.width(50.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerContourPreview(
    bands: List<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val safe = EqualizerBridge.clampBands(bands)

    Canvas(modifier = modifier) {
        val barCount = safe.size
        val slotW = size.width / barCount
        val barW = (slotW * 0.20f).coerceAtLeast(6.dp.toPx())
        val midY = size.height / 2f

        // Zero-dB center guide hairline
        drawLine(
            color = Color.White.copy(alpha = 0.12f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )

        val curvePath = Path()
        safe.forEachIndexed { idx, level ->
            val centerX = slotW * idx + slotW / 2f
            val normalizedHeight = ((level + 1f) / 2f).coerceIn(0.06f, 1f)
            val y = size.height * (1f - normalizedHeight)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.06f),
                topLeft = Offset(centerX - barW / 2f, 0f),
                size = Size(barW, size.height),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor, accentColor.copy(alpha = 0.35f)),
                ),
                topLeft = Offset(centerX - barW / 2f, y),
                size = Size(barW, (size.height - y).coerceAtLeast(6.dp.toPx())),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )

            if (idx == 0) {
                curvePath.moveTo(centerX, y)
            } else {
                val prevX = slotW * (idx - 1) + slotW / 2f
                val prevNorm = ((safe[idx - 1] + 1f) / 2f).coerceIn(0.06f, 1f)
                val prevY = size.height * (1f - prevNorm)
                val ctrlX = (prevX + centerX) / 2f
                curvePath.cubicTo(ctrlX, prevY, ctrlX, y, centerX, y)
            }
        }

        drawPath(
            path = curvePath,
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
