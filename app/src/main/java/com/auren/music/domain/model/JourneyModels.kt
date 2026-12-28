package com.auren.music.domain.model

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPointData(
    val lat: Double,
    val lon: Double,
) {
    fun isValid(): Boolean = lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0
}

data class DestinationPlace(
    val id: String,
    val name: String,
    val subtitle: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val category: String? = null,
    val isPinned: Boolean = false,
    val useCount: Int = 0,
    val lastUsedAtEpochMs: Long = 0L,
)

data class RouteStep(
    val instruction: String,
    val distanceMeters: Double,
    val roadName: String? = null,
    val location: GeoPointData? = null,
)

data class JourneyRoute(
    val id: String,
    val label: String,
    val points: List<GeoPointData>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val steps: List<RouteStep> = emptyList(),
)

enum class JourneyStatus(val label: String) {
    PLANNING("Planning"),
    ACTIVE("Active"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    CANCELLED("Ended"),
    INTERRUPTED("Interrupted"),
    ;

    companion object {
        fun fromKey(raw: String?): JourneyStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMPLETED
    }
}

enum class SoundtrackMode(val label: String) {
    SMART_SUGGESTED("Suggested Mix"),
    CURRENT_QUEUE("Current Queue"),
    MANUAL("Custom Mix"),
    ;

    companion object {
        fun fromKey(raw: String?): SoundtrackMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SMART_SUGGESTED
    }
}

data class JourneyLocationSample(
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float = 0f,
    val speedMps: Float = 0f,
    val bearingDeg: Float = 0f,
    val timestampEpochMs: Long = System.currentTimeMillis(),
)

data class JourneyTrackMemory(
    val id: Long = 0L,
    val journeyId: Long,
    val trackCompositeKey: String,
    val providerId: ProviderId,
    val externalId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val playedAtEpochMs: Long = 0L,
    val lat: Double? = null,
    val lon: Double? = null,
    val sequenceIndex: Int = 0,
) {
    fun toFallbackTrack(): Track = Track(
        id = externalId,
        providerId = providerId,
        externalId = externalId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        availability = if (providerId == ProviderId.LOCAL) TrackAvailability.LOCAL else TrackAvailability.PLAYABLE,
    )
}

data class JourneyRecord(
    val id: Long,
    val title: String,
    val originName: String,
    val originLat: Double,
    val originLon: Double,
    val destinationName: String,
    val destinationAddress: String,
    val destinationLat: Double,
    val destinationLon: Double,
    val routeLabel: String,
    val plannedPoints: List<GeoPointData>,
    val plannedDistanceMeters: Double,
    val plannedDurationSeconds: Double,
    val actualDistanceMeters: Double,
    val status: JourneyStatus,
    val soundtrackMode: SoundtrackMode,
    val memoriesRecorded: Boolean,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val trackCount: Int = 0,
    val previewArtworkUrls: List<String> = emptyList(),
) {
    val displayDurationSeconds: Long
        get() = if (endedAtEpochMs != null && endedAtEpochMs > startedAtEpochMs) {
            (endedAtEpochMs - startedAtEpochMs) / 1000L
        } else {
            plannedDurationSeconds.toLong().coerceAtLeast(0L)
        }
}

data class JourneyDetail(
    val record: JourneyRecord,
    val tracks: List<JourneyTrackMemory>,
    val breadcrumbs: List<JourneyLocationSample>,
)

data class SoundtrackCandidate(
    val track: Track,
    val sourceLabel: String,
)

data class SoundtrackPreview(
    val candidates: List<SoundtrackCandidate>,
    val totalMusicDurationMs: Long,
    val routeDurationMs: Long,
    val isShorterThanTrip: Boolean,
    val shortfallMs: Long,
    val sourceSummary: String,
)

enum class MemoryDateFilter(val label: String) {
    ALL("All"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days"),
    THIS_YEAR("This Year"),
}

enum class OfflineJourneyStatus(val label: String) {
    SAVING("Saving…"),
    READY("Saved Offline"),
    PARTIAL("Partially Saved"),
    FAILED("Save Failed"),
    ;

    companion object {
        fun fromKey(raw: String?): OfflineJourneyStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PARTIAL
    }
}

data class OfflineJourney(
    val id: Long,
    val linkedJourneyId: Long? = null,
    val title: String,
    val originName: String,
    val originLat: Double,
    val originLon: Double,
    val destinationName: String,
    val destinationAddress: String,
    val destinationLat: Double,
    val destinationLon: Double,
    val routeLabel: String,
    val plannedPoints: List<GeoPointData>,
    val plannedDistanceMeters: Double,
    val plannedDurationSeconds: Double,
    val trackKeys: List<String>,
    val minZoom: Int,
    val maxZoom: Int,
    val expectedTiles: Int,
    val savedTiles: Int,
    val tileBytes: Long,
    val status: OfflineJourneyStatus,
    val errorMessage: String? = null,
    val savedAtEpochMs: Long,
) {
    fun toRoute(): JourneyRoute = JourneyRoute(
        id = "offline_$id",
        label = routeLabel,
        points = plannedPoints,
        distanceMeters = plannedDistanceMeters,
        durationSeconds = plannedDurationSeconds,
    )

    fun toDestination(): DestinationPlace = DestinationPlace(
        id = "offline_dest_$id",
        name = destinationName,
        subtitle = destinationAddress,
        address = destinationAddress,
        lat = destinationLat,
        lon = destinationLon,
        isPinned = true,
        lastUsedAtEpochMs = savedAtEpochMs,
    )

    val tileProgressFraction: Float
        get() = if (expectedTiles > 0) (savedTiles.toFloat() / expectedTiles.toFloat()).coerceIn(0f, 1f) else 0f
}

object JourneyGeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        if (!aLat.isFinite() || !aLon.isFinite() || !bLat.isFinite() || !bLon.isFinite()) return 0.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLon = Math.toRadians(bLon - aLon)
        val lat1 = Math.toRadians(aLat)
        val lat2 = Math.toRadians(bLat)
        val h = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(h.coerceIn(0.0, 1.0)), sqrt((1.0 - h).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    /** Encodes a list of coordinates into a compact semicolon-separated string safe for Room storage. */
    fun encodePoints(points: List<GeoPointData>, maxPoints: Int = 600): String {
        if (points.isEmpty()) return ""
        val sampled = if (points.size <= maxPoints) {
            points
        } else {
            val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
            (0 until maxPoints).map { i -> points[(i * step).roundToInt().coerceIn(0, points.lastIndex)] }
        }
        return sampled.joinToString(";") { p ->
            String.format(Locale.US, "%.5f,%.5f", p.lat, p.lon)
        }
    }

    fun decodePoints(encoded: String?): List<GeoPointData> {
        if (encoded.isNullOrBlank()) return emptyList()
        return encoded.split(";").mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size != 2) return@mapNotNull null
            val lat = parts[0].trim().toDoubleOrNull() ?: return@mapNotNull null
            val lon = parts[1].trim().toDoubleOrNull() ?: return@mapNotNull null
            val point = GeoPointData(lat, lon)
            if (point.isValid()) point else null
        }
    }

    fun formatDistance(meters: Double): String {
        val safe = meters.coerceAtLeast(0.0)
        return when {
            safe < 1000.0 -> "${safe.roundToInt()} m"
            safe < 10_000.0 -> String.format(Locale.US, "%.1f km", safe / 1000.0)
            else -> String.format(Locale.US, "%.0f km", safe / 1000.0)
        }
    }

    fun formatDurationSeconds(seconds: Double): String {
        val totalMin = (seconds.coerceAtLeast(0.0) / 60.0).roundToInt()
        return when {
            totalMin < 1 -> "< 1 min"
            totalMin < 60 -> "$totalMin min"
            else -> {
                val hrs = totalMin / 60
                val rem = totalMin % 60
                if (rem == 0) "$hrs hr" else "$hrs hr $rem min"
            }
        }
    }

    fun formatDurationMs(ms: Long): String = formatDurationSeconds(ms.coerceAtLeast(0L) / 1000.0)

    fun estimateRemainingDurationSeconds(
        remainingMeters: Double,
        plannedDistanceMeters: Double,
        plannedDurationSeconds: Double,
    ): Double {
        if (remainingMeters <= 0.0) return 0.0
        if (plannedDistanceMeters > 20.0 && plannedDurationSeconds > 5.0) {
            val avgSpeed = (plannedDistanceMeters / plannedDurationSeconds).coerceIn(2.0, 38.0)
            return remainingMeters / avgSpeed
        }
        return remainingMeters / 11.1 // ~40 km/h urban average fallback
    }
}
