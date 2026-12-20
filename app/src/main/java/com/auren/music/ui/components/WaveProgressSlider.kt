package com.auren.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.auren.music.ui.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Refined animated wave progress bar with adaptive-tinted outlined circular ring thumb.
 * Ripples calmly while playing, flattens cleanly when paused or reduced motion is enabled,
 * and stops its frame clock completely when idle (zero background recompositions).
 */
@Composable
fun WaveProgressSlider(
    value: Float,
    isPlaying: Boolean,
    activeColor: Color,
    highlightColor: Color,
    inactiveColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value) }
    val displayValue = if (isDragging) dragValue else value.coerceIn(0f, 1f)

    val shouldAnimateWave = isPlaying && !reducedMotion
    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = if (shouldAnimateWave) 1f else 0f,
        animationSpec = spring(stiffness = 180f, dampingRatio = 0.78f),
        label = "wave_amplitude",
    )

    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldAnimateWave) {
        if (!shouldAnimateWave) return@LaunchedEffect
        var lastFrameNs = withFrameNanos { it }
        val speedRadPerSec = (2.0 * PI / 1.8).toFloat()
        val twoPi = (2.0 * PI).toFloat()
        while (true) {
            withFrameNanos { frameNs ->
                val dt = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNs = frameNs
                phase = (phase + dt * speedRadPerSec) % twoPi
            }
        }
    }

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.24f else 1f,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.68f),
        label = "thumb_scale",
    )

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(displayValue, 0f..1f)
                setProgress { target ->
                    val clamped = target.coerceIn(0f, 1f)
                    currentOnValueChange(clamped)
                    currentOnValueChangeFinished(clamped)
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val pad = 12.dp.toPx()
                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                    val fraction = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                    currentOnValueChange(fraction)
                    currentOnValueChangeFinished(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val pad = 12.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        dragValue = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        currentOnValueChange(dragValue)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val pad = 12.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        dragValue = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        currentOnValueChange(dragValue)
                    },
                    onDragEnd = {
                        isDragging = false
                        currentOnValueChangeFinished(dragValue)
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                )
            },
    ) {
        val horizontalPad = 12.dp.toPx()
        val trackStartX = horizontalPad
        val trackEndX = (size.width - horizontalPad).coerceAtLeast(trackStartX + 1f)
        val trackWidth = trackEndX - trackStartX
        val centerY = size.height / 2f
        val thumbX = trackStartX + (trackWidth * displayValue)

        // Inactive translucent hairline track
        drawLine(
            color = inactiveColor,
            start = Offset(thumbX, centerY),
            end = Offset(trackEndX, centerY),
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Active wave (or crisp straight line when paused/reduced-motion)
        val activeLen = (thumbX - trackStartX).coerceAtLeast(0f)
        if (activeLen > 0f) {
            val amplitudePx = 3.8.dp.toPx() * waveAmplitudeFactor
            val wavelengthPx = 26.dp.toPx()
            val stepPx = 2.5.dp.toPx()
            val path = Path()
            var x = trackStartX
            var first = true
            while (x <= thumbX) {
                val dist = x - trackStartX
                val taper = ((thumbX - x) / 14.dp.toPx()).coerceIn(0f, 1f)
                val angle = (dist / wavelengthPx) * (2f * PI.toFloat()) - phase
                val y = centerY + sin(angle) * amplitudePx * taper
                if (first) {
                    path.moveTo(x, y)
                    first = false
                } else {
                    path.lineTo(x, y)
                }
                x += stepPx
            }
            path.lineTo(thumbX, centerY)

            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    colors = listOf(activeColor.copy(alpha = 0.85f), highlightColor),
                    startX = trackStartX,
                    endX = thumbX.coerceAtLeast(trackStartX + 1f),
                ),
                style = Stroke(
                    width = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        // Subtle atmospheric halo behind the circular ring thumb
        drawCircle(
            color = highlightColor.copy(alpha = if (isDragging) 0.24f else 0.12f),
            radius = 13.dp.toPx() * thumbScale,
            center = Offset(thumbX, centerY),
        )

        // Outlined circular ring with dark graphite inner cushion & adaptive dot
        val outerRadius = 7.8.dp.toPx() * thumbScale
        val innerDotRadius = 3.0.dp.toPx() * (if (isDragging) 1.22f else 1f)
        drawCircle(
            color = Color(0xFF141418).copy(alpha = 0.94f),
            radius = outerRadius,
            center = Offset(thumbX, centerY),
        )
        drawCircle(
            color = Color(0xFFF5F3F0),
            radius = outerRadius,
            center = Offset(thumbX, centerY),
            style = Stroke(width = 1.75.dp.toPx()),
        )
        drawCircle(
            color = activeColor,
            radius = innerDotRadius,
            center = Offset(thumbX, centerY),
        )
    }
}
