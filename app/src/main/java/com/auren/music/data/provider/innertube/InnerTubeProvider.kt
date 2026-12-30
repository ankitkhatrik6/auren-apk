package com.auren.music.data.provider.innertube

import android.content.Context
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeLocale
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
import kotlinx.coroutines.CancellationException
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
    private val forceStandardQuality = ConcurrentHashMap.newKeySet<String>()
    private val streamApi by lazy {
        val client = InnerTube(httpClient = streamHttpClient)
        // InnerTubeX otherwise inherits the device locale. Some Android vendor builds expose
        // locale tags that YouTube rejects in player requests (HTTP 400 / no playable clients).
        // Keep stream requests aligned with this provider's validated locale instead.
        client.locale = YouTubeLocale(gl = gl, hl = hl)
        val configStore = RemotePlayerConfigStore(
            httpClient = client.httpClient,
            repository = PlayerConfigRepository.disabled(),
        )
        val cipher = YouTubeCipherService(client.httpClient, configStore)
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(client.httpClient, client, configStore, cipherService = cipher),
            cipherService = cipher,
            innerTube = client,
        )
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
                val radioBody = JSONObject().apply {
                    put("context", webRemixContext())
                    put("videoId", track.externalId)
                    put("playlistId", "RDAMVM${track.externalId}")
                    put("isAudioOnly", true)
                    put("enablePersistentPlaylistPanel", true)
                }
                val radioJson = postJson("$BASE_URL/next?prettyPrint=false", radioBody, WEB_REMIX_ORIGIN)
                val radioTracks = InnerTubeParser.parseRelatedTracks(radioJson)
                    .filterNot { it.externalId == track.externalId }
                if (radioTracks.size >= 5) return@runCatching radioTracks

                // Fallback to standard /next watch queue if RDAMVM radio mix returned too few tracks.
                val plainBody = JSONObject().apply {
                    put("context", webRemixContext())
                    put("videoId", track.externalId)
                    put("isAudioOnly", true)
                    put("enablePersistentPlaylistPanel", true)
                }
                val plainJson = postJson("$BASE_URL/next?prettyPrint=false", plainBody, WEB_REMIX_ORIGIN)
                val plainTracks = InnerTubeParser.parseRelatedTracks(plainJson)
                    .filterNot { it.externalId == track.externalId }
                (radioTracks + plainTracks).distinctBy { it.compositeKey }
            }
        }

    override suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream =
        withContext(Dispatchers.IO) {
            try {
                val forceStandard = forceStandardQuality.remove(track.externalId)
                val useHighQuality = preferHighQuality && !forceStandard
                val cacheKey = "${track.externalId}:${if (useHighQuality) "high" else "low"}"
                val now = System.currentTimeMillis()
                streamCache[cacheKey]?.takeIf { it.expiresAtEpochMs > now + CACHE_EXPIRY_MARGIN_MS }?.let {
                    lastDiagnostic = "InnerTubeX stream cache hit: ${it.streamType}, ${it.mimeType ?: "unknown format"}."
                    return@withContext it.stream
                }
                streamCache.remove(cacheKey)

                val startedAt = System.nanoTime()
                val hints = ContentHints(wantVideo = false, sabrFirst = false)
                var highQualityFailure: Exception? = null
                var playable = try {
                    streamApi.extract(
                        videoId = track.externalId,
                        hints = hints,
                        audioQuality = if (useHighQuality) AudioQuality.HIGH else AudioQuality.LOW,
                    )
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (!useHighQuality) throw e
                    highQualityFailure = e
                    null
                }
                if (playable == null && useHighQuality) {
                    lastDiagnostic = "High quality stream resolution failed; retrying with standard audio formats."
                    playable = streamApi.extract(
                        videoId = track.externalId,
                        hints = hints,
                        audioQuality = AudioQuality.LOW,
                    )
                }
                val resolvedPlayable = playable
                    ?: throw highQualityFailure ?: IOException("No playable stream returned by InnerTubeX")
                var finalPlayable = resolvedPlayable
                if (finalPlayable.sabrBootstrap != null || finalPlayable.audioUrl.isBlank()) {
                    lastDiagnostic = "SABR audio selected; retrying standard audio resolution."
                    // Retry even when LOW was requested: subsequent extractor requests may
                    // select a different client profile and return a direct audio URL.
                    for (attempt in 0 until STANDARD_AUDIO_RETRIES) {
                        val standard = try {
                            streamApi.extract(
                                videoId = track.externalId,
                                hints = hints,
                                audioQuality = AudioQuality.LOW,
                            )
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            lastDiagnostic = "Standard audio retry ${attempt + 1} failed: ${e.javaClass.simpleName}."
                            null
                        }
                        if (standard != null && standard.sabrBootstrap == null && standard.audioUrl.isNotBlank()) {
                            finalPlayable = standard
                            break
                        }
                    }
                }
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
                val expiry = InnerTubeStreamUrl.expiryEpochMs(finalPlayable.audioUrl)
                    ?: finalPlayable.expiresAt?.toEpochMilliseconds()
                    ?: now + DEFAULT_STREAM_CACHE_MS
                val result = if (finalPlayable.sabrBootstrap != null || finalPlayable.audioUrl.isBlank()) {
                    lastDiagnostic = "InnerTubeX returned audio that this player cannot stream (SABR)."
                    ResolvedStream.Unavailable("This track can’t be played right now. Try another track or try again later.")
                } else {
                    ResolvedStream.Direct(
                        uri = finalPlayable.audioUrl,
                        mimeType = finalPlayable.mimeType,
                        bitrateKbps = finalPlayable.bitrate?.div(1_000),
                        expiresAtEpochMs = expiry,
                        headers = finalPlayable.headers,
                    ).also {
                        streamCache[cacheKey] = CachedStream(it, expiry, "direct")
                        lastDiagnostic = "InnerTubeX resolved ${finalPlayable.clientName} audio in ${elapsedMs} ms."
                    }
                }
                result
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val message = e.message.orEmpty()
                val category = when {
                    message.contains("429") || message.contains("rate", ignoreCase = true) -> "RATE_LIMITED"
                    message.contains("401") || message.contains("403") -> "ATTESTATION_OR_AUTH_REQUIRED"
                    message.contains("playable", ignoreCase = true) -> "STREAM_UNAVAILABLE"
                    message.contains("timeout", ignoreCase = true) -> "NETWORK_TIMEOUT"
                    else -> "STREAM_RESOLUTION_FAILED"
                }
                val resolverReason = (e as? StreamResolveException)?.reason?.name
                val detail = e.message.orEmpty().take(160)
                val msg = buildString {
                    append("InnerTubeX $category")
                    resolverReason?.let { append(" [$it]") }
                    append(" (${e.javaClass.simpleName})")
                    if (detail.isNotBlank()) append(": $detail")
                    append('.')
                }
                lastDiagnostic = msg
                ResolvedStream.Unavailable("Couldn’t load this track. Check your connection and try again.")
            }
        }

    override fun invalidateStream(track: Track) {
        streamCache.keys.removeAll { it.startsWith("${track.externalId}:") }
        forceStandardQuality.add(track.externalId)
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
        private const val STANDARD_AUDIO_RETRIES = 2
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
