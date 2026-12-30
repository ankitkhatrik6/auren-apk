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
    private val downloadDao: com.auren.music.data.local.db.DownloadDao? = null,
) : MusicPlaybackRepository {
    override suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream {
        // Offline-first: play verified downloaded audio directly from app-private storage (zero network calls).
        val completed = downloadDao?.getCompletedDownload(track.compositeKey)
        if (completed != null && !completed.localFilePath.isNullOrBlank()) {
            val file = java.io.File(completed.localFilePath)
            if (file.exists() && file.length() > 0L) {
                return ResolvedStream.Direct(
                    uri = android.net.Uri.fromFile(file).toString(),
                    mimeType = completed.mimeType,
                    expiresAtEpochMs = Long.MAX_VALUE,
                )
            }
        }
        return registry.require(track.providerId).resolveStream(track, preferHighQuality)
    }

    override fun invalidateStream(track: Track) {
        registry.require(track.providerId).invalidateStream(track)
    }
}

class MusicDiscoveryRepositoryImpl(
    private val registry: ProviderRegistry,
    private val libraryDao: LibraryDao,
    private val trackCacheDao: TrackCacheDao,
    private val diskCache: com.auren.music.data.local.HomeFeedDiskCache? = null,
) : MusicDiscoveryRepository {

    @Volatile
    private var cachedHome: List<HomeSection> = emptyList()

    private val refreshCounter = java.util.concurrent.atomic.AtomicInteger(0)

    private val cacheWriteScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    override fun observeHomeFeed(forceRefresh: Boolean): Flow<com.auren.music.domain.repository.HomeFeedSnapshot> =
        kotlinx.coroutines.flow.flow {
            val generation = if (forceRefresh) refreshCounter.incrementAndGet() else refreshCounter.get()

            // Phase 0: Emit memory or disk snapshot instantly on cold start (never stale-lock on forceRefresh)
            val warmRemote = if (cachedHome.isNotEmpty()) {
                cachedHome
            } else {
                diskCache?.read().orEmpty().also { loaded ->
                    if (loaded.isNotEmpty()) cachedHome = loaded
                }
            }

            if (warmRemote.isNotEmpty() && !forceRefresh) {
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = warmRemote,
                        isRefreshing = true,
                    )
                )
            }

            // Phase 0b: Load history & favorites seeds (strictly NO Local Audio injected into Home)
            val (recentTracks, favoriteTracks, recentSection) = runCatching {
                loadHistoryAndSeeds()
            }.getOrDefault(Triple(emptyList(), emptyList(), emptyList()))

            if (warmRemote.isNotEmpty() && recentSection.isNotEmpty() && !forceRefresh) {
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = mergeBaseAndRemote(recentSection, warmRemote),
                        isRefreshing = true,
                    )
                )
            } else if (recentSection.isNotEmpty() && warmRemote.isEmpty()) {
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = recentSection,
                        isRefreshing = true,
                    )
                )
            }

            // Phase 1: Parallel primary Home + Charts fetch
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
                val spotlightPool = remoteSections.flatMap { it.items }.filterIsInstance<HomeCardItem.TrackItem>()
                val pickedSpotlight = if (spotlightPool.isNotEmpty()) {
                    spotlightPool[generation % spotlightPool.size]
                } else {
                    remoteSections.firstOrNull()?.items?.firstOrNull()
                }
                if (pickedSpotlight != null && addedTitles.add("featured pick")) {
                    remoteBuilt.add(
                        HomeSection(
                            id = "spotlight_featured",
                            title = "Featured pick",
                            items = listOf(pickedSpotlight),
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

            if (remoteBuilt.isNotEmpty() && !forceRefresh) {
                cachedHome = remoteBuilt
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = mergeBaseAndRemote(recentSection, remoteBuilt),
                        isRefreshing = true,
                    )
                )
                val snapshotForDisk = remoteBuilt.toList()
                val tracksForDb = phase1TracksToCache.toList()
                cacheWriteScope.launch {
                    diskCache?.write(snapshotForDisk)
                    if (tracksForDb.isNotEmpty()) {
                        runCatching { trackCacheDao.upsertAll(tracksForDb.map { it.toCacheEntity() }) }
                    }
                }
            } else if (remoteBuilt.isEmpty() && warmRemote.isEmpty()) {
                val err = remoteResult.exceptionOrNull()?.message
                emit(
                    com.auren.music.domain.repository.HomeFeedSnapshot(
                        sections = recentSection,
                        isRefreshing = false,
                        errorMessage = err ?: if (recentSection.isEmpty()) {
                            "Unable to load discovery feed right now. Pull down to retry."
                        } else null,
                    )
                )
                return@flow
            }

            // Phase 2: Dynamic rotating enrichment — New Releases + True Related-Artist Shelves + Mood Mixes
            val seedCandidates = SimilarArtistRecommendationBuilder.extractSeedArtists(recentTracks + favoriteTracks)

            val moodPool = listOf(
                Triple("mood_chill", "Chill & late night", "chill late night music"),
                Triple("mood_electronic", "Electronic & nocturnal", "electronic synthwave night mix"),
                Triple("mood_hiphop", "Hip-hop & R&B", "new hip hop r&b songs"),
                Triple("mood_indie", "Indie & alternative", "indie alternative hits"),
                Triple("mood_pop", "Pop essentials", "top pop songs 2026"),
                Triple("mood_soul", "Soul & jazz", "modern soul smooth jazz"),
                Triple("mood_focus", "Focus & instrumental", "deep focus instrumental beats"),
                Triple("mood_workout", "Workout energy", "high energy workout music"),
                Triple("mood_acoustic", "Acoustic & stripped", "acoustic stripped sessions"),
                Triple("mood_trending", "Global trending", "trending global music hits"),
            )

            val newReleaseQueries = listOf(
                "new music releases 2026 albums singles",
                "latest albums singles 2026",
                "fresh music releases this week",
            )

            val pickedSeeds = buildList {
                if (seedCandidates.isNotEmpty()) {
                    add(seedCandidates[generation % seedCandidates.size] to ("similar_artist_primary" to "Similar to"))
                }
                if (seedCandidates.size >= 2) {
                    add(seedCandidates[(generation + 1) % seedCandidates.size] to ("similar_artist_secondary" to "More like"))
                }
            }

            val searchExtraSpecs = buildList<Triple<String, String, Pair<String, String>>> {
                val nrQuery = newReleaseQueries[generation % newReleaseQueries.size]
                add(Triple("new_releases_dynamic", "New releases", nrQuery to "Fresh albums & singles"))

                val targetMoodCount = if (pickedSeeds.size >= 2) 2 else 3
                val startIdx = (generation * 2) % moodPool.size
                for (offset in 0 until targetMoodCount) {
                    val (id, title, q) = moodPool[(startIdx + offset * 3) % moodPool.size]
                    add(Triple("${id}_$generation", title, q to "Curated mix for right now"))
                }
            }

            val (similarSections, fetchedSearchExtras) = coroutineScope {
                val similarDeferred = pickedSeeds.map { (seed, idAndPrefix) ->
                    val (sectionId, prefix) = idAndPrefix
                    async {
                        buildSimilarArtistSection(
                            innerTube = innerTube,
                            sectionId = sectionId,
                            title = "$prefix ${seed.name}",
                            subtitle = if (prefix == "Similar to") {
                                "Songs, albums & artists based on your listening"
                            } else {
                                "Fresh picks inspired by your favorites"
                            },
                            seed = seed,
                        )
                    }
                }
                val searchDeferred = searchExtraSpecs.map { (id, title, queryAndSub) ->
                    val (query, subtitle) = queryAndSub
                    async {
                        val page = kotlinx.coroutines.withTimeoutOrNull(5_500L) {
                            innerTube.search(query, SearchFilter.ALL, null).getOrNull()
                        } ?: return@async null
                        val isNewReleases = id == "new_releases_dynamic"
                        val items = buildList {
                            if (isNewReleases) {
                                page.albums.take(10).forEach { add(HomeCardItem.AlbumItem(it)) }
                                page.tracks.take(6).forEach { add(HomeCardItem.TrackItem(it)) }
                            } else {
                                page.tracks.take(10).forEach { add(HomeCardItem.TrackItem(it)) }
                                page.albums.take(4).forEach { add(HomeCardItem.AlbumItem(it)) }
                                page.artists.take(3).forEach { add(HomeCardItem.ArtistItem(it)) }
                            }
                        }
                        if (items.isEmpty()) return@async null
                        HomeSection(
                            id = id,
                            title = title,
                            subtitle = subtitle,
                            items = items,
                            isListStyle = false,
                        )
                    }
                }
                similarDeferred.awaitAll().filterNotNull() to searchDeferred.awaitAll().filterNotNull()
            }

            val supersededSeeds = pickedSeeds
                .map { SimilarArtistRecommendationBuilder.normalizeArtistName(it.first.name) }
                .toSet()

            // Place New Releases & balanced Similar/More Like carousels prominently beneath Spotlight
            val finalRemote = mutableListOf<HomeSection>()
            val finalTitles = HashSet<String>()
            recentSection.forEach { finalTitles.add(it.title.trim().lowercase()) }

            val baseRemote = remoteBuilt.ifEmpty { warmRemote }
            val spotlight = baseRemote.firstOrNull { it.isSpotlight }
            if (spotlight != null && finalTitles.add(spotlight.title.trim().lowercase())) {
                finalRemote.add(spotlight)
            }
            // Order: New releases first (if present), then true Similar/More like shelves, then mood mixes
            fetchedSearchExtras.firstOrNull { it.id == "new_releases_dynamic" }?.let { nr ->
                if (finalTitles.add(nr.title.trim().lowercase())) {
                    finalRemote.add(nr)
                }
            }
            similarSections.forEach { sec ->
                if (finalTitles.add(sec.title.trim().lowercase())) {
                    finalRemote.add(sec)
                }
            }
            fetchedSearchExtras.filterNot { it.id == "new_releases_dynamic" }.forEach { sec ->
                if (finalTitles.add(sec.title.trim().lowercase())) {
                    finalRemote.add(sec)
                }
            }
            baseRemote.filterNot { it.isSpotlight }.forEach { rawSec ->
                val cleanSec = SimilarArtistRecommendationBuilder.sanitizeUpstreamSection(rawSec, supersededSeeds)
                    ?: return@forEach
                if (finalTitles.add(cleanSec.title.trim().lowercase())) {
                    finalRemote.add(cleanSec)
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
                    sections = mergeBaseAndRemote(recentSection, finalRemote),
                    isRefreshing = false,
                )
            )

            if (finalRemote.isNotEmpty()) {
                val snapshotForDisk = finalRemote.toList()
                val tracksForDb = (similarSections + fetchedSearchExtras).flatMap { s ->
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

    private suspend fun buildSimilarArtistSection(
        innerTube: com.auren.music.domain.repository.MusicProvider,
        sectionId: String,
        title: String,
        subtitle: String,
        seed: SeedArtistCandidate,
    ): HomeSection? {
        // 1. Resolve the seed artist's real catalog ID (stored ID first, else strict artist-only search)
        val resolvedId = seed.artistId?.takeIf { it.isNotBlank() && it != "unknown" }
            ?: resolveArtistIdByName(innerTube, seed.name)

        var seedDetail = resolvedId?.let { id ->
            kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                innerTube.getArtist(id).getOrNull()
            }
        }
        var effectiveSeedId = resolvedId

        // If stored ID yielded no related artists, try resolving strictly by artist name
        if (seedDetail == null || seedDetail.relatedArtists.isEmpty()) {
            val searchedId = resolveArtistIdByName(innerTube, seed.name)
            if (searchedId != null && searchedId != resolvedId) {
                val retryDetail = kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                    innerTube.getArtist(searchedId).getOrNull()
                }
                if (retryDetail != null) {
                    seedDetail = retryDetail
                    effectiveSeedId = searchedId
                }
            }
        }

        // 2. Gather real related artists excluding the seed completely
        val relatedArtists = seedDetail?.relatedArtists.orEmpty()
            .filterNot { SimilarArtistRecommendationBuilder.isSeedArtist(it, seed.name, effectiveSeedId) }
            .distinctBy { "${it.providerId}:${it.id}" }
            .take(5)

        // 3. Concurrently pull top songs & albums from the top 4 genuine related artists
        val relatedDetails = coroutineScope {
            relatedArtists.take(4).map { rel ->
                async {
                    kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                        innerTube.getArtist(rel.id).getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val gatheredTracks = mutableListOf<Track>()
        val gatheredAlbums = mutableListOf<com.auren.music.domain.model.AlbumRef>()
        // Round-robin across related artists so no single artist dominates the shelf
        val maxTopTracks = relatedDetails.maxOfOrNull { it.topTracks.size } ?: 0
        for (idx in 0 until maxTopTracks.coerceAtMost(3)) {
            relatedDetails.forEach { detail ->
                detail.topTracks.getOrNull(idx)?.let { gatheredTracks.add(it) }
            }
        }
        val maxAlbums = relatedDetails.maxOfOrNull { (it.albums + it.singles).size } ?: 0
        for (idx in 0 until maxAlbums.coerceAtMost(2)) {
            relatedDetails.forEach { detail ->
                (detail.albums + detail.singles).getOrNull(idx)?.let { gatheredAlbums.add(it) }
            }
        }

        // 4. Sparse graph fallback: use /next track radio strictly filtered to exclude the seed artist
        val sampleTrack = seed.sampleTrack ?: seedDetail?.topTracks?.firstOrNull()
        if (gatheredTracks.size < 4 && sampleTrack != null) {
            val radioTracks = kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                innerTube.getRelatedTracks(sampleTrack).getOrNull()
            }.orEmpty()
            gatheredTracks.addAll(radioTracks)
        }

        val mixedItems = SimilarArtistRecommendationBuilder.buildBalancedMix(
            seedArtistName = seed.name,
            seedArtistId = effectiveSeedId,
            tracks = gatheredTracks,
            albums = gatheredAlbums,
            artists = relatedArtists,
            maxTracks = 8,
            maxAlbums = 4,
            maxArtists = 4,
        )
        if (mixedItems.isEmpty()) return null
        // Never emit an artist-only fallback shelf on Home
        if (mixedItems.all { it is HomeCardItem.ArtistItem }) return null

        return HomeSection(
            id = sectionId,
            title = title,
            subtitle = subtitle,
            items = mixedItems,
            isListStyle = false,
        )
    }

    private suspend fun resolveArtistIdByName(
        innerTube: com.auren.music.domain.repository.MusicProvider,
        artistName: String,
    ): String? {
        val page = kotlinx.coroutines.withTimeoutOrNull(4_000L) {
            innerTube.search(artistName, SearchFilter.ARTISTS, null).getOrNull()
        } ?: return null
        val targetNorm = SimilarArtistRecommendationBuilder.normalizeArtistName(artistName)
        return page.artists.firstOrNull {
            SimilarArtistRecommendationBuilder.normalizeArtistName(it.name) == targetNorm
        }?.id ?: page.artists.firstOrNull {
            SimilarArtistRecommendationBuilder.matchesArtistCredit(it.name, artistName)
        }?.id
    }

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

    private suspend fun loadHistoryAndSeeds(): Triple<List<Track>, List<Track>, List<HomeSection>> {
        val recent = runCatching {
            libraryDao.observeRecentlyPlayed(16).first().map { it.toDomain() }
        }.getOrDefault(emptyList())
        val favorites = runCatching {
            libraryDao.observeFavorites().first().map { it.toDomain() }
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
        return Triple(recent, favorites, recentSection)
    }

    private fun mergeBaseAndRemote(
        recentSection: List<HomeSection>,
        remoteSections: List<HomeSection>,
    ): List<HomeSection> {
        val out = ArrayList<HomeSection>(recentSection.size + remoteSections.size)
        val seenIds = HashSet<String>()
        (remoteSections + recentSection).forEach { sec ->
            if (sec.id != "local_library" && !sec.id.startsWith("local_") && seenIds.add(sec.id)) {
                out.add(sec)
            }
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
    private val playlistCoverManager: com.auren.music.data.local.PlaylistCoverManager? = null,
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

    override suspend fun refreshAutoPlaylistCover(playlistId: Long) {
        val entity = playlistDao.getPlaylistById(playlistId) ?: return
        val orderedTracks = playlistDao.getPlaylistTracksByAddedOrder(playlistId)
        val artUrls = orderedTracks.mapNotNull { it.artworkUrl }.filter { it.isNotBlank() }
        val action = com.auren.music.data.local.PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = entity.artworkUrl,
            orderedAddedArtworkUrls = artUrls,
        )
        val now = System.currentTimeMillis()
        when (action) {
            com.auren.music.data.local.AutoCoverAction.KeepCustom -> Unit
            com.auren.music.data.local.AutoCoverAction.UseDefaultAuren -> {
                playlistCoverManager?.cleanupAutoCollages(playlistId)
                if (entity.artworkUrl != null) {
                    playlistDao.updateArtwork(playlistId, null, now)
                }
            }
            is com.auren.music.data.local.AutoCoverAction.UseSingleTrackCover -> {
                playlistCoverManager?.cleanupAutoCollages(playlistId)
                if (entity.artworkUrl != action.url) {
                    playlistDao.updateArtwork(playlistId, action.url, now)
                }
            }
            is com.auren.music.data.local.AutoCoverAction.UseFourTrackCollage -> {
                val manager = playlistCoverManager
                if (manager == null) {
                    val fallback = action.firstFourUrls.first()
                    if (entity.artworkUrl != fallback) {
                        playlistDao.updateArtwork(playlistId, fallback, now)
                    }
                    return
                }
                val existing = manager.hasExistingCollageFile(playlistId, action.signature)
                if (existing != null) {
                    if (entity.artworkUrl != existing) {
                        playlistDao.updateArtwork(playlistId, existing, now)
                    }
                    return
                }
                manager.generateFourCoverCollage(playlistId, action.firstFourUrls, signatureOverride = action.signature)
                    .onSuccess { collageUri ->
                        playlistDao.updateArtwork(playlistId, collageUri, System.currentTimeMillis())
                    }
                    .onFailure {
                        val fallback = action.firstFourUrls.first()
                        if (entity.artworkUrl.isNullOrBlank()) {
                            playlistDao.updateArtwork(playlistId, fallback, System.currentTimeMillis())
                        }
                    }
            }
        }
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deleteAllTracksFromPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
        playlistCoverManager?.cleanupAutoCollages(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        val now = System.currentTimeMillis()
        trackCacheDao.upsert(track.toCacheEntity(now))
        val existingRefs = playlistDao.getCrossRefsForPlaylist(playlistId)
        if (existingRefs.any { it.trackCompositeKey == track.compositeKey }) {
            refreshAutoPlaylistCover(playlistId)
            return
        }
        val nextPos = (existingRefs.maxOfOrNull { it.position } ?: -1) + 1
        playlistDao.insertCrossRef(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackCompositeKey = track.compositeKey,
                position = nextPos,
                addedAtEpochMs = now,
            )
        )
        refreshAutoPlaylistCover(playlistId)
    }

    override suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val now = System.currentTimeMillis()
        trackCacheDao.upsertAll(tracks.map { it.toCacheEntity(now) })
        val existingRefs = playlistDao.getCrossRefsForPlaylist(playlistId)
        val existingKeys = existingRefs.map { it.trackCompositeKey }.toSet()
        var pos = (existingRefs.maxOfOrNull { it.position } ?: -1) + 1
        val refs = tracks
            .distinctBy { it.compositeKey }
            .filterNot { it.compositeKey in existingKeys }
            .mapIndexed { idx, track ->
                PlaylistTrackCrossRef(playlistId, track.compositeKey, pos++, now + idx)
            }
        if (refs.isNotEmpty()) {
            playlistDao.insertCrossRefs(refs)
        }
        refreshAutoPlaylistCover(playlistId)
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackCompositeKey: String) {
        playlistDao.removeTrack(playlistId, trackCompositeKey)
        refreshAutoPlaylistCover(playlistId)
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
