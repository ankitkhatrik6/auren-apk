package com.auren.music.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        JourneyEntity::class,
        JourneyTrackEntity::class,
        JourneyLocationEntity::class,
        SavedDestinationEntity::class,
        OfflineJourneyEntity::class,
    ],
    version = 3,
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
    abstract fun journeyDao(): JourneyDao

    companion object {
        @Volatile
        private var instance: AurenDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `journeys` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `originName` TEXT NOT NULL,
                        `originLat` REAL NOT NULL,
                        `originLon` REAL NOT NULL,
                        `destinationName` TEXT NOT NULL,
                        `destinationAddress` TEXT NOT NULL,
                        `destinationLat` REAL NOT NULL,
                        `destinationLon` REAL NOT NULL,
                        `routeLabel` TEXT NOT NULL,
                        `plannedPolyline` TEXT NOT NULL,
                        `plannedDistanceMeters` REAL NOT NULL,
                        `plannedDurationSeconds` REAL NOT NULL,
                        `actualDistanceMeters` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `soundtrackMode` TEXT NOT NULL,
                        `memoriesRecorded` INTEGER NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `endedAtEpochMs` INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journeys_startedAtEpochMs` ON `journeys` (`startedAtEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journeys_status` ON `journeys` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `journey_tracks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `journeyId` INTEGER NOT NULL,
                        `trackCompositeKey` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `externalId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT,
                        `artworkUrl` TEXT,
                        `durationMs` INTEGER NOT NULL,
                        `playedAtEpochMs` INTEGER NOT NULL,
                        `lat` REAL,
                        `lon` REAL,
                        `sequenceIndex` INTEGER NOT NULL,
                        FOREIGN KEY(`journeyId`) REFERENCES `journeys`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journey_tracks_journeyId` ON `journey_tracks` (`journeyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journey_tracks_playedAtEpochMs` ON `journey_tracks` (`playedAtEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journey_tracks_trackCompositeKey` ON `journey_tracks` (`trackCompositeKey`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `journey_locations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `journeyId` INTEGER NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `accuracyMeters` REAL NOT NULL,
                        `speedMps` REAL NOT NULL,
                        `bearingDeg` REAL NOT NULL,
                        `timestampEpochMs` INTEGER NOT NULL,
                        FOREIGN KEY(`journeyId`) REFERENCES `journeys`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journey_locations_journeyId` ON `journey_locations` (`journeyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_journey_locations_timestampEpochMs` ON `journey_locations` (`timestampEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_destinations` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `category` TEXT,
                        `isPinned` INTEGER NOT NULL,
                        `useCount` INTEGER NOT NULL,
                        `lastUsedAtEpochMs` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_destinations_isPinned` ON `saved_destinations` (`isPinned`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_destinations_lastUsedAtEpochMs` ON `saved_destinations` (`lastUsedAtEpochMs`)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `providerId` TEXT NOT NULL DEFAULT 'local'")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `externalId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `album` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `durationMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `mimeType` TEXT")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `hasLyrics` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `remoteArtworkUrl` TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `offline_journeys` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `linkedJourneyId` INTEGER,
                        `title` TEXT NOT NULL,
                        `originName` TEXT NOT NULL,
                        `originLat` REAL NOT NULL,
                        `originLon` REAL NOT NULL,
                        `destinationName` TEXT NOT NULL,
                        `destinationAddress` TEXT NOT NULL,
                        `destinationLat` REAL NOT NULL,
                        `destinationLon` REAL NOT NULL,
                        `routeLabel` TEXT NOT NULL,
                        `plannedPolyline` TEXT NOT NULL,
                        `plannedDistanceMeters` REAL NOT NULL,
                        `plannedDurationSeconds` REAL NOT NULL,
                        `trackKeysJson` TEXT NOT NULL,
                        `trackCount` INTEGER NOT NULL,
                        `minZoom` INTEGER NOT NULL,
                        `maxZoom` INTEGER NOT NULL,
                        `expectedTiles` INTEGER NOT NULL,
                        `savedTiles` INTEGER NOT NULL,
                        `tileBytes` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `savedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_journeys_savedAtEpochMs` ON `offline_journeys` (`savedAtEpochMs`)")
            }
        }

        fun getInstance(context: Context): AurenDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AurenDatabase::class.java,
                    "auren_music.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
