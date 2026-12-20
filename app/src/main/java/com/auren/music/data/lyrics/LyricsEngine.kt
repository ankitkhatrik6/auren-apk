package com.auren.music.data.lyrics

import com.auren.music.data.local.db.LyricsAndPaletteDao
import com.auren.music.data.local.db.LyricsCacheEntity
import com.auren.music.domain.model.LyricsDocument
import com.auren.music.domain.model.LyricsFormat
import com.auren.music.domain.model.LyricsSourceId
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.LyricsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinates LRCLIB (primary) and Kugou (fallback) with Room caching.
 * Respects user-configured primary lyrics provider priority.
 */
class LyricsEngine(
    private val providers: List<LyricsProvider>,
    private val cacheDao: LyricsAndPaletteDao,
) {
    suspend fun getLyrics(
        track: Track,
        primarySource: LyricsSourceId,
        forceRefresh: Boolean = false,
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cacheDao.getLyrics(track.compositeKey)?.let { cached ->
                val format = runCatching { LyricsFormat.valueOf(cached.format) }
                    .getOrDefault(LyricsFormat.PLAIN)
                val source = LyricsSourceId.fromKey(cached.sourceId)
                val lines = when {
                    cached.isInstrumental -> emptyList()
                    cached.isSynced -> LyricsParser.parseLrc(cached.rawPayload)
                    else -> LyricsParser.parsePlain(cached.rawPayload)
                }
                return@withContext LyricsDocument(
                    trackCompositeKey = track.compositeKey,
                    source = source,
                    format = format,
                    isSynced = cached.isSynced,
                    isInstrumental = cached.isInstrumental,
                    lines = lines,
                    plainText = if (cached.isInstrumental) "Instrumental track" else cached.rawPayload,
                    fetchedAtEpochMs = cached.fetchedAtEpochMs,
                )
            }
        }

        val ordered = providers.sortedBy { if (it.id == primarySource) 0 else 1 }
        for (provider in ordered) {
            val doc = provider.fetchLyrics(track).getOrNull() ?: continue
            val serialized = when {
                doc.isInstrumental -> "Instrumental track"
                doc.isSynced -> LyricsParser.linesToLrc(doc.lines)
                else -> doc.plainText ?: doc.lines.joinToString("\n") { it.text }
            }
            cacheDao.saveLyrics(
                LyricsCacheEntity(
                    trackCompositeKey = track.compositeKey,
                    sourceId = doc.source.key,
                    format = doc.format.name,
                    isSynced = doc.isSynced,
                    isInstrumental = doc.isInstrumental,
                    rawPayload = serialized,
                    fetchedAtEpochMs = System.currentTimeMillis(),
                )
            )
            return@withContext doc
        }
        null
    }

    suspend fun clearCache() {
        cacheDao.clearLyricsCache()
    }
}
