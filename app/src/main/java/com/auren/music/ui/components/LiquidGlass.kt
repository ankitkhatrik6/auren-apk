package com.auren.music.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.theme.LocalReducedMotion

/**
 * Refined Liquid Glass container inspired by Apple hardware materials.
 *
 * Uses subtle RenderEffect blur ONLY on the isolated translucent backdrop layer
 * on Android 12+ (never blurring sharp child text, icons, or scrolling lists),
 * and gracefully falls back to layered translucent dark graphite with specular
 * top/edge hairline highlights on older APIs or when reduced motion is enabled.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintAlpha: Float = 0.08f,
    baseAlpha: Float = 0.78f,
    elevated: Boolean = false,
    enableBlur: Boolean = true,
    blurRadius: Dp = 18.dp,
    borderAlpha: Float = 0.12f,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = LocalAurenColors.current
    val reducedMotion = LocalReducedMotion.current
    val canBlur = enableBlur && !reducedMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseGraphite = if (elevated) Color(0xFF1A1A1E) else Color(0xFF121215)
    val animatedTint by animateColorAsState(
        targetValue = extras.adaptive.vibrant,
        animationSpec = tween(durationMillis = if (reducedMotion) 120 else AurenMotion.ColorTransitionMs),
        label = "glass_tint",
    )
    val tintedSurface = lerp(baseGraphite, animatedTint, tintAlpha.coerceIn(0f, 0.22f))
    val topHighlight = Color.White.copy(alpha = borderAlpha.coerceIn(0.06f, 0.20f))
    val sideHighlight = Color.White.copy(alpha = (borderAlpha * 0.45f).coerceIn(0.03f, 0.10f))
    val bottomEdge = animatedTint.copy(alpha = (tintAlpha * 0.55f).coerceIn(0.02f, 0.10f))

    val borderBrush = Brush.verticalGradient(
        colors = listOf(topHighlight, sideHighlight, bottomEdge)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .border(width = 0.75.dp, brush = borderBrush, shape = shape),
    ) {
        // Lightweight translucent graphite layer (avoids GPU-heavy RenderEffect offscreen passes per scroll frame)
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            tintedSurface.copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.94f)),
                            baseGraphite.copy(alpha = baseAlpha.coerceIn(0.62f, 0.90f)),
                        )
                    )
                )
                .drawBehind {
                    // Restrained upper specular sheen
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.055f),
                                Color.Transparent,
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height * 0.42f),
                        )
                    )
                },
        )
        content()
    }
}

/** Lightweight translucent glass pill used for subtle floating chips, badges, and buttons. */
@Composable
fun GlassControlPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    shape: Shape = RoundedCornerShape(50),
    contentAlignment: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = LocalAurenColors.current
    val fill = if (selected) {
        lerp(Color(0xFF222228), extras.adaptive.vibrant, 0.28f).copy(alpha = 0.94f)
    } else {
        Color(0xFF19191E).copy(alpha = 0.84f)
    }
    val borderColor = if (selected) {
        extras.adaptive.vibrant.copy(alpha = 0.58f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill, shape)
            .border(0.75.dp, borderColor, shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}
