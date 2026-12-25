package com.auren.music.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.R
import com.auren.music.domain.model.HistoryTimelineEntry
import com.auren.music.domain.model.HistoryTimelineGrouper
import com.auren.music.domain.model.JourneyDetail
import com.auren.music.domain.model.JourneyRecord
import com.auren.music.domain.model.MemoryDateFilter
import com.auren.music.domain.model.Track
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.EmptyStatePanel
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.screens.journey.JourneyMemoriesList
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors

enum class HistoryMode(val label: String) {
    LISTENING("Listening"),
    MEMORIES("Journey Memories"),
}

/**
 * Dedicated 4th primary tab: editorial chronological Listening History timeline
 * paired with personal location-based Journey Memories.
 */
@Composable
fun HistoryScreen(
    entries: List<HistoryTimelineEntry>,
    currentTrackKey: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onRemoveEntry: (Long) -> Unit,
    onClearAll: () -> Unit,
    initialMode: HistoryMode = HistoryMode.LISTENING,
    journeys: List<JourneyRecord> = emptyList(),
    selectedMemoryFilter: MemoryDateFilter = MemoryDateFilter.ALL,
    selectedJourneyDetail: JourneyDetail? = null,
    onSelectMemoryFilter: (MemoryDateFilter) -> Unit = {},
    onOpenJourneyDetail: (Long) -> Unit = {},
    onCloseJourneyDetail: () -> Unit = {},
    onReplayJourneyAll: (JourneyDetail) -> Unit = {},
    onReplayJourneyTrack: (JourneyDetail, String) -> Unit = { _, _ -> },
    onDeleteJourney: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extras = LocalAurenColors.current
    var showClearConfirm by remember { mutableStateOf(false) }
    var activeMode by remember(initialMode) { mutableStateOf(initialMode) }

    val sections = remember(entries) { HistoryTimelineGrouper.group(entries) }
    val uniqueCount = remember(sections) { sections.sumOf { it.entries.size } }
    val allTracks = remember(sections) { sections.flatMap { s -> s.entries.map { it.track } } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            extras.adaptive.backgroundCompatible.copy(alpha = 0.45f),
                            Color.Transparent,
                        )
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .testTag("history_timeline_list"),
            contentPadding = PaddingValues(top = 12.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "history_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "History",
                                style = AurenEditorialType.serifHero,
                                color = AurenTextPrimary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (activeMode == HistoryMode.MEMORIES) {
                                    if (journeys.isEmpty()) "Routes & listening memories"
                                    else "${journeys.size} saved ${if (journeys.size == 1) "journey" else "journeys"}"
                                } else {
                                    if (uniqueCount == 0) "Your listening timeline"
                                    else "$uniqueCount recent ${if (uniqueCount == 1) "track" else "tracks"}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = AurenTextSecondary,
                            )
                        }
                        if (activeMode == HistoryMode.LISTENING && entries.isNotEmpty()) {
                            GlassControlPill(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { showClearConfirm = true }
                                    .testTag("history_clear_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, null, tint = AurenTextSecondary, modifier = Modifier.size(16.dp))
                                    Text("Clear", style = MaterialTheme.typography.labelLarge, color = AurenTextSecondary)
                                }
                            }
                        }
                    }

                    // 2-segment Listening History | Journey Memories pill switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HistoryMode.entries.forEach { mode ->
                            val selected = mode == activeMode
                            GlassControlPill(
                                selected = selected,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { activeMode = mode }
                                    .testTag("history_mode_${mode.name.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) AurenTextPrimary else AurenTextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeMode == HistoryMode.MEMORIES) {
                item(key = "journey_memories_content") {
                    JourneyMemoriesList(
                        journeys = journeys,
                        selectedFilter = selectedMemoryFilter,
                        selectedDetail = selectedJourneyDetail,
                        onSelectFilter = onSelectMemoryFilter,
                        onOpenDetail = onOpenJourneyDetail,
                        onCloseDetail = onCloseJourneyDetail,
                        onReplayAll = onReplayJourneyAll,
                        onReplayTrack = onReplayJourneyTrack,
                        onDeleteJourney = onDeleteJourney,
                    )
                }
            } else if (sections.isEmpty()) {
                item(key = "history_empty") {
                    EmptyStatePanel(
                        icon = Icons.Filled.History,
                        title = "Quiet so far",
                        subtitle = "Tracks you play in AUREN will appear here in chronological order.",
                    )
                }
            } else {
                sections.forEach { section ->
                    item(key = "sec_${section.key}") {
                        Column(
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
                        ) {
                            Text(
                                text = section.label,
                                style = AurenEditorialType.serifSection,
                                color = AurenTextPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.75.dp)
                                    .background(Color.White.copy(alpha = 0.08f))
                            )
                        }
                    }

                    items(section.entries, key = { "hist_${it.historyId}" }) { entry ->
                        val isPlaying = entry.track.compositeKey == currentTrackKey
                        val timeLabel = remember(entry.playedAtEpochMs) {
                            HistoryTimelineGrouper.formatPlaybackTime(entry.playedAtEpochMs)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(entry.track, allTracks) }
                                .padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                                .testTag("history_entry_${entry.historyId}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Subtle editorial timeline dot & stem
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isPlaying) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isPlaying) extras.adaptive.vibrant
                                            else Color.White.copy(alpha = 0.25f)
                                        )
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            AurenArtwork(
                                url = entry.track.artworkUrl,
                                contentDescription = entry.track.title,
                                cornerRadius = 10.dp,
                                modifier = Modifier.size(50.dp),
                            )
                            Spacer(Modifier.width(13.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isPlaying) extras.adaptive.vibrant else AurenTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = buildString {
                                        append(entry.track.artist)
                                        append("  •  ")
                                        append(timeLabel)
                                    },
                                    style = AurenEditorialType.tabularMeta.copy(fontSize = 12.sp),
                                    color = AurenTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onTrackMore(entry.track) }) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    tint = AurenTextSecondary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = { onRemoveEntry(entry.historyId) },
                                modifier = Modifier.testTag("history_remove_${entry.historyId}"),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Remove from history",
                                    tint = AurenTextMuted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = Color(0xFF17171B),
            titleContentColor = AurenTextPrimary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear listening history?", style = AurenEditorialType.serifSection) },
            text = {
                Text(
                    "This removes all recorded plays from your timeline on this device. Your playlists and liked songs stay untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AurenTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.warning,
                        contentColor = Color(0xFF0A0A0B),
                    ),
                ) {
                    Text("Clear all")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = AurenTextSecondary)
                }
            },
        )
    }
}
