package com.auren.music.journey

import com.auren.music.domain.model.SoundtrackCandidate
import com.auren.music.domain.model.SoundtrackPreview
import com.auren.music.domain.model.Track

/**
 * Pure soundtrack curator that builds a traffic-buffered trip-matched listening queue prioritizing
 * freshly discovered similar tracks (~70–75%) blended with a few favorites/history anchors (~25–30%).
 */
object SmartSoundtrackGenerator {
    private const val DEFAULT_TRACK_ESTIMATE_MS = 210_000L // Used only when a track reports 0ms metadata
    private const val MIN_TRAFFIC_BUFFER_MS = 480_000L // At least +8 min cushion for short trips (9 min → ~17 min)
    private const val MAX_TRAFFIC_BUFFER_MS = 1_200_000L // Cap added buffer at +20 min for long drives
    private const val TRAFFIC_BUFFER_RATIO = 0.85 // Short trips target ~1.85x ETA to absorb traffic

    /**
     * Computes the buffered target music duration for a trip so urban traffic never leaves silence.
     * Example: 9 min trip (540s) → ~17 min target queue; 20 min → ~30 min; 60 min → ~80 min.
     */
    fun computeTargetDurationMs(routeDurationSeconds: Double): Long {
        val routeMs = (routeDurationSeconds.coerceAtLeast(0.0) * 1000.0).toLong()
        if (routeMs <= 0L) return 0L
        val extraBufferMs = if (routeMs <= 15 * 60_000L) {
            (routeMs * TRAFFIC_BUFFER_RATIO).toLong().coerceAtLeast(MIN_TRAFFIC_BUFFER_MS)
        } else {
            (routeMs * 0.45).toLong().coerceIn(MIN_TRAFFIC_BUFFER_MS, MAX_TRAFFIC_BUFFER_MS)
        }
        return routeMs + extraBufferMs
    }

    fun buildPreview(
        routeDurationSeconds: Double,
        favorites: List<Track>,
        recentHistory: List<Track>,
        currentQueue: List<Track>,
        playlistTracks: List<Track>,
        similarTracks: List<Track> = emptyList(),
        shuffle: Boolean = false,
        allowLoopWhenShort: Boolean = false,
    ): SoundtrackPreview {
        val routeDurationMs = (routeDurationSeconds.coerceAtLeast(0.0) * 1000.0).toLong()
        val targetWithBufferMs = computeTargetDurationMs(routeDurationSeconds)
        val seenKeys = HashSet<String>()

        fun dedup(tracks: List<Track>, label: String): List<SoundtrackCandidate> {
            val ordered = if (shuffle) tracks.shuffled() else tracks
            val out = mutableListOf<SoundtrackCandidate>()
            for (tr in ordered) {
                if (seenKeys.add(tr.compositeKey)) {
                    out.add(SoundtrackCandidate(track = tr, sourceLabel = label))
                }
            }
            return out
        }

        // Keep similar discovery tracks strictly primary, blended with a few favorites & recents.
        val similarPool = ArrayDeque(dedup(similarTracks, "Similar"))
        val anchorPool = ArrayDeque(
            (dedup(favorites, "Favorite") + dedup(recentHistory, "Recent"))
                .let { if (shuffle) it.shuffled() else it }
        )
        val fallbackPool = ArrayDeque(
            (dedup(playlistTracks, "Playlist") + dedup(currentQueue, "Queue"))
                .let { if (shuffle) it.shuffled() else it }
        )

        if (similarPool.isEmpty() && anchorPool.isEmpty() && fallbackPool.isEmpty()) {
            return SoundtrackPreview(
                candidates = emptyList(),
                totalMusicDurationMs = 0L,
                routeDurationMs = routeDurationMs,
                isShorterThanTrip = routeDurationMs > 0L,
                shortfallMs = routeDurationMs,
                sourceSummary = "No library or history tracks available yet",
            )
        }

        // Interleave with ~3 similar tracks per 1 favorite/recent anchor (~75% similar / ~25% anchors).
        val orderedPool = mutableListOf<SoundtrackCandidate>()
        var similarRun = 0
        while (similarPool.isNotEmpty() || anchorPool.isNotEmpty() || fallbackPool.isNotEmpty()) {
            when {
                similarPool.isNotEmpty() && (similarRun < 3 || anchorPool.isEmpty()) -> {
                    orderedPool.add(similarPool.removeFirst())
                    similarRun++
                }
                anchorPool.isNotEmpty() -> {
                    orderedPool.add(anchorPool.removeFirst())
                    similarRun = 0
                }
                fallbackPool.isNotEmpty() -> {
                    orderedPool.add(fallbackPool.removeFirst())
                    similarRun = 0
                }
            }
        }

        val selected = mutableListOf<SoundtrackCandidate>()
        var accumulatedMs = 0L
        for (candidate in orderedPool) {
            selected.add(candidate)
            accumulatedMs += effectiveDurationMs(candidate.track)
            if (targetWithBufferMs > 0L && accumulatedMs >= targetWithBufferMs) {
                break
            }
        }

        // When offline or library is very small, cycle available tracks so the trip never runs silent.
        if (allowLoopWhenShort && targetWithBufferMs > 0L && accumulatedMs < targetWithBufferMs && orderedPool.isNotEmpty()) {
            var idx = 0
            val maxTracks = 80
            while (accumulatedMs < targetWithBufferMs && selected.size < maxTracks) {
                val candidate = orderedPool[idx % orderedPool.size]
                selected.add(candidate)
                accumulatedMs += effectiveDurationMs(candidate.track)
                idx++
            }
        }

        val shortfall = (routeDurationMs - accumulatedMs).coerceAtLeast(0L)
        val summary = buildSourceSummary(selected, routeDurationMs, accumulatedMs)
        return SoundtrackPreview(
            candidates = selected,
            totalMusicDurationMs = accumulatedMs,
            routeDurationMs = routeDurationMs,
            isShorterThanTrip = routeDurationMs > 0L && accumulatedMs < routeDurationMs,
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
            sourceSummary = buildSourceSummary(candidates, routeDurationMs, totalMs),
        )
    }

    private fun effectiveDurationMs(track: Track): Long =
        if (track.durationMs > 5_000L) track.durationMs else DEFAULT_TRACK_ESTIMATE_MS

    private fun buildSourceSummary(
        selected: List<SoundtrackCandidate>,
        routeDurationMs: Long,
        totalMusicMs: Long,
    ): String {
        if (selected.isEmpty()) return "No tracks selected"
        val counts = selected.groupingBy { it.sourceLabel }.eachCount()
        val breakdown = counts.entries
            .sortedByDescending { it.value }
            .joinToString(" · ") { "${it.value} ${it.key}" }
        val bufferedMinutes = ((totalMusicMs + 30_000L) / 60_000L).coerceAtLeast(1L)
        return if (routeDurationMs > 0L && totalMusicMs > routeDurationMs) {
            "~$bufferedMinutes min (traffic buffer) · $breakdown"
        } else {
            breakdown
        }
    }
}
