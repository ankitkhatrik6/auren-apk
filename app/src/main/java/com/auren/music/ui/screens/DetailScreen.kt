package com.auren.music.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.auren.music.R
import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.BatchDownloadSummary
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.Track
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.CreatePlaylistDialog
import com.auren.music.ui.components.ErrorRetryBanner
import com.auren.music.ui.components.ProviderTag
import com.auren.music.ui.components.TrackListRow
import com.auren.music.ui.components.formatDuration
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.viewmodel.DetailUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    uiState: DetailUiState,
    currentTrackKey: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onToggleSaveArtist: (ArtistDetail) -> Unit,
    onToggleSaveAlbum: (AlbumDetail) -> Unit,
    onMoveLocalTrack: (Int, Int) -> Unit,
    onRemoveLocalTrack: (String) -> Unit,
    onRenameLocalPlaylist: (String) -> Unit,
    onDeleteLocalPlaylist: (Long) -> Unit,
    onExportLocalPlaylist: () -> Unit,
    onPickPlaylistGalleryCover: () -> Unit,
    onGeneratePlaylistCollage: () -> Unit,
    onResetPlaylistCover: () -> Unit,
    onApplyLocalCoverUri: (android.net.Uri) -> Unit = {},
    onAddSuggestedTrack: (Track) -> Unit = {},
    onRefreshSuggestions: () -> Unit = {},
    downloadsMap: Map<String, DownloadItem> = emptyMap(),
    onDownloadTracks: (List<Track>, String) -> Unit = { _, _ -> },
    onRemoveDownloads: (List<Track>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val extras = LocalAurenColors.current
    var showRename by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to extras.adaptive.backgroundCompatible.copy(alpha = 0.80f),
                        0.34f to MaterialTheme.colorScheme.background,
                        1.0f to MaterialTheme.colorScheme.background,
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        when (uiState) {
            DetailUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.tertiary)
                }
            }
            is DetailUiState.Error -> {
                Column(Modifier.padding(16.dp)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                    }
                    Spacer(Modifier.height(16.dp))
                    ErrorRetryBanner(uiState.message, onRetry)
                }
            }
            is DetailUiState.Artist -> {
                val d = uiState.detail
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        DetailTopBar(onBack = onBack)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AurenArtwork(d.artworkUrl, d.name, Modifier.size(168.dp), isCircular = true, targetSizePx = 720)
                            Spacer(Modifier.height(14.dp))
                            Text(d.name, style = MaterialTheme.typography.headlineMedium)
                            d.subscriberCount?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { d.topTracks.firstOrNull()?.let { onPlayTrack(it, d.topTracks) } },
                                    enabled = d.topTracks.isNotEmpty(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play")
                                }
                                OutlinedButton(onClick = { onToggleSaveArtist(d) }, shape = CircleShape) {
                                    Icon(
                                        if (uiState.isSaved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (uiState.isSaved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (uiState.isSaved) "Following" else "Follow")
                                }
                            }
                        }
                    }
                    if (d.topTracks.isNotEmpty()) {
                        item {
                            Text("Popular tracks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        items(d.topTracks, key = { it.compositeKey }) { t ->
                            TrackListRow(
                                track = t,
                                onClick = { onPlayTrack(t, d.topTracks) },
                                onMoreClick = { onTrackMore(t) },
                                isPlayingNow = t.compositeKey == currentTrackKey,
                                isDownloaded = downloadsMap[t.compositeKey]?.state == DownloadState.COMPLETED,
                            )
                        }
                    }
                    if (d.albums.isNotEmpty()) {
                        item {
                            Text("Albums", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(d.albums) { alb ->
                                    Column(Modifier.width(126.dp).clickable { onOpenAlbum(alb) }) {
                                        AurenArtwork(alb.artworkUrl, alb.title, Modifier.size(126.dp), cornerRadius = 12.dp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(alb.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        alb.year?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                }
                            }
                        }
                    }
                    if (d.singles.isNotEmpty()) {
                        item {
                            Text("Singles", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(d.singles) { alb ->
                                    Column(Modifier.width(126.dp).clickable { onOpenAlbum(alb) }) {
                                        AurenArtwork(alb.artworkUrl, alb.title, Modifier.size(126.dp), cornerRadius = 12.dp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(alb.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    if (d.relatedArtists.isNotEmpty()) {
                        item {
                            Text("Related artists", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(d.relatedArtists) { rel ->
                                    Column(Modifier.width(100.dp).clickable { onOpenArtist(rel) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                        AurenArtwork(rel.artworkUrl, rel.name, Modifier.size(92.dp), isCircular = true)
                                        Spacer(Modifier.height(6.dp))
                                        Text(rel.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is DetailUiState.Album -> {
                val d = uiState.detail
                LazyColumn(contentPadding = PaddingValues(bottom = 180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        DetailTopBar(onBack = onBack)
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AurenArtwork(d.artworkUrl, d.title, Modifier.size(190.dp), cornerRadius = 18.dp, targetSizePx = 720)
                            Spacer(Modifier.height(14.dp))
                            Text(d.title, style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "${d.artistName}${d.releaseYear?.let { " • $it" }.orEmpty()}${if (d.totalDurationMs > 0) " • ${formatDuration(d.totalDurationMs)}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { d.tracks.firstOrNull()?.let { onPlayTrack(it, d.tracks) } },
                                    enabled = d.tracks.isNotEmpty(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play")
                                }
                                OutlinedButton(onClick = { onShufflePlay(d.tracks) }, enabled = d.tracks.isNotEmpty(), shape = CircleShape) {
                                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Shuffle")
                                }
                                IconButton(onClick = { onToggleSaveAlbum(d) }) {
                                    Icon(
                                        if (uiState.isSaved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        "Save album",
                                        tint = if (uiState.isSaved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                BatchDownloadButton(
                                    tracks = d.tracks,
                                    downloadsMap = downloadsMap,
                                    label = d.title,
                                    onDownloadTracks = onDownloadTracks,
                                    onRemoveDownloads = onRemoveDownloads,
                                )
                            }
                        }
                    }
                    items(d.tracks, key = { it.compositeKey }) { t ->
                        TrackListRow(
                            track = t,
                            onClick = { onPlayTrack(t, d.tracks) },
                            onMoreClick = { onTrackMore(t) },
                            isPlayingNow = t.compositeKey == currentTrackKey,
                            isDownloaded = downloadsMap[t.compositeKey]?.state == DownloadState.COMPLETED,
                        )
                    }
                }
            }
            is DetailUiState.RemotePlaylist -> {
                val p = uiState.detail
                LazyColumn(contentPadding = PaddingValues(bottom = 180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        DetailTopBar(onBack = onBack)
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AurenArtwork(p.summary.artworkUrl, p.summary.name, Modifier.size(190.dp), cornerRadius = 18.dp, targetSizePx = 720)
                            Spacer(Modifier.height(14.dp))
                            Text(p.summary.name, style = MaterialTheme.typography.headlineMedium)
                            p.summary.creator?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { p.tracks.firstOrNull()?.let { onPlayTrack(it, p.tracks) } },
                                    enabled = p.tracks.isNotEmpty(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play")
                                }
                                OutlinedButton(onClick = { onShufflePlay(p.tracks) }, enabled = p.tracks.isNotEmpty(), shape = CircleShape) {
                                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Shuffle")
                                }
                                BatchDownloadButton(
                                    tracks = p.tracks,
                                    downloadsMap = downloadsMap,
                                    label = p.summary.name,
                                    onDownloadTracks = onDownloadTracks,
                                    onRemoveDownloads = onRemoveDownloads,
                                )
                            }
                        }
                    }
                    items(p.tracks, key = { it.compositeKey }) { t ->
                        TrackListRow(
                            track = t,
                            onClick = { onPlayTrack(t, p.tracks) },
                            onMoreClick = { onTrackMore(t) },
                            isPlayingNow = t.compositeKey == currentTrackKey,
                            isDownloaded = downloadsMap[t.compositeKey]?.state == DownloadState.COMPLETED,
                        )
                    }
                }
            }
            is DetailUiState.LocalPlaylist -> {
                val p = uiState.summary
                val tracks = uiState.tracks
                LazyColumn(contentPadding = PaddingValues(bottom = 180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        DetailTopBar(
                            onBack = onBack,
                            actions = {
                                IconButton(
                                    onClick = { showRename = true },
                                    modifier = Modifier.testTag("playlist_detail_edit_button"),
                                ) {
                                    Icon(Icons.Outlined.Edit, "Edit playlist")
                                }
                                IconButton(onClick = {
                                    p.id.toLongOrNull()?.let(onDeleteLocalPlaylist)
                                    onBack()
                                }) { Icon(Icons.Filled.Delete, "Delete playlist", tint = MaterialTheme.colorScheme.error) }
                            },
                        )
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AurenArtwork(
                                url = p.artworkUrl,
                                contentDescription = p.name,
                                cornerRadius = 20.dp,
                                modifier = Modifier
                                    .size(196.dp)
                                    .testTag("playlist_detail_cover"),
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(p.name, style = MaterialTheme.typography.headlineMedium)
                            Text(
                                text = when {
                                    tracks.isEmpty() -> "0 tracks • Add songs below"
                                    tracks.size < 4 -> "${tracks.size} tracks • Collage updates at 4 songs"
                                    else -> "${tracks.size} tracks • Local Playlist"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { tracks.firstOrNull()?.let { onPlayTrack(it, tracks) } },
                                    enabled = tracks.isNotEmpty(),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play")
                                }
                                OutlinedButton(onClick = { onShufflePlay(tracks) }, enabled = tracks.isNotEmpty(), shape = CircleShape) {
                                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Shuffle")
                                }
                                BatchDownloadButton(
                                    tracks = tracks,
                                    downloadsMap = downloadsMap,
                                    label = p.name,
                                    onDownloadTracks = onDownloadTracks,
                                    onRemoveDownloads = onRemoveDownloads,
                                )
                            }
                        }
                    }
                    itemsIndexed(tracks, key = { _, t -> t.compositeKey }) { idx, t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TrackListRow(
                                track = t,
                                isPlayingNow = t.compositeKey == currentTrackKey,
                                isDownloaded = downloadsMap[t.compositeKey]?.state == DownloadState.COMPLETED,
                                onClick = { onPlayTrack(t, tracks) },
                                onMoreClick = { onRemoveLocalTrack(t.compositeKey) },
                                modifier = Modifier.weight(1f),
                            )
                            if (idx > 0) {
                                IconButton(onClick = { onMoveLocalTrack(idx, idx - 1) }) {
                                    Icon(Icons.Filled.ArrowUpward, "Move up", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < tracks.lastIndex) {
                                IconButton(onClick = { onMoveLocalTrack(idx, idx + 1) }) {
                                    Icon(Icons.Filled.ArrowDownward, "Move down", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    item(key = "playlist_suggestions_header") {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Suggested songs",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Based on '${p.name}' and your favorites",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = onRefreshSuggestions,
                                enabled = !uiState.isLoadingSuggestions,
                                modifier = Modifier.testTag("playlist_suggestions_refresh"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh suggested songs",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (uiState.isLoadingSuggestions && uiState.suggestedTracks.isEmpty()) {
                        item(key = "playlist_suggestions_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = extras.adaptive.vibrant,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }
                    } else if (uiState.suggestedTracks.isEmpty()) {
                        item(key = "playlist_suggestions_empty") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = uiState.suggestionsError ?: "No suggestions right now. Tap refresh to load more.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = onRefreshSuggestions,
                                        shape = CircleShape,
                                    ) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                    } else {
                        items(uiState.suggestedTracks, key = { "suggested_${it.compositeKey}" }) { suggested ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTrack(suggested, uiState.suggestedTracks)
                                    }
                                    .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                                    .testTag("suggested_track_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AurenArtwork(
                                    url = suggested.artworkUrl,
                                    contentDescription = suggested.title,
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.size(48.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suggested.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = suggested.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onAddSuggestedTrack(suggested) },
                                    modifier = Modifier.testTag("suggested_track_add_button"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Add ${suggested.title} to playlist",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (showRename) {
                    com.auren.music.ui.components.CreatePlaylistDialog(
                        title = "Edit playlist",
                        initialName = p.name,
                        initialCoverUrl = p.artworkUrl,
                        showCoverControls = true,
                        canAutoCollage = tracks.any { !it.artworkUrl.isNullOrBlank() },
                        onDismiss = { showRename = false },
                        onConfirm = { newName ->
                            showRename = false
                            if (newName != p.name) onRenameLocalPlaylist(newName)
                        },
                        onConfirmWithCover = { newName, choice, uri ->
                            showRename = false
                            if (newName != p.name) onRenameLocalPlaylist(newName)
                            when (choice) {
                                com.auren.music.ui.components.PlaylistCoverChoice.CUSTOM_PHOTO -> {
                                    if (uri != null) onApplyLocalCoverUri(uri)
                                }
                                com.auren.music.ui.components.PlaylistCoverChoice.AUTO_COLLAGE -> onGeneratePlaylistCollage()
                                com.auren.music.ui.components.PlaylistCoverChoice.DEFAULT_LOGO -> onResetPlaylistCover()
                                com.auren.music.ui.components.PlaylistCoverChoice.KEEP -> Unit
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTopBar(
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
        }
        Row { actions() }
    }
}

@Composable
private fun BatchDownloadButton(
    tracks: List<Track>,
    downloadsMap: Map<String, DownloadItem>,
    label: String,
    onDownloadTracks: (List<Track>, String) -> Unit,
    onRemoveDownloads: (List<Track>) -> Unit,
) {
    if (tracks.isEmpty()) return
    val extras = LocalAurenColors.current
    val summary = remember(tracks, downloadsMap) {
        BatchDownloadSummary.from(tracks, downloadsMap)
    }
    IconButton(
        onClick = {
            if (summary.isAllDownloaded) {
                onRemoveDownloads(tracks)
            } else {
                onDownloadTracks(tracks, label)
            }
        },
        modifier = Modifier.testTag("detail_batch_download_button"),
    ) {
        when {
            summary.isInProgress -> {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { summary.progressFraction.coerceIn(0.08f, 1f) },
                        strokeWidth = 2.dp,
                        color = extras.adaptive.vibrant,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = "${summary.completedTracks}/${summary.totalTracks}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            summary.isAllDownloaded -> {
                Icon(
                    imageVector = Icons.Filled.DownloadDone,
                    contentDescription = "All saved offline (tap to remove)",
                    tint = extras.adaptive.vibrant,
                )
            }
            summary.isWaitingWifi -> {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = "Downloads waiting for Wi-Fi",
                    tint = extras.warning,
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Download all for offline",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
