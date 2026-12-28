package com.auren.music.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.auren.music.di.AurenAppContainer
import com.auren.music.domain.model.DestinationPlace
import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyDetail
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyLocationSample
import com.auren.music.domain.model.JourneyRecord
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.JourneyStatus
import com.auren.music.domain.model.MemoryDateFilter
import com.auren.music.domain.model.OfflineJourney
import com.auren.music.domain.model.OfflineJourneyStatus
import com.auren.music.domain.model.SoundtrackCandidate
import com.auren.music.domain.model.SoundtrackMode
import com.auren.music.domain.model.SoundtrackPreview
import com.auren.music.domain.model.Track
import com.auren.music.journey.ActiveJourneySnapshot
import com.auren.music.journey.JourneyTrackingBus
import com.auren.music.journey.JourneyTrackingService
import com.auren.music.journey.SmartSoundtrackGenerator
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class OfflineJourneySaveUiState(
    val savedTiles: Int = 0,
    val totalTiles: Int = 0,
    val statusText: String = "Preparing offline bundle…",
) {
    val progressFraction: Float
        get() = if (totalTiles <= 0) 0f else (savedTiles.toFloat() / totalTiles.toFloat()).coerceIn(0f, 1f)
}

data class JourneyExploreUiState(
    val hasLocationPermission: Boolean = false,
    val isLocationEnabled: Boolean = true,
    val isLocating: Boolean = false,
    val currentLocation: JourneyLocationSample? = null,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<DestinationPlace> = emptyList(),
    val searchError: String? = null,
    val selectedDestination: DestinationPlace? = null,
    val isRouting: Boolean = false,
    val routes: List<JourneyRoute> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val routeError: String? = null,
    val soundtrackSheetVisible: Boolean = false,
    val isLoadingSoundtrack: Boolean = false,
    val soundtrackPreview: SoundtrackPreview? = null,
    val soundtrackMode: SoundtrackMode = SoundtrackMode.SMART_SUGGESTED,
    val showCompletionSummary: Boolean = false,
    val lastCompletedSummary: JourneyRecord? = null,
    val statusNotice: String? = null,
    val mapRecenterToken: Int = 0,
) {
    val selectedRoute: JourneyRoute?
        get() = routes.getOrNull(selectedRouteIndex) ?: routes.firstOrNull()
}

@OptIn(FlowPreview::class)
class JourneyViewModel(private val container: AurenAppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(JourneyExploreUiState())
    val uiState: StateFlow<JourneyExploreUiState> = _uiState.asStateFlow()

    val trackingState: StateFlow<ActiveJourneySnapshot> = JourneyTrackingBus.state

    val pinnedDestinations: StateFlow<List<DestinationPlace>> =
        container.journeyStoreRepository.pinnedDestinations
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentDestinations: StateFlow<List<DestinationPlace>> =
        container.journeyStoreRepository.recentDestinations
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentJourneys: StateFlow<List<JourneyRecord>> =
        container.journeyStoreRepository.journeyRecords
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val offlineJourneys: StateFlow<List<OfflineJourney>> =
        container.offlineJourneyManager.offlineJourneys
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _offlineSaveProgress = MutableStateFlow<OfflineJourneySaveUiState?>(null)
    val offlineSaveProgress: StateFlow<OfflineJourneySaveUiState?> = _offlineSaveProgress.asStateFlow()

    private var offlineSaveJob: Job? = null
    private val searchQueryFlow = MutableStateFlow("")
    private var searchJob: Job? = null
    private var routeJob: Job? = null

    init {
        refreshPermissionAndLocation()
        viewModelScope.launch {
            searchQueryFlow
                .debounce(420L)
                .distinctUntilChanged()
                .collect { q ->
                    if (q.trim().length < 2) {
                        _uiState.update { it.copy(isSearching = false, searchResults = emptyList(), searchError = null) }
                    } else {
                        executeDestinationSearch(q.trim())
                    }
                }
        }
    }

    fun refreshPermissionAndLocation() {
        val hasPerm = container.locationRepository.hasLocationPermission()
        val gpsOn = container.locationRepository.isLocationEnabled()
        _uiState.update {
            it.copy(
                hasLocationPermission = hasPerm,
                isLocationEnabled = gpsOn,
            )
        }
        if (hasPerm && gpsOn) {
            fetchCurrentLocation()
        }
    }

    fun fetchCurrentLocation() {
        if (!container.locationRepository.hasLocationPermission()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true, statusNotice = null) }
            val loc = runCatching { container.locationRepository.getCurrentLocation() }.getOrNull()
            val gpsOn = container.locationRepository.isLocationEnabled()
            _uiState.update { cur ->
                cur.copy(
                    isLocating = false,
                    isLocationEnabled = gpsOn,
                    currentLocation = loc ?: cur.currentLocation,
                    mapRecenterToken = if (loc != null) cur.mapRecenterToken + 1 else cur.mapRecenterToken,
                    statusNotice = if (loc == null && gpsOn) "Waiting for a GPS fix. You can still search destinations." else null,
                )
            }
        }
    }

    fun requestRecenter() {
        _uiState.update { it.copy(mapRecenterToken = it.mapRecenterToken + 1) }
        if (container.locationRepository.hasLocationPermission()) {
            fetchCurrentLocation()
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchError = null,
                isSearching = query.trim().length >= 2,
            )
        }
        searchQueryFlow.value = query
    }

    fun submitSearch() {
        val trimmed = _uiState.value.searchQuery.trim()
        if (trimmed.length >= 2) {
            executeDestinationSearch(trimmed)
        }
    }

    private fun executeDestinationSearch(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null) }
            val near = _uiState.value.currentLocation
            container.geocodingRepository.searchDestinations(
                query = query,
                nearLat = near?.lat,
                nearLon = near?.lon,
                limit = 8,
            ).onSuccess { results ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = results,
                        searchError = if (results.isEmpty()) "No destinations found for \"$query\"." else null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = emptyList(),
                        searchError = err.message ?: "Destination search failed. Check your connection.",
                    )
                }
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchQueryFlow.value = ""
        _uiState.update {
            it.copy(searchQuery = "", searchResults = emptyList(), searchError = null, isSearching = false)
        }
    }

    fun selectDestination(place: DestinationPlace) {
        val pinnedIds = pinnedDestinations.value.map { it.id }.toSet()
        val resolvedPlace = place.copy(isPinned = place.isPinned || place.id in pinnedIds)
        _uiState.update {
            it.copy(
                selectedDestination = resolvedPlace,
                searchResults = emptyList(),
                searchQuery = "",
                routes = emptyList(),
                selectedRouteIndex = 0,
                routeError = null,
            )
        }
        searchQueryFlow.value = ""
        computeRouteTo(resolvedPlace)
    }

    fun selectMapPin(lat: Double, lon: Double) {
        val provisional = DestinationPlace(
            id = String.format(Locale.US, "pin_%.5f_%.5f", lat, lon),
            name = "Dropped pin",
            subtitle = String.format(Locale.US, "%.4f, %.4f", lat, lon),
            address = String.format(Locale.US, "%.5f, %.5f", lat, lon),
            lat = lat,
            lon = lon,
        )
        selectDestination(provisional)
        viewModelScope.launch {
            container.geocodingRepository.reverseGeocode(lat, lon).onSuccess { label ->
                _uiState.update { cur ->
                    if (cur.selectedDestination?.id == provisional.id) {
                        cur.copy(selectedDestination = cur.selectedDestination.copy(name = label))
                    } else cur
                }
            }
        }
    }

    fun computeRouteTo(destination: DestinationPlace) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            _uiState.update { it.copy(isRouting = true, routeError = null) }
            val originSample = _uiState.value.currentLocation ?: container.locationRepository.getCurrentLocation()
            if (originSample == null) {
                _uiState.update {
                    it.copy(
                        isRouting = false,
                        routeError = if (!it.hasLocationPermission) {
                            "Grant location permission to calculate a route from your position."
                        } else {
                            "Current location unavailable. Enable GPS and retry."
                        },
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(currentLocation = originSample) }
            val origin = GeoPointData(originSample.lat, originSample.lon)
            val dest = GeoPointData(destination.lat, destination.lon)
            container.routeRepository.fetchRoutes(origin, dest)
                .onSuccess { routes ->
                    _uiState.update {
                        it.copy(
                            isRouting = false,
                            routes = routes,
                            selectedRouteIndex = 0,
                            routeError = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isRouting = false,
                            routes = emptyList(),
                            routeError = err.message ?: "Unable to calculate route. Please check your connection.",
                        )
                    }
                }
        }
    }

    fun selectRoute(index: Int) {
        val routes = _uiState.value.routes
        if (index in routes.indices) {
            _uiState.update { it.copy(selectedRouteIndex = index) }
        }
    }

    fun clearSelectedDestination() {
        routeJob?.cancel()
        _uiState.update {
            it.copy(
                selectedDestination = null,
                routes = emptyList(),
                selectedRouteIndex = 0,
                routeError = null,
                soundtrackSheetVisible = false,
            )
        }
    }

    fun togglePinDestination(place: DestinationPlace) {
        viewModelScope.launch {
            val nowPinned = container.journeyStoreRepository.togglePinDestination(place)
            _uiState.update { cur ->
                val updated = if (cur.selectedDestination?.id == place.id) {
                    cur.selectedDestination.copy(isPinned = nowPinned)
                } else cur.selectedDestination
                cur.copy(
                    selectedDestination = updated,
                    statusNotice = if (nowPinned) "Saved ${place.name}" else "Removed ${place.name} from saved",
                )
            }
        }
    }

    fun openSoundtrackPreview(shuffle: Boolean = false) {
        val route = _uiState.value.selectedRoute ?: return
        _uiState.update {
            it.copy(
                soundtrackSheetVisible = true,
                isLoadingSoundtrack = true,
            )
        }
        viewModelScope.launch {
            val favorites = runCatching { container.libraryRepository.favorites.first() }.getOrDefault(emptyList())
            val history = runCatching { container.libraryRepository.recentlyPlayed.first() }.getOrDefault(emptyList())
            val queue = container.playerController.state.value.queue.map { it.track }
            val playlistTracks = runCatching {
                val pls = container.database.playlistDao().getAllPlaylists().take(3)
                pls.flatMap { pl ->
                    container.playlistRepository.observePlaylistTracks(pl.id).first()
                }
            }.getOrDefault(emptyList())

            val downloads = runCatching {
                container.downloadRepository.observeDownloads().first()
                    .filter { it.state == com.auren.music.domain.model.DownloadState.COMPLETED && !it.localFilePath.isNullOrBlank() }
                    .map { it.toTrack() }
            }.getOrDefault(emptyList())
            val locals = runCatching {
                container.localAudioProvider.observeLocalTracks().first()
            }.getOrDefault(emptyList())

            val targetDurationMs = SmartSoundtrackGenerator.computeTargetDurationMs(route.durationSeconds)
            val libraryExtras = (downloads + locals + playlistTracks).distinctBy { it.compositeKey }
            val knownKeys = (favorites + history).map { it.compositeKey }.toSet()

            // Fetch real RDAMVM radio-mix tracks in up to 3 fast rounds until the full buffered trip time is covered.
            val discoveredSimilar = mutableListOf<Track>()
            val discoveredKeys = HashSet<String>()
            val queriedSeeds = HashSet<String>()

            fun estimatedDurationMs(list: List<Track>): Long =
                list.sumOf { if (it.durationMs > 5_000L) it.durationMs else 210_000L }

            if (container.networkMonitor.isCurrentlyOnline()) {
                var seedPool = (history.take(5) + favorites.take(4) + queue.take(3) + libraryExtras.take(3))
                    .filter { it.providerId != com.auren.music.domain.model.ProviderId.LOCAL }
                    .distinctBy { it.compositeKey }
                    .shuffled()

                for (round in 0 until 3) {
                    val currentTotalMs = estimatedDurationMs(
                        (discoveredSimilar + favorites.take(4) + history.take(3)).distinctBy { it.compositeKey }
                    )
                    if (currentTotalMs >= targetDurationMs && discoveredSimilar.size >= 6) break

                    val batchSeeds = seedPool
                        .filter { it.compositeKey !in queriedSeeds && it.providerId != com.auren.music.domain.model.ProviderId.LOCAL }
                        .take(3)
                    if (batchSeeds.isEmpty()) break
                    queriedSeeds.addAll(batchSeeds.map { it.compositeKey })

                    val batchResults = kotlinx.coroutines.coroutineScope {
                        batchSeeds.map { seed ->
                            async {
                                runCatching {
                                    container.metadataRepository.getRelatedTracks(seed).getOrDefault(emptyList())
                                }.getOrDefault(emptyList())
                            }
                        }.awaitAll()
                            .flatten()
                    }
                    for (t in batchResults) {
                        if (discoveredKeys.add(t.compositeKey)) {
                            discoveredSimilar.add(t)
                        }
                    }
                    // Expand next round using newly discovered tracks so even a 1-song history builds a full trip mix.
                    seedPool = discoveredSimilar
                        .filter { it.compositeKey !in queriedSeeds }
                        .shuffled()
                }
            }

            val orderedSimilar = discoveredSimilar
                .distinctBy { it.compositeKey }
                .sortedBy { if (it.compositeKey in knownKeys) 1 else 0 }

            val preview = SmartSoundtrackGenerator.buildPreview(
                routeDurationSeconds = route.durationSeconds,
                favorites = favorites,
                recentHistory = history,
                currentQueue = queue,
                playlistTracks = libraryExtras,
                similarTracks = orderedSimilar,
                shuffle = shuffle,
                allowLoopWhenShort = true,
            )
            _uiState.update {
                it.copy(
                    isLoadingSoundtrack = false,
                    soundtrackPreview = preview,
                    soundtrackMode = SoundtrackMode.SMART_SUGGESTED,
                )
            }
        }
    }

    fun dismissSoundtrackPreview() {
        _uiState.update { it.copy(soundtrackSheetVisible = false) }
    }

    fun removeSoundtrackCandidate(trackKey: String) {
        val current = _uiState.value.soundtrackPreview ?: return
        val updated = current.candidates.filterNot { it.track.compositeKey == trackKey }
        _uiState.update {
            it.copy(
                soundtrackPreview = SmartSoundtrackGenerator.recomputePreview(updated, current.routeDurationMs),
                soundtrackMode = SoundtrackMode.MANUAL,
            )
        }
    }

    fun shuffleSoundtrackPreview() {
        val current = _uiState.value.soundtrackPreview ?: return
        val shuffled = current.candidates.shuffled()
        _uiState.update {
            it.copy(
                soundtrackPreview = SmartSoundtrackGenerator.recomputePreview(shuffled, current.routeDurationMs),
                soundtrackMode = SoundtrackMode.SMART_SUGGESTED,
            )
        }
    }

    fun startJourney(
        context: Context,
        soundtrackTracksToApply: List<Track>?,
        mode: SoundtrackMode,
    ) {
        val cur = _uiState.value
        val dest = cur.selectedDestination ?: return
        val route = cur.selectedRoute ?: return
        val originSample = cur.currentLocation ?: return

        viewModelScope.launch {
            val settings = container.settingsStore.settings.first()
            val recordMemories = settings.journeyMemoriesEnabled
            val journeyId = container.journeyStoreRepository.createActiveJourney(
                originName = "Current location",
                originLat = originSample.lat,
                originLon = originSample.lon,
                destination = dest,
                route = route,
                soundtrackMode = mode,
                recordMemories = recordMemories,
            )

            // Apply chosen soundtrack ONLY when user explicitly chose the suggested/edited mix
            if (!soundtrackTracksToApply.isNullOrEmpty()) {
                container.playerController.playTrack(soundtrackTracksToApply.first(), soundtrackTracksToApply)
            }

            JourneyTrackingBus.update {
                ActiveJourneySnapshot(
                    journeyId = journeyId,
                    destination = dest,
                    route = route,
                    status = JourneyStatus.ACTIVE,
                    currentLocation = originSample,
                    traveledPoints = listOf(originSample),
                    distanceTraveledMeters = 0.0,
                    remainingDistanceMeters = route.distanceMeters,
                    etaSeconds = route.durationSeconds,
                    nextStepInstruction = route.steps.firstOrNull()?.instruction,
                    tracksPlayedCount = if (container.playerController.state.value.isPlaying) 1 else 0,
                    startedAtEpochMs = System.currentTimeMillis(),
                    arrivalPromptVisible = false,
                    recordMemories = recordMemories,
                )
            }

            _uiState.update { it.copy(soundtrackSheetVisible = false, statusNotice = null) }
            JourneyTrackingService.start(context)
        }
    }

    fun pauseOrResumeJourney(context: Context) {
        val snap = JourneyTrackingBus.state.value
        val action = if (snap.status == JourneyStatus.PAUSED) {
            JourneyTrackingService.ACTION_RESUME
        } else {
            JourneyTrackingService.ACTION_PAUSE
        }
        JourneyTrackingService.sendAction(context, action)
    }

    fun endJourney(context: Context, arrived: Boolean) {
        val snap = JourneyTrackingBus.state.value
        val journeyId = snap.journeyId
        val action = if (arrived) JourneyTrackingService.ACTION_FINISH_ARRIVED else JourneyTrackingService.ACTION_END
        JourneyTrackingService.sendAction(context, action)
        if (journeyId != null) {
            viewModelScope.launch {
                val detail = container.journeyStoreRepository.getJourneyDetail(journeyId)
                _uiState.update {
                    it.copy(
                        selectedDestination = null,
                        routes = emptyList(),
                        showCompletionSummary = detail != null,
                        lastCompletedSummary = detail?.record,
                    )
                }
            }
        }
    }

    fun dismissArrivalAndKeepTracking(context: Context) {
        JourneyTrackingService.sendAction(context, JourneyTrackingService.ACTION_KEEP_TRACKING)
    }

    fun dismissCompletionSummary() {
        _uiState.update { it.copy(showCompletionSummary = false, lastCompletedSummary = null) }
        JourneyTrackingBus.reset()
    }

    fun saveSelectedRouteOffline() {
        val cur = _uiState.value
        val dest = cur.selectedDestination ?: return
        val route = cur.selectedRoute ?: return
        val previewTracks = cur.soundtrackPreview?.candidates?.map { it.track }.orEmpty()
        val queueTracks = container.playerController.state.value.queue.map { it.track }
        val tracks = (previewTracks.ifEmpty { queueTracks }).distinctBy { it.compositeKey }
        launchOfflineSave(dest, route, tracks)
    }

    fun savePreviewOffline() {
        val cur = _uiState.value
        val dest = cur.selectedDestination ?: return
        val route = cur.selectedRoute ?: return
        val tracks = cur.soundtrackPreview?.candidates?.map { it.track }.orEmpty()
        launchOfflineSave(dest, route, tracks)
    }

    private fun launchOfflineSave(
        dest: DestinationPlace,
        route: JourneyRoute,
        soundtrackTracks: List<Track>,
    ) {
        if (offlineSaveJob?.isActive == true) {
            _uiState.update { it.copy(statusNotice = "Already saving an offline journey…") }
            return
        }
        val originLat = _uiState.value.currentLocation?.lat ?: route.points.firstOrNull()?.lat ?: dest.lat
        val originLon = _uiState.value.currentLocation?.lon ?: route.points.firstOrNull()?.lon ?: dest.lon
        _offlineSaveProgress.value = OfflineJourneySaveUiState(0, 0, "Preparing offline bundle…")
        offlineSaveJob = viewModelScope.launch {
            container.offlineJourneyManager.saveJourneyOffline(
                originName = "Current location",
                originLat = originLat,
                originLon = originLon,
                destination = dest,
                route = route,
                soundtrackTracks = soundtrackTracks,
                onProgress = { saved, total, text ->
                    _offlineSaveProgress.value = OfflineJourneySaveUiState(saved, total, text)
                },
            ).onSuccess { result ->
                _offlineSaveProgress.value = null
                _uiState.update { it.copy(statusNotice = result.notice) }
            }.onFailure { err ->
                _offlineSaveProgress.value = null
                _uiState.update { it.copy(statusNotice = "Offline save failed: ${err.message}") }
            }
        }
    }

    fun openOfflineJourney(offline: OfflineJourney) {
        val route = offline.toRoute()
        val dest = offline.toDestination()
        _uiState.update {
            it.copy(
                selectedDestination = dest,
                routes = listOf(route),
                selectedRouteIndex = 0,
                routeError = null,
                searchResults = emptyList(),
                searchQuery = "",
                statusNotice = "Loaded offline route to ${offline.destinationName} (${offline.savedTiles} map tiles)",
            )
        }
        viewModelScope.launch {
            val keys = offline.trackKeys
            if (keys.isNotEmpty()) {
                val downloads = container.downloadRepository.getDownloadsForKeys(keys)
                val completed = downloads.filter { it.localFilePath != null }
                if (completed.isNotEmpty()) {
                    val tracks = completed.map { it.toTrack() }
                    container.playerController.playTrack(tracks.first(), tracks)
                }
            }
        }
    }

    fun deleteOfflineJourney(id: Long) {
        viewModelScope.launch {
            container.offlineJourneyManager.deleteOfflineJourney(id)
            _uiState.update { it.copy(statusNotice = "Offline journey removed") }
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }
}

class MemoriesViewModel(private val container: AurenAppContainer) : ViewModel() {
    private val _dateFilter = MutableStateFlow(MemoryDateFilter.ALL)
    val dateFilter: StateFlow<MemoryDateFilter> = _dateFilter.asStateFlow()

    private val _selectedDetail = MutableStateFlow<JourneyDetail?>(null)
    val selectedDetail: StateFlow<JourneyDetail?> = _selectedDetail.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _offlineSaveProgress = MutableStateFlow<OfflineJourneySaveUiState?>(null)
    val offlineSaveProgress: StateFlow<OfflineJourneySaveUiState?> = _offlineSaveProgress.asStateFlow()

    val filteredJourneys: StateFlow<List<JourneyRecord>> = combine(
        container.journeyStoreRepository.journeyRecords,
        _dateFilter,
    ) { all, filter ->
        val cutoff = computeCutoffEpochMs(filter)
        if (cutoff == 0L) all else all.filter { it.startedAtEpochMs >= cutoff }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectDateFilter(filter: MemoryDateFilter) {
        _dateFilter.value = filter
    }

    fun openJourneyDetail(journeyId: Long) {
        viewModelScope.launch {
            _selectedDetail.value = container.journeyStoreRepository.getJourneyDetail(journeyId)
        }
    }

    fun closeJourneyDetail() {
        _selectedDetail.value = null
    }

    fun deleteJourney(journeyId: Long) {
        viewModelScope.launch {
            container.journeyStoreRepository.deleteJourney(journeyId)
            if (_selectedDetail.value?.record?.id == journeyId) {
                _selectedDetail.value = null
            }
            _statusMessage.value = "Journey memory deleted"
        }
    }

    fun replayJourneyTracks(detail: JourneyDetail) {
        val tracks = detail.tracks.map { it.toFallbackTrack() }.distinctBy { it.compositeKey }
        if (tracks.isEmpty()) {
            _statusMessage.value = "No tracks were recorded on this journey."
            return
        }
        container.playerController.playTrack(tracks.first(), tracks)
        _statusMessage.value = "Playing ${tracks.size} track${if (tracks.size == 1) "" else "s"} from ${detail.record.destinationName}"
    }

    fun replaySingleTrack(detail: JourneyDetail, startKey: String) {
        val tracks = detail.tracks.map { it.toFallbackTrack() }.distinctBy { it.compositeKey }
        val start = tracks.firstOrNull { it.compositeKey == startKey } ?: return
        container.playerController.playTrack(start, tracks)
    }

    fun savePastJourneyOffline(detail: JourneyDetail) {
        if (_offlineSaveProgress.value != null) {
            _statusMessage.value = "Already saving an offline journey…"
            return
        }
        _offlineSaveProgress.value = OfflineJourneySaveUiState(0, 0, "Preparing offline bundle…")
        viewModelScope.launch {
            container.offlineJourneyManager.savePastJourneyOffline(
                detail = detail,
                onProgress = { saved, total, text ->
                    _offlineSaveProgress.value = OfflineJourneySaveUiState(saved, total, text)
                },
            ).onSuccess { result ->
                _offlineSaveProgress.value = null
                _statusMessage.value = result.notice
            }.onFailure { err ->
                _offlineSaveProgress.value = null
                _statusMessage.value = "Offline save failed: ${err.message}"
            }
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    private fun computeCutoffEpochMs(filter: MemoryDateFilter): Long {
        if (filter == MemoryDateFilter.ALL) return 0L
        val cal = Calendar.getInstance()
        return when (filter) {
            MemoryDateFilter.LAST_7_DAYS -> System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
            MemoryDateFilter.LAST_30_DAYS -> System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
            MemoryDateFilter.THIS_YEAR -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.timeInMillis
            }
            MemoryDateFilter.ALL -> 0L
        }
    }
}
