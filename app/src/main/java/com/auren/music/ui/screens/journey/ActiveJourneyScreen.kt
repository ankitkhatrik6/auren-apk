package com.auren.music.ui.screens.journey

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auren.music.R
import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyStatus
import com.auren.music.journey.ActiveJourneySnapshot
import com.auren.music.playback.PlayerUiState
import androidx.compose.runtime.CompositionLocalProvider
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.GlassView
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.OsmDarkMapView
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ActiveJourneyScreen(
    trackingState: ActiveJourneySnapshot,
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    onMinimizeToHome: () -> Unit,
    onPauseOrResume: () -> Unit,
    onEndJourney: () -> Unit,
    onConfirmArrived: () -> Unit,
    onDismissArrivalKeepTracking: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var recenterToken by remember { mutableIntStateOf(0) }
    var playerExpanded by remember { mutableStateOf(true) }
    var showEndConfirm by remember { mutableStateOf(false) }

    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val progress = remember(positionMs, playerState.durationMs) {
        if (playerState.durationMs > 0L) (positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }

    BackHandler { onMinimizeToHome() }

    val isPaused = trackingState.status == JourneyStatus.PAUSED
    val dest = trackingState.destination

    val activeBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(JourneyObsidianBg),
    ) {
        // Isolated live map backdrop source (non-recursive sibling for Liquid Glass overlays)
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(activeBackdrop),
            ) {
                OsmDarkMapView(
                    currentLocation = trackingState.currentLocation,
                    destination = dest?.let { GeoPointData(it.lat, it.lon) },
                    destinationTitle = dest?.name,
                    routes = listOfNotNull(trackingState.route),
                    selectedRouteIndex = 0,
                    traveledPoints = trackingState.traveledPoints.map { GeoPointData(it.lat, it.lon) },
                    recenterToken = recenterToken,
                    fitBoundsAutomatically = false,
                    interactive = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // All floating controls & mini-player sample real live map pixels through Liquid Glass
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides activeBackdrop) {
            // Minimal top navigation telemetry bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassView(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    glassEffectStyle = GlassEffectStyle.CLEAR,
                    isInteractive = true,
                    tintAlpha = 0.04f,
                    baseAlpha = 0.20f,
                    elevated = true,
                    borderAlpha = 0.12f,
                    darkScrimAlpha = 0.44f,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onMinimizeToHome,
                            modifier = Modifier.testTag("active_journey_back"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = AurenTextPrimary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isPaused) "Paused · ${dest?.name ?: "Journey"}" else (dest?.name ?: "Active Journey"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AurenTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!trackingState.nextStepInstruction.isNullOrBlank()) {
                                Text(
                                    text = trackingState.nextStepInstruction,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AurenTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = JourneyGeoMath.formatDurationSeconds(trackingState.etaSeconds),
                                style = AurenEditorialType.tabularMeta.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = if (isPaused) Color(0xFFD9A664) else AurenTextPrimary,
                            )
                            Text(
                                text = JourneyGeoMath.formatDistance(trackingState.remainingDistanceMeters),
                                style = AurenEditorialType.tabularMeta.copy(fontSize = 11.5.sp),
                                color = AurenTextSecondary,
                            )
                        }
                    }
                }

                if (trackingState.gpsWarning != null) {
                    LiquidGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        style = GlassEffectStyle.REGULAR,
                        tintColor = Color(0xFFD9A664),
                        tintAlpha = 0.10f,
                        baseAlpha = 0.24f,
                        elevated = true,
                        borderAlpha = 0.16f,
                        darkScrimAlpha = 0.44f,
                    ) {
                        Text(
                            text = trackingState.gpsWarning,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD9A664),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Right-edge minimal driver-safe Liquid Glass controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 16.dp, bottom = if (playerExpanded) 186.dp else 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        onClick = { recenterToken++ },
                        modifier = Modifier.testTag("active_journey_recenter"),
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.cd_recenter_map), tint = AurenTextPrimary)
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
                        onClick = onPauseOrResume,
                        modifier = Modifier.testTag("active_journey_pause_resume"),
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = stringResource(if (isPaused) R.string.cd_resume_journey else R.string.cd_pause_journey),
                            tint = if (isPaused) Color(0xFFD9A664) else AurenTextPrimary,
                        )
                    }
                }
                GlassView(
                    shape = CircleShape,
                    glassEffectStyle = GlassEffectStyle.CLEAR,
                    isInteractive = true,
                    tintColor = JourneyCrimson,
                    tintAlpha = 0.36f,
                    baseAlpha = 0.30f,
                    elevated = true,
                    borderAlpha = 0.20f,
                    darkScrimAlpha = 0.28f,
                ) {
                    IconButton(
                        onClick = { showEndConfirm = true },
                        modifier = Modifier.testTag("active_journey_end"),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.cd_end_journey), tint = AurenTextPrimary)
                    }
                }
            }

            // Floating crystal-clear smoked Liquid Glass mini-player (matches main app Mini-Player)
            GlassView(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("active_journey_mini_player"),
                shape = RoundedCornerShape(28.dp),
                glassEffectStyle = GlassEffectStyle.CLEAR,
                isInteractive = true,
                tintAlpha = 0.04f,
                baseAlpha = 0.20f,
                elevated = true,
                borderAlpha = 0.12f,
                darkScrimAlpha = 0.44f,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val track = playerState.currentTrack
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { if (track != null) onOpenFullPlayer() },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AurenArtwork(
                                url = track?.artworkUrl ?: track?.localUri,
                                contentDescription = track?.title ?: "Artwork",
                                cornerRadius = 10.dp,
                                modifier = Modifier.size(46.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track?.title ?: "No track playing",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AurenTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track?.artist ?: "Tap to choose music in AUREN",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AurenTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { playerExpanded = !playerExpanded }) {
                            Icon(
                                imageVector = if (playerExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                contentDescription = if (playerExpanded) "Minimize player panel" else "Expand player panel",
                                tint = AurenTextSecondary,
                            )
                        }
                    }

                    AnimatedVisibility(visible = playerExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = JourneyCrimson,
                                trackColor = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${trackingState.tracksPlayedCount} played",
                                    style = AurenEditorialType.tabularMeta.copy(fontSize = 11.sp),
                                    color = AurenTextSecondary,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onPreviousTrack) {
                                        Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(R.string.cd_previous), tint = AurenTextPrimary)
                                    }
                                    IconButton(
                                        onClick = onTogglePlayPause,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(AurenTextPrimary),
                                    ) {
                                        Icon(
                                            imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = stringResource(if (playerState.isPlaying) R.string.cd_pause else R.string.cd_play),
                                            tint = JourneyObsidianBg,
                                        )
                                    }
                                    IconButton(onClick = onNextTrack) {
                                        Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.cd_next), tint = AurenTextPrimary)
                                    }
                                }
                                IconButton(onClick = onOpenQueue) {
                                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(R.string.cd_queue), tint = AurenTextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Arrival prompt — asks to finish while letting current song keep playing
    if (trackingState.arrivalPromptVisible) {
        AlertDialog(
            onDismissRequest = onDismissArrivalKeepTracking,
            containerColor = JourneySurface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Arrived near ${dest?.name ?: "destination"}", style = AurenEditorialType.serifSection, color = AurenTextPrimary)
            },
            text = {
                Text(
                    "Finish this journey now? Your current song will keep playing uninterrupted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AurenTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmArrived,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Finish Journey")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissArrivalKeepTracking,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Keep Tracking", color = AurenTextSecondary)
                }
            },
        )
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            containerColor = JourneySurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("End journey?", style = AurenEditorialType.serifSection, color = AurenTextPrimary) },
            text = {
                Text(
                    "GPS tracking will stop and this journey will be saved to Journey Memories. Your music keeps playing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AurenTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirm = false
                        onEndJourney()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("End Journey")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = AurenTextSecondary)
                }
            },
        )
    }
}
