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
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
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
import kotlinx.coroutines.Dispatchers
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
 * and native Android media notifications.
 */
@OptIn(UnstableApi::class)
class AurenPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_notif_auren)
        setMediaNotificationProvider(notificationProvider)

        val app = application as AurenApplication
        val okHttpFactory = OkHttpDataSource.Factory(app.container.httpClient)
        val dataSourceFactory = DefaultDataSource.Factory(this, okHttpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(audioSessionId)
            }
        })
        exoPlayer = player
        attachEqualizer(player.audioSessionId)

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
            onToggle = { enabled ->
                runCatching { equalizer?.enabled = enabled }
            },
            onPreset = { presetName ->
                applyEqualizerPreset(presetName)
            },
            onCustomBands = { bands ->
                applyEqualizerBands(bands)
            },
        )
    }

    private fun attachEqualizer(sessionId: Int) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
        runCatching { equalizer?.release() }
        equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
        EqualizerBridge.lastEnabled?.let { enabled ->
            runCatching { equalizer?.enabled = enabled }
        }
        val lastPreset = EqualizerBridge.lastPreset
        val lastBands = EqualizerBridge.lastCustomBands
        when {
            lastPreset.equals("Custom", ignoreCase = true) && lastBands != null -> applyEqualizerBands(lastBands)
            lastPreset != null -> applyEqualizerPreset(lastPreset)
            lastBands != null -> applyEqualizerBands(lastBands)
        }
    }

    private fun applyEqualizerPreset(presetName: String) {
        if (presetName.equals("Custom", ignoreCase = true)) {
            EqualizerBridge.lastCustomBands?.let { applyEqualizerBands(it) }
            return
        }
        applyEqualizerBands(EqualizerBridge.presetBands(presetName))
    }

    private fun applyEqualizerBands(normalizedBands: List<Float>) {
        val eq = equalizer ?: return
        runCatching {
            val bandCount = eq.numberOfBands.toInt()
            if (bandCount <= 0) return
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            val mid = (min + max) / 2
            val halfSpan = (max - min) / 2f
            val safe = EqualizerBridge.clampBands(normalizedBands)
            for (b in 0 until bandCount) {
                val mappedIdx = if (bandCount == 1) 0 else ((b.toFloat() / (bandCount - 1)) * 4f).toInt().coerceIn(0, 4)
                val level = (mid + safe[mappedIdx] * halfSpan).toInt().coerceIn(min, max).toShort()
                eq.setBandLevel(b.toShort(), level)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exoPlayer
        val app = application as? AurenApplication
        if (player != null && app != null && player.mediaItemCount > 0) {
            val savedPos = player.currentPosition.coerceAtLeast(0L)
            val savedTrackKey = player.currentMediaItem?.mediaId
            runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(500L) {
                        val queueDao = app.container.database.queueDao()
                        val existing = queueDao.getPlaybackState()
                        val queueItem = savedTrackKey?.let { key ->
                            queueDao.getQueueItems().firstOrNull { it.trackCompositeKey == key }
                        }
                        queueDao.savePlaybackState(
                            PlaybackStateEntity(
                                id = 1,
                                currentQueueId = queueItem?.queueId ?: existing?.currentQueueId,
                                currentTrackKey = savedTrackKey ?: existing?.currentTrackKey,
                                positionMs = savedPos,
                                repeatMode = existing?.repeatMode ?: RepeatMode.OFF.name,
                                isShuffleEnabled = existing?.isShuffleEnabled ?: player.shuffleModeEnabled,
                                updatedAtEpochMs = System.currentTimeMillis(),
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

    override fun onDestroy() {
        EqualizerBridge.clear()
        runCatching { equalizer?.release() }
        equalizer = null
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
        const val CHANNEL_ID = "auren_playback"
        const val NOTIFICATION_ID = 1001
    }
}

object EqualizerBridge {
    @Volatile var lastEnabled: Boolean? = null
    @Volatile var lastPreset: String? = null
    @Volatile var lastCustomBands: List<Float>? = null
    private var toggleCallback: ((Boolean) -> Unit)? = null
    private var presetCallback: ((String) -> Unit)? = null
    private var customBandsCallback: ((List<Float>) -> Unit)? = null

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
    ) {
        toggleCallback = onToggle
        presetCallback = onPreset
        customBandsCallback = onCustomBands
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
    }
}
