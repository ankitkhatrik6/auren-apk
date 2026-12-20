package com.auren.music.domain.model

enum class LibrarySortOrder(val label: String) {
    DEFAULT("Default"),
    TITLE_ASC("Title A–Z"),
    ARTIST_ASC("Artist A–Z"),
    DURATION_DESC("Longest"),
    DURATION_ASC("Shortest"),
}

enum class SmartPlaylistKind {
    MOST_PLAYED,
    RECENTLY_PLAYED,
    FAVORITES_MIX,
    OFFLINE_LOCAL,
}

data class SmartPlaylist(
    val id: String,
    val kind: SmartPlaylistKind,
    val title: String,
    val subtitle: String,
    val tracks: List<Track>,
    val artworkUrl: String? = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
)

object LibraryFilters {

    fun filterAndSortTracks(
        tracks: List<Track>,
        query: String,
        sortOrder: LibrarySortOrder,
    ): List<Track> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            tracks
        } else {
            tracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    (it.album?.lowercase()?.contains(q) == true)
            }
        }
        return when (sortOrder) {
            LibrarySortOrder.DEFAULT -> filtered
            LibrarySortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            LibrarySortOrder.ARTIST_ASC -> filtered.sortedWith(
                compareBy({ it.artist.lowercase() }, { it.title.lowercase() })
            )
            LibrarySortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
            LibrarySortOrder.DURATION_ASC -> filtered.sortedBy { it.durationMs }
        }
    }

    fun filterAndSortPlaylists(
        playlists: List<PlaylistSummary>,
        query: String,
        sortOrder: LibrarySortOrder,
    ): List<PlaylistSummary> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) playlists else playlists.filter { it.name.lowercase().contains(q) }
        return when (sortOrder) {
            LibrarySortOrder.TITLE_ASC, LibrarySortOrder.ARTIST_ASC -> filtered.sortedBy { it.name.lowercase() }
            LibrarySortOrder.DURATION_DESC -> filtered.sortedByDescending { it.trackCount }
            LibrarySortOrder.DURATION_ASC -> filtered.sortedBy { it.trackCount }
            LibrarySortOrder.DEFAULT -> filtered
        }
    }

    fun buildSmartPlaylists(
        history: List<Track>,
        favorites: List<Track>,
        localTracks: List<Track>,
    ): List<SmartPlaylist> {
        val result = mutableListOf<SmartPlaylist>()

        if (history.isNotEmpty()) {
            val counts = history.groupingBy { it.compositeKey }.eachCount()
            val mostPlayed = history
                .distinctBy { it.compositeKey }
                .sortedByDescending { counts[it.compositeKey] ?: 0 }
                .take(30)
            result.add(
                SmartPlaylist(
                    id = "smart_most_played",
                    kind = SmartPlaylistKind.MOST_PLAYED,
                    title = "Most Played",
                    subtitle = "${mostPlayed.size} top tracks",
                    tracks = mostPlayed,
                )
            )

            val recent = history.distinctBy { it.compositeKey }.take(30)
            result.add(
                SmartPlaylist(
                    id = "smart_recently_played",
                    kind = SmartPlaylistKind.RECENTLY_PLAYED,
                    title = "Recently Played",
                    subtitle = "${recent.size} tracks",
                    tracks = recent,
                )
            )
        }

        if (favorites.isNotEmpty()) {
            result.add(
                SmartPlaylist(
                    id = "smart_favorites",
                    kind = SmartPlaylistKind.FAVORITES_MIX,
                    title = "Favorites Mix",
                    subtitle = "${favorites.size} saved",
                    tracks = favorites,
                )
            )
        }

        if (localTracks.isNotEmpty()) {
            result.add(
                SmartPlaylist(
                    id = "smart_local",
                    kind = SmartPlaylistKind.OFFLINE_LOCAL,
                    title = "Offline Local",
                    subtitle = "${localTracks.size} on device",
                    tracks = localTracks,
                )
            )
        }

        return result
    }
}
