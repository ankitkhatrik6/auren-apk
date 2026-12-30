package com.auren.music.di

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.auren.music.data.local.BackupManager
import com.auren.music.data.local.db.AurenDatabase
import com.auren.music.data.local.prefs.AurenSettingsStore
import com.auren.music.data.lyrics.KugouLyricsProvider
import com.auren.music.data.lyrics.LrcLibProvider
import com.auren.music.data.lyrics.LyricsEngine
import com.auren.music.data.provider.ProviderRegistry
import com.auren.music.data.provider.innertube.InnerTubeProvider
import com.auren.music.data.provider.local.LocalAudioProvider
import com.auren.music.data.repository.AuthorizedDownloadRepository
import com.auren.music.data.repository.LibraryActionsRepository
import com.auren.music.data.repository.MusicDiscoveryRepositoryImpl
import com.auren.music.data.repository.MusicMetadataRepositoryImpl
import com.auren.music.data.repository.MusicPlaybackRepositoryImpl
import com.auren.music.data.repository.MusicPlaylistRepositoryImpl
import com.auren.music.data.repository.MusicSearchRepositoryImpl
import com.auren.music.data.theme.ArtworkPaletteExtractor
import com.auren.music.domain.repository.DownloadRepository
import com.auren.music.domain.repository.MusicDiscoveryRepository
import com.auren.music.domain.repository.MusicMetadataRepository
import com.auren.music.domain.repository.MusicPlaybackRepository
import com.auren.music.domain.repository.MusicPlaylistRepository
import com.auren.music.domain.repository.MusicSearchRepository
import com.auren.music.playback.AurenPlayerController
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import io.ktor.client.HttpClient as KtorHttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit

/**
 * Lightweight constructor-injected application container.
 * Keeps Gradle builds fast on low-resource hardware without reflection/DI codegen overhead.
 */
class AurenAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val httpClient: OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(okhttp3.ConnectionPool(12, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** Shared InnerTubeX client keeps its connection pool, visitor data and player caches warm. */
    private val innerTubeHttpClient: KtorHttpClient by lazy { KtorHttpClient(OkHttp) }

    /** Dedicated high-concurrency client isolated from API, lyrics, and audio streaming sockets. */
    private val imageHttpClient: OkHttpClient by lazy {
        val imageDispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 24
        }
        OkHttpClient.Builder()
            .dispatcher(imageDispatcher)
            .connectionPool(okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
                    )
                    .header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    private val networkOnlyFadeFactory = coil.transition.Transition.Factory { target, result ->
        if (result is coil.request.SuccessResult && result.dataSource == coil.decode.DataSource.NETWORK) {
            coil.transition.CrossfadeTransition(target, result, durationMillis = 160, preferExactIntrinsicSize = false)
        } else {
            coil.transition.Transition.Factory.NONE.create(target, result)
        }
    }

    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(appContext)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(appContext.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(180L * 1024L * 1024L)
                    .build()
            }
            .transitionFactory(networkOnlyFadeFactory)
            .respectCacheHeaders(false)
            .allowHardware(true)
            .build()
    }

    private val prefetchedArtworkUrls = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Warms top Home covers (thumbnails + spotlight hero) into memory/disk cache during splash. */
    fun prefetchTopFeedCovers(sections: List<com.auren.music.domain.model.HomeSection>, maxThumbs: Int = 18) {
        if (sections.isEmpty()) return
        val heroUrl = sections.firstOrNull { it.isSpotlight }?.items?.firstOrNull()?.let { item ->
            extractHomeItemArtwork(item)
        }
        if (!heroUrl.isNullOrBlank()) {
            enqueuePrefetch(heroUrl, com.auren.music.domain.model.ArtworkUrlNormalizer.HERO_SIZE_PX)
        }
        var count = 0
        for (section in sections) {
            for (item in section.items) {
                if (count >= maxThumbs) return
                val raw = extractHomeItemArtwork(item) ?: continue
                if (enqueuePrefetch(raw, com.auren.music.domain.model.ArtworkUrlNormalizer.THUMBNAIL_SIZE_PX)) {
                    count++
                }
            }
        }
    }

    private fun extractHomeItemArtwork(item: com.auren.music.domain.model.HomeCardItem): String? = when (item) {
        is com.auren.music.domain.model.HomeCardItem.TrackItem -> item.track.artworkUrl
        is com.auren.music.domain.model.HomeCardItem.AlbumItem -> item.album.artworkUrl
        is com.auren.music.domain.model.HomeCardItem.ArtistItem -> item.artist.artworkUrl
        is com.auren.music.domain.model.HomeCardItem.PlaylistItem -> item.playlist.artworkUrl
    }

    private fun enqueuePrefetch(rawUrl: String, sizePx: Int): Boolean {
        val normalized = com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(rawUrl, sizePx) ?: return false
        if (!prefetchedArtworkUrls.add(normalized)) return false
        val req = coil.request.ImageRequest.Builder(appContext)
            .data(normalized)
            .size(sizePx)
            .precision(coil.size.Precision.INEXACT)
            .memoryCacheKey(normalized)
            .diskCacheKey(normalized)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .allowHardware(true)
            .build()
        imageLoader.enqueue(req)
        return true
    }

    val homeFeedCacheDir: java.io.File get() = appContext.cacheDir

    fun computeDirectoryBytes(name: String): Long = runCatching {
        val dir = appContext.cacheDir.resolve(name)
        if (!dir.exists()) return@runCatching 0L
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    fun clearImageCaches() {
        runCatching { imageLoader.memoryCache?.clear() }
        runCatching { imageLoader.diskCache?.clear() }
        prefetchedArtworkUrls.clear()
    }

    val database: AurenDatabase by lazy { AurenDatabase.getInstance(appContext) }
    val networkMonitor: com.auren.music.data.network.NetworkMonitor by lazy {
        com.auren.music.data.network.NetworkMonitor(appContext)
    }
    val settingsStore: AurenSettingsStore by lazy { AurenSettingsStore(appContext) }
    val backupManager: BackupManager by lazy { BackupManager(database) }
    val playlistCoverManager: com.auren.music.data.local.PlaylistCoverManager by lazy {
        com.auren.music.data.local.PlaylistCoverManager(appContext, imageLoader)
    }

    // Default enabled providers per user selection: InnerTube and Local Audio only.
    val innerTubeProvider: InnerTubeProvider by lazy {
        InnerTubeProvider(appContext, innerTubeHttpClient, httpClient)
    }
    val localAudioProvider: LocalAudioProvider by lazy {
        LocalAudioProvider(appContext, database.localAudioDao())
    }
    val providerRegistry: ProviderRegistry by lazy {
        ProviderRegistry(listOf(innerTubeProvider, localAudioProvider))
    }

    val searchRepository: MusicSearchRepository by lazy {
        MusicSearchRepositoryImpl(providerRegistry, database.searchHistoryDao(), database.trackCacheDao())
    }
    val metadataRepository: MusicMetadataRepository by lazy {
        MusicMetadataRepositoryImpl(providerRegistry, database.trackCacheDao())
    }
    val playbackRepository: MusicPlaybackRepository by lazy {
        MusicPlaybackRepositoryImpl(providerRegistry, database.downloadDao())
    }
    val homeFeedDiskCache: com.auren.music.data.local.HomeFeedDiskCache by lazy {
        com.auren.music.data.local.HomeFeedDiskCache(appContext)
    }
    val discoveryRepository: MusicDiscoveryRepository by lazy {
        MusicDiscoveryRepositoryImpl(
            registry = providerRegistry,
            libraryDao = database.libraryDao(),
            trackCacheDao = database.trackCacheDao(),
            diskCache = homeFeedDiskCache,
        )
    }
    val playlistRepository: MusicPlaylistRepository by lazy {
        MusicPlaylistRepositoryImpl(database.playlistDao(), database.trackCacheDao(), playlistCoverManager)
    }
    val spotifyPlaylistImporter: com.auren.music.data.spotify.SpotifyPlaylistImporter by lazy {
        com.auren.music.data.spotify.SpotifyPlaylistImporter(
            httpClient = httpClient,
            searchRepository = searchRepository,
        )
    }
    val libraryRepository: LibraryActionsRepository by lazy {
        LibraryActionsRepository(database.libraryDao(), database.trackCacheDao())
    }
    val downloadRepository: DownloadRepository by lazy {
        AuthorizedDownloadRepository(
            context = appContext,
            downloadDao = database.downloadDao(),
            httpClient = httpClient,
            providerRegistry = providerRegistry,
            lyricsEngine = lyricsEngine,
            settingsStore = settingsStore,
        )
    }

    // Lyrics priority: LRCLIB primary, Kugou fallback
    val lyricsEngine: LyricsEngine by lazy {
        LyricsEngine(
            providers = listOf(
                LrcLibProvider(httpClient),
                KugouLyricsProvider(httpClient),
            ),
            cacheDao = database.lyricsAndPaletteDao(),
        )
    }

    val paletteExtractor: ArtworkPaletteExtractor by lazy {
        ArtworkPaletteExtractor(appContext, imageLoader, database.lyricsAndPaletteDao())
    }

    val playerController: AurenPlayerController by lazy {
        AurenPlayerController(
            context = appContext,
            playbackRepo = playbackRepository,
            metadataRepo = metadataRepository,
            queueDao = database.queueDao(),
            trackCacheDao = database.trackCacheDao(),
            libraryRepo = libraryRepository,
            lyricsEngine = lyricsEngine,
            paletteExtractor = paletteExtractor,
            settingsStore = settingsStore,
            isOnlineCheck = { networkMonitor.isCurrentlyOnline() },
            offlinePoolProvider = {
                val downloads = runCatching {
                    downloadRepository.observeDownloads().first()
                        .filter { it.state == com.auren.music.domain.model.DownloadState.COMPLETED && !it.localFilePath.isNullOrBlank() }
                        .map { it.toTrack() }
                }.getOrDefault(emptyList())
                val locals = runCatching {
                    localAudioProvider.observeLocalTracks().first()
                }.getOrDefault(emptyList())
                (downloads + locals).distinctBy { it.compositeKey }
            },
        )
    }

    // Auren Journey repositories (free OSM / Photon / Nominatim / OSRM + real device GPS)
    val geocodingRepository: com.auren.music.journey.GeocodingRepository by lazy {
        com.auren.music.journey.PhotonNominatimGeocodingRepository(httpClient)
    }
    val routeRepository: com.auren.music.journey.RouteRepository by lazy {
        com.auren.music.journey.OsrmRouteRepository(httpClient)
    }
    val locationRepository: com.auren.music.journey.LocationRepository by lazy {
        com.auren.music.journey.DeviceLocationRepository(appContext)
    }
    val journeyStoreRepository: com.auren.music.journey.JourneyStoreRepository by lazy {
        com.auren.music.journey.JourneyStoreRepository(database.journeyDao())
    }
    val offlineJourneyManager: com.auren.music.journey.OfflineJourneyManager by lazy {
        com.auren.music.journey.OfflineJourneyManager(
            context = appContext,
            journeyDao = database.journeyDao(),
            downloadRepository = downloadRepository,
            settingsStore = settingsStore,
            httpClient = httpClient,
        )
    }
}
