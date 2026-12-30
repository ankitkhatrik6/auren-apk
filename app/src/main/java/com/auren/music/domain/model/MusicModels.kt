package com.auren.music.domain.model

enum class ProviderId(val key: String, val displayName: String) {
    INNERTUBE("innertube", "InnerTube"),
    LOCAL("local", "Local Audio"),
    ;

    companion object {
        fun fromKey(key: String?): ProviderId = entries.firstOrNull { it.key == key } ?: INNERTUBE
    }
}

enum class TrackAvailability {
    PLAYABLE,
    LOCAL,
    REQUIRES_REFRESH,
    UNAVAILABLE,
}

data class ArtistRef(
    val id: String,
    val name: String,
    val providerId: ProviderId = ProviderId.INNERTUBE,
    val artworkUrl: String? = null,
)

data class AlbumRef(
    val id: String,
    val title: String,
    val artistName: String,
    val providerId: ProviderId = ProviderId.INNERTUBE,
    val artworkUrl: String? = null,
    val year: String? = null,
)

data class Track(
    val id: String,
    val providerId: ProviderId,
    val externalId: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val localUri: String? = null,
    val isExplicit: Boolean = false,
    val releaseYear: String? = null,
    val isrc: String? = null,
    val availability: TrackAvailability = TrackAvailability.PLAYABLE,
    val unavailableReason: String? = null,
) {
    val compositeKey: String get() = "${providerId.key}:$externalId"
}

data class ArtistDetail(
    val id: String,
    val providerId: ProviderId,
    val name: String,
    val description: String? = null,
    val subscriberCount: String? = null,
    val artworkUrl: String? = null,
    val topTracks: List<Track> = emptyList(),
    val albums: List<AlbumRef> = emptyList(),
    val singles: List<AlbumRef> = emptyList(),
    val relatedArtists: List<ArtistRef> = emptyList(),
)

data class AlbumDetail(
    val id: String,
    val providerId: ProviderId,
    val title: String,
    val artistName: String,
    val artistId: String? = null,
    val artworkUrl: String? = null,
    val releaseYear: String? = null,
    val description: String? = null,
    val totalDurationMs: Long = 0L,
    val tracks: List<Track> = emptyList(),
)

data class PlaylistSummary(
    val id: String,
    val providerId: ProviderId,
    val name: String,
    val description: String? = null,
    val creator: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val isLocalUserPlaylist: Boolean = false,
)

data class PlaylistDetail(
    val summary: PlaylistSummary,
    val tracks: List<Track> = emptyList(),
)

sealed interface HomeCardItem {
    data class TrackItem(val track: Track) : HomeCardItem
    data class AlbumItem(val album: AlbumRef) : HomeCardItem
    data class ArtistItem(val artist: ArtistRef) : HomeCardItem
    data class PlaylistItem(val playlist: PlaylistSummary) : HomeCardItem
}

data class HomeSection(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val items: List<HomeCardItem> = emptyList(),
    val isListStyle: Boolean = false,
    val isSpotlight: Boolean = false,
)

enum class SearchFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
}

data class SearchResultPage(
    val tracks: List<Track> = emptyList(),
    val artists: List<ArtistRef> = emptyList(),
    val albums: List<AlbumRef> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val continuation: String? = null,
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
}

data class BrowseCategory(
    val id: String,
    val title: String,
    val group: String,
    val query: String,
    val accentHex: Long,
)

sealed interface ResolvedStream {
    data class Direct(
        val uri: String,
        val mimeType: String? = null,
        val bitrateKbps: Int? = null,
        val expiresAtEpochMs: Long? = null,
        val headers: Map<String, String> = emptyMap(),
    ) : ResolvedStream

    data class Unavailable(
        val reason: String,
        val requiresAttestation: Boolean = false,
        val httpStatus: Int? = null,
    ) : ResolvedStream
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class QueueItem(
    val queueId: String,
    val track: Track,
    val position: Int,
)

enum class DownloadState {
    QUEUED,
    WAITING_WIFI,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class DownloadItem(
    val trackCompositeKey: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val sourceUrl: String,
    val localFilePath: String?,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val state: DownloadState,
    val errorMessage: String? = null,
    val providerId: ProviderId = ProviderId.LOCAL,
    val externalId: String = "",
    val album: String? = null,
    val durationMs: Long = 0L,
    val mimeType: String? = null,
    val hasLyrics: Boolean = false,
    val remoteArtworkUrl: String? = null,
) {
    /** Reconstructs a playable [Track] for offline playback from Library, Queue, or Offline Journeys. */
    fun toTrack(): Track {
        val resolvedExternalId = externalId.ifBlank { trackCompositeKey.substringAfter(':', trackCompositeKey) }
        val resolvedProvider = if (externalId.isNotBlank()) providerId else {
            ProviderId.fromKey(trackCompositeKey.substringBefore(':', providerId.key))
        }
        val playableLocalUri = localFilePath?.takeIf { state == DownloadState.COMPLETED && it.isNotBlank() }
            ?.let { path -> if (path.startsWith("file://") || path.startsWith("content://")) path else "file://$path" }
        return Track(
            id = resolvedExternalId,
            providerId = resolvedProvider,
            externalId = resolvedExternalId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl ?: remoteArtworkUrl,
            localUri = playableLocalUri,
            availability = if (resolvedProvider == ProviderId.LOCAL) TrackAvailability.LOCAL else TrackAvailability.PLAYABLE,
        )
    }
}

/** Aggregate offline download status for albums, playlists, and journey soundtracks. */
data class BatchDownloadSummary(
    val totalTracks: Int,
    val completedTracks: Int,
    val activeTracks: Int,
    val waitingWifiTracks: Int,
    val failedTracks: Int,
) {
    val isAllDownloaded: Boolean get() = totalTracks > 0 && completedTracks >= totalTracks
    val isInProgress: Boolean get() = activeTracks > 0
    val isWaitingWifi: Boolean get() = activeTracks == 0 && waitingWifiTracks > 0 && !isAllDownloaded
    val progressFraction: Float
        get() = if (totalTracks > 0) (completedTracks.toFloat() / totalTracks.toFloat()).coerceIn(0f, 1f) else 0f

    companion object {
        fun from(tracks: List<Track>, downloads: Map<String, DownloadItem>): BatchDownloadSummary {
            if (tracks.isEmpty()) return BatchDownloadSummary(0, 0, 0, 0, 0)
            var completed = 0
            var active = 0
            var waitingWifi = 0
            var failed = 0
            tracks.forEach { tr ->
                when (downloads[tr.compositeKey]?.state) {
                    DownloadState.COMPLETED -> completed++
                    DownloadState.QUEUED, DownloadState.DOWNLOADING -> active++
                    DownloadState.WAITING_WIFI -> waitingWifi++
                    DownloadState.FAILED -> failed++
                    else -> Unit
                }
            }
            return BatchDownloadSummary(tracks.size, completed, active, waitingWifi, failed)
        }
    }
}

data class ArtworkPaletteColors(
    val dominantArgb: Int,
    val accentArgb: Int,
    val backdropArgb: Int,
    val vibrantArgb: Int = accentArgb,
    val mutedArgb: Int = dominantArgb,
    val complementaryArgb: Int = accentArgb,
    val backgroundCompatibleArgb: Int = backdropArgb,
    val foregroundCompatibleArgb: Int = 0xFFF5F3F0.toInt(),
)

enum class PlayerArtworkStyle(val label: String) {
    FULL("Full"),
    VINYL("Vinyl"),
    FRAMED("Vintage Frame"),
    GLASS("Glass"),
    CASSETTE("Cassette"),
    ;

    companion object {
        fun fromKey(key: String?): PlayerArtworkStyle =
            entries.firstOrNull { it.name == key } ?: FULL
    }
}

enum class MiniPlayerStyle(val label: String, val description: String) {
    FLAT("Flat", "Sleek edge-to-edge bar anchored above the dock"),
    MODERN("Modern", "Frosted glass card with crisp balanced spacing"),
    FLOATING("Floating", "Elevated compact pill with ambient shadow & glow"),
    ROUNDED("Rounded", "Full capsule silhouette with circular cover art"),
    ;

    companion object {
        fun fromKey(key: String?): MiniPlayerStyle =
            entries.firstOrNull { it.name == key } ?: ROUNDED
    }
}

enum class DownloadQualityPreference(val label: String) {
    STANDARD("Standard"),
    HIGH("High"),
    ;

    companion object {
        fun fromKey(key: String?): DownloadQualityPreference =
            entries.firstOrNull { it.name == key } ?: HIGH
    }
}

object BrowseCategories {
    val all: List<BrowseCategory> = listOf(
        // Featured & Moods
        BrowseCategory("charts", "Charts", "Featured", "Top music charts", 0xFF8E294A),
        BrowseCategory("new_releases", "New Releases", "Featured", "New music releases 2026", 0xFFC74362),
        BrowseCategory("chill", "Chill", "Moods", "Chill music mix", 0xFF52172F),
        BrowseCategory("commute", "Commute", "Moods", "Commute driving songs", 0xFF6B203D),
        BrowseCategory("energize", "Energize", "Moods", "Energizing upbeat music", 0xFFA62F53),
        BrowseCategory("feel_good", "Feel Good", "Moods", "Feel good music hits", 0xFF9C3858),
        BrowseCategory("focus", "Focus", "Moods", "Deep focus instrumental", 0xFF471A2B),
        BrowseCategory("gaming", "Gaming", "Moods", "Gaming soundtrack electronic", 0xFF7D2246),
        BrowseCategory("party", "Party", "Moods", "Party dance music", 0xFFB03457),
        BrowseCategory("romance", "Romance", "Moods", "Romantic love songs", 0xFF8C2A4D),
        BrowseCategory("sad", "Sad", "Moods", "Sad emotional songs", 0xFF3E1826),
        BrowseCategory("sleep", "Sleep", "Moods", "Sleep calm ambient", 0xFF2D131D),
        BrowseCategory("workout", "Workout", "Moods", "Workout gym motivation", 0xFFB83955),
        // Genres
        BrowseCategory("acoustic", "Acoustic", "Genres", "Acoustic unplugged songs", 0xFF63283B),
        BrowseCategory("classical", "Classical", "Genres", "Classical piano orchestra", 0xFF4A1F2D),
        BrowseCategory("electronic", "Electronic", "Genres", "Electronic house synth", 0xFF87264D),
        BrowseCategory("hip_hop", "Hip-Hop", "Genres", "Hip hop rap hits", 0xFF6D1D36),
        BrowseCategory("indie", "Indie", "Genres", "Indie alternative music", 0xFF7A2D46),
        BrowseCategory("jazz", "Jazz", "Genres", "Modern smooth jazz", 0xFF592235),
        BrowseCategory("k_pop", "K-pop", "Genres", "K-pop trending hits", 0xFFA3335A),
        BrowseCategory("pop", "Pop", "Genres", "Pop hits playlist", 0xFF992C50),
        BrowseCategory("rock", "Rock", "Genres", "Rock classics modern", 0xFF6E1A2E),
        // Languages
        BrowseCategory("nepali", "Nepali", "Languages", "Nepali music songs", 0xFF8E2440),
        BrowseCategory("hindi", "Hindi", "Languages", "Hindi Bollywood songs", 0xFFA12F4B),
        BrowseCategory("english", "English", "Languages", "English top songs", 0xFF73213D),
    )
}
