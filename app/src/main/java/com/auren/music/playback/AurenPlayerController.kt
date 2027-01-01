package com.auren.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.auren.music.data.local.db.PlaybackStateEntity
import com.auren.music.data.local.db.QueueDao
import com.auren.music.data.local.db.QueueItemEntity
import com.auren.music.data.local.db.TrackCacheDao
import com.auren.music.data.local.prefs.AudioQualityPreference
import com.auren.music.data.local.prefs.AurenSettingsStore
import com.auren.music.data.local.toCacheEntity
import com.auren.music.data.local.toDomain
import com.auren.music.data.lyrics.LyricsEngine
import com.auren.music.data.lyrics.LyricsParser
import com.auren.music.data.repository.LibraryActionsRepository
import com.auren.music.data.theme.ArtworkPaletteExtractor
import com.auren.music.domain.model.ArtworkPaletteColors
import com.auren.music.domain.model.LyricsDocument
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.QueueItem
import com.auren.music.domain.model.RepeatMode
import com.auren.music.domain.model.ResolvedStream
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.MusicPlaybackRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.util.UUID

data class PlayerUiState(
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val streamNotice: String? = null,
    val streamRequiresAttestation: Boolean = false,
    val lyrics: LyricsDocument? = null,
    val isLoadingLyrics: Boolean = false,
    val lyricsError: String? = null,
    val paletteColors: ArtworkPaletteColors? = null,
) {
    val currentQueueItem: QueueItem?
        get() = queue.getOrNull(currentIndex)
    val currentTrack: Track?
        get() = currentQueueItem?.track
}

/**
 * Pure, testable guard preventing feedback loops between asynchronous Media3 IPC callbacks
 * (`onMediaItemTransition`, `onPlayerError`) and unresolved `auren://` queue placeholders.
 */
internal class PlaybackTransitionGuard(
    private val suppressWindowMs: Long = 900L,
    private val failureCooldownMs: Long = 2_500L,
    private val rapidWindowMs: Long = 1_500L,
    private val maxRapidAutoTransitions: Int = 3,
) {
    private var suppressUntilMs: Long = 0L
    private var expectedMediaId: String? = null
    private var inFlightResolveKey: String? = null
    private var inFlightResolveIndex: Int = -1
    private val recentFailureAtMs = mutableMapOf<String, Long>()
    private val recentAutoTransitionsMs = ArrayDeque<Long>()

    fun beginExpectedSync(mediaId: String, nowMs: Long) {
        expectedMediaId = mediaId
        suppressUntilMs = nowMs + suppressWindowMs
    }

    /** Returns true if an `onMediaItemTransition` event should be ignored as a stale/IPC echo. */
    fun shouldIgnoreTransition(
        eventMediaId: String?,
        reason: Int,
        nowMs: Long,
    ): Boolean {
        if (nowMs < suppressUntilMs) {
            val expected = expectedMediaId
            // Ignore stale echoes for other tracks or playlist-change notifications during IPC sync.
            if (expected != null && eventMediaId != expected) return true
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return true
            // Expected track arrived cleanly — clear suppression window.
            suppressUntilMs = 0L
            expectedMediaId = null
        } else if (expectedMediaId != null) {
            suppressUntilMs = 0L
            expectedMediaId = null
        }
        return false
    }

    fun isAlreadyResolving(index: Int, trackKey: String): Boolean =
        inFlightResolveIndex == index && inFlightResolveKey == trackKey

    fun markResolving(index: Int, trackKey: String) {
        inFlightResolveIndex = index
        inFlightResolveKey = trackKey
    }

    fun clearResolving(index: Int? = null, trackKey: String? = null) {
        if (index == null || (inFlightResolveIndex == index && inFlightResolveKey == trackKey)) {
            inFlightResolveIndex = -1
            inFlightResolveKey = null
        }
    }

    fun isInSuppressionWindow(nowMs: Long): Boolean = nowMs < suppressUntilMs

    fun recordFailure(trackKey: String, nowMs: Long) {
        recentFailureAtMs[trackKey] = nowMs
        if (recentFailureAtMs.size > 64) {
            val cutoff = nowMs - failureCooldownMs * 4
            recentFailureAtMs.entries.removeAll { it.value < cutoff }
        }
    }

    fun clearFailure(trackKey: String) {
        recentFailureAtMs.remove(trackKey)
    }

    /**
     * Checks whether an automatic (non-user-initiated) placeholder resolution is allowed.
     * Prevents tight error/transition loops across unresolved queue items.
     */
    fun allowAutoResolve(index: Int, trackKey: String, nowMs: Long): Boolean {
        if (isAlreadyResolving(index, trackKey)) return false
        val failedAt = recentFailureAtMs[trackKey]
        if (failedAt != null && nowMs - failedAt < failureCooldownMs) return false
        while (recentAutoTransitionsMs.isNotEmpty() && nowMs - recentAutoTransitionsMs.first() > rapidWindowMs) {
            recentAutoTransitionsMs.removeFirst()
        }
        if (recentAutoTransitionsMs.size >= maxRapidAutoTransitions) {
            return false
        }
        recentAutoTransitionsMs.addLast(nowMs)
        return true
    }

    fun resetAutoBreaker() {
        recentAutoTransitionsMs.clear()
    }
}

/**
 * Single source of truth synchronizing Room queue state with a standard Media3 ExoPlayer session.
 *
 * Key architecture guarantees:
 * - Real multi-item ExoPlayer queue for native Previous / Play-Pause / Next notifications and auto-advance.
 * - Isolated [positionMs] StateFlow so root screens never recompose on playback progress ticks.
 * - Safe, throttled in-place metadata updates for live notification lyrics (zero audio stutter).
 */
class AurenPlayerController(
    private val context: Context,
    private val playbackRepo: MusicPlaybackRepository,
    private val metadataRepo: com.auren.music.domain.repository.MusicMetadataRepository,
    private val queueDao: QueueDao,
    private val trackCacheDao: TrackCacheDao,
    private val libraryRepo: LibraryActionsRepository,
    private val lyricsEngine: LyricsEngine,
    private val paletteExtractor: ArtworkPaletteExtractor,
    private val settingsStore: AurenSettingsStore,
    private val isOnlineCheck: () -> Boolean = { true },
    private val offlinePoolProvider: (suspend () -> List<Track>)? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var controllerReadyWaiters = mutableListOf<() -> Unit>()
    private var positionTickerJob: Job? = null
    private var streamResolveJob: Job? = null
    private var preloadJob: Job? = null
    private var lyricsJob: Job? = null
    private var originalQueueOrder: List<QueueItem> = emptyList()
    private var lastNotifLyricLine: String? = null
    private var lastNotifUpdateElapsedMs: Long = 0L
    private val transitionGuard = PlaybackTransitionGuard()
    private var loadedQueueIds: List<String> = emptyList()
    private val recoveryAttempts = mutableMapOf<String, Int>()
    private val recordedPlayKeys = mutableSetOf<String>()
    private var similarLoadJob: Job? = null
    private val similarLoadedFor = mutableSetOf<String>()
    private var pendingRestorePositionMs: Long? = null
    private var pendingRestoreTrackKey: String? = null
    private val resumePrefs by lazy {
        context.getSharedPreferences(RESUME_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** Isolated fast-changing position stream to avoid recomposing unrelated screens. */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    init {
        connectController()
        restoreQueueFromDb()
        startPositionTicker()
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, AurenPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val ctrl = future.get()
                    mediaController = ctrl
                    attachPlayerListener(ctrl)
                    applyRepeatAndShuffleToPlayer(ctrl, _state.value.repeatMode, _state.value.shuffleEnabled)
                    _state.update {
                        val ctrlTrackMatches = ctrl.currentMediaItem?.mediaId == it.currentTrack?.compositeKey
                        val resolvedIndex = if (pendingRestorePositionMs != null && !ctrlTrackMatches) {
                            it.currentIndex
                        } else {
                            ctrl.currentMediaItemIndex.takeIf { idx -> idx in it.queue.indices } ?: it.currentIndex
                        }
                        it.copy(
                            currentIndex = resolvedIndex,
                            isPlaying = ctrl.isPlaying,
                            isBuffering = ctrl.playbackState == Player.STATE_BUFFERING,
                            durationMs = ctrl.duration.takeIf { duration -> duration > 0L } ?: it.durationMs,
                        )
                    }
                    if (ctrl.mediaItemCount > 0) {
                        val livePos = ctrl.currentPosition.coerceAtLeast(0L)
                        if (pendingRestorePositionMs == null || livePos > 0L) {
                            _positionMs.value = livePos
                        }
                    }
                    Log.i(TAG, "MediaController connected; state=${ctrl.playbackState}, items=${ctrl.mediaItemCount}")
                    controllerReadyWaiters.toList().also { controllerReadyWaiters.clear() }.forEach { it() }
                }.onFailure { error -> Log.e(TAG, "MediaController connection failed", error) }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun attachPlayerListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                Log.i(TAG, "Media3 isPlaying=$isPlaying state=${player.playbackState} playWhenReady=${player.playWhenReady} item=${player.currentMediaItem?.mediaId}")
                if (!isPlaying) {
                    if (AurenPlaybackService.isTearingDown) {
                        restoreArtistMetadataIfNeeded(player)
                        return
                    }
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val isStoppedOrCleared = player.playbackState == Player.STATE_IDLE || player.mediaItemCount == 0
                    val shouldPreserveCurrentPos = pos == 0L && _positionMs.value > 0L && isStoppedOrCleared
                    if (!shouldPreserveCurrentPos && (pendingRestorePositionMs == null || pos > 0L)) {
                        _positionMs.value = pos
                        persistPlaybackState(overridePositionMs = pos.takeIf { it > 0L })
                    }
                    restoreArtistMetadataIfNeeded(player)
                } else {
                    _state.value.currentTrack?.let { track ->
                        if (recordedPlayKeys.add(track.compositeKey)) {
                            scope.launch { libraryRepo.recordPlay(track) }
                            if (recordedPlayKeys.size > 64) recordedPlayKeys.clear()
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val isBuffering = playbackState == Player.STATE_BUFFERING
                val newDur = if (playbackState == Player.STATE_READY && player.duration > 0L) {
                    player.duration
                } else {
                    _state.value.durationMs
                }
                _state.update { it.copy(isBuffering = isBuffering, durationMs = newDur) }
                Log.i(TAG, "Media3 state=$playbackState playWhenReady=${player.playWhenReady} item=${player.currentMediaItem?.mediaId}")
                if (playbackState == Player.STATE_READY) {
                    val restoreMs = pendingRestorePositionMs
                    val restoreKey = pendingRestoreTrackKey
                    if (restoreMs != null && restoreMs > 0L && (restoreKey == null || player.currentMediaItem?.mediaId == restoreKey)) {
                        val safeRestore = NotificationMetadataFormatter.clampResumePositionMs(
                            restoreMs,
                            player.duration.takeIf { it > 0L } ?: _state.value.durationMs,
                        )
                        if (player.currentPosition < (safeRestore - 1_500L).coerceAtLeast(0L)) {
                            runCatching { player.seekTo(safeRestore) }
                            _positionMs.value = safeRestore
                        } else {
                            pendingRestorePositionMs = null
                            pendingRestoreTrackKey = null
                        }
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    val s = _state.value
                    _state.update { it.copy(isPlaying = false, isBuffering = false) }
                    if (s.repeatMode == RepeatMode.OFF && s.currentTrack != null) {
                        // Never stop silently at queue end: pull fresh similar tracks (or offline songs) and continue.
                        enqueueSimilarTracks(s.currentTrack!!, forceAutoResumeOnEnd = true)
                    } else {
                        persistPlaybackState()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val now = SystemClock.elapsedRealtime()
                val queue = _state.value.queue
                val eventMediaId = mediaItem?.mediaId
                val playerIndex = player.currentMediaItemIndex
                // During IPC transitions, the index can lead or lag the item callback. Match the
                // actual transitioned media ID first so UI metadata follows the audio item.
                val idx = when {
                    eventMediaId.isNullOrEmpty() -> playerIndex.takeIf { it in queue.indices } ?: return
                    playerIndex in queue.indices && queue[playerIndex].track.compositeKey == eventMediaId -> playerIndex
                    else -> queue.indexOfFirst { it.track.compositeKey == eventMediaId }
                        .takeIf { it in queue.indices }
                        ?: return
                }
                val item = queue[idx]
                if (transitionGuard.shouldIgnoreTransition(eventMediaId, reason, now)) return

                val changed = idx != _state.value.currentIndex
                val uri = mediaItem?.localConfiguration?.uri
                val isPlaceholder = uri?.scheme == PLACEHOLDER_SCHEME

                // Never re-resolve or reset UI state on a mere PLAYLIST_CHANGED echo of the current track.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && !changed) return

                if (changed || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    if (isPlaceholder) {
                        // Stop ExoPlayer from preloading/error-looping across unresolved auren:// placeholders.
                        runCatching { player.pause() }
                        if (!transitionGuard.allowAutoResolve(idx, item.track.compositeKey, now)) {
                            _state.update {
                                it.copy(
                                    isPlaying = false,
                                    isBuffering = false,
                                    isResolvingStream = false,
                                    streamNotice = "Skipped rapid auto-advance. Tap Play to load ${item.track.title}.",
                                )
                            }
                            return
                        }
                    }

                    if (changed) {
                        if (AurenPlaybackService.isTearingDown) return
                        lastNotifLyricLine = null
                        val isRestoringSameTrack = pendingRestoreTrackKey != null &&
                            item.track.compositeKey == pendingRestoreTrackKey &&
                            (pendingRestorePositionMs ?: 0L) > 0L
                        if (!isRestoringSameTrack) {
                            pendingRestorePositionMs = null
                            pendingRestoreTrackKey = null
                            _positionMs.value = 0L
                        }
                        _state.update {
                            it.copy(
                                currentIndex = idx,
                                durationMs = item.track.durationMs,
                                streamNotice = null,
                                streamRequiresAttestation = false,
                            )
                        }
                        loadMetadataSideEffects(item.track)
                        if (!isRestoringSameTrack) {
                            persistPlaybackState(overridePositionMs = 0L)
                        }
                    }
                    if (idx >= queue.lastIndex - 1) {
                        enqueueSimilarTracks(item.track, isAtQueueTail = idx >= queue.lastIndex)
                    }
                    if (isPlaceholder) {
                        resolveTrackAtIndex(idx, autoPlay = true)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "Media3 player error code=${error.errorCodeName} state=${player.playbackState} playWhenReady=${player.playWhenReady}", error)
                val now = SystemClock.elapsedRealtime()
                val currentItem = player.currentMediaItem
                val idx = player.currentMediaItemIndex
                val item = _state.value.queue.getOrNull(idx)
                val isPlaceholder = currentItem?.localConfiguration?.uri?.scheme == PLACEHOLDER_SCHEME
                if (isPlaceholder && item != null && (currentItem.mediaId.isEmpty() || currentItem.mediaId == item.track.compositeKey)) {
                    runCatching { player.pause() }
                    if (transitionGuard.allowAutoResolve(idx, item.track.compositeKey, now)) {
                        resolveTrackAtIndex(idx, autoPlay = true)
                    }
                    return
                }
                val track = _state.value.currentTrack
                if (track != null) {
                    transitionGuard.recordFailure(track.compositeKey, now)
                    val used = recoveryAttempts[track.compositeKey] ?: 0
                    if (!isPlaceholder && used < MAX_STREAM_RECOVERIES) {
                        recoveryAttempts[track.compositeKey] = used + 1
                        if (recoveryAttempts.size > 64) recoveryAttempts.keys.firstOrNull()?.let(recoveryAttempts::remove)
                        playbackRepo.invalidateStream(track)
                        runCatching { player.pause() }
                        scope.launch {
                            delay(STREAM_RECOVERY_DELAY_MS)
                            if (_state.value.currentTrack?.compositeKey == track.compositeKey) {
                                resolveTrackAtIndex(
                                    index = idx,
                                    autoPlay = true,
                                    startPositionMs = player.currentPosition.coerceAtLeast(0L),
                                )
                            }
                        }
                        return
                    }
                }
                transitionGuard.clearResolving()
                runCatching { player.pause() }
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isResolvingStream = false,
                        streamNotice = "Couldn’t play ${track?.title ?: "this track"}. Check your connection, then tap retry or skip to the next track.",
                    )
                }
            }
        })
    }

    private fun restoreQueueFromDb() {
        scope.launch {
            val savedItems = queueDao.getQueueItems()
            if (savedItems.isEmpty()) return@launch
            val keys = savedItems.map { it.trackCompositeKey }
            val tracksByKey = trackCacheDao.getByKeys(keys).associateBy { it.compositeKey }
            val queue = savedItems.mapNotNull { entity ->
                val tr = tracksByKey[entity.trackCompositeKey]?.toDomain() ?: return@mapNotNull null
                QueueItem(queueId = entity.queueId, track = tr, position = entity.position)
            }
            if (queue.isEmpty()) return@launch
            val playback = queueDao.getPlaybackState()
            val prefTrackKey = resumePrefs.getString(KEY_RESUME_TRACK, null)
            val prefQueueId = resumePrefs.getString(KEY_RESUME_QUEUE_ID, null)
            val prefIndex = resumePrefs.getInt(KEY_RESUME_INDEX, -1)
            val prefPosMs = resumePrefs.getLong(KEY_RESUME_POS_MS, 0L)
            val prefUpdatedAt = resumePrefs.getLong(KEY_RESUME_UPDATED_AT, 0L)

            val dbUpdatedAt = playback?.updatedAtEpochMs ?: 0L
            val preferPrefs = prefTrackKey != null && prefUpdatedAt >= dbUpdatedAt
            val dbTrackKey = playback?.currentTrackKey
            val preferredTrackKey = if (preferPrefs) prefTrackKey else dbTrackKey ?: prefTrackKey
            val preferredQueueId = if (preferPrefs) prefQueueId ?: playback?.currentQueueId else playback?.currentQueueId ?: prefQueueId

            val idx = preferredQueueId?.let { id ->
                queue.indexOfFirst { it.queueId == id }
            }?.takeIf { it >= 0 }
                ?: prefIndex.takeIf { preferPrefs && it in queue.indices && queue[it].track.compositeKey == prefTrackKey }
                ?: preferredTrackKey?.let { key ->
                    queue.indexOfFirst { it.track.compositeKey == key }
                }?.takeIf { it >= 0 }
                ?: 0

            val activeKey = queue[idx].track.compositeKey
            val dbPosForTrack = if (dbTrackKey == activeKey) playback?.positionMs ?: 0L else 0L
            val prefPosForTrack = if (prefTrackKey == activeKey) prefPosMs else 0L
            val resumePosition = when {
                preferPrefs && prefPosForTrack > 0L -> prefPosForTrack
                dbPosForTrack > 0L -> dbPosForTrack
                else -> prefPosForTrack
            }.let { NotificationMetadataFormatter.clampResumePositionMs(it, queue[idx].track.durationMs) }

            val repeat = playback?.repeatMode?.let { mode ->
                runCatching { RepeatMode.valueOf(mode) }.getOrNull()
            } ?: RepeatMode.OFF
            val shuffle = playback?.isShuffleEnabled ?: false
            originalQueueOrder = queue
            _positionMs.value = resumePosition
            if (resumePosition > 0L) {
                pendingRestorePositionMs = resumePosition
                pendingRestoreTrackKey = activeKey
            }
            _state.update {
                it.copy(
                    queue = queue,
                    currentIndex = idx,
                    durationMs = queue[idx].track.durationMs,
                    repeatMode = repeat,
                    shuffleEnabled = shuffle,
                )
            }
            mediaController?.let { ctrl ->
                applyRepeatAndShuffleToPlayer(ctrl, repeat, shuffle)
            }
            loadMetadataSideEffects(queue[idx].track)
            val ctrl = mediaController
            if (ctrl == null || ctrl.mediaItemCount == 0) {
                // Rebuild a paused player timeline at the last saved position after process death.
                playIndex(idx, autoPlay = false, rebuildTimeline = true, startPositionMs = resumePosition)
            } else if (!ctrl.isPlaying && resumePosition > 0L && ctrl.currentPosition < (resumePosition - 1_500L).coerceAtLeast(0L)) {
                runCatching { ctrl.seekTo(idx, resumePosition) }
            }
        }
    }

    fun playTrack(track: Track, queueContext: List<Track> = emptyList()) {
        val list = if (queueContext.isNotEmpty()) queueContext else listOf(track)
        val items = list.distinctBy { it.compositeKey }.mapIndexed { idx, t ->
            QueueItem(queueId = UUID.randomUUID().toString(), track = t, position = idx)
        }
        val targetIdx = items.indexOfFirst { it.track.compositeKey == track.compositeKey }.coerceAtLeast(0)
        originalQueueOrder = items
        pendingRestorePositionMs = null
        pendingRestoreTrackKey = null
        _positionMs.value = 0L
        lastNotifLyricLine = null
        _state.update {
            it.copy(
                queue = items,
                currentIndex = targetIdx,
                durationMs = items[targetIdx].track.durationMs,
                streamNotice = null,
                streamRequiresAttestation = false,
            )
        }
        persistQueue(items)
        playIndex(targetIdx, autoPlay = true, rebuildTimeline = true)
        if (targetIdx >= items.lastIndex - 2) enqueueSimilarTracks(items[targetIdx].track)
    }

    fun playQueueItemAt(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        transitionGuard.resetAutoBreaker()
        val targetTrack = s.queue[index].track
        transitionGuard.clearFailure(targetTrack.compositeKey)
        val ctrl = mediaController
        if (ctrl != null && loadedQueueIds == s.queue.map { it.queueId } && ctrl.mediaItemCount == s.queue.size) {
            val targetItem = ctrl.getMediaItemAt(index)
            if (targetItem.localConfiguration?.uri?.scheme != PLACEHOLDER_SCHEME) {
                transitionGuard.beginExpectedSync(targetTrack.compositeKey, SystemClock.elapsedRealtime())
                ctrl.seekTo(index, 0L)
                ctrl.prepare()
                ctrl.play()
                return
            }
        }
        playIndex(index, autoPlay = true, rebuildTimeline = false)
    }

    private fun playIndex(
        index: Int,
        autoPlay: Boolean = true,
        rebuildTimeline: Boolean = false,
        startPositionMs: Long = 0L,
    ) {
        val item = _state.value.queue.getOrNull(index) ?: return
        val track = item.track
        val safeStartMs = NotificationMetadataFormatter.clampResumePositionMs(startPositionMs, track.durationMs)
        transitionGuard.resetAutoBreaker()
        transitionGuard.clearFailure(track.compositeKey)
        streamResolveJob?.cancel()
        transitionGuard.clearResolving()
        lastNotifLyricLine = null
        recordedPlayKeys.remove(track.compositeKey)
        _positionMs.value = safeStartMs

        _state.update {
            it.copy(
                currentIndex = index,
                durationMs = track.durationMs,
                isResolvingStream = true,
                streamNotice = null,
                streamRequiresAttestation = false,
            )
        }
        loadMetadataSideEffects(track)
        persistPlaybackState(overridePositionMs = safeStartMs)

        val ctrl = mediaController
        // Local files can load immediately without async resolution delay.
        if (ctrl != null && track.providerId == ProviderId.LOCAL && !track.localUri.isNullOrBlank()) {
            val localUri = Uri.parse(track.localUri)
            syncQueueIntoExoPlayer(
                ctrl = ctrl,
                queue = _state.value.queue,
                startIndex = index,
                resolvedOverride = mapOf(track.compositeKey to ResolvedMediaOverride(localUri, null, emptyMap())),
                forceRebuild = rebuildTimeline,
                autoPlay = autoPlay,
                startPositionMs = safeStartMs,
            )
            _state.update {
                it.copy(isResolvingStream = false, streamNotice = null, streamRequiresAttestation = false)
            }
            return
        }

        resolveTrackAtIndex(
            index = index,
            autoPlay = autoPlay,
            forceRebuild = rebuildTimeline,
            startPositionMs = safeStartMs,
        )
    }

    private fun resolveTrackAtIndex(
        index: Int,
        autoPlay: Boolean,
        forceRebuild: Boolean = false,
        startPositionMs: Long = 0L,
    ) {
        val item = _state.value.queue.getOrNull(index) ?: return
        val track = item.track
        if (transitionGuard.isAlreadyResolving(index, track.compositeKey)) {
            return
        }
        preloadJob?.cancel()
        streamResolveJob?.cancel()
        transitionGuard.markResolving(index, track.compositeKey)
        _state.update {
            it.copy(isResolvingStream = true, streamNotice = null, streamRequiresAttestation = false)
        }

        streamResolveJob = scope.launch {
            try {
                val settings = settingsStore.settings.first()
                EqualizerBridge.syncSnapshot(
                    enabled = settings.equalizerEnabled,
                    preset = settings.equalizerPreset,
                    customBands = settings.equalizerCustomBands,
                )

                val preferHigh = settings.audioQuality != AudioQualityPreference.LOW
                val resolved = playbackRepo.resolveStream(track, preferHigh)

                if (_state.value.currentIndex != index || _state.value.currentTrack?.compositeKey != track.compositeKey) {
                    return@launch
                }

                when (resolved) {
                    is ResolvedStream.Direct -> {
                        val controller = mediaController ?: awaitController()
                        if (controller == null) {
                            if (_state.value.currentIndex == index && _state.value.currentTrack?.compositeKey == track.compositeKey) {
                                _state.update {
                                    it.copy(
                                        isResolvingStream = false,
                                        streamNotice = "Playback service did not become ready. Tap Play to retry.",
                                    )
                                }
                            }
                            return@launch
                        }
                        if (_state.value.currentIndex != index || _state.value.currentTrack?.compositeKey != track.compositeKey) return@launch
                        transitionGuard.clearFailure(track.compositeKey)
                        Log.i(TAG, "Installing resolved stream track=${track.compositeKey}; autoPlay=$autoPlay format=${resolved.mimeType ?: "unknown"}")
                        syncQueueIntoExoPlayer(
                            ctrl = controller,
                            queue = _state.value.queue,
                            startIndex = index,
                            resolvedOverride = mapOf(
                                track.compositeKey to ResolvedMediaOverride(
                                    Uri.parse(resolved.uri), resolved.mimeType, resolved.headers,
                                ),
                            ),
                            forceRebuild = forceRebuild,
                            autoPlay = autoPlay,
                            startPositionMs = startPositionMs,
                        )
                        _state.update {
                            it.copy(
                                isResolvingStream = false,
                                streamNotice = null,
                                streamRequiresAttestation = false,
                            )
                        }
                        recoveryAttempts.remove(track.compositeKey)
                        preloadNextTrack(index, _state.value.queue, preferHigh)
                    }
                    is ResolvedStream.Unavailable -> {
                        transitionGuard.recordFailure(track.compositeKey, SystemClock.elapsedRealtime())
                        mediaController?.pause()
                        _state.update {
                            it.copy(
                                isResolvingStream = false,
                                isPlaying = false,
                                streamNotice = resolved.reason,
                                streamRequiresAttestation = resolved.requiresAttestation,
                            )
                        }
                    }
                }
            } finally {
                transitionGuard.clearResolving(index, track.compositeKey)
            }
        }
    }

    private suspend fun awaitController(): MediaController? {
        mediaController?.let { return it }
        return withTimeoutOrNull(CONTROLLER_CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                mediaController?.let {
                    continuation.resume(it)
                    return@suspendCancellableCoroutine
                }
                val signal: () -> Unit = {
                    mediaController?.let { controller ->
                        if (continuation.isActive) continuation.resume(controller)
                    }
                    Unit
                }
                controllerReadyWaiters += signal
                continuation.invokeOnCancellation { controllerReadyWaiters.remove(signal) }
            }
        }.also { controller ->
            if (controller == null) Log.e(TAG, "Timed out waiting for MediaController connection")
        }
    }

    /** Resolve one following item in the background so Media3 can prepare it before transition. */
    private fun preloadNextTrack(currentIndex: Int, queue: List<QueueItem>, preferHigh: Boolean) {
        val nextIndex = currentIndex + 1
        val nextItem = queue.getOrNull(nextIndex) ?: return
        if (nextItem.track.providerId == ProviderId.LOCAL) return
        preloadJob?.cancel()
        preloadJob = scope.launch {
            val result = runCatching { playbackRepo.resolveStream(nextItem.track, preferHigh) }.getOrNull()
            val direct = result as? ResolvedStream.Direct ?: return@launch
            if (_state.value.queue.getOrNull(nextIndex)?.track?.compositeKey != nextItem.track.compositeKey) return@launch
            val controller = mediaController ?: return@launch
            if (nextIndex !in 0 until controller.mediaItemCount) return@launch
            val nextUri = controller.getMediaItemAt(nextIndex).localConfiguration?.uri
            if (nextUri?.scheme != PLACEHOLDER_SCHEME) return@launch
            controller.replaceMediaItem(
                nextIndex,
                buildMediaItem(nextItem.track, Uri.parse(direct.uri), direct.mimeType),
            )
        }
    }

    private fun syncQueueIntoExoPlayer(
        ctrl: MediaController,
        queue: List<QueueItem>,
        startIndex: Int,
        resolvedOverride: Map<String, ResolvedMediaOverride> = emptyMap(),
        forceRebuild: Boolean = false,
        autoPlay: Boolean = true,
        startPositionMs: Long = 0L,
    ) {
        val queueIds = queue.map { it.queueId }
        val timelineMatches = !forceRebuild && loadedQueueIds == queueIds && ctrl.mediaItemCount == queue.size
        val targetTrack = queue.getOrNull(startIndex)?.track
        val targetDuration = targetTrack?.durationMs ?: 0L
        val safeStartMs = NotificationMetadataFormatter.clampResumePositionMs(startPositionMs, targetDuration)

        // Time-bounded IPC guard keyed to the expected track mediaId (survives async MediaController delivery).
        if (targetTrack != null) {
            transitionGuard.beginExpectedSync(targetTrack.compositeKey, SystemClock.elapsedRealtime())
        }
        if (timelineMatches && startIndex in 0 until ctrl.mediaItemCount && targetTrack != null) {
            val override = resolvedOverride[targetTrack.compositeKey]
            if (override != null) {
                val updated = buildMediaItem(targetTrack, override.uri, override.mimeType, httpHeaders = override.headers)
                ctrl.replaceMediaItem(startIndex, updated)
            }
            val needsSeek = ctrl.currentMediaItemIndex != startIndex ||
                override != null ||
                (safeStartMs > 0L && kotlin.math.abs(ctrl.currentPosition - safeStartMs) > 1_500L)
            if (needsSeek) {
                ctrl.seekTo(startIndex, safeStartMs)
            }
            ctrl.prepare()
            if (autoPlay) {
                ctrl.play()
                Log.i(TAG, "Requested playback after prepare; playWhenReady=${ctrl.playWhenReady}, state=${ctrl.playbackState}")
            }
        } else {
            val mediaItems = queue.map { q ->
                val tr = q.track
                val override = resolvedOverride[tr.compositeKey]
                when {
                    override != null -> buildMediaItem(tr, override.uri, override.mimeType, httpHeaders = override.headers)
                    tr.providerId == ProviderId.LOCAL && !tr.localUri.isNullOrBlank() ->
                        buildMediaItem(tr, Uri.parse(tr.localUri), null)
                    else -> buildMediaItem(
                        tr,
                        Uri.parse("$PLACEHOLDER_SCHEME://resolve/${Uri.encode(tr.compositeKey)}"),
                        null,
                    )
                }
            }
            loadedQueueIds = queueIds
            applyRepeatAndShuffleToPlayer(ctrl, _state.value.repeatMode, _state.value.shuffleEnabled)
            ctrl.setMediaItems(mediaItems, startIndex.coerceIn(0, mediaItems.lastIndex), safeStartMs)
            ctrl.prepare()
            if (autoPlay) {
                ctrl.play()
                Log.i(TAG, "Requested playback after prepare; playWhenReady=${ctrl.playWhenReady}, state=${ctrl.playbackState}")
            }
        }
    }

    private fun buildMediaItem(
        track: Track,
        uri: Uri,
        mimeType: String?,
        artistOverride: String? = null,
        httpHeaders: Map<String, String> = emptyMap(),
    ): MediaItem {
        val displayArtist = artistOverride?.takeIf { it.isNotBlank() } ?: track.artist
        val normalizedArt = com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(track.artworkUrl, sizePx = 544)
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(displayArtist)
            .setSubtitle(track.artist)
            .setAlbumTitle(track.album)
        if (!normalizedArt.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(normalizedArt))
        } else {
            metadataBuilder.setArtworkData(
                AurenDefaultCoverBitmap.getPngBytes(),
                MediaMetadata.PICTURE_TYPE_FRONT_COVER,
            )
        }
        val metadata = metadataBuilder.build()
        val headerKey = httpHeaders.entries
            .sortedBy { it.key.lowercase() }
            .joinToString("\n") { "${it.key}:${it.value}" }
            .takeIf { it.isNotEmpty() }
            ?.let {
                "auren-http-headers:" + android.util.Base64.encodeToString(
                    it.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP,
                )
            }
        return MediaItem.Builder()
            .setMediaId(track.compositeKey)
            .setUri(uri)
            .setMimeType(mimeType)
            .setMediaMetadata(metadata)
            .apply { headerKey?.let(::setCustomCacheKey) }
            .build()
    }

    private data class ResolvedMediaOverride(
        val uri: Uri,
        val mimeType: String?,
        val headers: Map<String, String>,
    )

    fun retryCurrentTrack() {
        val idx = _state.value.currentIndex
        if (idx >= 0) playIndex(idx, autoPlay = true, rebuildTimeline = false)
    }

    fun togglePlayPause() {
        val ctrl = mediaController
        val s = _state.value
        val track = s.currentTrack ?: return
        if (s.isResolvingStream) return
        if (ctrl == null) return

        val curUri = ctrl.currentMediaItem?.localConfiguration?.uri
        val isReadyItem = ctrl.mediaItemCount > 0 && curUri?.scheme != PLACEHOLDER_SCHEME && s.streamNotice == null

        when {
            ctrl.isPlaying -> ctrl.pause()
            isReadyItem -> {
                if (ctrl.playbackState == Player.STATE_ENDED) ctrl.seekTo(0L)
                if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
                val restoreMs = pendingRestorePositionMs
                val restoreKey = pendingRestoreTrackKey
                if (restoreMs != null && restoreMs > 0L && (restoreKey == null || restoreKey == track.compositeKey)) {
                    val safeRestore = NotificationMetadataFormatter.clampResumePositionMs(
                        restoreMs,
                        ctrl.duration.takeIf { it > 0L } ?: s.durationMs,
                    )
                    if (ctrl.currentPosition < (safeRestore - 1_500L).coerceAtLeast(0L)) {
                        runCatching { ctrl.seekTo(safeRestore) }
                        _positionMs.value = safeRestore
                    }
                }
                ctrl.play()
            }
            else -> playIndex(
                index = s.currentIndex.coerceAtLeast(0),
                autoPlay = true,
                rebuildTimeline = loadedQueueIds.isEmpty(),
                startPositionMs = pendingRestorePositionMs?.takeIf { it > 0L } ?: _positionMs.value,
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = mediaController
        val maxDur = ctrl?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
        val clamped = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        pendingRestorePositionMs = null
        pendingRestoreTrackKey = null
        ctrl?.seekTo(clamped)
        _positionMs.value = clamped
        persistPlaybackState(overridePositionMs = clamped)
        if (ctrl?.isPlaying == true) {
            pushNotificationLyricForPosition(clamped, forceUpdate = true)
        }
    }

    fun next() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val nextIndex = when {
            s.currentIndex < s.queue.lastIndex -> s.currentIndex + 1
            s.repeatMode == RepeatMode.ALL -> 0
            else -> {
                s.currentTrack?.let {
                    enqueueSimilarTracks(it, forceAutoResumeOnEnd = true, isAtQueueTail = true)
                }
                return
            }
        }
        val ctrl = mediaController
        if (ctrl != null && loadedQueueIds == s.queue.map { it.queueId } && nextIndex in 0 until ctrl.mediaItemCount) {
            val targetItem = ctrl.getMediaItemAt(nextIndex)
            if (targetItem.localConfiguration?.uri?.scheme != PLACEHOLDER_SCHEME) {
                transitionGuard.resetAutoBreaker()
                transitionGuard.beginExpectedSync(s.queue[nextIndex].track.compositeKey, SystemClock.elapsedRealtime())
                ctrl.seekTo(nextIndex, 0L)
                ctrl.prepare()
                ctrl.play()
                return
            }
        }
        playIndex(nextIndex, autoPlay = true)
    }

    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (_positionMs.value > 3000L) {
            seekTo(0L)
            return
        }
        val prevIndex = if (s.currentIndex > 0) s.currentIndex - 1
        else if (s.repeatMode == RepeatMode.ALL) s.queue.lastIndex
        else 0
        val ctrl = mediaController
        if (ctrl != null && loadedQueueIds == s.queue.map { it.queueId } && prevIndex in 0 until ctrl.mediaItemCount) {
            val targetItem = ctrl.getMediaItemAt(prevIndex)
            if (targetItem.localConfiguration?.uri?.scheme != PLACEHOLDER_SCHEME) {
                transitionGuard.resetAutoBreaker()
                transitionGuard.beginExpectedSync(s.queue[prevIndex].track.compositeKey, SystemClock.elapsedRealtime())
                ctrl.seekTo(prevIndex, 0L)
                ctrl.prepare()
                ctrl.play()
                return
            }
        }
        playIndex(prevIndex, autoPlay = true)
    }

    fun toggleShuffle() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val enable = !s.shuffleEnabled
        val current = s.currentQueueItem
        val updated = if (enable) {
            val rest = s.queue.filterNot { it.queueId == current?.queueId }.shuffled()
            (listOfNotNull(current) + rest).mapIndexed { i, q -> q.copy(position = i) }
        } else {
            val base = if (originalQueueOrder.isNotEmpty()) originalQueueOrder else s.queue
            base.filter { o -> s.queue.any { it.queueId == o.queueId } }
                .mapIndexed { i, q -> q.copy(position = i) }
        }
        val newIdx = current?.let { c -> updated.indexOfFirst { it.queueId == c.queueId } }?.coerceAtLeast(0) ?: 0
        _state.update {
            it.copy(queue = updated, currentIndex = newIdx, shuffleEnabled = enable)
        }
        val ctrl = mediaController
        if (ctrl != null && ctrl.mediaItemCount == s.queue.size) {
            val curPos = ctrl.currentPosition.coerceAtLeast(0L)
            val wasPlaying = ctrl.isPlaying
            val currentItem = ctrl.currentMediaItem
            val override = if (current != null && currentItem?.localConfiguration?.uri?.scheme != PLACEHOLDER_SCHEME) {
                currentItem?.localConfiguration?.uri?.let { uri ->
                    mapOf(
                        current.track.compositeKey to ResolvedMediaOverride(
                            uri,
                            currentItem.localConfiguration?.mimeType,
                            emptyMap(),
                        ),
                    )
                } ?: emptyMap()
            } else emptyMap()
            syncQueueIntoExoPlayer(ctrl, updated, newIdx, override, forceRebuild = true, autoPlay = wasPlaying)
            if (curPos > 0L) ctrl.seekTo(newIdx, curPos)
        }
        persistQueue(updated)
        persistPlaybackState()
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.update { it.copy(repeatMode = next) }
        mediaController?.let { applyRepeatAndShuffleToPlayer(it, next, _state.value.shuffleEnabled) }
        persistPlaybackState()
    }

    private fun applyRepeatAndShuffleToPlayer(ctrl: Player, repeatMode: RepeatMode, shuffle: Boolean) {
        ctrl.repeatMode = when (repeatMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        // Queue order is already shuffled explicitly so UI order matches ExoPlayer order.
        ctrl.shuffleModeEnabled = false
    }

    fun addToQueue(track: Track) {
        val current = _state.value.queue
        val resumeAfterAppend = mediaController?.playbackState == Player.STATE_ENDED
        val newItem = QueueItem(UUID.randomUUID().toString(), track, current.size)
        val updated = current + newItem
        originalQueueOrder = originalQueueOrder + newItem
        val idx = if (_state.value.currentIndex < 0) 0 else _state.value.currentIndex
        _state.update { it.copy(queue = updated, currentIndex = idx) }
        mediaController?.let { ctrl ->
            if (loadedQueueIds.isNotEmpty() && loadedQueueIds.size == current.size) {
                val uri = if (track.providerId == ProviderId.LOCAL && !track.localUri.isNullOrBlank()) {
                    Uri.parse(track.localUri)
                } else {
                    Uri.parse("$PLACEHOLDER_SCHEME://resolve/${Uri.encode(track.compositeKey)}")
                }
                ctrl.addMediaItem(buildMediaItem(track, uri, null))
                loadedQueueIds = updated.map { it.queueId }
            }
        }
        persistQueue(updated)
        if (current.isEmpty()) {
            loadMetadataSideEffects(track)
        } else if (resumeAfterAppend) {
            playQueueItemAt(updated.lastIndex)
        }
    }

    fun playNext(track: Track) {
        val s = _state.value
        if (s.queue.isEmpty()) {
            playTrack(track)
            return
        }
        val insertAt = (s.currentIndex + 1).coerceIn(0, s.queue.size)
        val newItem = QueueItem(UUID.randomUUID().toString(), track, insertAt)
        val mutable = s.queue.toMutableList()
        mutable.add(insertAt, newItem)
        val reindexed = mutable.mapIndexed { i, q -> q.copy(position = i) }
        _state.update { it.copy(queue = reindexed) }
        mediaController?.let { ctrl ->
            if (loadedQueueIds.size == s.queue.size) {
                val uri = if (track.providerId == ProviderId.LOCAL && !track.localUri.isNullOrBlank()) {
                    Uri.parse(track.localUri)
                } else {
                    Uri.parse("$PLACEHOLDER_SCHEME://resolve/${Uri.encode(track.compositeKey)}")
                }
                ctrl.addMediaItem(insertAt, buildMediaItem(track, uri, null))
                loadedQueueIds = reindexed.map { it.queueId }
            }
        }
        persistQueue(reindexed)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val s = _state.value
        if (fromIndex !in s.queue.indices || toIndex !in s.queue.indices || fromIndex == toIndex) return
        val currentId = s.currentQueueItem?.queueId
        val mutable = s.queue.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        val reindexed = mutable.mapIndexed { i, q -> q.copy(position = i) }
        val newCurrentIdx = currentId?.let { id -> reindexed.indexOfFirst { it.queueId == id } } ?: s.currentIndex
        _state.update { it.copy(queue = reindexed, currentIndex = newCurrentIdx) }
        mediaController?.let { ctrl ->
            if (loadedQueueIds.size == s.queue.size) {
                ctrl.moveMediaItem(fromIndex, toIndex)
                loadedQueueIds = reindexed.map { it.queueId }
            }
        }
        persistQueue(reindexed)
    }

    fun removeQueueItem(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        val mutable = s.queue.toMutableList()
        mutable.removeAt(index)
        val reindexed = mutable.mapIndexed { i, q -> q.copy(position = i) }
        val newIdx = when {
            reindexed.isEmpty() -> -1
            index < s.currentIndex -> s.currentIndex - 1
            index == s.currentIndex -> s.currentIndex.coerceAtMost(reindexed.lastIndex)
            else -> s.currentIndex
        }
        _state.update {
            it.copy(
                queue = reindexed,
                currentIndex = newIdx,
                isPlaying = if (reindexed.isEmpty()) false else it.isPlaying,
            )
        }
        mediaController?.let { ctrl ->
            if (reindexed.isEmpty()) {
                ctrl.stop()
                ctrl.clearMediaItems()
                loadedQueueIds = emptyList()
            } else if (loadedQueueIds.size == s.queue.size) {
                ctrl.removeMediaItem(index)
                loadedQueueIds = reindexed.map { it.queueId }
            }
        }
        persistQueue(reindexed)
    }

    fun clearQueue() {
        streamResolveJob?.cancel()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        loadedQueueIds = emptyList()
        originalQueueOrder = emptyList()
        lastNotifLyricLine = null
        _positionMs.value = 0L
        _state.update {
            PlayerUiState(repeatMode = it.repeatMode, shuffleEnabled = it.shuffleEnabled)
        }
        scope.launch {
            queueDao.clearQueue()
            queueDao.savePlaybackState(
                PlaybackStateEntity(1, null, null, 0L, _state.value.repeatMode.name, false, System.currentTimeMillis())
            )
        }
    }

    fun refreshLyrics(force: Boolean = false) {
        val track = _state.value.currentTrack ?: return
        loadLyricsFor(track, force)
    }

    private fun loadMetadataSideEffects(track: Track) {
        loadLyricsFor(track, forceRefresh = false)
        scope.launch {
            val palette = paletteExtractor.extractFor(track.artworkUrl)
            if (_state.value.currentTrack?.compositeKey == track.compositeKey) {
                _state.update { it.copy(paletteColors = palette) }
                if (!track.artworkUrl.isNullOrBlank()) {
                    settingsStore.saveLastArtworkPalette(
                        dominantArgb = palette.dominantArgb,
                        vibrantArgb = palette.vibrantArgb,
                        mutedArgb = palette.mutedArgb,
                    )
                }
            }
        }
    }

    private fun loadLyricsFor(track: Track, forceRefresh: Boolean) {
        lyricsJob?.cancel()
        _state.update { it.copy(lyrics = null, isLoadingLyrics = true, lyricsError = null) }
        lyricsJob = scope.launch {
            val primary = settingsStore.settings.first().lyricsPrimarySource
            val doc = lyricsEngine.getLyrics(track, primarySource = primary, forceRefresh = forceRefresh)
            if (_state.value.currentTrack?.compositeKey == track.compositeKey) {
                _state.update {
                    it.copy(
                        lyrics = doc,
                        isLoadingLyrics = false,
                        lyricsError = if (doc == null) "No lyrics found on LRCLIB or Kugou for this track." else null,
                    )
                }
            }
        }
    }

    private fun pushNotificationLyricForPosition(positionMs: Long, forceUpdate: Boolean = false) {
        val ctrl = mediaController ?: return
        if (!ctrl.isPlaying || ctrl.mediaItemCount == 0) return
        if (_state.value.isResolvingStream) return
        val now = SystemClock.elapsedRealtime()
        if (transitionGuard.isInSuppressionWindow(now)) return
        val idx = ctrl.currentMediaItemIndex
        val currentItem = ctrl.currentMediaItem ?: return
        val curConfig = currentItem.localConfiguration ?: return
        if (curConfig.uri.scheme == PLACEHOLDER_SCHEME) return
        val track = _state.value.currentTrack ?: return
        if (currentItem.mediaId.isNotEmpty() && currentItem.mediaId != track.compositeKey) return
        val doc = _state.value.lyrics ?: return
        if (!doc.isSynced || doc.lines.isEmpty()) return

        val activeIdx = LyricsParser.findActiveLineIndex(doc.lines, positionMs)
        val lineText = doc.lines.getOrNull(activeIdx)?.text?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (!forceUpdate && (lineText == lastNotifLyricLine || now - lastNotifUpdateElapsedMs < LYRIC_NOTIF_THROTTLE_MS)) {
            return
        }
        lastNotifLyricLine = lineText
        lastNotifUpdateElapsedMs = now

        val artistLine = NotificationMetadataFormatter.computeArtistLine(track.artist, lineText)
        val updatedMeta = currentItem.mediaMetadata.buildUpon()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(artistLine)
            .setSubtitle(track.artist)
            .build()
        val updatedItem = currentItem.buildUpon()
            .setMediaMetadata(updatedMeta)
            .build()
        runCatching {
            // Identical localConfiguration updates metadata in-place in ExoPlayer without interrupting audio.
            ctrl.replaceMediaItem(idx, updatedItem)
        }
    }

    private fun restoreArtistMetadataIfNeeded(player: Player) {
        if (lastNotifLyricLine == null) return
        lastNotifLyricLine = null
        val idx = player.currentMediaItemIndex
        val currentItem = player.currentMediaItem ?: return
        if (currentItem.localConfiguration?.uri?.scheme == PLACEHOLDER_SCHEME) return
        val track = _state.value.currentTrack ?: return
        val updatedMeta = currentItem.mediaMetadata.buildUpon()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(track.artist)
            .setSubtitle(track.artist)
            .build()
        val updatedItem = currentItem.buildUpon()
            .setMediaMetadata(updatedMeta)
            .build()
        runCatching {
            player.replaceMediaItem(idx, updatedItem)
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var lastPersistAt = SystemClock.elapsedRealtime()
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null && ctrl.isPlaying) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val restoreMs = pendingRestorePositionMs
                    val restoreKey = pendingRestoreTrackKey
                    val currentKey = _state.value.currentTrack?.compositeKey
                    if (restoreMs != null && restoreMs > 0L && (restoreKey == null || restoreKey == currentKey)) {
                        if (pos < (restoreMs - 1_500L).coerceAtLeast(0L)) {
                            // Keep seeking until ExoPlayer honors the restored offset; never clobber UI/DB with 0ms.
                            if (ctrl.playbackState == Player.STATE_READY) {
                                runCatching { ctrl.seekTo(restoreMs) }
                            }
                            _positionMs.value = restoreMs
                            delay(250L)
                            continue
                        } else {
                            pendingRestorePositionMs = null
                            pendingRestoreTrackKey = null
                        }
                    }
                    _positionMs.value = pos
                    val dur = ctrl.duration
                    if (dur > 0L && dur != _state.value.durationMs) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                    pushNotificationLyricForPosition(pos)
                    val now = SystemClock.elapsedRealtime()
                    if (pos > 0L && now - lastPersistAt >= 1_000L) {
                        lastPersistAt = now
                        persistPlaybackState(overridePositionMs = pos)
                    }
                    delay(250L)
                } else {
                    delay(500L)
                }
            }
        }
    }

    private fun enqueueSimilarTracks(
        seed: Track,
        forceAutoResumeOnEnd: Boolean = false,
        isAtQueueTail: Boolean = false,
    ) {
        if (similarLoadJob?.isActive == true) return
        val shouldBypassSeedLock = forceAutoResumeOnEnd || isAtQueueTail
        if (!shouldBypassSeedLock && seed.compositeKey in similarLoadedFor) return

        similarLoadJob = scope.launch {
            val targetBatch = 10
            val existingKeys = _state.value.queue.map { it.track.compositeKey }.toHashSet()
            val candidates = mutableListOf<Track>()
            val candidateKeys = HashSet<String>()

            fun addUnique(tracks: List<Track>) {
                for (t in tracks) {
                    if (t.compositeKey !in existingKeys && candidateKeys.add(t.compositeKey)) {
                        candidates.add(t)
                    }
                }
            }

            if (isOnlineCheck() && seed.providerId != ProviderId.LOCAL) {
                val seedPool = buildList {
                    add(seed)
                    addAll(_state.value.queue.takeLast(4).reversed().map { it.track }.filter { it.providerId != ProviderId.LOCAL })
                }.distinctBy { it.compositeKey }.take(4)

                for (s in seedPool) {
                    val related = runCatching {
                        metadataRepo.getRelatedTracks(s).getOrDefault(emptyList())
                    }.getOrDefault(emptyList())
                    addUnique(related)
                    if (candidates.size >= targetBatch) break
                }

                // Second-hop discovery if initial seeds yielded fewer than 10 fresh tracks.
                if (candidates.size < targetBatch) {
                    val secondHopSeeds = candidates.take(2)
                    for (s in secondHopSeeds) {
                        val related = runCatching {
                            metadataRepo.getRelatedTracks(s).getOrDefault(emptyList())
                        }.getOrDefault(emptyList())
                        addUnique(related)
                        if (candidates.size >= targetBatch) break
                    }
                }
            }

            // Fill any remaining slots from downloaded & local songs when offline or sparse.
            if (candidates.size < targetBatch && offlinePoolProvider != null) {
                val offlinePool = runCatching { offlinePoolProvider.invoke() }.getOrDefault(emptyList())
                    .distinctBy { it.compositeKey }
                val unplayed = offlinePool.filter { it.compositeKey !in existingKeys }
                val sameArtist = unplayed.filter { it.artist.equals(seed.artist, ignoreCase = true) }
                val others = unplayed.filterNot { it.artist.equals(seed.artist, ignoreCase = true) }.shuffled()
                addUnique(sameArtist + others)

                // Ultimate safety net: if every single saved track is already in the queue, cycle shuffled tracks so playback never stops.
                if (candidates.isEmpty() && offlinePool.isNotEmpty()) {
                    candidates.addAll(
                        offlinePool
                            .filterNot { it.compositeKey == seed.compositeKey }
                            .ifEmpty { offlinePool }
                            .shuffled()
                            .take(targetBatch)
                    )
                }
            }

            val toAppend = candidates.take(targetBatch)
            if (toAppend.isNotEmpty()) {
                similarLoadedFor += seed.compositeKey
                appendTracksToQueue(
                    tracks = toAppend,
                    autoResumeIfEnded = forceAutoResumeOnEnd || mediaController?.playbackState == Player.STATE_ENDED,
                )
            } else if (forceAutoResumeOnEnd) {
                persistPlaybackState()
            }
        }
    }

    private fun appendTracksToQueue(tracks: List<Track>, autoResumeIfEnded: Boolean) {
        if (tracks.isEmpty()) return
        val current = _state.value.queue
        val firstNewIndex = current.size
        val newItems = tracks.mapIndexed { offset, tr ->
            QueueItem(UUID.randomUUID().toString(), tr, current.size + offset)
        }
        val updated = current + newItems
        originalQueueOrder = originalQueueOrder + newItems
        val idx = if (_state.value.currentIndex < 0) 0 else _state.value.currentIndex
        _state.update { it.copy(queue = updated, currentIndex = idx) }
        mediaController?.let { ctrl ->
            val mediaItems = newItems.map { item ->
                val track = item.track
                val uri = if (track.providerId == ProviderId.LOCAL && !track.localUri.isNullOrBlank()) {
                    Uri.parse(track.localUri)
                } else {
                    Uri.parse("$PLACEHOLDER_SCHEME://resolve/${Uri.encode(track.compositeKey)}")
                }
                buildMediaItem(track, uri, null)
            }
            if (ctrl.mediaItemCount == current.size) {
                ctrl.addMediaItems(mediaItems)
                loadedQueueIds = updated.map { it.queueId }
            } else if (ctrl.mediaItemCount > 0 && ctrl.mediaItemCount < updated.size) {
                val missing = updated.drop(ctrl.mediaItemCount).map { item ->
                    val track = item.track
                    val uri = if (track.providerId == ProviderId.LOCAL && !track.localUri.isNullOrBlank()) {
                        Uri.parse(track.localUri)
                    } else {
                        Uri.parse("$PLACEHOLDER_SCHEME://resolve/${Uri.encode(track.compositeKey)}")
                    }
                    buildMediaItem(track, uri, null)
                }
                if (missing.isNotEmpty()) {
                    ctrl.addMediaItems(missing)
                }
                loadedQueueIds = updated.map { it.queueId }
            }
        }
        persistQueue(updated)
        if (autoResumeIfEnded && firstNewIndex in updated.indices) {
            playQueueItemAt(firstNewIndex)
        }
    }

    private fun persistQueue(items: List<QueueItem>) {
        scope.launch {
            if (items.isNotEmpty()) {
                trackCacheDao.upsertAll(items.map { it.track.toCacheEntity() })
            }
            queueDao.replaceQueue(
                items.mapIndexed { idx, q ->
                    QueueItemEntity(
                        queueId = q.queueId,
                        trackCompositeKey = q.track.compositeKey,
                        position = idx,
                    )
                }
            )
            persistPlaybackState()
        }
    }

    private fun persistPlaybackState(overridePositionMs: Long? = null) {
        if (AurenPlaybackService.isTearingDown) return
        val s = _state.value
        val ctrl = mediaController
        val livePos = ctrl?.let {
            if (it.playbackState != Player.STATE_IDLE &&
                it.mediaItemCount > 0 &&
                it.currentMediaItem?.localConfiguration?.uri?.scheme != PLACEHOLDER_SCHEME
            ) {
                it.currentPosition.coerceAtLeast(0L)
            } else null
        }
        // Guard against clobbering a pending restored timestamp with 0L while ExoPlayer prepares.
        val pos = overridePositionMs
            ?: pendingRestorePositionMs?.takeIf { it > 0L && (livePos == null || livePos == 0L) }
            ?: livePos
            ?: _positionMs.value
        if (pos == 0L && pendingRestorePositionMs != null && pendingRestorePositionMs!! > 0L) {
            return
        }
        val nowMs = System.currentTimeMillis()
        val trackKey = s.currentTrack?.compositeKey
        val queueId = s.currentQueueItem?.queueId
        val queueIndex = s.currentIndex
        if (trackKey != null) {
            saveResumeSnapshot(trackKey, queueId, queueIndex, pos, nowMs, sync = false)
        }
        scope.launch {
            if (AurenPlaybackService.isTearingDown) return@launch
            queueDao.savePlaybackState(
                PlaybackStateEntity(
                    id = 1,
                    currentQueueId = queueId,
                    currentTrackKey = trackKey,
                    positionMs = pos,
                    repeatMode = s.repeatMode.name,
                    isShuffleEnabled = s.shuffleEnabled,
                    updatedAtEpochMs = nowMs,
                )
            )
        }
    }

    fun flushPlaybackPosition() {
        if (AurenPlaybackService.isTearingDown) return
        val s = _state.value
        val ctrl = mediaController
        val livePos = ctrl?.let {
            if (it.playbackState != Player.STATE_IDLE &&
                it.mediaItemCount > 0 &&
                it.currentMediaItem?.localConfiguration?.uri?.scheme != PLACEHOLDER_SCHEME
            ) {
                it.currentPosition.coerceAtLeast(0L)
            } else null
        }
        val pending = pendingRestorePositionMs?.takeIf { it > 0L }
        val pos = when {
            pending != null && (livePos == null || livePos == 0L) -> pending
            livePos != null -> livePos
            else -> _positionMs.value
        }
        if (pos == 0L && _positionMs.value > 0L && (ctrl == null || ctrl.playbackState == Player.STATE_IDLE || ctrl.mediaItemCount == 0)) {
            return
        }
        val nowMs = System.currentTimeMillis()
        val trackKey = s.currentTrack?.compositeKey
        val queueId = s.currentQueueItem?.queueId
        val queueIndex = s.currentIndex
        if (trackKey != null) {
            saveResumeSnapshot(trackKey, queueId, queueIndex, pos, nowMs, sync = true)
        }
        persistPlaybackState(overridePositionMs = pos)
    }

    private fun saveResumeSnapshot(
        trackKey: String,
        queueId: String?,
        queueIndex: Int,
        positionMs: Long,
        updatedAtMs: Long,
        sync: Boolean,
    ) {
        val editor = resumePrefs.edit()
            .putString(KEY_RESUME_TRACK, trackKey)
            .putString(KEY_RESUME_QUEUE_ID, queueId)
            .putInt(KEY_RESUME_INDEX, queueIndex)
            .putLong(KEY_RESUME_POS_MS, positionMs.coerceAtLeast(0L))
            .putLong(KEY_RESUME_UPDATED_AT, updatedAtMs)
        if (sync) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    fun release() {
        positionTickerJob?.cancel()
        streamResolveJob?.cancel()
        lyricsJob?.cancel()
        flushPlaybackPosition()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    companion object {
        private const val TAG = "AurenPlayback"
        private const val CONTROLLER_CONNECT_TIMEOUT_MS = 15_000L
        private const val PLACEHOLDER_SCHEME = "auren"
        private const val MAX_STREAM_RECOVERIES = 1
        private const val STREAM_RECOVERY_DELAY_MS = 650L
        private const val LYRIC_NOTIF_THROTTLE_MS = 1200L
        internal const val RESUME_PREFS_NAME = "auren_resume_snapshot"
        internal const val KEY_RESUME_TRACK = "resume_track_key"
        internal const val KEY_RESUME_QUEUE_ID = "resume_queue_id"
        internal const val KEY_RESUME_INDEX = "resume_queue_index"
        internal const val KEY_RESUME_POS_MS = "resume_pos_ms"
        internal const val KEY_RESUME_UPDATED_AT = "resume_updated_at"
    }
}
