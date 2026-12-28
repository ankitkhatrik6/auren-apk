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
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import com.auren.music.ui.components.AurenGlassTextShadow
import com.auren.music.ui.components.GlassContainer
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.ShadowedGlassIcon
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.components.SkeletonCardRow
import com.auren.music.ui.components.SkeletonTrackList
import com.auren.music.ui.components.TrackListRow
import com.auren.music.ui.components.aurenPressScale
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.viewmodel.HomeUiState
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    recentTracks: List<Track>,
    favoriteTracks: List<Track>,
    currentTrackKey: String?,
    isPlaying: Boolean = false,
    isJourneyActive: Boolean = false,
    onRefresh: () -> Unit,
    onQuickAddClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onJourneyClick: () -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalAurenColors.current
    val pullState = rememberPullToRefreshState()
    val (greeting, sweetMessage) = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning" to "Hope today treats you gently — press play whenever you're ready"
            in 12..17 -> "Good afternoon" to "Take a little breather. Your favorite songs are right here"
            in 18..22 -> "Good evening" to "Unwind softly — you deserve a quiet moment with good music"
            else -> "Late night" to "Still up? Let's keep the night calm and warm together"
        }
    }

    val filteredSections = remember(state.isOffline, state.sections, state.offlineSections) {
        if (state.isOffline) {
            state.offlineSections
        } else {
            state.sections
                .filterNot { it.id == "local_library" || it.id.startsWith("local_") }
                .distinctBy { it.id }
        }
    }

    // 3x3 Speed Dial: strictly downloaded + local when offline; favorites/recents/feed when online
    val speedDialTracks = remember(state.isOffline, state.offlineTracks, favoriteTracks, recentTracks, state.sections) {
        if (state.isOffline) {
            state.offlineTracks.take(9)
        } else {
            val fallbackTracks = state.sections.flatMap { s ->
                s.items.mapNotNull { (it as? HomeCardItem.TrackItem)?.track }
            }
            (favoriteTracks + recentTracks + fallbackTracks)
                .distinctBy { it.compositeKey }
                .take(9)
        }
    }

    val homeHeaderBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Isolated scrolling backdrop layer (strictly non-recursive sibling for floating masthead glass)
        androidx.compose.runtime.CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides null,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(homeHeaderBackdrop),
            ) {
                // Luminous ambient aurora blooms tied to active album artwork so glass catches vivid light
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    extras.adaptive.backgroundCompatible.copy(alpha = 0.82f),
                                    extras.adaptive.dominant.copy(alpha = 0.14f),
                                    Color.Transparent,
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    extras.adaptive.vibrant.copy(alpha = 0.24f),
                                    extras.adaptive.complementary.copy(alpha = 0.10f),
                                    Color.Transparent,
                                ),
                                center = androidx.compose.ui.geometry.Offset(920f, 120f),
                                radius = 760f,
                            )
                        )
                )

                PullToRefreshBox(
                    isRefreshing = state.isRefreshing && state.sections.isNotEmpty(),
                    onRefresh = onRefresh,
                    state = pullState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = state.isRefreshing && state.sections.isNotEmpty(),
                            containerColor = Color(0xFF1A1A20),
                            color = extras.adaptive.vibrant,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(top = 62.dp),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .testTag("home_feed_list"),
                        contentPadding = PaddingValues(top = 74.dp, bottom = 190.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                        // Editorial greeting below the pinned floating glass masthead
                        item(key = "header") {
                            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = greeting,
                        style = AurenEditorialType.serifHero,
                        color = AurenTextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = sweetMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AurenTextSecondary,
                    )
                }
            }

            // Offline mode banner — clear Liquid Glass card explaining local & downloaded playback
            if (state.isOffline) {
                item(key = "offline_banner") {
                    LiquidGlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .testTag("home_offline_banner"),
                        shape = RoundedCornerShape(20.dp),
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
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                ShadowedGlassIcon(
                                    imageVector = Icons.Filled.WifiOff,
                                    contentDescription = "Offline mode",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "You're offline",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        shadow = AurenGlassTextShadow,
                                    ),
                                    color = Color.White,
                                )
                                Text(
                                    text = "Listen to your downloaded and local songs",
                                    style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                    color = Color.White.copy(alpha = 0.80f),
                                )
                            }
                        }
                    }
                }
            }

            // 3x3 Speed Dial square grid (downloaded + local when offline; favorites + recents + discovery when online)
            if (speedDialTracks.isNotEmpty()) {
                item(key = "speed_dial_grid") {
                    SpeedDialGrid(
                        tracks = speedDialTracks,
                        currentTrackKey = currentTrackKey,
                        onPlay = { tr -> onPlayTrack(tr, speedDialTracks) },
                        onLongPress = onTrackMore,
                    )
                }
            }

            // Empty state when offline with zero downloaded or local audio
            if (state.isOffline && filteredSections.isEmpty()) {
                item(key = "offline_empty_state") {
                    EmptyStatePanel(
                        icon = Icons.Filled.WifiOff,
                        title = "No offline songs yet",
                        subtitle = "Download songs or scan your device library in Library to listen without internet.",
                    )
                }
            }

            // Error banner (only when online)
            if (!state.isOffline && state.errorMessage != null) {
                item(key = "error_banner") {
                    ErrorRetryBanner(
                        message = state.errorMessage,
                        onRetry = onRefresh,
                    )
                }
            }

            // Shimmer skeleton loading (only when online)
            if (!state.isOffline && state.isLoading && state.sections.isEmpty()) {
                item(key = "loading_skeleton") {
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        SkeletonCardRow(count = 3)
                        SkeletonTrackList(count = 5)
                    }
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
                                tracks = if (state.isOffline) sectionTracks else sectionTracks.take(5),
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

            }
                }
            }
        }

        // Pinned Floating Masthead sampling live scrolling Home feed behind its crystal-clear GlassContainer
        androidx.compose.runtime.CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides homeHeaderBackdrop,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AurenWordmark(
                    accentColor = extras.adaptive.vibrant,
                    isPlaying = isPlaying,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassControlPill(
                        selected = isJourneyActive,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(onClick = onJourneyClick)
                            .testTag("home_journey_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.Navigation,
                                contentDescription = stringResource(R.string.cd_open_journey),
                                tint = if (isJourneyActive) Color(0xFFC93A56) else AurenTextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.journey_label),
                                style = MaterialTheme.typography.labelLarge.copy(shadow = AurenGlassTextShadow),
                                color = AurenTextPrimary,
                                maxLines = 1,
                            )
                            if (isJourneyActive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFC93A56)),
                                )
                            }
                        }
                    }
                    GlassContainer(
                        spacing = 2.dp,
                        elevated = false,
                        contentPaddingHorizontal = 2.dp,
                        contentPaddingVertical = 0.dp,
                    ) {
                        IconButton(
                            onClick = onQuickAddClick,
                            modifier = Modifier.testTag("home_quick_add_button"),
                        ) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_quick_add),
                                tint = AurenTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier.testTag("home_settings_button"),
                        ) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = AurenTextPrimary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialGrid(
    tracks: List<Track>,
    currentTrackKey: String?,
    onPlay: (Track) -> Unit,
    onLongPress: (Track) -> Unit,
) {
    val extras = LocalAurenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SPEED DIAL",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AurenTextSecondary,
            )
            Text(
                text = "Tap to play",
                style = MaterialTheme.typography.labelSmall,
                color = AurenTextSecondary.copy(alpha = 0.7f),
            )
        }
        tracks.chunked(3).forEachIndexed { rowIdx, rowTracks ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowTracks.forEachIndexed { colIdx, track ->
                    val globalIdx = rowIdx * 3 + colIdx
                    val isActive = track.compositeKey == currentTrackKey
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .aurenPressScale(interaction, 0.96f)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (isActive) 1.5.dp else 0.7.dp,
                                color = if (isActive) extras.adaptive.vibrant else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable(interactionSource = interaction, indication = null) {
                                onPlay(track)
                            }
                            .testTag("speed_dial_$globalIdx"),
                    ) {
                        AurenArtwork(
                            url = track.artworkUrl ?: track.localUri,
                            contentDescription = track.title,
                            cornerRadius = 16.dp,
                            targetSizePx = 320,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Subtle bottom scrim for crisp readable title
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))
                                    )
                                )
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (isActive) extras.adaptive.vibrant else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(extras.adaptive.vibrant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Playing",
                                    tint = Color(0xFF0A0A0B),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
                repeat(3 - rowTracks.size) {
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
