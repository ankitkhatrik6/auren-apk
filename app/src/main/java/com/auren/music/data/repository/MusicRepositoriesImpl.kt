package com.auren.music.data.repository

import com.auren.music.data.local.deduplicateTracks
import com.auren.music.data.local.db.FavoriteEntity
import com.auren.music.data.local.db.LibraryDao
import com.auren.music.data.local.db.ListeningHistoryEntity
import com.auren.music.data.local.db.PlaylistDao
import com.auren.music.data.local.db.PlaylistEntity
import com.auren.music.data.local.db.PlaylistTrackCrossRef
import com.auren.music.data.local.db.SavedAlbumEntity
import com.auren.music.data.local.db.SavedArtistEntity
import com.auren.music.data.local.db.SearchHistoryDao
import com.auren.music.data.local.db.SearchHistoryEntity
import com.auren.music.data.local.db.TrackCacheDao
import com.auren.music.data.local.toCacheEntity
import com.auren.music.data.local.toDomain
import com.auren.music.data.provider.ProviderRegistry
import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.BrowseCategory
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.PlaylistDetail
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.ResolvedStream
import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.SearchResultPage
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.MusicDiscoveryRepository
import com.auren.music.domain.repository.MusicMetadataRepository
import com.auren.music.domain.repository.MusicPlaybackRepository
import com.auren.music.domain.repository.MusicPlaylistRepository
import com.auren.music.domain.repository.MusicSearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class MusicSearchRepositoryImpl(
    private val registry: ProviderRegistry,
    private val searchHistoryDao: SearchHistoryDao,
    private val trackCacheDao: TrackCacheDao,
) : MusicSearchRepository {

    override suspend fun search(
        query: String,
        filter: SearchFilter,
        continuation: String?,
        includeLocal: Boolean,
    ): Result<SearchResultPage> = withContext(Dispatchers.IO) {
        val online = registry.require(ProviderId.INNERTUBE).search(query, filter, continuation)
        val local = if (includeLocal && continuation == null) {
            registry.require(ProviderId.LOCAL).search(query, filter, null).getOrNull()
        } else null

        online.map { page ->
            val mergedTracks = ((local?.tracks.orEmpty()) + page.tracks).deduplicateTracks()
            if (mergedTracks.isNotEmpty()) {
                trackCacheDao.upsertAll(mergedTracks.map { it.toCacheEntity() })
            }
            page.copy(
                tracks = mergedTracks,
                artists = (local?.artists.orEmpty() + page.artists).distinctBy { "${it.providerId}:${it.id}" },
                albums = (local?.albums.orEmpty() + page.albums).distinctBy { "${it.providerId}:${it.id}" },
            )
        }.recoverCatching { err ->
            if (local != null && !local.isEmpty) local else throw err
        }
    }

    override suspend fun suggestions(query: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            val local = registry.require(ProviderId.LOCAL).getSearchSuggestions(query).getOrDefault(emptyList())
            val remote = registry.require(ProviderId.INNERTUBE).getSearchSuggestions(query).getOrDefault(emptyList())
            Result.success((local + remote).distinct().take(10))
        }

    override fun observeRecentSearches(): Flow<List<String>> = searchHistoryDao.observeRecentQueries()

    override suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            searchHistoryDao.upsert(SearchHistoryEntity(trimmed, System.currentTimeMillis()))
        }
    }

    override suspend fun deleteSearch(query: String) = searchHistoryDao.delete(query)

    override suspend fun clearSearchHistory() = searchHistoryDao.clear()
}

class MusicMetadataRepositoryImpl(
    private val registry: ProviderRegistry,
    private val trackCacheDao: TrackCacheDao,
) : MusicMetadataRepository {

    override suspend fun getArtist(providerId: ProviderId, artistId: String): Result<ArtistDetail> =
        withContext(Dispatchers.IO) {
            registry.require(providerId).getArtist(artistId).onSuccess { detail ->
                if (detail.topTracks.isNotEmpty()) {
                    trackCacheDao.upsertAll(detail.topTracks.map { it.toCacheEntity() })
                }
            }
        }

    override suspend fun getAlbum(providerId: ProviderId, albumId: String): Result<AlbumDetail> =
        withContext(Dispatchers.IO) {
            registry.require(providerId).getAlbum(albumId).onSuccess { detail ->
                if (detail.tracks.isNotEmpty()) {
                    trackCacheDao.upsertAll(detail.tracks.map { it.toCacheEntity() })
                }
            }
        }

    override suspend fun getPlaylist(providerId: ProviderId, playlistId: String): Result<PlaylistDetail> =
        withContext(Dispatchers.IO) {
            registry.require(providerId).getPlaylist(playlistId).onSuccess { detail ->
                if (detail.tracks.isNotEmpty()) {
                    trackCacheDao.upsertAll(detail.tracks.map { it.toCacheEntity() })
                }
            }
        }

    override suspend fun getRelatedTracks(track: Track): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            registry.require(track.providerId).getRelatedTracks(track).onSuccess { tracks ->
                if (tracks.isNotEmpty()) trackCacheDao.upsertAll(tracks.map { it.toCacheEntity() })
            }
        }
}

class MusicPlaybackRepositoryImpl(
    private val registry: ProviderRegistry,
) : MusicPlaybackRepository {
    override suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream =
        registry.require(track.providerId).resolveStream(track, preferHighQuality)
}

class MusicDiscoveryRepositoryImpl(
    private val registry: ProviderRegistry,
    private val libraryDao: LibraryDao,
    private val trackCacheDao: TrackCacheDao,
    private val diskCache: com.auren.music.data.local.HomeFeedDiskCache? = null,
) : MusicDiscoveryRepository {

    @Volatile
    private var cachedHome: List<HomeSection> = emptyList()

    private val cacheWriteScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    override fun observeHomeFeed(forceRefresh: Boolean): Flow<com.auren.music.domain.repository.HomeFeedSnapshot> =
        kotlinx.coroutines.flow.flow {
            // Phase 0: Emit memory or disk snapshot with ZERO database/MediaStore wait
            val warmRemote = if (cachedHome.isNotEmpty()) {
                cachedHome
            } else {
                diskCache?.read().orEmpty().also { loaded ->
                    if (loaded.isNotEmpty()) cachedHome = loaded
                }
            }

            if (warmRemote.isNotEmpty()) {
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = warmRemote,
                        isRefreshing = true,
                    )
                )
            }

            // Phase 0b: Merge local history & scanned audio as soon as available
            val baseLocal = runCatching {
                loadLocalAndHistorySections()
            }.getOrDefault(Triple(emptyList(), emptyList(), emptyList()))
            val recentTracks = baseLocal.first
            val recentSection = baseLocal.second
            val localSections = baseLocal.third

            if (warmRemote.isNotEmpty()) {
                if (recentSection.isNotEmpty() || localSections.isNotEmpty()) {
                    emit(
                        com.auren.music.domain.repository.HomeFeedSnapshot(
                            sections = mergeBaseAndRemote(recentSection, warmRemote, localSections),
                            isRefreshing = true,
                        )
                    )
                }
            } else if (recentSection.isNotEmpty() || localSections.isNotEmpty()) {
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = recentSection + localSections,
                        isRefreshing = true,
                    )
                )
            }

            // Phase 1: Fast parallel primary Home + Charts fetch (no slow sequential continuations)
            val innerTube = registry.require(ProviderId.INNERTUBE)
            val remoteResult = innerTube.getHomeSections()
            val addedTitles = HashSet<String>()
            recentSection.forEach { addedTitles.add(it.title.trim().lowercase()) }

            val remoteBuilt = mutableListOf<HomeSection>()
            val phase1TracksToCache = mutableListOf<Track>()
            remoteResult.getOrNull()?.let { remoteSections ->
                remoteSections.forEach { s ->
                    s.items.forEach { item ->
                        if (item is HomeCardItem.TrackItem) phase1TracksToCache.add(item.track)
                    }
                }
                val firstSpotlight = remoteSections.firstOrNull()?.items?.firstOrNull()
                if (firstSpotlight != null && addedTitles.add("featured pick")) {
                    remoteBuilt.add(
                        HomeSection(
                            id = "spotlight_featured",
                            title = "Featured pick",
                            items = listOf(firstSpotlight),
                            isSpotlight = true,
                        )
                    )
                }
                remoteSections.forEach { sec ->
                    if (addedTitles.add(sec.title.trim().lowercase())) {
                        remoteBuilt.add(sec)
                    }
                }
            }

            if (remoteBuilt.isNotEmpty()) {
                cachedHome = remoteBuilt
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = mergeBaseAndRemote(recentSection, remoteBuilt, localSections),
                        isRefreshing = true,
                    )
                )
                // Persist asynchronously so Room & disk I/O never stall Phase 2 or UI updates
                val snapshotForDisk = remoteBuilt.toList()
                val tracksForDb = phase1TracksToCache.toList()
                cacheWriteScope.launch {
                    diskCache?.write(snapshotForDisk)
                    if (tracksForDb.isNotEmpty()) {
                        runCatching { trackCacheDao.upsertAll(tracksForDb.map { it.toCacheEntity() }) }
                    }
                }
            } else if (warmRemote.isEmpty()) {
                val err = remoteResult.exceptionOrNull()?.message
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = recentSection + localSections,
                        isRefreshing = false,
                        errorMessage = err ?: if (recentSection.isEmpty() && localSections.isEmpty()) {
                            "No discovery content returned yet. Connect online or import Local Audio."
                        } else null,
                    )
                )
                return@flow
            }

            // Phase 2: Lightweight background enrichment (capped at 4 fast parallel calls with 5s timeout)
            val seedArtist = recentTracks.firstOrNull()?.artist?.takeIf {
                it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true)
            }
            val extraSpecs = buildList {
                if (seedArtist != null) {
                    add(Triple("history_mix", "Because you listened to $seedArtist", "$seedArtist songs"))
                } else {
                    add(Triple("global_trending", "Trending right now", "Top global hits songs"))
                }
                add(Triple("chill_late_night", "Chill & late night", "Chill vibes late night music"))
                add(Triple("pop_picks", "Pop essentials", "Best pop hits playlist"))
                add(Triple("indie_rock", "Indie & alternative", "Indie rock alternative songs"))
            }

            val fetchedExtras = coroutineScope {
                extraSpecs.mapIndexed { idx, (id, title, query) ->
                    async {
                        val page = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                            innerTube.search(query, SearchFilter.ALL, null).getOrNull()
                        } ?: return@async null
                        val items = buildList {
                            page.tracks.take(10).forEach { add(HomeCardItem.TrackItem(it)) }
                            page.albums.take(4).forEach { add(HomeCardItem.AlbumItem(it)) }
                            page.artists.take(4).forEach { add(HomeCardItem.ArtistItem(it)) }
                        }
                        if (items.isEmpty()) return@async null
                        HomeSection(
                            id = id,
                            title = title,
                            subtitle = when (id) {
                                "history_mix" -> "From your listening history"
                                "global_trending" -> "Charts & popular tracks"
                                "chill_late_night" -> "Mood collection"
                                "pop_picks" -> "Genre spotlight"
                                else -> "Discover more"
                            },
                            items = items,
                            isListStyle = idx == 0,
                        )
                    }
                }.awaitAll().filterNotNull()
            }

            val finalRemote = (remoteBuilt.ifEmpty { warmRemote }).toMutableList()
            val finalTitles = HashSet<String>().apply {
                recentSection.forEach { add(it.title.trim().lowercase()) }
                finalRemote.forEach { add(it.title.trim().lowercase()) }
            }
            fetchedExtras.forEach { sec ->
                if (finalTitles.add(sec.title.trim().lowercase())) {
                    finalRemote.add(sec)
                }
            }

            val discoveredArtists = finalRemote.flatMap { s ->
                s.items.mapNotNull { (it as? HomeCardItem.ArtistItem)?.artist }
            }.distinctBy { "${it.providerId}:${it.id}" }.take(12)
            if (discoveredArtists.isNotEmpty() && finalTitles.add("recommended artists")) {
                finalRemote.add(
                    HomeSection(
                        id = "recommended_artists",
                        title = "Recommended artists",
                        subtitle = "Explore creators from your feed",
                        items = discoveredArtists.map { HomeCardItem.ArtistItem(it) },
                    )
                )
            }

            if (finalRemote.isNotEmpty()) {
                cachedHome = finalRemote
            }

            emit(
                com.auren.music.domain.repository.HomeFeedSnapshot(
                    sections = mergeBaseAndRemote(recentSection, finalRemote, localSections),
                    isRefreshing = false,
                )
            )

            if (finalRemote.isNotEmpty()) {
                val snapshotForDisk = finalRemote.toList()
                val tracksForDb = fetchedExtras.flatMap { s ->
                    s.items.mapNotNull { (it as? HomeCardItem.TrackItem)?.track }
                }
                cacheWriteScope.launch {
                    diskCache?.write(snapshotForDisk)
                    if (tracksForDb.isNotEmpty()) {
                        runCatching { trackCacheDao.upsertAll(tracksForDb.map { it.toCacheEntity() }) }
                    }
                }
            }
        }.flowOn(Dispatchers.IO)

    override suspend fun loadHomeFeed(forceRefresh: Boolean): Result<List<HomeSection>> =
        withContext(Dispatchers.IO) {
            var latest: com.auren.music.domain.repository.HomeFeedSnapshot? = null
            observeHomeFeed(forceRefresh).collect { snap ->
                latest = snap
            }
            val finalSnap = latest
            if (finalSnap != null && finalSnap.sections.isNotEmpty()) {
                Result.success(finalSnap.sections)
            } else {
                finalSnap?.errorMessage?.let { Result.failure(IllegalStateException(it)) }
                    ?: Result.success(emptyList())
            }
        }

    private suspend fun loadLocalAndHistorySections(): Triple<List<Track>, List<HomeSection>, List<HomeSection>> {
        val recent = runCatching {
            libraryDao.observeRecentlyPlayed(12).first().map { it.toDomain() }
        }.getOrDefault(emptyList())
        val recentSection = if (recent.isNotEmpty()) {
            listOf(
                HomeSection(
                    id = "recently_played",
                    title = "Recently played",
                    subtitle = "Pick up where you left off",
                    items = recent.map { HomeCardItem.TrackItem(it) },
                )
            )
        } else emptyList()
        val localSections = registry.require(ProviderId.LOCAL).getHomeSections().getOrDefault(emptyList())
        return Triple(recent, recentSection, localSections)
    }

    private fun mergeBaseAndRemote(
        recentSection: List<HomeSection>,
        remoteSections: List<HomeSection>,
        localSections: List<HomeSection>,
    ): List<HomeSection> {
        val out = ArrayList<HomeSection>(recentSection.size + remoteSections.size + localSections.size)
        val seenIds = HashSet<String>()
        (recentSection + remoteSections + localSections).forEach { sec ->
            if (seenIds.add(sec.id)) out.add(sec)
        }
        return out
    }

    override suspend fun loadCategoryTracks(category: BrowseCategory): Result<SearchResultPage> =
        withContext(Dispatchers.IO) {
            registry.require(ProviderId.INNERTUBE).search(category.query, SearchFilter.ALL, null)
                .onSuccess { page ->
                    if (page.tracks.isNotEmpty()) {
                        trackCacheDao.upsertAll(page.tracks.map { it.toCacheEntity() })
                    }
                }
        }
}

class MusicPlaylistRepositoryImpl(
    private val playlistDao: PlaylistDao,
    private val trackCacheDao: TrackCacheDao,
) : MusicPlaylistRepository {

    override fun observeUserPlaylists(): Flow<List<PlaylistSummary>> =
        playlistDao.observePlaylists().map { playlists ->
            playlists.map { entity ->
                PlaylistSummary(
                    id = entity.id.toString(),
                    providerId = ProviderId.LOCAL,
                    name = entity.name,
                    description = entity.description,
                    creator = "You",
                    artworkUrl = entity.artworkUrl,
                    trackCount = playlistDao.getTrackCount(entity.id),
                    isLocalUserPlaylist = true,
                )
            }
        }

    override fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        playlistDao.observePlaylistTracks(playlistId).map { list -> list.map { it.toDomain() } }

    override suspend fun createPlaylist(name: String, description: String?): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim().ifEmpty { "New Playlist" },
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                artworkUrl = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
        )
    }

    override suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            playlistDao.renamePlaylist(playlistId, clean, System.currentTimeMillis())
        }
    }

    override suspend fun updatePlaylistArtwork(playlistId: Long, artworkUrl: String?) {
        playlistDao.updateArtwork(playlistId, artworkUrl, System.currentTimeMillis())
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deleteAllTracksFromPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        val now = System.currentTimeMillis()
        trackCacheDao.upsert(track.toCacheEntity(now))
        val currentCount = playlistDao.getTrackCount(playlistId)
        playlistDao.insertCrossRef(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackCompositeKey = track.compositeKey,
                position = currentCount,
                addedAtEpochMs = now,
            )
        )
        if (playlistDao.getPlaylistById(playlistId)?.artworkUrl.isNullOrBlank() && !track.artworkUrl.isNullOrBlank()) {
            playlistDao.updateArtwork(playlistId, track.artworkUrl, now)
        }
    }

    override suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val now = System.currentTimeMillis()
        trackCacheDao.upsertAll(tracks.map { it.toCacheEntity(now) })
        var pos = playlistDao.getTrackCount(playlistId)
        val refs = tracks.distinctBy { it.compositeKey }.map { track ->
            PlaylistTrackCrossRef(playlistId, track.compositeKey, pos++, now)
        }
        playlistDao.insertCrossRefs(refs)
        val firstArt = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
        if (firstArt != null && playlistDao.getPlaylistById(playlistId)?.artworkUrl.isNullOrBlank()) {
            playlistDao.updateArtwork(playlistId, firstArt, now)
        }
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackCompositeKey: String) {
        playlistDao.removeTrack(playlistId, trackCompositeKey)
    }

    override suspend fun reorderPlaylistTracks(playlistId: Long, orderedKeys: List<String>) {
        playlistDao.replaceOrder(playlistId, orderedKeys, System.currentTimeMillis())
    }

    override suspend fun saveQueueAsPlaylist(name: String, tracks: List<Track>): Long {
        val id = createPlaylist(name, "Saved from playback queue")
        addTracksToPlaylist(id, tracks)
        return id
    }

    override suspend fun exportPlaylistJson(playlistId: Long): String = withContext(Dispatchers.IO) {
        val entity = playlistDao.getPlaylistById(playlistId)
            ?: error("Playlist not found")
        val tracks = playlistDao.getPlaylistTracks(playlistId).map { it.toDomain() }
        JSONObject().apply {
            put("schema", "auren.playlist.v1")
            put("name", entity.name)
            put("description", entity.description ?: "")
            put(
                "tracks",
                JSONArray().apply {
                    tracks.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("providerId", t.providerId.key)
                                put("externalId", t.externalId)
                                put("title", t.title)
                                put("artist", t.artist)
                                put("album", t.album ?: "")
                                put("durationMs", t.durationMs)
                                put("artworkUrl", t.artworkUrl ?: "")
                                put("localUri", t.localUri ?: "")
                            }
                        )
                    }
                }
            )
        }.toString(2)
    }

    override suspend fun importPlaylistJson(json: String): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(json)
            val name = root.optString("name").ifBlank { "Imported Playlist" }
            val desc = root.optString("description").takeIf { it.isNotBlank() }
            val arr = root.optJSONArray("tracks") ?: JSONArray()
            val tracks = mutableListOf<Track>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val extId = obj.optString("externalId").takeIf { it.isNotBlank() } ?: continue
                val prov = ProviderId.fromKey(obj.optString("providerId"))
                tracks.add(
                    Track(
                        id = extId,
                        providerId = prov,
                        externalId = extId,
                        title = obj.optString("title").ifBlank { "Untitled" },
                        artist = obj.optString("artist").ifBlank { "Unknown Artist" },
                        album = obj.optString("album").takeIf { it.isNotBlank() },
                        durationMs = obj.optLong("durationMs", 0L),
                        artworkUrl = obj.optString("artworkUrl").takeIf { it.isNotBlank() },
                        localUri = obj.optString("localUri").takeIf { it.isNotBlank() },
                    )
                )
            }
            val id = createPlaylist(name, desc)
            addTracksToPlaylist(id, tracks)
            id
        }
    }
}

class LibraryActionsRepository(
    private val libraryDao: LibraryDao,
    private val trackCacheDao: TrackCacheDao,
) {
    val favorites: Flow<List<Track>> = libraryDao.observeFavorites().map { l -> l.map { it.toDomain() } }
    val favoriteKeys: Flow<Set<String>> = libraryDao.observeFavoriteKeys().map { it.toSet() }
    val savedAlbums: Flow<List<AlbumRef>> = libraryDao.observeSavedAlbums().map { l -> l.map { it.toDomain() } }
    val savedArtists: Flow<List<ArtistRef>> = libraryDao.observeSavedArtists().map { l -> l.map { it.toDomain() } }
    val recentlyPlayed: Flow<List<Track>> = libraryDao.observeRecentlyPlayed(40).map { l -> l.map { it.toDomain() } }
    val listeningHistory: Flow<List<Track>> = libraryDao.observeListeningHistory(100).map { l -> l.map { it.toDomain() } }
    val historyTimeline: Flow<List<com.auren.music.domain.model.HistoryTimelineEntry>> =
        libraryDao.observeHistoryTimeline(200).map { rows ->
            rows.map { row ->
                com.auren.music.domain.model.HistoryTimelineEntry(
                    historyId = row.historyId,
                    track = row.track.toDomain(),
                    playedAtEpochMs = row.playedAtEpochMs,
                    listenDurationMs = row.listenDurationMs,
                )
            }
        }

    suspend fun toggleFavorite(track: Track): Boolean {
        trackCacheDao.upsert(track.toCacheEntity())
        val isFav = libraryDao.isFavorite(track.compositeKey)
        if (isFav) {
            libraryDao.removeFavorite(track.compositeKey)
            return false
        } else {
            libraryDao.addFavorite(FavoriteEntity(track.compositeKey, System.currentTimeMillis()))
            return true
        }
    }

    suspend fun toggleSaveAlbum(album: AlbumRef): Boolean {
        val key = "${album.providerId.key}:${album.id}"
        val existing = libraryDao.getAllSavedAlbums().any { it.compositeKey == key }
        if (existing) {
            libraryDao.removeSavedAlbum(key)
            return false
        }
        libraryDao.saveAlbum(
            SavedAlbumEntity(
                compositeKey = key,
                providerId = album.providerId.key,
                albumId = album.id,
                title = album.title,
                artistName = album.artistName,
                artworkUrl = album.artworkUrl,
                year = album.year,
                savedAtEpochMs = System.currentTimeMillis(),
            )
        )
        return true
    }

    suspend fun toggleSaveArtist(artist: ArtistRef): Boolean {
        val key = "${artist.providerId.key}:${artist.id}"
        val existing = libraryDao.getAllSavedArtists().any { it.compositeKey == key }
        if (existing) {
            libraryDao.removeSavedArtist(key)
            return false
        }
        libraryDao.saveArtist(
            SavedArtistEntity(
                compositeKey = key,
                providerId = artist.providerId.key,
                artistId = artist.id,
                name = artist.name,
                artworkUrl = artist.artworkUrl,
                savedAtEpochMs = System.currentTimeMillis(),
            )
        )
        return true
    }

    suspend fun recordPlay(track: Track, listenDurationMs: Long = 0L) {
        val now = System.currentTimeMillis()
        trackCacheDao.upsert(track.toCacheEntity(now))
        libraryDao.insertHistory(
            ListeningHistoryEntity(
                trackCompositeKey = track.compositeKey,
                playedAtEpochMs = now,
                listenDurationMs = listenDurationMs,
            )
        )
    }

    suspend fun deleteHistoryEntry(historyId: Long) = libraryDao.deleteHistoryEntry(historyId)

    suspend fun clearHistory() = libraryDao.clearHistory()
}
