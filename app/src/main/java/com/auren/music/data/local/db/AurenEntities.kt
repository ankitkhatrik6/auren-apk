package com.auren.music.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tracks_cache")
data class TrackCacheEntity(
    @PrimaryKey val compositeKey: String,
    val providerId: String,
    val externalId: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val durationMs: Long,
    val artworkUrl: String?,
    val localUri: String?,
    val isExplicit: Boolean,
    val releaseYear: String?,
    val isrc: String?,
    val availability: String,
    val unavailableReason: String?,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val trackCompositeKey: String,
    val addedAtEpochMs: Long,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String?,
    val artworkUrl: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackCompositeKey"],
    indices = [Index("playlistId"), Index("trackCompositeKey")],
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackCompositeKey: String,
    val position: Int,
    val addedAtEpochMs: Long,
)

@Entity(tableName = "saved_albums")
data class SavedAlbumEntity(
    @PrimaryKey val compositeKey: String,
    val providerId: String,
    val albumId: String,
    val title: String,
    val artistName: String,
    val artworkUrl: String?,
    val year: String?,
    val savedAtEpochMs: Long,
)

@Entity(tableName = "saved_artists")
data class SavedArtistEntity(
    @PrimaryKey val compositeKey: String,
    val providerId: String,
    val artistId: String,
    val name: String,
    val artworkUrl: String?,
    val savedAtEpochMs: Long,
)

@Entity(tableName = "listening_history", indices = [Index("playedAtEpochMs")])
data class ListeningHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackCompositeKey: String,
    val playedAtEpochMs: Long,
    val listenDurationMs: Long,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtEpochMs: Long,
)

@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey val queueId: String,
    val trackCompositeKey: String,
    val position: Int,
)

@Entity(tableName = "playback_state")
data class PlaybackStateEntity(
    @PrimaryKey val id: Int = 1,
    val currentQueueId: String?,
    val currentTrackKey: String?,
    val positionMs: Long,
    val repeatMode: String,
    val isShuffleEnabled: Boolean,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val trackCompositeKey: String,
    val sourceId: String,
    val format: String,
    val isSynced: Boolean,
    val isInstrumental: Boolean,
    val rawPayload: String,
    val fetchedAtEpochMs: Long,
)

@Entity(tableName = "artwork_palettes")
data class ArtworkPaletteEntity(
    @PrimaryKey val artworkUrl: String,
    val dominantArgb: Int,
    val accentArgb: Int,
    val backdropArgb: Int,
    val cachedAtEpochMs: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val trackCompositeKey: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val sourceUrl: String,
    val localFilePath: String?,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val state: String,
    val errorMessage: String?,
    val updatedAtEpochMs: Long,
    val providerId: String = "local",
    val externalId: String = "",
    val album: String? = null,
    val durationMs: Long = 0L,
    val mimeType: String? = null,
    val hasLyrics: Boolean = false,
    val remoteArtworkUrl: String? = null,
)

@Entity(tableName = "local_audio_files")
data class LocalAudioEntity(
    @PrimaryKey val mediaKey: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val contentUri: String,
    val artworkUri: String?,
    val folderLabel: String?,
    val mimeType: String?,
    val sizeBytes: Long,
    val dateAddedSec: Long,
)
