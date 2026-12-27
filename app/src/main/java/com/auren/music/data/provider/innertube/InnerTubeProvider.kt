package com.auren.music.data.provider.innertube

import android.content.Context
import com.metrolist.innertubex.AudioQuality
import com.metrolist.innertubex.ContentHints
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.PlayableStream
import com.metrolist.innertubex.WebViewTokenProvider
import com.metrolist.innertubex.YouTubeStreams
import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.PlaylistDetail
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.ResolvedStream
import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.SearchResultPage
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.MusicProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import io.ktor.client.HttpClient as KtorHttpClient

/**
 * Isolated experimental YouTube Music InnerTube provider.
 *
 * Metadata/search remains on AUREN's lightweight parser. Audio resolution is delegated to
 * InnerTubeX, which owns profile fallback, player transforms, PO-token handling and URL freshness.
 */
class InnerTubeProvider(
    private val appContext: Context,
    private val streamHttpClient: KtorHttpClient,
    private val httpClient: OkHttpClient,
    private val hl: String = "en",
    private val gl: String = "US",
) : MusicProvider {

    override val id: ProviderId = ProviderId.INNERTUBE
    override val displayName: String = "InnerTube (Experimental)"
    override val supportsStreaming: Boolean = true
    override val supportsSearch: Boolean = true
    override val supportsDiscovery: Boolean = true

    @Volatile
    var lastDiagnostic: String = "Ready — awaiting first InnerTube request."
        private set
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val streamApi by lazy {
        val client = InnerTube(httpClient = streamHttpClient)
        YouTubeStreams(client, tokenProvider = WebViewTokenProvider(appContext))
    }

    override suspend fun search(
        query: String,
        filter: SearchFilter,
        continuation: String?,
    ): Result<SearchResultPage> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", webRemixContext())
                if (!continuation.isNullOrBlank()) {
                    put("continuation", continuation)
                } else {
                    put("query", query.trim())
                    filterParams(filter)?.let { put("params", it) }
                }
            }
            val json = postJson("$BASE_URL/search?prettyPrint=false", body, WEB_REMIX_ORIGIN)
            val parsed = InnerTubeParser.parseSearchResponse(json)
            lastDiagnostic = "Search '$query' returned ${parsed.tracks.size} songs, ${parsed.artists.size} artists, ${parsed.albums.size} albums."
            parsed
        }.onFailure { err ->
            lastDiagnostic = "Search failed: ${err.message ?: err.javaClass.simpleName}"
        }
    }

    override suspend fun getSearchSuggestions(query: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", webRemixContext())
                    put("input", query.trim())
                }
                val json = postJson(
                    "$BASE_URL/music/get_search_suggestions?prettyPrint=false",
                    body,
                    WEB_REMIX_ORIGIN,
                )
                InnerTubeParser.parseSearchSuggestions(json)
            }
        }

    override suspend fun getHomeSections(): Result<List<HomeSection>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (homeJson, chartsJson) = coroutineScope {
                    val homeDeferred = async {
                        withTimeoutOrNull(8_000L) {
                            val body = JSONObject().apply {
                                put("context", webRemixContext())
                                put("browseId", "FEmusic_home")
                            }
                            runCatching {
                                postJson("$BASE_URL/browse?prettyPrint=false", body, WEB_REMIX_ORIGIN)
                            }.getOrNull()
                        }
                    }
                    val chartsDeferred = async {
                        withTimeoutOrNull(8_000L) {
                            val chartsBody = JSONObject().apply {
                                put("context", webRemixContext())
                                put("browseId", "FEmusic_charts")
                            }
                            runCatching {
                                postJson("$BASE_URL/browse?prettyPrint=false", chartsBody, WEB_REMIX_ORIGIN)
                            }.getOrNull()
                        }
                    }
                    homeDeferred.await() to chartsDeferred.await()
                }

                val collected = mutableListOf<HomeSection>()
                val seenTitles = HashSet<String>()

                fun addUnique(list: List<HomeSection>) {
                    list.forEach { sec ->
                        val norm = sec.title.trim().lowercase()
                        if (seenTitles.add(norm) && sec.items.isNotEmpty()) {
                            collected.add(sec)
                        }
                    }
                }

                homeJson?.let { addUnique(InnerTubeParser.parseHomeSections(it)) }
                chartsJson?.let { addUnique(InnerTubeParser.parseHomeSections(it)) }

                lastDiagnostic = "Home loaded ${collected.size} sections from InnerTube."
                collected
            }.onFailure { err ->
                lastDiagnostic = "Discovery failed: ${err.message ?: err.javaClass.simpleName}"
            }
        }

    override suspend fun getArtist(artistId: String): Result<ArtistDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", webRemixContext())
                    put("browseId", artistId)
                }
                val json = postJson("$BASE_URL/browse?prettyPrint=false", body, WEB_REMIX_ORIGIN)
                InnerTubeParser.parseArtistDetail(artistId, json)
            }
        }

    override suspend fun getAlbum(albumId: String): Result<AlbumDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", webRemixContext())
                    put("browseId", albumId)
                }
                val json = postJson("$BASE_URL/browse?prettyPrint=false", body, WEB_REMIX_ORIGIN)
                InnerTubeParser.parseAlbumDetail(albumId, json)
            }
        }

    override suspend fun getPlaylist(playlistId: String): Result<PlaylistDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalizedId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
                val body = JSONObject().apply {
                    put("context", webRemixContext())
                    put("browseId", normalizedId)
                }
                val json = postJson("$BASE_URL/browse?prettyPrint=false", body, WEB_REMIX_ORIGIN)
                InnerTubeParser.parsePlaylistDetail(playlistId, json)
            }
        }

    override suspend fun getRelatedTracks(track: Track): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", webRemixContext())
                    put("videoId", track.externalId)
                }
                val json = postJson("$BASE_URL/next?prettyPrint=false", body, WEB_REMIX_ORIGIN)
                InnerTubeParser.parseRelatedTracks(json)
            }
        }

    override suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream =
        withContext(Dispatchers.IO) {
            try {
                val cacheKey = "${track.externalId}:${if (preferHighQuality) "high" else "low"}"
                val now = System.currentTimeMillis()
                streamCache[cacheKey]?.takeIf { it.expiresAtEpochMs > now + CACHE_EXPIRY_MARGIN_MS }?.let {
                    lastDiagnostic = "InnerTubeX stream cache hit: ${it.streamType}, ${it.mimeType ?: "unknown format"}."
                    return@withContext it.stream
                }
                streamCache.remove(cacheKey)

                val startedAt = System.nanoTime()
                val playable = streamApi.resolve(
                    videoId = track.externalId,
                    hints = ContentHints(wantVideo = false, sabrFirst = false),
                    audioQuality = if (preferHighQuality) AudioQuality.HIGH else AudioQuality.LOW,
                )
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
                val result = when (playable) {
                    is PlayableStream.Direct -> {
                        val expiry = InnerTubeStreamUrl.expiryEpochMs(playable.audioUrl) ?: now + DEFAULT_STREAM_CACHE_MS
                        ResolvedStream.Direct(
                            uri = playable.audioUrl,
                            mimeType = null,
                            expiresAtEpochMs = expiry,
                            headers = playable.stream.headers,
                        ).also {
                            streamCache[cacheKey] = CachedStream(it, expiry, "direct")
                            lastDiagnostic = "InnerTubeX resolved direct audio in ${elapsedMs} ms."
                        }
                    }
                    is PlayableStream.Hls -> {
                        val expiry = InnerTubeStreamUrl.expiryEpochMs(playable.url) ?: now + DEFAULT_STREAM_CACHE_MS
                        ResolvedStream.Direct(
                            uri = playable.url,
                            mimeType = "application/x-mpegURL",
                            expiresAtEpochMs = expiry,
                        ).also {
                            streamCache[cacheKey] = CachedStream(it, expiry, "HLS")
                            lastDiagnostic = "InnerTubeX resolved HLS audio in ${elapsedMs} ms."
                        }
                    }
                    is PlayableStream.Sabr -> {
                        lastDiagnostic = "InnerTubeX selected SABR audio; this Media3 adapter does not yet consume SABR segments."
                        ResolvedStream.Unavailable(lastDiagnostic)
                    }
                }
                result
            } catch (e: Exception) {
                val message = e.message.orEmpty()
                val category = when {
                    message.contains("429") || message.contains("rate", ignoreCase = true) -> "RATE_LIMITED"
                    message.contains("401") || message.contains("403") -> "ATTESTATION_OR_AUTH_REQUIRED"
                    message.contains("playable", ignoreCase = true) -> "STREAM_UNAVAILABLE"
                    message.contains("timeout", ignoreCase = true) -> "NETWORK_TIMEOUT"
                    else -> "STREAM_RESOLUTION_FAILED"
                }
                val msg = "InnerTubeX $category (${e.javaClass.simpleName})."
                lastDiagnostic = msg
                ResolvedStream.Unavailable(reason = msg)
            }
        }

    override fun invalidateStream(track: Track) {
        streamCache.keys.removeAll { it.startsWith("${track.externalId}:") }
    }

    private fun postJson(
        url: String,
        body: JSONObject,
        origin: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JSONObject {
        val requestBody = body.toString().toRequestBody(JSON_MEDIA_TYPE)
        val reqBuilder = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("Content-Type", "application/json")
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .header("Accept-Language", "$hl-$gl,$hl;q=0.9")
            .header("User-Agent", WEB_USER_AGENT)
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, "HTTP ${response.code}")
            }
            if (raw.isBlank()) throw IOException("Empty response body from InnerTube")
            return JSONObject(raw)
        }
    }

    private fun webRemixContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", "1.20250303.01.00")
            .put("hl", hl)
            .put("gl", gl),
    )

    private fun filterParams(filter: SearchFilter): String? = when (filter) {
        SearchFilter.ALL -> null
        SearchFilter.SONGS -> "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        SearchFilter.ALBUMS -> "EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D"
        SearchFilter.ARTISTS -> "EgWKAQIgAWoKEAkQBRAKEAMQBA%3D%3D"
        SearchFilter.PLAYLISTS -> "EgeKAQQoAEABagoQAxAEEAoQCRAF"
    }

    private data class CachedStream(
        val stream: ResolvedStream.Direct,
        val expiresAtEpochMs: Long,
        val streamType: String,
        val mimeType: String? = stream.mimeType,
    )

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    companion object {
        private const val BASE_URL = "https://music.youtube.com/youtubei/v1"
        private const val WEB_REMIX_ORIGIN = "https://music.youtube.com"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"
        private const val DEFAULT_STREAM_CACHE_MS = 3 * 60_000L
        private const val CACHE_EXPIRY_MARGIN_MS = 45_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
