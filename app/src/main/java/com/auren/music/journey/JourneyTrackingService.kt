package com.auren.music.journey

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.auren.music.AurenApplication
import com.auren.music.MainActivity
import com.auren.music.R
import com.auren.music.domain.model.DestinationPlace
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyLocationSample
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.JourneyStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActiveJourneySnapshot(
    val journeyId: Long? = null,
    val destination: DestinationPlace? = null,
    val route: JourneyRoute? = null,
    val status: JourneyStatus = JourneyStatus.PLANNING,
    val currentLocation: JourneyLocationSample? = null,
    val traveledPoints: List<JourneyLocationSample> = emptyList(),
    val distanceTraveledMeters: Double = 0.0,
    val remainingDistanceMeters: Double = 0.0,
    val etaSeconds: Double = 0.0,
    val nextStepInstruction: String? = null,
    val tracksPlayedCount: Int = 0,
    val startedAtEpochMs: Long = 0L,
    val arrivalPromptVisible: Boolean = false,
    val gpsWarning: String? = null,
    val recordMemories: Boolean = true,
) {
    val isActiveOrPaused: Boolean
        get() = journeyId != null && (status == JourneyStatus.ACTIVE || status == JourneyStatus.PAUSED)
}

/**
 * Shared in-process state bus keeping [JourneyTrackingService] and Compose UI strictly synced
 * without coupling location tracking to [com.auren.music.playback.AurenPlaybackService].
 */
object JourneyTrackingBus {
    private val _state = MutableStateFlow(ActiveJourneySnapshot())
    val state: StateFlow<ActiveJourneySnapshot> = _state.asStateFlow()

    fun update(transform: (ActiveJourneySnapshot) -> ActiveJourneySnapshot) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = ActiveJourneySnapshot()
    }
}

/**
 * Independent foreground location service for Auren Journey.
 * Ending or pausing this service NEVER stops or interrupts music playback.
 */
class JourneyTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var locationJob: Job? = null
    private var playbackObserverJob: Job? = null
    private var arrivalDetector: ArrivalDetector? = null
    private var lastRecordedLocation: JourneyLocationSample? = null
    private var lastLoggedTrackKey: String? = null
    private var lastLoggedTrackTimeMs: Long = 0L
    private var trackSequenceIndex: Int = 0

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> beginTracking()
            ACTION_PAUSE -> pauseTracking()
            ACTION_RESUME -> resumeTracking()
            ACTION_END -> endTracking(JourneyStatus.CANCELLED)
            ACTION_FINISH_ARRIVED -> endTracking(JourneyStatus.COMPLETED)
            ACTION_KEEP_TRACKING -> {
                arrivalDetector?.dismissAndKeepTracking()
                JourneyTrackingBus.update { it.copy(arrivalPromptVisible = false) }
                refreshNotification()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginTracking() {
        val snap = JourneyTrackingBus.state.value
        val journeyId = snap.journeyId ?: run {
            stopSelf()
            return
        }
        val dest = snap.destination ?: run {
            stopSelf()
            return
        }
        startForeground(NOTIFICATION_ID, buildNotification(snap))
        arrivalDetector = ArrivalDetector(dest.lat, dest.lon)
        lastRecordedLocation = snap.currentLocation
        lastLoggedTrackKey = null
        lastLoggedTrackTimeMs = 0L
        trackSequenceIndex = 0

        JourneyTrackingBus.update {
            it.copy(
                status = JourneyStatus.ACTIVE,
                arrivalPromptVisible = false,
                gpsWarning = null,
            )
        }
        startLocationCollection(journeyId)
        startPlaybackMemoryObserver(journeyId)
    }

    private fun pauseTracking() {
        val snap = JourneyTrackingBus.state.value
        val journeyId = snap.journeyId ?: return
        locationJob?.cancel()
        locationJob = null
        JourneyTrackingBus.update { it.copy(status = JourneyStatus.PAUSED) }
        val app = application as AurenApplication
        serviceScope.launch(Dispatchers.IO) {
            app.container.journeyStoreRepository.updateStatus(
                journeyId = journeyId,
                status = JourneyStatus.PAUSED,
                actualDistanceMeters = snap.distanceTraveledMeters,
                endedAt = null,
            )
        }
        refreshNotification()
    }

    private fun resumeTracking() {
        val snap = JourneyTrackingBus.state.value
        val journeyId = snap.journeyId ?: return
        JourneyTrackingBus.update { it.copy(status = JourneyStatus.ACTIVE, gpsWarning = null) }
        val app = application as AurenApplication
        serviceScope.launch(Dispatchers.IO) {
            app.container.journeyStoreRepository.updateStatus(
                journeyId = journeyId,
                status = JourneyStatus.ACTIVE,
                actualDistanceMeters = snap.distanceTraveledMeters,
                endedAt = null,
            )
        }
        startLocationCollection(journeyId)
        refreshNotification()
    }

    private fun endTracking(finalStatus: JourneyStatus) {
        locationJob?.cancel()
        locationJob = null
        playbackObserverJob?.cancel()
        playbackObserverJob = null

        val snap = JourneyTrackingBus.state.value
        val journeyId = snap.journeyId
        val app = application as AurenApplication
        if (journeyId != null) {
            serviceScope.launch(Dispatchers.IO) {
                app.container.journeyStoreRepository.updateStatus(
                    journeyId = journeyId,
                    status = finalStatus,
                    actualDistanceMeters = snap.distanceTraveledMeters,
                    endedAt = System.currentTimeMillis(),
                )
            }
        }
        JourneyTrackingBus.update {
            it.copy(
                status = finalStatus,
                arrivalPromptVisible = false,
            )
        }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(ARRIVAL_NOTIFICATION_ID)
        }
        stopSelf()
    }

    private fun startLocationCollection(journeyId: Long) {
        locationJob?.cancel()
        val app = application as AurenApplication
        val locRepo = app.container.locationRepository
        if (!locRepo.hasLocationPermission()) {
            JourneyTrackingBus.update { it.copy(gpsWarning = "Location permission is required for live tracking.") }
            refreshNotification()
            return
        }
        if (!locRepo.isLocationEnabled()) {
            JourneyTrackingBus.update { it.copy(gpsWarning = "Turn on GPS to track your route accurately.") }
            refreshNotification()
        }

        locationJob = serviceScope.launch {
            locRepo.observeLocationUpdates(intervalMs = 3500L, minDistanceMeters = 8f).collect { sample ->
                val cur = JourneyTrackingBus.state.value
                if (cur.status != JourneyStatus.ACTIVE) return@collect
                val dest = cur.destination ?: return@collect
                val route = cur.route

                val prev = lastRecordedLocation
                val delta = if (prev != null) {
                    val d = JourneyGeoMath.distanceMeters(prev.lat, prev.lon, sample.lat, sample.lon)
                    // Filter unrealistic jumps and stationary jitter
                    if (d in 4.0..500.0 && (sample.accuracyMeters <= 0f || sample.accuracyMeters <= 80f)) d else 0.0
                } else 0.0

                val shouldSaveCrumb = prev == null || delta >= 12.0
                val newDistance = cur.distanceTraveledMeters + delta
                val remaining = JourneyGeoMath.distanceMeters(sample.lat, sample.lon, dest.lat, dest.lon)
                val eta = JourneyGeoMath.estimateRemainingDurationSeconds(
                    remainingMeters = remaining,
                    plannedDistanceMeters = route?.distanceMeters ?: 0.0,
                    plannedDurationSeconds = route?.durationSeconds ?: 0.0,
                )

                val evaluation = arrivalDetector?.evaluate(sample)
                val arrivalNow = evaluation?.arrivalTriggeredNow == true
                val nextStep = findNearestUpcomingStep(sample, route)

                if (shouldSaveCrumb) {
                    lastRecordedLocation = sample
                    if (cur.recordMemories) {
                        serviceScope.launch(Dispatchers.IO) {
                            runCatching {
                                app.container.journeyStoreRepository.appendLocation(journeyId, sample, newDistance)
                            }
                        }
                    }
                }

                JourneyTrackingBus.update {
                    it.copy(
                        currentLocation = sample,
                        traveledPoints = if (shouldSaveCrumb) (it.traveledPoints + sample).takeLast(500) else it.traveledPoints,
                        distanceTraveledMeters = newDistance,
                        remainingDistanceMeters = remaining,
                        etaSeconds = eta,
                        nextStepInstruction = nextStep ?: it.nextStepInstruction,
                        gpsWarning = null,
                        arrivalPromptVisible = it.arrivalPromptVisible || arrivalNow,
                    )
                }

                if (arrivalNow) {
                    val promptEnabled = runCatching {
                        app.container.settingsStore.settings.first().journeyArrivalPromptEnabled
                    }.getOrDefault(true)
                    if (promptEnabled) {
                        postArrivalNotification(dest.name)
                    }
                }
                refreshNotification()
            }
        }
    }

    private fun startPlaybackMemoryObserver(journeyId: Long) {
        playbackObserverJob?.cancel()
        val app = application as AurenApplication
        playbackObserverJob = serviceScope.launch {
            app.container.playerController.state.collect { playerState ->
                val snap = JourneyTrackingBus.state.value
                if (!snap.isActiveOrPaused || snap.journeyId != journeyId) return@collect
                val track = playerState.currentTrack ?: return@collect
                if (!playerState.isPlaying) return@collect

                val now = System.currentTimeMillis()
                // Deduplicate repeated emissions for the same playing track within 60 seconds
                if (track.compositeKey == lastLoggedTrackKey && now - lastLoggedTrackTimeMs < 60_000L) {
                    return@collect
                }
                lastLoggedTrackKey = track.compositeKey
                lastLoggedTrackTimeMs = now
                val seq = trackSequenceIndex++
                val includeCoords = snap.recordMemories

                launch(Dispatchers.IO) {
                    runCatching {
                        app.container.journeyStoreRepository.recordTrackMemory(
                            journeyId = journeyId,
                            track = track,
                            location = snap.currentLocation,
                            includeCoordinates = includeCoords,
                            sequenceIndex = seq,
                        )
                    }
                }
                JourneyTrackingBus.update { it.copy(tracksPlayedCount = seq + 1) }
            }
        }
    }

    private fun findNearestUpcomingStep(sample: JourneyLocationSample, route: JourneyRoute?): String? {
        val steps = route?.steps.orEmpty()
        if (steps.isEmpty()) return null
        val match = steps.firstOrNull { step ->
            val loc = step.location ?: return@firstOrNull false
            JourneyGeoMath.distanceMeters(sample.lat, sample.lon, loc.lat, loc.lon) in 20.0..450.0
        }
        return match?.instruction ?: steps.firstOrNull()?.instruction
    }

    private fun refreshNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(JourneyTrackingBus.state.value))
    }

    private fun buildNotification(snap: ActiveJourneySnapshot): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_JOURNEY, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isPaused = snap.status == JourneyStatus.PAUSED
        val toggleIntent = Intent(this, JourneyTrackingService::class.java).apply {
            action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val endIntent = Intent(this, JourneyTrackingService::class.java).apply { action = ACTION_END }
        val endPending = PendingIntent.getService(
            this,
            2,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val destName = snap.destination?.name ?: "Destination"
        val etaText = JourneyGeoMath.formatDurationSeconds(snap.etaSeconds)
        val distText = JourneyGeoMath.formatDistance(snap.remainingDistanceMeters)
        val content = when {
            snap.gpsWarning != null -> snap.gpsWarning
            isPaused -> "Paused · $distText remaining"
            snap.arrivalPromptVisible -> "Near $destName · Tap to finish (music keeps playing)"
            else -> "$distText · ETA $etaText"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_auren)
            .setContentTitle(if (isPaused) "Journey paused · $destName" else "Journey to $destName")
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, if (isPaused) "Resume" else "Pause", togglePending)
            .addAction(0, "End", endPending)
            .build()
    }

    private fun postArrivalNotification(destinationName: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val finishPending = PendingIntent.getService(
            this,
            10,
            Intent(this, JourneyTrackingService::class.java).apply { action = ACTION_FINISH_ARRIVED },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val keepPending = PendingIntent.getService(
            this,
            11,
            Intent(this, JourneyTrackingService::class.java).apply { action = ACTION_KEEP_TRACKING },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_auren)
            .setContentTitle("Arrived near $destinationName")
            .setContentText("Finish journey? Your current song will keep playing.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Finish Journey", finishPending)
            .addAction(0, "Keep Tracking", keepPending)
            .build()
        nm.notify(ARRIVAL_NOTIFICATION_ID, notif)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.journey_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.journey_channel_description)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        locationJob?.cancel()
        playbackObserverJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "auren_journey"
        const val NOTIFICATION_ID = 2002
        const val ARRIVAL_NOTIFICATION_ID = 2003
        const val EXTRA_OPEN_JOURNEY = "extra_open_journey"

        const val ACTION_START = "com.auren.music.journey.START"
        const val ACTION_PAUSE = "com.auren.music.journey.PAUSE"
        const val ACTION_RESUME = "com.auren.music.journey.RESUME"
        const val ACTION_END = "com.auren.music.journey.END"
        const val ACTION_FINISH_ARRIVED = "com.auren.music.journey.FINISH_ARRIVED"
        const val ACTION_KEEP_TRACKING = "com.auren.music.journey.KEEP_TRACKING"

        fun start(context: Context) {
            val intent = Intent(context, JourneyTrackingService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, JourneyTrackingService::class.java).apply { this.action = action }
            context.startService(intent)
        }
    }
}
