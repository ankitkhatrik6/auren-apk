package com.auren.music.data.lyrics

import com.auren.music.domain.model.LyricsDocument
import com.auren.music.domain.model.LyricsFormat
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.LyricsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Primary open lyrics provider backed by LRCLIB (https://lrclib.net).
 * Supplies the required descriptive User-Agent header.
 */
class LrcLibProvider(
    private val httpClient: OkHttpClient,
) : LyricsProvider {

    override val id: LyricsSourceId = LyricsSourceId.LRCLIB
    override val displayName: String = "LRCLIB"

    override suspend fun fetchLyrics(track: Track): Result<LyricsDocument?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val exact = fetchExact(track)
                if (exact != null) return@runCatching exact
                fetchSearchBestMatch(track)
            }
        }

    private fun fetchExact(track: Track): LyricsDocument? {
        val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", track.title)
            .addQueryParameter("artist_name", track.artist)
        track.album?.takeIf { it.isNotBlank() }?.let {
            urlBuilder.addQueryParameter("album_name", it)
        }
        if (track.durationMs > 0L) {
            urlBuilder.addQueryParameter("duration", (track.durationMs / 1000L).toString())
        }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            return parseRecord(track.compositeKey, JSONObject(body))
        }
    }

    private fun fetchSearchBestMatch(track: Track): LyricsDocument? {
        val query = "${track.artist} ${track.title}".trim()
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val arr = JSONArray(body)
            if (arr.length() == 0) return null

            val targetSec = track.durationMs / 1000.0
            var bestObj: JSONObject? = null
            var bestScore = Int.MIN_VALUE
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val hasSynced = !obj.optString("syncedLyrics").isNullOrBlank()
                val hasPlain = !obj.optString("plainLyrics").isNullOrBlank()
                val isInst = obj.optBoolean("instrumental", false)
                if (!hasSynced && !hasPlain && !isInst) continue

                var score = if (hasSynced) 50 else 10
                val candName = obj.optString("trackName").lowercase()
                val candArtist = obj.optString("artistName").lowercase()
                if (candName.contains(track.title.lowercase())) score += 25
                if (candArtist.contains(track.artist.lowercase())) score += 20
                if (targetSec > 0) {
                    val diff = kotlin.math.abs(obj.optDouble("duration", 0.0) - targetSec)
                    if (diff <= 3.0) score += 25 else if (diff <= 8.0) score += 10 else score -= 10
                }
                if (score > bestScore) {
                    bestScore = score
                    bestObj = obj
                }
            }
            return bestObj?.let { parseRecord(track.compositeKey, it) }
        }
    }

    private fun parseRecord(compositeKey: String, obj: JSONObject): LyricsDocument? {
        val instrumental = obj.optBoolean("instrumental", false)
        val syncedRaw = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plainRaw = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return when {
            instrumental -> LyricsDocument(
                trackCompositeKey = compositeKey,
                source = LyricsSourceId.LRCLIB,
                format = LyricsFormat.PLAIN,
                isSynced = false,
                isInstrumental = true,
                plainText = "Instrumental track",
            )
            syncedRaw != null -> {
                val parsed = LyricsParser.parseLrc(syncedRaw)
                if (parsed.isNotEmpty()) {
                    LyricsDocument(
                        trackCompositeKey = compositeKey,
                        source = LyricsSourceId.LRCLIB,
                        format = LyricsFormat.LRC,
                        isSynced = true,
                        lines = parsed,
                        plainText = plainRaw ?: parsed.joinToString("\n") { it.text },
                    )
                } else null
            }
            plainRaw != null -> LyricsDocument(
                trackCompositeKey = compositeKey,
                source = LyricsSourceId.LRCLIB,
                format = LyricsFormat.PLAIN,
                isSynced = false,
                lines = LyricsParser.parsePlain(plainRaw),
                plainText = plainRaw,
            )
            else -> null
        }
    }

    companion object {
        private const val USER_AGENT = "AUREN/1.0 (https://github.com/auren-player)"
    }
}
