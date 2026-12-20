package com.auren.music.data.local

import com.auren.music.data.local.db.AurenDatabase
import com.auren.music.data.local.db.FavoriteEntity
import com.auren.music.data.local.db.PlaylistEntity
import com.auren.music.data.local.db.PlaylistTrackCrossRef
import com.auren.music.data.local.db.SavedAlbumEntity
import com.auren.music.data.local.db.SavedArtistEntity
import com.auren.music.data.local.db.TrackCacheEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local JSON backup and restore for favorites, playlists, saved albums/artists, and cached tracks.
 * No cloud account required.
 */
class BackupManager(private val db: AurenDatabase) {

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val playlists = db.playlistDao().getAllPlaylists()
        val crossRefs = db.playlistDao().getAllCrossRefs()
        val favorites = db.libraryDao().getAllFavorites()
        val albums = db.libraryDao().getAllSavedAlbums()
        val artists = db.libraryDao().getAllSavedArtists()
        val trackKeys = (favorites.map { it.trackCompositeKey } + crossRefs.map { it.trackCompositeKey }).distinct()
        val tracks = if (trackKeys.isEmpty()) emptyList() else db.trackCacheDao().getByKeys(trackKeys)

        JSONObject().apply {
            put("schema", "auren.backup.v1")
            put("exportedAtEpochMs", System.currentTimeMillis())
            put("tracks", JSONArray().apply {
                tracks.forEach { t ->
                    put(
                        JSONObject().apply {
                            put("compositeKey", t.compositeKey)
                            put("providerId", t.providerId)
                            put("externalId", t.externalId)
                            put("title", t.title)
                            put("artist", t.artist)
                            put("artistId", t.artistId ?: "")
                            put("album", t.album ?: "")
                            put("albumId", t.albumId ?: "")
                            put("durationMs", t.durationMs)
                            put("artworkUrl", t.artworkUrl ?: "")
                            put("localUri", t.localUri ?: "")
                            put("isExplicit", t.isExplicit)
                            put("releaseYear", t.releaseYear ?: "")
                        }
                    )
                }
            })
            put("favorites", JSONArray().apply {
                favorites.forEach { f ->
                    put(JSONObject().put("key", f.trackCompositeKey).put("addedAt", f.addedAtEpochMs))
                }
            })
            put("playlists", JSONArray().apply {
                playlists.forEach { p ->
                    val refs = crossRefs.filter { it.playlistId == p.id }.sortedBy { it.position }
                    put(
                        JSONObject().apply {
                            put("name", p.name)
                            put("description", p.description ?: "")
                            put("artworkUrl", p.artworkUrl ?: "")
                            put("trackKeys", JSONArray(refs.map { it.trackCompositeKey }))
                        }
                    )
                }
            })
            put("savedAlbums", JSONArray().apply {
                albums.forEach { a ->
                    put(
                        JSONObject().apply {
                            put("compositeKey", a.compositeKey)
                            put("providerId", a.providerId)
                            put("albumId", a.albumId)
                            put("title", a.title)
                            put("artistName", a.artistName)
                            put("artworkUrl", a.artworkUrl ?: "")
                            put("year", a.year ?: "")
                        }
                    )
                }
            })
            put("savedArtists", JSONArray().apply {
                artists.forEach { ar ->
                    put(
                        JSONObject().apply {
                            put("compositeKey", ar.compositeKey)
                            put("providerId", ar.providerId)
                            put("artistId", ar.artistId)
                            put("name", ar.name)
                            put("artworkUrl", ar.artworkUrl ?: "")
                        }
                    )
                }
            })
        }.toString(2)
    }

    suspend fun importBackupJson(json: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(json)
            val now = System.currentTimeMillis()
            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            val tracks = mutableListOf<TrackCacheEntity>()
            for (i in 0 until tracksArr.length()) {
                val o = tracksArr.optJSONObject(i) ?: continue
                tracks.add(
                    TrackCacheEntity(
                        compositeKey = o.optString("compositeKey"),
                        providerId = o.optString("providerId"),
                        externalId = o.optString("externalId"),
                        title = o.optString("title"),
                        artist = o.optString("artist"),
                        artistId = o.optString("artistId").takeIf { it.isNotBlank() },
                        album = o.optString("album").takeIf { it.isNotBlank() },
                        albumId = o.optString("albumId").takeIf { it.isNotBlank() },
                        durationMs = o.optLong("durationMs", 0L),
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        localUri = o.optString("localUri").takeIf { it.isNotBlank() },
                        isExplicit = o.optBoolean("isExplicit", false),
                        releaseYear = o.optString("releaseYear").takeIf { it.isNotBlank() },
                        isrc = null,
                        availability = if (o.optString("providerId") == "local") "LOCAL" else "PLAYABLE",
                        unavailableReason = null,
                        updatedAtEpochMs = now,
                    )
                )
            }
            if (tracks.isNotEmpty()) db.trackCacheDao().upsertAll(tracks)

            val favArr = root.optJSONArray("favorites") ?: JSONArray()
            for (i in 0 until favArr.length()) {
                val o = favArr.optJSONObject(i) ?: continue
                val key = o.optString("key").takeIf { it.isNotBlank() } ?: continue
                db.libraryDao().addFavorite(FavoriteEntity(key, o.optLong("addedAt", now)))
            }

            val plArr = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until plArr.length()) {
                val o = plArr.optJSONObject(i) ?: continue
                val id = db.playlistDao().insertPlaylist(
                    PlaylistEntity(
                        name = o.optString("name").ifBlank { "Restored Playlist" },
                        description = o.optString("description").takeIf { it.isNotBlank() },
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now,
                    )
                )
                val keys = o.optJSONArray("trackKeys") ?: JSONArray()
                val refs = mutableListOf<PlaylistTrackCrossRef>()
                for (j in 0 until keys.length()) {
                    val key = keys.optString(j).takeIf { it.isNotBlank() } ?: continue
                    refs.add(PlaylistTrackCrossRef(id, key, j, now))
                }
                if (refs.isNotEmpty()) db.playlistDao().insertCrossRefs(refs)
            }

            val albArr = root.optJSONArray("savedAlbums") ?: JSONArray()
            for (i in 0 until albArr.length()) {
                val o = albArr.optJSONObject(i) ?: continue
                db.libraryDao().saveAlbum(
                    SavedAlbumEntity(
                        compositeKey = o.optString("compositeKey"),
                        providerId = o.optString("providerId"),
                        albumId = o.optString("albumId"),
                        title = o.optString("title"),
                        artistName = o.optString("artistName"),
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        year = o.optString("year").takeIf { it.isNotBlank() },
                        savedAtEpochMs = now,
                    )
                )
            }

            val artArr = root.optJSONArray("savedArtists") ?: JSONArray()
            for (i in 0 until artArr.length()) {
                val o = artArr.optJSONObject(i) ?: continue
                db.libraryDao().saveArtist(
                    SavedArtistEntity(
                        compositeKey = o.optString("compositeKey"),
                        providerId = o.optString("providerId"),
                        artistId = o.optString("artistId"),
                        name = o.optString("name"),
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        savedAtEpochMs = now,
                    )
                )
            }
            "Restored ${tracks.size} tracks, ${favArr.length()} favorites, and ${plArr.length()} playlists."
        }
    }
}
