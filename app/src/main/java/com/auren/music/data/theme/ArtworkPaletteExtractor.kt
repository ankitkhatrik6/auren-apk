package com.auren.music.data.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.auren.music.data.local.db.ArtworkPaletteEntity
import com.auren.music.data.local.db.LyricsAndPaletteDao
import com.auren.music.domain.model.ArtworkPaletteColors
import com.auren.music.ui.theme.AurenBackground
import com.auren.music.ui.theme.AurenSilverAccent
import com.auren.music.ui.theme.AurenSilverDeep
import com.auren.music.ui.theme.AurenSilverMuted
import com.auren.music.ui.theme.AurenSilverVibrant
import com.auren.music.ui.theme.AurenTextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts and harmonizes a 6-role adaptive color system from album artwork:
 * dominant, vibrant, muted, complementary, background-compatible, foreground-compatible.
 *
 * All bitmap decoding & Palette work executes off the main thread with an
 * in-memory LRU cache backed by Room persistence (zero schema migration needed).
 */
class ArtworkPaletteExtractor(
    private val context: Context,
    private val imageLoader: ImageLoader,
    private val dao: LyricsAndPaletteDao,
) {
    private val memoryCache = LruCache<String, ArtworkPaletteColors>(64)

    val defaultPalette: ArtworkPaletteColors = ArtworkPaletteColors(
        dominantArgb = AurenSilverAccent.toArgb(),
        accentArgb = AurenSilverVibrant.toArgb(),
        backdropArgb = AurenSilverDeep.toArgb(),
        vibrantArgb = AurenSilverVibrant.toArgb(),
        mutedArgb = AurenSilverMuted.toArgb(),
        complementaryArgb = AurenSilverAccent.toArgb(),
        backgroundCompatibleArgb = 0xFF141416.toInt(),
        foregroundCompatibleArgb = AurenTextPrimary.toArgb(),
    )

    suspend fun extractFor(artworkUrl: String?): ArtworkPaletteColors = withContext(Dispatchers.IO) {
        if (artworkUrl.isNullOrBlank()) return@withContext defaultPalette

        memoryCache.get(artworkUrl)?.let { return@withContext it }

        dao.getPalette(artworkUrl)?.let { cached ->
            val hydrated = hydrateSixRoles(
                rawDominant = cached.dominantArgb,
                rawVibrant = cached.accentArgb,
                rawMuted = ColorUtils.blendARGB(cached.dominantArgb, AurenSilverMuted.toArgb(), 0.35f),
            )
            memoryCache.put(artworkUrl, hydrated)
            return@withContext hydrated
        }

        val extracted = runCatching {
            val normalized = com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(
                artworkUrl,
                sizePx = com.auren.music.domain.model.ArtworkUrlNormalizer.THUMBNAIL_SIZE_PX,
            ) ?: return@runCatching defaultPalette
            val request = ImageRequest.Builder(context)
                .data(normalized)
                .allowHardware(false)
                .size(128)
                .build()
            val result = imageLoader.execute(request)
            val bitmap: Bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                ?: return@runCatching defaultPalette
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()

            val fallbackDom = AurenSilverAccent.toArgb()
            val rawDominant = palette.getDominantColor(fallbackDom)
            val rawVibrant = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getDarkVibrantColor(rawDominant)
                )
            )
            val rawMuted = palette.getMutedColor(
                palette.getDarkMutedColor(rawDominant)
            )

            val colors = hydrateSixRoles(rawDominant, rawVibrant, rawMuted)
            dao.savePalette(
                ArtworkPaletteEntity(
                    artworkUrl = artworkUrl,
                    dominantArgb = colors.dominantArgb,
                    accentArgb = colors.vibrantArgb,
                    backdropArgb = colors.backgroundCompatibleArgb,
                    cachedAtEpochMs = System.currentTimeMillis(),
                )
            )
            memoryCache.put(artworkUrl, colors)
            colors
        }.getOrDefault(defaultPalette)

        extracted
    }

    /** Pure HSL harmonization so any album cover yields refined, OLED-legible accents. */
    fun hydrateSixRoles(
        rawDominant: Int,
        rawVibrant: Int,
        rawMuted: Int,
    ): ArtworkPaletteColors {
        val dominant = harmonizeMidtone(rawDominant, minSat = 0.14f, maxSat = 0.62f, minLit = 0.38f, maxLit = 0.62f)
        val vibrant = harmonizeMidtone(rawVibrant, minSat = 0.22f, maxSat = 0.72f, minLit = 0.54f, maxLit = 0.76f)
        val muted = harmonizeMidtone(rawMuted, minSat = 0.10f, maxSat = 0.42f, minLit = 0.32f, maxLit = 0.52f)
        val complementary = computeComplementary(vibrant)
        val bgCompatible = ColorUtils.blendARGB(dominant, AurenBackground.toArgb(), 0.78f)
        val contrastWithWhite = ColorUtils.calculateContrast(AurenTextPrimary.toArgb(), vibrant)
        val foreground = if (contrastWithWhite >= 3.2) AurenTextPrimary.toArgb() else 0xFF0A0A0B.toInt()

        return ArtworkPaletteColors(
            dominantArgb = dominant,
            accentArgb = vibrant,
            backdropArgb = bgCompatible,
            vibrantArgb = vibrant,
            mutedArgb = muted,
            complementaryArgb = complementary,
            backgroundCompatibleArgb = bgCompatible,
            foregroundCompatibleArgb = foreground,
        )
    }

    private fun harmonizeMidtone(
        argb: Int,
        minSat: Float,
        maxSat: Float,
        minLit: Float,
        maxLit: Float,
    ): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        // Preserve very neutral monochrome covers as calm silver instead of inventing fake hue
        if (hsl[1] < 0.08f) {
            hsl[1] = 0.04f
            hsl[2] = hsl[2].coerceIn(0.62f, 0.80f)
            return ColorUtils.HSLToColor(hsl)
        }
        hsl[1] = hsl[1].coerceIn(minSat, maxSat)
        hsl[2] = hsl[2].coerceIn(minLit, maxLit)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun computeComplementary(argb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        if (hsl[1] < 0.08f) return AurenSilverMuted.toArgb()
        // Analogous-split shift (+42°) feels calmer and more cinematic than a harsh 180° complement
        hsl[0] = (hsl[0] + 42f) % 360f
        hsl[1] = (hsl[1] * 0.78f).coerceIn(0.14f, 0.56f)
        hsl[2] = hsl[2].coerceIn(0.46f, 0.68f)
        return ColorUtils.HSLToColor(hsl)
    }

    fun clearMemoryCache() {
        memoryCache.evictAll()
    }

    fun fromSavedArgb(dominant: Int?, vibrant: Int?, muted: Int?): ArtworkPaletteColors {
        if (dominant == null || vibrant == null) return defaultPalette
        return hydrateSixRoles(dominant, vibrant, muted ?: dominant)
    }

    fun asComposeColors(colors: ArtworkPaletteColors?): Triple<Color, Color, Color> =
        if (colors == null) Triple(AurenSilverAccent, AurenSilverVibrant, AurenSilverDeep)
        else Triple(Color(colors.dominantArgb), Color(colors.vibrantArgb), Color(colors.backgroundCompatibleArgb))
}
