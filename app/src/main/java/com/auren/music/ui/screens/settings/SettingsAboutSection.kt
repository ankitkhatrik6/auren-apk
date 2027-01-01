package com.auren.music.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auren.music.BuildConfig
import com.auren.music.ui.components.AurenDefaultCoverArt
import com.auren.music.ui.components.AurenGlassTextShadow
import com.auren.music.ui.components.GlassEffectStyle
import com.auren.music.ui.components.LiquidGlassSurface
import com.auren.music.ui.theme.AurenEditorialType
import com.auren.music.ui.theme.AurenTextMuted
import com.auren.music.ui.theme.AurenTextPrimary
import com.auren.music.ui.theme.AurenTextSecondary

private data class ChangelogEntry(
    val version: String,
    val title: String,
    val highlights: List<String>,
)

private data class LicenseGroup(
    val category: String,
    val items: List<LicenseLibrary>,
)

private data class LicenseLibrary(
    val name: String,
    val purpose: String,
    val license: String,
)

private val AurenChangelog: List<ChangelogEntry>
    get() {
        val defaultTitle = "Settings Hub, Studio EQ & Live Previews"
        val defaultHighlights = listOf(
            "Redesigned Settings as an obsidian glass category hub with live search across all sections",
            "Added real-time Canvas & 5-band EQ preview cards driven by the currently playing track",
            "Added real disk & database cache sizes with confirmation dialogs before cleanup",
            "Redesigned Vinyl player as an overhead turntable with an animated brushed-silver S-arm tonearm",
            "Fixed independent 5-band custom equalizer faders with center detent haptics and double-tap reset",
            "Fixed exact resume position restoration and clean playback shutdown on swipe-away",
            "Fixed album, single, and EP artist metadata resolution across discovery and detail screens",
        )
        val releaseHighlights = BuildConfig.CHANGELOG_POINTS
            .split(',', '\n')
            .asSequence()
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotBlank() }
            .toList()

        return listOf(
            ChangelogEntry(
                version = "v${BuildConfig.VERSION_NAME}",
                title = BuildConfig.CHANGELOG_TITLE.ifBlank { defaultTitle },
                highlights = releaseHighlights.ifEmpty { defaultHighlights },
            ),
        )
    }

private val AurenLicenseGroups = listOf(
    LicenseGroup(
        category = "CORE & INTERFACE",
        items = listOf(
            LicenseLibrary("Jetpack Compose & Material 3", "Declarative UI toolkit & design components", "Apache 2.0"),
            LicenseLibrary("AndroidX Core, Lifecycle & Navigation", "Runtime, ViewModel state, and screen routing", "Apache 2.0"),
            LicenseLibrary("Kotlin Coroutines", "Structured asynchronous execution and Flow", "Apache 2.0"),
        ),
    ),
    LicenseGroup(
        category = "MEDIA & AUDIO ENGINE",
        items = listOf(
            LicenseLibrary("AndroidX Media3 (ExoPlayer & Session)", "Playback engine, queue, and media controls", "Apache 2.0"),
            LicenseLibrary("AndroidX Palette", "Adaptive accent color extraction from artwork", "Apache 2.0"),
            LicenseLibrary("InnerTubeX", "YouTube Music metadata and playback stream integration · Metrolist contributors", "GPL-3.0"),
            LicenseLibrary("QuackJS", "JavaScript runtime used by InnerTubeX", "GPL-3.0-only"),
        ),
    ),
    LicenseGroup(
        category = "PERSISTENCE & NETWORKING",
        items = listOf(
            LicenseLibrary("AndroidX Room & DataStore", "Local library storage and user preferences", "Apache 2.0"),
            LicenseLibrary("OkHttp & Moshi", "HTTP transport and structured JSON parsing", "Apache 2.0"),
            LicenseLibrary("Coil", "Memory and disk artwork image caching", "Apache 2.0"),
            LicenseLibrary("Ktor Client", "HTTP client engine", "Apache 2.0"),
            LicenseLibrary("osmdroid", "OpenStreetMap map rendering", "Apache 2.0"),
        ),
    ),
    LicenseGroup(
        category = "LYRICS METADATA PROVIDERS",
        items = listOf(
            LicenseLibrary("LRCLIB", "Time-synced lyrics lookup service", "Public API"),
            LicenseLibrary("Kugou Lyrics", "Fallback synced lyrics catalog", "Public API"),
        ),
    ),
)

@Composable
fun AboutSettingsContent(
    innerTubeDiagnostic: String,
    accent: Color,
    initialExpandWhatIsAuren: Boolean = false,
    initialExpandChangelog: Boolean = false,
    onOpenLicenses: () -> Unit,
) {
    var whatIsExpanded by rememberSaveable(initialExpandWhatIsAuren) {
        mutableStateOf(initialExpandWhatIsAuren)
    }
    var changelogExpanded by rememberSaveable(initialExpandChangelog) {
        mutableStateOf(initialExpandChangelog)
    }

    // Branded identity hero card (clean clear Liquid Glass — no package ID or raw diagnostics)
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        style = GlassEffectStyle.CLEAR,
        tintColor = Color.White,
        tintAlpha = 0.04f,
        baseAlpha = 0.18f,
        elevated = false,
        borderAlpha = 0.12f,
        darkScrimAlpha = 0f,
        enableBlur = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AurenDefaultCoverArt(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "AUREN",
                style = AurenEditorialType.wordmark.copy(shadow = AurenGlassTextShadow),
                color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Pure sound. Zero noise.",
                style = MaterialTheme.typography.bodySmall.copy(shadow = AurenGlassTextShadow),
                color = Color.White.copy(alpha = 0.82f),
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.18f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = AurenEditorialType.tabularMeta.copy(fontWeight = FontWeight.SemiBold, shadow = AurenGlassTextShadow),
                    color = Color.White,
                )
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("ABOUT")

    SettingsGlassCard {
        // Expandable: What is AUREN
        ExpandableAboutRow(
            icon = Icons.Filled.Info,
            title = "What is AUREN",
            subtitle = "Our vision, listening principles & core craft",
            expanded = whatIsExpanded,
            accent = accent,
            tag = "about_what_is_auren",
            onToggle = { whatIsExpanded = !whatIsExpanded },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "AUREN is an open-source music player for Android, built around Journey: a listening experience that connects your music to the places and moments you move through. Start a Journey and AUREN can shape a soundtrack around your route, the atmosphere, and the way your trip unfolds.",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = AurenTextSecondary,
                )
                Text(
                    text = "Journey is AUREN’s signature feature. It brings location-aware listening, route tracking, and a soundtrack that can respond to your trip together, while preserving the simple controls you need on the move. You can also revisit Journey memories and keep listening when connectivity is limited.",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = AurenTextSecondary,
                )
                Text(
                    text = "Alongside Journey, AUREN gives you your music library, discovery, synchronized lyrics, offline listening, and playback controls in one focused app. It is developed as an open-source project, with Journey at the heart of a more personal way to listen while you travel.",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = AurenTextSecondary,
                )
            }
        }

        SettingsRowDivider()

        // Expandable: Changelog
        ExpandableAboutRow(
            icon = Icons.Filled.NewReleases,
            title = "Changelog",
            subtitle = "Release notes & recent improvements",
            expanded = changelogExpanded,
            accent = accent,
            tag = "about_changelog",
            onToggle = { changelogExpanded = !changelogExpanded },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AurenChangelog.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Text(
                                text = entry.version,
                                style = AurenEditorialType.tabularMeta.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                ),
                                color = accent,
                            )
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AurenTextPrimary,
                            )
                        }
                        entry.highlights.forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accent.copy(alpha = 0.85f),
                                )
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                                    color = AurenTextSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    SettingsSectionLabel("LEGAL & CREDITS")
    SettingsGlassCard {
        SettingsActionRow(
            icon = Icons.Filled.Policy,
            title = "Open-source licenses & credits",
            subtitle = "Third-party libraries and service attributions",
            accentTint = accent,
            tag = "about_open_source_licenses",
            onClick = onOpenLicenses,
        )
    }
}

@Composable
private fun ExpandableAboutRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    accent: Color,
    tag: String,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "about_expand_chevron",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (expanded) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (expanded) accent else AurenTextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AurenTextPrimary,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                )
            }
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = if (expanded) accent else AurenTextMuted,
                modifier = Modifier
                    .size(22.dp)
                    .rotate(chevronRot),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            content()
        }
    }
}

@Composable
fun SettingsLicensesDialog(
    accent: Color,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF16161B),
        titleContentColor = AurenTextPrimary,
        shape = RoundedCornerShape(26.dp),
        title = {
            Column {
                Text(
                    text = "Open-source licenses",
                    style = AurenEditorialType.serifSection,
                    color = AurenTextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Libraries and services powering AUREN v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AurenTextSecondary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AurenLicenseGroups.forEach { group ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = group.category,
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.3.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = AurenTextMuted,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0E0E12))
                                .border(0.7.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp)),
                        ) {
                            group.items.forEachIndexed { idx, lib ->
                                if (idx > 0) SettingsRowDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lib.name,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = AurenTextPrimary,
                                        )
                                        Text(
                                            text = lib.purpose,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                            color = AurenTextSecondary,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(accent.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = lib.license,
                                            style = AurenEditorialType.tabularMeta.copy(
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Close", color = accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
