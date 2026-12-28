package com.auren.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auren.music.BuildConfig
import com.auren.music.data.local.prefs.AudioQualityPreference
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.DownloadQualityPreference
import com.auren.music.domain.model.LibrarySortOrder
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.MiniPlayerStyle
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.domain.model.Track
import androidx.compose.runtime.CompositionLocalProvider
import com.auren.music.ui.components.LocalLiquidGlassBackdrop
import com.auren.music.ui.components.PlayerEqualizerSheet
import com.auren.music.ui.components.liquidGlassBackdropSource
import com.auren.music.ui.components.rememberLiquidGlassBackdropState
import com.auren.music.ui.screens.settings.AboutSettingsContent
import com.auren.music.ui.screens.settings.AppearanceSettingsContent
import com.auren.music.ui.screens.settings.AudioSettingsContent
import com.auren.music.ui.screens.settings.DownloadsSettingsContent
import com.auren.music.ui.screens.settings.LibrarySettingsContent
import com.auren.music.ui.screens.settings.LyricsSettingsContent
import com.auren.music.ui.screens.settings.PlaybackSettingsContent
import com.auren.music.ui.screens.settings.SettingsActionRow
import com.auren.music.ui.screens.settings.SettingsCategory
import com.auren.music.ui.screens.settings.SettingsConfirmDialog
import com.auren.music.ui.screens.settings.SettingsConfirmRequest
import com.auren.music.ui.screens.settings.SettingsGlassCard
import com.auren.music.ui.screens.settings.SettingsHubTile
import com.auren.music.ui.screens.settings.SettingsLicensesDialog
import com.auren.music.ui.screens.settings.SettingsRowDivider
import com.auren.music.ui.screens.settings.SettingsSearchBar
import com.auren.music.ui.screens.settings.SettingsSectionLabel
import com.auren.music.ui.screens.settings.SettingsSubHeader
import com.auren.music.ui.screens.settings.StorageSettingsContent
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors
import com.auren.music.ui.theme.LocalReducedMotion
import com.auren.music.ui.viewmodel.SettingsStorageStats
import kotlinx.coroutines.flow.StateFlow

private data class SettingsSearchEntry(
    val title: String,
    val subtitle: String,
    val category: SettingsCategory,
    val icon: ImageVector,
    val keywords: String,
    val trailingValue: String? = null,
    val onOpen: () -> Unit,
)

@Composable
fun SettingsScreen(
    settings: AurenSettings,
    storageStats: SettingsStorageStats,
    currentTrack: Track?,
    isPlaying: Boolean,
    durationMs: Long,
    positionMsFlow: StateFlow<Long>,
    innerTubeDiagnostic: String,
    downloadCount: Int,
    onRefreshStorageStats: () -> Unit,
    onBack: () -> Unit,
    onSetAmoled: (Boolean) -> Unit,
    onSetCrimsonIntensity: (Float) -> Unit,
    onSetDynamicColors: (Boolean) -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onSetArtworkStyle: (PlayerArtworkStyle) -> Unit,
    onSetMiniPlayerStyle: (MiniPlayerStyle) -> Unit,
    onSetAudioQuality: (AudioQualityPreference) -> Unit,
    onSetDownloadQuality: (DownloadQualityPreference) -> Unit,
    onSetGapless: (Boolean) -> Unit,
    onSetCrossfade: (Int) -> Unit,
    onSetVolumeNormalization: (Boolean) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqPreset: (String) -> Unit,
    onSetEqCustomBands: (List<Float>) -> Unit,
    onSetLyricsPrimary: (LyricsSourceId) -> Unit,
    onSetAutoScrollLyrics: (Boolean) -> Unit,
    onSetShowTranslation: (Boolean) -> Unit,
    onSetWifiOnlyDownloads: (Boolean) -> Unit,
    onSetDefaultLibrarySort: (LibrarySortOrder) -> Unit,
    onScanLocalMedia: () -> Unit,
    onClearImageCache: () -> Unit,
    onClearHomeFeedCache: () -> Unit,
    onClearLyricsCache: () -> Unit,
    onClearPaletteCache: () -> Unit,
    onClearAllCaches: () -> Unit,
    onClearHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSetJourneyMemoriesEnabled: (Boolean) -> Unit = {},
    onSetJourneyArrivalPromptEnabled: (Boolean) -> Unit = {},
    onClearJourneyTrails: () -> Unit = {},
    onClearAllJourneys: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activeCategory by remember { mutableStateOf(SettingsCategory.HUB) }
    var searchQuery by remember { mutableStateOf("") }
    var confirmRequest by remember { mutableStateOf<SettingsConfirmRequest?>(null) }
    var showLicenses by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var expandWhatIsAuren by remember { mutableStateOf(false) }
    var expandChangelog by remember { mutableStateOf(false) }

    val extras = LocalAurenColors.current
    val reducedMotion = LocalReducedMotion.current
    val accent = extras.adaptive.vibrant

    // Refresh real disk & Room cache metrics when Settings opens or Storage is entered
    LaunchedEffect(activeCategory) {
        if (activeCategory == SettingsCategory.HUB || activeCategory == SettingsCategory.STORAGE) {
            onRefreshStorageStats()
        }
    }

    val handleBack: () -> Unit = {
        when {
            activeCategory != SettingsCategory.HUB -> activeCategory = SettingsCategory.HUB
            searchQuery.isNotEmpty() -> searchQuery = ""
            else -> onBack()
        }
    }
    BackHandler(onBack = handleBack)

    val searchIndex = remember(settings, storageStats, downloadCount) {
        val totalCache = SettingsStorageStats.formatBytes(storageStats.totalDiskCacheBytes)
        listOf(
            SettingsSearchEntry(
                title = "Streaming quality",
                subtitle = "Preferred audio bitrate",
                category = SettingsCategory.PLAYBACK,
                icon = Icons.Filled.PlayArrow,
                keywords = "stream bitrate audio quality low balanced high data saver",
                trailingValue = settings.audioQuality.label,
                onOpen = { activeCategory = SettingsCategory.PLAYBACK },
            ),
            SettingsSearchEntry(
                title = "Gapless playback",
                subtitle = "Eliminate silence between tracks",
                category = SettingsCategory.PLAYBACK,
                icon = Icons.Filled.PlayArrow,
                keywords = "gapless seamless transition pause silence",
                trailingValue = if (settings.gaplessPlayback) "On" else "Off",
                onOpen = { activeCategory = SettingsCategory.PLAYBACK },
            ),
            SettingsSearchEntry(
                title = "Crossfade",
                subtitle = "Blend ending of tracks",
                category = SettingsCategory.PLAYBACK,
                icon = Icons.Filled.PlayArrow,
                keywords = "crossfade fade blend mix seconds overlap",
                trailingValue = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
                onOpen = { activeCategory = SettingsCategory.PLAYBACK },
            ),
            SettingsSearchEntry(
                title = "Equalizer & presets",
                subtitle = "5-band EQ curve and studio presets",
                category = SettingsCategory.AUDIO,
                icon = Icons.Filled.GraphicEq,
                keywords = "eq equalizer bass treble vocal warmth rock acoustic flat custom bands fader",
                trailingValue = if (settings.equalizerEnabled) settings.equalizerPreset else "Off",
                onOpen = { activeCategory = SettingsCategory.AUDIO },
            ),
            SettingsSearchEntry(
                title = "Manual 5-band equalizer",
                subtitle = "Open studio vertical fader sheet directly",
                category = SettingsCategory.AUDIO,
                icon = Icons.Filled.GraphicEq,
                keywords = "manual eq slider fader 60hz 230hz 910hz 3.6khz 14khz custom",
                onOpen = { showEqSheet = true },
            ),
            SettingsSearchEntry(
                title = "Volume normalization",
                subtitle = "Balance loudness across albums",
                category = SettingsCategory.AUDIO,
                icon = Icons.Filled.GraphicEq,
                keywords = "volume loudness normalize gain replaygain",
                trailingValue = if (settings.volumeNormalization) "On" else "Off",
                onOpen = { activeCategory = SettingsCategory.AUDIO },
            ),
            SettingsSearchEntry(
                title = "Audio output device",
                subtitle = "Android media volume & speaker output",
                category = SettingsCategory.AUDIO,
                icon = Icons.Filled.GraphicEq,
                keywords = "bluetooth speaker headphones output device audio",
                onOpen = { activeCategory = SettingsCategory.AUDIO },
            ),
            SettingsSearchEntry(
                title = "Pure black OLED mode",
                subtitle = "True #000000 background canvas",
                category = SettingsCategory.APPEARANCE,
                icon = Icons.Filled.ColorLens,
                keywords = "oled amoled black dark theme canvas screen battery",
                trailingValue = if (settings.amoledBlack) "On" else "Off",
                onOpen = { activeCategory = SettingsCategory.APPEARANCE },
            ),
            SettingsSearchEntry(
                title = "Adaptive artwork colors",
                subtitle = "Match accents to active cover art",
                category = SettingsCategory.APPEARANCE,
                icon = Icons.Filled.ColorLens,
                keywords = "dynamic colors palette theme accent glow tint",
                trailingValue = if (settings.dynamicArtworkColors) "On" else "Off",
                onOpen = { activeCategory = SettingsCategory.APPEARANCE },
            ),
            SettingsSearchEntry(
                title = "Player artwork style",
                subtitle = "Full, Vinyl, Vintage Frame, Glass, Cassette",
                category = SettingsCategory.APPEARANCE,
                icon = Icons.Filled.ColorLens,
                keywords = "vinyl turntable tonearm frame glass cassette full player artwork style",
                trailingValue = settings.playerArtworkStyle.label,
                onOpen = { activeCategory = SettingsCategory.APPEARANCE },
            ),
            SettingsSearchEntry(
                title = "Mini-player style",
                subtitle = "Flat, Modern, Floating, Rounded",
                category = SettingsCategory.APPEARANCE,
                icon = Icons.Filled.ColorLens,
                keywords = "miniplayer mini player style flat modern floating rounded bar pill dock",
                trailingValue = settings.miniPlayerStyle.label,
                onOpen = { activeCategory = SettingsCategory.APPEARANCE },
            ),
            SettingsSearchEntry(
                title = "Ambient tint strength",
                subtitle = "Intensity of backdrop color glow",
                category = SettingsCategory.APPEARANCE,
                icon = Icons.Filled.ColorLens,
                keywords = "tint intensity glow ambient saturation",
                trailingValue = "${(settings.crimsonIntensity * 100).toInt()}%",
                onOpen = { activeCategory = SettingsCategory.APPEARANCE },
            ),
            SettingsSearchEntry(
                title = "Reduced motion",
                subtitle = "Tone down blurs & animations",
                category = SettingsCategory.APPEARANCE,
                icon = Icons.Filled.ColorLens,
                keywords = "motion animation accessibility reduce blur",
                trailingValue = if (settings.reducedMotion) "On" else "Off",
                onOpen = { activeCategory = SettingsCategory.APPEARANCE },
            ),
            SettingsSearchEntry(
                title = "Lyrics source & sync",
                subtitle = "Primary provider, auto-scroll, translations",
                category = SettingsCategory.LYRICS,
                icon = Icons.Filled.Lyrics,
                keywords = "lyrics lrclib kugou synced scroll translation subtitles",
                trailingValue = settings.lyricsPrimarySource.displayName,
                onOpen = { activeCategory = SettingsCategory.LYRICS },
            ),
            SettingsSearchEntry(
                title = "Downloads & Wi-Fi rules",
                subtitle = "$downloadCount offline track${if (downloadCount == 1) "" else "s"} on device",
                category = SettingsCategory.DOWNLOADS,
                icon = Icons.Filled.CloudDownload,
                keywords = "download offline wifi quality storage mobile data",
                trailingValue = settings.downloadQuality.label,
                onOpen = { activeCategory = SettingsCategory.DOWNLOADS },
            ),
            SettingsSearchEntry(
                title = "Default library sort order",
                subtitle = "Applied when opening Library lists",
                category = SettingsCategory.LIBRARY,
                icon = Icons.Filled.LibraryMusic,
                keywords = "sort order library title artist duration alphabet",
                trailingValue = settings.defaultLibrarySort.label,
                onOpen = { activeCategory = SettingsCategory.LIBRARY },
            ),
            SettingsSearchEntry(
                title = "Scan local music",
                subtitle = "Refresh MediaStore on-device audio index",
                category = SettingsCategory.LIBRARY,
                icon = Icons.Filled.FolderOpen,
                keywords = "scan local files mp3 flac media store device music refresh",
                onOpen = { activeCategory = SettingsCategory.LIBRARY },
            ),
            SettingsSearchEntry(
                title = "Storage & cache cleanup",
                subtitle = "Artwork, feed, lyrics & palette caches",
                category = SettingsCategory.STORAGE,
                icon = Icons.Filled.Storage,
                keywords = "storage cache size clear artwork images feed lyrics palette clean",
                trailingValue = totalCache,
                onOpen = { activeCategory = SettingsCategory.STORAGE },
            ),
            SettingsSearchEntry(
                title = "Backup & restore JSON",
                subtitle = "Export or import playlists, favorites & settings",
                category = SettingsCategory.STORAGE,
                icon = Icons.Filled.Storage,
                keywords = "backup export import json restore playlists favorites",
                onOpen = { activeCategory = SettingsCategory.STORAGE },
            ),
            SettingsSearchEntry(
                title = "Clear listening history",
                subtitle = "${storageStats.historyCount} recorded playback entries",
                category = SettingsCategory.STORAGE,
                icon = Icons.Filled.Storage,
                keywords = "history privacy clear delete timeline jump back in",
                trailingValue = "${storageStats.historyCount}",
                onOpen = { activeCategory = SettingsCategory.STORAGE },
            ),
            SettingsSearchEntry(
                title = "What is AUREN",
                subtitle = "Vision, listening principles & core craft",
                category = SettingsCategory.ABOUT,
                icon = Icons.Filled.Info,
                keywords = "about what is auren overview vision mission",
                onOpen = {
                    expandWhatIsAuren = true
                    expandChangelog = false
                    activeCategory = SettingsCategory.ABOUT
                },
            ),
            SettingsSearchEntry(
                title = "Changelog",
                subtitle = "Release notes & recent improvements",
                category = SettingsCategory.ABOUT,
                icon = Icons.Filled.Info,
                keywords = "changelog updates releases notes version history",
                trailingValue = "v${BuildConfig.VERSION_NAME}",
                onOpen = {
                    expandChangelog = true
                    expandWhatIsAuren = false
                    activeCategory = SettingsCategory.ABOUT
                },
            ),
            SettingsSearchEntry(
                title = "Open-source licenses & credits",
                subtitle = "AUREN ${BuildConfig.VERSION_NAME} open-source libraries",
                category = SettingsCategory.ABOUT,
                icon = Icons.Filled.Info,
                keywords = "about version license credits libraries apache",
                trailingValue = "v${BuildConfig.VERSION_NAME}",
                onOpen = { showLicenses = true },
            ),
        )
    }

    val settingsBackdrop = rememberLiquidGlassBackdropState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Subtle ambient obsidian glow layer sampled by clear Liquid Glass cards in Settings
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(settingsBackdrop)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (settings.amoledBlack) 0.14f else 0.22f),
                            Color.Transparent,
                        ),
                        radius = 1250f,
                    ),
                )
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.03f),
                            Color.Transparent,
                            accent.copy(alpha = if (settings.amoledBlack) 0.05f else 0.09f),
                        ),
                    ),
                ),
        )
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides settingsBackdrop) {
            AnimatedContent(
                targetState = activeCategory,
                transitionSpec = {
                    val dur = if (reducedMotion) 90 else 240
                    if (targetState != SettingsCategory.HUB && initialState == SettingsCategory.HUB) {
                        (slideInHorizontally(tween(dur)) { it / 5 } + fadeIn(tween(dur))) togetherWith
                            (slideOutHorizontally(tween(dur)) { -it / 6 } + fadeOut(tween(dur)))
                    } else {
                        (slideInHorizontally(tween(dur)) { -it / 6 } + fadeIn(tween(dur))) togetherWith
                            (slideOutHorizontally(tween(dur)) { it / 5 } + fadeOut(tween(dur)))
                    }
                },
                label = "settings_category_nav",
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .widthIn(max = 680.dp),
            ) { category ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp),
            ) {
                item {
                    SettingsSubHeader(
                        title = category.title,
                        subtitle = category.subtitle,
                        onBack = handleBack,
                    )
                }

                item { Spacer(Modifier.height(10.dp)) }

                if (category == SettingsCategory.HUB) {
                    // Search bar
                    item {
                        Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                            SettingsSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                accent = accent,
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                    }

                    val trimmed = searchQuery.trim()
                    if (trimmed.isNotEmpty()) {
                        val matches = searchIndex.filter { entry ->
                            entry.title.contains(trimmed, ignoreCase = true) ||
                                entry.subtitle.contains(trimmed, ignoreCase = true) ||
                                entry.category.title.contains(trimmed, ignoreCase = true) ||
                                entry.keywords.contains(trimmed, ignoreCase = true)
                        }
                        item {
                            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                                SettingsSectionLabel(
                                    title = if (matches.isEmpty()) "NO MATCHES" else "${matches.size} RESULT${if (matches.size == 1) "" else "S"}",
                                )
                                if (matches.isEmpty()) {
                                    SettingsGlassCard {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 32.dp, horizontal = 20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.SearchOff,
                                                contentDescription = null,
                                                tint = AurenTextMuted,
                                                modifier = Modifier.size(30.dp),
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = "No settings found for \"$trimmed\"",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = AurenTextPrimary,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Try searching EQ, OLED, crossfade, lyrics, or cache.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = AurenTextSecondary,
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            Text(
                                                text = "Clear search",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = accent,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clickable { searchQuery = "" }
                                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                            )
                                        }
                                    }
                                } else {
                                    SettingsGlassCard {
                                        matches.forEachIndexed { idx, entry ->
                                            if (idx > 0) SettingsRowDivider()
                                            SettingsActionRow(
                                                icon = entry.icon,
                                                title = entry.title,
                                                subtitle = "${entry.category.title} • ${entry.subtitle}",
                                                accentTint = accent,
                                                trailingValue = entry.trailingValue,
                                                onClick = entry.onOpen,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Experience group (live previews are shown strictly inside Appearance & Audio sub-screens)
                        item {
                            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                                SettingsSectionLabel("EXPERIENCE")
                                SettingsGlassCard {
                                    SettingsHubTile(
                                        icon = Icons.Filled.PlayArrow,
                                        title = "Playback",
                                        summary = "${settings.audioQuality.label} • ${if (settings.gaplessPlayback) "Gapless" else "Gapped"} • Crossfade ${if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s"}",
                                        iconTint = accent,
                                        tag = "settings_hub_playback",
                                        onClick = { activeCategory = SettingsCategory.PLAYBACK },
                                    )
                                    SettingsRowDivider()
                                    SettingsHubTile(
                                        icon = Icons.Filled.GraphicEq,
                                        title = "Audio & Sound",
                                        summary = "${if (settings.equalizerEnabled) settings.equalizerPreset else "Flat bypass"} • ${if (settings.volumeNormalization) "Normalized" else "Standard loudness"}",
                                        iconTint = lerp(accent, Color(0xFF7CD4FF), 0.45f),
                                        badgeText = if (settings.equalizerEnabled) "EQ ON" else null,
                                        tag = "settings_hub_audio",
                                        onClick = { activeCategory = SettingsCategory.AUDIO },
                                    )
                                    SettingsRowDivider()
                                    SettingsHubTile(
                                        icon = Icons.Filled.ColorLens,
                                        title = "Appearance & Motion",
                                        summary = "${if (settings.amoledBlack) "Pure OLED" else "Obsidian"} • ${settings.miniPlayerStyle.label} bar • ${settings.playerArtworkStyle.label}",
                                        iconTint = lerp(accent, Color(0xFFC29CFF), 0.45f),
                                        tag = "settings_hub_appearance",
                                        onClick = { activeCategory = SettingsCategory.APPEARANCE },
                                    )
                                    SettingsRowDivider()
                                    SettingsHubTile(
                                        icon = Icons.Filled.Lyrics,
                                        title = "Lyrics",
                                        summary = "${settings.lyricsPrimarySource.displayName} • ${if (settings.autoScrollLyrics) "Auto-scroll" else "Manual"}${if (settings.showLyricsTranslation) " • Translated" else ""}",
                                        iconTint = lerp(accent, Color(0xFF78E2B4), 0.45f),
                                        tag = "settings_hub_lyrics",
                                        onClick = { activeCategory = SettingsCategory.LYRICS },
                                    )
                                }
                            }
                            Spacer(Modifier.height(22.dp))
                        }

                        // Library & System group
                        item {
                            val cacheText = if (storageStats.isLoading) {
                                "Calculating…"
                            } else {
                                SettingsStorageStats.formatBytes(storageStats.totalDiskCacheBytes)
                            }
                            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                                SettingsSectionLabel("LIBRARY & SYSTEM")
                                SettingsGlassCard {
                                    SettingsHubTile(
                                        icon = Icons.Filled.CloudDownload,
                                        title = "Downloads",
                                        summary = "${settings.downloadQuality.label} • ${if (settings.wifiOnlyDownloads) "Wi-Fi only" else "Any network"} • $downloadCount saved",
                                        iconTint = lerp(accent, Color(0xFF6BC6FF), 0.55f),
                                        tag = "settings_hub_downloads",
                                        onClick = { activeCategory = SettingsCategory.DOWNLOADS },
                                    )
                                    SettingsRowDivider()
                                    SettingsHubTile(
                                        icon = Icons.Filled.LibraryMusic,
                                        title = "Library",
                                        summary = "Sort: ${settings.defaultLibrarySort.label} • Scan local music",
                                        iconTint = lerp(accent, Color(0xFFFFC176), 0.45f),
                                        tag = "settings_hub_library",
                                        onClick = { activeCategory = SettingsCategory.LIBRARY },
                                    )
                                    SettingsRowDivider()
                                    SettingsHubTile(
                                        icon = Icons.Filled.Storage,
                                        title = "Storage & Data",
                                        summary = "${storageStats.lyricsCount} lyrics • ${storageStats.historyCount} plays • Backup JSON",
                                        iconTint = Color(0xFFC8CBD4),
                                        badgeText = cacheText,
                                        tag = "settings_hub_storage",
                                        onClick = { activeCategory = SettingsCategory.STORAGE },
                                    )
                                    SettingsRowDivider()
                                    SettingsHubTile(
                                        icon = Icons.Filled.Info,
                                        title = "About AUREN",
                                        summary = "Version ${BuildConfig.VERSION_NAME} • Changelog & credits",
                                        iconTint = AurenTextSecondary,
                                        tag = "settings_hub_about",
                                        onClick = { activeCategory = SettingsCategory.ABOUT },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                            when (category) {
                                SettingsCategory.PLAYBACK -> PlaybackSettingsContent(
                                    settings = settings,
                                    accent = accent,
                                    onSetAudioQuality = onSetAudioQuality,
                                    onSetGapless = onSetGapless,
                                    onSetCrossfade = onSetCrossfade,
                                )
                                SettingsCategory.AUDIO -> AudioSettingsContent(
                                    settings = settings,
                                    isPlaying = isPlaying,
                                    accent = accent,
                                    onSetEqEnabled = onSetEqEnabled,
                                    onSetEqPreset = onSetEqPreset,
                                    onOpenManualEq = { showEqSheet = true },
                                    onSetVolumeNormalization = onSetVolumeNormalization,
                                )
                                SettingsCategory.APPEARANCE -> AppearanceSettingsContent(
                                    settings = settings,
                                    currentTrack = currentTrack,
                                    isPlaying = isPlaying,
                                    durationMs = durationMs,
                                    positionMsFlow = positionMsFlow,
                                    accent = accent,
                                    onSetAmoled = onSetAmoled,
                                    onSetDynamicColors = onSetDynamicColors,
                                    onSetReducedMotion = onSetReducedMotion,
                                    onSetArtworkStyle = onSetArtworkStyle,
                                    onSetMiniPlayerStyle = onSetMiniPlayerStyle,
                                    onSetCrimsonIntensity = onSetCrimsonIntensity,
                                )
                                SettingsCategory.LYRICS -> LyricsSettingsContent(
                                    settings = settings,
                                    accent = accent,
                                    onSetLyricsPrimary = onSetLyricsPrimary,
                                    onSetAutoScrollLyrics = onSetAutoScrollLyrics,
                                    onSetShowTranslation = onSetShowTranslation,
                                )
                                SettingsCategory.DOWNLOADS -> DownloadsSettingsContent(
                                    settings = settings,
                                    downloadCount = downloadCount,
                                    accent = accent,
                                    onSetDownloadQuality = onSetDownloadQuality,
                                    onSetWifiOnlyDownloads = onSetWifiOnlyDownloads,
                                )
                                SettingsCategory.LIBRARY -> LibrarySettingsContent(
                                    settings = settings,
                                    accent = accent,
                                    onSetDefaultLibrarySort = onSetDefaultLibrarySort,
                                    onScanLocalMedia = onScanLocalMedia,
                                )
                                SettingsCategory.STORAGE -> StorageSettingsContent(
                                    stats = storageStats,
                                    accent = accent,
                                    journeyMemoriesEnabled = settings.journeyMemoriesEnabled,
                                    journeyArrivalPromptEnabled = settings.journeyArrivalPromptEnabled,
                                    onSetJourneyMemoriesEnabled = onSetJourneyMemoriesEnabled,
                                    onSetJourneyArrivalPromptEnabled = onSetJourneyArrivalPromptEnabled,
                                    onClearJourneyTrails = onClearJourneyTrails,
                                    onClearAllJourneys = onClearAllJourneys,
                                    onRequestConfirm = { confirmRequest = it },
                                    onClearImageCache = onClearImageCache,
                                    onClearHomeFeedCache = onClearHomeFeedCache,
                                    onClearLyricsCache = onClearLyricsCache,
                                    onClearPaletteCache = onClearPaletteCache,
                                    onClearAllCaches = onClearAllCaches,
                                    onClearHistory = onClearHistory,
                                    onExportBackup = onExportBackup,
                                    onImportBackup = onImportBackup,
                                )
                                SettingsCategory.ABOUT -> AboutSettingsContent(
                                    innerTubeDiagnostic = innerTubeDiagnostic,
                                    accent = accent,
                                    initialExpandWhatIsAuren = expandWhatIsAuren,
                                    initialExpandChangelog = expandChangelog,
                                    onOpenLicenses = { showLicenses = true },
                                )
                                SettingsCategory.HUB -> Unit
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showEqSheet) {
        PlayerEqualizerSheet(
            equalizerEnabled = settings.equalizerEnabled,
            selectedPreset = settings.equalizerPreset,
            customBands = settings.equalizerCustomBands,
            accentColor = accent,
            onToggleEnabled = onSetEqEnabled,
            onSelectPreset = onSetEqPreset,
            onChangeCustomBands = onSetEqCustomBands,
            onDismiss = { showEqSheet = false },
        )
    }

    confirmRequest?.let { request ->
        SettingsConfirmDialog(
            request = request,
            accent = accent,
            onDismiss = { confirmRequest = null },
        )
    }

    if (showLicenses) {
        SettingsLicensesDialog(
            accent = accent,
            onDismiss = { showLicenses = false },
        )
    }
}
