package com.auren.music.journey

import com.auren.music.data.local.db.JourneyDao
import com.auren.music.data.local.db.JourneyEntity
import com.auren.music.data.local.db.JourneyLocationEntity
import com.auren.music.data.local.db.JourneyTrackEntity
import com.auren.music.data.local.db.SavedDestinationEntity
import com.auren.music.domain.model.DestinationPlace
import com.auren.music.domain.model.JourneyDetail
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyLocationSample
import com.auren.music.domain.model.JourneyRecord
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.JourneyStatus
import com.auren.music.domain.model.JourneyTrackMemory
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.SoundtrackMode
import com.auren.music.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class JourneyStoreRepository(
    private val journeyDao: JourneyDao,
) {
    val pinnedDestinations: Flow<List<DestinationPlace>> =
        journeyDao.observePinnedDestinations().map { rows -> rows.map { it.toDomain() } }

    val recentDestinations: Flow<List<DestinationPlace>> =
        journeyDao.observeRecentDestinations(15).map { rows -> rows.map { it.toDomain() } }

    val journeyRecords: Flow<List<JourneyRecord>> =
        combine(
            journeyDao.observePastJourneys(100),
            journeyDao.observeAllJourneyTracks(),
        ) { journeys, allTracks ->
            val tracksByJourney = allTracks.groupBy { it.journeyId }
            journeys.map { entity ->
                val tracks = tracksByJourney[entity.id].orEmpty().sortedBy { it.playedAtEpochMs }
                entity.toDomain(
                    trackCount = tracks.size,
                    previewArtworkUrls = tracks.mapNotNull { it.artworkUrl }.distinct().take(4),
                )
            }
        }

    suspend fun createActiveJourney(
        originName: String,
        originLat: Double,
        originLon: Double,
        destination: DestinationPlace,
        route: JourneyRoute,
        soundtrackMode: SoundtrackMode,
        recordMemories: Boolean,
    ): Long {
        val now = System.currentTimeMillis()
        journeyDao.markStaleActiveAsInterrupted(now)
        val encoded = JourneyGeoMath.encodePoints(route.points)
        val id = journeyDao.insertJourney(
            JourneyEntity(
                title = "To ${destination.name}",
                originName = originName.ifBlank { "Current location" },
                originLat = originLat,
                originLon = originLon,
                destinationName = destination.name,
                destinationAddress = destination.address,
                destinationLat = destination.lat,
                destinationLon = destination.lon,
                routeLabel = route.label,
                plannedPolyline = encoded,
                plannedDistanceMeters = route.distanceMeters,
                plannedDurationSeconds = route.durationSeconds,
                actualDistanceMeters = 0.0,
                status = JourneyStatus.ACTIVE.name,
                soundtrackMode = soundtrackMode.name,
                memoriesRecorded = recordMemories,
                startedAtEpochMs = now,
                endedAtEpochMs = null,
            ),
        )
        recordDestinationVisit(destination)
        return id
    }

    suspend fun getJourneyDetail(journeyId: Long): JourneyDetail? {
        val entity = journeyDao.getJourneyById(journeyId) ?: return null
        val tracks = journeyDao.getTracksForJourney(journeyId).map { it.toDomain() }
        val crumbs = journeyDao.getLocationsForJourney(journeyId).map { it.toDomain() }
        val record = entity.toDomain(
            trackCount = tracks.size,
            previewArtworkUrls = tracks.mapNotNull { it.artworkUrl }.distinct().take(4),
        )
        return JourneyDetail(record = record, tracks = tracks, breadcrumbs = crumbs)
    }

    suspend fun updateStatus(journeyId: Long, status: JourneyStatus, actualDistanceMeters: Double, endedAt: Long?) {
        journeyDao.updateJourneyStatus(
            journeyId = journeyId,
            status = status.name,
            actualDistanceMeters = actualDistanceMeters,
            endedAtEpochMs = endedAt,
        )
    }

    suspend fun appendLocation(journeyId: Long, sample: JourneyLocationSample, actualDistanceMeters: Double) {
        journeyDao.insertLocation(
            JourneyLocationEntity(
                journeyId = journeyId,
                lat = sample.lat,
                lon = sample.lon,
                accuracyMeters = sample.accuracyMeters,
                speedMps = sample.speedMps,
                bearingDeg = sample.bearingDeg,
                timestampEpochMs = sample.timestampEpochMs,
            ),
        )
        journeyDao.updateActualDistance(journeyId, actualDistanceMeters)
    }

    suspend fun recordTrackMemory(
        journeyId: Long,
        track: Track,
        location: JourneyLocationSample?,
        includeCoordinates: Boolean,
        sequenceIndex: Int,
    ) {
        journeyDao.insertJourneyTrack(
            JourneyTrackEntity(
                journeyId = journeyId,
                trackCompositeKey = track.compositeKey,
                providerId = track.providerId.key,
                externalId = track.externalId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                artworkUrl = track.artworkUrl,
                durationMs = track.durationMs,
                playedAtEpochMs = System.currentTimeMillis(),
                lat = if (includeCoordinates) location?.lat else null,
                lon = if (includeCoordinates) location?.lon else null,
                sequenceIndex = sequenceIndex,
            ),
        )
    }

    suspend fun togglePinDestination(place: DestinationPlace): Boolean {
        val existing = journeyDao.getDestinationById(place.id)
        val now = System.currentTimeMillis()
        return if (existing != null) {
            val newPinned = !existing.isPinned
            journeyDao.setDestinationPinned(place.id, newPinned)
            newPinned
        } else {
            journeyDao.upsertDestination(
                SavedDestinationEntity(
                    id = place.id,
                    name = place.name,
                    subtitle = place.subtitle,
                    address = place.address,
                    lat = place.lat,
                    lon = place.lon,
                    category = place.category,
                    isPinned = true,
                    useCount = 0,
                    lastUsedAtEpochMs = now,
                    createdAtEpochMs = now,
                ),
            )
            true
        }
    }

    suspend fun recordDestinationVisit(place: DestinationPlace) {
        val existing = journeyDao.getDestinationById(place.id)
        val now = System.currentTimeMillis()
        journeyDao.upsertDestination(
            SavedDestinationEntity(
                id = place.id,
                name = place.name,
                subtitle = place.subtitle,
                address = place.address,
                lat = place.lat,
                lon = place.lon,
                category = place.category,
                isPinned = existing?.isPinned ?: place.isPinned,
                useCount = (existing?.useCount ?: 0) + 1,
                lastUsedAtEpochMs = now,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
            ),
        )
    }

    suspend fun deleteDestination(id: String) = journeyDao.deleteDestination(id)

    suspend fun deleteJourney(journeyId: Long) = journeyDao.deleteJourney(journeyId)

    suspend fun clearAllJourneys() = journeyDao.clearAllJourneys()

    suspend fun clearLocationTrailsOnly() = journeyDao.clearAllLocationDataOnly()

    suspend fun countJourneys(): Int = journeyDao.countJourneys()

    suspend fun markStaleActiveAsInterrupted() {
        journeyDao.markStaleActiveAsInterrupted(System.currentTimeMillis())
    }

    private fun JourneyEntity.toDomain(
        trackCount: Int,
        previewArtworkUrls: List<String>,
    ): JourneyRecord = JourneyRecord(
        id = id,
        title = title,
        originName = originName,
        originLat = originLat,
        originLon = originLon,
        destinationName = destinationName,
        destinationAddress = destinationAddress,
        destinationLat = destinationLat,
        destinationLon = destinationLon,
        routeLabel = routeLabel,
        plannedPoints = JourneyGeoMath.decodePoints(plannedPolyline),
        plannedDistanceMeters = plannedDistanceMeters,
        plannedDurationSeconds = plannedDurationSeconds,
        actualDistanceMeters = actualDistanceMeters,
        status = JourneyStatus.fromKey(status),
        soundtrackMode = SoundtrackMode.fromKey(soundtrackMode),
        memoriesRecorded = memoriesRecorded,
        startedAtEpochMs = startedAtEpochMs,
        endedAtEpochMs = endedAtEpochMs,
        trackCount = trackCount,
        previewArtworkUrls = previewArtworkUrls,
    )

    private fun JourneyTrackEntity.toDomain(): JourneyTrackMemory = JourneyTrackMemory(
        id = id,
        journeyId = journeyId,
        trackCompositeKey = trackCompositeKey,
        providerId = ProviderId.fromKey(providerId),
        externalId = externalId,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
        playedAtEpochMs = playedAtEpochMs,
        lat = lat,
        lon = lon,
        sequenceIndex = sequenceIndex,
    )

    private fun JourneyLocationEntity.toDomain(): JourneyLocationSample = JourneyLocationSample(
        lat = lat,
        lon = lon,
        accuracyMeters = accuracyMeters,
        speedMps = speedMps,
        bearingDeg = bearingDeg,
        timestampEpochMs = timestampEpochMs,
    )

    private fun SavedDestinationEntity.toDomain(): DestinationPlace = DestinationPlace(
        id = id,
        name = name,
        subtitle = subtitle,
        address = address,
        lat = lat,
        lon = lon,
        category = category,
        isPinned = isPinned,
        useCount = useCount,
        lastUsedAtEpochMs = lastUsedAtEpochMs,
    )
}
