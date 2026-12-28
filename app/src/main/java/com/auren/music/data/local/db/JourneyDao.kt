package com.auren.music.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface JourneyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJourney(journey: JourneyEntity): Long

    @Query("SELECT * FROM journeys WHERE id = :journeyId LIMIT 1")
    suspend fun getJourneyById(journeyId: Long): JourneyEntity?

    @Query("SELECT * FROM journeys WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveOrPausedJourney(): JourneyEntity?

    @Query("SELECT * FROM journeys ORDER BY startedAtEpochMs DESC LIMIT :limit")
    fun observeJourneys(limit: Int = 100): Flow<List<JourneyEntity>>

    @Query("SELECT * FROM journeys WHERE status IN ('COMPLETED', 'INTERRUPTED', 'CANCELLED') ORDER BY startedAtEpochMs DESC LIMIT :limit")
    fun observePastJourneys(limit: Int = 100): Flow<List<JourneyEntity>>

    @Query(
        """
        UPDATE journeys
        SET status = :status,
            actualDistanceMeters = :actualDistanceMeters,
            endedAtEpochMs = :endedAtEpochMs
        WHERE id = :journeyId
        """,
    )
    suspend fun updateJourneyStatus(
        journeyId: Long,
        status: String,
        actualDistanceMeters: Double,
        endedAtEpochMs: Long?,
    )

    @Query("UPDATE journeys SET actualDistanceMeters = :distanceMeters WHERE id = :journeyId")
    suspend fun updateActualDistance(journeyId: Long, distanceMeters: Double)

    @Query("UPDATE journeys SET status = 'INTERRUPTED', endedAtEpochMs = :endedAt WHERE status IN ('ACTIVE', 'PAUSED')")
    suspend fun markStaleActiveAsInterrupted(endedAt: Long)

    @Query("DELETE FROM journeys WHERE id = :journeyId")
    suspend fun deleteJourney(journeyId: Long)

    @Query("DELETE FROM journeys")
    suspend fun clearAllJourneys()

    @Query("SELECT COUNT(*) FROM journeys")
    suspend fun countJourneys(): Int

    @Insert
    suspend fun insertJourneyTrack(track: JourneyTrackEntity): Long

    @Query("SELECT * FROM journey_tracks WHERE journeyId = :journeyId ORDER BY playedAtEpochMs ASC, sequenceIndex ASC")
    suspend fun getTracksForJourney(journeyId: Long): List<JourneyTrackEntity>

    @Query("SELECT * FROM journey_tracks WHERE journeyId = :journeyId ORDER BY playedAtEpochMs ASC, sequenceIndex ASC")
    fun observeTracksForJourney(journeyId: Long): Flow<List<JourneyTrackEntity>>

    @Query("SELECT * FROM journey_tracks ORDER BY playedAtEpochMs DESC LIMIT 500")
    fun observeAllJourneyTracks(): Flow<List<JourneyTrackEntity>>

    @Query("SELECT COUNT(*) FROM journey_tracks WHERE journeyId = :journeyId")
    suspend fun countTracksForJourney(journeyId: Long): Int

    @Query("DELETE FROM journey_tracks WHERE journeyId = :journeyId")
    suspend fun deleteTracksForJourney(journeyId: Long)

    @Insert
    suspend fun insertLocation(location: JourneyLocationEntity): Long

    @Query("SELECT * FROM journey_locations WHERE journeyId = :journeyId ORDER BY timestampEpochMs ASC")
    suspend fun getLocationsForJourney(journeyId: Long): List<JourneyLocationEntity>

    @Query("SELECT * FROM journey_locations WHERE journeyId = :journeyId ORDER BY timestampEpochMs ASC")
    fun observeLocationsForJourney(journeyId: Long): Flow<List<JourneyLocationEntity>>

    @Query("DELETE FROM journey_locations")
    suspend fun clearAllLocationTrails()

    @Query("UPDATE journey_tracks SET lat = NULL, lon = NULL")
    suspend fun scrubTrackCoordinates()

    @Transaction
    suspend fun clearAllLocationDataOnly() {
        clearAllLocationTrails()
        scrubTrackCoordinates()
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDestination(destination: SavedDestinationEntity)

    @Query("SELECT * FROM saved_destinations WHERE id = :id LIMIT 1")
    suspend fun getDestinationById(id: String): SavedDestinationEntity?

    @Query("SELECT * FROM saved_destinations WHERE isPinned = 1 ORDER BY lastUsedAtEpochMs DESC")
    fun observePinnedDestinations(): Flow<List<SavedDestinationEntity>>

    @Query("SELECT * FROM saved_destinations ORDER BY lastUsedAtEpochMs DESC LIMIT :limit")
    fun observeRecentDestinations(limit: Int = 15): Flow<List<SavedDestinationEntity>>

    @Query("UPDATE saved_destinations SET isPinned = :pinned WHERE id = :id")
    suspend fun setDestinationPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM saved_destinations WHERE id = :id")
    suspend fun deleteDestination(id: String)

    @Query("DELETE FROM saved_destinations WHERE isPinned = 0")
    suspend fun clearRecentDestinations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineJourney(journey: OfflineJourneyEntity): Long

    @Query("SELECT * FROM offline_journeys ORDER BY savedAtEpochMs DESC")
    fun observeOfflineJourneys(): Flow<List<OfflineJourneyEntity>>

    @Query("SELECT * FROM offline_journeys WHERE id = :id LIMIT 1")
    suspend fun getOfflineJourneyById(id: Long): OfflineJourneyEntity?

    @Query("DELETE FROM offline_journeys WHERE id = :id")
    suspend fun deleteOfflineJourney(id: Long)

    @Query("SELECT COALESCE(SUM(tileBytes), 0) FROM offline_journeys")
    suspend fun totalOfflineTileBytes(): Long
}
