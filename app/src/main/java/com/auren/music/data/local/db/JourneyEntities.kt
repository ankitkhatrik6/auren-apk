package com.auren.music.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "journeys",
    indices = [
        Index("startedAtEpochMs"),
        Index("status"),
    ],
)
data class JourneyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val originName: String,
    val originLat: Double,
    val originLon: Double,
    val destinationName: String,
    val destinationAddress: String,
    val destinationLat: Double,
    val destinationLon: Double,
    val routeLabel: String,
    val plannedPolyline: String,
    val plannedDistanceMeters: Double,
    val plannedDurationSeconds: Double,
    val actualDistanceMeters: Double,
    val status: String,
    val soundtrackMode: String,
    val memoriesRecorded: Boolean,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
)

@Entity(
    tableName = "journey_tracks",
    foreignKeys = [
        ForeignKey(
            entity = JourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("journeyId"),
        Index("playedAtEpochMs"),
        Index("trackCompositeKey"),
    ],
)
data class JourneyTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val journeyId: Long,
    val trackCompositeKey: String,
    val providerId: String,
    val externalId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val durationMs: Long,
    val playedAtEpochMs: Long,
    val lat: Double?,
    val lon: Double?,
    val sequenceIndex: Int,
)

@Entity(
    tableName = "journey_locations",
    foreignKeys = [
        ForeignKey(
            entity = JourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("journeyId"),
        Index("timestampEpochMs"),
    ],
)
data class JourneyLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val journeyId: Long,
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val timestampEpochMs: Long,
)

@Entity(
    tableName = "saved_destinations",
    indices = [
        Index("isPinned"),
        Index("lastUsedAtEpochMs"),
    ],
)
data class SavedDestinationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subtitle: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val category: String?,
    val isPinned: Boolean,
    val useCount: Int,
    val lastUsedAtEpochMs: Long,
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "offline_journeys",
    indices = [
        Index("savedAtEpochMs"),
    ],
)
data class OfflineJourneyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
    val plannedPolyline: String,
    val plannedDistanceMeters: Double,
    val plannedDurationSeconds: Double,
    val trackKeysJson: String,
    val trackCount: Int,
    val minZoom: Int,
    val maxZoom: Int,
    val expectedTiles: Int,
    val savedTiles: Int,
    val tileBytes: Long,
    val status: String,
    val errorMessage: String? = null,
    val savedAtEpochMs: Long,
)
