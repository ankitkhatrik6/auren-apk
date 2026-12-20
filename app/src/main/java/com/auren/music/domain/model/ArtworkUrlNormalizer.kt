package com.auren.music.domain.model

/**
 * Normalizes and snaps remote artwork URLs into two canonical cache-friendly tiers
 * so every screen reuses the same crisp WebP/AVIF image entry without duplicate downloads.
 */
object ArtworkUrlNormalizer {
    const val THUMBNAIL_SIZE_PX = 320
    const val HERO_SIZE_PX = 640

    private val googleSizeRegex = Regex("=w\\d+-h\\d+[^/?#]*|=s\\d+[^/?#]*")
    private val ytDefaultRegex = Regex("/(default|mqdefault|sddefault)\\.jpg(\\?.*)?$")

    fun canonicalSize(requestedPx: Int): Int =
        if (requestedPx <= 420) THUMBNAIL_SIZE_PX else HERO_SIZE_PX

    fun normalize(rawUrl: String?, sizePx: Int = THUMBNAIL_SIZE_PX): String? {
        val trimmed = rawUrl?.trim().takeIf { !it.isNullOrEmpty() } ?: return null
        val httpsUrl = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
            else -> trimmed
        }
        if (httpsUrl.startsWith("content://") || httpsUrl.startsWith("file://")) {
            return httpsUrl
        }

        val targetSize = canonicalSize(sizePx)
        val lower = httpsUrl.lowercase()

        // Google Music / YouTube Music CDN thumbnails support explicit square sizing
        if (lower.contains("googleusercontent.com") || lower.contains("ggpht.com")) {
            return if (googleSizeRegex.containsMatchIn(httpsUrl)) {
                googleSizeRegex.replace(httpsUrl, "=w$targetSize-h$targetSize-l90-rj")
            } else if (!httpsUrl.contains("=")) {
                "$httpsUrl=w$targetSize-h$targetSize-l90-rj"
            } else {
                httpsUrl
            }
        }

        // Upgrade tiny YouTube video stills to crisp hqdefault
        if (lower.contains("ytimg.com") || lower.contains("img.youtube.com")) {
            return ytDefaultRegex.replace(httpsUrl) { m ->
                "/hqdefault.jpg${m.groupValues[2]}"
            }
        }

        return httpsUrl
    }
}
