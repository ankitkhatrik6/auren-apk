package com.auren.music.data.local

import com.auren.music.data.local.db.DownloadEntity
import com.auren.music.data.local.db.LocalAudioEntity
import com.auren.music.data.local.db.SavedAlbumEntity
import com.auren.music.data.local.db.SavedArtistEntity
import com.auren.music.data.local.db.TrackCacheEntity
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.domain.model.TrackAvailability

fun Track.toCacheEntity(nowMs: Long = System.currentTimeMillis()): TrackCacheEntity =
    TrackCacheEntity(
        compositeKey = compositeKey,
        providerId = providerId.key,
        externalId = externalId,
        title = title.trim(),
        artist = artist.trim(),
        artistId = artistId,
        album = album?.trim(),
        albumId = albumId,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        localUri = localUri,
        isExplicit = isExplicit,
        releaseYear = releaseYear,
        isrc = isrc,
        availability = availability.name,
        unavailableReason = unavailableReason,
        updatedAtEpochMs = nowMs,
    )

fun TrackCacheEntity.toDomain(): Track =
    Track(
        id = externalId,
        providerId = ProviderId.fromKey(providerId),
        externalId = externalId,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        localUri = localUri,
        isExplicit = isExplicit,
        releaseYear = releaseYear,
        isrc = isrc,
        availability = runCatching { TrackAvailability.valueOf(availability) }
            .getOrDefault(TrackAvailability.PLAYABLE),
        unavailableReason = unavailableReason,
    )

fun LocalAudioEntity.toTrack(): Track =
    Track(
        id = mediaKey,
        providerId = ProviderId.LOCAL,
        externalId = mediaKey,
        title = title,
        artist = artist.ifBlank { "Unknown Artist" },
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUri,
        localUri = contentUri,
        availability = TrackAvailability.LOCAL,
    )

fun SavedAlbumEntity.toDomain(): AlbumRef =
    AlbumRef(
        id = albumId,
        title = title,
        artistName = artistName,
        providerId = ProviderId.fromKey(providerId),
        artworkUrl = artworkUrl,
        year = year,
    )

fun SavedArtistEntity.toDomain(): ArtistRef =
    ArtistRef(
        id = artistId,
        name = name,
        providerId = ProviderId.fromKey(providerId),
        artworkUrl = artworkUrl,
    )

fun DownloadEntity.toDomain(): DownloadItem =
    DownloadItem(
        trackCompositeKey = trackCompositeKey,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        sourceUrl = sourceUrl,
        localFilePath = localFilePath,
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        state = runCatching { DownloadState.valueOf(state) }.getOrDefault(DownloadState.QUEUED),
        errorMessage = errorMessage,
        providerId = ProviderId.fromKey(providerId),
        externalId = externalId,
        album = album,
        durationMs = durationMs,
        mimeType = mimeType,
        hasLyrics = hasLyrics,
        remoteArtworkUrl = remoteArtworkUrl,
    )

/** Removes duplicate tracks while keeping first occurrence and preserving provider IDs. */
fun List<Track>.deduplicateTracks(): List<Track> {
    val seen = HashSet<String>(size)
    return filter { seen.add(it.compositeKey) }
}
