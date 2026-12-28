package com.auren.music.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MotionPhotosOff
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.BuildConfig
import com.auren.music.data.local.prefs.AudioQualityPreference
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.DownloadQualityPreference
import com.auren.music.domain.model.LibrarySortOrder
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.MiniPlayerStyle
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.playback.EqualizerBridge
import com.auren.music.ui.components.AurenDefaultCoverArt
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.viewmodel.SettingsStorageStats

@Composable
fun PlaybackSettingsContent(
    settings: AurenSettings,
    accent: Color,
    onSetAudioQuality: (AudioQualityPreference) -> Unit,
    onSetGapless: (Boolean) -> Unit,
    onSetCrossfade: (Int) -> Unit,
) {
    SettingsSectionLabel("STREAMING")
    SettingsGlassCard {
        SettingsSegmentedSelector(
            title = "Audio quality",
            subtitle = "Balance stream fidelity against mobile data usage",
            items = AudioQualityPreference.entries,
            selected = settings.audioQuality,
            label = { it.label },
            hint = { pref ->
                when (pref) {
                    AudioQualityPreference.LOW -> "Compact stream • Best for slow connections & saving data"
                    AudioQualityPreference.MEDIUM -> "Balanced detail • Great everyday listening clarity"
                    AudioQualityPreference.HIGH -> "Highest available bitrate • Studio-forward clarity"
                }
            },
            accent = accent,
            onSelect = onSetAudioQuality,
        )
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("TRANSITIONS")
    SettingsGlassCard {
        SettingsToggleRow(
            title = "Gapless playback",
            subtitle = "Eliminate silence between sequential album tracks",
            checked = settings.gaplessPlayback,
            accent = accent,
            onCheckedChange = onSetGapless,
        )
        SettingsRowDivider()
        SettingsSliderRow(
            title = "Crossfade",
            subtitle = "Smoothly blend the ending of one track into the next",
            valueText = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
            value = settings.crossfadeSeconds.toFloat(),
            valueRange = 0f..12f,
            steps = 11,
            accent = accent,
            onValueChange = { onSetCrossfade(it.toInt()) },
            trailingPreview = {
                val fraction = (settings.crossfadeSeconds / 12f).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction * 0.55f)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.8f)),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction * 0.55f)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                    }
                }
            },
        )
    }
}

@Composable
fun AudioSettingsContent(
    settings: AurenSettings,
    isPlaying: Boolean,
    accent: Color,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqPreset: (String) -> Unit,
    onOpenManualEq: () -> Unit,
    onSetVolumeNormalization: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    SettingsMiniEqCurveCard(
        equalizerEnabled = settings.equalizerEnabled,
        presetName = settings.equalizerPreset,
        customBands = settings.equalizerCustomBands,
        isPlaying = isPlaying,
        accent = accent,
        expanded = true,
        onClick = onOpenManualEq,
    )

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("EQUALIZER")
    SettingsGlassCard {
        SettingsToggleRow(
            title = "Enable equalizer",
            subtitle = if (settings.equalizerEnabled) "Active profile: ${settings.equalizerPreset}" else "Bypassed • Flat studio response",
            checked = settings.equalizerEnabled,
            accent = accent,
            icon = Icons.Filled.GraphicEq,
            onCheckedChange = onSetEqEnabled,
        )
        SettingsRowDivider()
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Sound signatures",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = AurenTextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Pick a preset curve or tap the preview above for manual faders",
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            val presets = EqualizerBridge.availablePresets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(3).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowPresets.forEach { preset ->
                            val selected = settings.equalizerEnabled && settings.equalizerPreset.equals(preset, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) accent.copy(alpha = 0.18f) else Color(0xFF0E0E12))
                                    .border(
                                        0.8.dp,
                                        if (selected) accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (!settings.equalizerEnabled) onSetEqEnabled(true)
                                        onSetEqPreset(preset)
                                    }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (selected) AurenTextPrimary else AurenTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.GraphicEq,
            title = "Manual 5-band equalizer",
            subtitle = "Fine-tune 60 Hz – 14 kHz with haptics & double-tap reset",
            accentTint = accent,
            trailingValue = if (settings.equalizerPreset.equals(EqualizerBridge.CUSTOM_PRESET, ignoreCase = true)) "Custom" else null,
            tag = "settings_open_manual_eq",
            onClick = onOpenManualEq,
        )
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("LOUDNESS & OUTPUT")
    SettingsGlassCard {
        SettingsToggleRow(
            title = "Volume normalization",
            subtitle = "Keep perceived loudness balanced across albums and singles",
            checked = settings.volumeNormalization,
            accent = accent,
            onCheckedChange = onSetVolumeNormalization,
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.SpeakerGroup,
            title = "Audio output device",
            subtitle = "Open Android media output & volume switcher",
            onClick = {
                runCatching {
                    context.startActivity(Intent("com.android.settings.panel.action.VOLUME"))
                }.onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                }
            },
        )
    }
}

@Composable
fun AppearanceSettingsContent(
    settings: AurenSettings,
    currentTrack: com.auren.music.domain.model.Track?,
    isPlaying: Boolean,
    durationMs: Long,
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    accent: Color,
    onSetAmoled: (Boolean) -> Unit,
    onSetDynamicColors: (Boolean) -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onSetArtworkStyle: (PlayerArtworkStyle) -> Unit,
    onSetMiniPlayerStyle: (MiniPlayerStyle) -> Unit,
    onSetCrimsonIntensity: (Float) -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    SettingsMiniThemePreviewCard(
        settings = settings,
        currentTrack = currentTrack,
        isPlaying = isPlaying,
        durationMs = durationMs,
        positionMsFlow = positionMsFlow,
        accent = accent,
        expanded = true,
        onClick = {},
    )

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("MINI-PLAYER DESIGN")
    SettingsMiniPlayerPreviewCard(
        style = settings.miniPlayerStyle,
        currentTrack = currentTrack,
        isPlaying = isPlaying,
        durationMs = durationMs,
        positionMsFlow = positionMsFlow,
        accent = accent,
    )
    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MiniPlayerStyle.entries.chunked(2).forEach { rowStyles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowStyles.forEach { style ->
                    val selected = settings.miniPlayerStyle == style
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) accent.copy(alpha = 0.16f) else Color(0xFF121216),
                            )
                            .border(
                                width = if (selected) 1.2.dp else 0.75.dp,
                                color = if (selected) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetMiniPlayerStyle(style)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("settings_mini_player_style_${style.name.lowercase()}"),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (selected) AurenTextPrimary else AurenTextSecondary,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) accent else Color.White.copy(alpha = 0.16f)),
                                )
                            }
                            Text(
                                text = when (style) {
                                    MiniPlayerStyle.FLAT -> "Edge bar · Prev/Play/Next"
                                    MiniPlayerStyle.MODERN -> "Glass card · Heart & Play"
                                    MiniPlayerStyle.FLOATING -> "Glow pill · Accent Play/Next"
                                    MiniPlayerStyle.ROUNDED -> "Spinning vinyl · Ring Play"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) accent else AurenTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("CANVAS & MOTION")
    SettingsGlassCard {
        SettingsToggleRow(
            title = "Pure black OLED mode",
            subtitle = "Switch surfaces to true #000000 for deep contrast",
            checked = settings.amoledBlack,
            accent = accent,
            icon = Icons.Filled.Brightness2,
            onCheckedChange = onSetAmoled,
        )
        SettingsRowDivider()
        SettingsToggleRow(
            title = "Adaptive artwork colors",
            subtitle = "Harmonize accents and glow with the active album cover",
            checked = settings.dynamicArtworkColors,
            accent = accent,
            icon = Icons.Filled.ColorLens,
            onCheckedChange = onSetDynamicColors,
        )
        SettingsRowDivider()
        SettingsToggleRow(
            title = "Reduced motion",
            subtitle = "Tone down blurs and continuous turntable animations",
            checked = settings.reducedMotion,
            accent = accent,
            icon = Icons.Filled.MotionPhotosOff,
            onCheckedChange = onSetReducedMotion,
        )
        SettingsRowDivider()
        SettingsSliderRow(
            title = "Ambient tint strength",
            subtitle = "Controls how strongly album artwork colors stain the backdrop",
            valueText = "${(settings.crimsonIntensity * 100).toInt()}%",
            value = settings.crimsonIntensity,
            valueRange = 0.25f..1f,
            accent = accent,
            onValueChange = onSetCrimsonIntensity,
        )
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("PLAYER ARTWORK STYLE")
    SettingsGlassCard {
        PlayerArtworkStyle.entries.forEachIndexed { index, style ->
            if (index > 0) SettingsRowDivider()
            val desc = when (style) {
                PlayerArtworkStyle.FULL -> "Edge-to-edge album sleeve with soft depth"
                PlayerArtworkStyle.VINYL -> "Spinning LP deck with animated brushed-silver tonearm"
                PlayerArtworkStyle.FRAMED -> "Matte archival border for a gallery print look"
                PlayerArtworkStyle.GLASS -> "Translucent frosted frame with subtle specular rim"
                PlayerArtworkStyle.CASSETTE -> "Retro analog tape shell synced with playback"
            }
            SettingsRadioOptionRow(
                title = style.label,
                subtitle = desc,
                selected = settings.playerArtworkStyle == style,
                accent = accent,
                onClick = { onSetArtworkStyle(style) },
            )
        }
    }
}

@Composable
fun LyricsSettingsContent(
    settings: AurenSettings,
    accent: Color,
    onSetLyricsPrimary: (LyricsSourceId) -> Unit,
    onSetAutoScrollLyrics: (Boolean) -> Unit,
    onSetShowTranslation: (Boolean) -> Unit,
) {
    SettingsSectionLabel("PRIMARY PROVIDER")
    SettingsGlassCard {
        LyricsSourceId.entries.forEachIndexed { index, source ->
            if (index > 0) SettingsRowDivider()
            val subtitle = when (source) {
                LyricsSourceId.LRCLIB -> "Open time-synced lyric database with clean line timing"
                LyricsSourceId.KUGOU -> "Broad catalog fallback for international & new releases"
            }
            SettingsRadioOptionRow(
                title = source.displayName,
                subtitle = subtitle,
                selected = settings.lyricsPrimarySource == source,
                accent = accent,
                trailingBadge = if (settings.lyricsPrimarySource == source) "Primary" else "Fallback",
                onClick = { onSetLyricsPrimary(source) },
            )
        }
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("READING EXPERIENCE")
    SettingsGlassCard {
        SettingsToggleRow(
            title = "Auto-scroll synced lyrics",
            subtitle = "Keep the active lyric line smoothly centered during playback",
            checked = settings.autoScrollLyrics,
            accent = accent,
            icon = Icons.Filled.Lyrics,
            onCheckedChange = onSetAutoScrollLyrics,
        )
        SettingsRowDivider()
        SettingsToggleRow(
            title = "Show translations",
            subtitle = "Reveal alternate translated subtitle lines when available",
            checked = settings.showLyricsTranslation,
            accent = accent,
            icon = Icons.Filled.Translate,
            onCheckedChange = onSetShowTranslation,
        )
    }
}

@Composable
fun DownloadsSettingsContent(
    settings: AurenSettings,
    downloadCount: Int,
    accent: Color,
    onSetDownloadQuality: (DownloadQualityPreference) -> Unit,
    onSetWifiOnlyDownloads: (Boolean) -> Unit,
) {
    SettingsGlassCard(borderTint = accent.copy(alpha = 0.22f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.OfflinePin,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = "$downloadCount offline track${if (downloadCount == 1) "" else "s"}",
                    style = AurenEditorialType.serifSection,
                    color = AurenTextPrimary,
                )
                Text(
                    text = "Authorized local downloads stored on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                )
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("DOWNLOAD PREFERENCES")
    SettingsGlassCard {
        SettingsSegmentedSelector(
            title = "Download quality",
            subtitle = "Applies to new offline downloads",
            items = DownloadQualityPreference.entries,
            selected = settings.downloadQuality,
            label = { it.label },
            hint = { pref ->
                when (pref) {
                    DownloadQualityPreference.STANDARD -> "Smaller files • Fits more albums in less storage"
                    DownloadQualityPreference.HIGH -> "Best fidelity • Recommended for headphones"
                }
            },
            accent = accent,
            onSelect = onSetDownloadQuality,
        )
        SettingsRowDivider()
        SettingsToggleRow(
            title = "Wi-Fi only downloads",
            subtitle = "Prevent offline downloads from using mobile data",
            checked = settings.wifiOnlyDownloads,
            accent = accent,
            icon = Icons.Filled.Wifi,
            onCheckedChange = onSetWifiOnlyDownloads,
        )
    }
}

@Composable
fun LibrarySettingsContent(
    settings: AurenSettings,
    accent: Color,
    onSetDefaultLibrarySort: (LibrarySortOrder) -> Unit,
    onScanLocalMedia: () -> Unit,
) {
    SettingsSectionLabel("ON-DEVICE MUSIC")
    SettingsGlassCard(borderTint = accent.copy(alpha = 0.22f)) {
        SettingsActionRow(
            icon = Icons.Filled.FolderOpen,
            title = "Scan local music",
            subtitle = "Refresh Android MediaStore index for audio files on this device",
            accentTint = accent,
            tag = "settings_scan_local_media",
            onClick = onScanLocalMedia,
        )
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("DEFAULT SORT ORDER")
    SettingsGlassCard {
        LibrarySortOrder.entries.forEachIndexed { index, order ->
            if (index > 0) SettingsRowDivider()
            val desc = when (order) {
                LibrarySortOrder.DEFAULT -> "Recently added or curated order"
                LibrarySortOrder.TITLE_ASC -> "Alphabetical by track title (A → Z)"
                LibrarySortOrder.ARTIST_ASC -> "Grouped alphabetically by artist name"
                LibrarySortOrder.DURATION_DESC -> "Longest tracks and mixes first"
                LibrarySortOrder.DURATION_ASC -> "Shortest tracks and interludes first"
            }
            SettingsRadioOptionRow(
                title = order.label,
                subtitle = desc,
                selected = settings.defaultLibrarySort == order,
                accent = accent,
                onClick = { onSetDefaultLibrarySort(order) },
            )
        }
    }
}

@Composable
fun StorageSettingsContent(
    stats: SettingsStorageStats,
    accent: Color,
    journeyMemoriesEnabled: Boolean = true,
    journeyArrivalPromptEnabled: Boolean = true,
    onSetJourneyMemoriesEnabled: (Boolean) -> Unit = {},
    onSetJourneyArrivalPromptEnabled: (Boolean) -> Unit = {},
    onClearJourneyTrails: () -> Unit = {},
    onClearAllJourneys: () -> Unit = {},
    onRequestConfirm: (SettingsConfirmRequest) -> Unit,
    onClearImageCache: () -> Unit,
    onClearHomeFeedCache: () -> Unit,
    onClearLyricsCache: () -> Unit,
    onClearPaletteCache: () -> Unit,
    onClearAllCaches: () -> Unit,
    onClearHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val imageText = SettingsStorageStats.formatBytes(stats.imageCacheBytes)
    val feedText = SettingsStorageStats.formatBytes(stats.homeFeedCacheBytes)
    val totalText = SettingsStorageStats.formatBytes(stats.totalDiskCacheBytes)

    SettingsStorageBreakdownCard(
        stats = stats,
        accent = accent,
        onClearAllCaches = {
            onRequestConfirm(
                SettingsConfirmRequest(
                    title = "Clear all caches?",
                    message = "Removes $totalText of cached artwork and feed data, plus ${stats.lyricsCount} cached lyrics and ${stats.palettesCount} palettes. Your playlists, favorites, and history stay safe.",
                    confirmLabel = "Clear caches",
                    isDestructive = false,
                    onConfirm = onClearAllCaches,
                ),
            )
        },
    )

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("CACHE CLEANUP")
    SettingsGlassCard {
        SettingsActionRow(
            icon = Icons.Filled.Image,
            title = "Artwork image cache",
            subtitle = "Cached album covers and artist portraits",
            trailingValue = imageText,
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Clear artwork cache?",
                        message = "Frees $imageText of cached cover images. They will re-download automatically as you browse.",
                        confirmLabel = "Clear",
                        isDestructive = false,
                        onConfirm = onClearImageCache,
                    ),
                )
            },
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.DynamicFeed,
            title = "Home feed cache",
            subtitle = "Instant-launch snapshot of discovery sections",
            trailingValue = feedText,
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Clear Home feed cache?",
                        message = "Frees $feedText. Your Home screen will refresh directly from the network on next open.",
                        confirmLabel = "Clear",
                        isDestructive = false,
                        onConfirm = onClearHomeFeedCache,
                    ),
                )
            },
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.Lyrics,
            title = "Lyrics cache",
            subtitle = "Saved synced lyrics for instant offline display",
            trailingValue = "${stats.lyricsCount} saved",
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Clear lyrics cache?",
                        message = "Removes ${stats.lyricsCount} cached lyric entries. Lyrics will be fetched again on next playback.",
                        confirmLabel = "Clear",
                        isDestructive = false,
                        onConfirm = onClearLyricsCache,
                    ),
                )
            },
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.Palette,
            title = "Artwork palette cache",
            subtitle = "Extracted adaptive accent colors per cover",
            trailingValue = "${stats.palettesCount} saved",
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Clear palette cache?",
                        message = "Removes ${stats.palettesCount} saved color palettes. Colors will be re-analyzed when tracks play.",
                        confirmLabel = "Clear",
                        isDestructive = false,
                        onConfirm = onClearPaletteCache,
                    ),
                )
            },
        )
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("JOURNEY & LOCATION PRIVACY")
    SettingsGlassCard {
        SettingsToggleRow(
            title = "Record location memories",
            subtitle = "Save route trails and GPS song pins on this device during trips",
            checked = journeyMemoriesEnabled,
            accent = accent,
            onCheckedChange = onSetJourneyMemoriesEnabled,
        )
        SettingsRowDivider()
        SettingsToggleRow(
            title = "Arrival confirmation prompt",
            subtitle = "Ask to finish on arrival while letting your current song play",
            checked = journeyArrivalPromptEnabled,
            accent = accent,
            onCheckedChange = onSetJourneyArrivalPromptEnabled,
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.DeleteOutline,
            title = "Clear saved GPS trails",
            subtitle = "Remove route breadcrumbs & song coordinates while keeping song lists",
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Clear GPS location trails?",
                        message = "Removes saved coordinates and breadcrumb paths from all past journeys. Your journey titles and played songs stay intact.",
                        confirmLabel = "Clear trails",
                        isDestructive = true,
                        onConfirm = onClearJourneyTrails,
                    ),
                )
            },
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.DeleteOutline,
            title = "Delete all journey memories",
            subtitle = "Permanently remove all past journeys and pinned tracks",
            trailingValue = "${stats.journeyCount} trips",
            isDestructive = true,
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Delete all journey memories?",
                        message = "This permanently deletes ${stats.journeyCount} saved journey memories from this device.",
                        confirmLabel = "Delete all",
                        isDestructive = true,
                        onConfirm = onClearAllJourneys,
                    ),
                )
            },
        )
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("BACKUP & PRIVACY")
    SettingsGlassCard {
        SettingsActionRow(
            icon = Icons.Filled.Upload,
            title = "Export backup JSON",
            subtitle = "Save playlists, favorites & preferences to a file",
            accentTint = accent,
            onClick = onExportBackup,
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.Download,
            title = "Import backup JSON",
            subtitle = "Restore from a previous AUREN backup file",
            onClick = onImportBackup,
        )
        SettingsRowDivider()
        SettingsActionRow(
            icon = Icons.Filled.History,
            title = "Clear listening history",
            subtitle = "Permanently remove recorded playback timeline",
            trailingValue = "${stats.historyCount} plays",
            isDestructive = true,
            onClick = {
                onRequestConfirm(
                    SettingsConfirmRequest(
                        title = "Clear listening history?",
                        message = "This permanently deletes ${stats.historyCount} recorded history entries and resets Jump Back In. This cannot be undone.",
                        confirmLabel = "Delete history",
                        isDestructive = true,
                        onConfirm = onClearHistory,
                    ),
                )
            },
        )
    }
}


