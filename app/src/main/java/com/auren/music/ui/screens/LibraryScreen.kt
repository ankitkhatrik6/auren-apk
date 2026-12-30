package com.auren.music.ui.screens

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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auren.music.R
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.LibraryFilters
import com.auren.music.domain.model.LibrarySortOrder
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.SmartPlaylist
import com.auren.music.domain.model.SmartPlaylistKind
import com.auren.music.domain.model.Track
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.EmptyStatePanel
import com.auren.music.ui.components.GlassContainer
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.components.AurenGlassTextShadow
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.ShadowedGlassIcon
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.components.TrackListRow
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.viewmodel.LibraryTab

/** Tabs shown inside Library (History is now promoted to the 4th primary dock tab). */
private val libraryDisplayTabs = listOf(
    LibraryTab.PLAYLISTS,
    LibraryTab.FAVORITES,
    LibraryTab.LOCAL,
    LibraryTab.ALBUMS,
    LibraryTab.ARTISTS,
    LibraryTab.DOWNLOADS,
)

@Composable
fun LibraryScreen(
    selectedTab: LibraryTab,
    playlists: List<PlaylistSummary>,
    favorites: List<Track>,
    localTracks: List<Track>,
    savedAlbums: List<AlbumRef>,
    savedArtists: List<ArtistRef>,
    history: List<Track>,
    downloads: List<DownloadItem>,
    currentTrackKey: String?,
    defaultSort: LibrarySortOrder = LibrarySortOrder.DEFAULT,
    onSelectTab: (LibraryTab) -> Unit,
    onQuickAdd: () -> Unit,
    onOpenLocalPlaylist: (Long) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onScanLocal: () -> Unit,
    onImportFile: () -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onPlayDownload: (DownloadItem) -> Unit,
    onRetryWaitingDownloads: () -> Unit = {},
    onImportSpotify: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extras = LocalAurenColors.current
    var filterQuery by remember { mutableStateOf("") }
    var sortOrder by remember(defaultSort) { mutableStateOf(defaultSort) }
    var showSortMenu by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(true) }

    val effectiveTab = if (selectedTab == LibraryTab.HISTORY) LibraryTab.PLAYLISTS else selectedTab
    val filteredPlaylists = remember(playlists, filterQuery, sortOrder) {
        LibraryFilters.filterAndSortPlaylists(playlists, filterQuery, sortOrder)
    }
    val filteredFavorites = remember(favorites, filterQuery, sortOrder) {
        LibraryFilters.filterAndSortTracks(favorites, filterQuery, sortOrder)
    }
    val filteredLocal = remember(localTracks, filterQuery, sortOrder) {
        LibraryFilters.filterAndSortTracks(localTracks, filterQuery, sortOrder)
    }
    val smartPlaylists = remember(history, favorites, localTracks) {
        LibraryFilters.buildSmartPlaylists(history, favorites, localTracks)
    }
    val filteredAlbums = remember(savedAlbums, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) savedAlbums else savedAlbums.filter {
            it.title.lowercase().contains(q) || it.artistName.lowercase().contains(q)
        }
    }
    val filteredArtists = remember(savedArtists, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) savedArtists else savedArtists.filter { it.name.lowercase().contains(q) }
    }

    val libHeaderBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Isolated scrolling backdrop layer (strictly non-recursive sibling)
        androidx.compose.runtime.CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides null,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(libHeaderBackdrop),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    extras.adaptive.vibrant.copy(alpha = 0.20f),
                                    extras.adaptive.complementary.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                                center = androidx.compose.ui.geometry.Offset(840f, 110f),
                                radius = 720f,
                            )
                        )
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .testTag("library_content_list"),
                    contentPadding = PaddingValues(top = 204.dp, bottom = 190.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
            when (effectiveTab) {
                LibraryTab.PLAYLISTS -> {
                    item(key = "spotify_import_banner") {
                        androidx.compose.material3.Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .border(
                                    width = 1.dp,
                                    color = com.auren.music.ui.components.SpotifyBorder,
                                    shape = RoundedCornerShape(20.dp),
                                )
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(onClick = onImportSpotify)
                                .testTag("library_import_spotify_card"),
                            shape = RoundedCornerShape(20.dp),
                            color = com.auren.music.ui.components.SpotifyBannerSurface,
                            tonalElevation = 0.dp,
                            shadowElevation = 4.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(com.auren.music.ui.components.SpotifyEmerald.copy(alpha = 0.16f))
                                        .border(
                                            1.dp,
                                            com.auren.music.ui.components.SpotifyEmerald.copy(alpha = 0.50f),
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LibraryMusic,
                                        contentDescription = null,
                                        tint = com.auren.music.ui.components.SpotifyEmerald,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Import from Spotify",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = Color.White,
                                    )
                                    Text(
                                        text = "Paste any public playlist link",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = com.auren.music.ui.components.SpotifyTextMuted,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .background(com.auren.music.ui.components.SpotifyEmerald),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Import",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = Color(0xFF06160C),
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (filteredPlaylists.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.LibraryMusic,
                                title = if (filterQuery.isNotBlank()) "No matching playlists" else "Your archive awaits",
                                subtitle = if (filterQuery.isNotBlank()) "Try a different filter term." else "Create a custom playlist, import from Spotify, or load a JSON backup.",
                                actionLabel = if (filterQuery.isBlank()) "Create playlist" else null,
                                onAction = if (filterQuery.isBlank()) onQuickAdd else null,
                            )
                        }
                    } else if (isGridView) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                filteredPlaylists.chunked(2).forEach { pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        pair.forEach { pl ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { pl.id.toLongOrNull()?.let(onOpenLocalPlaylist) },
                                            ) {
                                                AurenArtwork(
                                                    url = pl.artworkUrl,
                                                    contentDescription = pl.name,
                                                    cornerRadius = 16.dp,
                                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${pl.trackCount} tracks", style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredPlaylists, key = { "pl_${it.id}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { pl.id.toLongOrNull()?.let(onOpenLocalPlaylist) }
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AurenArtwork(pl.artworkUrl, pl.name, cornerRadius = 12.dp, modifier = Modifier.size(56.dp))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    Text("${pl.trackCount} tracks", style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                                }
                            }
                        }
                    }
                }

                LibraryTab.FAVORITES -> {
                    if (filteredFavorites.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.Favorite,
                                title = "No liked songs yet",
                                subtitle = "Tap the heart inside the player or any track menu to build your collection.",
                            )
                        }
                    } else {
                        items(filteredFavorites, key = { "fav_${it.compositeKey}" }) { tr ->
                            TrackListRow(
                                track = tr,
                                showProvider = true,
                                isPlayingNow = tr.compositeKey == currentTrackKey,
                                onClick = { onPlayTrack(tr, filteredFavorites) },
                                onMoreClick = { onTrackMore(tr) },
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }

                LibraryTab.LOCAL -> {
                    item {
                        LiquidGlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(22.dp),
                            style = GlassEffectStyle.CLEAR,
                            tintColor = Color.White,
                            tintAlpha = 0.04f,
                            baseAlpha = 0.18f,
                            elevated = false,
                            borderAlpha = 0.12f,
                            darkScrimAlpha = 0f,
                            enableBlur = true,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        "${filteredLocal.size} local tracks",
                                        style = MaterialTheme.typography.titleSmall.copy(shadow = AurenGlassTextShadow),
                                        color = Color.White,
                                    )
                                    Text(
                                        "Sorted by ${sortOrder.label}",
                                        style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                        color = Color.White.copy(alpha = 0.80f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (filteredLocal.isNotEmpty()) {
                                        GlassControlPill(
                                            selected = true,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .clickable {
                                                    val shuffled = filteredLocal.shuffled()
                                                    onPlayTrack(shuffled.first(), shuffled)
                                                }
                                                .testTag("local_shuffle_all"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                ShadowedGlassIcon(Icons.Filled.Shuffle, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                Text("Shuffle", style = MaterialTheme.typography.labelLarge.copy(shadow = AurenGlassTextShadow), color = Color.White)
                                            }
                                        }
                                    }
                                    GlassControlPill(
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clickable(onClick = onScanLocal)
                                            .testTag("local_scan_button"),
                                    ) {
                                        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                            Text("Scan", style = MaterialTheme.typography.labelLarge.copy(shadow = AurenGlassTextShadow), color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (filteredLocal.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.FolderOpen,
                                title = "No device audio indexed",
                                subtitle = "Scan your device or import a single song file for uninterrupted offline listening.",
                                actionLabel = "Import audio file",
                                onAction = onImportFile,
                            )
                        }
                    } else {
                        items(filteredLocal, key = { "loc_${it.compositeKey}" }) { tr ->
                            TrackListRow(
                                track = tr,
                                isPlayingNow = tr.compositeKey == currentTrackKey,
                                onClick = { onPlayTrack(tr, filteredLocal) },
                                onMoreClick = { onTrackMore(tr) },
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }

                LibraryTab.ALBUMS -> {
                    if (filteredAlbums.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.Album,
                                title = "No saved albums",
                                subtitle = "Save albums from discovery or search to pin them in your collection.",
                            )
                        }
                    } else if (isGridView) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                filteredAlbums.chunked(2).forEach { pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        pair.forEach { album ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { onOpenAlbum(album) },
                                            ) {
                                                AurenArtwork(album.artworkUrl, album.title, cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                                                Spacer(Modifier.height(8.dp))
                                                Text(album.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(album.artistName, style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary, maxLines = 1)
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredAlbums, key = { "sa_${it.id}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenAlbum(album) }
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AurenArtwork(album.artworkUrl, album.title, cornerRadius = 10.dp, modifier = Modifier.size(54.dp))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(album.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    Text(album.artistName, style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                                }
                            }
                        }
                    }
                }

                LibraryTab.ARTISTS -> {
                    if (filteredArtists.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.Person,
                                title = "No followed artists",
                                subtitle = "Follow artists to keep their discographies close at hand.",
                            )
                        }
                    } else if (isGridView) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                filteredArtists.chunked(2).forEach { pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        pair.forEach { artist ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { onOpenArtist(artist) },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                AurenArtwork(artist.artworkUrl, artist.name, isCircular = true, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                                                Spacer(Modifier.height(8.dp))
                                                Text(artist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredArtists, key = { "sar_${it.id}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenArtist(artist) }
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AurenArtwork(artist.artworkUrl, artist.name, isCircular = true, modifier = Modifier.size(54.dp))
                                Spacer(Modifier.width(14.dp))
                                Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            }
                        }
                    }
                }

                LibraryTab.DOWNLOADS -> {
                    if (downloads.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.DownloadDone,
                                title = "No downloads yet",
                                subtitle = "Download any song, album, or playlist for offline listening with cover art and synced lyrics.",
                            )
                        }
                    } else {
                        val waitingCount = downloads.count { it.state == DownloadState.WAITING_WIFI }
                        if (waitingCount > 0) {
                            item(key = "dl_waiting_action") {
                                LiquidGlassSurface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    style = GlassEffectStyle.CLEAR,
                                    tintColor = Color.White,
                                    tintAlpha = 0.04f,
                                    baseAlpha = 0.18f,
                                    elevated = false,
                                    borderAlpha = 0.12f,
                                    darkScrimAlpha = 0f,
                                    enableBlur = true,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Waiting for Wi-Fi",
                                            style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                            color = Color.White.copy(alpha = 0.90f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onRetryWaitingDownloads,
                                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                            modifier = Modifier.testTag("downloads_retry_waiting_button"),
                                        ) {
                                            Text("Retry", style = MaterialTheme.typography.labelLarge.copy(shadow = AurenGlassTextShadow))
                                        }
                                    }
                                }
                            }
                        }
                        items(downloads, key = { "dl_${it.trackCompositeKey}" }) { dl ->
                            DownloadRow(
                                item = dl,
                                onPlay = { onPlayDownload(dl) },
                                onPause = { onPauseDownload(dl.trackCompositeKey) },
                                onResume = { onResumeDownload(dl.trackCompositeKey) },
                                onRetry = { onRetryDownload(dl.trackCompositeKey) },
                                onDelete = { onDeleteDownload(dl.trackCompositeKey) },
                            )
                        }
                    }
                }

                LibraryTab.HISTORY -> Unit // Handled by dedicated 4th primary tab
            }
                }
            }
        }

        // Pinned floating Liquid Glass Library header sampling live scrolling cards behind it
        androidx.compose.runtime.CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides libHeaderBackdrop,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Library",
                        style = AurenEditorialType.serifHero,
                        color = AurenTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    GlassContainer(
                        spacing = 2.dp,
                        elevated = false,
                        contentPaddingHorizontal = 2.dp,
                        contentPaddingVertical = 0.dp,
                    ) {
                        if (effectiveTab == LibraryTab.PLAYLISTS || effectiveTab == LibraryTab.ALBUMS || effectiveTab == LibraryTab.ARTISTS) {
                            IconButton(
                                onClick = { isGridView = !isGridView },
                                modifier = Modifier.testTag("library_view_toggle"),
                            ) {
                                ShadowedGlassIcon(
                                    imageVector = if (isGridView) Icons.Filled.ViewList else Icons.Filled.GridView,
                                    contentDescription = stringResource(if (isGridView) R.string.cd_list_view else R.string.cd_grid_view),
                                    tint = AurenTextSecondary,
                                )
                            }
                        }
                        IconButton(
                            onClick = onQuickAdd,
                            modifier = Modifier.testTag("library_quick_add"),
                        ) {
                            ShadowedGlassIcon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_quick_add), tint = AurenTextPrimary)
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(libraryDisplayTabs) { tab ->
                        val selected = tab == effectiveTab
                        GlassControlPill(
                            selected = selected,
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onSelectTab(tab) }
                                .testTag("lib_tab_${tab.name.lowercase()}"),
                        ) {
                            Text(
                                tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) AurenTextPrimary else AurenTextSecondary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LiquidGlassSurface(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(25.dp),
                        style = GlassEffectStyle.CLEAR,
                        isInteractive = true,
                        tintColor = Color.White,
                        tintAlpha = 0.04f,
                        baseAlpha = 0.18f,
                        elevated = false,
                        borderAlpha = 0.12f,
                        darkScrimAlpha = 0f,
                        enableBlur = true,
                    ) {
                        TextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                            placeholder = {
                                Text(
                                    "Filter ${effectiveTab.label.lowercase()}",
                                    style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                    color = AurenTextMuted,
                                )
                            },
                            leadingIcon = {
                                ShadowedGlassIcon(Icons.Filled.Search, null, tint = AurenTextMuted, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (filterQuery.isNotEmpty()) {
                                    IconButton(onClick = { filterQuery = "" }) {
                                        ShadowedGlassIcon(Icons.Filled.Close, stringResource(R.string.cd_clear_search), tint = AurenTextSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = extras.adaptive.vibrant,
                                focusedTextColor = AurenTextPrimary,
                                unfocusedTextColor = AurenTextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("library_search_input"),
                        )
                    }
                    if (effectiveTab != LibraryTab.DOWNLOADS) {
                        Box {
                            GlassControlPill(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { showSortMenu = true }
                                    .testTag("library_sort_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Sort, null, tint = extras.adaptive.vibrant, modifier = Modifier.size(17.dp))
                                    Text("Sort", style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary)
                                }
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                modifier = Modifier.background(Color(0xFF1A1A1F)),
                            ) {
                                LibrarySortOrder.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                opt.label,
                                                color = if (opt == sortOrder) extras.adaptive.vibrant else AurenTextPrimary,
                                            )
                                        },
                                        onClick = {
                                            sortOrder = opt
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPlaylistsGrid(
    playlists: List<SmartPlaylist>,
    onPlaySmart: (SmartPlaylist) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        playlists.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { sp ->
                    val (tint, icon) = when (sp.kind) {
                        SmartPlaylistKind.MOST_PLAYED -> Color(0xFFC29A76) to Icons.Filled.LocalFireDepartment
                        SmartPlaylistKind.RECENTLY_PLAYED -> Color(0xFF7FA3C2) to Icons.Filled.History
                        SmartPlaylistKind.FAVORITES_MIX -> Color(0xFFC28296) to Icons.Filled.Favorite
                        SmartPlaylistKind.OFFLINE_LOCAL -> Color(0xFF78B899) to Icons.Filled.FolderOpen
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(tint.copy(alpha = 0.22f), Color(0xFF141418))
                                )
                            )
                            .border(0.75.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                            .clickable { onPlaySmart(sp) }
                            .padding(14.dp)
                            .testTag("smart_playlist_${sp.kind.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(sp.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = AurenTextPrimary, maxLines = 1)
                            Text("${sp.tracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(tint.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val extras = LocalAurenColors.current
    val pct = if (item.totalBytes > 0L) (item.bytesDownloaded.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clickable(enabled = item.state == DownloadState.COMPLETED, onClick = onPlay),
        shape = RoundedCornerShape(20.dp),
        style = GlassEffectStyle.CLEAR,
        isInteractive = item.state == DownloadState.COMPLETED,
        tintColor = Color.White,
        tintAlpha = 0.04f,
        baseAlpha = 0.18f,
        elevated = false,
        borderAlpha = 0.12f,
        darkScrimAlpha = 0f,
        enableBlur = true,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AurenArtwork(item.artworkUrl, item.title, cornerRadius = 12.dp, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall.copy(shadow = AurenGlassTextShadow),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val statusText = when (item.state) {
                        DownloadState.WAITING_WIFI -> item.errorMessage ?: "Waiting for Wi-Fi"
                        DownloadState.QUEUED -> "Queued"
                        DownloadState.COMPLETED -> item.artist
                        else -> item.errorMessage ?: "${item.artist} • ${item.state.name.lowercase().replaceFirstChar { it.uppercase() }}"
                    }
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                        color = when (item.state) {
                            DownloadState.FAILED, DownloadState.WAITING_WIFI -> extras.warning
                            else -> Color.White.copy(alpha = 0.78f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (item.state) {
                    DownloadState.DOWNLOADING -> IconButton(onClick = onPause) {
                        ShadowedGlassIcon(Icons.Filled.Pause, "Pause download", tint = Color.White)
                    }
                    DownloadState.PAUSED -> IconButton(onClick = onResume) {
                        ShadowedGlassIcon(Icons.Filled.PlayArrow, "Resume download", tint = Color.White)
                    }
                    DownloadState.WAITING_WIFI -> IconButton(onClick = onRetry) {
                        ShadowedGlassIcon(Icons.Filled.WifiOff, "Waiting for Wi-Fi — tap to retry", tint = extras.warning)
                    }
                    DownloadState.FAILED, DownloadState.CANCELLED -> IconButton(onClick = onRetry) {
                        ShadowedGlassIcon(Icons.Filled.Refresh, "Retry download", tint = extras.adaptive.vibrant)
                    }
                    DownloadState.COMPLETED, DownloadState.QUEUED -> Unit
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("download_delete_button")) {
                    ShadowedGlassIcon(Icons.Filled.DeleteOutline, "Remove download", tint = Color.White.copy(alpha = 0.82f))
                }
            }
            if (item.state == DownloadState.DOWNLOADING || item.state == DownloadState.PAUSED) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    color = extras.adaptive.vibrant,
                    trackColor = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                )
            }
        }
    }
}
