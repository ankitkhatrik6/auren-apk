package com.auren.music.data.lyrics

import android.util.Base64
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
import org.json.JSONObject

/**
 * Secondary lyrics fallback querying Kugou's lyric search and KRC download endpoints.
 * Falls back silently to null if rate-limited or unreachable.
 */
class KugouLyricsProvider(
    private val httpClient: OkHttpClient,
) : LyricsProvider {

    override val id: LyricsSourceId = LyricsSourceId.KUGOU
    override val displayName: String = "Kugou"

    override suspend fun fetchLyrics(track: Track): Result<LyricsDocument?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val keyword = "${track.artist} - ${track.title}".trim()
                val durationMs = if (track.durationMs > 0) track.durationMs else 0L
                val searchUrl = "https://krcs.kugou.com/search".toHttpUrl().newBuilder()
                    .addQueryParameter("ver", "1")
                    .addQueryParameter("man", "yes")
                    .addQueryParameter("client", "mobi")
                    .addQueryParameter("keyword", keyword)
                    .apply { if (durationMs > 0L) addQueryParameter("duration", durationMs.toString()) }
                    .build()

                val req = Request.Builder().url(searchUrl).build()
                val (lyricId, accessKey) = httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val raw = resp.body?.string().orEmpty()
                    if (raw.isBlank()) return@runCatching null
                    val candidates = JSONObject(raw).optJSONArray("candidates") ?: return@runCatching null
                    if (candidates.length() == 0) return@runCatching null
                    val best = candidates.optJSONObject(0) ?: return@runCatching null
                    val id = best.optString("id").takeIf { it.isNotBlank() } ?: return@runCatching null
                    val key = best.optString("accesskey").takeIf { it.isNotBlank() } ?: return@runCatching null
                    id to key
                }

                val dlUrl = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
                    .addQueryParameter("ver", "1")
                    .addQueryParameter("client", "pc")
                    .addQueryParameter("id", lyricId)
                    .addQueryParameter("accesskey", accessKey)
                    .addQueryParameter("fmt", "krc")
                    .addQueryParameter("charset", "utf8")
                    .build()

                val dlReq = Request.Builder().url(dlUrl).build()
                httpClient.newCall(dlReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val raw = resp.body?.string().orEmpty()
                    if (raw.isBlank()) return@runCatching null
                    val json = JSONObject(raw)
                    val encoded = json.optString("content").takeIf { it.isNotBlank() }
                        ?: return@runCatching null
                    val decodedBytes = Base64.decode(encoded, Base64.DEFAULT)
                    val krcText = LyricsParser.decodeKrcBytes(decodedBytes)
                        ?: String(decodedBytes, Charsets.UTF_8)
                    val lines = LyricsParser.parseKrc(krcText)
                    if (lines.isNotEmpty()) {
                        LyricsDocument(
                            trackCompositeKey = track.compositeKey,
                            source = LyricsSourceId.KUGOU,
                            format = LyricsFormat.KRC,
                            isSynced = true,
                            lines = lines,
                            plainText = lines.joinToString("\n") { it.text },
                        )
                    } else {
                        val lrcLines = LyricsParser.parseLrc(krcText)
                        if (lrcLines.isNotEmpty()) {
                            LyricsDocument(
                                trackCompositeKey = track.compositeKey,
                                source = LyricsSourceId.KUGOU,
                                format = LyricsFormat.LRC,
                                isSynced = true,
                                lines = lrcLines,
                                plainText = lrcLines.joinToString("\n") { it.text },
                            )
                        } else null
                    }
                }
            }
        }
}
