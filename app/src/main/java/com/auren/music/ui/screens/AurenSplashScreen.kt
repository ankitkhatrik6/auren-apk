package com.auren.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenSilverAccent
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shared concentric harmonic aperture mark matching AUREN's launcher & notification icon.
 * Supports self-drawing ring progress, outward expansion, adaptive glow, and orbital rotation
 * without duplicating geometry across splash, header, and onboarding.
 */
@Composable
fun AurenApertureMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    tint: Color = AurenTextPrimary,
    strokeScale: Float = 1f,
    outerRingProgress: Float = 1f,
    outerArcProgress: Float = 1f,
    innerRingProgress: Float = 1f,
    outerRingScale: Float = 1f,
    innerRingScale: Float = 1f,
    dotScale: Float = 1f,
    arcRotationDeg: Float = 0f,
    glowAlpha: Float = 0f,
    glowColor: Color = tint,
) {
    Canvas(modifier = modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f
        val sw = (this.size.minDimension * 0.064f) * strokeScale
        // Reserve room for full stroke width + rounded caps so edges never clip at top/bottom/sides
        val safeR = (r - sw * 1.1f).coerceAtLeast(1f)

        // Soft ambient glow ring when active (splash reveal or live playback)
        if (glowAlpha > 0.005f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = (0.30f * glowAlpha).coerceIn(0f, 1f)),
                        glowColor.copy(alpha = (0.08f * glowAlpha).coerceIn(0f, 1f)),
                        Color.Transparent,
                    ),
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
            )
            drawCircle(
                color = glowColor.copy(alpha = (0.24f * glowAlpha).coerceIn(0f, 1f)),
                radius = safeR * 0.94f * outerRingScale,
                center = c,
                style = Stroke(width = sw * 1.8f),
            )
        }

        // Outer subtle concentric ring (self-drawing outward from top)
        val outerR = safeR * 0.94f * outerRingScale
        if (outerRingProgress > 0.005f && outerR > 0.5f) {
            drawArc(
                color = tint.copy(alpha = 0.28f * outerRingProgress.coerceIn(0f, 1f)),
                startAngle = -90f,
                sweepAngle = 360f * outerRingProgress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(c.x - outerR, c.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }

        // Outer luminous rounded arc hugging the outer ring (-52° to +160°, matching app icon)
        if (outerArcProgress > 0.005f && outerR > 0.5f) {
            drawArc(
                color = tint.copy(alpha = 0.90f * outerArcProgress.coerceIn(0f, 1f)),
                startAngle = -52f + arcRotationDeg,
                sweepAngle = 212f * outerArcProgress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(c.x - outerR, c.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }

        // Inner concentric ring (self-drawing & expanding from the core dot)
        val innerR = safeR * 0.56f * innerRingScale
        if (innerRingProgress > 0.005f && innerR > 0.5f) {
            drawArc(
                color = tint.copy(alpha = 0.54f * innerRingProgress.coerceIn(0f, 1f)),
                startAngle = -90f,
                sweepAngle = 360f * innerRingProgress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(c.x - innerR, c.y - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = sw * 0.85f, cap = StrokeCap.Round),
            )
        }

        // Center acoustic focal dot
        val dotR = safeR * 0.155f * dotScale
        if (dotR > 0.25f) {
            drawCircle(
                color = tint,
                radius = dotR,
                center = c,
            )
        }
    }
}

/**
 * Isolated live-playback wrapper so the infinite orbital & breathing transition
 * is ONLY composed when audio is actively playing (zero idle GPU/recomposition cost).
 */
@Composable
private fun PlayingApertureMark(
    size: Dp,
    tint: Color,
) {
    val transition = rememberInfiniteTransition(label = "auren_live_mark")
    val orbitDeg by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "auren_arc_orbit",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auren_dot_pulse",
    )
    AurenApertureMark(
        size = size,
        tint = tint,
        dotScale = 0.90f + 0.26f * pulse,
        innerRingScale = 0.97f + 0.05f * pulse,
        arcRotationDeg = orbitDeg,
        glowAlpha = 0.35f + 0.45f * pulse,
        glowColor = tint,
    )
}

/** Refined AUREN editorial wordmark for headers, splash, and onboarding. */
@Composable
fun AurenWordmark(
    modifier: Modifier = Modifier,
    accentColor: Color = AurenTextPrimary,
    showMark: Boolean = true,
    isPlaying: Boolean = false,
) {
    val reducedMotion = LocalReducedMotion.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showMark) {
            if (isPlaying && !reducedMotion) {
                PlayingApertureMark(size = 20.dp, tint = accentColor)
            } else {
                AurenApertureMark(size = 20.dp, tint = accentColor)
            }
        }
        Text(
            text = "AUREN",
            style = AurenEditorialType.wordmark.copy(fontSize = 15.sp, letterSpacing = 4.6.sp),
            color = AurenTextPrimary,
        )
    }
}

/**
 * Pure-black animated splash reveal with outward self-drawing concentric rings,
 * soft adaptive glow halo, one-pass diagonal shimmer sweep, and the new
 * "Pure sound. Zero noise." tagline (~1.35s total).
 */
@Composable
fun AurenSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val adaptiveVibrant = LocalAurenColors.current.adaptive.vibrant
    val glowTint = remember(adaptiveVibrant) {
        if (adaptiveVibrant.alpha > 0.01f) adaptiveVibrant else AurenSilverAccent
    }

    val dotScale = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val innerProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val innerScale = remember { Animatable(if (reducedMotion) 1f else 0.32f) }
    val outerProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val outerScale = remember { Animatable(if (reducedMotion) 1f else 0.56f) }
    val arcProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val arcSpin = remember { Animatable(if (reducedMotion) 0f else -36f) }
    val glowIntensity = remember { Animatable(if (reducedMotion) 0.4f else 0f) }
    val wordmarkAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val taglineAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val shimmerProgress = remember { Animatable(if (reducedMotion) 1.5f else -0.4f) }
    val exitAlpha = remember { Animatable(1f) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            delay(320L)
            exitAlpha.animateTo(0f, tween(200, easing = smoothOut))
            onFinished()
            return@LaunchedEffect
        }

        // Beat 1: Center dot ignition + adaptive glow bloom
        launch {
            dotScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.65f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
        launch {
            glowIntensity.animateTo(1f, tween(520, easing = smoothOut))
            glowIntensity.animateTo(0.45f, tween(580, easing = smoothOut))
        }

        // Beat 2: Inner concentric ring self-draws & expands outward
        delay(80L)
        launch { innerProgress.animateTo(1f, tween(520, easing = smoothOut)) }
        launch { innerScale.animateTo(1f, tween(580, easing = smoothOut)) }

        // Beat 3: Outer ring expands outward + signature arc sweeps into icon lock-up
        delay(95L)
        launch { outerProgress.animateTo(1f, tween(560, easing = smoothOut)) }
        launch { outerScale.animateTo(1f, tween(640, easing = smoothOut)) }
        delay(55L)
        launch { arcProgress.animateTo(1f, tween(600, easing = smoothOut)) }
        launch { arcSpin.animateTo(0f, tween(660, easing = smoothOut)) }

        // Beat 4: Wordmark rise, diagonal metallic shimmer sweep, and tagline reveal
        delay(170L)
        launch { wordmarkAlpha.animateTo(1f, tween(380, easing = smoothOut)) }
        delay(90L)
        launch { shimmerProgress.animateTo(1.5f, tween(660, easing = smoothOut)) }
        launch { taglineAlpha.animateTo(1f, tween(380, easing = smoothOut)) }

        // Beat 5: Crisp dissolve into ready Home / Onboarding
        delay(560L)
        exitAlpha.animateTo(0f, tween(300, easing = smoothOut))
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(Color(0xFF000000))
            .testTag("auren_splash"),
        contentAlignment = Alignment.Center,
    ) {
        // Wide ambient adaptive bloom behind the aperture lock-up
        Canvas(modifier = Modifier.size(340.dp)) {
            val g = glowIntensity.value
            if (g > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowTint.copy(alpha = 0.16f * g),
                            glowTint.copy(alpha = 0.05f * g),
                            Color.Transparent,
                        ),
                        radius = size.minDimension * 0.5f,
                    ),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    // Subtle single-pass diagonal metallic shimmer across the logo & wordmark
                    val s = shimmerProgress.value
                    if (s in -0.25f..1.35f) {
                        val bandWidth = size.width * 0.42f
                        val startX = (size.width + bandWidth * 2f) * s - bandWidth
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.30f),
                                    Color.Transparent,
                                ),
                                start = Offset(startX, 0f),
                                end = Offset(startX + bandWidth, size.height * 0.65f),
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                }
                // Generous padding inside the offscreen buffer so rings and glow never clip at edges
                .padding(horizontal = 36.dp, vertical = 40.dp),
        ) {
            AurenApertureMark(
                size = 96.dp,
                tint = AurenTextPrimary,
                outerRingProgress = outerProgress.value,
                outerArcProgress = arcProgress.value,
                innerRingProgress = innerProgress.value,
                outerRingScale = outerScale.value,
                innerRingScale = innerScale.value,
                dotScale = dotScale.value,
                arcRotationDeg = arcSpin.value,
                glowAlpha = glowIntensity.value,
                glowColor = glowTint,
            )
            Spacer(Modifier.height(26.dp))
            Text(
                text = "AUREN",
                style = AurenEditorialType.wordmark.copy(fontSize = 23.sp, letterSpacing = 8.4.sp),
                color = AurenTextPrimary,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = (1f - wordmarkAlpha.value) * 10f
                },
            )
            Spacer(Modifier.height(9.dp))
            Text(
                text = "Pure sound. Zero noise.",
                style = AurenEditorialType.tabularMeta.copy(
                    fontSize = 12.sp,
                    letterSpacing = 1.6.sp,
                ),
                color = AurenTextSecondary.copy(alpha = 0.80f),
                modifier = Modifier.graphicsLayer {
                    alpha = taglineAlpha.value
                    translationY = (1f - taglineAlpha.value) * 6f
                },
            )
        }
    }
}
