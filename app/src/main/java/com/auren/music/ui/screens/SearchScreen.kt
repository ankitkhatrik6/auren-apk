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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.R
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.BrowseCategories
import com.auren.music.domain.model.BrowseCategory
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.Track
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.EmptyStatePanel
import com.auren.music.ui.components.ErrorRetryBanner
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.components.AurenGlassTextShadow
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.ShadowedGlassIcon
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.components.SkeletonTrackList
import com.auren.music.ui.components.TrackListRow
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.viewmodel.SearchUiState

@Composable
fun SearchScreen(
    state: SearchUiState,
    recentSearches: List<String>,
    categoryCovers: Map<String, List<String>>,
    currentTrackKey: String?,
    onQueryChange: (String) -> Unit,
    onSubmit: (String?) -> Unit,
    onSelectFilter: (SearchFilter) -> Unit,
    onOpenCategory: (BrowseCategory) -> Unit,
    onRequestCategoryCovers: (BrowseCategory) -> Unit,
    onClearSearch: () -> Unit,
    onClearSearchHistory: () -> Unit = {},
    onLoadMore: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val extras = LocalAurenColors.current

    val showFilters = state.hasSearched || state.query.isNotBlank()
    val searchHeaderBackdrop = rememberLiquidGlassBackdropState()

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
                    .liquidGlassBackdropSource(searchHeaderBackdrop),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    extras.adaptive.vibrant.copy(alpha = 0.20f),
                                    extras.adaptive.complementary.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                                center = androidx.compose.ui.geometry.Offset(320f, 100f),
                                radius = 720f,
                            )
                        )
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .testTag("search_results_list"),
                    contentPadding = PaddingValues(
                        top = if (showFilters) 196.dp else 138.dp,
                        bottom = 190.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.errorMessage != null) {
                item {
                    ErrorRetryBanner(
                        message = state.errorMessage,
                        onRetry = {
                            val cat = state.activeCategory
                            if (cat != null) onOpenCategory(cat) else onSubmit(null)
                        },
                    )
                }
            }

            // Live query suggestions while typing
            if (!state.hasSearched && state.suggestions.isNotEmpty()) {
                items(state.suggestions) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                keyboard?.hide()
                                onSubmit(suggestion)
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, null, tint = AurenTextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(suggestion, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.NorthWest, null, tint = AurenTextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Skeleton loading while searching
            if (state.isLoading) {
                item { SkeletonTrackList(count = 7) }
            }

            // Search results
            if (state.hasSearched && !state.isLoading) {
                val res = state.results
                if (res.isEmpty && state.errorMessage == null) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Filled.SearchOff,
                            title = "No matches found",
                            subtitle = "Try another keyword, artist name, or switch the filter above.",
                        )
                    }
                }
                if (res.tracks.isNotEmpty()) {
                    item {
                        Text(
                            "Songs",
                            style = AurenEditorialType.serifSection,
                            color = AurenTextPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    items(res.tracks, key = { "tr_${it.compositeKey}" }) { track ->
                        TrackListRow(
                            track = track,
                            showProvider = true,
                            isPlayingNow = track.compositeKey == currentTrackKey,
                            onClick = { onPlayTrack(track, res.tracks) },
                            onMoreClick = { onTrackMore(track) },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
                if (res.artists.isNotEmpty()) {
                    item {
                        Text(
                            "Artists",
                            style = AurenEditorialType.serifSection,
                            color = AurenTextPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    items(res.artists, key = { "ar_${it.providerId}:${it.id}" }) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenArtist(artist) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AurenArtwork(artist.artworkUrl, artist.name, isCircular = true, modifier = Modifier.size(52.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text("Artist", style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                            }
                        }
                    }
                }
                if (res.albums.isNotEmpty()) {
                    item {
                        Text(
                            "Albums",
                            style = AurenEditorialType.serifSection,
                            color = AurenTextPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    items(res.albums, key = { "al_${it.providerId}:${it.id}" }) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAlbum(album) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AurenArtwork(album.artworkUrl, album.title, cornerRadius = 10.dp, modifier = Modifier.size(52.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(album.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    listOfNotNull(album.artistName, album.year).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AurenTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                if (res.playlists.isNotEmpty()) {
                    item {
                        Text(
                            "Playlists",
                            style = AurenEditorialType.serifSection,
                            color = AurenTextPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    items(res.playlists, key = { "pl_${it.providerId}:${it.id}" }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPlaylist(pl) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AurenArtwork(pl.artworkUrl, pl.name, cornerRadius = 10.dp, modifier = Modifier.size(52.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(pl.creator ?: "Playlist", style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                            }
                        }
                    }
                }
                if (res.continuation != null) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassControlPill(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable(enabled = !state.isLoadingMore, onClick = onLoadMore),
                            ) {
                                Box(Modifier.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                                    if (state.isLoadingMore) {
                                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = extras.adaptive.vibrant)
                                    } else {
                                        Text("Load more", style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent searches + curated Moods & Genres browse showcase
            if (!state.hasSearched && state.suggestions.isEmpty() && state.query.isBlank()) {
                if (recentSearches.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Recent",
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                                    color = AurenTextSecondary,
                                )
                                Box(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onClearSearchHistory)
                                        .padding(horizontal = 12.dp)
                                        .testTag("search_clear_history_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Clear",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LocalAurenColors.current.adaptive.vibrant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(recentSearches.take(10)) { q ->
                                    GlassControlPill(
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clickable {
                                                keyboard?.hide()
                                                onSubmit(q)
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Filled.History, null, tint = AurenTextMuted, modifier = Modifier.size(15.dp))
                                            Text(q, style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val groups = BrowseCategories.all.groupBy { it.group }
                groups.forEach { (groupName, categories) ->
                    item(key = "grp_$groupName") {
                        Text(
                            groupName,
                            style = AurenEditorialType.serifSection,
                            color = AurenTextPrimary,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                        )
                    }
                    item(key = "grid_$groupName") {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            categories.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { cat ->
                                        LaunchedEffect(cat.id) { onRequestCategoryCovers(cat) }
                                        EditorialMoodCard(
                                            category = cat,
                                            covers = categoryCovers[cat.id].orEmpty(),
                                            onClick = { onOpenCategory(cat) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                }
                }
            }
        }

        // Pinned floating Liquid Glass search header sampling live scrolling results behind it
        androidx.compose.runtime.CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides searchHeaderBackdrop,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("Search", style = AurenEditorialType.serifHero, color = AurenTextPrimary)
                    Spacer(Modifier.height(12.dp))
                    LiquidGlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                        style = GlassEffectStyle.CLEAR,
                        isInteractive = true,
                        tintColor = Color.White,
                        tintAlpha = 0.04f,
                        baseAlpha = 0.18f,
                        elevated = false,
                        borderAlpha = 0.12f,
                        darkScrimAlpha = 0f,
                    ) {
                        TextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(shadow = AurenGlassTextShadow),
                            placeholder = {
                                Text(
                                    stringResource(R.string.search_placeholder),
                                    color = AurenTextMuted,
                                    style = MaterialTheme.typography.bodyMedium.copy(shadow = AurenGlassTextShadow),
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                if (state.hasSearched || state.activeCategory != null) {
                                    IconButton(
                                        onClick = {
                                            keyboard?.hide()
                                            onClearSearch()
                                        },
                                    ) {
                                        ShadowedGlassIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back), tint = AurenTextPrimary)
                                    }
                                } else {
                                    ShadowedGlassIcon(Icons.Filled.Search, contentDescription = null, tint = extras.adaptive.vibrant)
                                }
                            },
                            trailingIcon = {
                                if (state.query.isNotEmpty()) {
                                    IconButton(
                                        onClick = onClearSearch,
                                        modifier = Modifier.testTag("search_clear_button"),
                                    ) {
                                        ShadowedGlassIcon(Icons.Filled.Close, stringResource(R.string.cd_clear_search), tint = AurenTextSecondary)
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                keyboard?.hide()
                                onSubmit(null)
                            }),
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
                                .testTag("search_input"),
                        )
                    }
                }

                if (showFilters) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(SearchFilter.entries) { f ->
                            val selected = f == state.filter
                            GlassControlPill(
                                selected = selected,
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onSelectFilter(f) }
                                    .testTag("search_filter_${f.name.lowercase()}"),
                            ) {
                                Text(
                                    f.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) AurenTextPrimary else AurenTextSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialMoodCard(
    category: BrowseCategory,
    covers: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(category.accentHex)
    Box(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.28f),
                        Color(0xFF141418),
                    )
                )
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("browse_cat_${category.id}"),
    ) {
        if (covers.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 6.dp)
                    .size(56.dp),
            ) {
                covers.take(2).reversed().forEachIndexed { i, url ->
                    val offset = if (i == 0 && covers.size > 1) (-12).dp else 0.dp
                    val rot = if (i == 0 && covers.size > 1) -12f else 8f
                    AurenArtwork(
                        url = url,
                        contentDescription = null,
                        cornerRadius = 8.dp,
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = offset)
                            .graphicsLayer { rotationZ = rot },
                    )
                }
            }
        }
        Text(
            text = category.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = AurenTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .fillMaxWidth(0.68f),
        )
    }
}
