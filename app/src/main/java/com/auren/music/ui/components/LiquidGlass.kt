package com.auren.music.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.theme.LocalReducedMotion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Optical style presets modeled directly after Apple's iOS 26 `UIGlassEffect`
 * and Expo's `expo-glass-effect` (`glassEffectStyle: 'regular' | 'clear'`).
 */
enum class GlassEffectStyle {
    /** Crystal-clear optical lens: near-zero center blur, strong curved meniscus warp & prism edge. */
    CLEAR,

    /** Silky transparent frosted glass for text-heavy inputs, notices, and modern mini-player. */
    REGULAR,
}

/** Backwards-compatible alias used across existing AUREN screens. */
typealias LiquidGlassStyle = GlassEffectStyle

/** Resolved physical optical parameters for a [GlassEffectStyle] surface. */
data class LiquidGlassSpec(
    val blurDp: Float,
    val saturation: Float,
    val veilAlpha: Float,
    val rimWidthDp: Float,
    val refractionPx: Float,
    val chromaticPx: Float,
    val rimGlow: Float,
    val topSpecularAlpha: Float,
    val sideSpecularAlpha: Float,
    val innerTroughAlpha: Float,
    val domeSheenAlpha: Float,
)

/** Pure, unit-testable optical & SDF math powering crystal-clear Apple Liquid Glass parity. */
object LiquidGlassMath {
    fun specFor(style: GlassEffectStyle, elevated: Boolean): LiquidGlassSpec = when (style) {
        GlassEffectStyle.CLEAR -> LiquidGlassSpec(
            // Ultra-light optical soften so underlying art/text stays sharp and unmistakably bent
            blurDp = if (elevated) 1.8f else 1.2f,
            saturation = 1.78f,
            veilAlpha = if (elevated) 0.055f else 0.035f,
            rimWidthDp = if (elevated) 28f else 22f,
            refractionPx = if (elevated) 46f else 36f,
            chromaticPx = if (elevated) 4.4f else 3.4f,
            rimGlow = if (elevated) 1.05f else 0.90f,
            topSpecularAlpha = if (elevated) 0.44f else 0.34f,
            sideSpecularAlpha = if (elevated) 0.08f else 0.05f,
            innerTroughAlpha = if (elevated) 0.24f else 0.18f,
            domeSheenAlpha = if (elevated) 0.12f else 0.08f,
        )
        GlassEffectStyle.REGULAR -> LiquidGlassSpec(
            // Refined transparent frost (never milky opaque gray) with strong curved edge lensing
            blurDp = if (elevated) 10.5f else 8.5f,
            saturation = 1.60f,
            veilAlpha = if (elevated) 0.16f else 0.12f,
            rimWidthDp = if (elevated) 28f else 22f,
            refractionPx = if (elevated) 34f else 26f,
            chromaticPx = if (elevated) 3.0f else 2.2f,
            rimGlow = if (elevated) 0.94f else 0.80f,
            topSpecularAlpha = if (elevated) 0.36f else 0.28f,
            sideSpecularAlpha = if (elevated) 0.07f else 0.04f,
            innerTroughAlpha = if (elevated) 0.19f else 0.14f,
            domeSheenAlpha = if (elevated) 0.10f else 0.07f,
        )
    }

    /** Relative canvas translation placing the backdrop layer behind a floating glass element. */
    fun computeBackdropOffset(surfaceRootPos: Offset, backdropRootPos: Offset): Offset =
        Offset(
            x = -(surfaceRootPos.x - backdropRootPos.x),
            y = -(surfaceRootPos.y - backdropRootPos.y),
        )

    /** Safe clamped optical blur radius in pixels for Android RenderEffect. */
    fun clampBlurRadiusPx(blurDp: Float, density: Float): Float =
        (blurDp * density).coerceIn(0.6f, 72f)

    /** Clamps rounded-rectangle corner radius safely to half the smallest surface dimension. */
    fun clampCornerRadiusPx(rawRadiusPx: Float, widthPx: Float, heightPx: Float): Float {
        val maxR = min(widthPx, heightPx) * 0.5f
        return if (maxR <= 1f) 1f else rawRadiusPx.coerceIn(1f, maxR)
    }

    /**
     * Polynomial SDF smooth-minimum (`smin`) mirroring Apple's `UIGlassContainerEffect`
     * metaball liquid merging between adjacent glass shapes.
     */
    fun smoothMin(a: Float, b: Float, k: Float): Float {
        val safeK = k.coerceAtLeast(0.0001f)
        val h = max(safeK - abs(a - b), 0f) / safeK
        return min(a, b) - h * h * safeK * 0.25f
    }

    /**
     * Convex spherical glass meniscus profile (0 at flat interior -> 1 at steep curved lip).
     * Mirrors the exact cross-section used to refract pixels around rounded glass capsules.
     */
    fun computeBevelLensFactor(distInPx: Float, rimWidthPx: Float): Float {
        val w = rimWidthPx.coerceAtLeast(1f)
        val edgeT = (distInPx / w).coerceIn(0f, 1f)
        val u = 1f - edgeT
        val u2 = u * u
        val u4 = u2 * u2
        return sqrt(max(0f, u4)).coerceIn(0f, 1f)
    }
}

/**
 * Shared live backdrop recording handle.
 * Records scrolling content or player artwork once per frame into a single [GraphicsLayer]
 * so floating Liquid Glass controls sample real pixels behind them without recursive passes.
 */
@Stable
class LiquidGlassBackdropState(val layer: GraphicsLayer) {
    var rootPosition: Offset = Offset.Zero
    @Volatile var hasRecordedFrame: Boolean = false
    @Volatile var isRecording: Boolean = false
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Marks a container (placed BEHIND floating glass controls as a sibling, never wrapping them)
 * as the live backdrop source sampled by descendant [GlassView] / [LiquidGlassSurface] nodes.
 */
fun Modifier.liquidGlassBackdropSource(state: LiquidGlassBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        if (pos.x.isFinite() && pos.y.isFinite()) {
            state.rootPosition = pos
        }
    }
    .drawWithContent {
        if (state.layer.isReleased || state.isRecording || size.width < 1f || size.height < 1f) {
            drawContent()
            return@drawWithContent
        }
        state.isRecording = true
        try {
            state.layer.record {
                this@drawWithContent.drawContent()
            }
            state.hasRecordedFrame = true
        } finally {
            state.isRecording = false
        }
        if (!state.layer.isReleased) {
            drawLayer(state.layer)
        }
    }

/**
 * Borderless crystal-clear Apple iOS 26 Liquid Glass AGSL shader (`UIGlassEffect` / `expo-glass-effect`):
 * - Strong convex spherical meniscus SDF refraction visibly bending & magnifying pixels at the lip
 * - Crisp spectral RGB prismatic dispersion strictly concentrated along curved bevels & corners
 * - Delicate grazing directional light glints fading smoothly to zero on sides (ZERO white wireframe border!)
 * - Subtle dark inner meniscus trough for physical thick-slab depth without opaque dark backing
 * - Luminous jewel-tone saturation lift + interactive touch-point caustic bloom
 *
 * Strictly safe math: zero negative `pow()`, zero division by zero, clamped UV sampling.
 */
private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uRimWidth;
uniform float uRefractionStrength;
uniform float uChromaticAmount;
uniform float uSaturation;
uniform float uRimGlow;
uniform float uInnerTrough;
uniform float uDomeSheen;
uniform float4 uTintColor;
uniform float uTintAlpha;
uniform float uPressActive;
uniform float2 uPressPos;

float sdRoundRect(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 sdNormal(float2 p, float2 halfSize, float r) {
    float e = 1.5;
    float dx = sdRoundRect(p + float2(e, 0.0), halfSize, r) - sdRoundRect(p - float2(e, 0.0), halfSize, r);
    float dy = sdRoundRect(p + float2(0.0, e), halfSize, r) - sdRoundRect(p - float2(0.0, e), halfSize, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 0.0001 ? g / len : float2(0.0, -1.0);
}

half4 main(float2 fragCoord) {
    float2 safeSize = max(uSize, float2(2.0));
    float2 halfSize = safeSize * 0.5;
    float r = clamp(uCornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float d = sdRoundRect(p, halfSize, r);
    float distIn = max(-d, 0.0);
    float rimW = max(uRimWidth, 2.0);
    float edgeT = clamp(distIn / rimW, 0.0, 1.0);

    // Steep convex spherical meniscus profile: crystal-flat center, dramatic optical bend along edge
    float u = 1.0 - edgeT;
    float u2 = u * u;
    float u4 = u2 * u2;
    float lensCurve = u2 * (0.35 + 0.65 * u2);
    // Subtle corner-only magnification boost gives unmistakable liquid-droplet wrap
    float2 cornerP = max(abs(p) - (halfSize - float2(r)), float2(0.0));
    float cornerBoost = 1.0 + 0.48 * clamp(length(cornerP) / max(r, 1.0), 0.0, 1.0);

    float2 n = sdNormal(p, halfSize, r);

    // Inward Snell refraction pulling interior artwork cleanly around the curved glass lip
    float2 shift = -n * lensCurve * uRefractionStrength * cornerBoost;
    float2 chromaVec = -n * (u2 * 0.85 + u4 * 0.65) * uChromaticAmount * cornerBoost;

    float2 uvG = clamp(fragCoord + shift, float2(0.5), safeSize - float2(0.5));
    float2 uvR = clamp(uvG + chromaVec, float2(0.5), safeSize - float2(0.5));
    float2 uvB = clamp(uvG - chromaVec, float2(0.5), safeSize - float2(0.5));

    half4 gCol = content.eval(uvG);
    half rCh = content.eval(uvR).r;
    half bCh = content.eval(uvB).b;
    float3 rgb = float3(rCh, gCol.g, bCh);

    // Jewel-tone vibrancy lift without washing out or graying dark imagery
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    rgb = mix(float3(luma), rgb, uSaturation);

    // Whisper-light tinted optical body (genuinely transparent, never opaque gray/black)
    rgb = mix(rgb, uTintColor.rgb, uTintAlpha);

    // Subtle dark internal meniscus band inside the curved bevel for physical 3D glass thickness
    float troughCoord = (distIn - 5.8) / 5.0;
    float trough = exp(-(troughCoord * troughCoord)) * uInnerTrough;
    rgb *= (1.0 - trough);

    // Restrained directional grazing light (fades to ZERO along flat sides — no white outline box!)
    float lightTop = pow(clamp(dot(n, normalize(float2(-0.52, -0.85))), 0.0, 1.0), 2.4);
    float lightBottomRight = pow(clamp(dot(n, normalize(float2(0.56, 0.83))), 0.0, 1.0), 2.8);
    float grazingCorner = clamp(cornerBoost - 1.0, 0.0, 0.5) * 2.0;

    float razorLip = 1.0 - smoothstep(0.0, 1.8, distIn);
    float innerCausticCoord = (distIn - 2.4) / 2.2;
    float innerCaustic = exp(-(innerCausticCoord * innerCausticCoord));

    // Delicate iridescent prism shimmer strictly inside the curved corner bevel
    float prismMask = (1.0 - smoothstep(0.0, 7.5, distIn)) * (0.28 + 0.72 * grazingCorner) * (lightTop + lightBottomRight);
    float3 prismColor = mix(float3(0.52, 0.82, 1.0), float3(1.0, 0.72, 0.96), lightTop);

    float spec = razorLip * (0.34 * lightTop + 0.16 * lightBottomRight + 0.08 * grazingCorner)
        + innerCaustic * (0.22 * lightTop + 0.10 * lightBottomRight);
    rgb += float3(1.0) * (spec * uRimGlow);
    rgb += prismColor * (prismMask * 0.24 * uRimGlow);
    rgb += uTintColor.rgb * (razorLip * lightBottomRight * 0.28 * uRimGlow);

    // Whisper-soft upper dome specular sheen (zero heavy flat gradient bar)
    float domeY = clamp(1.0 - (fragCoord.y / max(safeSize.y * 0.50, 1.0)), 0.0, 1.0);
    rgb += float3(1.0) * (domeY * domeY * (1.0 - 0.65 * u) * uDomeSheen);

    // Fluid interactive touch-point caustic glow + grazing rim flare
    if (uPressActive > 0.001) {
        float touchDist = length(fragCoord - uPressPos);
        float maxR = max(safeSize.x, safeSize.y) * 0.78;
        float glowT = 1.0 - smoothstep(0.0, maxR, touchDist);
        float glow = glowT * glowT * uPressActive;
        rgb += float3(1.0) * (glow * 0.22);
        rgb += prismColor * (razorLip * glowT * 0.34 * uPressActive);
        rgb += uTintColor.rgb * (glow * 0.10);
    }

    return half4(clamp(rgb, 0.0, 1.0), max(gCol.a, 0.92));
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildLiquidGlassRenderEffect(
    shader: RuntimeShader,
    size: Size,
    cornerRadiusPx: Float,
    blurPx: Float,
    spec: LiquidGlassSpec,
    density: Float,
    tintColor: Color,
    veilAlpha: Float,
    pressActive: Float,
    pressPos: Offset,
): RenderEffect? = runCatching {
    val safeW = size.width.coerceAtLeast(2f)
    val safeH = size.height.coerceAtLeast(2f)
    val scaleFactor = (density / 2.75f).coerceIn(0.65f, 1.50f)

    shader.setFloatUniform("uSize", safeW, safeH)
    shader.setFloatUniform(
        "uCornerRadius",
        LiquidGlassMath.clampCornerRadiusPx(cornerRadiusPx, safeW, safeH),
    )
    shader.setFloatUniform("uRimWidth", (spec.rimWidthDp * density).coerceAtLeast(8f))
    shader.setFloatUniform("uRefractionStrength", spec.refractionPx * scaleFactor)
    shader.setFloatUniform("uChromaticAmount", spec.chromaticPx * scaleFactor)
    shader.setFloatUniform("uSaturation", spec.saturation)
    shader.setFloatUniform("uRimGlow", spec.rimGlow)
    shader.setFloatUniform("uInnerTrough", spec.innerTroughAlpha)
    shader.setFloatUniform("uDomeSheen", spec.domeSheenAlpha)
    shader.setFloatUniform("uTintColor", tintColor.red, tintColor.green, tintColor.blue, 1f)
    shader.setFloatUniform("uTintAlpha", veilAlpha.coerceIn(0.02f, 0.36f))

    val safePressX = if (pressPos.x.isFinite()) pressPos.x else safeW * 0.5f
    val safePressY = if (pressPos.y.isFinite()) pressPos.y else safeH * 0.5f
    shader.setFloatUniform("uPressActive", pressActive.coerceIn(0f, 1f))
    shader.setFloatUniform("uPressPos", safePressX, safePressY)

    val safeBlur = blurPx.coerceIn(0.6f, 72f)
    val blurEffect = RenderEffect.createBlurEffect(safeBlur, safeBlur, Shader.TileMode.CLAMP)
    val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    RenderEffect.createChainEffect(shaderEffect, blurEffect)
}.getOrNull()

/**
 * Primary Expo `GlassView` / Apple iOS 26 `UIGlassEffect` surface.
 *
 * Rendering tiers:
 * - Android 13+ (API 33+) with live backdrop: razor-clear center (`CLEAR`) or silky frost (`REGULAR`)
 *   + strong convex meniscus SDF refraction + curved-corner RGB prismatic dispersion + zero white border.
 * - Android 12 (API 31–32) with live backdrop: live backdrop slice + GPU blur + feather-thin grazing glint.
 * - API 24–30, Reduced Motion, or non-hosted inline pills: borderless ultra-transparent optical glass
 *   defined by soft elevation shadow, subtle inner thickness trough, and corner-only prism glints.
 */
@Composable
fun GlassView(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    glassEffectStyle: GlassEffectStyle = GlassEffectStyle.CLEAR,
    isInteractive: Boolean = false,
    tintColor: Color? = null,
    tintAlpha: Float = 0.06f,
    baseAlpha: Float = 0.24f,
    elevated: Boolean = false,
    enableBlur: Boolean = true,
    blurRadius: Dp? = null,
    borderAlpha: Float = 0.14f,
    darkScrimAlpha: Float = 0f,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = LocalAurenColors.current
    val reducedMotion = LocalReducedMotion.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val spec = remember(glassEffectStyle, elevated) { LiquidGlassMath.specFor(glassEffectStyle, elevated) }
    val targetTint = tintColor ?: extras.adaptive.vibrant
    val animatedTint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = if (reducedMotion) 120 else AurenMotion.ColorTransitionMs),
        label = "apple_glass_tint",
    )

    val canUseBackdropBlur = enableBlur && !reducedMotion && backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val canUseAgslRefraction = canUseBackdropBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val runtimeShader = remember(canUseAgslRefraction) {
        if (canUseAgslRefraction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull()
        } else null
    }

    var surfaceRootPos by remember { mutableStateOf(Offset.Zero) }
    var surfaceSize by remember { mutableStateOf(Size.Zero) }
    var isPressed by remember { mutableStateOf(false) }
    var pressPoint by remember { mutableStateOf(Offset.Zero) }

    val pressProgress by animateFloatAsState(
        targetValue = if (isInteractive && isPressed) 1f else 0f,
        animationSpec = if (isPressed) {
            spring(dampingRatio = 0.60f, stiffness = 580f)
        } else {
            tween(durationMillis = if (reducedMotion) 80 else 280)
        },
        label = "glass_press_progress",
    )
    val interactiveScaleX by animateFloatAsState(
        targetValue = if (isInteractive && isPressed && !reducedMotion) 1.038f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
        label = "glass_scale_x",
    )
    val interactiveScaleY by animateFloatAsState(
        targetValue = if (isInteractive && isPressed && !reducedMotion) 1.028f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 440f),
        label = "glass_scale_y",
    )

    val effectiveTintColor = lerp(
        Color.White,
        animatedTint,
        tintAlpha.coerceIn(0f, 0.72f),
    )
    val effectiveVeilAlpha = if (canUseBackdropBlur) {
        spec.veilAlpha
    } else {
        if (glassEffectStyle == GlassEffectStyle.CLEAR) {
            (baseAlpha * 0.42f).coerceIn(0.06f, 0.22f)
        } else {
            (baseAlpha * 0.60f).coerceIn(0.12f, 0.30f)
        }
    }

    val blurPx = remember(blurRadius, spec.blurDp, density.density) {
        val preferredDp = blurRadius?.value ?: spec.blurDp
        LiquidGlassMath.clampBlurRadiusPx(preferredDp, density.density)
    }

    val cornerRadiusPx = remember(shape, surfaceSize, density, layoutDirection) {
        if (surfaceSize.width <= 0f || surfaceSize.height <= 0f) {
            with(density) { 24.dp.toPx() }
        } else {
            when (val outline = shape.createOutline(surfaceSize, layoutDirection, density)) {
                is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                is Outline.Rectangle -> 0f
                is Outline.Generic -> min(surfaceSize.width, surfaceSize.height) * 0.5f
            }
        }
    }

    val rootMod = modifier
        .graphicsLayer {
            scaleX = interactiveScaleX
            scaleY = interactiveScaleY
        }
        .then(
            if (elevated && !(glassEffectStyle == GlassEffectStyle.CLEAR && darkScrimAlpha <= 0.001f)) {
                Modifier.shadow(
                    elevation = 22.dp,
                    shape = shape,
                    ambientColor = animatedTint.copy(alpha = 0.24f),
                    spotColor = Color.Black.copy(alpha = 0.68f),
                )
            } else {
                Modifier
            },
        )
        .onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            if (pos.x.isFinite() && pos.y.isFinite()) {
                surfaceRootPos = pos
            }
            surfaceSize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
        }
        .then(
            if (isInteractive) {
                // Non-consuming pointer observer preserves ripples, clicks, and swipe gestures seamlessly
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull()
                            if (change != null && change.pressed) {
                                pressPoint = change.position
                                isPressed = true
                            } else {
                                isPressed = false
                            }
                        }
                    }
                }
            } else {
                Modifier
            },
        )
        .clip(shape)

    Box(modifier = rootMod, contentAlignment = contentAlignment) {
        // Layer 1: Isolated transparent backdrop slice + light optical soften + AGSL convex lens warp
        if (canUseBackdropBlur && backdrop != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        this.shape = shape
                        renderEffect = when {
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                runtimeShader != null &&
                                surfaceSize.width > 2f &&
                                surfaceSize.height > 2f -> {
                                buildLiquidGlassRenderEffect(
                                    shader = runtimeShader,
                                    size = surfaceSize,
                                    cornerRadiusPx = cornerRadiusPx,
                                    blurPx = blurPx,
                                    spec = spec,
                                    density = density.density,
                                    tintColor = effectiveTintColor,
                                    veilAlpha = effectiveVeilAlpha,
                                    pressActive = pressProgress,
                                    pressPos = pressPoint,
                                )?.asComposeRenderEffect()
                                    ?: RenderEffect.createBlurEffect(
                                        blurPx,
                                        blurPx,
                                        Shader.TileMode.CLAMP,
                                    ).asComposeRenderEffect()
                            }
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                                RenderEffect.createBlurEffect(
                                    blurPx,
                                    blurPx,
                                    Shader.TileMode.CLAMP,
                                ).asComposeRenderEffect()
                            }
                            else -> null
                        }
                    }
                    .drawWithContent {
                        if (backdrop.hasRecordedFrame && !backdrop.isRecording && !backdrop.layer.isReleased) {
                            val rel = LiquidGlassMath.computeBackdropOffset(surfaceRootPos, backdrop.rootPosition)
                            if (rel.x.isFinite() && rel.y.isFinite()) {
                                translate(left = rel.x, top = rel.y) {
                                    drawLayer(backdrop.layer)
                                }
                            }
                        }
                    },
            )
            // Whisper-light optical veil on API 31–32 only (API 33+ composites tint directly in AGSL)
            if (runtimeShader == null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(effectiveTintColor.copy(alpha = effectiveVeilAlpha)),
                )
            }
        } else {
            // Ultra-transparent borderless fallback for inline chips & older API levels
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lerp(effectiveTintColor, Color.White, 0.25f).copy(
                                    alpha = (effectiveVeilAlpha + 0.05f).coerceIn(0.08f, 0.34f),
                                ),
                                effectiveTintColor.copy(alpha = effectiveVeilAlpha.coerceIn(0.04f, 0.24f)),
                                lerp(effectiveTintColor, Color(0xFF0A0D18), 0.22f).copy(
                                    alpha = (effectiveVeilAlpha + 0.03f).coerceIn(0.06f, 0.28f),
                                ),
                            ),
                        ),
                    ),
            )
        }

        // Optional smoked-obsidian readability tint keeps white text/icons crisp over bright/white artwork
        if (darkScrimAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFF07070B).copy(alpha = darkScrimAlpha.coerceIn(0f, 0.72f))),
            )
        }

        // Layer 2: Feather-thin grazing corner specular glint & optical depth trough (NO solid white border!)
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val safeR = LiquidGlassMath.clampCornerRadiusPx(cornerRadiusPx, size.width, size.height)
                    val cr = CornerRadius(safeR, safeR)

                    if (runtimeShader == null) {
                        // Subtle inner meniscus shadow band creates thick-slab depth without white wireframe
                        if (size.minDimension > 10f) {
                            val inset = 2.2.dp.toPx()
                            val innerR = (safeR - inset).coerceAtLeast(1f)
                            drawRoundRect(
                                color = Color.Black.copy(alpha = spec.innerTroughAlpha * 0.55f),
                                topLeft = Offset(inset, inset),
                                size = Size(
                                    (size.width - inset * 2f).coerceAtLeast(1f),
                                    (size.height - inset * 2f).coerceAtLeast(1f),
                                ),
                                cornerRadius = CornerRadius(innerR, innerR),
                                style = Stroke(width = 2.4.dp.toPx()),
                            )
                        }

                        // Soft upper dome sheen fading completely away before midpoint
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = spec.domeSheenAlpha),
                                    Color.Transparent,
                                ),
                                startY = 0f,
                                endY = size.height * 0.42f,
                            ),
                        )

                        // Directional hairline corner specular catch-lights (transparent across flat sides!)
                        val topLeftGlint = (spec.topSpecularAlpha * (0.75f + borderAlpha) + pressProgress * 0.20f)
                            .coerceIn(0.18f, 0.56f)
                        val bottomPrism = (0.20f + tintAlpha * 0.5f + pressProgress * 0.16f)
                            .coerceIn(0.12f, 0.38f)
                        val hairlineBrush = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = topLeftGlint),
                            0.22f to Color.White.copy(alpha = spec.sideSpecularAlpha),
                            0.48f to Color.Transparent,
                            0.62f to Color.Transparent,
                            0.84f to Color(0xFF8CC5FF).copy(alpha = bottomPrism * 0.65f),
                            1.0f to lerp(Color(0xFFF3A7FF), animatedTint, 0.55f).copy(alpha = bottomPrism),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                        drawRoundRect(
                            brush = hairlineBrush,
                            cornerRadius = cr,
                            style = Stroke(width = 0.65.dp.toPx()),
                        )
                    }

                    // Dynamic touch-point liquid caustic shimmer on press (fallback & non-AGSL surfaces)
                    if (pressProgress > 0.01f && runtimeShader == null) {
                        val radius = size.maxDimension * 0.78f
                        val safeX = if (pressPoint.x.isFinite()) pressPoint.x else size.width * 0.5f
                        val safeY = if (pressPoint.y.isFinite()) pressPoint.y else size.height * 0.5f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.28f * pressProgress),
                                    animatedTint.copy(alpha = 0.14f * pressProgress),
                                    Color.Transparent,
                                ),
                                center = Offset(safeX, safeY),
                                radius = radius.coerceAtLeast(1f),
                            ),
                            radius = radius.coerceAtLeast(1f),
                            center = Offset(safeX, safeY),
                        )
                    }
                },
        )

        // Layer 3: Sharp, unblurred foreground icons and typography
        content()
    }
}

/** Backwards-compatible wrapper around [GlassView] so every existing call upgrades cleanly. */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    style: LiquidGlassStyle = GlassEffectStyle.CLEAR,
    isInteractive: Boolean = false,
    tintColor: Color? = null,
    tintAlpha: Float = 0.06f,
    baseAlpha: Float = 0.24f,
    elevated: Boolean = false,
    enableBlur: Boolean = true,
    blurRadius: Dp? = null,
    borderAlpha: Float = 0.14f,
    darkScrimAlpha: Float = 0f,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassView(
        modifier = modifier,
        shape = shape,
        glassEffectStyle = style,
        isInteractive = isInteractive,
        tintColor = tintColor,
        tintAlpha = tintAlpha,
        baseAlpha = baseAlpha,
        elevated = elevated,
        enableBlur = enableBlur,
        blurRadius = blurRadius,
        borderAlpha = borderAlpha,
        darkScrimAlpha = darkScrimAlpha,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Soft subtle drop shadow for white text over crystal-clear Liquid Glass so labels remain
 * legible when bright or white album covers scroll underneath—without darkening the glass pane.
 */
val AurenGlassTextShadow: Shadow = Shadow(
    color = Color(0x99000000),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f,
)

/**
 * Renders a Material [Icon] with a whisper-light dark backing shadow so white/light glyphs
 * stay razor-sharp over bright artwork inside crystal-clear Liquid Glass surfaces.
 */
@Composable
fun ShadowedGlassIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = imageVector,
            contentDescription = null,
            tint = Color.Black.copy(alpha = 0.42f),
            modifier = modifier.offset(y = 1.dp),
        )
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
    }
}

/**
 * Expo `GlassContainer` / Apple iOS 26 `UIGlassContainerEffect` layout group.
 * Matches the exact crystal-clear Journey pill optics (zero black scrim overlay).
 */
@Composable
fun GlassContainer(
    modifier: Modifier = Modifier,
    spacing: Dp = 4.dp,
    glassEffectStyle: GlassEffectStyle = GlassEffectStyle.CLEAR,
    shape: Shape = CircleShape,
    isInteractive: Boolean = true,
    elevated: Boolean = false,
    darkScrimAlpha: Float = 0f,
    contentPaddingHorizontal: Dp = 4.dp,
    contentPaddingVertical: Dp = 2.dp,
    content: @Composable RowScope.() -> Unit,
) {
    GlassView(
        modifier = modifier,
        shape = shape,
        glassEffectStyle = glassEffectStyle,
        isInteractive = isInteractive,
        tintColor = Color.White,
        tintAlpha = 0.04f,
        baseAlpha = 0.18f,
        elevated = elevated,
        borderAlpha = 0.12f,
        darkScrimAlpha = darkScrimAlpha,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = contentPaddingHorizontal, vertical = contentPaddingVertical),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Interactive crystal-clear Apple Liquid Glass capsule pill used for filter chips, badges,
 * and floating round action buttons across Home, Search, Library, History, and Player.
 */
@Composable
fun GlassControlPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    shape: Shape = RoundedCornerShape(50),
    style: LiquidGlassStyle = GlassEffectStyle.CLEAR,
    isInteractive: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = LocalAurenColors.current
    val targetTint = if (selected) extras.adaptive.vibrant else Color.White
    GlassView(
        modifier = modifier,
        shape = shape,
        glassEffectStyle = style,
        isInteractive = isInteractive,
        tintColor = targetTint,
        tintAlpha = if (selected) 0.26f else 0.04f,
        baseAlpha = if (selected) 0.42f else 0.18f,
        elevated = selected,
        borderAlpha = if (selected) 0.26f else 0.12f,
        contentAlignment = contentAlignment,
        content = content,
    )
}
