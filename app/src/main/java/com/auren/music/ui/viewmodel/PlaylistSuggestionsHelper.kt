package com.auren.music.ui.viewmodel

import com.auren.music.domain.model.Track

/**
 * Pure helper for building playlist suggestion queries and blending search results
 * with the user's favorite tracks without duplicates or tracks already in the playlist.
 */
object PlaylistSuggestionsHelper {

    fun buildSuggestionQuery(playlistName: String, refreshCount: Int): String {
        val base = playlistName.trim().ifBlank { "popular music" }
        val lower = base.lowercase()
        val suffixes = when {
            lower.contains("workout") || lower.contains("gym") -> listOf("workout hits", "gym energy mix", "upbeat songs")
            lower.contains("chill") || lower.contains("late") || lower.contains("night") -> listOf("chill vibes", "late night songs", "lofi acoustic mix")
            lower.contains("drive") || lower.contains("road") -> listOf("road trip songs", "driving music mix", "car hits")
            lower.contains("focus") || lower.contains("study") -> listOf("focus study music", "instrumental chill", "ambient concentration")
            lower.contains("party") -> listOf("party hits", "dance anthems", "club mix")
            else -> listOf("$base songs", "$base playlist mix", "$base music hits", "best $base")
        }
        return suffixes[refreshCount.coerceAtLeast(0) % suffixes.size]
    }

    fun blendSuggestions(
        searchTracks: List<Track>,
        favoriteTracks: List<Track>,
        existingKeys: Set<String>,
        refreshCount: Int = 0,
        limit: Int = 12,
    ): List<Track> {
        val seen = existingKeys.toMutableSet()
        val cleanSearch = searchTracks.filter { it.compositeKey !in seen && seen.add(it.compositeKey) }
        val rotatedFavorites = if (favoriteTracks.size > 1 && refreshCount > 0) {
            val shift = (refreshCount * 3) % favoriteTracks.size
            favoriteTracks.drop(shift) + favoriteTracks.take(shift)
        } else {
            favoriteTracks
        }
        val cleanFavs = rotatedFavorites.filter { it.compositeKey !in seen && seen.add(it.compositeKey) }

        val blended = mutableListOf<Track>()
        var sIdx = 0
        var fIdx = 0
        // Interleave 2 search matches per 1 favorite so playlist-title relevance leads while favorites personalize.
        while (blended.size < limit && (sIdx < cleanSearch.size || fIdx < cleanFavs.size)) {
            repeat(2) {
                if (blended.size < limit && sIdx < cleanSearch.size) {
                    blended.add(cleanSearch[sIdx++])
                }
            }
            if (blended.size < limit && fIdx < cleanFavs.size) {
                blended.add(cleanFavs[fIdx++])
            }
        }
        return blended
    }
}
