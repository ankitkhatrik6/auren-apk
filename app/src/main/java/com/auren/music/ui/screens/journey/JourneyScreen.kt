package com.auren.music.ui.screens.journey

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.R
import com.auren.music.domain.model.DestinationPlace
import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyRecord
import com.auren.music.domain.model.JourneyStatus
import com.auren.music.domain.model.OfflineJourney
import com.auren.music.domain.model.OfflineJourneyStatus
import com.auren.music.domain.model.SoundtrackMode
import com.auren.music.domain.model.SoundtrackPreview
import com.auren.music.journey.ActiveJourneySnapshot
import com.auren.music.playback.PlayerUiState
import androidx.compose.runtime.CompositionLocalProvider
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.GlassView
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.OsmDarkMapView
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.viewmodel.JourneyExploreUiState
import com.auren.music.ui.viewmodel.OfflineJourneySaveUiState
import com.auren.music.ui.viewmodel.SettingsStorageStats
import kotlinx.coroutines.flow.StateFlow

val JourneyObsidianBg = Color(0xFF09090B)
val JourneySecondaryBg = Color(0xFF111114)
val JourneySurface = Color(0xFF18181C)
val JourneyCrimson = Color(0xFFA52A42)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyScreen(
    uiState: JourneyExploreUiState,
    trackingState: ActiveJourneySnapshot,
    pinnedDestinations: List<DestinationPlace>,
    recentDestinations: List<DestinationPlace>,
    recentJourneys: List<JourneyRecord>,
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    onBack: () -> Unit,
    onRefreshLocation: () -> Unit,
    onRecenter: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectDestination: (DestinationPlace) -> Unit,
    onMapLongPress: (Double, Double) -> Unit,
    onSelectRoute: (Int) -> Unit,
    onRetryRoute: () -> Unit,
    onClearDestination: () -> Unit,
    onTogglePin: (DestinationPlace) -> Unit,
    onOpenSoundtrackPreview: () -> Unit,
    onDismissSoundtrackPreview: () -> Unit,
    onRemoveCandidate: (String) -> Unit,
    onShuffleSoundtrack: () -> Unit,
    onStartJourney: (List<com.auren.music.domain.model.Track>?, SoundtrackMode) -> Unit,
    onPauseOrResume: () -> Unit,
    onEndJourney: (arrived: Boolean) -> Unit,
    onDismissArrivalKeepTracking: () -> Unit,
    onDismissCompletionSummary: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMemories: () -> Unit,
    offlineJourneys: List<OfflineJourney> = emptyList(),
    offlineSaveProgress: OfflineJourneySaveUiState? = null,
    onSaveRouteOffline: () -> Unit = {},
    onSavePreviewOffline: () -> Unit = {},
    onOpenOfflineJourney: (OfflineJourney) -> Unit = {},
    onDeleteOfflineJourney: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var zoomDeltaToken by remember { mutableStateOf(0 to 0.0) }
    var zoomSeq by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        onRefreshLocation()
    }

    LaunchedEffect(Unit) {
        onRefreshLocation()
    }

    // If an active or paused journey is live, show the distraction-free Active Journey screen
    if (trackingState.isActiveOrPaused) {
        ActiveJourneyScreen(
            trackingState = trackingState,
            playerState = playerState,
            positionMsFlow = positionMsFlow,
            onMinimizeToHome = onBack,
            onPauseOrResume = onPauseOrResume,
            onEndJourney = { onEndJourney(false) },
            onConfirmArrived = { onEndJourney(true) },
            onDismissArrivalKeepTracking = onDismissArrivalKeepTracking,
            onTogglePlayPause = onTogglePlayPause,
            onPreviousTrack = onPreviousTrack,
            onNextTrack = onNextTrack,
            onOpenFullPlayer = onOpenFullPlayer,
            onOpenQueue = onOpenQueue,
            modifier = modifier,
        )
        return
    }

    BackHandler {
        when {
            uiState.soundtrackSheetVisible -> onDismissSoundtrackPreview()
            uiState.selectedDestination != null -> onClearDestination()
            uiState.searchQuery.isNotEmpty() -> onClearSearch()
            else -> onBack()
        }
    }

    val journeyBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(JourneyObsidianBg),
    ) {
        // Isolated live map backdrop source (strictly non-recursive sibling for Liquid Glass overlays)
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(journeyBackdrop),
            ) {
                // Full-bleed interactive dark OpenStreetMap
                OsmDarkMapView(
                    currentLocation = uiState.currentLocation,
                    destination = uiState.selectedDestination?.let { GeoPointData(it.lat, it.lon) },
                    destinationTitle = uiState.selectedDestination?.name,
                    routes = uiState.routes,
                    selectedRouteIndex = uiState.selectedRouteIndex,
                    recenterToken = uiState.mapRecenterToken,
                    zoomDeltaToken = zoomDeltaToken,
                    interactive = true,
                    onMapLongPress = onMapLongPress,
                    onRouteTapped = onSelectRoute,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Subtle obsidian top vignette for crisp search legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            JourneyObsidianBg.copy(alpha = 0.88f),
                            JourneyObsidianBg.copy(alpha = 0.38f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        // Floating Liquid Glass search bar, dropdown, notices & map controls sampling live map pixels
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides journeyBackdrop) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassView(
                        shape = CircleShape,
                        glassEffectStyle = GlassEffectStyle.CLEAR,
                        isInteractive = true,
                        tintAlpha = 0.04f,
                        baseAlpha = 0.20f,
                        elevated = true,
                        borderAlpha = 0.12f,
                        darkScrimAlpha = 0.42f,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("journey_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = AurenTextPrimary,
                            )
                        }
                    }

                    // Destination search input — matches SearchScreen's Liquid Glass capsule
                    LiquidGlassSurface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(26.dp),
                        style = GlassEffectStyle.REGULAR,
                        isInteractive = true,
                        tintAlpha = 0.06f,
                        baseAlpha = 0.28f,
                        elevated = true,
                        borderAlpha = 0.14f,
                        darkScrimAlpha = 0.36f,
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 15.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = JourneyCrimson,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (uiState.searchQuery.isEmpty()) {
                                    Text(
                                        text = "Where to? Search destination",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AurenTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = AurenTextPrimary),
                                    cursorBrush = SolidColor(JourneyCrimson),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp)
                                        .testTag("journey_search_input"),
                                )
                            }
                            when {
                                uiState.isSearching -> {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = JourneyCrimson,
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp)
                                            .size(18.dp),
                                    )
                                }
                                uiState.searchQuery.isNotEmpty() -> {
                                    IconButton(
                                        onClick = onClearSearch,
                                        modifier = Modifier.testTag("journey_clear_search"),
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Clear search",
                                            tint = AurenTextSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live search results dropdown — smoked frosted Liquid Glass
                if (uiState.searchResults.isNotEmpty() || uiState.searchError != null) {
                    LiquidGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        style = GlassEffectStyle.REGULAR,
                        isInteractive = false,
                        tintAlpha = 0.06f,
                        baseAlpha = 0.30f,
                        elevated = true,
                        borderAlpha = 0.14f,
                        darkScrimAlpha = 0.48f,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (uiState.searchError != null && uiState.searchResults.isEmpty()) {
                                Text(
                                    text = uiState.searchError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AurenTextSecondary,
                                    modifier = Modifier.padding(16.dp),
                                )
                            } else {
                                uiState.searchResults.take(6).forEachIndexed { idx, place ->
                                    if (idx > 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp)
                                                .height(0.6.dp)
                                                .background(Color.White.copy(alpha = 0.10f)),
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .clickable { onSelectDestination(place) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .testTag("journey_search_result_$idx"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(JourneyCrimson.copy(alpha = 0.22f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Filled.Place, null, tint = JourneyCrimson, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = place.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = AurenTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = place.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AurenTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Permission or GPS prompt pill — tinted Liquid Glass
                if (!uiState.hasLocationPermission) {
                    LiquidGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        style = GlassEffectStyle.REGULAR,
                        tintColor = JourneyCrimson,
                        tintAlpha = 0.14f,
                        baseAlpha = 0.26f,
                        elevated = true,
                        borderAlpha = 0.18f,
                        darkScrimAlpha = 0.44f,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.LocationOff, null, tint = JourneyCrimson, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Allow location to center the map and track routes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AurenTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val perms = buildList {
                                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }.toTypedArray()
                                    permissionLauncher.launch(perms)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("journey_enable_location_btn"),
                            ) {
                                Text("Allow", color = JourneyCrimson, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else if (!uiState.isLocationEnabled) {
                    LiquidGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        style = GlassEffectStyle.REGULAR,
                        tintColor = Color(0xFFD9A664),
                        tintAlpha = 0.12f,
                        baseAlpha = 0.26f,
                        elevated = true,
                        borderAlpha = 0.18f,
                        darkScrimAlpha = 0.44f,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.LocationOff, null, tint = Color(0xFFD9A664), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Device GPS is turned off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AurenTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Enable", color = Color(0xFFD9A664), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Right-edge Liquid Glass zoom & recenter controls
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp, bottom = 60.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassView(
                    shape = CircleShape,
                    glassEffectStyle = GlassEffectStyle.CLEAR,
                    isInteractive = true,
                    tintAlpha = 0.04f,
                    baseAlpha = 0.20f,
                    elevated = true,
                    borderAlpha = 0.12f,
                    darkScrimAlpha = 0.42f,
                ) {
                    IconButton(
                        onClick = {
                            zoomSeq++
                            zoomDeltaToken = zoomSeq to 1.0
                        },
                        modifier = Modifier.testTag("journey_zoom_in"),
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = stringResource(R.string.cd_zoom_in),
                            tint = AurenTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                GlassView(
                    shape = CircleShape,
                    glassEffectStyle = GlassEffectStyle.CLEAR,
                    isInteractive = true,
                    tintAlpha = 0.04f,
                    baseAlpha = 0.20f,
                    elevated = true,
                    borderAlpha = 0.12f,
                    darkScrimAlpha = 0.42f,
                ) {
                    IconButton(
                        onClick = {
                            zoomSeq++
                            zoomDeltaToken = zoomSeq to -1.0
                        },
                        modifier = Modifier.testTag("journey_zoom_out"),
                    ) {
                        Icon(
                            Icons.Filled.Remove,
                            contentDescription = stringResource(R.string.cd_zoom_out),
                            tint = AurenTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                GlassView(
                    shape = CircleShape,
                    glassEffectStyle = GlassEffectStyle.CLEAR,
                    isInteractive = true,
                    tintAlpha = 0.04f,
                    baseAlpha = 0.20f,
                    elevated = true,
                    borderAlpha = 0.12f,
                    darkScrimAlpha = 0.42f,
                ) {
                    IconButton(
                        onClick = onRecenter,
                        modifier = Modifier.testTag("journey_recenter"),
                    ) {
                        Icon(
                            Icons.Filled.MyLocation,
                            contentDescription = stringResource(R.string.cd_recenter_map),
                            tint = JourneyCrimson,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Bottom dock panel: Route Planning OR Saved/Recent Destinations & Journeys
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(JourneyObsidianBg.copy(alpha = 0.95f))
                .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Subtle handle bar
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .align(Alignment.CenterHorizontally),
            )

            val dest = uiState.selectedDestination
            if (dest != null) {
                RoutePreviewPanel(
                    destination = dest,
                    uiState = uiState,
                    offlineSaveProgress = offlineSaveProgress,
                    onTogglePin = { onTogglePin(dest) },
                    onSelectRoute = onSelectRoute,
                    onRetryRoute = onRetryRoute,
                    onClear = onClearDestination,
                    onPreviewSoundtrack = onOpenSoundtrackPreview,
                    onSaveOffline = onSaveRouteOffline,
                    onStartWithCurrentQueue = {
                        onStartJourney(null, SoundtrackMode.CURRENT_QUEUE)
                    },
                )
            } else {
                ExploreDestinationsPanel(
                    pinned = pinnedDestinations,
                    recent = recentDestinations,
                    recentJourneys = recentJourneys,
                    offlineJourneys = offlineJourneys,
                    statusNotice = uiState.statusNotice,
                    onSelectDestination = onSelectDestination,
                    onOpenMemories = onOpenMemories,
                    onOpenOfflineJourney = onOpenOfflineJourney,
                    onDeleteOfflineJourney = onDeleteOfflineJourney,
                )
            }
        }
    }

    // Smart Journey Soundtrack Preview Modal Bottom Sheet
    if (uiState.soundtrackSheetVisible) {
        ModalBottomSheet(
            onDismissRequest = onDismissSoundtrackPreview,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = JourneySecondaryBg,
            contentColor = AurenTextPrimary,
        ) {
            SoundtrackPreviewSheetContent(
                isLoading = uiState.isLoadingSoundtrack,
                preview = uiState.soundtrackPreview,
                destinationName = uiState.selectedDestination?.name ?: "Destination",
                offlineSaveProgress = offlineSaveProgress,
                onShuffle = onShuffleSoundtrack,
                onRemoveTrack = onRemoveCandidate,
                onSaveOffline = onSavePreviewOffline,
                onStartWithMix = {
                    val tracks = uiState.soundtrackPreview?.candidates?.map { it.track }.orEmpty()
                    onStartJourney(tracks, uiState.soundtrackMode)
                },
                onKeepCurrentQueue = {
                    onStartJourney(null, SoundtrackMode.CURRENT_QUEUE)
                },
            )
        }
    }

    // Completion Summary Dialog (playback continues uninterrupted!)
    if (uiState.showCompletionSummary && uiState.lastCompletedSummary != null) {
        val summary = uiState.lastCompletedSummary
        AlertDialog(
            onDismissRequest = onDismissCompletionSummary,
            containerColor = JourneySurface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (summary.status == JourneyStatus.COMPLETED) "Journey complete" else "Journey saved",
                    style = AurenEditorialType.serifSection,
                    color = AurenTextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "To ${summary.destinationName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = AurenTextPrimary,
                    )
                    Text(
                        text = buildString {
                            append(JourneyGeoMath.formatDistance(summary.actualDistanceMeters.takeIf { it > 10.0 } ?: summary.plannedDistanceMeters))
                            append(" · ")
                            append(JourneyGeoMath.formatDurationSeconds(summary.displayDurationSeconds.toDouble()))
                            append(" · ")
                            append("${summary.trackCount} track${if (summary.trackCount == 1) "" else "s"}")
                        },
                        style = AurenEditorialType.tabularMeta,
                        color = AurenTextSecondary,
                    )
                    Text(
                        text = "Your music continues playing uninterrupted. You can revisit this route anytime inside History → Journey Memories.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AurenTextSecondary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissCompletionSummary()
                        onOpenMemories()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("View Memory")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissCompletionSummary,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Done", color = AurenTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun RoutePreviewPanel(
    destination: DestinationPlace,
    uiState: JourneyExploreUiState,
    offlineSaveProgress: OfflineJourneySaveUiState?,
    onTogglePin: () -> Unit,
    onSelectRoute: (Int) -> Unit,
    onRetryRoute: () -> Unit,
    onClear: () -> Unit,
    onPreviewSoundtrack: () -> Unit,
    onSaveOffline: () -> Unit,
    onStartWithCurrentQueue: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = destination.name,
                    style = AurenEditorialType.serifSection,
                    color = AurenTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = destination.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("journey_pin_destination"),
            ) {
                Icon(
                    imageVector = if (destination.isPinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = stringResource(R.string.cd_save_destination),
                    tint = if (destination.isPinned) JourneyCrimson else AurenTextSecondary,
                )
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = "Close route preview", tint = AurenTextSecondary)
            }
        }

        when {
            uiState.isRouting -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = JourneyCrimson, modifier = Modifier.size(20.dp))
                    Text("Calculating road route…", style = MaterialTheme.typography.bodyMedium, color = AurenTextSecondary)
                }
            }
            uiState.routeError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(JourneySurface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(uiState.routeError, style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                    TextButton(onClick = onRetryRoute, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Retry route", color = JourneyCrimson)
                    }
                }
            }
            uiState.routes.isNotEmpty() -> {
                // Alternative route chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(uiState.routes) { idx, route ->
                        val selected = idx == uiState.selectedRouteIndex
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) JourneyCrimson.copy(alpha = 0.22f) else JourneySurface)
                                .border(
                                    width = if (selected) 1.dp else 0.75.dp,
                                    color = if (selected) JourneyCrimson else Color.White.copy(alpha = 0.10f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { onSelectRoute(idx) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("journey_route_option_$idx"),
                        ) {
                            Text(
                                text = JourneyGeoMath.formatDurationSeconds(route.durationSeconds),
                                style = AurenEditorialType.tabularMeta.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                color = AurenTextPrimary,
                            )
                            Text(
                                text = "${JourneyGeoMath.formatDistance(route.distanceMeters)} · ${route.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AurenTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (offlineSaveProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = offlineSaveProgress.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = AurenTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LinearProgressIndicator(
                            progress = { offlineSaveProgress.progressFraction },
                            color = JourneyCrimson,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onPreviewSoundtrack,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("journey_preview_soundtrack_btn"),
                    ) {
                        Icon(Icons.Filled.MusicNote, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Soundtrack", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSaveOffline,
                        enabled = offlineSaveProgress == null,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("journey_save_offline_btn"),
                    ) {
                        if (offlineSaveProgress != null) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = JourneyCrimson,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = "Save journey offline", tint = AurenTextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                    OutlinedButton(
                        onClick = onStartWithCurrentQueue,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("journey_start_now_btn"),
                    ) {
                        Icon(Icons.Filled.Navigation, null, tint = AurenTextPrimary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Go", color = AurenTextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreDestinationsPanel(
    pinned: List<DestinationPlace>,
    recent: List<DestinationPlace>,
    recentJourneys: List<JourneyRecord>,
    offlineJourneys: List<OfflineJourney>,
    statusNotice: String?,
    onSelectDestination: (DestinationPlace) -> Unit,
    onOpenMemories: () -> Unit,
    onOpenOfflineJourney: (OfflineJourney) -> Unit,
    onDeleteOfflineJourney: (Long) -> Unit,
) {
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Auren Journey", style = AurenEditorialType.serifSection, color = AurenTextPrimary)
                Text(
                    text = statusNotice ?: "Every journey deserves a soundtrack · Long-press map to drop a pin",
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val combinedQuickPlaces = remember(pinned, recent) {
            (pinned + recent).distinctBy { it.id }.take(8)
        }
        if (combinedQuickPlaces.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(combinedQuickPlaces, key = { it.id }) { place ->
                    GlassControlPill(
                        selected = place.isPinned,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onSelectDestination(place) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (place.isPinned) Icons.Filled.Bookmark else Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = if (place.isPinned) JourneyCrimson else AurenTextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = AurenTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (offlineJourneys.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Offline Journeys",
                    style = MaterialTheme.typography.labelLarge,
                    color = AurenTextSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(offlineJourneys, key = { "off_${it.id}" }) { off ->
                        val statusColor = when (off.status) {
                            OfflineJourneyStatus.READY -> Color(0xFF78B899)
                            OfflineJourneyStatus.SAVING -> JourneyCrimson
                            OfflineJourneyStatus.PARTIAL -> Color(0xFFD9A664)
                            OfflineJourneyStatus.FAILED -> Color(0xFFE06C75)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(JourneySurface)
                                .border(0.75.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .clickable { onOpenOfflineJourney(off) }
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp)
                                .testTag("offline_journey_card_${off.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DownloadDone,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = off.destinationName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AurenTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(off.status.name.lowercase().replaceFirstChar { it.uppercase() })
                                        append(" · ${off.savedTiles}/${off.expectedTiles} tiles")
                                        if (off.trackKeys.isNotEmpty()) append(" · ${off.trackKeys.size} songs")
                                        if (off.tileBytes > 0L) append(" · ${SettingsStorageStats.formatBytes(off.tileBytes)}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AurenTextSecondary,
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteId = off.id },
                                modifier = Modifier.testTag("offline_journey_delete_${off.id}"),
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete offline journey",
                                    tint = AurenTextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (recentJourneys.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(JourneySurface)
                    .clickable(onClick = onOpenMemories)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Directions, null, tint = JourneyCrimson, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Last journey: ${recentJourneys.first().destinationName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = AurenTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val last = recentJourneys.first()
                    Text(
                        text = "${JourneyGeoMath.formatDistance(last.actualDistanceMeters.takeIf { it > 10.0 } ?: last.plannedDistanceMeters)} · ${last.trackCount} track${if (last.trackCount == 1) "" else "s"}",
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 11.5.sp),
                        color = AurenTextSecondary,
                    )
                }
                Text("Memories", style = MaterialTheme.typography.labelLarge, color = JourneyCrimson)
            }
        }
    }

    pendingDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = JourneySurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Remove offline journey?", style = AurenEditorialType.serifSection, color = AurenTextPrimary) },
            text = {
                Text(
                    "Removes this saved offline route entry. Downloaded songs remain in your Library Downloads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AurenTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteOfflineJourney(id)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = AurenTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SoundtrackPreviewSheetContent(
    isLoading: Boolean,
    preview: SoundtrackPreview?,
    destinationName: String,
    offlineSaveProgress: OfflineJourneySaveUiState?,
    onShuffle: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    onSaveOffline: () -> Unit,
    onStartWithMix: () -> Unit,
    onKeepCurrentQueue: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Soundtrack for $destinationName", style = AurenEditorialType.serifSection, color = AurenTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (preview != null) {
                    Text(
                        text = "${JourneyGeoMath.formatDurationMs(preview.totalMusicDurationMs)} of music · ${JourneyGeoMath.formatDurationMs(preview.routeDurationMs)} trip",
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 12.sp),
                        color = AurenTextSecondary,
                    )
                }
            }
            if (preview != null && preview.candidates.size > 1) {
                IconButton(onClick = onShuffle) {
                    Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle mix", tint = AurenTextPrimary)
                }
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = JourneyCrimson)
            }
        } else if (preview == null || preview.candidates.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(JourneySurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("No saved songs yet for a suggested mix.", style = MaterialTheme.typography.titleSmall, color = AurenTextPrimary)
                Text(
                    "Like songs, play music, or build playlists in AUREN and future trips will curate a soundtrack automatically. You can still start this journey now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                )
            }
        } else {
            if (preview.isShorterThanTrip) {
                Text(
                    text = "Heads up: Your available music is ${JourneyGeoMath.formatDurationMs(preview.shortfallMs)} shorter than this trip. Enable Repeat or add more songs anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD9A664),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFD9A664).copy(alpha = 0.12f))
                        .padding(12.dp),
                )
            }
            Text(
                text = preview.sourceSummary,
                style = MaterialTheme.typography.labelSmall,
                color = AurenTextMuted,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(preview.candidates, key = { it.track.compositeKey }) { candidate ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(JourneySurface)
                            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AurenArtwork(
                            url = candidate.track.artworkUrl,
                            contentDescription = candidate.track.title,
                            cornerRadius = 8.dp,
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = candidate.track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = AurenTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${candidate.track.artist} · ${candidate.sourceLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AurenTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onRemoveTrack(candidate.track.compositeKey) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove from mix", tint = AurenTextMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (offlineSaveProgress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = offlineSaveProgress.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { offlineSaveProgress.progressFraction },
                    color = JourneyCrimson,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onSaveOffline,
                enabled = offlineSaveProgress == null && preview != null,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("journey_preview_save_offline_btn"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = "Save route and soundtrack offline", tint = AurenTextPrimary, modifier = Modifier.size(18.dp))
            }
            OutlinedButton(
                onClick = onKeepCurrentQueue,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("journey_keep_queue_btn"),
            ) {
                Text("Keep Queue", color = AurenTextPrimary, maxLines = 1)
            }
            Button(
                onClick = onStartWithMix,
                enabled = preview != null && preview.candidates.isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("journey_start_with_mix_btn"),
            ) {
                Text("Start Mix", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
