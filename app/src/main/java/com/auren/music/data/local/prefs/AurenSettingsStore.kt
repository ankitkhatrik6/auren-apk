package com.auren.music.data.local.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.auren.music.domain.model.DownloadQualityPreference
import com.auren.music.domain.model.LibrarySortOrder
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.MiniPlayerStyle
import com.auren.music.domain.model.PlayerArtworkStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aurenDataStore by preferencesDataStore(name = "auren_settings")

enum class AudioQualityPreference(val label: String) {
    LOW("Data Saver"),
    MEDIUM("Balanced"),
    HIGH("High"),
}

data class AurenSettings(
    val amoledBlack: Boolean = false,
    val crimsonIntensity: Float = 0.85f,
    val dynamicArtworkColors: Boolean = true,
    val reducedMotion: Boolean = false,
    val playerArtworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.FULL,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.ROUNDED,
    val audioQuality: AudioQualityPreference = AudioQualityPreference.HIGH,
    val downloadQuality: DownloadQualityPreference = DownloadQualityPreference.HIGH,
    val gaplessPlayback: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val volumeNormalization: Boolean = false,
    val lyricsPrimarySource: LyricsSourceId = LyricsSourceId.LRCLIB,
    val autoScrollLyrics: Boolean = true,
    val showLyricsTranslation: Boolean = true,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = "Flat",
    val equalizerCustomBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val wifiOnlyDownloads: Boolean = true,
    val preferLocalMatch: Boolean = true,
    val defaultLibrarySort: LibrarySortOrder = LibrarySortOrder.DEFAULT,
    val onboardingCompleted: Boolean = false,
    val onboardingSentinelInitialized: Boolean = false,
    val lastDominantArgb: Int? = null,
    val lastVibrantArgb: Int? = null,
    val lastMutedArgb: Int? = null,
    val journeyMemoriesEnabled: Boolean = true,
    val journeyArrivalPromptEnabled: Boolean = true,
)

class AurenSettingsStore(private val context: Context) {
    private object Keys {
        val AMOLED = booleanPreferencesKey("amoled_black")
        val CRIMSON_INTENSITY = floatPreferencesKey("crimson_intensity")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_artwork_colors")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val ARTWORK_STYLE = stringPreferencesKey("player_artwork_style")
        val MINI_PLAYER_STYLE = stringPreferencesKey("mini_player_style")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val GAPLESS = booleanPreferencesKey("gapless_playback")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_seconds")
        val VOLUME_NORM = booleanPreferencesKey("volume_normalization")
        val LYRICS_PRIMARY = stringPreferencesKey("lyrics_primary_source")
        val AUTO_SCROLL_LYRICS = booleanPreferencesKey("auto_scroll_lyrics")
        val SHOW_TRANSLATION = booleanPreferencesKey("show_lyrics_translation")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_CUSTOM_BANDS = stringPreferencesKey("eq_custom_bands")
        val WIFI_ONLY_DL = booleanPreferencesKey("wifi_only_downloads")
        val PREFER_LOCAL = booleanPreferencesKey("prefer_local_match")
        val DEFAULT_LIB_SORT = stringPreferencesKey("default_library_sort")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ONBOARDING_SENTINEL = booleanPreferencesKey("onboarding_sentinel_initialized")
        val LAST_DOMINANT_ARGB = intPreferencesKey("last_dominant_argb")
        val LAST_VIBRANT_ARGB = intPreferencesKey("last_vibrant_argb")
        val LAST_MUTED_ARGB = intPreferencesKey("last_muted_argb")
        val JOURNEY_MEMORIES_ENABLED = booleanPreferencesKey("journey_memories_enabled")
        val JOURNEY_ARRIVAL_PROMPT_ENABLED = booleanPreferencesKey("journey_arrival_prompt_enabled")
    }

    val settings: Flow<AurenSettings> = context.aurenDataStore.data.map { prefs ->
        AurenSettings(
            amoledBlack = prefs[Keys.AMOLED] ?: false,
            crimsonIntensity = prefs[Keys.CRIMSON_INTENSITY] ?: 0.85f,
            dynamicArtworkColors = prefs[Keys.DYNAMIC_COLORS] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            playerArtworkStyle = PlayerArtworkStyle.fromKey(prefs[Keys.ARTWORK_STYLE]),
            miniPlayerStyle = MiniPlayerStyle.fromKey(prefs[Keys.MINI_PLAYER_STYLE]),
            audioQuality = prefs[Keys.AUDIO_QUALITY]?.let { name ->
                AudioQualityPreference.entries.firstOrNull { it.name == name }
            } ?: AudioQualityPreference.HIGH,
            downloadQuality = DownloadQualityPreference.fromKey(prefs[Keys.DOWNLOAD_QUALITY]),
            gaplessPlayback = prefs[Keys.GAPLESS] ?: true,
            crossfadeSeconds = prefs[Keys.CROSSFADE_SEC] ?: 0,
            volumeNormalization = prefs[Keys.VOLUME_NORM] ?: false,
            lyricsPrimarySource = LyricsSourceId.fromKey(prefs[Keys.LYRICS_PRIMARY]),
            autoScrollLyrics = prefs[Keys.AUTO_SCROLL_LYRICS] ?: true,
            showLyricsTranslation = prefs[Keys.SHOW_TRANSLATION] ?: true,
            equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            equalizerPreset = prefs[Keys.EQ_PRESET] ?: "Flat",
            equalizerCustomBands = decodeBands(prefs[Keys.EQ_CUSTOM_BANDS]),
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DL] ?: true,
            preferLocalMatch = prefs[Keys.PREFER_LOCAL] ?: true,
            defaultLibrarySort = prefs[Keys.DEFAULT_LIB_SORT]?.let { name ->
                LibrarySortOrder.entries.firstOrNull { it.name == name }
            } ?: LibrarySortOrder.DEFAULT,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            onboardingSentinelInitialized = prefs[Keys.ONBOARDING_SENTINEL] ?: false,
            lastDominantArgb = prefs[Keys.LAST_DOMINANT_ARGB],
            lastVibrantArgb = prefs[Keys.LAST_VIBRANT_ARGB],
            lastMutedArgb = prefs[Keys.LAST_MUTED_ARGB],
            journeyMemoriesEnabled = prefs[Keys.JOURNEY_MEMORIES_ENABLED] ?: true,
            journeyArrivalPromptEnabled = prefs[Keys.JOURNEY_ARRIVAL_PROMPT_ENABLED] ?: true,
        )
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.AMOLED] = enabled }
    }

    suspend fun setCrimsonIntensity(value: Float) {
        context.aurenDataStore.edit { it[Keys.CRIMSON_INTENSITY] = value.coerceIn(0.25f, 1f) }
    }

    suspend fun setDynamicArtworkColors(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.DYNAMIC_COLORS] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setPlayerArtworkStyle(style: PlayerArtworkStyle) {
        context.aurenDataStore.edit { it[Keys.ARTWORK_STYLE] = style.name }
    }

    suspend fun setMiniPlayerStyle(style: MiniPlayerStyle) {
        context.aurenDataStore.edit { it[Keys.MINI_PLAYER_STYLE] = style.name }
    }

    suspend fun setAudioQuality(quality: AudioQualityPreference) {
        context.aurenDataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setDownloadQuality(quality: DownloadQualityPreference) {
        context.aurenDataStore.edit { it[Keys.DOWNLOAD_QUALITY] = quality.name }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.GAPLESS] = enabled }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.aurenDataStore.edit { it[Keys.CROSSFADE_SEC] = seconds.coerceIn(0, 12) }
    }

    suspend fun setVolumeNormalization(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.VOLUME_NORM] = enabled }
    }

    suspend fun setLyricsPrimarySource(source: LyricsSourceId) {
        context.aurenDataStore.edit { it[Keys.LYRICS_PRIMARY] = source.key }
    }

    suspend fun setAutoScrollLyrics(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.AUTO_SCROLL_LYRICS] = enabled }
    }

    suspend fun setShowLyricsTranslation(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.SHOW_TRANSLATION] = enabled }
    }

    suspend fun setEqualizerEnabled(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun setEqualizerPreset(preset: String) {
        context.aurenDataStore.edit { it[Keys.EQ_PRESET] = preset }
    }

    suspend fun setEqualizerCustomBands(bands: List<Float>) {
        val clamped = (0 until 5).map { idx -> (bands.getOrNull(idx) ?: 0f).coerceIn(-1f, 1f) }
        context.aurenDataStore.edit {
            it[Keys.EQ_CUSTOM_BANDS] = clamped.joinToString(",")
        }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.WIFI_ONLY_DL] = enabled }
    }

    suspend fun setPreferLocalMatch(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.PREFER_LOCAL] = enabled }
    }

    suspend fun setDefaultLibrarySort(sort: LibrarySortOrder) {
        context.aurenDataStore.edit { it[Keys.DEFAULT_LIB_SORT] = sort.name }
    }

    suspend fun markOnboardingInitialized(completed: Boolean) {
        context.aurenDataStore.edit {
            it[Keys.ONBOARDING_SENTINEL] = true
            it[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.aurenDataStore.edit {
            it[Keys.ONBOARDING_SENTINEL] = true
            it[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun saveLastArtworkPalette(dominantArgb: Int, vibrantArgb: Int, mutedArgb: Int) {
        context.aurenDataStore.edit {
            it[Keys.LAST_DOMINANT_ARGB] = dominantArgb
            it[Keys.LAST_VIBRANT_ARGB] = vibrantArgb
            it[Keys.LAST_MUTED_ARGB] = mutedArgb
        }
    }

    suspend fun setJourneyMemoriesEnabled(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.JOURNEY_MEMORIES_ENABLED] = enabled }
    }

    suspend fun setJourneyArrivalPromptEnabled(enabled: Boolean) {
        context.aurenDataStore.edit { it[Keys.JOURNEY_ARRIVAL_PROMPT_ENABLED] = enabled }
    }

    private fun decodeBands(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return listOf(0f, 0f, 0f, 0f, 0f)
        val parsed = raw.split(",").mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-1f, 1f) }
        return if (parsed.size == 5) parsed else (0 until 5).map { parsed.getOrNull(it) ?: 0f }
    }
}
