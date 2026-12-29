package com.auren.music.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.auren.music.AurenApplication
import com.auren.music.MainActivity
import com.auren.music.R
import com.auren.music.data.local.db.PlaybackStateEntity
import com.auren.music.domain.model.RepeatMode
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

object NotificationMetadataFormatter {
    fun computeArtistLine(trackArtist: String?, activeLyric: String?): String {
        val lyric = activeLyric?.trim()?.takeIf { it.isNotEmpty() }
        if (lyric != null) return lyric
        val artist = trackArtist?.trim()?.takeIf { it.isNotEmpty() }
        return artist ?: "Unknown artist"
    }

    fun computeNavigationAvailability(
        queueSize: Int,
        currentIndex: Int,
        repeatMode: RepeatMode,
    ): Pair<Boolean, Boolean> {
        if (queueSize <= 0 || currentIndex < 0) return false to false
        val hasPrevious = true
        val hasNext = currentIndex < queueSize - 1 || repeatMode == RepeatMode.ALL
        return hasPrevious to hasNext
    }

    fun clampResumePositionMs(positionMs: Long, durationMs: Long): Long {
        val safePos = positionMs.coerceAtLeast(0L)
        return if (durationMs > 0L) {
            safePos.coerceAtMost((durationMs - 200L).coerceAtLeast(0L))
        } else safePos
    }
}

/**
 * Standard Media3 MediaSessionService backed directly by ExoPlayer with no wrapper layer.
 * Guarantees reliable Play/Pause/Prev/Next/Seek controls, continuous queue playback,
 * reliable hardware Equalizer persistence across track transitions, and native media notifications.
 */
@OptIn(UnstableApi::class)
class AurenPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var activeAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var needsTrackEqReapply: Boolean = false
    private var lastAppliedTrackMediaId: String? = null
    private var snapshotJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        isTearingDown = false
        createNotificationChannel()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_notif_auren)
        setMediaNotificationProvider(notificationProvider)

        val app = application as AurenApplication
        val okHttpFactory = OkHttpDataSource.Factory(app.container.httpClient)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/133.0.0.0 Mobile Safari/537.36")
        val baseDataSourceFactory = DefaultDataSource.Factory(this, okHttpFactory)
        val dataSourceFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec ->
            val key = dataSpec.key.orEmpty()
            if (!key.startsWith("auren-http-headers:")) {
                dataSpec
            } else {
                val encoded = key.removePrefix("auren-http-headers:")
                val headers = runCatching {
                    android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                        .toString(Charsets.UTF_8)
                        .lineSequence()
                        .mapNotNull { line ->
                            val split = line.indexOf(':')
                            if (split <= 0) null else line.substring(0, split) to line.substring(split + 1)
                        }
                        .toMap()
                }.getOrDefault(emptyMap())
                dataSpec.buildUpon().setHttpRequestHeaders(headers).build()
            }
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ 15_000,
                        /* maxBufferMs = */ 50_000,
                        /* bufferForPlaybackMs = */ 1_500,
                        /* bufferForPlaybackAfterRebufferMs = */ 3_000,
                    )
                    .build(),
            )
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
                val sessionChanged = audioSessionId != activeAudioSessionId
                activeAudioSessionId = audioSessionId
                if (sessionChanged) {
                    needsTrackEqReapply = true
                    syncEqualizerState(forceRecreate = true)
                } else if (!isEqualizerHealthy()) {
                    syncEqualizerState(forceRecreate = false)
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri
                if (uri?.scheme == "auren") return
                if (player.volume < 0.99f) player.volume = 1f
                val mediaId = mediaItem?.mediaId
                if (mediaId != lastAppliedTrackMediaId || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    lastAppliedTrackMediaId = mediaId
                    // Never release/recreate Equalizer on the same audioSessionId — doing so stalls AudioFlinger on many devices.
                    if (EqualizerBridge.lastEnabled == true && !isEqualizerHealthy()) {
                        syncEqualizerState(forceRecreate = false)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    if (player.volume < 0.99f) player.volume = 1f
                    if (needsTrackEqReapply || !isEqualizerHealthy()) {
                        syncEqualizerState(forceRecreate = false)
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    if (player.volume < 0.99f) player.volume = 1f
                    if (needsTrackEqReapply || !isEqualizerHealthy()) {
                        syncEqualizerState(forceRecreate = false)
                    }
                    startLiveResumeSnapshotLoop(player)
                } else {
                    snapshotJob?.cancel()
                    snapshotJob = null
                }
            }
        })
        exoPlayer = player
        activeAudioSessionId = player.audioSessionId

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val fallbackBitmapLoader = FallbackArtworkBitmapLoader(
            CacheBitmapLoader(DataSourceBitmapLoader.Builder(this).build())
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setBitmapLoader(fallbackBitmapLoader)
            .build()

        EqualizerBridge.bind(
            onToggle = {
                syncEqualizerState(forceRecreate = false)
            },
            onPreset = {
                syncEqualizerState(forceRecreate = false)
            },
            onCustomBands = {
                syncEqualizerState(forceRecreate = false)
            },
            onReapply = { forceRecreate ->
                syncEqualizerState(forceRecreate = forceRecreate)
            },
        )

        // Hydrate EQ state immediately if the service starts independently of MainActivity.
        serviceScope.launch {
            val saved = runCatching { app.container.settingsStore.settings.first() }.getOrNull()
            if (saved != null && EqualizerBridge.lastEnabled == null) {
                EqualizerBridge.syncSnapshot(
                    enabled = saved.equalizerEnabled,
                    preset = saved.equalizerPreset,
                    customBands = saved.equalizerCustomBands,
                )
            } else {
                syncEqualizerState(forceRecreate = false)
            }
        }
    }

    private fun isEqualizerHealthy(): Boolean {
        val desiredEnabled = EqualizerBridge.lastEnabled ?: return true
        val eq = equalizer ?: return !desiredEnabled
        return runCatching {
            eq.hasControl() && eq.enabled == desiredEnabled
        }.getOrDefault(false)
    }

    private fun createEqualizer(sessionId: Int): Equalizer? {
        return runCatching {
            Equalizer(EQ_PRIORITY, sessionId)
        }.onFailure { err ->
            Log.w(TAG, "Unable to attach Equalizer for session=$sessionId", err)
        }.getOrNull()
    }

    private fun releaseEqualizer() {
        runCatching { equalizer?.release() }
        equalizer = null
    }

    /**
     * Ensures the hardware Equalizer matches [EqualizerBridge]'s current snapshot.
     * Always writes band levels BEFORE enabling the effect so Android AudioEffect DSPs
     * never latch onto stale/zeroed coefficients or drop into flat attenuated state.
     */
    private fun syncEqualizerState(forceRecreate: Boolean) {
        val playerSession = exoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
        val sessionId = if (playerSession != C.AUDIO_SESSION_ID_UNSET && playerSession > 0) {
            playerSession
        } else {
            activeAudioSessionId
        }
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return

        val desiredEnabled = EqualizerBridge.lastEnabled ?: false
        val desiredBands = EqualizerBridge.resolveActiveBands()

        if (!desiredEnabled) {
            val existing = equalizer
            if (existing != null) {
                runCatching {
                    if (existing.hasControl()) {
                        existing.enabled = false
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed to disable Equalizer cleanly", err)
                }
            }
            activeAudioSessionId = sessionId
            needsTrackEqReapply = false
            return
        }

        val sessionChanged = sessionId != activeAudioSessionId
        val lostControl = equalizer?.let { eq ->
            runCatching { !eq.hasControl() }.getOrDefault(true)
        } ?: true

        if (forceRecreate || sessionChanged || equalizer == null || lostControl) {
            releaseEqualizer()
            activeAudioSessionId = sessionId
            equalizer = createEqualizer(sessionId)
        }

        var eq = equalizer ?: return
        val applied = applyBandsAndEnable(eq, desiredBands)
        if (!applied && !forceRecreate) {
            // Single recovery retry if the existing instance lost control or rejected updates on track switch.
            releaseEqualizer()
            equalizer = createEqualizer(sessionId)
            eq = equalizer ?: return
            applyBandsAndEnable(eq, desiredBands)
        }
        needsTrackEqReapply = false
    }

    private fun applyBandsAndEnable(eq: Equalizer, normalizedBands: List<Float>): Boolean {
        return runCatching {
            if (!eq.hasControl()) return false
            val bandCount = eq.numberOfBands.toInt()
            if (bandCount <= 0) return false
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()

            // Write band levels only when changed so active DSP filters stay glitch-free.
            for (b in 0 until bandCount) {
                val level = EqualizerBridge.mapBandLevelMillibels(
                    normalizedBands = normalizedBands,
                    bandIndex = b,
                    bandCount = bandCount,
                    minMb = minMb,
                    maxMb = maxMb,
                ).toShort()
                val current = runCatching { eq.getBandLevel(b.toShort()) }.getOrNull()
                if (current != level) {
                    eq.setBandLevel(b.toShort(), level)
                }
            }
            // Enable only when transitioning from disabled to avoid stalling AudioFlinger on track changes.
            if (!eq.enabled) {
                eq.enabled = true
            }
            eq.enabled
        }.onFailure { err ->
            Log.w(TAG, "Failed to apply Equalizer bands", err)
        }.getOrDefault(false)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Guard first so trailing pause()/stop()/clearMediaItems() callbacks can never overwrite with 0ms.
        isTearingDown = true
        snapshotJob?.cancel()
        snapshotJob = null
        val player = exoPlayer
        val app = application as? AurenApplication
        if (player != null && app != null && player.mediaItemCount > 0) {
            val savedPos = player.currentPosition.coerceAtLeast(0L)
            val savedTrackKey = player.currentMediaItem?.mediaId
            val savedIndex = player.currentMediaItemIndex.coerceAtLeast(0)
            val savedIsRealUri = player.currentMediaItem?.localConfiguration?.uri?.scheme != "auren"
            runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(800L) {
                        val queueDao = app.container.database.queueDao()
                        val existing = queueDao.getPlaybackState()
                        val queueItems = queueDao.getQueueItems()
                        val matchedQueueItem = queueItems.getOrNull(savedIndex)
                            ?.takeIf { savedTrackKey == null || it.trackCompositeKey == savedTrackKey }
                            ?: savedTrackKey?.let { key -> queueItems.firstOrNull { it.trackCompositeKey == key } }
                        val effectiveTrackKey = savedTrackKey ?: matchedQueueItem?.trackCompositeKey ?: existing?.currentTrackKey
                        val effectiveQueueId = matchedQueueItem?.queueId ?: existing?.currentQueueId
                        val effectivePos = if (savedIsRealUri && savedPos > 0L) {
                            savedPos
                        } else if (existing?.currentTrackKey == effectiveTrackKey && (existing?.positionMs ?: 0L) > 0L) {
                            existing?.positionMs ?: 0L
                        } else {
                            savedPos
                        }
                        val nowMs = System.currentTimeMillis()
                        if (effectiveTrackKey != null) {
                            getSharedPreferences(AurenPlayerController.RESUME_PREFS_NAME, MODE_PRIVATE)
                                .edit()
                                .putString(AurenPlayerController.KEY_RESUME_TRACK, effectiveTrackKey)
                                .putString(AurenPlayerController.KEY_RESUME_QUEUE_ID, effectiveQueueId)
                                .putInt(AurenPlayerController.KEY_RESUME_INDEX, matchedQueueItem?.position ?: savedIndex)
                                .putLong(AurenPlayerController.KEY_RESUME_POS_MS, effectivePos)
                                .putLong(AurenPlayerController.KEY_RESUME_UPDATED_AT, nowMs)
                                .commit()
                        }
                        queueDao.savePlaybackState(
                            PlaybackStateEntity(
                                id = 1,
                                currentQueueId = effectiveQueueId,
                                currentTrackKey = effectiveTrackKey,
                                positionMs = effectivePos,
                                repeatMode = existing?.repeatMode ?: RepeatMode.OFF.name,
                                isShuffleEnabled = existing?.isShuffleEnabled ?: player.shuffleModeEnabled,
                                updatedAtEpochMs = nowMs,
                            )
                        )
                    }
                }
            }
        }
        runCatching {
            player?.playWhenReady = false
            player?.pause()
            player?.stop()
            player?.clearMediaItems()
        }
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(NOTIFICATION_ID)
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun startLiveResumeSnapshotLoop(player: ExoPlayer) {
        if (snapshotJob?.isActive == true) return
        snapshotJob = serviceScope.launch {
            while (isActive && !isTearingDown) {
                delay(1_200L)
                if (isTearingDown || !player.isPlaying) continue
                val mediaItem = player.currentMediaItem ?: continue
                if (mediaItem.localConfiguration?.uri?.scheme == "auren") continue
                val trackKey = mediaItem.mediaId.takeIf { it.isNotBlank() } ?: continue
                val posMs = player.currentPosition.coerceAtLeast(0L)
                if (posMs <= 0L) continue
                val index = player.currentMediaItemIndex.coerceAtLeast(0)
                val nowMs = System.currentTimeMillis()
                val prefs = getSharedPreferences(AurenPlayerController.RESUME_PREFS_NAME, MODE_PRIVATE)
                serviceScope.launch(Dispatchers.IO) {
                    if (isTearingDown) return@launch
                    prefs.edit()
                        .putString(AurenPlayerController.KEY_RESUME_TRACK, trackKey)
                        .putInt(AurenPlayerController.KEY_RESUME_INDEX, index)
                        .putLong(AurenPlayerController.KEY_RESUME_POS_MS, posMs)
                        .putLong(AurenPlayerController.KEY_RESUME_UPDATED_AT, nowMs)
                        .commit()
                }
            }
        }
    }

    override fun onDestroy() {
        isTearingDown = true
        snapshotJob?.cancel()
        snapshotJob = null
        EqualizerBridge.clear()
        releaseEqualizer()
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.playback_channel_description)
                setShowBadge(false)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "AurenPlaybackService"
        private const val EQ_PRIORITY = 0
        const val CHANNEL_ID = "auren_playback"
        const val NOTIFICATION_ID = 1001
        @Volatile
        var isTearingDown: Boolean = false
    }
}

object EqualizerBridge {
    @Volatile var lastEnabled: Boolean? = null
    @Volatile var lastPreset: String? = null
    @Volatile var lastCustomBands: List<Float>? = null
    private var toggleCallback: ((Boolean) -> Unit)? = null
    private var presetCallback: ((String) -> Unit)? = null
    private var customBandsCallback: ((List<Float>) -> Unit)? = null
    private var reapplyCallback: ((Boolean) -> Unit)? = null

    val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    val availablePresets = listOf("Flat", "Warmth", "Bass Boost", "Vocal", "Acoustic", "Rock")
    const val CUSTOM_PRESET = "Custom"
    const val MAX_DB_DISPLAY = 15f

    fun presetBands(preset: String): List<Float> = when (preset.lowercase()) {
        "warmth", "crimson warmth" -> listOf(0.36f, 0.18f, -0.04f, 0.08f, 0.24f)
        "bass boost" -> listOf(0.76f, 0.44f, -0.08f, -0.10f, 0.02f)
        "vocal" -> listOf(-0.24f, 0.04f, 0.56f, 0.44f, -0.06f)
        "acoustic" -> listOf(0.20f, 0.06f, 0.16f, 0.38f, 0.30f)
        "rock" -> listOf(0.52f, 0.10f, -0.18f, 0.28f, 0.56f)
        "custom" -> clampBands(lastCustomBands ?: listOf(0f, 0f, 0f, 0f, 0f))
        else -> listOf(0f, 0f, 0f, 0f, 0f)
    }

    /** Returns the active 5-band normalized curve matching the current preset/custom state. */
    fun resolveActiveBands(
        preset: String? = lastPreset,
        customBands: List<Float>? = lastCustomBands,
    ): List<Float> {
        return when {
            preset.equals(CUSTOM_PRESET, ignoreCase = true) -> clampBands(customBands ?: emptyList())
            !preset.isNullOrBlank() -> presetBands(preset)
            customBands != null -> clampBands(customBands)
            else -> listOf(0f, 0f, 0f, 0f, 0f)
        }
    }

    /** Maps our 5 normalized anchor bands [-1, 1] smoothly onto any hardware band count (e.g. 5, 8, 10). */
    fun mapBandLevelMillibels(
        normalizedBands: List<Float>,
        bandIndex: Int,
        bandCount: Int,
        minMb: Int,
        maxMb: Int,
    ): Int {
        if (bandCount <= 0) return 0
        val safe = clampBands(normalizedBands)
        val normalized = if (bandCount == 1) {
            safe[2]
        } else {
            val pos = ((bandIndex.coerceIn(0, bandCount - 1)).toFloat() / (bandCount - 1).toFloat()) * 4f
            val lo = pos.toInt().coerceIn(0, 4)
            val hi = (lo + 1).coerceIn(0, 4)
            val frac = pos - lo
            safe[lo] + (safe[hi] - safe[lo]) * frac
        }
        val mid = (minMb + maxMb) / 2f
        val halfSpan = (maxMb - minMb) / 2f
        return (mid + normalized * halfSpan).toInt().coerceIn(minMb, maxMb)
    }

    fun clampBands(bands: List<Float>): List<Float> =
        (0 until 5).map { idx -> (bands.getOrNull(idx) ?: 0f).coerceIn(-1f, 1f) }

    fun updateBand(bands: List<Float>, index: Int, value: Float): List<Float> {
        val clamped = clampBands(bands).toMutableList()
        if (index in clamped.indices) {
            clamped[index] = value.coerceIn(-1f, 1f)
        }
        return clamped
    }

    fun snapCenterDetent(raw: Float, threshold: Float = 0.035f): Float {
        val clamped = raw.coerceIn(-1f, 1f)
        return when {
            kotlin.math.abs(clamped) <= threshold -> 0f
            clamped >= 1f - 0.02f -> 1f
            clamped <= -1f + 0.02f -> -1f
            else -> clamped
        }
    }

    fun formatDb(normalized: Float): String {
        val db = (normalized.coerceIn(-1f, 1f) * MAX_DB_DISPLAY)
        val rounded = (kotlin.math.round(db * 2f) / 2f)
        return when {
            rounded > 0f -> "+${if (rounded % 1f == 0f) rounded.toInt() else rounded} dB"
            rounded < 0f -> "${if (rounded % 1f == 0f) rounded.toInt() else rounded} dB"
            else -> "0 dB"
        }
    }

    fun bind(
        onToggle: (Boolean) -> Unit,
        onPreset: (String) -> Unit,
        onCustomBands: (List<Float>) -> Unit,
        onReapply: ((Boolean) -> Unit)? = null,
    ) {
        toggleCallback = onToggle
        presetCallback = onPreset
        customBandsCallback = onCustomBands
        reapplyCallback = onReapply
        if (lastEnabled != null) {
            reapplyCallback?.invoke(false)
        }
    }

    /** Atomically updates the active EQ snapshot and re-syncs the bound playback service. */
    fun syncSnapshot(enabled: Boolean, preset: String, customBands: List<Float>) {
        lastEnabled = enabled
        lastPreset = preset
        lastCustomBands = if (preset.equals(CUSTOM_PRESET, ignoreCase = true)) {
            clampBands(customBands)
        } else {
            presetBands(preset)
        }
        reapplyCallback?.invoke(false) ?: toggleCallback?.invoke(enabled)
    }

    fun reapply(forceRecreate: Boolean = false) {
        reapplyCallback?.invoke(forceRecreate)
    }

    fun setEnabled(enabled: Boolean) {
        lastEnabled = enabled
        toggleCallback?.invoke(enabled)
    }

    fun setPreset(preset: String) {
        lastPreset = preset
        if (!preset.equals(CUSTOM_PRESET, ignoreCase = true)) {
            lastCustomBands = presetBands(preset)
        }
        presetCallback?.invoke(preset)
    }

    fun setCustomBands(bands: List<Float>) {
        val clamped = clampBands(bands)
        lastCustomBands = clamped
        lastPreset = CUSTOM_PRESET
        customBandsCallback?.invoke(clamped)
    }

    fun clear() {
        toggleCallback = null
        presetCallback = null
        customBandsCallback = null
        reapplyCallback = null
    }
}
