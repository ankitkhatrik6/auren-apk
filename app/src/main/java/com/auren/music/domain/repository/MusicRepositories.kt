package com.auren.music.domain.repository

import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.BrowseCategory
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.LyricsDocument
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.PlaylistDetail
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.ResolvedStream
import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.SearchResultPage
import com.auren.music.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface MusicProvider {
    val id: ProviderId
    val displayName: String
    val supportsStreaming: Boolean
    val supportsSearch: Boolean
    val supportsDiscovery: Boolean

    suspend fun search(
        query: String,
        filter: SearchFilter,
        continuation: String? = null,
    ): Result<SearchResultPage>

    suspend fun getSearchSuggestions(query: String): Result<List<String>>
    suspend fun getHomeSections(): Result<List<HomeSection>>
    suspend fun getArtist(artistId: String): Result<ArtistDetail>
    suspend fun getAlbum(albumId: String): Result<AlbumDetail>
    suspend fun getPlaylist(playlistId: String): Result<PlaylistDetail>
    suspend fun getRelatedTracks(track: Track): Result<List<Track>>
    suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream
    fun invalidateStream(track: Track) = Unit
}

interface MusicSearchRepository {
    suspend fun search(
        query: String,
        filter: SearchFilter,
        continuation: String? = null,
        includeLocal: Boolean = true,
    ): Result<SearchResultPage>

    suspend fun suggestions(query: String): Result<List<String>>
    fun observeRecentSearches(): Flow<List<String>>
    suspend fun recordSearch(query: String)
    suspend fun deleteSearch(query: String)
    suspend fun clearSearchHistory()
}

interface MusicMetadataRepository {
    suspend fun getArtist(providerId: ProviderId, artistId: String): Result<ArtistDetail>
    suspend fun getAlbum(providerId: ProviderId, albumId: String): Result<AlbumDetail>
    suspend fun getPlaylist(providerId: ProviderId, playlistId: String): Result<PlaylistDetail>
    suspend fun getRelatedTracks(track: Track): Result<List<Track>>
}

interface MusicPlaybackRepository {
    suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream
    fun invalidateStream(track: Track) = Unit
}

data class HomeFeedSnapshot(
    val sections: List<HomeSection>,
    val isRefreshing: Boolean,
    val errorMessage: String? = null,
)

interface MusicDiscoveryRepository {
    fun observeHomeFeed(forceRefresh: Boolean = false): Flow<HomeFeedSnapshot>
    suspend fun loadHomeFeed(forceRefresh: Boolean = false): Result<List<HomeSection>>
    suspend fun loadCategoryTracks(category: BrowseCategory): Result<SearchResultPage>
}

interface MusicPlaylistRepository {
    fun observeUserPlaylists(): Flow<List<PlaylistSummary>>
    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>>
    suspend fun createPlaylist(name: String, description: String? = null): Long
    suspend fun renamePlaylist(playlistId: Long, newName: String)
    suspend fun updatePlaylistArtwork(playlistId: Long, artworkUrl: String?)
    suspend fun refreshAutoPlaylistCover(playlistId: Long)
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addTrackToPlaylist(playlistId: Long, track: Track)
    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>)
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackCompositeKey: String)
    suspend fun reorderPlaylistTracks(playlistId: Long, orderedKeys: List<String>)
    suspend fun saveQueueAsPlaylist(name: String, tracks: List<Track>): Long
    suspend fun exportPlaylistJson(playlistId: Long): String
    suspend fun importPlaylistJson(json: String): Result<Long>
}

interface LyricsProvider {
    val id: LyricsSourceId
    val displayName: String
    suspend fun fetchLyrics(track: Track): Result<LyricsDocument?>
}

interface DownloadRepository {
    fun observeDownloads(): Flow<List<DownloadItem>>
    suspend fun enqueueDownload(track: Track): Result<DownloadState>
    suspend fun enqueueBatchDownload(tracks: List<Track>): Result<BatchEnqueueResult>
    suspend fun enqueueAuthorizedDownload(track: Track, authorizedUrl: String): Result<Unit>
    suspend fun saveLocalTrack(track: Track): Result<Unit>
    suspend fun pause(trackCompositeKey: String)
    suspend fun resume(trackCompositeKey: String)
    suspend fun cancel(trackCompositeKey: String)
    suspend fun retry(trackCompositeKey: String)
    suspend fun retryWaitingForWifi(): Int
    suspend fun getCompletedDownload(trackCompositeKey: String): DownloadItem?
    suspend fun getDownloadsForKeys(keys: List<String>): List<DownloadItem>
    suspend fun deleteDownloadedFile(trackCompositeKey: String)
    suspend fun getTotalDownloadedBytes(): Long
}

data class BatchEnqueueResult(
    val queuedCount: Int,
    val waitingWifiCount: Int,
    val alreadySavedCount: Int,
)
