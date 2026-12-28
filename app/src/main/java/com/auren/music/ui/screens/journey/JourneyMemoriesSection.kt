package com.auren.music.ui.screens.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.R
import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyDetail
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyRecord
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.MemoryDateFilter
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.EmptyStatePanel
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.OsmDarkMapView
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.viewmodel.OfflineJourneySaveUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyMemoriesList(
    journeys: List<JourneyRecord>,
    selectedFilter: MemoryDateFilter,
    selectedDetail: JourneyDetail?,
    onSelectFilter: (MemoryDateFilter) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onCloseDetail: () -> Unit,
    onReplayAll: (JourneyDetail) -> Unit,
    onReplayTrack: (JourneyDetail, String) -> Unit,
    onDeleteJourney: (Long) -> Unit,
    offlineSaveProgress: OfflineJourneySaveUiState? = null,
    onSaveOffline: (JourneyDetail) -> Unit = {},
) {
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Date filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(MemoryDateFilter.entries) { filter ->
                val selected = filter == selectedFilter
                GlassControlPill(
                    selected = selected,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onSelectFilter(filter) }
                        .testTag("memories_filter_${filter.name.lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) AurenTextPrimary else AurenTextSecondary,
                        )
                    }
                }
            }
        }

        if (journeys.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Filled.Map,
                title = "No journey memories yet",
                subtitle = "Start a trip from Home → Journey to record routes and the songs that carried you there.",
            )
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                journeys.forEach { journey ->
                    val dateLabel = remember(journey.startedAtEpochMs) {
                        SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(journey.startedAtEpochMs))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(JourneySurface)
                            .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                            .clickable { onOpenDetail(journey.id) }
                            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp)
                            .testTag("memory_card_${journey.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Artwork thumbnail or crimson route badge
                        if (journey.previewArtworkUrls.isNotEmpty()) {
                            AurenArtwork(
                                url = journey.previewArtworkUrls.first(),
                                contentDescription = journey.destinationName,
                                cornerRadius = 12.dp,
                                modifier = Modifier.size(54.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(JourneyCrimson.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Map, null, tint = JourneyCrimson, modifier = Modifier.size(24.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = journey.destinationName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AurenTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = AurenTextMuted,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${JourneyGeoMath.formatDistance(journey.actualDistanceMeters.takeIf { it > 10.0 } ?: journey.plannedDistanceMeters)} · ${JourneyGeoMath.formatDurationSeconds(journey.displayDurationSeconds.toDouble())} · ${journey.trackCount} track${if (journey.trackCount == 1) "" else "s"}",
                                style = AurenEditorialType.tabularMeta.copy(fontSize = 11.5.sp),
                                color = AurenTextSecondary,
                            )
                        }
                        IconButton(onClick = { pendingDeleteId = journey.id }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_journey),
                                tint = AurenTextMuted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedDetail != null) {
        ModalBottomSheet(
            onDismissRequest = onCloseDetail,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = JourneySecondaryBg,
            contentColor = AurenTextPrimary,
        ) {
            JourneyMemoryDetailSheet(
                detail = selectedDetail,
                offlineSaveProgress = offlineSaveProgress,
                onReplayAll = { onReplayAll(selectedDetail) },
                onReplayTrack = { key -> onReplayTrack(selectedDetail, key) },
                onSaveOffline = { onSaveOffline(selectedDetail) },
                onDelete = {
                    pendingDeleteId = selectedDetail.record.id
                },
            )
        }
    }

    pendingDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = JourneySurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete journey memory?", style = AurenEditorialType.serifSection, color = AurenTextPrimary) },
            text = {
                Text(
                    "Removes this route and its recorded journey track pins from your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AurenTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteJourney(id)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Delete")
                }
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
private fun JourneyMemoryDetailSheet(
    detail: JourneyDetail,
    offlineSaveProgress: OfflineJourneySaveUiState?,
    onReplayAll: () -> Unit,
    onReplayTrack: (String) -> Unit,
    onSaveOffline: () -> Unit,
    onDelete: () -> Unit,
) {
    val rec = detail.record
    val previewRoute = remember(rec) {
        if (rec.plannedPoints.size >= 2) {
            listOf(
                JourneyRoute(
                    id = "mem_${rec.id}",
                    label = rec.routeLabel,
                    points = rec.plannedPoints,
                    distanceMeters = rec.plannedDistanceMeters,
                    durationSeconds = rec.plannedDurationSeconds,
                ),
            )
        } else emptyList()
    }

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
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(rec.destinationName, style = AurenEditorialType.serifSection, color = AurenTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${JourneyGeoMath.formatDistance(rec.actualDistanceMeters.takeIf { it > 10.0 } ?: rec.plannedDistanceMeters)} · ${JourneyGeoMath.formatDurationSeconds(rec.displayDurationSeconds.toDouble())} · ${rec.status.label}",
                    style = AurenEditorialType.tabularMeta.copy(fontSize = 12.sp),
                    color = AurenTextSecondary,
                )
            }
            IconButton(
                onClick = onSaveOffline,
                enabled = offlineSaveProgress == null,
                modifier = Modifier.testTag("memory_save_offline_button"),
            ) {
                if (offlineSaveProgress != null) {
                    CircularProgressIndicator(
                        color = JourneyCrimson,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = "Save journey offline",
                        tint = AurenTextPrimary,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.cd_delete_journey), tint = AurenTextSecondary)
            }
        }

        if (offlineSaveProgress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = offlineSaveProgress.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                )
                LinearProgressIndicator(
                    progress = { offlineSaveProgress.progressFraction },
                    color = JourneyCrimson,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                )
            }
        }

        // Interactive dark route preview with track memory markers
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
        ) {
            OsmDarkMapView(
                destination = GeoPointData(rec.destinationLat, rec.destinationLon),
                destinationTitle = rec.destinationName,
                routes = previewRoute,
                traveledPoints = detail.breadcrumbs.map { GeoPointData(it.lat, it.lon) },
                memoryMarkers = detail.tracks,
                interactive = true,
                modifier = Modifier.fillMaxWidth().height(210.dp),
            )
        }

        if (detail.tracks.isNotEmpty()) {
            Button(
                onClick = onReplayAll,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = JourneyCrimson, contentColor = AurenTextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Replay ${detail.tracks.size} Journey Track${if (detail.tracks.size == 1) "" else "s"}")
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(detail.tracks, key = { "jt_${it.id}" }) { mem ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(JourneySurface)
                            .clickable { onReplayTrack(mem.trackCompositeKey) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AurenArtwork(
                            url = mem.artworkUrl,
                            contentDescription = mem.title,
                            cornerRadius = 8.dp,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mem.title, style = MaterialTheme.typography.titleSmall, color = AurenTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${mem.artist}${if (mem.lat != null) " · Pinned on route" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AurenTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play track", tint = AurenTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else {
            Text(
                text = "No songs were recorded during this trip.",
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextMuted,
            )
        }
    }
}
