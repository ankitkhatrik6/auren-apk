package com.auren.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.auren.music.R
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.Track
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.EmptyStatePanel
import com.auren.music.ui.components.ErrorRetryBanner
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.SkeletonCardRow
import com.auren.music.ui.components.SkeletonTrackList
import com.auren.music.ui.components.TrackListRow
import com.auren.music.ui.components.aurenPressScale
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.viewmodel.HomeFilterChip
import com.auren.music.ui.viewmodel.HomeUiState
import java.util.Calendar

@Composable
fun HomeScreen(
    state: HomeUiState,
    recentTracks: List<Track>,
    localTracks: List<Track>,
    currentTrackKey: String?,
    isPlaying: Boolean = false,
    onSelectChip: (HomeFilterChip) -> Unit,
    onRefresh: () -> Unit,
    onQuickAddClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onScanLocal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalAurenColors.current
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            in 18..22 -> "Good evening"
            else -> "Late night"
        }
    }

    val filteredSections = remember(state.sections, state.selectedChip) {
        val selected = when (state.selectedChip) {
            HomeFilterChip.ALL -> state.sections
            HomeFilterChip.DISCOVER -> state.sections.filter {
                !it.id.startsWith("local_") && it.id != "recently_played"
            }
            HomeFilterChip.CHARTS -> state.sections.filter {
                it.title.contains("chart", true) ||
                    it.title.contains("trend", true) ||
                    it.title.contains("top", true) ||
                    it.title.contains("popular", true) ||
                    it.id.contains("trending") ||
                    it.id.contains("chart")
            }.ifEmpty { state.sections.take(3) }
            HomeFilterChip.LOCAL -> state.sections.filter { it.id.startsWith("local_") }
        }
        selected.distinctBy { it.id }
    }

    val quickResumeTracks = remember(recentTracks, localTracks, state.selectedChip) {
        when (state.selectedChip) {
            HomeFilterChip.LOCAL -> localTracks.take(6)
            HomeFilterChip.CHARTS -> emptyList()
            else -> (recentTracks + localTracks).distinctBy { it.compositeKey }.take(6)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Restrained top ambient bloom tied to the active album artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            extras.adaptive.backgroundCompatible.copy(alpha = 0.65f),
                            extras.adaptive.dominant.copy(alpha = 0.08f),
                            Color.Transparent,
                        )
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .testTag("home_feed_list"),
            contentPadding = PaddingValues(top = 10.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            // Editorial masthead & wordmark
            item(key = "header") {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AurenWordmark(
                            accentColor = extras.adaptive.vibrant,
                            isPlaying = isPlaying,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onQuickAddClick,
                                modifier = Modifier.testTag("home_quick_add_button"),
                            ) {
                                GlassControlPill(modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = stringResource(R.string.cd_quick_add),
                                        tint = AurenTextPrimary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onSettingsClick,
                                modifier = Modifier.testTag("home_settings_button"),
                            ) {
                                GlassControlPill(modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        Icons.Filled.Settings,
                                        contentDescription = stringResource(R.string.cd_settings),
                                        tint = AurenTextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = greeting,
                        style = AurenEditorialType.serifHero,
                        color = AurenTextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (recentTracks.isNotEmpty()) {
                            "Curated from your quiet hours and new discoveries"
                        } else {
                            "An editorial sanctuary for music and local audio"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AurenTextSecondary,
                    )
                }
            }

            // Minimal glass filter pills
            item(key = "filter_pills") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(HomeFilterChip.entries) { chip ->
                        val selected = chip == state.selectedChip
                        val interaction = remember { MutableInteractionSource() }
                        GlassControlPill(
                            selected = selected,
                            modifier = Modifier
                                .height(48.dp)
                                .aurenPressScale(interaction)
                                .clickable(interactionSource = interaction, indication = null) {
                                    onSelectChip(chip)
                                }
                                .testTag("home_chip_${chip.name.lowercase()}"),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) AurenTextPrimary else AurenTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Compact 2x3 quick-resume grid when recent/local tracks exist
            if (quickResumeTracks.isNotEmpty()) {
                item(key = "quick_resume_grid") {
                    QuickResumeGrid(
                        tracks = quickResumeTracks,
                        currentTrackKey = currentTrackKey,
                        onPlay = { tr -> onPlayTrack(tr, quickResumeTracks) },
                    )
                }
            }

            // Error / offline banner
            if (state.errorMessage != null && state.selectedChip != HomeFilterChip.LOCAL) {
                item(key = "error_banner") {
                    ErrorRetryBanner(
                        message = state.errorMessage,
                        onRetry = onRefresh,
                    )
                }
            }

            // Shimmer skeleton loading
            if (state.isLoading && state.sections.isEmpty()) {
                item(key = "loading_skeleton") {
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        SkeletonCardRow(count = 3)
                        SkeletonTrackList(count = 5)
                    }
                }
            }

            // Empty Local Audio state
            if (state.selectedChip == HomeFilterChip.LOCAL && filteredSections.isEmpty() && localTracks.isEmpty()) {
                item(key = "empty_local") {
                    EmptyStatePanel(
                        icon = Icons.Filled.FolderOpen,
                        title = "No local tracks yet",
                        subtitle = "Scan your device storage or pick a folder to enjoy lossless offline playback.",
                        actionLabel = "Scan local audio",
                        onAction = onScanLocal,
                    )
                }
            }

            // Editorial mixed-layout sections
            itemsIndexed(filteredSections, key = { _, s -> s.id }) { secIdx, section ->
                val sectionTracks = remember(section.items) {
                    section.items.mapNotNull { (it as? HomeCardItem.TrackItem)?.track }
                }
                Box(modifier = Modifier.animateItem()) {
                    when {
                        section.isSpotlight && section.items.isNotEmpty() -> {
                            EditorialSpotlightCard(
                                item = section.items.first(),
                                onPlayTrack = { tr -> onPlayTrack(tr, if (sectionTracks.isNotEmpty()) sectionTracks else listOf(tr)) },
                                onOpenAlbum = onOpenAlbum,
                                onOpenArtist = onOpenArtist,
                                onOpenPlaylist = onOpenPlaylist,
                            )
                        }
                        section.isListStyle && sectionTracks.isNotEmpty() -> {
                            EditorialNumberedListSection(
                                section = section,
                                tracks = sectionTracks.take(5),
                                currentTrackKey = currentTrackKey,
                                onPlayTrack = { tr -> onPlayTrack(tr, sectionTracks) },
                                onTrackMore = onTrackMore,
                            )
                        }
                        section.items.size >= 4 && secIdx % 4 == 2 && section.items.all { it is HomeCardItem.AlbumItem || it is HomeCardItem.PlaylistItem } -> {
                            EditorialPairGridSection(
                                section = section,
                                onOpenAlbum = onOpenAlbum,
                                onOpenPlaylist = onOpenPlaylist,
                            )
                        }
                        else -> {
                            EditorialCarouselSection(
                                section = section,
                                sectionTracks = sectionTracks,
                                onPlayTrack = { tr -> onPlayTrack(tr, sectionTracks.ifEmpty { listOf(tr) }) },
                                onOpenAlbum = onOpenAlbum,
                                onOpenArtist = onOpenArtist,
                                onOpenPlaylist = onOpenPlaylist,
                            )
                        }
                    }
                }
            }

            // Subtle refresh footer
            if (!state.isLoading && state.sections.isNotEmpty()) {
                item(key = "refresh_footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassControlPill(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable(onClick = onRefresh)
                                .testTag("home_refresh_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Refresh, null, tint = AurenTextSecondary, modifier = Modifier.size(16.dp))
                                Text("Refresh feed", style = MaterialTheme.typography.labelLarge, color = AurenTextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickResumeGrid(
    tracks: List<Track>,
    currentTrackKey: String?,
    onPlay: (Track) -> Unit,
) {
    val extras = LocalAurenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Jump back in",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
            color = AurenTextSecondary,
        )
        tracks.chunked(2).forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEachIndexed { colIdx, track ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val isActive = track.compositeKey == currentTrackKey
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .aurenPressScale(interaction, 0.97f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isActive) extras.adaptive.vibrant.copy(alpha = 0.16f)
                                else Color(0xFF141418)
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (isActive) extras.adaptive.vibrant.copy(alpha = 0.55f)
                                else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable(interactionSource = interaction, indication = null) {
                                onPlay(track)
                            }
                            .testTag("quick_resume_$globalIdx"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AurenArtwork(
                            url = track.artworkUrl,
                            contentDescription = track.title,
                            cornerRadius = 10.dp,
                            targetSizePx = 240,
                            modifier = Modifier.size(56.dp),
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isActive) extras.adaptive.vibrant else AurenTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EditorialSpotlightCard(
    item: HomeCardItem,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
) {
    val extras = LocalAurenColors.current
    val (title, subtitle, artworkUrl, badge) = when (item) {
        is HomeCardItem.TrackItem -> listOf(item.track.title, item.track.artist, item.track.artworkUrl, "Featured Track")
        is HomeCardItem.AlbumItem -> listOf(item.album.title, item.album.artistName, item.album.artworkUrl, "Featured Album")
        is HomeCardItem.ArtistItem -> listOf(item.artist.name, "Artist spotlight", item.artist.artworkUrl, "Featured Artist")
        is HomeCardItem.PlaylistItem -> listOf(item.playlist.name, item.playlist.creator ?: "Curated playlist", item.playlist.artworkUrl, "Editorial Mix")
    }
    val onOpen = {
        when (item) {
            is HomeCardItem.TrackItem -> onPlayTrack(item.track)
            is HomeCardItem.AlbumItem -> onOpenAlbum(item.album)
            is HomeCardItem.ArtistItem -> onOpenArtist(item.artist)
            is HomeCardItem.PlaylistItem -> onOpenPlaylist(item.playlist)
        }
    }

    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(272.dp)
            .aurenPressScale(interaction, 0.985f)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF151519))
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onOpen)
            .testTag("home_spotlight_card"),
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AurenArtwork(
                url = artworkUrl,
                contentDescription = title,
                cornerRadius = 26.dp,
                targetSizePx = 720,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.40f to Color(0x55080808),
                        1.0f to Color(0xE8080808),
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            Text(
                text = badge ?: "Featured",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                color = extras.adaptive.vibrant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title ?: "",
                style = AurenEditorialType.serifHeadline,
                color = AurenTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = subtitle ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AurenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = onOpen,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AurenTextPrimary,
                        contentColor = Color(0xFF0A0A0B),
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun EditorialSectionHeader(title: String, subtitle: String?) {
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
            text = title,
            style = AurenEditorialType.serifSection,
            color = AurenTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextSecondary,
            )
        }
    }
}

@Composable
private fun EditorialNumberedListSection(
    section: HomeSection,
    tracks: List<Track>,
    currentTrackKey: String?,
    onPlayTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorialSectionHeader(section.title, section.subtitle)
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            tracks.forEachIndexed { idx, track ->
                TrackListRow(
                    track = track,
                    leadingIndex = idx + 1,
                    isPlayingNow = track.compositeKey == currentTrackKey,
                    onClick = { onPlayTrack(track) },
                    onMoreClick = { onTrackMore(track) },
                )
            }
        }
    }
}

@Composable
private fun EditorialPairGridSection(
    section: HomeSection,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditorialSectionHeader(section.title, section.subtitle)
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            section.items.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { item ->
                        EditorialSquareCard(
                            item = item,
                            modifier = Modifier.weight(1f),
                            onPlayTrack = {},
                            onOpenAlbum = onOpenAlbum,
                            onOpenArtist = {},
                            onOpenPlaylist = onOpenPlaylist,
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EditorialCarouselSection(
    section: HomeSection,
    sectionTracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
) {
    val uniqueItems = remember(section.items) {
        section.items.distinctBy { homeCardStableKey(it) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditorialSectionHeader(section.title, section.subtitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(uniqueItems, key = { homeCardStableKey(it) }) { item ->
                EditorialSquareCard(
                    item = item,
                    modifier = Modifier.width(152.dp),
                    onPlayTrack = onPlayTrack,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenPlaylist,
                )
            }
        }
    }
}

private fun homeCardStableKey(item: HomeCardItem): String = when (item) {
    is HomeCardItem.TrackItem -> "tr_${item.track.compositeKey}"
    is HomeCardItem.AlbumItem -> "al_${item.album.providerId.key}_${item.album.id}"
    is HomeCardItem.ArtistItem -> "ar_${item.artist.providerId.key}_${item.artist.id}"
    is HomeCardItem.PlaylistItem -> "pl_${item.playlist.providerId.key}_${item.playlist.id}"
}

@Composable
private fun EditorialSquareCard(
    item: HomeCardItem,
    modifier: Modifier = Modifier,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
) {
    val isArtist = item is HomeCardItem.ArtistItem
    val title = when (item) {
        is HomeCardItem.TrackItem -> item.track.title
        is HomeCardItem.AlbumItem -> item.album.title
        is HomeCardItem.ArtistItem -> item.artist.name
        is HomeCardItem.PlaylistItem -> item.playlist.name
    }
    val subtitle = when (item) {
        is HomeCardItem.TrackItem -> item.track.artist
        is HomeCardItem.AlbumItem -> item.album.artistName
        is HomeCardItem.ArtistItem -> "Artist"
        is HomeCardItem.PlaylistItem -> item.playlist.creator ?: "Playlist"
    }
    val art = when (item) {
        is HomeCardItem.TrackItem -> item.track.artworkUrl
        is HomeCardItem.AlbumItem -> item.album.artworkUrl
        is HomeCardItem.ArtistItem -> item.artist.artworkUrl
        is HomeCardItem.PlaylistItem -> item.playlist.artworkUrl
    }
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .aurenPressScale(interaction, 0.96f)
            .clickable(interactionSource = interaction, indication = null) {
                when (item) {
                    is HomeCardItem.TrackItem -> onPlayTrack(item.track)
                    is HomeCardItem.AlbumItem -> onOpenAlbum(item.album)
                    is HomeCardItem.ArtistItem -> onOpenArtist(item.artist)
                    is HomeCardItem.PlaylistItem -> onOpenPlaylist(item.playlist)
                }
            },
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        AurenArtwork(
            url = art,
            contentDescription = title,
            cornerRadius = 16.dp,
            isCircular = isArtist,
            targetSizePx = 360,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Spacer(Modifier.height(9.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = AurenTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = AurenTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
