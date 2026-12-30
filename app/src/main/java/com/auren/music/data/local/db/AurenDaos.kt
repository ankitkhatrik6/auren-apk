package com.auren.music.data.local.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class HistoryRowTuple(
    val historyId: Long,
    val playedAtEpochMs: Long,
    val listenDurationMs: Long,
    @Embedded val track: TrackCacheEntity,
)

@Dao
interface TrackCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<TrackCacheEntity>)

    @Query("SELECT * FROM tracks_cache WHERE compositeKey = :key LIMIT 1")
    suspend fun getByKey(key: String): TrackCacheEntity?

    @Query("SELECT * FROM tracks_cache WHERE compositeKey IN (:keys)")
    suspend fun getByKeys(keys: List<String>): List<TrackCacheEntity>

    @Query("DELETE FROM tracks_cache WHERE updatedAtEpochMs < :olderThan AND compositeKey NOT IN (SELECT trackCompositeKey FROM favorites) AND compositeKey NOT IN (SELECT trackCompositeKey FROM playlist_tracks) AND compositeKey NOT IN (SELECT trackCompositeKey FROM queue_items)")
    suspend fun pruneCache(olderThan: Long)

    @Query("SELECT COUNT(*) FROM tracks_cache")
    suspend fun count(): Int
}

@Dao
interface LibraryDao {
    @Query(
        """
        SELECT t.* FROM tracks_cache t
        INNER JOIN favorites f ON f.trackCompositeKey = t.compositeKey
        ORDER BY f.addedAtEpochMs DESC
        """
    )
    fun observeFavorites(): Flow<List<TrackCacheEntity>>

    @Query("SELECT trackCompositeKey FROM favorites")
    fun observeFavoriteKeys(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackCompositeKey = :trackKey")
    suspend fun removeFavorite(trackKey: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackCompositeKey = :trackKey)")
    suspend fun isFavorite(trackKey: String): Boolean

    @Query("SELECT * FROM saved_albums ORDER BY savedAtEpochMs DESC")
    fun observeSavedAlbums(): Flow<List<SavedAlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAlbum(album: SavedAlbumEntity)

    @Query("DELETE FROM saved_albums WHERE compositeKey = :key")
    suspend fun removeSavedAlbum(key: String)

    @Query("SELECT * FROM saved_artists ORDER BY savedAtEpochMs DESC")
    fun observeSavedArtists(): Flow<List<SavedArtistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveArtist(artist: SavedArtistEntity)

    @Query("DELETE FROM saved_artists WHERE compositeKey = :key")
    suspend fun removeSavedArtist(key: String)

    @Query(
        """
        SELECT t.* FROM tracks_cache t
        INNER JOIN listening_history h ON h.trackCompositeKey = t.compositeKey
        GROUP BY t.compositeKey
        ORDER BY MAX(h.playedAtEpochMs) DESC
        LIMIT :limit
        """
    )
    fun observeRecentlyPlayed(limit: Int = 40): Flow<List<TrackCacheEntity>>

    @Query(
        """
        SELECT t.* FROM tracks_cache t
        INNER JOIN listening_history h ON h.trackCompositeKey = t.compositeKey
        ORDER BY h.playedAtEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeListeningHistory(limit: Int = 100): Flow<List<TrackCacheEntity>>

    @Query(
        """
        SELECT h.id AS historyId, h.playedAtEpochMs AS playedAtEpochMs,
               h.listenDurationMs AS listenDurationMs, t.*
        FROM listening_history h
        INNER JOIN tracks_cache t ON h.trackCompositeKey = t.compositeKey
        ORDER BY h.playedAtEpochMs DESC
        LIMIT :limit
        """
    )
    fun observeHistoryTimeline(limit: Int = 200): Flow<List<HistoryRowTuple>>

    @Query("DELETE FROM listening_history WHERE id = :historyId")
    suspend fun deleteHistoryEntry(historyId: Long)

    @Insert
    suspend fun insertHistory(entry: ListeningHistoryEntity)

    @Query("DELETE FROM listening_history")
    suspend fun clearHistory()

    @Query("SELECT COUNT(*) FROM listening_history")
    suspend fun countHistory(): Int

    @Query("SELECT * FROM favorites")
    suspend fun getAllFavorites(): List<FavoriteEntity>

    @Query("SELECT * FROM saved_albums")
    suspend fun getAllSavedAlbums(): List<SavedAlbumEntity>

    @Query("SELECT * FROM saved_artists")
    suspend fun getAllSavedArtists(): List<SavedArtistEntity>

    @Query("SELECT * FROM listening_history ORDER BY playedAtEpochMs DESC LIMIT 200")
    suspend fun getAllHistory(): List<ListeningHistoryEntity>
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtEpochMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId")
    fun observeTrackCount(playlistId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getTrackCount(playlistId: Long): Int

    @Query(
        """
        SELECT t.* FROM tracks_cache t
        INNER JOIN playlist_tracks pt ON pt.trackCompositeKey = t.compositeKey
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<TrackCacheEntity>>

    @Query(
        """
        SELECT t.* FROM tracks_cache t
        INNER JOIN playlist_tracks pt ON pt.trackCompositeKey = t.compositeKey
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    suspend fun getPlaylistTracks(playlistId: Long): List<TrackCacheEntity>

    @Query(
        """
        SELECT t.* FROM tracks_cache t
        INNER JOIN playlist_tracks pt ON pt.trackCompositeKey = t.compositeKey
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.addedAtEpochMs ASC, pt.position ASC
        """
    )
    suspend fun getPlaylistTracksByAddedOrder(playlistId: Long): List<TrackCacheEntity>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getCrossRefsForPlaylist(playlistId: Long): List<PlaylistTrackCrossRef>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    suspend fun getAllCrossRefs(): List<PlaylistTrackCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAtEpochMs = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long)

    @Query("UPDATE playlists SET artworkUrl = :artworkUrl, updatedAtEpochMs = :updatedAt WHERE id = :playlistId")
    suspend fun updateArtwork(playlistId: Long, artworkUrl: String?, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteAllTracksFromPlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRef(ref: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRefs(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackCompositeKey = :trackKey")
    suspend fun removeTrack(playlistId: Long, trackKey: String)

    @Transaction
    suspend fun replaceOrder(playlistId: Long, orderedKeys: List<String>, now: Long) {
        val originalAddedAt = getCrossRefsForPlaylist(playlistId).associate { it.trackCompositeKey to it.addedAtEpochMs }
        deleteAllTracksFromPlaylist(playlistId)
        val refs = orderedKeys.mapIndexed { idx, key ->
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackCompositeKey = key,
                position = idx,
                addedAtEpochMs = originalAddedAt[key] ?: (now + idx),
            )
        }
        insertCrossRefs(refs)
    }
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT query FROM search_history ORDER BY searchedAtEpochMs DESC LIMIT 20")
    fun observeRecentQueries(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    fun observeQueueItems(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    suspend fun getQueueItems(): List<QueueItemEntity>

    @Query("DELETE FROM queue_items")
    suspend fun clearQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<QueueItemEntity>)

    @Transaction
    suspend fun replaceQueue(items: List<QueueItemEntity>) {
        clearQueue()
        if (items.isNotEmpty()) insertAll(items)
    }

    @Query("SELECT * FROM playback_state WHERE id = 1 LIMIT 1")
    suspend fun getPlaybackState(): PlaybackStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePlaybackState(state: PlaybackStateEntity)
}

@Dao
interface LyricsAndPaletteDao {
    @Query("SELECT * FROM lyrics_cache WHERE trackCompositeKey = :key LIMIT 1")
    suspend fun getLyrics(key: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLyrics(entity: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache")
    suspend fun clearLyricsCache()

    @Query("SELECT * FROM artwork_palettes WHERE artworkUrl = :url LIMIT 1")
    suspend fun getPalette(url: String): ArtworkPaletteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePalette(entity: ArtworkPaletteEntity)

    @Query("DELETE FROM artwork_palettes")
    suspend fun clearPalettes()

    @Query("SELECT COUNT(*) FROM lyrics_cache")
    suspend fun countLyrics(): Int

    @Query("SELECT COUNT(*) FROM artwork_palettes")
    suspend fun countPalettes(): Int
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY updatedAtEpochMs DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE trackCompositeKey = :key LIMIT 1")
    suspend fun getDownload(key: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE trackCompositeKey = :key AND state = 'COMPLETED' LIMIT 1")
    suspend fun getCompletedDownload(key: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE state = :state ORDER BY updatedAtEpochMs ASC")
    suspend fun getDownloadsByState(state: String): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE state = 'COMPLETED' AND trackCompositeKey IN (:keys)")
    suspend fun getCompletedDownloadsForKeys(keys: List<String>): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("DELETE FROM downloads WHERE trackCompositeKey = :key")
    suspend fun delete(key: String)

    @Query("SELECT COALESCE(SUM(bytesDownloaded), 0) FROM downloads WHERE state = 'COMPLETED'")
    suspend fun totalCompletedBytes(): Long
}

@Dao
interface LocalAudioDao {
    @Query("SELECT * FROM local_audio_files ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<LocalAudioEntity>>

    @Query("SELECT * FROM local_audio_files ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAll(): List<LocalAudioEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LocalAudioEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LocalAudioEntity)

    @Query("DELETE FROM local_audio_files WHERE mediaKey NOT IN (:activeKeys)")
    suspend fun pruneMissingMediaStore(activeKeys: List<String>)

    @Query("DELETE FROM local_audio_files WHERE mediaKey = :key")
    suspend fun deleteByKey(key: String)
}
