package com.auren.music.data.spotify

import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.MusicSearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import kotlin.math.abs

data class SpotifySourceTrack(
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
)

data class SpotifyPlaylistPayload(
    val id: String,
    val title: String,
    val description: String?,
    val artworkUrl: String?,
    val tracks: List<SpotifySourceTrack>,
)

data class SpotifyMatchProgress(
    val playlist: SpotifyPlaylistPayload,
    val processed: Int,
    val total: Int,
    val matchedCount: Int,
    val skippedCount: Int,
    val currentTrackTitle: String,
    val recentMatches: List<Track>,
)

data class SpotifyImportResult(
    val playlist: SpotifyPlaylistPayload,
    val matchedTracks: List<Track>,
    val skippedCount: Int,
)

sealed interface SpotifyImportState {
    data object Idle : SpotifyImportState
    data object FetchingPlaylist : SpotifyImportState
    data class Matching(
        val playlistTitle: String,
        val playlistArtworkUrl: String?,
        val processed: Int,
        val total: Int,
        val matchedCount: Int,
        val skippedCount: Int,
        val currentTrackTitle: String,
        val recentMatches: List<Track>,
    ) : SpotifyImportState
    data class Saving(
        val playlistTitle: String,
        val playlistArtworkUrl: String?,
        val matchedCount: Int,
        val skippedCount: Int,
    ) : SpotifyImportState
    data class Completed(
        val playlistId: Long,
        val playlistTitle: String,
        val playlistArtworkUrl: String?,
        val matchedCount: Int,
        val skippedCount: Int,
    ) : SpotifyImportState
    data class Error(val message: String) : SpotifyImportState
}

/**
 * Fetches public Spotify playlists directly from Spotify's public embed document (no login or API
 * key required) and matches each song to playable AUREN tracks via real catalog search.
 */
class SpotifyPlaylistImporter(
    private val httpClient: OkHttpClient,
    private val searchRepository: MusicSearchRepository,
) {

    suspend fun fetchPlaylist(rawInput: String): Result<SpotifyPlaylistPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistId = parsePlaylistId(rawInput)
                ?: throw IllegalArgumentException("Paste a valid public Spotify playlist link (open.spotify.com/playlist/...).")

            val embedUrl = "https://open.spotify.com/embed/playlist/$playlistId"
            val request = Request.Builder()
                .url(embedUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36",
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val html = httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    throw IOException("Playlist not found. Make sure it exists and is set to public on Spotify.")
                }
                if (response.code == 403 || response.code == 401) {
                    throw IOException("This Spotify playlist appears to be private or restricted.")
                }
                if (!response.isSuccessful) {
                    throw IOException("Could not load Spotify playlist (HTTP ${response.code}).")
                }
                response.body?.string().orEmpty()
            }

            if (html.isBlank()) {
                throw IOException("Received an empty response from Spotify. Please try again.")
            }

            parseEmbedHtml(html, playlistId)
        }
    }

    suspend fun matchPlaylistTracks(
        playlist: SpotifyPlaylistPayload,
        onProgress: (SpotifyMatchProgress) -> Unit,
    ): SpotifyImportResult = coroutineScope {
        val total = playlist.tracks.size
        val semaphore = Semaphore(MAX_PARALLEL_MATCHES)
        val lock = Mutex()
        val resolvedSlots = arrayOfNulls<Track>(total)
        var processed = 0
        var matchedCount = 0
        var skippedCount = 0
        val recent = ArrayDeque<Track>()

        onProgress(
            SpotifyMatchProgress(
                playlist = playlist,
                processed = 0,
                total = total,
                matchedCount = 0,
                skippedCount = 0,
                currentTrackTitle = playlist.tracks.firstOrNull()?.title.orEmpty(),
                recentMatches = emptyList(),
            )
        )

        playlist.tracks.mapIndexed { idx, source ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val matched = matchSingleTrack(source)
                    lock.withLock {
                        processed++
                        if (matched != null) {
                            resolvedSlots[idx] = matched
                            matchedCount++
                            recent.addFirst(matched)
                            while (recent.size > 6) recent.removeLast()
                        } else {
                            skippedCount++
                        }
                        onProgress(
                            SpotifyMatchProgress(
                                playlist = playlist,
                                processed = processed,
                                total = total,
                                matchedCount = matchedCount,
                                skippedCount = skippedCount,
                                currentTrackTitle = source.title,
                                recentMatches = recent.toList(),
                            )
                        )
                    }
                }
            }
        }.awaitAll()

        val orderedMatches = resolvedSlots.filterNotNull().distinctBy { it.compositeKey }
        SpotifyImportResult(
            playlist = playlist,
            matchedTracks = orderedMatches,
            skippedCount = (total - orderedMatches.size).coerceAtLeast(0),
        )
    }

    private suspend fun matchSingleTrack(source: SpotifySourceTrack): Track? {
        val primaryArtist = source.artist
            .split(',', '&', '·')
            .firstOrNull()
            ?.trim()
            .orEmpty()
        val queries = buildList {
            if (primaryArtist.isNotBlank()) add("${source.title} $primaryArtist")
            if (source.artist.isNotBlank() && source.artist != primaryArtist) add("${source.title} ${source.artist}")
            add(source.title)
        }.distinct()

        for (query in queries) {
            val page = runCatching {
                searchRepository.search(query, SearchFilter.SONGS, includeLocal = false).getOrNull()
            }.getOrNull()
            val candidates = page?.tracks.orEmpty()
            val best = pickBestMatch(source, candidates)
            if (best != null) return best
        }
        return null
    }

    companion object {
        private const val MAX_PARALLEL_MATCHES = 3
        private val PLAYLIST_ID_REGEX = Regex("^[A-Za-z0-9]{15,32}$")
        private val SPOTIFY_URI_REGEX = Regex("^spotify:playlist:([A-Za-z0-9]{15,32})$", RegexOption.IGNORE_CASE)
        private val NEXT_DATA_REGEX = Regex(
            pattern = """<script[^>]*\bid\s*=\s*["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
            options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val ALT_NEXT_DATA_REGEX = Regex(
            pattern = """<script[^>]*\btype\s*=\s*["']application/json["'][^>]*\bid\s*=\s*["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
            options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        private val UNWANTED_MODIFIERS = listOf("karaoke", "8d", "slowed", "reverb", "nightcore", "instrumental", "cover")

        fun parsePlaylistId(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null

            SPOTIFY_URI_REGEX.matchEntire(trimmed)?.let { match ->
                return match.groupValues[1]
            }

            // Reject non-URL arbitrary text unless it explicitly looks like a Spotify URL.
            val candidateUrl = if (trimmed.startsWith("open.spotify.com/", ignoreCase = true)) {
                "https://$trimmed"
            } else {
                trimmed
            }
            val parsed = candidateUrl.toHttpUrlOrNull() ?: return null
            if (!parsed.isHttps && parsed.scheme != "http") return null
            val host = parsed.host.lowercase(Locale.ROOT)
            if (host != "open.spotify.com" && host != "play.spotify.com") return null

            val segments = parsed.pathSegments.filter { it.isNotBlank() }
            val playlistIdx = segments.indexOfFirst { it.equals("playlist", ignoreCase = true) }
            if (playlistIdx < 0 || playlistIdx + 1 >= segments.size) return null

            val id = segments[playlistIdx + 1]
            return id.takeIf { PLAYLIST_ID_REGEX.matches(it) }
        }

        fun parseEmbedHtml(html: String, fallbackId: String): SpotifyPlaylistPayload {
            val jsonMatch = NEXT_DATA_REGEX.find(html) ?: ALT_NEXT_DATA_REGEX.find(html)
                ?: throw IOException("Could not read Spotify playlist data. Make sure the playlist is public.")
            val jsonText = jsonMatch.groupValues[1].trim()
            val root = runCatching { JSONObject(jsonText) }
                .getOrElse { throw IOException("Unexpected playlist format from Spotify.") }

            val entity = root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity")
                ?: root.optJSONObject("props")
                    ?.optJSONObject("pageProps")
                    ?.optJSONObject("initialState")
                    ?.optJSONObject("data")
                    ?.optJSONObject("entity")
                ?: throw IOException("No public playlist metadata found. Check that the playlist is public.")

            val title = cleanSpotifyText(
                entity.optString("name").ifBlank { entity.optString("title") }
            ).ifBlank { "Spotify Playlist" }

            val subtitle = cleanSpotifyText(entity.optString("subtitle"))
            val ownerName = cleanSpotifyText(entity.optJSONObject("owner")?.optString("name").orEmpty())
            val description = when {
                subtitle.isNotBlank() -> "Imported from Spotify · $subtitle"
                ownerName.isNotBlank() -> "Imported from Spotify · By $ownerName"
                else -> "Imported from Spotify"
            }

            val artworkUrl = extractBestArtwork(entity)
            val trackList = entity.optJSONArray("trackList") ?: JSONArray()
            val tracks = mutableListOf<SpotifySourceTrack>()
            for (i in 0 until trackList.length()) {
                val obj = trackList.optJSONObject(i) ?: continue
                val trackTitle = cleanSpotifyText(
                    obj.optString("title").ifBlank { obj.optString("name") }
                )
                if (trackTitle.isBlank()) continue

                val artistsArray = obj.optJSONArray("artists")
                val artistFromArray = if (artistsArray != null && artistsArray.length() > 0) {
                    (0 until artistsArray.length())
                        .mapNotNull { idx ->
                            cleanSpotifyText(artistsArray.optJSONObject(idx)?.optString("name").orEmpty())
                                .takeIf { it.isNotBlank() }
                        }
                        .joinToString(", ")
                } else ""
                val artist = artistFromArray.ifBlank {
                    cleanSpotifyText(obj.optString("subtitle"))
                }
                val durationMs = obj.optLong("duration", 0L).coerceAtLeast(0L)
                tracks.add(SpotifySourceTrack(title = trackTitle, artist = artist, durationMs = durationMs))
            }

            if (tracks.isEmpty()) {
                throw IOException("This Spotify playlist appears empty or unavailable.")
            }

            return SpotifyPlaylistPayload(
                id = fallbackId,
                title = title,
                description = description,
                artworkUrl = artworkUrl,
                tracks = tracks,
            )
        }

        fun pickBestMatch(source: SpotifySourceTrack, candidates: List<Track>): Track? {
            if (candidates.isEmpty()) return null
            val normSrcTitle = normalize(source.title)
            val normSrcArtist = normalize(source.artist)
            val srcArtistTokens = artistTokens(source.artist)
            val srcTitleTokens = normSrcTitle.split(' ').filter { it.length > 1 }.toSet()

            var bestTrack: Track? = null
            var bestScore = Int.MIN_VALUE

            for (candidate in candidates) {
                val normCandTitle = normalize(candidate.title)
                val normCandArtist = normalize(candidate.artist)
                var score = 0

                // Title match strength
                when {
                    normCandTitle == normSrcTitle -> score += 60
                    normCandTitle.contains(normSrcTitle) || normSrcTitle.contains(normCandTitle) -> score += 42
                    srcTitleTokens.isNotEmpty() -> {
                        val candTokens = normCandTitle.split(' ').filter { it.length > 1 }.toSet()
                        val overlap = srcTitleTokens.intersect(candTokens).size
                        score += ((overlap.toDouble() / srcTitleTokens.size.toDouble()) * 36).toInt()
                    }
                }

                // Artist match strength
                if (normSrcArtist.isNotBlank()) {
                    when {
                        normCandArtist == normSrcArtist -> score += 45
                        normCandArtist.contains(normSrcArtist) || normSrcArtist.contains(normCandArtist) -> score += 35
                        else -> {
                            val candArtistTokens = artistTokens(candidate.artist)
                            val overlap = srcArtistTokens.intersect(candArtistTokens).size
                            if (overlap > 0) score += 28 + overlap * 4
                        }
                    }
                }

                // Duration proximity
                if (source.durationMs > 10_000L && candidate.durationMs > 10_000L) {
                    val diffMs = abs(source.durationMs - candidate.durationMs)
                    score += when {
                        diffMs <= 5_000L -> 20
                        diffMs <= 12_000L -> 12
                        diffMs <= 25_000L -> 4
                        diffMs >= 60_000L -> -25
                        else -> -6
                    }
                }

                // Penalize unwanted remix/karaoke/slowed variants when not in source title
                for (mod in UNWANTED_MODIFIERS) {
                    if (normCandTitle.contains(mod) && !normSrcTitle.contains(mod)) {
                        score -= 30
                    }
                }

                if (score > bestScore) {
                    bestScore = score
                    bestTrack = candidate
                }
            }

            // Require at least modest relevance so completely wrong tracks are skipped.
            return if (bestScore >= 24) bestTrack else null
        }

        private fun extractBestArtwork(entity: JSONObject): String? {
            val coverSources = entity.optJSONObject("coverArt")?.optJSONArray("sources")
                ?: entity.optJSONArray("images")
                ?: return null
            var bestUrl: String? = null
            var bestWidth = -1
            for (i in 0 until coverSources.length()) {
                val item = coverSources.optJSONObject(i) ?: continue
                val url = item.optString("url").takeIf { it.startsWith("https://") } ?: continue
                val width = item.optInt("width", 0)
                if (width >= bestWidth) {
                    bestWidth = width
                    bestUrl = url
                }
            }
            return bestUrl
        }

        private fun cleanSpotifyText(raw: String): String =
            raw.replace('\u00A0', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun normalize(raw: String): String =
            raw.lowercase(Locale.ROOT)
                .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
                .replace(Regex("[^a-z0-9 ]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun artistTokens(raw: String): Set<String> =
            normalize(raw)
                .split(' ')
                .filter { it.length > 1 && it != "feat" && it != "ft" && it != "and" }
                .toSet()
    }
}
