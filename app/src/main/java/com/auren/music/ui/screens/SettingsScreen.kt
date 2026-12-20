package com.auren.music.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.BuildConfig
import com.auren.music.R
import com.auren.music.data.local.prefs.AudioQualityPreference
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.DownloadQualityPreference
import com.auren.music.domain.model.LibrarySortOrder
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.PlayerArtworkStyle
import com.auren.music.playback.EqualizerBridge
import com.auren.music.ui.components.GlassControlPill
import com.auren.music.ui.components.PlayerEqualizerSheet
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary
import com.auren.music.ui.theme.LocalAurenColors

@Composable
fun SettingsScreen(
    settings: AurenSettings,
    innerTubeDiagnostic: String,
    downloadCount: Int,
    onBack: () -> Unit,
    onSetAmoled: (Boolean) -> Unit,
    onSetCrimsonIntensity: (Float) -> Unit,
    onSetDynamicColors: (Boolean) -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onSetArtworkStyle: (PlayerArtworkStyle) -> Unit,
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
    onReplayOnboarding: () -> Unit,
    onClearLyricsCache: () -> Unit,
    onClearPaletteCache: () -> Unit,
    onClearHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val extras = LocalAurenColors.current
    val accent = extras.adaptive.vibrant
    var showLicenses by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(top = 8.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Top header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    GlassControlPill(modifier = Modifier.size(38.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = AurenTextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Settings", style = AurenEditorialType.serifHeadline, color = AurenTextPrimary)
                    Text("Sound, appearance & library preferences", style = MaterialTheme.typography.bodySmall, color = AurenTextSecondary)
                }
            }
        }

        // Playback
        item {
            SettingsGroup("PLAYBACK") {
                SettingsChipSection(
                    title = "Streaming quality",
                    subtitle = "Preferred audio bitrate when streaming",
                    items = AudioQualityPreference.entries,
                    selected = settings.audioQuality,
                    label = { it.label },
                    accent = accent,
                    onSelect = onSetAudioQuality,
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Gapless playback",
                    subtitle = "Eliminate silence between queued tracks",
                    checked = settings.gaplessPlayback,
                    accent = accent,
                    onCheckedChange = onSetGapless,
                )
                SettingsRowDivider()
                SettingsSliderRow(
                    title = "Crossfade",
                    valueText = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
                    value = settings.crossfadeSeconds.toFloat(),
                    valueRange = 0f..12f,
                    steps = 11,
                    accent = accent,
                    onValueChange = { onSetCrossfade(it.toInt()) },
                )
            }
        }

        // Audio & Equalizer
        item {
            SettingsGroup("AUDIO & EQUALIZER") {
                SettingsToggleRow(
                    title = "Equalizer",
                    subtitle = if (settings.equalizerEnabled) "Active profile: ${settings.equalizerPreset}" else "Bypassed • Flat response",
                    checked = settings.equalizerEnabled,
                    accent = accent,
                    onCheckedChange = onSetEqEnabled,
                )
                SettingsRowDivider()
                SettingsChipSection(
                    title = "Quick presets",
                    subtitle = "Choose a sound signature or fine-tune manually below",
                    items = EqualizerBridge.availablePresets,
                    selected = settings.equalizerPreset,
                    label = { it },
                    accent = accent,
                    onSelect = { preset ->
                        if (!settings.equalizerEnabled) onSetEqEnabled(true)
                        onSetEqPreset(preset)
                    },
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Filled.GraphicEq,
                    title = "Manual 5-band equalizer",
                    subtitle = "Adjust 60 Hz – 14 kHz sliders with live response curve",
                    accentTint = accent,
                    tag = "settings_open_manual_eq",
                    onClick = { showEqSheet = true },
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Volume normalization",
                    subtitle = "Keep loudness balanced across albums",
                    checked = settings.volumeNormalization,
                    accent = accent,
                    onCheckedChange = onSetVolumeNormalization,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Filled.SpeakerGroup,
                    title = "Audio output",
                    subtitle = "Open Android media output controls",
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

        // Appearance & Motion
        item {
            SettingsGroup("APPEARANCE & MOTION") {
                SettingsToggleRow(
                    title = "Pure black OLED mode",
                    subtitle = "Use true #000000 background canvas",
                    checked = settings.amoledBlack,
                    accent = accent,
                    onCheckedChange = onSetAmoled,
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Adaptive artwork colors",
                    subtitle = "Extract ambient lighting and accents from covers",
                    checked = settings.dynamicArtworkColors,
                    accent = accent,
                    onCheckedChange = onSetDynamicColors,
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Reduced motion",
                    subtitle = "Tone down blurs and continuous animations",
                    checked = settings.reducedMotion,
                    accent = accent,
                    onCheckedChange = onSetReducedMotion,
                )
                SettingsRowDivider()
                SettingsChipSection(
                    title = "Player artwork style",
                    subtitle = "Visual framing in the full-screen player",
                    items = PlayerArtworkStyle.entries,
                    selected = settings.playerArtworkStyle,
                    label = { it.label },
                    accent = accent,
                    onSelect = onSetArtworkStyle,
                )
                SettingsRowDivider()
                SettingsSliderRow(
                    title = "Ambient tint strength",
                    valueText = "${(settings.crimsonIntensity * 100).toInt()}%",
                    value = settings.crimsonIntensity,
                    valueRange = 0.25f..1f,
                    accent = accent,
                    onValueChange = onSetCrimsonIntensity,
                )
            }
        }

        // Lyrics
        item {
            SettingsGroup("LYRICS") {
                SettingsChipSection(
                    title = "Primary lyrics source",
                    subtitle = "Preferred provider for synced lyrics lookup",
                    items = LyricsSourceId.entries,
                    selected = settings.lyricsPrimarySource,
                    label = { it.displayName },
                    accent = accent,
                    onSelect = onSetLyricsPrimary,
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Auto-scroll synced lyrics",
                    subtitle = "Keep the active lyric centered while playing",
                    checked = settings.autoScrollLyrics,
                    accent = accent,
                    onCheckedChange = onSetAutoScrollLyrics,
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Show translations",
                    subtitle = "Display alternate subtitle lines when available",
                    checked = settings.showLyricsTranslation,
                    accent = accent,
                    onCheckedChange = onSetShowTranslation,
                )
            }
        }

        // Downloads
        item {
            SettingsGroup("DOWNLOADS") {
                SettingsChipSection(
                    title = "Download quality",
                    subtitle = "$downloadCount authorized download${if (downloadCount == 1) "" else "s"} on device",
                    items = DownloadQualityPreference.entries,
                    selected = settings.downloadQuality,
                    label = { it.label },
                    accent = accent,
                    onSelect = onSetDownloadQuality,
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = "Wi-Fi only downloads",
                    subtitle = "Pause offline downloads on mobile data",
                    checked = settings.wifiOnlyDownloads,
                    accent = accent,
                    onCheckedChange = onSetWifiOnlyDownloads,
                )
            }
        }

        // Library
        item {
            SettingsGroup("LIBRARY") {
                SettingsChipSection(
                    title = "Default sort order",
                    subtitle = "Applied when opening Library lists",
                    items = LibrarySortOrder.entries,
                    selected = settings.defaultLibrarySort,
                    label = { it.label },
                    accent = accent,
                    onSelect = onSetDefaultLibrarySort,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Filled.FolderOpen,
                    title = "Scan local music",
                    subtitle = "Refresh MediaStore index for on-device audio",
                    onClick = onScanLocalMedia,
                )
            }
        }

        // Privacy & Data
        item {
            SettingsGroup("PRIVACY & DATA") {
                SettingsActionRow(Icons.Filled.Upload, "Export backup JSON", "Save playlists, favorites & settings", onClick = onExportBackup)
                SettingsRowDivider()
                SettingsActionRow(Icons.Filled.Download, "Import backup JSON", "Restore from an AUREN backup file", onClick = onImportBackup)
                SettingsRowDivider()
                SettingsActionRow(Icons.Filled.DeleteOutline, "Clear listening history", "Remove recorded timeline entries", onClick = onClearHistory)
                SettingsRowDivider()
                SettingsActionRow(Icons.Filled.DeleteOutline, "Clear lyrics cache", "Refetch lyrics on next playback", onClick = onClearLyricsCache)
                SettingsRowDivider()
                SettingsActionRow(Icons.Filled.DeleteOutline, "Clear artwork palette cache", "Re-analyze cover colors", onClick = onClearPaletteCache)
            }
        }

        // About
        item {
            SettingsGroup("ABOUT") {
                SettingsActionRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Replay onboarding",
                    subtitle = "Revisit AUREN's 3-page introduction anytime",
                    tag = "settings_replay_onboarding",
                    onClick = onReplayOnboarding,
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Filled.Info,
                    title = "Open-source licenses & credits",
                    subtitle = "Compose, Media3, Coil, Room, Palette, LRCLIB",
                    onClick = { showLicenses = true },
                )
                SettingsRowDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(
                        "AUREN ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AurenTextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        BuildConfig.APPLICATION_ID,
                        style = AurenEditorialType.tabularMeta.copy(fontSize = 11.sp),
                        color = accent.copy(alpha = 0.85f),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        innerTubeDiagnostic.ifBlank { "Local-first editorial music player • Media3 ExoPlayer" },
                        style = MaterialTheme.typography.bodySmall,
                        color = AurenTextMuted,
                    )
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

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            containerColor = Color(0xFF17171B),
            titleContentColor = AurenTextPrimary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Licenses & credits", style = AurenEditorialType.serifSection) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "AUREN uses AndroidX Jetpack Compose, Material 3, Media3 ExoPlayer, Room, DataStore, Navigation Compose, AndroidX Palette, Coil, OkHttp, Moshi, and LRCLIB/Kugou lyrics APIs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AurenTextSecondary,
                    )
                    Text(
                        "Typography: Manrope, Inter, and DM Serif Display (SIL Open Font License).",
                        style = MaterialTheme.typography.bodySmall,
                        color = AurenTextMuted,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) {
                    Text("Close", color = accent)
                }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = AurenTextMuted,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF141418))
                .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
            content = content,
        )
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.06f),
        thickness = 0.75.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = AurenTextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A0A0B),
                checkedTrackColor = accent,
                uncheckedThumbColor = AurenTextSecondary,
                uncheckedTrackColor = Color(0xFF282830),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun SettingsSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = AurenTextPrimary,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    valueText,
                    style = AurenEditorialType.tabularMeta.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.12f),
                thumbColor = AurenTextPrimary,
            ),
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentTint: Color? = null,
    tag: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background((accentTint ?: Color.White).copy(alpha = if (accentTint != null) 0.16f else 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accentTint ?: AurenTextPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = AurenTextPrimary,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = AurenTextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun <T> SettingsChipSection(
    title: String,
    subtitle: String,
    items: List<T>,
    selected: T,
    label: (T) -> String,
    accent: Color,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = AurenTextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AurenTextSecondary,
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items) { item ->
                val isSelected = item == selected
                GlassControlPill(
                    selected = isSelected,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onSelect(item) },
                ) {
                    Text(
                        text = label(item),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) AurenTextPrimary else AurenTextSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}
