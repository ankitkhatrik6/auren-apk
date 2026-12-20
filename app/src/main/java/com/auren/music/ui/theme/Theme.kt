package com.auren.music.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.auren.music.domain.model.ArtworkPaletteColors

/** Consistent motion timing constants tuned for calm luxury responsiveness. */
object AurenMotion {
    const val ButtonPressMs = 120
    const val NavTransitionMs = 240
    const val ScreenTransitionMs = 300
    const val PlayerTransitionMs = 360
    const val ArtworkTransitionMs = 420
    const val ColorTransitionMs = 620
}

/** 8dp-aligned editorial spacing scale. */
object AurenSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** 6-role harmonized artwork palette exposed across Compose UI. */
@Immutable
data class AdaptiveArtworkColors(
    val dominant: Color = AurenSilverAccent,
    val vibrant: Color = AurenSilverVibrant,
    val muted: Color = AurenSilverMuted,
    val complementary: Color = AurenSilverAccent,
    val backgroundCompatible: Color = Color(0xFF141416),
    val foregroundCompatible: Color = AurenTextPrimary,
) {
    companion object {
        val SilverFallback = AdaptiveArtworkColors()

        fun fromModel(model: ArtworkPaletteColors?): AdaptiveArtworkColors {
            if (model == null) return SilverFallback
            return AdaptiveArtworkColors(
                dominant = Color(model.dominantArgb),
                vibrant = Color(model.vibrantArgb),
                muted = Color(model.mutedArgb),
                complementary = Color(model.complementaryArgb),
                backgroundCompatible = Color(model.backgroundCompatibleArgb),
                foregroundCompatible = Color(model.foregroundCompatibleArgb),
            )
        }
    }
}

@Immutable
data class AurenThemeExtras(
    val cardBorder: Color = AurenGlassBorder,
    val crimsonGlow: Color = AurenSilverVibrant,
    val deepBackdrop: Color = AurenSilverDeep,
    val textMuted: Color = AurenTextMuted,
    val success: Color = AurenSuccess,
    val warning: Color = AurenWarning,
    val divider: Color = AurenDivider,
    val adaptive: AdaptiveArtworkColors = AdaptiveArtworkColors.SilverFallback,
)

val LocalAurenColors = staticCompositionLocalOf { AurenThemeExtras() }
val LocalReducedMotion = staticCompositionLocalOf { false }

val AurenShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun AurenTheme(
    adaptiveTarget: AdaptiveArtworkColors = AdaptiveArtworkColors.SilverFallback,
    dynamicColorsEnabled: Boolean = true,
    amoledBlack: Boolean = false,
    reducedMotionPref: Boolean = false,
    crimsonIntensity: Float = 0.72f, // retained for callers; subtly modulates ambient saturation
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemReducedMotion = remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        }.getOrDefault(false)
    }
    val reducedMotion = reducedMotionPref || systemReducedMotion
    val colorDur = if (reducedMotion) 100 else AurenMotion.ColorTransitionMs
    val intensity = crimsonIntensity.coerceIn(0.25f, 1.0f)

    val resolvedTarget = if (dynamicColorsEnabled) {
        adaptiveTarget
    } else {
        AdaptiveArtworkColors.SilverFallback
    }

    val dominant by animateColorAsState(
        targetValue = lerp(AurenSilverAccent, resolvedTarget.dominant, intensity.coerceIn(0.45f, 1f)),
        animationSpec = tween(colorDur),
        label = "adaptive_dominant",
    )
    val vibrant by animateColorAsState(
        targetValue = lerp(AurenSilverVibrant, resolvedTarget.vibrant, intensity.coerceIn(0.45f, 1f)),
        animationSpec = tween(colorDur),
        label = "adaptive_vibrant",
    )
    val muted by animateColorAsState(
        targetValue = resolvedTarget.muted,
        animationSpec = tween(colorDur),
        label = "adaptive_muted",
    )
    val complementary by animateColorAsState(
        targetValue = resolvedTarget.complementary,
        animationSpec = tween(colorDur),
        label = "adaptive_complementary",
    )
    val bgTint by animateColorAsState(
        targetValue = resolvedTarget.backgroundCompatible,
        animationSpec = tween(colorDur),
        label = "adaptive_bg_tint",
    )
    val fgTint by animateColorAsState(
        targetValue = resolvedTarget.foregroundCompatible,
        animationSpec = tween(colorDur),
        label = "adaptive_fg_tint",
    )

    val bg = if (amoledBlack) AurenBgOled else AurenBackground
    val surface = if (amoledBlack) Color(0xFF0A0A0C) else AurenBackgroundSecondary
    val surfaceElevated = if (amoledBlack) Color(0xFF131316) else AurenSurfaceElevated
    val card = if (amoledBlack) Color(0xFF141417) else AurenCard
    val container = lerp(Color(0xFF18181C), bgTint, 0.55f)

    val animatedAdaptive = AdaptiveArtworkColors(
        dominant = dominant,
        vibrant = vibrant,
        muted = muted,
        complementary = complementary,
        backgroundCompatible = bgTint,
        foregroundCompatible = fgTint,
    )

    val colorScheme = darkColorScheme(
        primary = vibrant,
        onPrimary = Color(0xFF0A0A0B),
        primaryContainer = container,
        onPrimaryContainer = AurenTextPrimary,
        secondary = dominant,
        onSecondary = bg,
        secondaryContainer = card,
        onSecondaryContainer = AurenTextPrimary,
        tertiary = complementary,
        onTertiary = bg,
        tertiaryContainer = lerp(surfaceElevated, bgTint, 0.45f),
        onTertiaryContainer = AurenTextPrimary,
        background = bg,
        onBackground = AurenTextPrimary,
        surface = surface,
        onSurface = AurenTextPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = AurenTextSecondary,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceElevated,
        surfaceContainerHigh = card,
        surfaceContainerHighest = AurenCardHover,
        outline = AurenGlassBorder,
        outlineVariant = AurenDivider,
        error = AurenError,
        onError = bg,
    )

    val extras = AurenThemeExtras(
        cardBorder = AurenGlassBorder,
        crimsonGlow = vibrant,
        deepBackdrop = container,
        textMuted = AurenTextMuted,
        success = AurenSuccess,
        warning = AurenWarning,
        divider = AurenDivider,
        adaptive = animatedAdaptive,
    )

    CompositionLocalProvider(
        LocalAurenColors provides extras,
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AurenTypography,
            shapes = AurenShapes,
            content = content,
        )
    }
}
