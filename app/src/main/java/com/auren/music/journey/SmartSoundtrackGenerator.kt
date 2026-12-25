package com.auren.music.journey

import com.auren.music.domain.model.SoundtrackCandidate
import com.auren.music.domain.model.SoundtrackPreview
import com.auren.music.domain.model.Track

/**
 * Pure soundtrack curator that builds a real trip-matched listening queue solely from the user's
 * existing AUREN tracks (favorites, recent history, current queue, and playlists) without inventing
 * placeholder tracks or silently overwriting playback state.
 */
object SmartSoundtrackGenerator {
    private const val DEFAULT_TRACK_ESTIMATE_MS = 210_000L // Used only when a track reports 0ms metadata

    fun buildPreview(
        routeDurationSeconds: Double,
        favorites: List<Track>,
        recentHistory: List<Track>,
        currentQueue: List<Track>,
        playlistTracks: List<Track>,
        shuffle: Boolean = false,
    ): SoundtrackPreview {
        val targetDurationMs = (routeDurationSeconds.coerceAtLeast(0.0) * 1000.0).toLong()
        val seenKeys = HashSet<String>()
        val pool = mutableListOf<SoundtrackCandidate>()

        fun appendPool(tracks: List<Track>, sourceLabel: String) {
            val ordered = if (shuffle) tracks.shuffled() else tracks
            for (tr in ordered) {
                if (seenKeys.add(tr.compositeKey)) {
                    pool.add(SoundtrackCandidate(track = tr, sourceLabel = sourceLabel))
                }
            }
        }

        // Prioritize user's real affinity: current queue -> favorites -> recently played -> playlists
        appendPool(favorites, "Favorite")
        appendPool(recentHistory, "Recent")
        appendPool(playlistTracks, "Playlist")
        appendPool(currentQueue, "Queue")

        if (pool.isEmpty()) {
            return SoundtrackPreview(
                candidates = emptyList(),
                totalMusicDurationMs = 0L,
                routeDurationMs = targetDurationMs,
                isShorterThanTrip = targetDurationMs > 0L,
                shortfallMs = targetDurationMs,
                sourceSummary = "No library or history tracks available yet",
            )
        }

        val orderedPool = if (shuffle) pool.shuffled() else interleaveSources(pool)
        val selected = mutableListOf<SoundtrackCandidate>()
        var accumulatedMs = 0L
        val bufferMs = 180_000L // Add a small cushion (~3 min) so music doesn't cut short before parking.

        for (candidate in orderedPool) {
            selected.add(candidate)
            accumulatedMs += effectiveDurationMs(candidate.track)
            if (targetDurationMs > 0L && accumulatedMs >= targetDurationMs + bufferMs) {
                break
            }
        }

        val shortfall = (targetDurationMs - accumulatedMs).coerceAtLeast(0L)
        val summary = buildSourceSummary(selected)
        return SoundtrackPreview(
            candidates = selected,
            totalMusicDurationMs = accumulatedMs,
            routeDurationMs = targetDurationMs,
            isShorterThanTrip = targetDurationMs > 0L && accumulatedMs < targetDurationMs,
            shortfallMs = shortfall,
            sourceSummary = summary,
        )
    }

    fun recomputePreview(
        candidates: List<SoundtrackCandidate>,
        routeDurationMs: Long,
    ): SoundtrackPreview {
        val totalMs = candidates.sumOf { effectiveDurationMs(it.track) }
        val shortfall = (routeDurationMs - totalMs).coerceAtLeast(0L)
        return SoundtrackPreview(
            candidates = candidates,
            totalMusicDurationMs = totalMs,
            routeDurationMs = routeDurationMs,
            isShorterThanTrip = routeDurationMs > 0L && totalMs < routeDurationMs,
            shortfallMs = shortfall,
            sourceSummary = buildSourceSummary(candidates),
        )
    }

    private fun effectiveDurationMs(track: Track): Long =
        if (track.durationMs > 5_000L) track.durationMs else DEFAULT_TRACK_ESTIMATE_MS

    private fun interleaveSources(pool: List<SoundtrackCandidate>): List<SoundtrackCandidate> {
        val buckets = pool.groupBy { it.sourceLabel }.values.map { ArrayDeque(it) }.toMutableList()
        val result = ArrayList<SoundtrackCandidate>(pool.size)
        while (buckets.any { it.isNotEmpty() }) {
            for (b in buckets) {
                if (b.isNotEmpty()) result.add(b.removeFirst())
            }
        }
        return result
    }

    private fun buildSourceSummary(selected: List<SoundtrackCandidate>): String {
        if (selected.isEmpty()) return "No tracks selected"
        val counts = selected.groupingBy { it.sourceLabel }.eachCount()
        return counts.entries
            .sortedByDescending { it.value }
            .joinToString(" · ") { "${it.value} ${it.key}" }
    }
}
