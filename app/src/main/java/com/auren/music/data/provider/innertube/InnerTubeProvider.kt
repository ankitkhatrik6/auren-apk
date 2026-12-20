package com.auren.music.data.provider.innertube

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

/**
 * Isolated experimental YouTube Music InnerTube provider.
 *
 * Strictly complies with access-control boundaries:
 * - Does NOT bypass PoToken/BotGuard attestation.
 * - Does NOT decipher obfuscated player signatures or DRM.
 * - Does NOT implement unauthorized SABR workarounds.
 * - Exposes honest [ResolvedStream.Unavailable] states when no direct authorized URL is returned.
 */
class InnerTubeProvider(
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
                val body = JSONObject().apply {
                    put("context", androidMusicContext())
                    put("videoId", track.externalId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                }
                val json = postJson(
                    "$BASE_URL/player?prettyPrint=false",
                    body,
                    WEB_REMIX_ORIGIN,
                    extraHeaders = mapOf("User-Agent" to ANDROID_MUSIC_USER_AGENT),
                )

                val playability = json.optJSONObject("playabilityStatus")
                val status = playability?.optString("status").orEmpty()
                val reason = playability?.optString("reason")?.takeIf { it.isNotBlank() }

                if (status != "OK") {
                    val attestation = status.equals("LOGIN_REQUIRED", ignoreCase = true) ||
                        reason?.contains("bot", ignoreCase = true) == true ||
                        reason?.contains("sign in", ignoreCase = true) == true
                    val msg = reason ?: "Provider reported status '$status'."
                    lastDiagnostic = "Playback unavailable for '${track.title}': $msg"
                    return@withContext ResolvedStream.Unavailable(
                        reason = msg,
                        requiresAttestation = attestation,
                    )
                }

                val streamingData = json.optJSONObject("streamingData")
                    ?: return@withContext ResolvedStream.Unavailable(
                        reason = "No streaming manifest returned by InnerTube.",
                    )

                val adaptive = streamingData.optJSONArray("adaptiveFormats")
                val candidates = mutableListOf<AudioCandidate>()
                if (adaptive != null) {
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.optJSONObject(i) ?: continue
                        val mime = fmt.optString("mimeType")
                        if (!mime.startsWith("audio/")) continue
                        val directUrl = fmt.optString("url").takeIf { it.isNotBlank() } ?: continue
                        val bitrate = fmt.optInt("bitrate", 0)
                        candidates.add(AudioCandidate(directUrl, mime.substringBefore(";"), bitrate))
                    }
                }

                if (candidates.isEmpty()) {
                    val hasCiphered = adaptive?.let { arr ->
                        (0 until arr.length()).any { idx ->
                            val fmt = arr.optJSONObject(idx) ?: return@any false
                            fmt.optString("mimeType").startsWith("audio/") &&
                                fmt.has("signatureCipher")
                        }
                    } ?: false

                    val msg = if (hasCiphered) {
                        "Stream requires signature/PoToken verification, which AUREN does not bypass. Try Local Audio or check provider status."
                    } else {
                        "No direct unencrypted audio URL was supplied by InnerTube."
                    }
                    lastDiagnostic = msg
                    return@withContext ResolvedStream.Unavailable(
                        reason = msg,
                        requiresAttestation = hasCiphered,
                    )
                }

                val chosen = if (preferHighQuality) {
                    candidates.maxByOrNull { it.bitrate }!!
                } else {
                    candidates.minByOrNull { it.bitrate }!!
                }

                val expiresInSec = streamingData.optString("expiresInSeconds").toLongOrNull()
                val expiresAt = expiresInSec?.let { System.currentTimeMillis() + (it * 1000L) }
                lastDiagnostic = "Direct audio stream resolved (${chosen.bitrate / 1000} kbps)."
                ResolvedStream.Direct(
                    uri = chosen.url,
                    mimeType = chosen.mimeType,
                    bitrateKbps = chosen.bitrate / 1000,
                    expiresAtEpochMs = expiresAt,
                    headers = mapOf("User-Agent" to ANDROID_MUSIC_USER_AGENT),
                )
            } catch (e: HttpStatusException) {
                val msg = "InnerTube HTTP ${e.code}: stream request rejected."
                lastDiagnostic = msg
                ResolvedStream.Unavailable(
                    reason = msg,
                    requiresAttestation = e.code == 403 || e.code == 401,
                    httpStatus = e.code,
                )
            } catch (e: Exception) {
                val msg = "InnerTube connection error: ${e.message ?: e.javaClass.simpleName}"
                lastDiagnostic = msg
                ResolvedStream.Unavailable(reason = msg)
            }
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

    private fun androidMusicContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject()
            .put("clientName", "ANDROID_MUSIC")
            .put("clientVersion", "7.21.50")
            .put("androidSdkVersion", 34)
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

    private data class AudioCandidate(val url: String, val mimeType: String, val bitrate: Int)

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    companion object {
        private const val BASE_URL = "https://music.youtube.com/youtubei/v1"
        private const val WEB_REMIX_ORIGIN = "https://music.youtube.com"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"
        private const val ANDROID_MUSIC_USER_AGENT =
            "com.google.android.apps.youtube.music/7.21.50 (Linux; U; Android 14) gzip"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
