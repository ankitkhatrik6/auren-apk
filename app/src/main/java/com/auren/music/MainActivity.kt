package com.auren.music

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.ui.components.CreatePlaylistDialog
import com.auren.music.ui.components.FloatingBottomChrome
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.PlaylistPickerDialog
import com.auren.music.ui.components.QuickAddSheet
import com.auren.music.ui.components.TopDestination
import com.auren.music.ui.components.TrackOptionsSheet
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.screens.AurenSplashOverlay
import com.auren.music.ui.screens.DetailScreen
import com.auren.music.ui.screens.HistoryMode
import com.auren.music.ui.screens.HistoryScreen
import com.auren.music.ui.screens.HomeScreen
import com.auren.music.ui.screens.LibraryScreen
import com.auren.music.ui.screens.OnboardingScreen
import com.auren.music.ui.screens.PlayerScreen
import com.auren.music.ui.screens.SearchScreen
import com.auren.music.ui.screens.SettingsScreen
import com.auren.music.ui.screens.journey.JourneyScreen
import com.auren.music.ui.theme.AdaptiveArtworkColors
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.AurenTheme
import com.auren.music.ui.viewmodel.AurenViewModelFactory
import com.auren.music.ui.viewmodel.DetailViewModel
import com.auren.music.ui.viewmodel.HomeViewModel
import com.auren.music.ui.viewmodel.JourneyViewModel
import com.auren.music.ui.viewmodel.LibraryTab
import com.auren.music.ui.viewmodel.LibraryViewModel
import com.auren.music.ui.viewmodel.MemoriesViewModel
import com.auren.music.ui.viewmodel.SearchViewModel
import com.auren.music.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AurenApplication).container
        setContent {
            AurenRoot(container)
        }
    }

    override fun onStop() {
        super.onStop()
        (application as? AurenApplication)?.container?.playerController?.flushPlaybackPosition()
    }
}

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data object Settings : OverlayRoute
    data object Journey : OverlayRoute
    data class Artist(val providerId: ProviderId, val id: String) : OverlayRoute
    data class Album(val providerId: ProviderId, val id: String) : OverlayRoute
    data class RemotePlaylist(val providerId: ProviderId, val id: String) : OverlayRoute
    data class LocalPlaylist(val id: Long) : OverlayRoute
}

@Composable
private fun AurenRoot(container: com.auren.music.di.AurenAppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val factory = remember(container) { AurenViewModelFactory(container) }

    val homeVm: HomeViewModel = viewModel(factory = factory)
    val searchVm: SearchViewModel = viewModel(factory = factory)
    val libraryVm: LibraryViewModel = viewModel(factory = factory)
    val detailVm: DetailViewModel = viewModel(factory = factory)
    val settingsVm: SettingsViewModel = viewModel(factory = factory)
    val journeyVm: JourneyViewModel = viewModel(factory = factory)
    val memoriesVm: MemoriesViewModel = viewModel(factory = factory)

    val settings by settingsVm.settings.collectAsStateWithLifecycle()
    val storageStats by settingsVm.storageStats.collectAsStateWithLifecycle()
    val playerState by container.playerController.state.collectAsStateWithLifecycle()
    val homeState by homeVm.uiState.collectAsStateWithLifecycle()
    val recentTracks by homeVm.recentTracks.collectAsStateWithLifecycle()
    val favoriteTracks by homeVm.favoriteTracks.collectAsStateWithLifecycle()
    val localTracks by homeVm.localTracks.collectAsStateWithLifecycle()
    val searchState by searchVm.uiState.collectAsStateWithLifecycle()
    val recentSearches by searchVm.recentSearches.collectAsStateWithLifecycle()
    val categoryCovers by searchVm.categoryCovers.collectAsStateWithLifecycle()
    val libraryTab by libraryVm.selectedTab.collectAsStateWithLifecycle()
    val playlists by libraryVm.playlists.collectAsStateWithLifecycle()
    val favorites by libraryVm.favorites.collectAsStateWithLifecycle()
    val favoriteKeys by libraryVm.favoriteKeys.collectAsStateWithLifecycle()
    val savedAlbums by libraryVm.savedAlbums.collectAsStateWithLifecycle()
    val savedArtists by libraryVm.savedArtists.collectAsStateWithLifecycle()
    val history by libraryVm.history.collectAsStateWithLifecycle()
    val historyTimeline by libraryVm.historyTimeline.collectAsStateWithLifecycle()
    val downloads by libraryVm.downloads.collectAsStateWithLifecycle()
    val downloadsMap by libraryVm.downloadsMap.collectAsStateWithLifecycle()
    val detailState by detailVm.uiState.collectAsStateWithLifecycle()
    val libMessage by libraryVm.statusMessage.collectAsStateWithLifecycle()
    val spotifyImportState by libraryVm.spotifyImportState.collectAsStateWithLifecycle()
    val settingsMessage by settingsVm.statusMessage.collectAsStateWithLifecycle()
    val journeyState by journeyVm.uiState.collectAsStateWithLifecycle()
    val journeyTrackingState by journeyVm.trackingState.collectAsStateWithLifecycle()
    val pinnedDestinations by journeyVm.pinnedDestinations.collectAsStateWithLifecycle()
    val recentDestinations by journeyVm.recentDestinations.collectAsStateWithLifecycle()
    val recentJourneys by journeyVm.recentJourneys.collectAsStateWithLifecycle()
    val offlineJourneys by journeyVm.offlineJourneys.collectAsStateWithLifecycle()
    val journeyOfflineProgress by journeyVm.offlineSaveProgress.collectAsStateWithLifecycle()
    val filteredMemories by memoriesVm.filteredJourneys.collectAsStateWithLifecycle()
    val memoryDateFilter by memoriesVm.dateFilter.collectAsStateWithLifecycle()
    val selectedJourneyDetail by memoriesVm.selectedDetail.collectAsStateWithLifecycle()
    val memoriesOfflineProgress by memoriesVm.offlineSaveProgress.collectAsStateWithLifecycle()
    val memoriesMessage by memoriesVm.statusMessage.collectAsStateWithLifecycle()

    // Launch gate: pure-black animated splash -> onboarding (new installs) or main shell (existing installs)
    var showSplash by remember { mutableStateOf(true) }
    var needsOnboarding by remember { mutableStateOf<Boolean?>(null) }
    var forceReplayOnboarding by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        needsOnboarding = settingsVm.resolveInitialOnboardingNeed()
    }

    // Keep hardware AudioFX equalizer synced with persisted settings from app launch
    LaunchedEffect(settings.equalizerEnabled, settings.equalizerPreset, settings.equalizerCustomBands) {
        com.auren.music.playback.EqualizerBridge.syncSnapshot(
            enabled = settings.equalizerEnabled,
            preset = settings.equalizerPreset,
            customBands = settings.equalizerCustomBands,
        )
    }

    // 6-role adaptive color target: live track palette -> last-played tint -> brushed silver fallback
    val adaptiveTarget = remember(
        playerState.paletteColors,
        settings.lastDominantArgb,
        settings.lastVibrantArgb,
        settings.lastMutedArgb,
    ) {
        val active = playerState.paletteColors
        when {
            active != null -> AdaptiveArtworkColors.fromModel(active)
            settings.lastDominantArgb != null && settings.lastVibrantArgb != null -> {
                AdaptiveArtworkColors.fromModel(
                    container.paletteExtractor.fromSavedArgb(
                        settings.lastDominantArgb,
                        settings.lastVibrantArgb,
                        settings.lastMutedArgb,
                    )
                )
            }
            else -> AdaptiveArtworkColors.SilverFallback
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedDest by remember { mutableStateOf(TopDestination.HOME) }
    var historyInitialMode by remember { mutableStateOf(HistoryMode.LISTENING) }
    var overlay by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var openPlayerInQueue by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showSpotifyImport by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var optionsTrack by remember { mutableStateOf<Track?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    // Permissions & SAF pickers
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* User can proceed regardless of notification choice */ }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.entries.any { it.value && it.key != Manifest.permission.POST_NOTIFICATIONS }
        if (granted) libraryVm.scanLocalAudio()
        else scope.launch { snackbarHostState.showSnackbar("Audio permission skipped. Use File/Folder picker anytime.") }
    }

    val importAudioFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { libraryVm.importLocalFile(it) } }

    val importFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let { libraryVm.importLocalFolder(it) } }

    val pickPlaylistCoverLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            detailVm.setLocalPlaylistCoverFromGallery(it) { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
    }

    val importPlaylistJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) libraryVm.importPlaylistJson(text)
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) settingsVm.importBackupJson(text)
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri != null && payload != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
                }.onSuccess {
                    snackbarHostState.showSnackbar("JSON file saved")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Export failed: ${err.message}")
                }
            }
        }
    }

    LaunchedEffect(libMessage) {
        libMessage?.let {
            snackbarHostState.showSnackbar(it)
            libraryVm.clearMessage()
        }
    }
    LaunchedEffect(settingsMessage) {
        settingsMessage?.let {
            snackbarHostState.showSnackbar(it)
            settingsVm.clearMessage()
        }
    }
    LaunchedEffect(memoriesMessage) {
        memoriesMessage?.let {
            snackbarHostState.showSnackbar(it)
            memoriesVm.clearMessage()
        }
    }
    LaunchedEffect(Unit) {
        val openJourneyExtra = (context as? ComponentActivity)?.intent?.getBooleanExtra(
            com.auren.music.journey.JourneyTrackingService.EXTRA_OPEN_JOURNEY,
            false,
        ) == true
        if (openJourneyExtra || journeyTrackingState.isActiveOrPaused) {
            if (openJourneyExtra) overlay = OverlayRoute.Journey
        } else {
            container.journeyStoreRepository.markStaleActiveAsInterrupted()
        }
    }

    val shareTrack: (Track) -> Unit = { tr ->
        val text = if (tr.providerId == ProviderId.INNERTUBE) {
            "${tr.title} — ${tr.artist}\nhttps://music.youtube.com/watch?v=${tr.externalId}"
        } else {
            "${tr.title} — ${tr.artist} (Local Audio)"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share track"))
    }

    val requestNotificationsOnly: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val triggerLocalScan: () -> Unit = {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
        audioPermLauncher.launch(perms)
    }

    val openArtistDetail: (ProviderId, String) -> Unit = { prov, id ->
        overlay = OverlayRoute.Artist(prov, id)
        detailVm.loadArtist(prov, id)
    }
    val openAlbumDetail: (ProviderId, String) -> Unit = { prov, id ->
        overlay = OverlayRoute.Album(prov, id)
        detailVm.loadAlbum(prov, id)
    }
    val openRemotePlaylistDetail: (ProviderId, String) -> Unit = { prov, id ->
        overlay = OverlayRoute.RemotePlaylist(prov, id)
        detailVm.loadRemotePlaylist(prov, id)
    }
    val openLocalPlaylistDetail: (Long) -> Unit = { id ->
        overlay = OverlayRoute.LocalPlaylist(id)
        detailVm.loadLocalPlaylist(id)
    }

    AurenTheme(
        adaptiveTarget = adaptiveTarget,
        dynamicColorsEnabled = settings.dynamicArtworkColors,
        amoledBlack = settings.amoledBlack,
        reducedMotionPref = settings.reducedMotion,
        crimsonIntensity = settings.crimsonIntensity,
    ) {
        val resolvedOnboarding = needsOnboarding
        val showOnboarding = forceReplayOnboarding || resolvedOnboarding == true

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            when {
                // Hold pure black beneath splash until DataStore onboarding flag resolves (zero flash).
                resolvedOnboarding == null && !forceReplayOnboarding -> Unit
                showOnboarding -> {
                    OnboardingScreen(
                        onComplete = {
                            val wasReplay = forceReplayOnboarding
                            forceReplayOnboarding = false
                            needsOnboarding = false
                            settingsVm.completeOnboarding()
                            if (!wasReplay) {
                                requestNotificationsOnly()
                            }
                        },
                    )
                }
                else -> {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                ) { _ ->
                    val mainBackdrop = rememberLiquidGlassBackdropState()
                    Box(modifier = Modifier.fillMaxSize()) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalLiquidGlassBackdrop provides null,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .liquidGlassBackdropSource(mainBackdrop),
                            ) {
                                when (val currentOverlay = overlay) {
                            OverlayRoute.Settings -> {
                                SettingsScreen(
                                    settings = settings,
                                    storageStats = storageStats,
                                    currentTrack = playerState.currentTrack,
                                    isPlaying = playerState.isPlaying,
                                    durationMs = playerState.durationMs,
                                    positionMsFlow = container.playerController.positionMs,
                                    innerTubeDiagnostic = settingsVm.innerTubeDiagnostic,
                                    downloadCount = downloads.size,
                                    onRefreshStorageStats = settingsVm::refreshStorageStats,
                                    onBack = { overlay = OverlayRoute.None },
                                    onSetAmoled = settingsVm::setAmoledBlack,
                                    onSetCrimsonIntensity = settingsVm::setCrimsonIntensity,
                                    onSetDynamicColors = settingsVm::setDynamicArtworkColors,
                                    onSetReducedMotion = settingsVm::setReducedMotion,
                                    onSetArtworkStyle = settingsVm::setPlayerArtworkStyle,
                                    onSetMiniPlayerStyle = settingsVm::setMiniPlayerStyle,
                                    onSetAudioQuality = settingsVm::setAudioQuality,
                                    onSetDownloadQuality = settingsVm::setDownloadQuality,
                                    onSetGapless = settingsVm::setGapless,
                                    onSetCrossfade = settingsVm::setCrossfade,
                                    onSetVolumeNormalization = settingsVm::setVolumeNormalization,
                                    onSetEqEnabled = settingsVm::setEqualizerEnabled,
                                    onSetEqPreset = settingsVm::setEqualizerPreset,
                                    onSetEqCustomBands = settingsVm::setEqualizerCustomBands,
                                    onSetLyricsPrimary = settingsVm::setLyricsPrimary,
                                    onSetAutoScrollLyrics = settingsVm::setAutoScrollLyrics,
                                    onSetShowTranslation = settingsVm::setShowTranslation,
                                    onSetWifiOnlyDownloads = settingsVm::setWifiOnlyDownloads,
                                    onSetDefaultLibrarySort = settingsVm::setDefaultLibrarySort,
                                    onScanLocalMedia = triggerLocalScan,
                                    onClearImageCache = settingsVm::clearImageCache,
                                    onClearHomeFeedCache = settingsVm::clearHomeFeedCache,
                                    onClearLyricsCache = settingsVm::clearLyricsCache,
                                    onClearPaletteCache = settingsVm::clearPaletteCache,
                                    onClearAllCaches = settingsVm::clearAllCaches,
                                    onClearHistory = settingsVm::clearListeningHistory,
                                    onExportBackup = {
                                        scope.launch {
                                            pendingExportJson = settingsVm.exportBackupJson()
                                            exportJsonLauncher.launch("auren_backup.json")
                                        }
                                    },
                                    onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                    onSetJourneyMemoriesEnabled = settingsVm::setJourneyMemoriesEnabled,
                                    onSetJourneyArrivalPromptEnabled = settingsVm::setJourneyArrivalPromptEnabled,
                                    onClearJourneyTrails = settingsVm::clearJourneyLocationTrails,
                                    onClearAllJourneys = settingsVm::clearAllJourneys,
                                )
                            }
                            OverlayRoute.Journey -> {
                                JourneyScreen(
                                    uiState = journeyState,
                                    trackingState = journeyTrackingState,
                                    pinnedDestinations = pinnedDestinations,
                                    recentDestinations = recentDestinations,
                                    recentJourneys = recentJourneys,
                                    playerState = playerState,
                                    positionMsFlow = container.playerController.positionMs,
                                    onBack = { overlay = OverlayRoute.None },
                                    onRefreshLocation = journeyVm::refreshPermissionAndLocation,
                                    onRecenter = journeyVm::requestRecenter,
                                    onSearchQueryChange = journeyVm::onSearchQueryChanged,
                                    onSubmitSearch = journeyVm::submitSearch,
                                    onClearSearch = journeyVm::clearSearch,
                                    onSelectDestination = journeyVm::selectDestination,
                                    onMapLongPress = journeyVm::selectMapPin,
                                    onSelectRoute = journeyVm::selectRoute,
                                    onRetryRoute = {
                                        journeyState.selectedDestination?.let { journeyVm.computeRouteTo(it) }
                                    },
                                    onClearDestination = journeyVm::clearSelectedDestination,
                                    onTogglePin = journeyVm::togglePinDestination,
                                    onOpenSoundtrackPreview = { journeyVm.openSoundtrackPreview(shuffle = false) },
                                    onDismissSoundtrackPreview = journeyVm::dismissSoundtrackPreview,
                                    onRemoveCandidate = journeyVm::removeSoundtrackCandidate,
                                    onShuffleSoundtrack = journeyVm::shuffleSoundtrackPreview,
                                    onStartJourney = { tracks, mode ->
                                        journeyVm.startJourney(context, tracks, mode)
                                    },
                                    onPauseOrResume = { journeyVm.pauseOrResumeJourney(context) },
                                    onEndJourney = { arrived -> journeyVm.endJourney(context, arrived) },
                                    onDismissArrivalKeepTracking = { journeyVm.dismissArrivalAndKeepTracking(context) },
                                    onDismissCompletionSummary = journeyVm::dismissCompletionSummary,
                                    onTogglePlayPause = container.playerController::togglePlayPause,
                                    onPreviousTrack = container.playerController::previous,
                                    onNextTrack = container.playerController::next,
                                    onOpenFullPlayer = {
                                        openPlayerInQueue = false
                                        showFullPlayer = true
                                    },
                                    onOpenQueue = {
                                        openPlayerInQueue = true
                                        showFullPlayer = true
                                    },
                                    onOpenMemories = {
                                        overlay = OverlayRoute.None
                                        historyInitialMode = HistoryMode.MEMORIES
                                        selectedDest = TopDestination.HISTORY
                                    },
                                    offlineJourneys = offlineJourneys,
                                    offlineSaveProgress = journeyOfflineProgress,
                                    onSaveRouteOffline = journeyVm::saveSelectedRouteOffline,
                                    onSavePreviewOffline = journeyVm::savePreviewOffline,
                                    onOpenOfflineJourney = journeyVm::openOfflineJourney,
                                    onDeleteOfflineJourney = journeyVm::deleteOfflineJourney,
                                )
                            }
                            is OverlayRoute.Artist, is OverlayRoute.Album, is OverlayRoute.RemotePlaylist, is OverlayRoute.LocalPlaylist -> {
                                DetailScreen(
                                    uiState = detailState,
                                    currentTrackKey = playerState.currentTrack?.compositeKey,
                                    onBack = { overlay = OverlayRoute.None },
                                    onRetry = {
                                        when (currentOverlay) {
                                            is OverlayRoute.Artist -> detailVm.loadArtist(currentOverlay.providerId, currentOverlay.id)
                                            is OverlayRoute.Album -> detailVm.loadAlbum(currentOverlay.providerId, currentOverlay.id)
                                            is OverlayRoute.RemotePlaylist -> detailVm.loadRemotePlaylist(currentOverlay.providerId, currentOverlay.id)
                                            is OverlayRoute.LocalPlaylist -> detailVm.loadLocalPlaylist(currentOverlay.id)
                                            else -> Unit
                                        }
                                    },
                                    onPlayTrack = { t, ctx -> container.playerController.playTrack(t, ctx) },
                                    onShufflePlay = { list ->
                                        if (list.isNotEmpty()) {
                                            val shuffled = list.shuffled()
                                            container.playerController.playTrack(shuffled.first(), shuffled)
                                        }
                                    },
                                    onTrackMore = { optionsTrack = it },
                                    onOpenAlbum = { openAlbumDetail(it.providerId, it.id) },
                                    onOpenArtist = { openArtistDetail(it.providerId, it.id) },
                                    onToggleSaveArtist = detailVm::toggleSaveArtist,
                                    onToggleSaveAlbum = detailVm::toggleSaveAlbum,
                                    onMoveLocalTrack = detailVm::moveTrackInLocalPlaylist,
                                    onRemoveLocalTrack = detailVm::removeTrackFromLocalPlaylist,
                                    onRenameLocalPlaylist = detailVm::renameLocalPlaylist,
                                    onDeleteLocalPlaylist = { libraryVm.deletePlaylist(it) },
                                    onExportLocalPlaylist = {
                                        scope.launch {
                                            detailVm.exportCurrentLocalPlaylist()?.let { json ->
                                                pendingExportJson = json
                                                exportJsonLauncher.launch("auren_playlist.json")
                                            }
                                        }
                                    },
                                    onPickPlaylistGalleryCover = {
                                        pickPlaylistCoverLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onGeneratePlaylistCollage = {
                                        detailVm.generateLocalPlaylistCollage { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                                    onResetPlaylistCover = {
                                        detailVm.resetLocalPlaylistCover { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                                    onApplyLocalCoverUri = { uri ->
                                        detailVm.setLocalPlaylistCoverFromGallery(uri) { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                                    onAddSuggestedTrack = { track ->
                                        detailVm.addSuggestedTrackToLocalPlaylist(track)
                                        scope.launch { snackbarHostState.showSnackbar("Added '${track.title}'") }
                                    },
                                    onRefreshSuggestions = detailVm::refreshPlaylistSuggestions,
                                    downloadsMap = downloadsMap,
                                    onDownloadTracks = libraryVm::downloadTracks,
                                    onRemoveDownloads = libraryVm::removeDownloads,
                                )
                            }
                            OverlayRoute.None -> {
                                BackHandler(
                                    enabled = !showFullPlayer && selectedDest != TopDestination.HOME,
                                ) {
                                    selectedDest = TopDestination.HOME
                                }
                                AnimatedContent(
                                    targetState = selectedDest,
                                    transitionSpec = {
                                        fadeIn(tween(AurenMotion.NavTransitionMs)) togetherWith
                                            fadeOut(tween(AurenMotion.ButtonPressMs))
                                    },
                                    label = "primary_tab_switch",
                                ) { tab ->
                                    when (tab) {
                                        TopDestination.HOME -> HomeScreen(
                                            state = homeState,
                                            recentTracks = recentTracks,
                                            favoriteTracks = favoriteTracks,
                                            currentTrackKey = playerState.currentTrack?.compositeKey,
                                            isPlaying = playerState.isPlaying,
                                            isJourneyActive = journeyTrackingState.isActiveOrPaused,
                                            onRefresh = { homeVm.loadHome(forceRefresh = true) },
                                            onQuickAddClick = { showQuickAdd = true },
                                            onSettingsClick = { overlay = OverlayRoute.Settings },
                                            onJourneyClick = { overlay = OverlayRoute.Journey },
                                            onPlayTrack = { t, ctx -> container.playerController.playTrack(t, ctx) },
                                            onTrackMore = { optionsTrack = it },
                                            onOpenAlbum = { openAlbumDetail(it.providerId, it.id) },
                                            onOpenArtist = { openArtistDetail(it.providerId, it.id) },
                                            onOpenPlaylist = {
                                                if (it.isLocalUserPlaylist) it.id.toLongOrNull()?.let(openLocalPlaylistDetail)
                                                else openRemotePlaylistDetail(it.providerId, it.id)
                                            },
                                        )
                                        TopDestination.SEARCH -> SearchScreen(
                                            state = searchState,
                                            recentSearches = recentSearches,
                                            categoryCovers = categoryCovers,
                                            currentTrackKey = playerState.currentTrack?.compositeKey,
                                            onQueryChange = searchVm::onQueryChanged,
                                            onSubmit = searchVm::submitSearch,
                                            onSelectFilter = searchVm::selectFilter,
                                            onOpenCategory = searchVm::openCategory,
                                            onRequestCategoryCovers = searchVm::ensureCategoryCovers,
                                            onClearSearch = searchVm::clearSearch,
                                            onClearSearchHistory = searchVm::clearRecent,
                                            onLoadMore = searchVm::loadMore,
                                            onPlayTrack = { t, ctx -> container.playerController.playTrack(t, ctx) },
                                            onTrackMore = { optionsTrack = it },
                                            onOpenArtist = { openArtistDetail(it.providerId, it.id) },
                                            onOpenAlbum = { openAlbumDetail(it.providerId, it.id) },
                                            onOpenPlaylist = { openRemotePlaylistDetail(it.providerId, it.id) },
                                        )
                                        TopDestination.LIBRARY -> LibraryScreen(
                                            selectedTab = libraryTab,
                                            playlists = playlists,
                                            favorites = favorites,
                                            localTracks = localTracks,
                                            savedAlbums = savedAlbums,
                                            savedArtists = savedArtists,
                                            history = history,
                                            downloads = downloads,
                                            currentTrackKey = playerState.currentTrack?.compositeKey,
                                            defaultSort = settings.defaultLibrarySort,
                                            onSelectTab = libraryVm::selectTab,
                                            onQuickAdd = { showQuickAdd = true },
                                            onOpenLocalPlaylist = openLocalPlaylistDetail,
                                            onPlayTrack = { t, ctx -> container.playerController.playTrack(t, ctx) },
                                            onTrackMore = { optionsTrack = it },
                                            onOpenAlbum = { openAlbumDetail(it.providerId, it.id) },
                                            onOpenArtist = { openArtistDetail(it.providerId, it.id) },
                                            onScanLocal = triggerLocalScan,
                                            onImportFile = { importAudioFileLauncher.launch(arrayOf("audio/*")) },
                                            onPauseDownload = libraryVm::pauseDownload,
                                            onResumeDownload = libraryVm::resumeDownload,
                                            onRetryDownload = libraryVm::retryDownload,
                                            onDeleteDownload = libraryVm::deleteDownload,
                                            onPlayDownload = { dl ->
                                                if (dl.localFilePath == null) return@LibraryScreen
                                                val completedTracks = downloads
                                                    .filter { it.state == com.auren.music.domain.model.DownloadState.COMPLETED && it.localFilePath != null }
                                                    .map { it.toTrack() }
                                                val target = dl.toTrack()
                                                container.playerController.playTrack(target, completedTracks.ifEmpty { listOf(target) })
                                            },
                                            onRetryWaitingDownloads = libraryVm::retryWaitingDownloads,
                                            onImportSpotify = {
                                                libraryVm.resetSpotifyImport()
                                                showSpotifyImport = true
                                            },
                                        )
                                        TopDestination.HISTORY -> HistoryScreen(
                                            entries = historyTimeline,
                                            currentTrackKey = playerState.currentTrack?.compositeKey,
                                            onPlayTrack = { t, ctx -> container.playerController.playTrack(t, ctx) },
                                            onTrackMore = { optionsTrack = it },
                                            onRemoveEntry = libraryVm::deleteHistoryEntry,
                                            onClearAll = libraryVm::clearHistory,
                                            initialMode = historyInitialMode,
                                            journeys = filteredMemories,
                                            selectedMemoryFilter = memoryDateFilter,
                                            selectedJourneyDetail = selectedJourneyDetail,
                                            onSelectMemoryFilter = memoriesVm::selectDateFilter,
                                            onOpenJourneyDetail = memoriesVm::openJourneyDetail,
                                            onCloseJourneyDetail = memoriesVm::closeJourneyDetail,
                                            onReplayJourneyAll = memoriesVm::replayJourneyTracks,
                                            onReplayJourneyTrack = memoriesVm::replaySingleTrack,
                                            onDeleteJourney = memoriesVm::deleteJourney,
                                            offlineSaveProgress = memoriesOfflineProgress,
                                            onSaveJourneyOffline = memoriesVm::savePastJourneyOffline,
                                        )
                                    }
                                }
                                }
                            }
                            } // end liquidGlassBackdropSource
                        } // end CompositionLocalProvider(null)

                        // Persistent Liquid Glass Floating Mini-Player + 4-Tab Dock
                        if (overlay != OverlayRoute.Settings && overlay != OverlayRoute.Journey && !showFullPlayer) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalLiquidGlassBackdrop provides mainBackdrop,
                            ) {
                                FloatingBottomChrome(
                                    selectedDestination = selectedDest,
                                    playerState = playerState,
                                    positionMsFlow = container.playerController.positionMs,
                                    miniPlayerStyle = settings.miniPlayerStyle,
                                    isFavorite = playerState.currentTrack?.compositeKey in favoriteKeys,
                                    onSelectDestination = { dest ->
                                        overlay = OverlayRoute.None
                                        selectedDest = dest
                                    },
                                    onOpenPlayer = {
                                        openPlayerInQueue = false
                                        showFullPlayer = true
                                    },
                                    onOpenQueue = {
                                        openPlayerInQueue = true
                                        showFullPlayer = true
                                    },
                                    onTogglePlayPause = container.playerController::togglePlayPause,
                                    onPrevious = container.playerController::previous,
                                    onNext = container.playerController::next,
                                    onToggleFavorite = {
                                        playerState.currentTrack?.let(libraryVm::toggleFavorite)
                                    },
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            }
                        }

                        // Smooth shared-scale Full-Screen Cinematic Player transition
                        AnimatedVisibility(
                            visible = showFullPlayer && playerState.currentTrack != null,
                            enter = slideInVertically(tween(AurenMotion.PlayerTransitionMs)) { it / 2 } +
                                scaleIn(tween(AurenMotion.PlayerTransitionMs), initialScale = 0.94f) +
                                fadeIn(tween(AurenMotion.NavTransitionMs)),
                            exit = slideOutVertically(tween(AurenMotion.PlayerTransitionMs)) { it / 2 } +
                                scaleOut(tween(AurenMotion.PlayerTransitionMs), targetScale = 0.96f) +
                                fadeOut(tween(AurenMotion.NavTransitionMs)),
                        ) {
                            val curTrack = playerState.currentTrack
                            if (curTrack != null) {
                                PlayerScreen(
                                    state = playerState,
                                    positionMsFlow = container.playerController.positionMs,
                                    isFavorite = curTrack.compositeKey in favoriteKeys,
                                    dynamicColorsEnabled = settings.dynamicArtworkColors,
                                    autoScrollLyrics = settings.autoScrollLyrics,
                                    equalizerEnabled = settings.equalizerEnabled,
                                    equalizerPreset = settings.equalizerPreset,
                                    equalizerCustomBands = settings.equalizerCustomBands,
                                    artworkStyle = settings.playerArtworkStyle,
                                    startInQueue = openPlayerInQueue,
                                    onSetEqualizerEnabled = settingsVm::setEqualizerEnabled,
                                    onSetEqualizerPreset = settingsVm::setEqualizerPreset,
                                    onSetEqualizerCustomBands = settingsVm::setEqualizerCustomBands,
                                    onSetArtworkStyle = settingsVm::setPlayerArtworkStyle,
                                    onDismiss = {
                                        showFullPlayer = false
                                        openPlayerInQueue = false
                                    },
                                    onTogglePlayPause = container.playerController::togglePlayPause,
                                    onNext = container.playerController::next,
                                    onPrevious = container.playerController::previous,
                                    onSeek = container.playerController::seekTo,
                                    onToggleShuffle = container.playerController::toggleShuffle,
                                    onCycleRepeat = container.playerController::cycleRepeatMode,
                                    onToggleFavorite = { libraryVm.toggleFavorite(curTrack) },
                                    onDownloadTrack = libraryVm::downloadTrack,
                                    downloadState = downloadsMap[curTrack.compositeKey]?.state,
                                    onRemoveDownload = { libraryVm.deleteDownload(it.compositeKey) },
                                    onOpenOptions = { optionsTrack = it },
                                    onRefreshLyrics = { container.playerController.refreshLyrics(force = true) },
                                    onRetryStream = container.playerController::retryCurrentTrack,
                                    onJumpQueue = container.playerController::playQueueItemAt,
                                    onMoveQueueItem = container.playerController::moveQueueItem,
                                    onRemoveQueueItem = container.playerController::removeQueueItem,
                                    onClearQueue = container.playerController::clearQueue,
                                    onSaveQueueAsPlaylist = { showSaveQueueDialog = true },
                                    onOpenArtist = { tr ->
                                        val artId = tr.artistId ?: if (tr.providerId == ProviderId.LOCAL) {
                                            "local_artist_${tr.artist.hashCode()}"
                                        } else null
                                        if (artId != null) {
                                            showFullPlayer = false
                                            openArtistDetail(tr.providerId, artId)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                // Modals & sheets
                if (showQuickAdd) {
                    QuickAddSheet(
                        onDismiss = { showQuickAdd = false },
                        onCreatePlaylist = { showCreatePlaylist = true },
                        onScanLocal = triggerLocalScan,
                        onImportFile = { importAudioFileLauncher.launch(arrayOf("audio/*")) },
                        onImportFolder = { importFolderLauncher.launch(null) },
                        onImportPlaylistJson = { importPlaylistJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                }

                if (showSpotifyImport) {
                    com.auren.music.ui.components.SpotifyImportSheet(
                        state = spotifyImportState,
                        onStartImport = libraryVm::startSpotifyImport,
                        onCancel = {
                            libraryVm.cancelSpotifyImport()
                            showSpotifyImport = false
                        },
                        onRetry = libraryVm::resetSpotifyImport,
                        onDismiss = {
                            libraryVm.cancelSpotifyImport()
                            showSpotifyImport = false
                        },
                        onCompletedOpenPlaylist = { playlistId ->
                            showSpotifyImport = false
                            libraryVm.resetSpotifyImport()
                            selectedDest = TopDestination.LIBRARY
                            libraryVm.selectTab(LibraryTab.PLAYLISTS)
                            openLocalPlaylistDetail(playlistId)
                        },
                    )
                }

                if (showCreatePlaylist) {
                    CreatePlaylistDialog(
                        canAutoCollage = false,
                        onDismiss = { showCreatePlaylist = false },
                        onConfirm = { name ->
                            showCreatePlaylist = false
                            libraryVm.createPlaylist(
                                name = name,
                                onCreated = { newId -> openLocalPlaylistDetail(newId) },
                            )
                        },
                        onConfirmWithCover = { name, choice, uri ->
                            showCreatePlaylist = false
                            libraryVm.createPlaylist(
                                name = name,
                                coverUri = if (choice == com.auren.music.ui.components.PlaylistCoverChoice.CUSTOM_PHOTO) uri else null,
                                onCreated = { newId -> openLocalPlaylistDetail(newId) },
                            )
                        },
                    )
                }

                if (showSaveQueueDialog) {
                    val queueTracks = playerState.queue.map { it.track }
                    val queueArtUrls = queueTracks.mapNotNull { it.artworkUrl }.distinct()
                    CreatePlaylistDialog(
                        title = "Save queue as playlist",
                        initialName = "AUREN Queue",
                        canAutoCollage = queueArtUrls.isNotEmpty(),
                        onDismiss = { showSaveQueueDialog = false },
                        onConfirm = { name ->
                            showSaveQueueDialog = false
                            libraryVm.saveQueueAsPlaylist(name, queueTracks)
                        },
                        onConfirmWithCover = { name, choice, uri ->
                            showSaveQueueDialog = false
                            libraryVm.saveQueueAsPlaylist(
                                name = name,
                                tracks = queueTracks,
                                coverUri = if (choice == com.auren.music.ui.components.PlaylistCoverChoice.CUSTOM_PHOTO) uri else null,
                                autoGenerateCover = choice == com.auren.music.ui.components.PlaylistCoverChoice.AUTO_COLLAGE ||
                                    choice == com.auren.music.ui.components.PlaylistCoverChoice.KEEP,
                            )
                        },
                    )
                }

                optionsTrack?.let { tr ->
                    TrackOptionsSheet(
                        track = tr,
                        isFavorite = tr.compositeKey in favoriteKeys,
                        onDismiss = { optionsTrack = null },
                        onPlayNext = { container.playerController.playNext(tr) },
                        onAddToQueue = { container.playerController.addToQueue(tr) },
                        onToggleFavorite = { libraryVm.toggleFavorite(tr) },
                        onAddToPlaylist = { addToPlaylistTrack = tr },
                        onGoToArtist = tr.artistId?.let { id -> { openArtistDetail(tr.providerId, id) } },
                        onGoToAlbum = tr.albumId?.let { id -> { openAlbumDetail(tr.providerId, id) } },
                        onShare = { shareTrack(tr) },
                        onDownload = { libraryVm.downloadTrack(tr) },
                        downloadItem = downloadsMap[tr.compositeKey],
                        onRemoveDownload = { libraryVm.deleteDownload(tr.compositeKey) },
                    )
                }

                addToPlaylistTrack?.let { tr ->
                    PlaylistPickerDialog(
                        playlists = playlists,
                        onDismiss = { addToPlaylistTrack = null },
                        onPick = { plId ->
                            libraryVm.addTrackToPlaylist(plId, tr)
                            addToPlaylistTrack = null
                        },
                        onCreateNew = { showCreatePlaylist = true },
                    )
                }
                }
            }

            // Brief pure-black animated splash overlay on launch
            if (showSplash) {
                AurenSplashOverlay(
                    onFinished = { showSplash = false },
                )
            }
        }
    }
}
