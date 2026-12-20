package com.auren.music.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackCacheEntity::class,
        FavoriteEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SavedAlbumEntity::class,
        SavedArtistEntity::class,
        ListeningHistoryEntity::class,
        SearchHistoryEntity::class,
        QueueItemEntity::class,
        PlaybackStateEntity::class,
        LyricsCacheEntity::class,
        ArtworkPaletteEntity::class,
        DownloadEntity::class,
        LocalAudioEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AurenDatabase : RoomDatabase() {
    abstract fun trackCacheDao(): TrackCacheDao
    abstract fun libraryDao(): LibraryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun queueDao(): QueueDao
    abstract fun lyricsAndPaletteDao(): LyricsAndPaletteDao
    abstract fun downloadDao(): DownloadDao
    abstract fun localAudioDao(): LocalAudioDao

    companion object {
        @Volatile
        private var instance: AurenDatabase? = null

        fun getInstance(context: Context): AurenDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AurenDatabase::class.java,
                    "auren_music.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
