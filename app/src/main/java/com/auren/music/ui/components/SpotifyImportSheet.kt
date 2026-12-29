package com.auren.music.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auren.music.data.spotify.SpotifyImportState
import com.auren.music.data.spotify.SpotifyPlaylistImporter
import com.auren.music.domain.model.Track
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

val SpotifyEmerald = Color(0xFF1DB954)

@Composable
fun SpotifyImportSheet(
    state: SpotifyImportState,
    onStartImport: (String) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onCompletedOpenPlaylist: (Long) -> Unit,
) {
    val extras = LocalAurenColors.current
    val accent = extras.adaptive.vibrant
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }
    val isLinkValid = remember(urlInput) { SpotifyPlaylistImporter.parsePlaylistId(urlInput) != null }
    val isBusy = state is SpotifyImportState.FetchingPlaylist ||
        state is SpotifyImportState.Matching ||
        state is SpotifyImportState.Saving

    BackHandler {
        if (isBusy) onCancel() else onDismiss()
    }

    // Automatically open the newly created playlist right after the brief celebratory beat.
    LaunchedEffect(state) {
        if (state is SpotifyImportState.Completed) {
            delay(1_100L)
            onCompletedOpenPlaylist(state.playlistId)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!isBusy) onDismiss() },
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassView(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("spotify_import_sheet"),
            shape = RoundedCornerShape(30.dp),
            glassEffectStyle = GlassEffectStyle.CLEAR,
            isInteractive = false,
            tintColor = SpotifyEmerald,
            tintAlpha = 0.06f,
            baseAlpha = 0.34f,
            elevated = true,
            borderAlpha = 0.18f,
            darkScrimAlpha = 0.24f,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(SpotifyEmerald),
                        )
                        Text(
                            text = "Import from Spotify",
                            style = MaterialTheme.typography.titleMedium.copy(shadow = AurenGlassTextShadow),
                            color = Color.White,
                        )
                    }
                    IconButton(
                        onClick = { if (isBusy) onCancel() else onDismiss() },
                        modifier = Modifier.testTag("spotify_import_close"),
                    ) {
                        ShadowedGlassIcon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Orbital harmonic animation hub
                val targetProgress = when (state) {
                    is SpotifyImportState.Matching -> if (state.total > 0) state.processed.toFloat() / state.total.toFloat() else 0f
                    is SpotifyImportState.Saving -> 0.98f
                    is SpotifyImportState.Completed -> 1f
                    else -> 0f
                }
                val artworkUrl = when (state) {
                    is SpotifyImportState.Matching -> state.playlistArtworkUrl
                    is SpotifyImportState.Saving -> state.playlistArtworkUrl
                    is SpotifyImportState.Completed -> state.playlistArtworkUrl
                    else -> null
                }
                SpotifyOrbitalHub(
                    state = state,
                    progress = targetProgress,
                    artworkUrl = artworkUrl,
                    accentColor = accent,
                    modifier = Modifier.size(164.dp),
                )

                Spacer(Modifier.height(14.dp))

                AnimatedContent(
                    targetState = state::class,
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInVertically { it / 6 }) togetherWith fadeOut(tween(180))
                    },
                    label = "spotify_import_stage",
                ) { _ ->
                    when (state) {
                        SpotifyImportState.Idle -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Bring your Spotify playlists home",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        shadow = AurenGlassTextShadow,
                                    ),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Paste any public Spotify playlist link — no login required.",
                                    style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))

                                TextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            width = 1.dp,
                                            color = if (isLinkValid) SpotifyEmerald.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(18.dp),
                                        )
                                        .testTag("spotify_url_input"),
                                    placeholder = {
                                        Text(
                                            "https://open.spotify.com/playlist/...",
                                            color = Color.White.copy(alpha = 0.45f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = null,
                                            tint = if (isLinkValid) SpotifyEmerald else Color.White.copy(alpha = 0.7f),
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                                    urlInput = it
                                                }
                                            },
                                            modifier = Modifier.testTag("spotify_paste_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = "Paste link",
                                                tint = SpotifyEmerald,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = { if (isLinkValid) onStartImport(urlInput) },
                                    ),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.White.copy(alpha = 0.08f),
                                        unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        cursorColor = SpotifyEmerald,
                                    ),
                                )

                                if (urlInput.isNotBlank() && !isLinkValid) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Use a public open.spotify.com/playlist/ link",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFB74D),
                                    )
                                }

                                Spacer(Modifier.height(16.dp))

                                Button(
                                    onClick = { onStartImport(urlInput) },
                                    enabled = isLinkValid,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SpotifyEmerald,
                                        contentColor = Color(0xFF06160C),
                                        disabledContainerColor = Color.White.copy(alpha = 0.14f),
                                        disabledContentColor = Color.White.copy(alpha = 0.45f),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("spotify_start_import_button"),
                                ) {
                                    Text(
                                        text = "Import playlist",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }

                        SpotifyImportState.FetchingPlaylist -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Reading Spotify playlist…",
                                    style = MaterialTheme.typography.titleMedium.copy(shadow = AurenGlassTextShadow),
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Fetching tracklist and cover art",
                                    style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                                    color = Color.White.copy(alpha = 0.74f),
                                )
                                Spacer(Modifier.height(16.dp))
                                TextButton(
                                    onClick = onCancel,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Cancel", color = Color.White.copy(alpha = 0.8f))
                                }
                            }
                        }

                        is SpotifyImportState.Matching -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = state.playlistTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        shadow = AurenGlassTextShadow,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = buildString {
                                        append("${state.matchedCount} / ${state.total} matched")
                                        if (state.skippedCount > 0) append(" · ${state.skippedCount} skipped")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SpotifyEmerald,
                                )
                                if (state.currentTrackTitle.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Finding: ${state.currentTrackTitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.68f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (state.recentMatches.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        state.recentMatches.take(3).forEach { track ->
                                            key(track.compositeKey) {
                                                MatchedTrackPreviewRow(track = track)
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                TextButton(
                                    onClick = onCancel,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Cancel", color = Color.White.copy(alpha = 0.8f))
                                }
                            }
                        }

                        is SpotifyImportState.Saving -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Saving '${state.playlistTitle}'…",
                                    style = MaterialTheme.typography.titleMedium.copy(shadow = AurenGlassTextShadow),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Adding ${state.matchedCount} tracks to your library",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SpotifyEmerald,
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }

                        is SpotifyImportState.Completed -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Playlist ready!",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        shadow = AurenGlassTextShadow,
                                    ),
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = buildString {
                                        append("Saved ${state.matchedCount} tracks to '${state.playlistTitle}'")
                                        if (state.skippedCount > 0) append(" (${state.skippedCount} unavailable)")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SpotifyEmerald,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                        }

                        is SpotifyImportState.Error -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Import couldn't finish",
                                    style = MaterialTheme.typography.titleMedium.copy(shadow = AurenGlassTextShadow),
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Text("Close", color = Color.White.copy(alpha = 0.8f))
                                    }
                                    Button(
                                        onClick = onRetry,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SpotifyEmerald,
                                            contentColor = Color(0xFF06160C),
                                        ),
                                        modifier = Modifier.weight(1.3f).height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Try again", fontWeight = FontWeight.SemiBold)
                                    }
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
private fun SpotifyOrbitalHub(
    state: SpotifyImportState,
    progress: Float,
    artworkUrl: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "spotify_orbit")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4_200, easing = LinearEasing), RepeatMode.Restart),
        label = "spin_deg",
    )
    val counterSpinDeg by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(6_200, easing = LinearEasing), RepeatMode.Restart),
        label = "counter_spin",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1_300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "orbit_progress",
    )
    val isActive = state is SpotifyImportState.FetchingPlaylist ||
        state is SpotifyImportState.Matching ||
        state is SpotifyImportState.Saving
    val isCompleted = state is SpotifyImportState.Completed
    val isError = state is SpotifyImportState.Error

    val centerScale by animateFloatAsState(
        targetValue = if (isCompleted) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "center_scale",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            // Ambient radial glow fusing Spotify emerald with AUREN's dynamic accent
            val glowColor = when {
                isError -> Color(0xFFFF6E6E)
                isCompleted -> SpotifyEmerald
                else -> SpotifyEmerald
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = if (isActive || isCompleted) 0.28f * pulse else 0.16f),
                        accentColor.copy(alpha = if (isActive) 0.12f else 0.05f),
                        Color.Transparent,
                    ),
                    center = c,
                    radius = maxR,
                ),
                radius = maxR,
                center = c,
            )

            // Outer subtle guide track
            val trackR = maxR * 0.86f
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = trackR,
                center = c,
                style = Stroke(width = 4.dp.toPx()),
            )

            // Live filling progress arc (or pulsing indeterminate arc while fetching)
            when {
                state is SpotifyImportState.FetchingPlaylist -> {
                    rotate(spinDeg, pivot = c) {
                        drawArc(
                            color = SpotifyEmerald,
                            startAngle = -90f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(c.x - trackR, c.y - trackR),
                            size = Size(trackR * 2f, trackR * 2f),
                            style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
                smoothProgress > 0.01f -> {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(SpotifyEmerald, accentColor, SpotifyEmerald),
                            center = c,
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * smoothProgress,
                        useCenter = false,
                        topLeft = Offset(c.x - trackR, c.y - trackR),
                        size = Size(trackR * 2f, trackR * 2f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            // Inner counter-rotating orbital harmonic ring with glowing bead
            val innerR = maxR * 0.68f
            rotate(if (isActive) counterSpinDeg else 0f, pivot = c) {
                drawArc(
                    color = (if (isError) Color(0xFFFF6E6E) else accentColor).copy(alpha = if (isActive) 0.45f else 0.22f),
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(c.x - innerR, c.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = SpotifyEmerald.copy(alpha = if (isActive) 0.62f else 0.28f),
                    startAngle = 200f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(c.x - innerR, c.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
                if (isActive) {
                    val beadRad = Math.toRadians(20.0)
                    val bx = c.x + innerR * cos(beadRad).toFloat()
                    val by = c.y + innerR * sin(beadRad).toFloat()
                    drawCircle(color = SpotifyEmerald, radius = 4.dp.toPx(), center = Offset(bx, by))
                }
            }
        }

        // Center focal badge / real Spotify cover art
        Box(
            modifier = Modifier
                .size(86.dp)
                .scale(centerScale)
                .clip(CircleShape)
                .background(Color(0xFF0E1412))
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isCompleted -> {
                    AnimatedVisibility(
                        visible = true,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(SpotifyEmerald.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Import complete",
                                tint = SpotifyEmerald,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                }
                isError -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Import error",
                        tint = Color(0xFFFF7A7A),
                        modifier = Modifier.size(36.dp),
                    )
                }
                !artworkUrl.isNullOrBlank() -> {
                    AurenArtwork(
                        url = artworkUrl,
                        contentDescription = "Spotify playlist cover",
                        cornerRadius = 44.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = SpotifyEmerald,
                        modifier = Modifier
                            .size(36.dp)
                            .alpha(if (isActive) pulse.coerceIn(0.65f, 1f) else 0.92f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchedTrackPreviewRow(track: Track) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AurenArtwork(
            url = track.artworkUrl,
            contentDescription = track.title,
            cornerRadius = 10.dp,
            modifier = Modifier.size(38.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.labelLarge.copy(shadow = AurenGlassTextShadow),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.labelSmall,
                color = AurenTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "Matched",
            tint = SpotifyEmerald,
            modifier = Modifier.size(16.dp),
        )
    }
}
