package com.auren.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.auren.music.R
import com.auren.music.domain.model.MiniPlayerStyle
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.playback.PlayerUiState
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.theme.LocalReducedMotion
import kotlinx.coroutines.flow.StateFlow

/** Exact 4 primary navigation destinations required by the AUREN redesign. */
enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    SEARCH("search", R.string.nav_search, Icons.Filled.Search, Icons.Outlined.Search),
    LIBRARY("library", R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    HISTORY("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}

/** Tactile press scale helper (100–150ms spring feel). */
@Composable
fun Modifier.aurenPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(AurenMotion.ButtonPressMs),
        label = "press_scale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private val AurenArtworkPlaceholderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF1F1F26),
        Color(0xFF15151A),
        Color(0xFF0F0F12),
    )
)

/**
 * Branded obsidian & silver AUREN default cover art rendered in pure vector Canvas
 * matching the launcher & splash aperture emblem. Used whenever artwork is missing or loading.
 */
@Composable
fun AurenDefaultCoverArt(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        val minDim = size.minDimension
        val r = minDim * 0.28f
        val sw = (minDim * 0.036f).coerceAtLeast(1.2f)

        // Obsidian diagonal backdrop gradient
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF1A1A22), Color(0xFF0A0A0E), Color(0xFF050507)),
                start = Offset.Zero,
                end = Offset(w, h),
            )
        )
        // Subtle platinum ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
                center = c,
                radius = minDim * 0.48f,
            ),
            radius = minDim * 0.48f,
            center = c,
        )
        // Outer subtle concentric ring
        val outerR = r * 0.94f
        drawCircle(
            color = Color(0xFFE5E2DC).copy(alpha = 0.26f),
            radius = outerR,
            center = c,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw),
        )
        // Outer luminous rounded arc (-52° to +160°, matching launcher icon)
        drawArc(
            color = Color(0xFFF5F3F0).copy(alpha = 0.85f),
            startAngle = -52f,
            sweepAngle = 212f,
            useCenter = false,
            topLeft = Offset(c.x - outerR, c.y - outerR),
            size = androidx.compose.ui.geometry.Size(outerR * 2f, outerR * 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = sw,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            ),
        )
        // Inner concentric ring
        drawCircle(
            color = Color(0xFFE5E2DC).copy(alpha = 0.48f),
            radius = r * 0.56f,
            center = c,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw * 0.85f),
        )
        // Center acoustic focal dot
        drawCircle(
            color = Color(0xFFF5F3F0),
            radius = r * 0.15f,
            center = c,
        )
    }
}

/** Crisp album/artist/playlist artwork with canonical 2-tier WebP caching and AUREN default cover art. */
@Composable
fun AurenArtwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    isCircular: Boolean = false,
    targetSizePx: Int = com.auren.music.domain.model.ArtworkUrlNormalizer.THUMBNAIL_SIZE_PX,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shape = if (isCircular) CircleShape else RoundedCornerShape(cornerRadius)
    val canonicalSize = remember(targetSizePx) {
        com.auren.music.domain.model.ArtworkUrlNormalizer.canonicalSize(targetSizePx)
    }
    val normalizedUrl = remember(url, canonicalSize) {
        com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(url, sizePx = canonicalSize)
    }

    val imageRequest = remember(normalizedUrl, canonicalSize, context) {
        if (normalizedUrl.isNullOrBlank()) null
        else coil.request.ImageRequest.Builder(context)
            .data(normalizedUrl)
            .size(canonicalSize)
            .memoryCacheKey(normalizedUrl)
            .diskCacheKey(normalizedUrl)
            .allowHardware(true)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .precision(coil.size.Precision.INEXACT)
            .build()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(AurenArtworkPlaceholderBrush)
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), shape),
        contentAlignment = Alignment.Center,
    ) {
        AurenDefaultCoverArt(modifier = Modifier.fillMaxSize())
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Subtle glass source badge. */
@Composable
fun ProviderTag(providerId: ProviderId, modifier: Modifier = Modifier) {
    val extras = LocalAurenColors.current
    val isLocal = providerId == ProviderId.LOCAL
    val label = if (isLocal) "Local" else "InnerTube"
    val tint = if (isLocal) extras.success else extras.adaptive.vibrant
    Surface(
        modifier = modifier,
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.3.sp),
            color = tint,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Clean editorial track row with active artwork tint highlight. */
@Composable
fun TrackListRow(
    track: Track,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlayingNow: Boolean = false,
    showProvider: Boolean = false,
    leadingIndex: Int? = null,
    trailingMeta: String? = null,
    isDownloaded: Boolean = false,
) {
    val extras = LocalAurenColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val bgTint by animateColorAsState(
        targetValue = if (isPlayingNow) extras.adaptive.vibrant.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(AurenMotion.NavTransitionMs),
        label = "row_bg",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .aurenPressScale(interactionSource, 0.985f)
            .clip(RoundedCornerShape(14.dp))
            .background(bgTint)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIndex != null) {
            Text(
                text = leadingIndex.toString().padStart(2, '0'),
                style = AurenEditorialType.tabularMeta,
                color = if (isPlayingNow) extras.adaptive.vibrant else AurenTextMuted,
                modifier = Modifier.width(26.dp),
            )
        }
        AurenArtwork(
            url = track.artworkUrl,
            contentDescription = stringResource(R.string.cd_artwork),
            cornerRadius = 10.dp,
            targetSizePx = 220,
            modifier = Modifier.size(50.dp),
        )
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPlayingNow) extras.adaptive.vibrant else AurenTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = buildString {
                        append(track.artist)
                        if (!trailingMeta.isNullOrBlank()) {
                            append("  •  ")
                            append(trailingMeta)
                        } else if (track.durationMs > 0L) {
                            append("  •  ")
                            append(formatDuration(track.durationMs))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Filled.DownloadDone,
                        contentDescription = "Saved offline",
                        tint = extras.adaptive.vibrant,
                        modifier = Modifier.size(13.dp),
                    )
                }
                if (showProvider && track.providerId == ProviderId.LOCAL) {
                    ProviderTag(track.providerId)
                }
            }
        }
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.testTag("track_more_${track.externalId}"),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = AurenTextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Persistent floating Liquid Glass bottom chrome:
 * Mini-player docked above the 4-tab floating navigation pill.
 */
@Composable
fun FloatingBottomChrome(
    selectedDestination: TopDestination,
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    onSelectDestination: (TopDestination) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenQueue: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.MODERN,
    isFavorite: Boolean = false,
    onPrevious: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
) {
    val extras = LocalAurenColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val activeTrack = playerState.currentTrack
        if (activeTrack != null) {
            val horizontalPad = when (miniPlayerStyle) {
                MiniPlayerStyle.FLAT -> 0.dp
                MiniPlayerStyle.MODERN -> 12.dp
                MiniPlayerStyle.FLOATING -> 22.dp
                MiniPlayerStyle.ROUNDED -> 16.dp
            }
            AurenMiniPlayerBar(
                style = miniPlayerStyle,
                title = activeTrack.title,
                subtitle = playerState.streamNotice ?: activeTrack.artist,
                artworkUrl = activeTrack.artworkUrl,
                isPlaying = playerState.isPlaying,
                isResolvingStream = playerState.isResolvingStream,
                isNoticeWarning = playerState.streamNotice != null,
                durationMs = playerState.durationMs,
                positionMsFlow = positionMsFlow,
                accentColor = extras.adaptive.vibrant,
                isFavorite = isFavorite,
                onOpenPlayer = onOpenPlayer,
                onTogglePlayPause = onTogglePlayPause,
                onOpenQueue = onOpenQueue,
                onPrevious = onPrevious,
                onNext = onNext,
                onToggleFavorite = onToggleFavorite,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .testTag("mini_player"),
            )
        }

        // Exact 4-Tab Floating Apple iOS 26 Crystal-Clear Liquid Glass Navigation Dock (matches Journey pill)
        GlassView(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(64.dp),
            shape = RoundedCornerShape(32.dp),
            glassEffectStyle = GlassEffectStyle.CLEAR,
            isInteractive = true,
            tintColor = Color.White,
            tintAlpha = 0.04f,
            baseAlpha = 0.18f,
            elevated = false,
            borderAlpha = 0.12f,
            darkScrimAlpha = 0f,
        ) {
            val destinations = TopDestination.entries
            val selectedIndex = destinations.indexOf(selectedDestination).coerceAtLeast(0)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                val tabWidth = maxWidth / destinations.size
                val lensOffsetX by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f),
                    label = "liquid_tab_lens_x",
                )
                // Borderless translucent liquid glass active lens capsule (no white outline sticker!)
                Box(
                    modifier = Modifier
                        .offset(x = lensOffsetX)
                        .width(tabWidth)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    extras.adaptive.vibrant.copy(alpha = 0.12f),
                                    Color.White.copy(alpha = 0.02f),
                                ),
                            ),
                        )
                        .border(
                            width = 0.55.dp,
                            brush = Brush.linearGradient(
                                0.0f to Color.White.copy(alpha = 0.34f),
                                0.32f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1.0f to extras.adaptive.vibrant.copy(alpha = 0.28f),
                            ),
                            shape = CircleShape,
                        ),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    destinations.forEach { dest ->
                        val selected = dest == selectedDestination
                        val iconColor by animateColorAsState(
                            targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.92f),
                            animationSpec = tween(AurenMotion.NavTransitionMs),
                            label = "nav_icon",
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.92f),
                            animationSpec = tween(AurenMotion.NavTransitionMs),
                            label = "nav_label",
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (selected) 1.03f else 0.95f,
                            animationSpec = spring(stiffness = 420f, dampingRatio = 0.66f),
                            label = "nav_scale",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onSelectDestination(dest) }
                                .testTag("nav_${dest.route}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                ShadowedGlassIcon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes),
                                    tint = if (selected) extras.adaptive.vibrant else iconColor,
                                    modifier = Modifier.size(21.dp),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(dest.labelRes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        shadow = AurenGlassTextShadow,
                                    ),
                                    color = labelColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable mini-player bar supporting all 4 AUREN styles (Flat, Modern, Floating, Rounded).
 * Shared between the live bottom dock and the Appearance Settings live preview card.
 */
@Composable
fun AurenMiniPlayerBar(
    style: MiniPlayerStyle,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    isPlaying: Boolean,
    isResolvingStream: Boolean = false,
    isNoticeWarning: Boolean = false,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    enableBlur: Boolean = true,
    isFavorite: Boolean = false,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
) {
    val extras = LocalAurenColors.current
    val interaction = remember { MutableInteractionSource() }
    val heightDp = when (style) {
        MiniPlayerStyle.FLAT -> 58.dp
        MiniPlayerStyle.MODERN -> 66.dp
        MiniPlayerStyle.FLOATING -> 62.dp
        MiniPlayerStyle.ROUNDED -> 60.dp
    }
    val clickableModifier = modifier
        .height(heightDp)
        .aurenPressScale(interaction, 0.985f)
        .clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onOpenPlayer,
        )

    when (style) {
        // 1. FLAT: Edge-to-edge solid dock bar, full-width top scrub line, square art, Prev / Play / Next
        MiniPlayerStyle.FLAT -> {
            Box(
                modifier = clickableModifier
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.22f),
                                Color(0xFF0E0E12).copy(alpha = 0.97f),
                                Color(0xFF09090C).copy(alpha = 0.99f),
                            ),
                        ),
                    )
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(0.dp)),
            ) {
                MiniPlayerProgressBar(
                    positionMsFlow = positionMsFlow,
                    durationMs = durationMs,
                    accentColor = accentColor,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AurenArtwork(
                        url = artworkUrl,
                        contentDescription = stringResource(R.string.cd_artwork),
                        cornerRadius = 4.dp,
                        targetSizePx = 220,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNoticeWarning) extras.warning else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.testTag("mini_prev")) {
                        Icon(Icons.Filled.SkipPrevious, stringResource(R.string.cd_previous), tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(21.dp))
                    }
                    if (isResolvingStream) {
                        CircularProgressIndicator(modifier = Modifier.padding(horizontal = 12.dp).size(18.dp), strokeWidth = 2.dp, color = accentColor)
                    } else {
                        IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("mini_play_pause")) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                tint = Color.White,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                    }
                    IconButton(onClick = onNext, modifier = Modifier.testTag("mini_next")) {
                        Icon(Icons.Filled.SkipNext, stringResource(R.string.cd_next), tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(21.dp))
                    }
                }
            }
        }

        // 2. MODERN: Rounded-square frosted glass card (16.dp), Heart / Play-Pause, bottom inset bar
        MiniPlayerStyle.MODERN -> {
            GlassView(
                modifier = clickableModifier,
                shape = RoundedCornerShape(16.dp),
                glassEffectStyle = GlassEffectStyle.CLEAR,
                isInteractive = true,
                tintColor = Color.White,
                tintAlpha = 0.05f,
                baseAlpha = 0.22f,
                elevated = false,
                borderAlpha = 0.14f,
                darkScrimAlpha = 0f,
                enableBlur = enableBlur,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AurenArtwork(
                            url = artworkUrl,
                            contentDescription = stringResource(R.string.cd_artwork),
                            cornerRadius = 11.dp,
                            targetSizePx = 220,
                            modifier = Modifier.size(46.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, shadow = AurenGlassTextShadow),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                color = if (isNoticeWarning) extras.warning else Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onToggleFavorite, modifier = Modifier.testTag("mini_favorite")) {
                            ShadowedGlassIcon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = stringResource(R.string.cd_favorite),
                                tint = if (isFavorite) accentColor else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (isResolvingStream) {
                            CircularProgressIndicator(modifier = Modifier.padding(horizontal = 12.dp).size(20.dp), strokeWidth = 2.dp, color = accentColor)
                        } else {
                            IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("mini_play_pause")) {
                                ShadowedGlassIcon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    MiniPlayerProgressBar(
                        positionMsFlow = positionMsFlow,
                        durationMs = durationMs,
                        accentColor = accentColor,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // 3. FLOATING: Detached lifted pill (28.dp) with accent glow, solid accent Play badge + Next
        MiniPlayerStyle.FLOATING -> {
            GlassView(
                modifier = clickableModifier,
                shape = RoundedCornerShape(28.dp),
                glassEffectStyle = GlassEffectStyle.CLEAR,
                isInteractive = true,
                tintColor = accentColor,
                tintAlpha = 0.08f,
                baseAlpha = 0.22f,
                elevated = true,
                borderAlpha = 0.20f,
                darkScrimAlpha = 0f,
                enableBlur = enableBlur,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 8.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .border(1.2.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .padding(2.dp),
                        ) {
                            AurenArtwork(
                                url = artworkUrl,
                                contentDescription = stringResource(R.string.cd_artwork),
                                cornerRadius = 12.dp,
                                targetSizePx = 220,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, shadow = AurenGlassTextShadow),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                color = if (isNoticeWarning) extras.warning else Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onNext, modifier = Modifier.testTag("mini_next")) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = stringResource(R.string.cd_next),
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                                .clickable(onClick = onTogglePlayPause)
                                .testTag("mini_play_pause"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isResolvingStream) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF0A0A0B))
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                    tint = Color(0xFF0A0A0B),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. ROUNDED: True capsule pill with spinning circular vinyl art, circular progress ring Play + Queue
        MiniPlayerStyle.ROUNDED -> {
            val spinTransition = rememberInfiniteTransition(label = "mini_vinyl_spin")
            val spinDeg by spinTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 12_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "mini_vinyl_deg",
            )
            val positionMs by positionMsFlow.collectAsStateWithLifecycle()
            val ringProgress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

            GlassView(
                modifier = clickableModifier,
                shape = CircleShape,
                glassEffectStyle = GlassEffectStyle.CLEAR,
                isInteractive = true,
                tintColor = Color.White,
                tintAlpha = 0.04f,
                baseAlpha = 0.18f,
                elevated = false,
                borderAlpha = 0.14f,
                darkScrimAlpha = 0f,
                enableBlur = enableBlur,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { rotationZ = if (isPlaying) spinDeg else 0f }
                            .clip(CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AurenArtwork(
                            url = artworkUrl,
                            contentDescription = stringResource(R.string.cd_artwork),
                            isCircular = true,
                            targetSizePx = 220,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A0A0C))
                                .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp, shadow = AurenGlassTextShadow),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                            color = if (isNoticeWarning) extras.warning else Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("mini_play_pause"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 2.4.dp.toPx(),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            )
                            drawArc(
                                color = Color.White.copy(alpha = 0.20f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke,
                            )
                            drawArc(
                                color = accentColor,
                                startAngle = -90f,
                                sweepAngle = ringProgress * 360f,
                                useCenter = false,
                                style = stroke,
                            )
                        }
                        if (isResolvingStream) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 1.8.dp, color = accentColor)
                        } else {
                            ShadowedGlassIcon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(onClick = onOpenQueue, modifier = Modifier.testTag("mini_queue")) {
                        ShadowedGlassIcon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.cd_queue),
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(2.dp)
                .background(accentColor),
        )
    }
}

/** Smooth shimmer brush that respects reduced motion. */
@Composable
fun rememberAurenShimmerBrush(): Brush {
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) {
        return Brush.linearGradient(listOf(Color(0xFF17171B), Color(0xFF1D1D22)))
    }
    val transition = rememberInfiniteTransition(label = "auren_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_shift",
    )
    val startX = shift * 700f - 220f
    return Brush.linearGradient(
        colors = listOf(Color(0xFF151519), Color(0xFF232329), Color(0xFF151519)),
        start = androidx.compose.ui.geometry.Offset(startX, 0f),
        end = androidx.compose.ui.geometry.Offset(startX + 260f, 140f),
    )
}

@Composable
fun SkeletonTrackList(count: Int = 6, modifier: Modifier = Modifier) {
    val brush = rememberAurenShimmerBrush()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(count) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(brush)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.62f)
                            .height(13.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.40f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                }
            }
        }
    }
}

@Composable
fun SkeletonCardRow(count: Int = 3, modifier: Modifier = Modifier) {
    val brush = rememberAurenShimmerBrush()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(count) {
            Column(modifier = Modifier.width(142.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush)
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.75f)
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.5f)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extras = LocalAurenColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LiquidGlassSurface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            tintAlpha = 0.14f,
            baseAlpha = 0.72f,
            enableBlur = false,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = extras.adaptive.vibrant, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            style = AurenEditorialType.serifSection,
            color = AurenTextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = AurenTextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AurenTextPrimary,
                    contentColor = Color(0xFF0A0A0B),
                ),
                modifier = Modifier.height(48.dp),
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun ErrorRetryBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalAurenColors.current
    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        tintAlpha = 0.08f,
        baseAlpha = 0.78f,
        enableBlur = false,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.WifiOff, contentDescription = null, tint = extras.warning, modifier = Modifier.size(20.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextSecondary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRetry, modifier = Modifier.testTag("error_retry_button")) {
                Icon(Icons.Filled.Refresh, contentDescription = "Retry", tint = AurenTextPrimary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheet(
    onDismiss: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onScanLocal: () -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
    onImportPlaylistJson: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF141418),
        contentColor = AurenTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 20.dp),
        ) {
            Text(
                "Add to AUREN",
                style = AurenEditorialType.serifSection,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(4.dp))
            SheetActionRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Create playlist", "Build a custom mix") {
                onDismiss(); onCreatePlaylist()
            }
            SheetActionRow(Icons.Filled.FolderOpen, "Scan device audio", "Index music stored locally") {
                onDismiss(); onScanLocal()
            }
            SheetActionRow(Icons.Filled.MusicNote, "Import audio file", "Pick any local song file") {
                onDismiss(); onImportFile()
            }
            SheetActionRow(Icons.Rounded.CreateNewFolder, "Import folder", "Add a music directory via SAF") {
                onDismiss(); onImportFolder()
            }
            SheetActionRow(Icons.Rounded.FileUpload, "Import playlist JSON", "Restore a shared AUREN playlist") {
                onDismiss(); onImportPlaylistJson()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsSheet(
    track: Track,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onGoToAlbum: (() -> Unit)?,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    downloadItem: com.auren.music.domain.model.DownloadItem? = null,
    onRemoveDownload: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF141418),
        contentColor = AurenTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AurenArtwork(track.artworkUrl, track.title, cornerRadius = 12.dp, modifier = Modifier.size(54.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary, maxLines = 1)
                }
                ProviderTag(track.providerId)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 8.dp))
            SheetActionRow(Icons.Filled.QueueMusic, "Play next", null) { onDismiss(); onPlayNext() }
            SheetActionRow(Icons.AutoMirrored.Filled.QueueMusic, "Add to queue", null) { onDismiss(); onAddToQueue() }
            SheetActionRow(
                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                if (isFavorite) "Remove from Liked Songs" else "Save to Liked Songs",
                null,
            ) { onDismiss(); onToggleFavorite() }
            SheetActionRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to playlist", null) { onDismiss(); onAddToPlaylist() }
            when (downloadItem?.state) {
                com.auren.music.domain.model.DownloadState.COMPLETED -> {
                    SheetActionRow(
                        Icons.Filled.DownloadDone,
                        "Saved offline",
                        buildString {
                            append("Audio & cover art")
                            if (downloadItem.hasLyrics) append(" • Lyrics cached")
                            if (onRemoveDownload != null) append(" • Tap to remove")
                        },
                    ) {
                        onDismiss()
                        onRemoveDownload?.invoke()
                    }
                }
                com.auren.music.domain.model.DownloadState.WAITING_WIFI -> {
                    SheetActionRow(
                        Icons.Filled.WifiOff,
                        "Waiting for Wi-Fi",
                        "Tap to retry or adjust Wi-Fi-only in Settings",
                    ) { onDismiss(); onDownload() }
                }
                com.auren.music.domain.model.DownloadState.DOWNLOADING,
                com.auren.music.domain.model.DownloadState.QUEUED -> {
                    SheetActionRow(
                        Icons.Filled.Download,
                        "Downloading…",
                        "Saving audio, cover art, and lyrics",
                    ) { onDismiss() }
                }
                else -> {
                    SheetActionRow(
                        Icons.Filled.Download,
                        "Save for offline",
                        "Downloads audio, cover art, and synced lyrics",
                    ) { onDismiss(); onDownload() }
                }
            }
            if (onGoToArtist != null) {
                SheetActionRow(Icons.Filled.Person, "Open artist", null) { onDismiss(); onGoToArtist() }
            }
            if (onGoToAlbum != null) {
                SheetActionRow(Icons.Filled.Album, "Open album", null) { onDismiss(); onGoToAlbum() }
            }
            SheetActionRow(Icons.Filled.Share, "Share track", null) { onDismiss(); onShare() }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = AurenTextPrimary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(18.dp))
        Column {
            Text(label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = AurenTextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
            }
        }
    }
}

enum class PlaylistCoverChoice {
    KEEP,
    CUSTOM_PHOTO,
    AUTO_COLLAGE,
    DEFAULT_LOGO,
}

@Composable
fun CreatePlaylistDialog(
    title: String = "New playlist",
    initialName: String = "",
    initialCoverUrl: String? = null,
    showCoverControls: Boolean = true,
    canAutoCollage: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onConfirmWithCover: ((name: String, coverChoice: PlaylistCoverChoice, pickedUri: android.net.Uri?) -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initialName) }
    var pickedUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var coverChoice by remember { mutableStateOf(PlaylistCoverChoice.KEEP) }
    val extras = LocalAurenColors.current

    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            coverChoice = PlaylistCoverChoice.CUSTOM_PHOTO
        }
    }

    val previewUrl = when (coverChoice) {
        PlaylistCoverChoice.CUSTOM_PHOTO -> pickedUri?.toString()
        PlaylistCoverChoice.DEFAULT_LOGO -> null
        PlaylistCoverChoice.AUTO_COLLAGE -> initialCoverUrl
        PlaylistCoverChoice.KEEP -> initialCoverUrl
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF16161B),
        titleContentColor = AurenTextPrimary,
        shape = RoundedCornerShape(26.dp),
        title = { Text(title, style = AurenEditorialType.serifSection) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (showCoverControls && onConfirmWithCover != null) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                photoPicker.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                            .testTag("playlist_cover_preview"),
                    ) {
                        AurenArtwork(
                            url = previewUrl,
                            contentDescription = "Playlist cover preview",
                            cornerRadius = 18.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        GlassControlPill(
                            selected = coverChoice == PlaylistCoverChoice.CUSTOM_PHOTO,
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    photoPicker.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                }
                                .testTag("playlist_pick_photo_button"),
                        ) {
                            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text("Photo", style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary, maxLines = 1)
                            }
                        }
                        if (canAutoCollage) {
                            GlassControlPill(
                                selected = coverChoice == PlaylistCoverChoice.AUTO_COLLAGE,
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable {
                                        pickedUri = null
                                        coverChoice = PlaylistCoverChoice.AUTO_COLLAGE
                                    }
                                    .testTag("playlist_auto_cover_button"),
                            ) {
                                Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text("Auto", style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary, maxLines = 1)
                                }
                            }
                        }
                        GlassControlPill(
                            selected = coverChoice == PlaylistCoverChoice.DEFAULT_LOGO,
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    pickedUri = null
                                    coverChoice = PlaylistCoverChoice.DEFAULT_LOGO
                                }
                                .testTag("playlist_default_cover_button"),
                        ) {
                            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text("AUREN", style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary, maxLines = 1)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Late night rotation", color = AurenTextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = extras.adaptive.vibrant,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedTextColor = AurenTextPrimary,
                        unfocusedTextColor = AurenTextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) {
                        if (onConfirmWithCover != null) {
                            onConfirmWithCover(clean, coverChoice, pickedUri)
                        } else {
                            onConfirm(clean)
                        }
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AurenTextPrimary,
                    contentColor = Color(0xFF0A0A0B),
                ),
                modifier = Modifier.testTag("playlist_dialog_confirm"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AurenTextSecondary) }
        },
    )
}

@Composable
fun PlaylistPickerDialog(
    playlists: List<PlaylistSummary>,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
    onCreateNew: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF17171B),
        titleContentColor = AurenTextPrimary,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Add to playlist", style = AurenEditorialType.serifSection) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (playlists.isEmpty()) {
                    Text(
                        "No playlists yet. Create your first one below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AurenTextSecondary,
                    )
                } else {
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.04f))
                                .clickable { pl.id.toLongOrNull()?.let(onPick) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AurenArtwork(pl.artworkUrl, pl.name, cornerRadius = 8.dp, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    "${pl.trackCount} tracks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AurenTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onCreateNew() }) {
                Text("New playlist", color = LocalAurenColors.current.adaptive.vibrant)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = AurenTextSecondary) }
        },
    )
}
