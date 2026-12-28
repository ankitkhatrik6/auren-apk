package com.auren.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auren.music.R
import com.auren.music.data.lyrics.LyricsParser
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.domain.model.RepeatMode as AurenRepeatMode
import com.auren.music.domain.model.Track
import com.auren.music.playback.PlayerUiState
import com.auren.music.ui.components.AurenArtwork
import com.auren.music.ui.components.AurenGlassTextShadow
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.GlassView
import com.auren.music.ui.components.ShadowedGlassIcon
import com.auren.music.ui.components.LiquidGlassStyle
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.PlayerArtworkStyleSheet
import com.auren.music.ui.components.PlayerEqualizerSheet
import com.auren.music.ui.components.WaveProgressSlider
import com.auren.music.ui.components.aurenPressScale
import com.auren.music.ui.components.formatDuration
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenMotion
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.theme.LocalReducedMotion
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PlayerViewMode { ARTWORK, LYRICS, QUEUE }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    isFavorite: Boolean,
    dynamicColorsEnabled: Boolean,
    autoScrollLyrics: Boolean,
    equalizerEnabled: Boolean,
    equalizerPreset: String,
    equalizerCustomBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    artworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.FULL,
    startInQueue: Boolean = false,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSetEqualizerPreset: (String) -> Unit,
    onSetEqualizerCustomBands: (List<Float>) -> Unit = {},
    onSetArtworkStyle: (PlayerArtworkStyle) -> Unit = {},
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownloadTrack: (Track) -> Unit,
    downloadState: DownloadState? = null,
    onRemoveDownload: ((Track) -> Unit)? = null,
    onOpenOptions: (Track) -> Unit,
    onRefreshLyrics: () -> Unit,
    onRetryStream: () -> Unit,
    onJumpQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSaveQueueAsPlaylist: () -> Unit,
    onOpenArtist: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDismiss)
    val extras = LocalAurenColors.current
    val reducedMotion = LocalReducedMotion.current
    val track = state.currentTrack ?: return

    var mode by remember(startInQueue) {
        mutableStateOf(if (startInQueue) PlayerViewMode.QUEUE else PlayerViewMode.ARTWORK)
    }
    var showEqSheet by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val colorAnimDur = if (reducedMotion) 120 else AurenMotion.ColorTransitionMs
    val accentColor by animateColorAsState(
        targetValue = if (dynamicColorsEnabled) extras.adaptive.vibrant else extras.adaptive.dominant,
        animationSpec = tween(colorAnimDur),
        label = "player_accent",
    )
    val glowColor by animateColorAsState(
        targetValue = if (dynamicColorsEnabled) extras.adaptive.dominant else Color(0xFF28282E),
        animationSpec = tween(colorAnimDur),
        label = "player_glow",
    )
    val compColor by animateColorAsState(
        targetValue = if (dynamicColorsEnabled) extras.adaptive.complementary else Color(0xFF1F1F26),
        animationSpec = tween(colorAnimDur),
        label = "player_comp",
    )

    val ambientBrush = Brush.verticalGradient(
        colors = listOf(
            glowColor.copy(alpha = 0.36f),
            compColor.copy(alpha = 0.14f),
            Color(0xFF0A0A0D),
            Color(0xFF060607),
        )
    )

    val playerBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.roundToInt().coerceAtLeast(0)) }
            .pointerInput(mode) {
                if (mode == PlayerViewMode.ARTWORK) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY > 190f) onDismiss()
                            dragOffsetY = 0f
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { _, delta ->
                            if (delta > 0f || dragOffsetY > 0f) {
                                dragOffsetY = (dragOffsetY + delta).coerceAtLeast(0f)
                            }
                        },
                    )
                }
            }
            .testTag("full_player_screen"),
    ) {
        // Solid deep black obsidian backdrop with restrained top ambient gradient
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(playerBackdrop)
                .background(Color(0xFF060607))
                .background(ambientBrush),
        )

        androidx.compose.runtime.CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides playerBackdrop,
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            // Refined translucent top chrome
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("player_collapse_button"),
                ) {
                    GlassControlPill(modifier = Modifier.size(38.dp)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = AurenTextPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when (mode) {
                            PlayerViewMode.ARTWORK -> "NOW PLAYING"
                            PlayerViewMode.LYRICS -> "LYRICS"
                            PlayerViewMode.QUEUE -> "UP NEXT"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = accentColor.copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = AurenTextPrimary,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1400,
                            velocity = 36.dp,
                        ),
                    )
                }
                IconButton(
                    onClick = { onOpenOptions(track) },
                    modifier = Modifier.testTag("player_more_button"),
                ) {
                    GlassControlPill(modifier = Modifier.size(38.dp)) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = AurenTextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // Stream availability notice if remote track needs attention
            if (state.streamNotice != null) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    style = GlassEffectStyle.REGULAR,
                    tintAlpha = 0.10f,
                    baseAlpha = 0.34f,
                    borderAlpha = 0.14f,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.WarningAmber, null, tint = extras.warning, modifier = Modifier.size(18.dp))
                        Text(
                            state.streamNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = AurenTextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetryStream) {
                            Text("Retry", color = accentColor, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Center dynamic stage: Artwork / Lyrics / Queue
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = {
                        fadeIn(tween(AurenMotion.NavTransitionMs)) togetherWith
                            fadeOut(tween(AurenMotion.ButtonPressMs))
                    },
                    label = "player_mode",
                ) { activeMode ->
                    when (activeMode) {
                        PlayerViewMode.ARTWORK -> {
                            ArtworkPlayerBody(
                                state = state,
                                track = track,
                                positionMsFlow = positionMsFlow,
                                accentColor = accentColor,
                                artworkStyle = artworkStyle,
                                onJumpQueue = onJumpQueue,
                                onOpenLyrics = { mode = PlayerViewMode.LYRICS },
                            )
                        }
                        PlayerViewMode.LYRICS -> {
                            AmbientLyricsBody(
                                state = state,
                                positionMsFlow = positionMsFlow,
                                accentColor = accentColor,
                                autoScroll = autoScrollLyrics,
                                onSeek = onSeek,
                                onRefresh = onRefreshLyrics,
                            )
                        }
                        PlayerViewMode.QUEUE -> {
                            DragDropQueueBody(
                                state = state,
                                accentColor = accentColor,
                                onJump = onJumpQueue,
                                onMove = onMoveQueueItem,
                                onRemove = onRemoveQueueItem,
                                onClear = onClearQueue,
                                onSaveAsPlaylist = onSaveQueueAsPlaylist,
                            )
                        }
                    }
                }
            }

            // Bottom editorial metadata + seek + transport + glass action bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = AurenEditorialType.serifHeadline.copy(fontSize = 26.sp, lineHeight = 31.sp),
                            color = AurenTextPrimary,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1400,
                                velocity = 36.dp,
                            ),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.titleSmall,
                            color = AurenTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(enabled = onOpenArtist != null) {
                                onOpenArtist?.invoke(track)
                            },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (downloadState == DownloadState.COMPLETED && onRemoveDownload != null) {
                                onRemoveDownload(track)
                            } else {
                                onDownloadTrack(track)
                            }
                        },
                        modifier = Modifier.testTag("player_download_button"),
                    ) {
                        when (downloadState) {
                            DownloadState.DOWNLOADING, DownloadState.QUEUED -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = accentColor,
                                )
                            }
                            DownloadState.COMPLETED -> {
                                Icon(
                                    imageVector = Icons.Filled.DownloadDone,
                                    contentDescription = "Saved offline (tap to remove)",
                                    tint = accentColor,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            DownloadState.WAITING_WIFI -> {
                                Icon(
                                    imageVector = Icons.Filled.WifiOff,
                                    contentDescription = "Waiting for Wi-Fi",
                                    tint = extras.warning,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Save for offline",
                                    tint = AurenTextSecondary,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("player_favorite_button"),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (isFavorite) accentColor else AurenTextSecondary,
                            modifier = Modifier.size(25.dp),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                PlayerSeekSection(
                    positionMsFlow = positionMsFlow,
                    durationMs = state.durationMs,
                    isPlaying = state.isPlaying,
                    accentColor = accentColor,
                    onSeek = onSeek,
                )

                Spacer(Modifier.height(6.dp))

                // Floating crystal-clear Liquid Glass Transport Pill with compact controls
                GlassView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp),
                    shape = CircleShape,
                    glassEffectStyle = GlassEffectStyle.CLEAR,
                    isInteractive = true,
                    tintColor = Color.White,
                    tintAlpha = 0.04f,
                    baseAlpha = 0.18f,
                    elevated = true,
                    borderAlpha = 0.14f,
                    darkScrimAlpha = 0f,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier.testTag("player_shuffle_button"),
                        ) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = stringResource(R.string.cd_shuffle),
                                tint = if (state.shuffleEnabled) accentColor else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("player_prev_button"),
                        ) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = stringResource(R.string.cd_previous),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        val playInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .aurenPressScale(playInteraction, 0.92f)
                                .shadow(
                                    elevation = 14.dp,
                                    shape = CircleShape,
                                    ambientColor = accentColor.copy(alpha = 0.45f),
                                    spotColor = accentColor.copy(alpha = 0.45f),
                                )
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(interactionSource = playInteraction, indication = null) {
                                    onTogglePlayPause()
                                }
                                .testTag("player_play_pause_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.isResolvingStream) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.2.dp,
                                    color = Color(0xFF0A0A0B),
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(
                                        if (state.isPlaying) R.string.cd_pause else R.string.cd_play
                                    ),
                                    tint = Color(0xFF0A0A0B),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("player_next_button"),
                        ) {
                            ShadowedGlassIcon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = stringResource(R.string.cd_next),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        IconButton(
                            onClick = onCycleRepeat,
                            modifier = Modifier.testTag("player_repeat_button"),
                        ) {
                            val icon = if (state.repeatMode == AurenRepeatMode.ONE) {
                                Icons.Filled.RepeatOne
                            } else {
                                Icons.Filled.Repeat
                            }
                            ShadowedGlassIcon(
                                imageVector = icon,
                                contentDescription = stringResource(R.string.cd_repeat),
                                tint = if (state.repeatMode != AurenRepeatMode.OFF) accentColor else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Compact centered Floating Glass Pill Dock for Player view navigation & audio tools
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassView(
                        modifier = Modifier.height(50.dp),
                        shape = CircleShape,
                        glassEffectStyle = GlassEffectStyle.CLEAR,
                        isInteractive = true,
                        tintColor = Color.White,
                        tintAlpha = 0.04f,
                        baseAlpha = 0.16f,
                        elevated = false,
                        borderAlpha = 0.12f,
                        darkScrimAlpha = 0f,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val lyricsActive = mode == PlayerViewMode.LYRICS
                            val queueActive = mode == PlayerViewMode.QUEUE
                            val styleActive = artworkStyle != PlayerArtworkStyle.FULL

                            @Composable
                            fun DockNavChip(
                                icon: ImageVector,
                                label: String,
                                active: Boolean,
                                testTag: String,
                                onClick: () -> Unit,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                                        )
                                        .border(
                                            width = if (active) 0.6.dp else 0.dp,
                                            color = if (active) Color.White.copy(alpha = 0.28f) else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .clickable(onClick = onClick)
                                        .padding(horizontal = if (active) 14.dp else 13.dp)
                                        .testTag(testTag),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ShadowedGlassIcon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (active) accentColor else Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(19.dp),
                                    )
                                    if (active) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                shadow = AurenGlassTextShadow,
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            DockNavChip(
                                icon = Icons.Rounded.FormatQuote,
                                label = stringResource(R.string.cd_lyrics),
                                active = lyricsActive,
                                testTag = "player_lyrics_toggle",
                                onClick = {
                                    mode = if (mode == PlayerViewMode.LYRICS) PlayerViewMode.ARTWORK else PlayerViewMode.LYRICS
                                },
                            )
                            DockNavChip(
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                label = stringResource(R.string.cd_queue),
                                active = queueActive,
                                testTag = "player_queue_toggle",
                                onClick = {
                                    mode = if (mode == PlayerViewMode.QUEUE) PlayerViewMode.ARTWORK else PlayerViewMode.QUEUE
                                },
                            )
                            DockNavChip(
                                icon = Icons.Rounded.Tune,
                                label = "EQ",
                                active = equalizerEnabled,
                                testTag = "player_eq_button",
                                onClick = { showEqSheet = true },
                            )
                            DockNavChip(
                                icon = Icons.Rounded.Style,
                                label = "Style",
                                active = styleActive,
                                testTag = "player_style_button",
                                onClick = { showStyleSheet = true },
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showEqSheet) {
        PlayerEqualizerSheet(
            equalizerEnabled = equalizerEnabled,
            selectedPreset = equalizerPreset,
            customBands = equalizerCustomBands,
            accentColor = accentColor,
            onToggleEnabled = onSetEqualizerEnabled,
            onSelectPreset = onSetEqualizerPreset,
            onChangeCustomBands = onSetEqualizerCustomBands,
            onDismiss = { showEqSheet = false },
        )
    }

    if (showStyleSheet) {
        PlayerArtworkStyleSheet(
            selected = artworkStyle,
            accentColor = accentColor,
            onSelect = onSetArtworkStyle,
            onDismiss = { showStyleSheet = false },
        )
    }
}

@Composable
private fun ArtworkPlayerBody(
    state: PlayerUiState,
    track: Track,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    artworkStyle: PlayerArtworkStyle,
    onJumpQueue: (Int) -> Unit,
    onOpenLyrics: () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    val queue = state.queue
    val hasPager = queue.size > 1 && state.currentIndex in queue.indices

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val scale by animateFloatAsState(
            targetValue = if (state.isPlaying) 1.0f else 0.93f,
            animationSpec = spring(stiffness = 220f, dampingRatio = 0.78f),
            label = "art_scale",
        )

        if (hasPager) {
            val pagerState = rememberPagerState(
                initialPage = state.currentIndex.coerceIn(0, queue.lastIndex),
                pageCount = { queue.size },
            )
            // Keep pager synced when track changes externally (Prev/Next/Auto-advance)
            LaunchedEffect(state.currentIndex) {
                if (state.currentIndex in queue.indices && pagerState.currentPage != state.currentIndex) {
                    pagerState.animateScrollToPage(state.currentIndex)
                }
            }
            // Trigger real track skip when user swipes artwork horizontally
            LaunchedEffect(pagerState.settledPage) {
                if (pagerState.settledPage != state.currentIndex && pagerState.settledPage in queue.indices) {
                    onJumpQueue(pagerState.settledPage)
                }
            }

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 36.dp),
                pageSpacing = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) { page ->
                val pageOffset = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                val itemTrack = queue[page].track
                val isActive = page == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            val s = (if (isActive) scale else 0.90f) * (1f - pageOffset * 0.08f)
                            scaleX = s
                            scaleY = s
                            alpha = 1f - (pageOffset * 0.45f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    StyledArtworkFrame(
                        url = itemTrack.artworkUrl,
                        title = itemTrack.title,
                        style = artworkStyle,
                        isPlaying = isActive && state.isPlaying,
                        accentColor = accentColor,
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center,
            ) {
                StyledArtworkFrame(
                    url = track.artworkUrl,
                    title = track.title,
                    style = artworkStyle,
                    isPlaying = state.isPlaying,
                    accentColor = accentColor,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        ArtworkLyricPreview(
            state = state,
            positionMsFlow = positionMsFlow,
            accentColor = accentColor,
            onClick = onOpenLyrics,
        )
    }
}

@Composable
private fun StyledArtworkFrame(
    url: String?,
    title: String,
    style: PlayerArtworkStyle,
    isPlaying: Boolean,
    accentColor: Color,
) {
    val reducedMotion = LocalReducedMotion.current
    val spinDeg = if ((style == PlayerArtworkStyle.VINYL || style == PlayerArtworkStyle.CASSETTE) && isPlaying && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "artwork_spin")
        val deg by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                tween(if (style == PlayerArtworkStyle.VINYL) 20_000 else 6_000, easing = LinearEasing),
                RepeatMode.Restart,
            ),
            label = "artwork_spin_deg",
        )
        deg
    } else 0f

    val tonearmAngleDeg by animateFloatAsState(
        targetValue = if (isPlaying) 0f else -20f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "tonearm_angle",
    )

    when (style) {
        PlayerArtworkStyle.VINYL -> {
            Box(modifier = Modifier.fillMaxSize()) {
                // Machined outer platter plinth shadow sitting subtly down-left to give gimbal clear room
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.86f)
                        .align(Alignment.BottomStart)
                        .offset(x = 6.dp, y = (-8).dp)
                        .shadow(30.dp, CircleShape, ambientColor = accentColor.copy(alpha = 0.34f), spotColor = Color.Black)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF282832), Color(0xFF101015), Color(0xFF22222A))
                            )
                        )
                        .padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Grooved vinyl platter & metallic sheen rotating smoothly
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .graphicsLayer { rotationZ = spinDeg },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2f
                            val c = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFF0A0A0D), Color(0xFF16161D), Color(0xFF0A0A0E)),
                                    center = c,
                                    radius = r,
                                ),
                                radius = r,
                                center = c,
                            )
                            // Dual subtle specular reflection wedges across grooves
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.13f),
                                        Color.Transparent,
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.09f),
                                        Color.Transparent,
                                    ),
                                    center = c,
                                ),
                                radius = r * 0.98f,
                                center = c,
                            )
                            // Concentric micro-grooves
                            var frac = 0.59f
                            while (frac < 0.975f) {
                                val alpha = if (((frac * 100f).toInt() % 3) == 0) 0.09f else 0.042f
                                drawCircle(
                                    color = Color.White.copy(alpha = alpha),
                                    radius = r * frac,
                                    center = c,
                                    style = Stroke(width = 1.dp.toPx() * 0.65f),
                                )
                                frac += 0.022f
                            }
                            // Run-out groove band near center label
                            drawCircle(
                                color = Color.White.copy(alpha = 0.12f),
                                radius = r * 0.575f,
                                center = c,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                            // Outer bevel lip
                            drawCircle(
                                color = Color.White.copy(alpha = 0.20f),
                                radius = r - 1.dp.toPx(),
                                center = c,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                        // Rotating center record label with cover artwork (or obsidian AUREN aperture art)
                        Box(
                            modifier = Modifier
                                .fillMaxSize(0.55f)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            AurenArtwork(
                                url = url,
                                contentDescription = title,
                                isCircular = true,
                                targetSizePx = 640,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Stationary brushed metallic spindle ring & center pin
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .shadow(4.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(Color(0xFFF2F2F6), Color(0xFF747480), Color(0xFF141418))
                                )
                            )
                            .border(
                                1.5.dp,
                                Brush.linearGradient(
                                    listOf(Color(0xFFEAEAEF), Color(0xFF5D5D66), Color(0xFFC8C8D2))
                                ),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A0A0D))
                        )
                    }
                }

                // Overhead brushed-silver S-arm tonearm assembly swinging smoothly with Play/Pause
                VinylTonearmOverlay(
                    armAngleDeg = tonearmAngleDeg,
                    isPlaying = isPlaying,
                    accentColor = accentColor,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        PlayerArtworkStyle.FRAMED -> {
            // Vintage gallery frame: warm antique bronze/wood outer bezel + cream matte + museum hairline
            Box(
                modifier = Modifier
                    .fillMaxSize(0.95f)
                    .shadow(30.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(alpha = 0.85f), spotColor = Color.Black)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF7B5B3B), Color(0xFF4B331F), Color(0xFF8C6944), Color(0xFF3E2918))
                        )
                    )
                    .padding(11.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Fine inner gilt fillet
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFFD5B57A).copy(alpha = 0.55f))
                        .padding(1.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFEDE6D6))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(1.dp, Color(0xFF2B2118).copy(alpha = 0.28f), RoundedCornerShape(1.dp))
                            .padding(1.dp),
                    ) {
                        AurenArtwork(
                            url = url,
                            contentDescription = title,
                            cornerRadius = 1.dp,
                            targetSizePx = 640,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        PlayerArtworkStyle.GLASS -> {
            // Optical Apple Liquid Glass floating bezel with real rim refraction & specular highlight
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxSize(0.96f)
                    .shadow(26.dp, RoundedCornerShape(30.dp), ambientColor = accentColor.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(30.dp),
                style = LiquidGlassStyle.CLEAR,
                tintColor = accentColor,
                tintAlpha = 0.16f,
                baseAlpha = 0.50f,
                elevated = true,
                blurRadius = 20.dp,
                borderAlpha = 0.38f,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.42f),
                                    Color.White.copy(alpha = 0.08f),
                                    accentColor.copy(alpha = 0.32f),
                                )
                            ),
                            RoundedCornerShape(30.dp),
                        )
                        .padding(14.dp),
                ) {
                    AurenArtwork(
                        url = url,
                        contentDescription = title,
                        cornerRadius = 20.dp,
                        targetSizePx = 640,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        PlayerArtworkStyle.CASSETTE -> {
            // Sculpted analog cassette deck housing with spinning reels and artwork label window
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .aspectRatio(1.22f)
                    .shadow(26.dp, RoundedCornerShape(18.dp), ambientColor = accentColor.copy(alpha = 0.26f), spotColor = Color.Black)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF282830), Color(0xFF17171C), Color(0xFF0F0F13))
                        )
                    )
                    .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
            ) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    // Top artwork label strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                    ) {
                        AurenArtwork(
                            url = url,
                            contentDescription = title,
                            cornerRadius = 10.dp,
                            targetSizePx = 640,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.62f))
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "SIDE A  •  AUREN",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.4.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White.copy(alpha = 0.85f),
                            )
                            Text(
                                text = "90 MIN",
                                style = AurenEditorialType.tabularMeta.copy(fontSize = 10.sp),
                                color = accentColor.copy(alpha = 0.92f),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Tape reel window
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A0A0D))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cy = size.height / 2f
                            val leftCx = size.width * 0.28f
                            val rightCx = size.width * 0.72f
                            val reelR = size.height * 0.34f
                            // Tape bar connecting reels
                            drawRoundRect(
                                color = Color(0xFF221E1A),
                                topLeft = Offset(leftCx, cy - reelR * 0.48f),
                                size = Size(rightCx - leftCx, reelR * 0.96f),
                                cornerRadius = CornerRadius(4f, 4f),
                            )
                            listOf(leftCx, rightCx).forEach { cx ->
                                // Magnetic spool ring
                                drawCircle(Color(0xFF2D2722), reelR * 1.15f, Offset(cx, cy))
                                // White inner hub
                                drawCircle(Color(0xFFECECF0), reelR * 0.68f, Offset(cx, cy))
                                // Rotating spokes
                                for (k in 0 until 6) {
                                    val ang = Math.toRadians((spinDeg + k * 60f).toDouble())
                                    val x1 = cx + (kotlin.math.cos(ang) * reelR * 0.26f).toFloat()
                                    val y1 = cy + (kotlin.math.sin(ang) * reelR * 0.26f).toFloat()
                                    val x2 = cx + (kotlin.math.cos(ang) * reelR * 0.66f).toFloat()
                                    val y2 = cy + (kotlin.math.sin(ang) * reelR * 0.66f).toFloat()
                                    drawLine(Color(0xFF141418), Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.2.dp.toPx())
                                }
                                drawCircle(Color(0xFF0A0A0D), reelR * 0.28f, Offset(cx, cy))
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Bottom magnetic housing bar with corner screws
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4A4A55))
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Box(Modifier.size(8.dp, 6.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF070709)))
                            Box(Modifier.size(8.dp, 6.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF070709)))
                        }
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4A4A55))
                        )
                    }
                }
            }
        }
        PlayerArtworkStyle.FULL -> {
            AurenArtwork(
                url = url,
                contentDescription = title,
                cornerRadius = 24.dp,
                targetSizePx = 640,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(26.dp, RoundedCornerShape(24.dp), ambientColor = accentColor.copy(alpha = 0.32f)),
            )
        }
    }
}

/**
 * Brushed-silver S-shaped audiophile tonearm with machined gimbal base, counterweight cylinder,
 * locking collar, angled headshell, graphite cartridge, and subtle accent stylus glow when playing.
 * Swings smoothly around the top-right pivot between groove (0 deg) and rest (-20 deg).
 */
@Composable
private fun VinylTonearmOverlay(
    armAngleDeg: Float,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = size.minDimension
        val pivot = Offset(w * 0.865f, h * 0.145f)

        // Small tonearm rest dock / cradle positioned beside the platter
        val restPos = Offset(w * 0.92f, h * 0.50f)
        drawRoundRect(
            color = Color(0xFF1F1F26),
            topLeft = Offset(restPos.x - s * 0.022f, restPos.y - s * 0.014f),
            size = Size(s * 0.044f, s * 0.028f),
            cornerRadius = CornerRadius(s * 0.01f, s * 0.01f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(restPos.x - s * 0.022f, restPos.y - s * 0.014f),
            size = Size(s * 0.044f, s * 0.028f),
            cornerRadius = CornerRadius(s * 0.01f, s * 0.01f),
            style = Stroke(width = 1.dp.toPx()),
        )

        // Machined stationary circular gimbal base housing
        val baseR = s * 0.095f
        drawCircle(
            color = Color.Black.copy(alpha = 0.60f),
            radius = baseR * 1.08f,
            center = pivot + Offset(2.dp.toPx(), 4.dp.toPx()),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF3E3E48), Color(0xFF1B1B22), Color(0xFF0E0E13)),
                center = pivot - Offset(baseR * 0.25f, baseR * 0.25f),
                radius = baseR * 1.35f,
            ),
            radius = baseR,
            center = pivot,
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFE6E6EC), Color(0xFF6B6B76), Color(0xFFC4C4CE)),
                start = pivot - Offset(baseR, baseR),
                end = pivot + Offset(baseR, baseR),
            ),
            radius = baseR - 1.dp.toPx(),
            center = pivot,
            style = Stroke(width = 1.5.dp.toPx()),
        )
        // Inner anodized gimbal ring
        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = baseR * 0.66f,
            center = pivot,
            style = Stroke(width = 1.dp.toPx()),
        )

        val metallicSilver = Brush.linearGradient(
            colors = listOf(Color(0xFFF3F3F7), Color(0xFF9A9AA6), Color(0xFFDEDEE6), Color(0xFF83838F)),
            start = Offset(pivot.x - s * 0.14f, pivot.y),
            end = Offset(pivot.x + s * 0.04f, pivot.y + s * 0.50f),
        )
        val tubeW = (s * 0.021f).coerceAtLeast(3.dp.toPx())

        // Rotating tonearm assembly anchored strictly on the gimbal pivot
        rotate(degrees = armAngleDeg, pivot = pivot) {
            val sArmPath = Path().apply {
                moveTo(pivot.x, pivot.y)
                cubicTo(
                    pivot.x + s * 0.028f, pivot.y + s * 0.16f,
                    pivot.x - s * 0.028f, pivot.y + s * 0.25f,
                    pivot.x - s * 0.048f, pivot.y + s * 0.34f,
                )
                cubicTo(
                    pivot.x - s * 0.068f, pivot.y + s * 0.42f,
                    pivot.x - s * 0.092f, pivot.y + s * 0.455f,
                    pivot.x - s * 0.105f, pivot.y + s * 0.49f,
                )
            }
            val tip = Offset(pivot.x - s * 0.105f, pivot.y + s * 0.49f)
            val cwStart = Offset(pivot.x + s * 0.014f, pivot.y - s * 0.028f)
            val cwEnd = Offset(pivot.x + s * 0.044f, pivot.y - s * 0.072f)

            // 1. Soft elevated drop shadow under the S-arm & headshell
            val shadowOffset = Offset(-3.5.dp.toPx(), 6.dp.toPx())
            val shadowPath = Path().apply {
                moveTo(pivot.x + shadowOffset.x, pivot.y + shadowOffset.y)
                cubicTo(
                    pivot.x + s * 0.028f + shadowOffset.x, pivot.y + s * 0.16f + shadowOffset.y,
                    pivot.x - s * 0.028f + shadowOffset.x, pivot.y + s * 0.25f + shadowOffset.y,
                    pivot.x - s * 0.048f + shadowOffset.x, pivot.y + s * 0.34f + shadowOffset.y,
                )
                cubicTo(
                    pivot.x - s * 0.068f + shadowOffset.x, pivot.y + s * 0.42f + shadowOffset.y,
                    pivot.x - s * 0.092f + shadowOffset.x, pivot.y + s * 0.455f + shadowOffset.y,
                    tip.x + shadowOffset.x, tip.y + shadowOffset.y,
                )
            }
            drawPath(
                path = shadowPath,
                color = Color.Black.copy(alpha = 0.48f),
                style = Stroke(width = tubeW * 1.45f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // 2. Counterweight shaft & brushed cylinder behind the pivot
            drawLine(
                brush = metallicSilver,
                start = pivot,
                end = cwEnd,
                strokeWidth = tubeW * 1.05f,
                cap = StrokeCap.Round,
            )
            rotate(degrees = 33f, pivot = cwStart) {
                val cwW = s * 0.072f
                val cwH = s * 0.056f
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF565660), Color(0xFFDCDCE4), Color(0xFF90909C), Color(0xFF45454E)),
                        startX = cwStart.x - cwW / 2f,
                        endX = cwStart.x + cwW / 2f,
                    ),
                    topLeft = Offset(cwStart.x - cwW / 2f, cwStart.y - cwH),
                    size = Size(cwW, cwH),
                    cornerRadius = CornerRadius(s * 0.012f, s * 0.012f),
                )
                // Tracking-force dial notch line
                drawLine(
                    color = Color.White.copy(alpha = 0.48f),
                    start = Offset(cwStart.x - cwW * 0.36f, cwStart.y - cwH * 0.25f),
                    end = Offset(cwStart.x + cwW * 0.36f, cwStart.y - cwH * 0.25f),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // 3. Brushed-silver curved S-arm tube
            drawPath(
                path = sArmPath,
                brush = metallicSilver,
                style = Stroke(width = tubeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            // Fine top specular reflection line along the S-arm
            drawPath(
                path = sArmPath,
                color = Color.White.copy(alpha = 0.55f),
                style = Stroke(width = (tubeW * 0.28f).coerceAtLeast(1.dp.toPx()), cap = StrokeCap.Round),
            )

            // 4. Locking collar nut where S-arm meets angled headshell
            drawCircle(
                color = Color(0xFF2D2D36),
                radius = tubeW * 0.85f,
                center = tip,
            )
            drawCircle(
                color = Color(0xFFE5E5EC),
                radius = tubeW * 0.58f,
                center = tip,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // 5. Angled brushed headshell + dark graphite cartridge + finger lift + live stylus tip
            rotate(degrees = 24f, pivot = tip) {
                val hsW = s * 0.058f
                val hsH = s * 0.115f
                val hsTopLeft = Offset(tip.x - hsW / 2f, tip.y - s * 0.004f)

                // Soft shadow under headshell
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.55f),
                    topLeft = hsTopLeft + Offset(-2.dp.toPx(), 4.dp.toPx()),
                    size = Size(hsW, hsH),
                    cornerRadius = CornerRadius(s * 0.014f, s * 0.014f),
                )
                // Dark graphite cartridge protruding slightly under front of headshell
                val cartW = hsW * 0.72f
                val cartH = hsH * 0.42f
                drawRoundRect(
                    color = Color(0xFF14141A),
                    topLeft = Offset(tip.x - cartW / 2f, hsTopLeft.y + hsH - cartH * 0.55f),
                    size = Size(cartW, cartH),
                    cornerRadius = CornerRadius(s * 0.008f, s * 0.008f),
                )
                // Brushed aluminum headshell body
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFECECF2), Color(0xFF9F9FAC), Color(0xFF565660)),
                        startY = hsTopLeft.y,
                        endY = hsTopLeft.y + hsH,
                    ),
                    topLeft = hsTopLeft,
                    size = Size(hsW, hsH * 0.88f),
                    cornerRadius = CornerRadius(s * 0.014f, s * 0.014f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.35f),
                    topLeft = hsTopLeft,
                    size = Size(hsW, hsH * 0.88f),
                    cornerRadius = CornerRadius(s * 0.014f, s * 0.014f),
                    style = Stroke(width = 0.8.dp.toPx()),
                )
                // Dual mounting screw dots on headshell
                drawCircle(
                    color = Color(0xFF1C1C22),
                    radius = s * 0.007f,
                    center = Offset(tip.x - hsW * 0.2f, hsTopLeft.y + hsH * 0.34f),
                )
                drawCircle(
                    color = Color(0xFF1C1C22),
                    radius = s * 0.007f,
                    center = Offset(tip.x + hsW * 0.2f, hsTopLeft.y + hsH * 0.34f),
                )
                // Small angled cueing finger-lift tab
                drawLine(
                    color = Color(0xFFE6E6EC),
                    start = Offset(hsTopLeft.x + hsW * 0.9f, hsTopLeft.y + hsH * 0.45f),
                    end = Offset(hsTopLeft.x + hsW * 1.48f, hsTopLeft.y + hsH * 0.62f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Subtle glowing stylus tip indicator when actively tracking the groove
                val stylusPos = Offset(tip.x, hsTopLeft.y + hsH + s * 0.01f)
                if (isPlaying) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.85f), Color.Transparent),
                            center = stylusPos,
                            radius = s * 0.042f,
                        ),
                        radius = s * 0.042f,
                        center = stylusPos,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = s * 0.008f,
                        center = stylusPos,
                    )
                }
            }

            // 6. Gimbal top yoke & bearing cap screw (sits visually on top of arm pivot)
            val capR = baseR * 0.46f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF0F0F5), Color(0xFF8C8C98), Color(0xFF282830)),
                    center = pivot - Offset(capR * 0.25f, capR * 0.25f),
                    radius = capR * 1.3f,
                ),
                radius = capR,
                center = pivot,
            )
            drawCircle(
                color = Color(0xFF15151B),
                radius = capR * 0.34f,
                center = pivot,
            )
            drawLine(
                color = Color.White.copy(alpha = 0.42f),
                start = Offset(pivot.x - capR * 0.22f, pivot.y),
                end = Offset(pivot.x + capR * 0.22f, pivot.y),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}

@Composable
private fun ArtworkLyricPreview(
    state: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val doc = state.lyrics
    val lineText = if (doc != null && doc.isSynced && doc.lines.isNotEmpty()) {
        val idx = LyricsParser.findActiveLineIndex(doc.lines, positionMs)
        doc.lines.getOrNull(idx)?.text
    } else null

    if (!lineText.isNullOrBlank()) {
        Text(
            text = lineText,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = accentColor.copy(alpha = 0.90f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .clickable(onClick = onClick),
        )
    } else {
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun PlayerSeekSection(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeek: (Long) -> Unit,
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val dur = durationMs.coerceAtLeast(0L)
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFrac by remember { mutableFloatStateOf(0f) }

    val progress = if (scrubbing) {
        scrubFrac
    } else if (dur > 0L) {
        (positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val displayedPos = if (scrubbing && dur > 0L) {
        (scrubFrac * dur).toLong()
    } else positionMs

    Column(modifier = Modifier.fillMaxWidth()) {
        WaveProgressSlider(
            value = progress,
            isPlaying = isPlaying,
            activeColor = accentColor,
            highlightColor = Color.White,
            inactiveColor = Color.White.copy(alpha = 0.16f),
            onValueChange = { f ->
                scrubbing = true
                scrubFrac = f
            },
            onValueChangeFinished = { f ->
                scrubbing = false
                if (dur > 0L) onSeek((f * dur).toLong())
            },
            modifier = Modifier.testTag("player_seek_slider"),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatDuration(displayedPos), style = AurenEditorialType.tabularMeta, color = AurenTextSecondary)
            Text(formatDuration(dur), style = AurenEditorialType.tabularMeta, color = AurenTextMuted)
        }
    }
}

@Composable
private fun AmbientLyricsBody(
    state: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    autoScroll: Boolean,
    onSeek: (Long) -> Unit,
    onRefresh: () -> Unit,
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val reducedMotion = LocalReducedMotion.current
    val doc = state.lyrics
    var fontSizeTier by remember { mutableIntStateOf(1) } // 0 = S, 1 = M, 2 = L
    val baseSp = when (fontSizeTier) {
        0 -> 19.sp
        2 -> 28.sp
        else -> 23.sp
    }

    val pulseAlpha = if (state.isPlaying && !reducedMotion) {
        val t = rememberInfiniteTransition(label = "lyric_glow")
        val a by t.animateFloat(
            initialValue = 0.10f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Reverse),
            label = "glow_a",
        )
        a
    } else 0.12f

    Box(modifier = Modifier.fillMaxSize()) {
        // Ambient halo behind active lyric line
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = pulseAlpha), Color.Transparent),
                        radius = 520f,
                    )
                )
        )

        when {
            state.isLoadingLyrics -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp)
                }
            }
            doc == null || (doc.lines.isEmpty() && doc.plainText.isNullOrBlank()) -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.FormatQuote, null, tint = AurenTextMuted, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("No lyrics available", style = AurenEditorialType.serifSection, color = AurenTextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        state.lyricsError ?: "We couldn't find synchronized lyrics for this track.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AurenTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    GlassControlPill(
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(onClick = onRefresh),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Refresh, null, tint = AurenTextPrimary, modifier = Modifier.size(16.dp))
                            Text("Retry lyrics", style = MaterialTheme.typography.labelLarge, color = AurenTextPrimary)
                        }
                    }
                }
            }
            doc.isSynced && doc.lines.isNotEmpty() -> {
                val activeIdx = LyricsParser.findActiveLineIndex(doc.lines, positionMs)
                LaunchedEffect(activeIdx, autoScroll) {
                    if (autoScroll && activeIdx >= 0) {
                        listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                    }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 60.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(doc.lines) { idx, line ->
                        val isActive = idx == activeIdx
                        val dist = abs(idx - activeIdx)
                        val alpha = when {
                            isActive -> 1f
                            dist == 1 -> 0.56f
                            dist == 2 -> 0.34f
                            else -> 0.20f
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSeek(line.timestampMs) }
                                .padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = if (isActive) baseSp * 1.12f else baseSp,
                                    lineHeight = (if (isActive) baseSp * 1.12f else baseSp) * 1.28f,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = (if (isActive) AurenTextPrimary else AurenTextSecondary).copy(alpha = alpha),
                            )
                            if (isActive) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = formatDuration(line.timestampMs),
                                    style = AurenEditorialType.tabularMeta,
                                    color = accentColor,
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 48.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Text(
                            text = doc.plainText ?: "",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseSp * 0.85f,
                                lineHeight = baseSp * 1.25f,
                            ),
                            color = AurenTextPrimary.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }

        // Subtle font-size toggle pill at top-right of lyrics stage
        IconButton(
            onClick = { fontSizeTier = (fontSizeTier + 1) % 3 },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .testTag("lyrics_font_size_toggle"),
        ) {
            GlassControlPill(modifier = Modifier.size(38.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.FormatSize, "Cycle lyrics font size", tint = AurenTextPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DragDropQueueBody(
    state: PlayerUiState,
    accentColor: Color,
    onJump: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
) {
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 64.dp.toPx() }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${state.queue.size} in queue",
                style = MaterialTheme.typography.titleSmall,
                color = AurenTextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onSaveAsPlaylist, modifier = Modifier.testTag("queue_save_button")) {
                    Icon(Icons.Filled.Save, "Save queue as playlist", tint = AurenTextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onClear, modifier = Modifier.testTag("queue_clear_button")) {
                    Icon(Icons.Filled.DeleteSweep, "Clear queue", tint = AurenTextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (state.queue.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Your queue is empty.", style = MaterialTheme.typography.bodyMedium, color = AurenTextSecondary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(state.queue, key = { _, item -> item.queueId }) { idx, qItem ->
                    val isCurrent = idx == state.currentIndex
                    val isDragging = draggingIndex == idx
                    val elevation by animateDpAsState(if (isDragging) 10.dp else 0.dp, label = "q_elev")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragDeltaY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            }
                            .shadow(elevation, RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    isDragging -> Color(0xFF23232A)
                                    isCurrent -> accentColor.copy(alpha = 0.14f)
                                    else -> Color.White.copy(alpha = 0.03f)
                                }
                            )
                            .clickable { onJump(idx) }
                            .padding(start = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Drag handle for reordering
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .pointerInput(qItem.queueId, state.queue.size) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggingIndex = idx
                                            dragDeltaY = 0f
                                        },
                                        onDragEnd = {
                                            draggingIndex = null
                                            dragDeltaY = 0f
                                        },
                                        onDragCancel = {
                                            draggingIndex = null
                                            dragDeltaY = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val curIdx = draggingIndex ?: return@detectVerticalDragGestures
                                            dragDeltaY += dragAmount
                                            val targetShift = (dragDeltaY / rowHeightPx).toInt()
                                            if (targetShift != 0) {
                                                val targetIdx = (curIdx + targetShift).coerceIn(0, state.queue.lastIndex)
                                                if (targetIdx != curIdx) {
                                                    onMove(curIdx, targetIdx)
                                                    draggingIndex = targetIdx
                                                    dragDeltaY -= (targetIdx - curIdx) * rowHeightPx
                                                }
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.DragHandle,
                                contentDescription = "Reorder track",
                                tint = if (isDragging) accentColor else AurenTextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        AurenArtwork(
                            url = qItem.track.artworkUrl,
                            contentDescription = qItem.track.title,
                            cornerRadius = 8.dp,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                qItem.track.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isCurrent) accentColor else AurenTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (isCurrent) "Now playing • ${qItem.track.artist}" else qItem.track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = AurenTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onRemove(idx) }) {
                            Icon(Icons.Filled.Close, "Remove from queue", tint = AurenTextMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
