package com.auren.music.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.auren.music.di.AurenAppContainer
import com.auren.music.data.local.prefs.AudioQualityPreference
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.BrowseCategory
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.PlaylistDetail
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.SearchResultPage
import com.auren.music.domain.model.Track
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeFilterChip(val label: String) {
    ALL("All"),
    DISCOVER("Discover"),
    NEW_RELEASES("New"),
    CHARTS("Charts"),
}

data class HomeUiState(
    val selectedChip: HomeFilterChip = HomeFilterChip.ALL,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val sections: List<HomeSection> = emptyList(),
    val offlineSections: List<HomeSection> = emptyList(),
    val offlineTracks: List<Track> = emptyList(),
    val errorMessage: String? = null,
)

class HomeViewModel(private val container: AurenAppContainer) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState(isOffline = !container.networkMonitor.isCurrentlyOnline()))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val recentTracks: StateFlow<List<Track>> = container.libraryRepository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTracks: StateFlow<List<Track>> = container.libraryRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localTracks: StateFlow<List<Track>> = container.localAudioProvider.observeLocalTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var homeLoadJob: Job? = null

    init {
        // Reactively observe online/offline transitions and build pure offline library sections.
        viewModelScope.launch {
            var wasOffline: Boolean? = null
            combine(
                container.networkMonitor.isOnline,
                container.downloadRepository.observeDownloads(),
                container.localAudioProvider.observeLocalTracks(),
            ) { isOnline, downloads, locals ->
                Triple(isOnline, downloads, locals)
            }.collect { (isOnline, downloads, locals) ->
                val offline = !isOnline
                val completedDownloads = downloads
                    .filter { it.state == com.auren.music.domain.model.DownloadState.COMPLETED && !it.localFilePath.isNullOrBlank() }
                    .map { it.toTrack() }
                val offlineAll = (completedDownloads + locals).distinctBy { it.compositeKey }
                val offlineSections = buildOfflineSections(completedDownloads, locals)
                _uiState.update { cur ->
                    cur.copy(
                        isOffline = offline,
                        offlineSections = offlineSections,
                        offlineTracks = offlineAll,
                        isLoading = if (offline) false else cur.isLoading,
                        isRefreshing = if (offline) false else cur.isRefreshing,
                        errorMessage = if (offline) null else cur.errorMessage,
                    )
                }
                if (wasOffline == true && isOnline) {
                    loadHome(forceRefresh = true)
                } else if (wasOffline == null && isOnline) {
                    loadHome(forceRefresh = false)
                }
                wasOffline = offline
            }
        }
    }

    private fun buildOfflineSections(
        downloaded: List<Track>,
        locals: List<Track>,
    ): List<HomeSection> {
        val list = mutableListOf<HomeSection>()
        if (downloaded.isNotEmpty()) {
            list += HomeSection(
                id = "offline_downloaded",
                title = "Downloaded Songs",
                items = downloaded.map { HomeCardItem.TrackItem(it) },
                isListStyle = true,
            )
        }
        if (locals.isNotEmpty()) {
            list += HomeSection(
                id = "offline_local",
                title = "Local Library",
                items = locals.map { HomeCardItem.TrackItem(it) },
                isListStyle = true,
            )
        }
        return list
    }

    fun selectChip(chip: HomeFilterChip) {
        _uiState.update { it.copy(selectedChip = chip) }
    }

    fun loadHome(forceRefresh: Boolean = true) {
        if (!container.networkMonitor.isCurrentlyOnline()) {
            _uiState.update {
                it.copy(
                    isOffline = true,
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                )
            }
            return
        }
        homeLoadJob?.cancel()
        homeLoadJob = viewModelScope.launch {
            _uiState.update { cur ->
                cur.copy(
                    isOffline = false,
                    isLoading = cur.sections.isEmpty(),
                    isRefreshing = forceRefresh || cur.sections.isNotEmpty(),
                    errorMessage = null,
                )
            }
            container.discoveryRepository.observeHomeFeed(forceRefresh = forceRefresh)
                .collect { snap ->
                    if (!container.networkMonitor.isCurrentlyOnline()) {
                        _uiState.update { cur ->
                            cur.copy(
                                isOffline = true,
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = null,
                            )
                        }
                        return@collect
                    }
                    if (snap.sections.isNotEmpty()) {
                        container.prefetchTopFeedCovers(snap.sections)
                    }
                    _uiState.update { cur ->
                        cur.copy(
                            isLoading = snap.isRefreshing && snap.sections.isEmpty(),
                            isRefreshing = snap.isRefreshing,
                            sections = snap.sections.ifEmpty { cur.sections },
                            errorMessage = snap.errorMessage,
                        )
                    }
                }
        }
    }
}

data class SearchUiState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val results: SearchResultPage = SearchResultPage(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val activeCategory: BrowseCategory? = null,
    val errorMessage: String? = null,
    val hasSearched: Boolean = false,
)

@OptIn(FlowPreview::class)
class SearchViewModel(private val container: AurenAppContainer) : ViewModel() {
    private val queryFlow = MutableStateFlow("")
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val recentSearches: StateFlow<List<String>> = container.searchRepository.observeRecentSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _categoryCovers = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val categoryCovers: StateFlow<Map<String, List<String>>> = _categoryCovers.asStateFlow()
    private val inFlightCoverIds = mutableSetOf<String>()

    private var searchJob: Job? = null

    fun ensureCategoryCovers(category: BrowseCategory) {
        if (_categoryCovers.value.containsKey(category.id) || !inFlightCoverIds.add(category.id)) return
        viewModelScope.launch {
            val urls = container.discoveryRepository.loadCategoryTracks(category)
                .getOrNull()
                ?.let { page ->
                    (page.tracks.mapNotNull { it.artworkUrl } +
                        page.albums.mapNotNull { it.artworkUrl } +
                        page.playlists.mapNotNull { it.artworkUrl })
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(3)
                }.orEmpty()
            if (urls.isNotEmpty()) {
                _categoryCovers.update { it + (category.id to urls) }
            }
            inFlightCoverIds.remove(category.id)
        }
    }

    init {
        viewModelScope.launch {
            queryFlow
                .debounce(350L)
                .distinctUntilChanged()
                .collect { q ->
                    if (q.isBlank()) {
                        _uiState.update { it.copy(suggestions = emptyList()) }
                    } else if (!_uiState.value.hasSearched || _uiState.value.query == q) {
                        val sug = container.searchRepository.suggestions(q).getOrDefault(emptyList())
                        _uiState.update { it.copy(suggestions = sug) }
                    }
                }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update {
            it.copy(
                query = newQuery,
                activeCategory = null,
                errorMessage = null,
                hasSearched = if (newQuery.isBlank()) false else it.hasSearched,
                results = if (newQuery.isBlank()) SearchResultPage() else it.results,
            )
        }
        queryFlow.value = newQuery
    }

    fun selectFilter(filter: SearchFilter) {
        _uiState.update { it.copy(filter = filter) }
        val q = _uiState.value.query.trim()
        if (q.isNotEmpty()) executeSearch(q, filter)
    }

    fun submitSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _uiState.value.query).trim()
        if (q.isEmpty()) return
        _uiState.update { it.copy(query = q, activeCategory = null, suggestions = emptyList()) }
        viewModelScope.launch { container.searchRepository.recordSearch(q) }
        executeSearch(q, _uiState.value.filter)
    }

    fun openCategory(category: BrowseCategory) {
        _uiState.update {
            it.copy(
                activeCategory = category,
                query = category.title,
                suggestions = emptyList(),
                isLoading = true,
                hasSearched = true,
                errorMessage = null,
            )
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            container.discoveryRepository.loadCategoryTracks(category)
                .onSuccess { page ->
                    _uiState.update { it.copy(results = page, isLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Unable to load ${category.title}.",
                        )
                    }
                }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        queryFlow.value = ""
        _uiState.value = SearchUiState(filter = _uiState.value.filter)
    }

    fun loadMore() {
        val s = _uiState.value
        val cont = s.results.continuation ?: return
        if (s.isLoadingMore || s.query.isBlank()) return
        _uiState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            container.searchRepository.search(s.query, s.filter, continuation = cont, includeLocal = false)
                .onSuccess { more ->
                    _uiState.update { cur ->
                        cur.copy(
                            isLoadingMore = false,
                            results = SearchResultPage(
                                tracks = (cur.results.tracks + more.tracks).distinctBy { it.compositeKey },
                                artists = (cur.results.artists + more.artists).distinctBy { "${it.providerId}:${it.id}" },
                                albums = (cur.results.albums + more.albums).distinctBy { "${it.providerId}:${it.id}" },
                                playlists = (cur.results.playlists + more.playlists).distinctBy { it.id },
                                continuation = more.continuation,
                            ),
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    fun deleteRecent(q: String) {
        viewModelScope.launch { container.searchRepository.deleteSearch(q) }
    }

    fun clearRecent() {
        viewModelScope.launch { container.searchRepository.clearSearchHistory() }
    }

    private fun executeSearch(query: String, filter: SearchFilter) {
        searchJob?.cancel()
        _uiState.update { it.copy(isLoading = true, hasSearched = true, errorMessage = null) }
        searchJob = viewModelScope.launch {
            container.searchRepository.search(query, filter, continuation = null, includeLocal = true)
                .onSuccess { page ->
                    _uiState.update {
                        it.copy(
                            results = page,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Search failed. Check your connection or try Local Audio.",
                        )
                    }
                }
        }
    }
}

enum class LibraryTab(val label: String) {
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    LOCAL("Local"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    HISTORY("History"),
    DOWNLOADS("Downloads"),
}

class LibraryViewModel(private val container: AurenAppContainer) : ViewModel() {
    private val _selectedTab = MutableStateFlow(LibraryTab.PLAYLISTS)
    val selectedTab: StateFlow<LibraryTab> = _selectedTab.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _spotifyImportState = MutableStateFlow<com.auren.music.data.spotify.SpotifyImportState>(
        com.auren.music.data.spotify.SpotifyImportState.Idle
    )
    val spotifyImportState: StateFlow<com.auren.music.data.spotify.SpotifyImportState> =
        _spotifyImportState.asStateFlow()
    private var spotifyImportJob: kotlinx.coroutines.Job? = null

    val playlists: StateFlow<List<PlaylistSummary>> = container.playlistRepository.observeUserPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<Track>> = container.libraryRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteKeys: StateFlow<Set<String>> = container.libraryRepository.favoriteKeys
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val savedAlbums: StateFlow<List<AlbumRef>> = container.libraryRepository.savedAlbums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedArtists: StateFlow<List<ArtistRef>> = container.libraryRepository.savedArtists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<Track>> = container.libraryRepository.listeningHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val historyTimeline: StateFlow<List<com.auren.music.domain.model.HistoryTimelineEntry>> =
        container.libraryRepository.historyTimeline
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun deleteHistoryEntry(historyId: Long) {
        viewModelScope.launch {
            container.libraryRepository.deleteHistoryEntry(historyId)
            _statusMessage.value = "Removed from history"
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.libraryRepository.clearHistory()
            _statusMessage.value = "Listening history cleared"
        }
    }

    val localTracks: StateFlow<List<Track>> = container.localAudioProvider.observeLocalTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadItem>> = container.downloadRepository.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadsMap: StateFlow<Map<String, DownloadItem>> = downloads
        .map { list -> list.associateBy { it.trackCompositeKey } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun selectTab(tab: LibraryTab) { _selectedTab.value = tab }
    fun clearMessage() { _statusMessage.value = null }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val added = container.libraryRepository.toggleFavorite(track)
            _statusMessage.value = if (added) "Added to Favorites" else "Removed from Favorites"
        }
    }

    fun createPlaylist(
        name: String,
        description: String? = null,
        coverUri: android.net.Uri? = null,
        autoCoverSeedUrls: List<String> = emptyList(),
        onCreated: ((Long) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val id = container.playlistRepository.createPlaylist(name, description)
            if (coverUri != null) {
                container.playlistCoverManager.saveGalleryCover(id, coverUri)
                    .onSuccess { savedUri -> container.playlistRepository.updatePlaylistArtwork(id, savedUri) }
            }
            // Empty playlists intentionally default to null (AUREN cover) until songs are added.
            _statusMessage.value = "Playlist '$name' created"
            onCreated?.invoke(id)
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            container.playlistRepository.renamePlaylist(playlistId, newName)
            _statusMessage.value = "Playlist renamed"
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            container.playlistRepository.deletePlaylist(playlistId)
            _statusMessage.value = "Playlist deleted"
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            container.playlistRepository.addTrackToPlaylist(playlistId, track)
            _statusMessage.value = "Added '${track.title}' to playlist"
        }
    }

    fun saveQueueAsPlaylist(
        name: String,
        tracks: List<Track>,
        coverUri: android.net.Uri? = null,
        autoGenerateCover: Boolean = true,
    ) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val id = container.playlistRepository.saveQueueAsPlaylist(name, tracks)
            when {
                coverUri != null -> {
                    container.playlistCoverManager.saveGalleryCover(id, coverUri)
                        .onSuccess { savedUri -> container.playlistRepository.updatePlaylistArtwork(id, savedUri) }
                }
                !autoGenerateCover -> {
                    container.playlistCoverManager.cleanupAutoCollages(id)
                    container.playlistRepository.updatePlaylistArtwork(id, null)
                }
                else -> {
                    container.playlistRepository.refreshAutoPlaylistCover(id)
                }
            }
            _statusMessage.value = "Saved ${tracks.size} tracks to '$name'"
        }
    }

    fun importPlaylistJson(json: String) {
        viewModelScope.launch {
            container.playlistRepository.importPlaylistJson(json)
                .onSuccess { _statusMessage.value = "Playlist imported successfully" }
                .onFailure { _statusMessage.value = "Import failed: ${it.message}" }
        }
    }

    fun startSpotifyImport(rawUrl: String) {
        if (!container.networkMonitor.isCurrentlyOnline()) {
            _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Error(
                "You're offline. Connect to the internet to import a Spotify playlist."
            )
            return
        }
        spotifyImportJob?.cancel()
        spotifyImportJob = viewModelScope.launch {
            _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.FetchingPlaylist
            val fetched = container.spotifyPlaylistImporter.fetchPlaylist(rawUrl)
            val payload = fetched.getOrElse { err ->
                _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Error(
                    err.message ?: "Unable to fetch that Spotify playlist. Make sure it's public."
                )
                return@launch
            }

            val result = try {
                container.spotifyPlaylistImporter.matchPlaylistTracks(payload) { progress ->
                    _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Matching(
                        playlistTitle = progress.playlist.title,
                        playlistArtworkUrl = progress.playlist.artworkUrl,
                        processed = progress.processed,
                        total = progress.total,
                        matchedCount = progress.matchedCount,
                        skippedCount = progress.skippedCount,
                        currentTrackTitle = progress.currentTrackTitle,
                        recentMatches = progress.recentMatches,
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (err: Throwable) {
                _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Error(
                    err.message ?: "Failed while matching songs from Spotify."
                )
                return@launch
            }

            if (result.matchedTracks.isEmpty()) {
                _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Error(
                    "Couldn't find playable matches for '${payload.title}'. Try another public playlist."
                )
                return@launch
            }

            _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Saving(
                playlistTitle = payload.title,
                playlistArtworkUrl = payload.artworkUrl ?: result.matchedTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                matchedCount = result.matchedTracks.size,
                skippedCount = result.skippedCount,
            )

            val newId = container.playlistRepository.createPlaylist(payload.title, payload.description)
            container.playlistRepository.addTracksToPlaylist(newId, result.matchedTracks)
            val artwork = payload.artworkUrl
                ?: result.matchedTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
            if (!artwork.isNullOrBlank()) {
                container.playlistRepository.updatePlaylistArtwork(newId, artwork)
            }

            _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Completed(
                playlistId = newId,
                playlistTitle = payload.title,
                playlistArtworkUrl = artwork,
                matchedCount = result.matchedTracks.size,
                skippedCount = result.skippedCount,
            )
            _statusMessage.value = "Imported ${result.matchedTracks.size} tracks into '${payload.title}'"
        }
    }

    fun cancelSpotifyImport() {
        spotifyImportJob?.cancel()
        spotifyImportJob = null
        _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Idle
    }

    fun resetSpotifyImport() {
        if (spotifyImportJob?.isActive != true) {
            _spotifyImportState.value = com.auren.music.data.spotify.SpotifyImportState.Idle
        }
    }

    suspend fun exportPlaylistJson(playlistId: Long): String =
        container.playlistRepository.exportPlaylistJson(playlistId)

    fun scanLocalAudio() {
        viewModelScope.launch {
            container.localAudioProvider.scanMediaStore()
                .onSuccess { count -> _statusMessage.value = "Scanned $count local audio tracks" }
                .onFailure { err -> _statusMessage.value = "Local scan failed: ${err.message}" }
        }
    }

    fun importLocalFile(uri: Uri) {
        viewModelScope.launch {
            container.localAudioProvider.importAudioUri(uri)
                .onSuccess { tr -> _statusMessage.value = "Imported '${tr.title}'" }
                .onFailure { err -> _statusMessage.value = "Audio import failed: ${err.message}" }
        }
    }

    fun importLocalFolder(treeUri: Uri) {
        viewModelScope.launch {
            container.localAudioProvider.importAudioFolder(treeUri)
                .onSuccess { count -> _statusMessage.value = "Imported $count tracks from folder" }
                .onFailure { err -> _statusMessage.value = "Folder import failed: ${err.message}" }
        }
    }

    fun pauseDownload(key: String) = viewModelScope.launch { container.downloadRepository.pause(key) }
    fun resumeDownload(key: String) = viewModelScope.launch { container.downloadRepository.resume(key) }
    fun cancelDownload(key: String) = viewModelScope.launch { container.downloadRepository.cancel(key) }
    fun retryDownload(key: String) = viewModelScope.launch { container.downloadRepository.retry(key) }
    fun deleteDownload(key: String) = viewModelScope.launch { container.downloadRepository.deleteDownloadedFile(key) }

    fun retryWaitingDownloads() = viewModelScope.launch {
        val count = container.downloadRepository.retryWaitingForWifi()
        _statusMessage.value = when {
            count == 0 -> "No downloads waiting for Wi-Fi"
            count == 1 -> "Resumed 1 waiting download"
            else -> "Resumed $count waiting downloads"
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            container.downloadRepository.enqueueDownload(track)
                .onSuccess { state ->
                    _statusMessage.value = when (state) {
                        com.auren.music.domain.model.DownloadState.COMPLETED -> "'${track.title}' is saved offline"
                        com.auren.music.domain.model.DownloadState.WAITING_WIFI -> "'${track.title}' waiting for Wi-Fi"
                        else -> "Downloading '${track.title}' with cover & lyrics"
                    }
                }
                .onFailure { _statusMessage.value = "Could not download track: ${it.message}" }
        }
    }

    fun downloadTracks(tracks: List<Track>, label: String) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            container.downloadRepository.enqueueBatchDownload(tracks)
                .onSuccess { res ->
                    val parts = buildList {
                        if (res.queuedCount > 0) add("${res.queuedCount} queued")
                        if (res.waitingWifiCount > 0) add("${res.waitingWifiCount} waiting for Wi-Fi")
                        if (res.alreadySavedCount > 0) add("${res.alreadySavedCount} already offline")
                    }
                    _statusMessage.value = if (parts.isEmpty()) {
                        "Nothing to download from $label"
                    } else {
                        "$label: ${parts.joinToString(" · ")}"
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = "Could not download $label: ${err.message}"
                }
        }
    }

    fun removeDownloads(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            tracks.forEach { container.downloadRepository.deleteDownloadedFile(it.compositeKey) }
            _statusMessage.value = "Removed offline downloads"
        }
    }
}

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Artist(val detail: ArtistDetail, val isSaved: Boolean) : DetailUiState
    data class Album(val detail: AlbumDetail, val isSaved: Boolean) : DetailUiState
    data class RemotePlaylist(val detail: PlaylistDetail) : DetailUiState
    data class LocalPlaylist(
        val summary: PlaylistSummary,
        val tracks: List<Track>,
        val suggestedTracks: List<Track> = emptyList(),
        val isLoadingSuggestions: Boolean = false,
        val suggestionsError: String? = null,
    ) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

class DetailViewModel(private val container: AurenAppContainer) : ViewModel() {
    private val _uiState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private var activeLocalPlaylistId: Long? = null
    private var localObserverJob: Job? = null
    private var suggestionJob: Job? = null
    private var suggestionSeedOffset: Int = 0
    private var cachedSuggestedTracks: List<Track> = emptyList()
    private var cachedSuggestionsLoading: Boolean = false
    private var cachedSuggestionsError: String? = null
    private var lastSuggestionsPlaylistId: Long? = null
    private var lastSuggestionsQuery: String? = null

    fun loadArtist(providerId: ProviderId, artistId: String) {
        localObserverJob?.cancel()
        suggestionJob?.cancel()
        _uiState.value = DetailUiState.Loading
        viewModelScope.launch {
            val savedKey = "${providerId.key}:$artistId"
            val isSaved = container.database.libraryDao().getAllSavedArtists().any { it.compositeKey == savedKey }
            container.metadataRepository.getArtist(providerId, artistId)
                .onSuccess { _uiState.value = DetailUiState.Artist(it, isSaved) }
                .onFailure { _uiState.value = DetailUiState.Error(it.message ?: "Could not load artist.") }
        }
    }

    fun loadAlbum(providerId: ProviderId, albumId: String) {
        localObserverJob?.cancel()
        suggestionJob?.cancel()
        _uiState.value = DetailUiState.Loading
        viewModelScope.launch {
            val savedKey = "${providerId.key}:$albumId"
            val isSaved = container.database.libraryDao().getAllSavedAlbums().any { it.compositeKey == savedKey }
            container.metadataRepository.getAlbum(providerId, albumId)
                .onSuccess { _uiState.value = DetailUiState.Album(it, isSaved) }
                .onFailure { _uiState.value = DetailUiState.Error(it.message ?: "Could not load album.") }
        }
    }

    fun loadRemotePlaylist(providerId: ProviderId, playlistId: String) {
        localObserverJob?.cancel()
        suggestionJob?.cancel()
        _uiState.value = DetailUiState.Loading
        viewModelScope.launch {
            container.metadataRepository.getPlaylist(providerId, playlistId)
                .onSuccess { _uiState.value = DetailUiState.RemotePlaylist(it) }
                .onFailure { _uiState.value = DetailUiState.Error(it.message ?: "Could not load playlist.") }
        }
    }

    fun loadLocalPlaylist(playlistId: Long) {
        activeLocalPlaylistId = playlistId
        localObserverJob?.cancel()
        if (playlistId != lastSuggestionsPlaylistId) {
            suggestionJob?.cancel()
            suggestionSeedOffset = 0
            cachedSuggestedTracks = emptyList()
            cachedSuggestionsLoading = false
            cachedSuggestionsError = null
            lastSuggestionsQuery = null
        }
        _uiState.value = DetailUiState.Loading
        localObserverJob = viewModelScope.launch {
            container.playlistRepository.observePlaylistTracks(playlistId).collect { tracks ->
                val meta = container.database.playlistDao().getPlaylistById(playlistId)
                if (meta == null) {
                    _uiState.value = DetailUiState.Error("Playlist not found.")
                } else {
                    val existingKeys = tracks.map { it.compositeKey }.toSet()
                    cachedSuggestedTracks = cachedSuggestedTracks.filterNot { it.compositeKey in existingKeys }
                    _uiState.value = DetailUiState.LocalPlaylist(
                        summary = PlaylistSummary(
                            id = meta.id.toString(),
                            providerId = ProviderId.LOCAL,
                            name = meta.name,
                            description = meta.description,
                            creator = "You",
                            artworkUrl = meta.artworkUrl,
                            trackCount = tracks.size,
                            isLocalUserPlaylist = true,
                        ),
                        tracks = tracks,
                        suggestedTracks = cachedSuggestedTracks,
                        isLoadingSuggestions = cachedSuggestionsLoading,
                        suggestionsError = cachedSuggestionsError,
                    )
                    if (lastSuggestionsPlaylistId != playlistId || lastSuggestionsQuery != meta.name) {
                        fetchSuggestionsForPlaylist(playlistId, meta.name, existingKeys)
                    }
                }
            }
        }
    }

    fun refreshPlaylistSuggestions() {
        val current = _uiState.value as? DetailUiState.LocalPlaylist ?: return
        val id = activeLocalPlaylistId ?: return
        suggestionSeedOffset += 1
        fetchSuggestionsForPlaylist(
            playlistId = id,
            playlistName = current.summary.name,
            existingKeys = current.tracks.map { it.compositeKey }.toSet(),
        )
    }

    fun addSuggestedTrackToLocalPlaylist(track: Track) {
        val id = activeLocalPlaylistId ?: return
        cachedSuggestedTracks = cachedSuggestedTracks.filterNot { it.compositeKey == track.compositeKey }
        val current = _uiState.value as? DetailUiState.LocalPlaylist
        if (current != null) {
            _uiState.value = current.copy(suggestedTracks = cachedSuggestedTracks)
        }
        viewModelScope.launch {
            container.playlistRepository.addTrackToPlaylist(id, track)
            val meta = container.database.playlistDao().getPlaylistById(id)
            val latest = _uiState.value as? DetailUiState.LocalPlaylist
            if (meta != null && latest != null && activeLocalPlaylistId == id) {
                _uiState.value = latest.copy(
                    summary = latest.summary.copy(artworkUrl = meta.artworkUrl),
                )
            }
        }
    }

    private fun fetchSuggestionsForPlaylist(
        playlistId: Long,
        playlistName: String,
        existingKeys: Set<String>,
    ) {
        suggestionJob?.cancel()
        lastSuggestionsPlaylistId = playlistId
        lastSuggestionsQuery = playlistName
        cachedSuggestionsLoading = true
        cachedSuggestionsError = null
        (_uiState.value as? DetailUiState.LocalPlaylist)?.let { current ->
            _uiState.value = current.copy(isLoadingSuggestions = true, suggestionsError = null)
        }

        suggestionJob = viewModelScope.launch {
            val favoriteTracks = runCatching {
                container.libraryRepository.favorites.firstOrNull().orEmpty()
            }.getOrDefault(emptyList())

            val query = PlaylistSuggestionsHelper.buildSuggestionQuery(playlistName, suggestionSeedOffset)
            val searchResult = if (container.networkMonitor.isCurrentlyOnline()) {
                container.searchRepository.search(query, SearchFilter.SONGS, includeLocal = true)
            } else {
                Result.failure(IllegalStateException("Offline — showing suggestions from your favorites."))
            }

            val searchTracks = searchResult.getOrNull()?.tracks.orEmpty()
            val latestExisting = (_uiState.value as? DetailUiState.LocalPlaylist)
                ?.tracks?.map { it.compositeKey }?.toSet() ?: existingKeys
            val blended = PlaylistSuggestionsHelper.blendSuggestions(
                searchTracks = searchTracks,
                favoriteTracks = favoriteTracks,
                existingKeys = latestExisting,
                refreshCount = suggestionSeedOffset,
                limit = 12,
            )

            if (activeLocalPlaylistId != playlistId) return@launch
            cachedSuggestedTracks = blended
            cachedSuggestionsLoading = false
            cachedSuggestionsError = if (blended.isEmpty()) {
                searchResult.exceptionOrNull()?.message ?: "No suggestions found right now. Tap refresh to try again."
            } else {
                null
            }
            (_uiState.value as? DetailUiState.LocalPlaylist)?.let { current ->
                _uiState.value = current.copy(
                    suggestedTracks = cachedSuggestedTracks,
                    isLoadingSuggestions = false,
                    suggestionsError = cachedSuggestionsError,
                )
            }
        }
    }

    fun toggleSaveArtist(detail: ArtistDetail) {
        viewModelScope.launch {
            val saved = container.libraryRepository.toggleSaveArtist(
                ArtistRef(detail.id, detail.name, detail.providerId, detail.artworkUrl)
            )
            _uiState.value = DetailUiState.Artist(detail, saved)
        }
    }

    fun toggleSaveAlbum(detail: AlbumDetail) {
        viewModelScope.launch {
            val saved = container.libraryRepository.toggleSaveAlbum(
                AlbumRef(detail.id, detail.title, detail.artistName, detail.providerId, detail.artworkUrl, detail.releaseYear)
            )
            _uiState.value = DetailUiState.Album(detail, saved)
        }
    }

    fun moveTrackInLocalPlaylist(from: Int, to: Int) {
        val id = activeLocalPlaylistId ?: return
        val current = (_uiState.value as? DetailUiState.LocalPlaylist)?.tracks ?: return
        if (from !in current.indices || to !in current.indices || from == to) return
        val mutable = current.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        viewModelScope.launch {
            container.playlistRepository.reorderPlaylistTracks(id, mutable.map { it.compositeKey })
        }
    }

    fun removeTrackFromLocalPlaylist(trackCompositeKey: String) {
        val id = activeLocalPlaylistId ?: return
        viewModelScope.launch {
            container.playlistRepository.removeTrackFromPlaylist(id, trackCompositeKey)
            val meta = container.database.playlistDao().getPlaylistById(id)
            val latest = _uiState.value as? DetailUiState.LocalPlaylist
            if (meta != null && latest != null && activeLocalPlaylistId == id) {
                _uiState.value = latest.copy(
                    summary = latest.summary.copy(artworkUrl = meta.artworkUrl),
                )
            }
        }
    }

    fun renameLocalPlaylist(newName: String) {
        val id = activeLocalPlaylistId ?: return
        viewModelScope.launch {
            container.playlistRepository.renamePlaylist(id, newName)
            val meta = container.database.playlistDao().getPlaylistById(id)
            val latest = _uiState.value as? DetailUiState.LocalPlaylist
            if (meta != null && latest != null && activeLocalPlaylistId == id) {
                _uiState.value = latest.copy(summary = latest.summary.copy(name = meta.name))
                fetchSuggestionsForPlaylist(id, meta.name, latest.tracks.map { it.compositeKey }.toSet())
            }
        }
    }

    fun setLocalPlaylistCoverFromGallery(uri: Uri, onResult: (String) -> Unit) {
        val id = activeLocalPlaylistId ?: return
        viewModelScope.launch {
            container.playlistCoverManager.saveGalleryCover(id, uri)
                .onSuccess { savedUri ->
                    container.playlistRepository.updatePlaylistArtwork(id, savedUri)
                    (_uiState.value as? DetailUiState.LocalPlaylist)?.let { current ->
                        _uiState.value = current.copy(summary = current.summary.copy(artworkUrl = savedUri))
                    }
                    onResult("Playlist cover updated from gallery")
                }
                .onFailure { err ->
                    onResult("Could not set cover: ${err.message}")
                }
        }
    }

    fun generateLocalPlaylistCollage(onResult: (String) -> Unit) {
        val id = activeLocalPlaylistId ?: return
        viewModelScope.launch {
            // Clearing a custom cover lets refreshAutoPlaylistCover apply the exact Spotify rule:
            // 0 songs -> AUREN default, 1-3 -> 1st song cover, 4+ -> 2x2 collage of first 4 songs added.
            val currentArt = container.database.playlistDao().getPlaylistById(id)?.artworkUrl
            if (com.auren.music.data.local.PlaylistCoverManager.isCustomGalleryCover(currentArt)) {
                container.playlistRepository.updatePlaylistArtwork(id, null)
            }
            container.playlistRepository.refreshAutoPlaylistCover(id)
            val updatedArt = container.database.playlistDao().getPlaylistById(id)?.artworkUrl
            (_uiState.value as? DetailUiState.LocalPlaylist)?.let { current ->
                _uiState.value = current.copy(summary = current.summary.copy(artworkUrl = updatedArt))
            }
            val msg = when {
                updatedArt == null -> "Using default AUREN cover"
                com.auren.music.data.local.PlaylistCoverManager.isAutoCollageCover(updatedArt) -> "Auto 4-cover collage enabled"
                else -> "Using first song cover (collage starts at 4 songs)"
            }
            onResult(msg)
        }
    }

    fun resetLocalPlaylistCover(onResult: (String) -> Unit) {
        val id = activeLocalPlaylistId ?: return
        viewModelScope.launch {
            container.playlistCoverManager.cleanupAutoCollages(id)
            container.playlistRepository.updatePlaylistArtwork(id, null)
            (_uiState.value as? DetailUiState.LocalPlaylist)?.let { current ->
                _uiState.value = current.copy(summary = current.summary.copy(artworkUrl = null))
            }
            onResult("Playlist cover reset to default AUREN")
        }
    }

    suspend fun exportCurrentLocalPlaylist(): String? {
        val id = activeLocalPlaylistId ?: return null
        return container.playlistRepository.exportPlaylistJson(id)
    }
}

data class SettingsStorageStats(
    val isLoading: Boolean = true,
    val imageCacheBytes: Long = 0L,
    val localArtworkBytes: Long = 0L,
    val homeFeedCacheBytes: Long = 0L,
    val offlineAudioBytes: Long = 0L,
    val offlineTileBytes: Long = 0L,
    val lyricsCount: Int = 0,
    val palettesCount: Int = 0,
    val historyCount: Int = 0,
    val journeyCount: Int = 0,
) {
    val totalDiskCacheBytes: Long
        get() = imageCacheBytes + localArtworkBytes + homeFeedCacheBytes

    val totalOfflineBytes: Long
        get() = offlineAudioBytes + offlineTileBytes

    companion object {
        fun formatBytes(bytes: Long): String = when {
            bytes <= 0L -> "0 KB"
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

class SettingsViewModel(private val container: AurenAppContainer) : ViewModel() {
    val settings: StateFlow<AurenSettings> = container.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AurenSettings())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _storageStats = MutableStateFlow(SettingsStorageStats())
    val storageStats: StateFlow<SettingsStorageStats> = _storageStats.asStateFlow()

    val innerTubeDiagnostic: String
        get() = container.innerTubeProvider.lastDiagnostic

    fun clearMessage() { _statusMessage.value = null }

    fun refreshStorageStats() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val imageBytes = container.computeDirectoryBytes("image_cache")
        val localArtBytes = container.computeDirectoryBytes("local_artwork")
        val feedBytes = container.homeFeedDiskCache.sizeBytes()
        val offlineAudioBytes = runCatching { container.downloadRepository.getTotalDownloadedBytes() }.getOrDefault(0L)
        val offlineTileBytes = runCatching { container.offlineJourneyManager.totalOfflineTileBytes() }.getOrDefault(0L)
        val lyricsCount = runCatching { container.database.lyricsAndPaletteDao().countLyrics() }.getOrDefault(0)
        val palettesCount = runCatching { container.database.lyricsAndPaletteDao().countPalettes() }.getOrDefault(0)
        val historyCount = runCatching { container.database.libraryDao().countHistory() }.getOrDefault(0)
        val journeyCount = runCatching { container.journeyStoreRepository.countJourneys() }.getOrDefault(0)
        _storageStats.value = SettingsStorageStats(
            isLoading = false,
            imageCacheBytes = imageBytes,
            localArtworkBytes = localArtBytes,
            homeFeedCacheBytes = feedBytes,
            offlineAudioBytes = offlineAudioBytes,
            offlineTileBytes = offlineTileBytes,
            lyricsCount = lyricsCount,
            palettesCount = palettesCount,
            historyCount = historyCount,
            journeyCount = journeyCount,
        )
    }

    fun setAmoledBlack(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setAmoledBlack(enabled) }
    fun setCrimsonIntensity(value: Float) = viewModelScope.launch { container.settingsStore.setCrimsonIntensity(value) }
    fun setDynamicArtworkColors(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setDynamicArtworkColors(enabled) }
    fun setReducedMotion(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setReducedMotion(enabled) }
    fun setPlayerArtworkStyle(style: com.auren.music.domain.model.PlayerArtworkStyle) =
        viewModelScope.launch { container.settingsStore.setPlayerArtworkStyle(style) }
    fun setMiniPlayerStyle(style: com.auren.music.domain.model.MiniPlayerStyle) =
        viewModelScope.launch { container.settingsStore.setMiniPlayerStyle(style) }
    fun setAudioQuality(q: AudioQualityPreference) = viewModelScope.launch { container.settingsStore.setAudioQuality(q) }
    fun setDownloadQuality(q: com.auren.music.domain.model.DownloadQualityPreference) =
        viewModelScope.launch { container.settingsStore.setDownloadQuality(q) }
    fun setGapless(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setGaplessPlayback(enabled) }
    fun setCrossfade(sec: Int) = viewModelScope.launch { container.settingsStore.setCrossfadeSeconds(sec) }
    fun setVolumeNormalization(enabled: Boolean) =
        viewModelScope.launch { container.settingsStore.setVolumeNormalization(enabled) }
    fun setLyricsPrimary(source: LyricsSourceId) = viewModelScope.launch { container.settingsStore.setLyricsPrimarySource(source) }
    fun setAutoScrollLyrics(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setAutoScrollLyrics(enabled) }
    fun setShowTranslation(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setShowLyricsTranslation(enabled) }
    fun setEqualizerEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settingsStore.setEqualizerEnabled(enabled)
        com.auren.music.playback.EqualizerBridge.setEnabled(enabled)
    }
    fun setEqualizerPreset(preset: String) = viewModelScope.launch {
        val bands = if (preset.equals(com.auren.music.playback.EqualizerBridge.CUSTOM_PRESET, ignoreCase = true)) {
            settings.value.equalizerCustomBands
        } else {
            com.auren.music.playback.EqualizerBridge.presetBands(preset)
        }
        container.settingsStore.setEqualizerPreset(preset)
        container.settingsStore.setEqualizerCustomBands(bands)
        com.auren.music.playback.EqualizerBridge.setPreset(preset)
    }
    fun setEqualizerCustomBands(bands: List<Float>) = viewModelScope.launch {
        val clamped = com.auren.music.playback.EqualizerBridge.clampBands(bands)
        container.settingsStore.setEqualizerPreset(com.auren.music.playback.EqualizerBridge.CUSTOM_PRESET)
        container.settingsStore.setEqualizerCustomBands(clamped)
        com.auren.music.playback.EqualizerBridge.setCustomBands(clamped)
    }
    fun setWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { container.settingsStore.setWifiOnlyDownloads(enabled) }
    fun setDefaultLibrarySort(sort: com.auren.music.domain.model.LibrarySortOrder) =
        viewModelScope.launch { container.settingsStore.setDefaultLibrarySort(sort) }

    fun completeOnboarding() = viewModelScope.launch {
        container.settingsStore.setOnboardingCompleted(true)
    }

    fun replayOnboarding() = viewModelScope.launch {
        container.settingsStore.setOnboardingCompleted(false)
    }

    suspend fun resolveInitialOnboardingNeed(): Boolean {
        val loaded = container.settingsStore.settings.firstOrNull() ?: return false
        if (loaded.onboardingSentinelInitialized) return !loaded.onboardingCompleted
        val hasExistingData = runCatching {
            val libDao = container.database.libraryDao()
            val plDao = container.database.playlistDao()
            val hasHistory = libDao.getAllHistory().isNotEmpty()
            val hasFavs = libDao.getAllFavorites().isNotEmpty()
            val hasPlaylists = plDao.getAllPlaylists().isNotEmpty()
            val hasSavedAlbums = libDao.getAllSavedAlbums().isNotEmpty()
            val hasLastTint = loaded.lastDominantArgb != null
            hasHistory || hasFavs || hasPlaylists || hasSavedAlbums || hasLastTint
        }.getOrDefault(false)
        container.settingsStore.markOnboardingInitialized(completed = hasExistingData)
        return !hasExistingData
    }

    fun clearImageCache() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.clearImageCaches()
        _statusMessage.value = "Artwork image cache cleared"
        refreshStorageStats()
    }

    fun clearHomeFeedCache() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.homeFeedDiskCache.clear()
        _statusMessage.value = "Home feed cache cleared"
        refreshStorageStats()
    }

    fun clearLyricsCache() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.lyricsEngine.clearCache()
        _statusMessage.value = "Lyrics cache cleared"
        refreshStorageStats()
    }

    fun clearPaletteCache() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.paletteExtractor.clearMemoryCache()
        container.database.lyricsAndPaletteDao().clearPalettes()
        _statusMessage.value = "Artwork palette cache cleared"
        refreshStorageStats()
    }

    fun clearAllCaches() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.clearImageCaches()
        container.homeFeedDiskCache.clear()
        container.lyricsEngine.clearCache()
        container.paletteExtractor.clearMemoryCache()
        container.database.lyricsAndPaletteDao().clearPalettes()
        _statusMessage.value = "All temporary caches cleared"
        refreshStorageStats()
    }

    fun clearListeningHistory() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.libraryRepository.clearHistory()
        _statusMessage.value = "Listening history cleared"
        refreshStorageStats()
    }

    fun setJourneyMemoriesEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settingsStore.setJourneyMemoriesEnabled(enabled)
    }

    fun setJourneyArrivalPromptEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settingsStore.setJourneyArrivalPromptEnabled(enabled)
    }

    fun clearJourneyLocationTrails() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.journeyStoreRepository.clearLocationTrailsOnly()
        _statusMessage.value = "Saved journey location trails cleared"
        refreshStorageStats()
    }

    fun clearAllJourneys() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        container.journeyStoreRepository.clearAllJourneys()
        _statusMessage.value = "All journey memories deleted"
        refreshStorageStats()
    }

    suspend fun exportBackupJson(): String = container.backupManager.exportBackupJson()

    fun importBackupJson(json: String) = viewModelScope.launch {
        container.backupManager.importBackupJson(json)
            .onSuccess { msg ->
                _statusMessage.value = msg
                refreshStorageStats()
            }
            .onFailure { err -> _statusMessage.value = "Restore failed: ${err.message}" }
    }
}

class AurenViewModelFactory(
    private val container: AurenAppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(container) as T
        modelClass.isAssignableFrom(SearchViewModel::class.java) -> SearchViewModel(container) as T
        modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(container) as T
        modelClass.isAssignableFrom(DetailViewModel::class.java) -> DetailViewModel(container) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container) as T
        modelClass.isAssignableFrom(JourneyViewModel::class.java) -> JourneyViewModel(container) as T
        modelClass.isAssignableFrom(MemoriesViewModel::class.java) -> MemoriesViewModel(container) as T
        else -> error("Unknown ViewModel class: ${modelClass.name}")
    }
}
